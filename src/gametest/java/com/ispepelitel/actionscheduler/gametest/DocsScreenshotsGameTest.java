package com.ispepelitel.actionscheduler.gametest;

import com.ispepelitel.actionscheduler.client.ActionSchedulerClient;
import com.ispepelitel.actionscheduler.client.EditorSession;
import com.ispepelitel.actionscheduler.editor.EditorScreen;
import com.ispepelitel.actionscheduler.editor.ItemPickerScreen;
import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockCategory;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.storage.ScriptCodec;
import com.ispepelitel.actionscheduler.storage.ScriptStorage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Makes the screenshots for the README and the Modrinth page in a real client.
 *
 * <p>Does nothing unless the run directory contains {@code make-docs-screenshots.txt}. Its first line
 * may name the output folder, its second line may list extra language codes for one palette shot each.
 * Uses its own script folder ({@code config/action-scheduler-docs}) so the other tests and real
 * scripts are never touched, and restores language, GUI scale and window size when it is done.
 */
@SuppressWarnings("UnstableApiUsage")
public class DocsScreenshotsGameTest implements FabricClientGameTest {
    private static final int W = 1920;
    private static final int H = 1080;
    private static final int GUI_SCALE = 2;

    private final List<String> log = new ArrayList<>();
    private final Map<InputConstants.Key, Object> savedKeyNames = new HashMap<>();
    private Path out;

    /** Everything about the shared editor session this test changes, so it can put it back. */
    private record SessionState(ScriptDocument doc, Set<String> selected, boolean simple,
                                Set<BlockCategory> collapsed, Set<BlockCategory> advanced,
                                double cameraX, double cameraY, double zoom) {
        static SessionState of(EditorSession s) {
            return new SessionState(s.document().copy(), new LinkedHashSet<>(s.selectedIds()), s.simplePalette,
                    EnumSet.copyOf(s.collapsedFolders), EnumSet.copyOf(s.openAdvanced), s.cameraX, s.cameraY, s.zoom);
        }

        void restore(EditorSession s) {
            s.replaceDocument(doc, false);
            s.selectedIds().clear();
            s.selectedIds().addAll(selected);
            s.simplePalette = simple;
            s.collapsedFolders.clear();
            s.collapsedFolders.addAll(collapsed);
            s.openAdvanced.clear();
            s.openAdvanced.addAll(advanced);
            s.cameraX = cameraX;
            s.cameraY = cameraY;
            s.zoom = zoom;
        }
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        Path gameDir = FabricLoader.getInstance().getGameDir().toAbsolutePath();
        // The marker may sit in the run directory or in the project folder above it.
        Path marker = null;
        Path dirUp = gameDir;
        for (int depth = 0; depth < 4 && dirUp != null; depth++, dirUp = dirUp.getParent()) {
            if (Files.isRegularFile(dirUp.resolve("make-docs-screenshots.txt"))) {
                marker = dirUp.resolve("make-docs-screenshots.txt");
                break;
            }
        }
        if (marker == null) return;

        int[] oldSize = ctx.computeOnClient(mc -> new int[]{mc.getWindow().getWidth(), mc.getWindow().getHeight()});
        Object oldStorage = null;
        SessionState oldSession = ctx.computeOnClient(mc -> SessionState.of(ActionSchedulerClient.session()));
        try {
            List<String> lines = Files.readAllLines(marker, StandardCharsets.UTF_8);
            String dir = lines.isEmpty() ? "" : lines.get(0).strip();
            out = dir.isEmpty() ? gameDir.resolve("docs-screenshots") : Path.of(dir);
            Files.createDirectories(out);
            List<String> extraLangs = new ArrayList<>();
            if (lines.size() > 1) {
                for (String s : lines.get(1).split("[,;\\s]+")) if (!s.isBlank()) extraLangs.add(s.strip());
            }
            log("output " + out.toAbsolutePath() + ", extra languages " + extraLangs);

            oldStorage = swapStorage(ctx, gameDir.resolve("config").resolve("action-scheduler-docs"));
            ctx.getInput().resizeWindow(W, H);
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(GUI_SCALE);
                mc.resizeDisplay();
            });
            ctx.waitTicks(5);

            for (String lang : List.of("en_us", "ru_ru")) {
                if (!setLanguage(ctx, lang)) continue;
                latinKeyNames(ctx, !lang.startsWith("ru"));
                editorScenes(ctx, lang.startsWith("ru"));
            }
            for (String lang : extraLangs) {
                if (!setLanguage(ctx, lang)) continue;
                latinKeyNames(ctx, !lang.startsWith("ru") && !lang.startsWith("uk") && !lang.startsWith("be"));
                showEditor(ctx, Demo.farm(false), false, BlockKind.ATTACK_NEAREST);
                shot(ctx, "lang-" + lang);
            }
            worldScenes(ctx);
        } catch (Throwable t) {
            log("ERROR " + t);
            StackTraceElement[] st = t.getStackTrace();
            for (int i = 0; i < Math.min(12, st.length); i++) log("    at " + st[i]);
        } finally {
            try {
                ctx.setScreen(() -> null);
                latinKeyNames(ctx, false);
                setLanguage(ctx, "en_us");
                ctx.runOnClient(mc -> oldSession.restore(ActionSchedulerClient.session()));
            } catch (Throwable t) {
                log("could not restore language/session: " + t);
            }
            if (oldStorage != null) {
                Object restore = oldStorage;
                try {
                    ctx.runOnClient(mc -> storageField().set(null, restore));
                } catch (Throwable t) {
                    log("could not restore storage: " + t);
                }
            }
            ctx.restoreDefaultGameOptions();
            ctx.getInput().resizeWindow(oldSize[0], oldSize[1]);
            ctx.waitTicks(2);
            writeLog(gameDir);
            try {
                Files.deleteIfExists(marker);
            } catch (IOException ignored) {
                // the next run simply makes the screenshots again
            }
        }
    }

    // ------------------------------------------------------------------ scenes

    private void editorScenes(ClientGameTestContext ctx, boolean ru) throws Exception {
        String p = ru ? "ru-" : "en-";
        writeDemoScripts(ctx, ru);

        // 1. the editor with a real script and the inspector open
        showEditor(ctx, Demo.farm(ru), false, BlockKind.ATTACK_NEAREST);
        shot(ctx, p + "01-editor");

        // 2. the scripts library (the item picker is shot in a world, where tags exist)
        showEditor(ctx, Demo.farm(ru), false, null);
        ctx.runOnClient(mc -> {
            Method m = EditorScreen.class.getDeclaredMethod("toggleScripts");
            m.setAccessible(true);
            m.invoke(mc.screen);
        });
        ctx.waitTicks(6);
        shot(ctx, p + "04-scripts");

        // 4. simple palette for beginners with a fun script
        showEditor(ctx, Demo.dance(ru), true, BlockKind.REPEAT);
        shot(ctx, p + "05-simple");

        // 5. conditions: if / else with and / or
        showEditor(ctx, Demo.guard(ru), false, BlockKind.AND);
        shot(ctx, p + "06-conditions");
    }

    private void worldScenes(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false)
                .adjustSettings(state -> {
                    state.setSeed("1205847339");
                    state.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    state.setName("Action Scheduler docs");
                }).create()) {
            sp.getClientWorld().waitForChunksRender();
            sp.getServer().runCommand("time set 6000");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("give @a minecraft:diamond_sword");
            ctx.waitTicks(40);
            for (String lang : List.of("en_us", "ru_ru")) {
                if (!setLanguage(ctx, lang)) continue;
                boolean ru = lang.startsWith("ru");
                String p = ru ? "ru-" : "en-";
                latinKeyNames(ctx, !ru);

                ctx.setScreen(() -> new ItemPickerScreen(null, ItemPickerScreen.Mode.ITEM, "minecraft:diamond_sword", v -> { }));
                ctx.waitForScreen(ItemPickerScreen.class);
                ctx.getInput().setCursorPos(40, 40);
                ctx.waitTicks(8);
                shot(ctx, p + "02-picker");
                ctx.getInput().typeChars("#log");
                ctx.waitTicks(6);
                shot(ctx, p + "03-picker-tags");
                ctx.setScreen(() -> null);
                ctx.waitTicks(5);

                ctx.runOnClient(mc -> {
                    EditorSession s = ActionSchedulerClient.session();
                    s.replaceDocument(Demo.running(ru), false);
                    s.selectedIds().clear();
                    String error = ActionSchedulerClient.startRun(mc);
                    if (error != null) throw new IllegalStateException("could not start: " + error);
                });
                ctx.waitTicks(60);
                shot(ctx, p + "07-in-game");
                ctx.runOnClient(mc -> ActionSchedulerClient.stopRun());
                ctx.waitTicks(10);
            }
        } catch (Throwable t) {
            log("world scenes failed: " + t);
        }
    }

    // ------------------------------------------------------------------ helpers

    private void showEditor(ClientGameTestContext ctx, ScriptDocument doc, boolean simple, BlockKind select) {
        ctx.runOnClient(mc -> {
            EditorSession s = ActionSchedulerClient.session();
            s.replaceDocument(doc, false);
            s.selectedIds().clear();
            s.simplePalette = simple;
            s.collapsedFolders.clear();
            if (!simple) {
                s.collapsedFolders.addAll(EnumSet.of(BlockCategory.KEYBOARD, BlockCategory.MOUSE,
                        BlockCategory.CAMERA, BlockCategory.MOVEMENT, BlockCategory.TIME, BlockCategory.LOOKS));
            }
            s.openAdvanced.clear();
            s.cameraX = 14;
            s.cameraY = 12;
            s.zoom = 1.0;
            if (select != null) {
                ActionBlock b = Demo.find(doc, select);
                if (b != null) s.select(b);
            }
        });
        ctx.setScreen(() -> new EditorScreen(ActionSchedulerClient.session()));
        ctx.waitForScreen(EditorScreen.class);
        parkCursor(ctx);
        ctx.waitTicks(8);
    }

    /** Puts the mouse over an empty spot of the canvas so no tooltip or hover shows. */
    private void parkCursor(ClientGameTestContext ctx) {
        ctx.getInput().setCursorPos(W * 0.62, H * 0.93);
    }

    /**
     * Letter keys are named after the active keyboard layout (a Russian layout shows "Ц" for W).
     * For the English pictures show the usual Latin letters; {@code false} puts the real names back.
     */
    private void latinKeyNames(ClientGameTestContext ctx, boolean latin) {
        try {
            latinKeyNamesOnClient(ctx, latin);
        } catch (ReflectiveOperationException | RuntimeException e) {
            log("could not change key names: " + e);
        }
    }

    private void latinKeyNamesOnClient(ClientGameTestContext ctx, boolean latin) throws ReflectiveOperationException {
        ctx.runOnClient(mc -> {
            Field f = InputConstants.Key.class.getDeclaredField("displayName");
            f.setAccessible(true);
            if (latin) {
                for (char c = 'a'; c <= 'z'; c++) {
                    InputConstants.Key k = InputConstants.getKey("key.keyboard." + c);
                    savedKeyNames.putIfAbsent(k, f.get(k));
                    String label = String.valueOf(Character.toUpperCase(c));
                    Supplier<Component> name = () -> Component.literal(label);
                    f.set(k, name);
                }
            } else {
                for (Map.Entry<InputConstants.Key, Object> e : savedKeyNames.entrySet()) f.set(e.getKey(), e.getValue());
                savedKeyNames.clear();
            }
        });
    }

    private boolean setLanguage(ClientGameTestContext ctx, String code) {
        boolean known = ctx.computeOnClient(mc -> mc.getLanguageManager().getLanguage(code) != null);
        if (!known) {
            log("language not available: " + code);
            return false;
        }
        boolean already = ctx.computeOnClient(mc -> code.equals(mc.getLanguageManager().getSelected()));
        if (already) return true;
        CompletableFuture<Void> reload = ctx.computeOnClient(mc -> {
            mc.getLanguageManager().setSelected(code);
            mc.options.languageCode = code;
            return mc.reloadResourcePacks();
        });
        ctx.waitFor(mc -> reload.isDone() && mc.getOverlay() == null, 20 * 300);
        ctx.waitTicks(10);
        log("language " + code);
        return true;
    }

    private Object swapStorage(ClientGameTestContext ctx, Path root) throws Exception {
        Files.createDirectories(root.resolve("scripts"));
        return ctx.computeOnClient(mc -> {
            Field f = storageField();
            ScriptStorage.get(); // make sure the real one exists so it can be restored
            Object old = f.get(null);
            f.set(null, new ScriptStorage(root));
            return old;
        });
    }

    private static Field storageField() throws NoSuchFieldException {
        Field f = ScriptStorage.class.getDeclaredField("instance");
        f.setAccessible(true);
        return f;
    }

    /** Fills the (docs-only) scripts folder with a few named examples for the library shot. */
    private void writeDemoScripts(ClientGameTestContext ctx, boolean ru) throws IOException {
        Path dir = ctx.computeOnClient(mc -> ScriptStorage.get().scriptsDir());
        Files.createDirectories(dir);
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) if (f.toString().endsWith(".json")) Files.delete(f);
        }
        for (ScriptDocument d : List.of(Demo.farm(ru), Demo.dance(ru), Demo.guard(ru), Demo.sorter(ru), Demo.greeter(ru))) {
            Files.writeString(dir.resolve(ScriptStorage.fileNameFor(d.name())), ScriptCodec.toJson(d), StandardCharsets.UTF_8);
        }
    }

    private void shot(ClientGameTestContext ctx, String name) {
        try {
            Path p = ctx.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(out));
            log("screenshot " + p.getFileName());
        } catch (RuntimeException e) {
            log("screenshot failed: " + name + " " + e);
        }
    }

    private void log(String line) {
        log.add(line);
        ActionSchedulerClient.LOG.info("[docs] {}", line);
    }

    private void writeLog(Path gameDir) {
        Path target = out != null ? out.resolve("docs-screenshots-log.txt") : gameDir.resolve("docs-screenshots-log.txt");
        try {
            Files.write(target, log, StandardCharsets.UTF_8);
        } catch (IOException e) {
            ActionSchedulerClient.LOG.warn("could not write the docs screenshot log: {}", e.toString());
        }
    }

    // ------------------------------------------------------------------ demo scripts

    static final class Demo {
        private Demo() { }

        static ActionBlock b(BlockKind k) { return ActionBlock.of(k); }

        static ActionBlock v(BlockKind k, String value) {
            ActionBlock b = b(k);
            b.setValue(value);
            return b;
        }

        static ActionBlock n(BlockKind k, double number) {
            ActionBlock b = b(k);
            b.setNumber(number);
            return b;
        }

        static ActionBlock vn(BlockKind k, String value, double number) {
            ActionBlock b = v(k, value);
            b.setNumber(number);
            return b;
        }

        static ActionBlock say(String text, double seconds) { return vn(BlockKind.SAY, text, seconds); }

        static ActionBlock when(BlockKind container, ActionBlock condition, ActionBlock... body) {
            ActionBlock b = b(container);
            if (condition != null) b.slotA().add(condition);
            b.children().addAll(List.of(body));
            return b;
        }

        static ActionBlock both(BlockKind op, ActionBlock a, ActionBlock c) {
            ActionBlock b = b(op);
            b.slotA().add(a);
            if (c != null) b.slotB().add(c);
            return b;
        }

        static ScriptDocument doc(String name, BlockStack... stacks) {
            ScriptDocument d = new ScriptDocument();
            d.setName(name);
            d.stacks().addAll(List.of(stacks));
            return d;
        }

        static BlockStack stack(double x, double y, ActionBlock... blocks) {
            return new BlockStack(x, y, new ArrayList<>(List.of(blocks)));
        }

        static ScriptDocument farm(boolean ru) {
            ActionBlock forever = when(BlockKind.REPEAT_FOREVER, null,
                    when(BlockKind.IF, vn(BlockKind.COND_MOB_NEAR, "hostile", 3),
                            vn(BlockKind.ATTACK_NEAREST, "hostile", 3)),
                    when(BlockKind.IF, b(BlockKind.COND_INVENTORY_FULL),
                            b(BlockKind.OPEN_CONTAINER), b(BlockKind.DEPOSIT_ITEMS), b(BlockKind.CLOSE_CONTAINER)),
                    n(BlockKind.WAIT, 0.2));
            ActionBlock shield = v(BlockKind.EQUIP_OFFHAND, "minecraft:shield");
            shield.setNumber(0.3);
            shield.setNumber2(0.7);
            return doc(ru ? "Ферма мобов" : "Mob farm",
                    stack(0, 0, v(BlockKind.WHEN_KEY, "key.keyboard.r"),
                            say(ru ? "Ферма запущена!" : "Farm started!", 2), forever),
                    stack(330, 0, n(BlockKind.WHEN_HEALTH_BELOW, 8), shield,
                            say(ru ? "Мало здоровья — щит!" : "Low health — shield up!", 2)),
                    stack(330, 150, v(BlockKind.WHEN_CHAT, ru ? "ферма?" : "farm?"),
                            v(BlockKind.SEND_CHAT, ru ? "Я на ферме, скоро вернусь!" : "I'm at the farm, back soon!")));
        }

        static ScriptDocument dance(boolean ru) {
            ActionBlock repeat = when(BlockKind.REPEAT, null,
                    v(BlockKind.KEY_TAP, "key.keyboard.space"),
                    vn(BlockKind.KEY_HOLD, "key.keyboard.left.shift", 0.3),
                    n(BlockKind.WAIT, 0.2));
            repeat.setRepeatCount(10);
            return doc(ru ? "Танцы" : "Dance party",
                    stack(0, 0, v(BlockKind.WHEN_KEY, "key.keyboard.g"), repeat,
                            say(ru ? "Та-дам!" : "Ta-da!", 2)));
        }

        static ScriptDocument guard(boolean ru) {
            ActionBlock ifElse = b(BlockKind.IF_ELSE);
            ifElse.slotA().add(both(BlockKind.AND, n(BlockKind.COND_HEALTH_BELOW, 10),
                    both(BlockKind.OR, vn(BlockKind.COND_MOB_NEAR, "hostile", 6), vn(BlockKind.COND_PLAYER_NEAR, "", 8))));
            ifElse.children().add(v(BlockKind.EQUIP_OFFHAND, "minecraft:shield"));
            ifElse.children().add(say(ru ? "Осторожно!" : "Careful!", 2));
            ifElse.elseChildren().add(vn(BlockKind.SELECT_SLOT, "", 1));
            ActionBlock coin = b(BlockKind.IF_ELSE);
            coin.slotA().add(n(BlockKind.COND_CHANCE, 50));
            coin.children().add(say(ru ? "Орёл!" : "Heads!", 2));
            coin.elseChildren().add(say(ru ? "Решка!" : "Tails!", 2));
            return doc(ru ? "Охрана" : "Guard",
                    stack(0, 0, b(BlockKind.EVENT_START), when(BlockKind.REPEAT_FOREVER, null, ifElse, n(BlockKind.WAIT, 0.5))),
                    stack(0, 270, v(BlockKind.WHEN_KEY, "key.keyboard.c"), coin));
        }

        static ScriptDocument sorter(boolean ru) {
            ActionBlock take = vn(BlockKind.WITHDRAW_ITEMS, "#minecraft:logs", 2);
            return doc(ru ? "Разбор сундука" : "Chest helper",
                    stack(0, 0, v(BlockKind.WHEN_KEY, "key.keyboard.k"), b(BlockKind.OPEN_CONTAINER),
                            b(BlockKind.DEPOSIT_ITEMS), take, b(BlockKind.CLOSE_CONTAINER), say(ru ? "Готово!" : "Done!", 2)));
        }

        static ScriptDocument greeter(boolean ru) {
            return doc(ru ? "Приветствие" : "Greeter",
                    stack(0, 0, v(BlockKind.WHEN_CHAT, ru ? "привет" : "hello"),
                            n(BlockKind.WAIT, 1), v(BlockKind.SEND_CHAT, ru ? "Привет! :)" : "Hi there! :)")));
        }

        static ScriptDocument running(boolean ru) {
            return doc(ru ? "Ферма мобов" : "Mob farm",
                    stack(0, 0, b(BlockKind.EVENT_START), say(ru ? "Ферма мобов запущена!" : "Mob farm is running!", 6),
                            when(BlockKind.REPEAT_FOREVER, null,
                                    when(BlockKind.IF, vn(BlockKind.COND_MOB_NEAR, "hostile", 3),
                                            vn(BlockKind.ATTACK_NEAREST, "hostile", 3)),
                                    n(BlockKind.WAIT, 0.5))));
        }

        static ActionBlock find(ScriptDocument doc, BlockKind kind) {
            for (BlockStack s : doc.stacks()) {
                ActionBlock b = find(s.blocks(), kind);
                if (b != null) return b;
            }
            return null;
        }

        private static ActionBlock find(List<ActionBlock> blocks, BlockKind kind) {
            for (ActionBlock b : blocks) {
                if (b.kind() == kind) return b;
                for (List<ActionBlock> inner : List.of(b.children(), b.elseChildren(), b.slotA(), b.slotB())) {
                    ActionBlock f = find(inner, kind);
                    if (f != null) return f;
                }
            }
            return null;
        }
    }
}
