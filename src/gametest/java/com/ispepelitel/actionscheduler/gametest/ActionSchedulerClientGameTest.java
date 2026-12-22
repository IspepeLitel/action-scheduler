package com.ispepelitel.actionscheduler.gametest;

import com.ispepelitel.actionscheduler.client.ActionSchedulerClient;
import com.ispepelitel.actionscheduler.client.EditorSession;
import com.ispepelitel.actionscheduler.editor.EditorScreen;
import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.StackOps;
import com.ispepelitel.actionscheduler.storage.ScriptStorage;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * End-to-end checks in a real client: opens the editor with F6, edits with the mouse,
 * runs a script and checks the player really moved/turned, records input, measures render cost.
 * Results go to {@code action-scheduler-gametest-report.txt} in the run directory, plus screenshots.
 */
@SuppressWarnings("UnstableApiUsage")
public class ActionSchedulerClientGameTest implements FabricClientGameTest {
    private final List<String> lines = new ArrayList<>();
    private int failures;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            ctx.waitTicks(20);
            shot(ctx, "as-01-world");

            testEditorOpens(ctx);
            testDragFromPaletteAndUndo(ctx);
            testRunMovesAndTurnsPlayer(ctx);
            testRecording(ctx);
            testSaveLoad(ctx);
            testRenderPerformance(ctx);
        } catch (Throwable t) {
            fail("unexpected exception: " + t);
            StackTraceElement[] st = t.getStackTrace();
            for (int i = 0; i < Math.min(8, st.length); i++) lines.add("    at " + st[i]);
        } finally {
            writeReport();
        }
        if (failures > 0) throw new AssertionError(failures + " Action Scheduler game test check(s) failed, see report");
    }

    // ------------------------------------------------------------------ tests

    private void testEditorOpens(ClientGameTestContext ctx) {
        ctx.getInput().pressKey(InputConstants.KEY_F6);
        ctx.waitForScreen(EditorScreen.class);
        ctx.waitTicks(5);
        check("F6 opens the editor", ctx.computeOnClient(mc -> mc.screen instanceof EditorScreen), "");
        shot(ctx, "as-02-editor");
        ctx.getInput().pressKey(InputConstants.KEY_F6);
        ctx.waitFor(mc -> mc.screen == null, 40);
        check("F6 closes the editor", ctx.computeOnClient(mc -> mc.screen == null), "");
    }

    private void testDragFromPaletteAndUndo(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            EditorSession s = ActionSchedulerClient.session();
            ScriptDocument d = new ScriptDocument();
            d.setName("Gametest drag");
            d.stacks().add(new BlockStack(40, 40, new ArrayList<>(List.of(ActionBlock.of(BlockKind.EVENT_START)))));
            s.replaceDocument(d, false);
            s.selectedIds().clear();
            s.cameraX = 30;
            s.cameraY = 30;
            s.zoom = 1.0;
        });
        ctx.getInput().pressKey(InputConstants.KEY_F6);
        ctx.waitForScreen(EditorScreen.class);
        ctx.waitTicks(5);
        double[] from = ctx.computeOnClient(mc -> ((EditorScreen) mc.screen).paletteEntryPosition(BlockKind.WAIT));
        double[] hat = ctx.computeOnClient(mc -> ((EditorScreen) mc.screen).screenPositionOf(
                ActionSchedulerClient.session().document().stacks().get(0).blocks().get(0)));
        if (from == null || hat == null) {
            fail("palette/hat position unavailable");
            return;
        }
        // drop the Wait block just under the hat so it snaps to it
        double tx = hat[0];
        double ty = hat[1] + 24;
        drag(ctx, from[0], from[1], tx, ty);
        ctx.waitTicks(3);
        int stackSize = ctx.computeOnClient(mc -> ActionSchedulerClient.session().document().stacks().get(0).blocks().size());
        int stacks = ctx.computeOnClient(mc -> ActionSchedulerClient.session().document().stacks().size());
        check("drag from palette snaps under the hat", stackSize == 2 && stacks == 1,
                "stack size " + stackSize + ", stacks " + stacks);
        shot(ctx, "as-03-dragged");

        TestInput in = ctx.getInput();
        ctrl(ctx, InputConstants.KEY_Z);
        ctx.waitTicks(2);
        int afterUndo = ctx.computeOnClient(mc -> ActionSchedulerClient.session().document().blockCount());
        check("Ctrl+Z undoes the drop", afterUndo == 1, "blocks after undo " + afterUndo);
        ctrl(ctx, InputConstants.KEY_Y);
        ctx.waitTicks(2);
        int afterRedo = ctx.computeOnClient(mc -> ActionSchedulerClient.session().document().blockCount());
        check("Ctrl+Y redoes it", afterRedo == 2, "blocks after redo " + afterRedo);

        // select the Wait block, copy and paste
        double[] wait = ctx.computeOnClient(mc -> ((EditorScreen) mc.screen).screenPositionOf(
                ActionSchedulerClient.session().document().stacks().get(0).blocks().get(1)));
        click(ctx, wait[0], wait[1]);
        ctrl(ctx, InputConstants.KEY_C);
        ctrl(ctx, InputConstants.KEY_V);
        ctx.waitTicks(2);
        int afterPaste = ctx.computeOnClient(mc -> ActionSchedulerClient.session().document().blockCount());
        check("Ctrl+C / Ctrl+V pastes a copy", afterPaste == 3, "blocks after paste " + afterPaste);
        in.pressKey(InputConstants.KEY_DELETE);
        ctx.waitTicks(2);
        int afterDelete = ctx.computeOnClient(mc -> ActionSchedulerClient.session().document().blockCount());
        check("Delete removes the selection", afterDelete == 2, "blocks after delete " + afterDelete);
        shot(ctx, "as-04-edited");
        in.pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitFor(mc -> mc.screen == null, 40);
    }

    private void testRunMovesAndTurnsPlayer(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            ScriptDocument d = new ScriptDocument();
            d.setName("Gametest run");
            ActionBlock look = ActionBlock.of(BlockKind.CAMERA_LOOK);
            look.setNumber(0);
            look.setNumber2(0);
            ActionBlock hold = ActionBlock.of(BlockKind.KEY_HOLD);
            hold.setValue(mc.options.keyUp.saveString());
            hold.setNumber(1.0);
            ActionBlock turn = ActionBlock.of(BlockKind.CAMERA_TURN);
            turn.setNumber(90);
            turn.setNumber2(20);
            turn.setDuration(0.5);
            d.stacks().add(new BlockStack(40, 40, new ArrayList<>(List.of(ActionBlock.of(BlockKind.EVENT_START), look, hold, turn))));
            ActionSchedulerClient.session().replaceDocument(d, false);
        });
        Vec3 start = ctx.computeOnClient(mc -> mc.player.position());
        ctx.getInput().pressKey(InputConstants.KEY_F7);
        ctx.waitTicks(2);
        check("F7 starts the script", ctx.computeOnClient(mc -> ActionSchedulerClient.runner().isActive()), "");
        ctx.waitTicks(30);
        shot(ctx, "as-05-running");
        ctx.waitFor(mc -> !ActionSchedulerClient.runner().isActive(), 400);
        ctx.waitTicks(5);
        Vec3 end = ctx.computeOnClient(mc -> mc.player.position());
        float yaw = ctx.computeOnClient(mc -> mc.player.getYRot());
        float pitch = ctx.computeOnClient(mc -> mc.player.getXRot());
        double moved = Math.hypot(end.x - start.x, end.z - start.z);
        check("holding W moves the player", moved > 2.0, String.format("moved %.2f blocks", moved));
        check("look+turn sets yaw to 90", Math.abs(Mth.wrapDegrees(yaw - 90f)) < 1.5f, "yaw " + yaw);
        check("look+turn sets pitch to 20", Math.abs(pitch - 20f) < 1.5f, "pitch " + pitch);
        check("no key stays held after the run", ctx.computeOnClient(mc -> !mc.options.keyUp.isDown()), "");
        shot(ctx, "as-06-after-run");

        // stop key works mid-run
        ctx.runOnClient(mc -> {
            ScriptDocument d = new ScriptDocument();
            ActionBlock forever = ActionBlock.of(BlockKind.REPEAT_FOREVER);
            ActionBlock wait = ActionBlock.of(BlockKind.WAIT);
            wait.setNumber(0.5);
            forever.children().add(wait);
            d.stacks().add(new BlockStack(40, 40, new ArrayList<>(List.of(ActionBlock.of(BlockKind.EVENT_START), forever))));
            ActionSchedulerClient.session().replaceDocument(d, false);
        });
        ctx.getInput().pressKey(InputConstants.KEY_F7);
        ctx.waitTicks(40);
        ctx.getInput().pressKey(InputConstants.KEY_F7);
        ctx.waitTicks(2);
        check("F7 stops a forever loop", ctx.computeOnClient(mc -> !ActionSchedulerClient.runner().isActive()), "");
    }

    private void testRecording(ClientGameTestContext ctx) {
        ctx.getInput().pressKey(InputConstants.KEY_F8);
        int waited = ctx.waitFor(mc -> ActionSchedulerClient.recorder().state()
                == com.ispepelitel.actionscheduler.client.ActionRecorder.State.RECORDING, 120);
        lines.add("info: recording started after " + waited + " ticks");
        ctx.waitTicks(5);
        ctx.getInput().holdKeyFor(mc -> mc.keyUp, 20);
        ctx.waitTicks(6);
        ctx.getInput().pressKey(mc -> mc.keyJump);
        ctx.waitTicks(10);
        ctx.getInput().pressKey(InputConstants.KEY_F8);
        ctx.waitForScreen(EditorScreen.class);
        ctx.waitTicks(5);
        String summary = ctx.computeOnClient(mc -> {
            ScriptDocument d = ActionSchedulerClient.session().document();
            BlockStack last = d.stacks().get(d.stacks().size() - 1);
            StringBuilder sb = new StringBuilder();
            for (ActionBlock b : last.blocks()) sb.append(b.kind()).append('(').append(b.value()).append(") ");
            return sb.toString();
        });
        lines.add("info: recorded part = " + summary);
        String up = ctx.computeOnClient(mc -> mc.options.keyUp.saveString());
        String jump = ctx.computeOnClient(mc -> mc.options.keyJump.saveString());
        check("recording captured holding forward", summary.contains(up), summary);
        check("recording captured the jump", summary.contains(jump), summary);
        check("recording starts with 'When started'", summary.startsWith("EVENT_START"), summary);
        shot(ctx, "as-07-recorded");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitFor(mc -> mc.screen == null, 40);
    }

    private void testSaveLoad(ClientGameTestContext ctx) {
        boolean ok = ctx.computeOnClient(mc -> {
            try {
                ScriptDocument d = ActionSchedulerClient.session().document().copy();
                d.setName("gametest-roundtrip");
                String file = ScriptStorage.get().saveScript(d);
                ScriptDocument back = ScriptStorage.get().loadScript(file);
                ScriptStorage.get().deleteScript(file);
                return back.blockCount() == d.blockCount() && back.stacks().size() == d.stacks().size();
            } catch (IOException e) {
                return false;
            }
        });
        check("save and load a script file", ok, "");
    }

    private void testRenderPerformance(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            ScriptDocument d = new ScriptDocument();
            d.setName("Gametest 400 blocks");
            BlockKind[] kinds = {BlockKind.KEY_HOLD, BlockKind.WAIT, BlockKind.CAMERA_TURN, BlockKind.MOUSE_CLICK, BlockKind.KEY_TAP};
            for (int s = 0; s < 20; s++) {
                List<ActionBlock> blocks = new ArrayList<>();
                blocks.add(ActionBlock.of(BlockKind.EVENT_START));
                for (int i = 0; i < 19; i++) blocks.add(ActionBlock.of(kinds[(s + i) % kinds.length]));
                d.stacks().add(new BlockStack(40 + (s % 5) * 300, 40 + (s / 5) * 520, blocks));
            }
            EditorSession session = ActionSchedulerClient.session();
            session.replaceDocument(d, false);
            session.zoom = 0.55;
            session.cameraX = 10;
            session.cameraY = 10;
        });
        ctx.getInput().pressKey(InputConstants.KEY_F6);
        ctx.waitForScreen(EditorScreen.class);
        ctx.waitTicks(10);
        long frames0 = EditorScreen.renderedFrames;
        ctx.waitTicks(100);
        long frames = EditorScreen.renderedFrames - frames0;
        double micros = EditorScreen.avgRenderMicros;
        int blocks = ctx.computeOnClient(mc -> ActionSchedulerClient.session().document().blockCount());
        lines.add(String.format("perf: %d blocks, editor render avg %.1f us/frame over %d frames (%.0f fps in test)",
                blocks, micros, frames, frames / 5.0));
        check("editor renders 400 blocks under 8 ms per frame", micros < 8000, String.format("%.1f us", micros));
        shot(ctx, "as-08-400-blocks");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitFor(mc -> mc.screen == null, 40);
    }

    // ------------------------------------------------------------------ helpers

    private static double[] toWindow(Minecraft mc, double guiX, double guiY) {
        // the editor may be drawn smaller than the GUI scale so that it fits the window
        double fit = mc.screen instanceof EditorScreen editor ? editor.uiScale() : 1.0;
        Window w = mc.getWindow();
        double sx = w.getScreenWidth() / (double) w.getGuiScaledWidth();
        double sy = w.getScreenHeight() / (double) w.getGuiScaledHeight();
        return new double[]{guiX * fit * sx, guiY * fit * sy};
    }

    /**
     * Ctrl+key straight to the open screen. The gametest input sends key events without modifier bits
     * (holdControl() alone does not set them), so shortcuts are delivered the way GLFW delivers them.
     */
    private static void ctrl(ClientGameTestContext ctx, int key) {
        ctx.runOnClient(mc -> {
            if (mc.screen != null) mc.screen.keyPressed(new KeyEvent(key, 0, InputConstants.MOD_CONTROL));
        });
        ctx.waitTick();
    }

    private static void click(ClientGameTestContext ctx, double guiX, double guiY) {
        double[] p = ctx.computeOnClient(mc -> toWindow(mc, guiX, guiY));
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTick();
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTick();
    }

    private static void drag(ClientGameTestContext ctx, double fx, double fy, double tx, double ty) {
        double[] a = ctx.computeOnClient(mc -> toWindow(mc, fx, fy));
        double[] b = ctx.computeOnClient(mc -> toWindow(mc, tx, ty));
        TestInput in = ctx.getInput();
        in.setCursorPos(a[0], a[1]);
        ctx.waitTick();
        in.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTick();
        for (int i = 1; i <= 10; i++) {
            in.setCursorPos(a[0] + (b[0] - a[0]) * i / 10.0, a[1] + (b[1] - a[1]) * i / 10.0);
            ctx.waitTick();
        }
        in.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTick();
    }

    private void shot(ClientGameTestContext ctx, String name) {
        try {
            Path p = ctx.takeScreenshot(name);
            lines.add("screenshot: " + p.toAbsolutePath());
        } catch (RuntimeException e) {
            lines.add("screenshot failed: " + name + " " + e);
        }
    }

    private void check(String name, boolean ok, String detail) {
        lines.add((ok ? "PASS " : "FAIL ") + name + (detail.isEmpty() ? "" : "  [" + detail + "]"));
        if (!ok) failures++;
    }

    private void fail(String message) {
        lines.add("FAIL " + message);
        failures++;
    }

    private void writeReport() {
        lines.add(0, "Action Scheduler client game test report");
        lines.add(failures == 0 ? "RESULT: ALL PASSED" : "RESULT: " + failures + " FAILED");
        try {
            Files.write(FabricLoader.getInstance().getGameDir().resolve("action-scheduler-gametest-report.txt"),
                    lines, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // the assertion below still fails the run
        }
    }
}
