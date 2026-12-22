package com.ispepelitel.actionscheduler.client;

import com.ispepelitel.actionscheduler.editor.EditorScreen;
import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptSettings;
import com.ispepelitel.actionscheduler.model.StackOps;
import com.ispepelitel.actionscheduler.runtime.Recording;
import com.ispepelitel.actionscheduler.runtime.RecordingCompressor;
import com.ispepelitel.actionscheduler.runtime.ScriptRunner;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public final class ActionSchedulerClient implements ClientModInitializer {
    public static final String MOD_ID = "action_scheduler";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    /** One second of "get ready" before a run starts, so the editor has closed. */
    public static final int RUN_COUNTDOWN_TICKS = 20;
    /** Three seconds before recording starts. */
    public static final int RECORD_COUNTDOWN_TICKS = 60;

    private static KeyMapping openEditor;
    private static KeyMapping runKey;
    private static KeyMapping recordKey;

    private static final MinecraftInputSink SINK = new MinecraftInputSink();
    private static final ScriptRunner RUNNER = new ScriptRunner(SINK, new MinecraftWorldProbe());
    private static final ActionRecorder RECORDER = new ActionRecorder();
    private static final EditorSession SESSION = new EditorSession();

    private static String hudMessage;
    private static int hudMessageTicks;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "general")
        );
        openEditor = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.action_scheduler.open_editor", InputConstants.Type.KEYSYM, InputConstants.KEY_F6, category));
        runKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.action_scheduler.run", InputConstants.Type.KEYSYM, InputConstants.KEY_F7, category));
        recordKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.action_scheduler.record", InputConstants.Type.KEYSYM, InputConstants.KEY_F8, category));

        RUNNER.setListener(new ScriptRunner.Listener() {
            @Override
            public void onStopped(ScriptRunner.StopReason reason, String detail) {
                String key = switch (reason) {
                    case FINISHED -> "message.action_scheduler.run_finished";
                    case USER -> "message.action_scheduler.run_stopped";
                    case STOP_BLOCK -> "message.action_scheduler.run_stop_block";
                    case WORLD_LEFT -> "message.action_scheduler.run_world_left";
                    case ERROR -> "message.action_scheduler.run_error";
                    case SERVER_POLICY -> "message.action_scheduler.run_server_policy";
                };
                showHudMessage(I18n.get(key));
            }

            @Override
            public void onBlocked(com.ispepelitel.actionscheduler.model.BlockKind kind, String feature) {
                String name = I18n.get("block.action_scheduler." + kind.name().toLowerCase(java.util.Locale.ROOT));
                showHudMessage(ServerPolicy.OPT_IN.contains(feature)
                        ? I18n.get("message.action_scheduler.feature_needs_server", name)
                        : I18n.get("message.action_scheduler.feature_blocked", name));
            }
        });

        ClientTickEvents.START_CLIENT_TICK.register(ActionSchedulerClient::onStartTick);
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.CHAT.register(
                (message, signedMessage, sender, params, receptionTimestamp) -> {
                    Minecraft mc = Minecraft.getInstance();
                    // our own messages never trigger "When chat says" (a script answering itself would loop)
                    if (sender != null && mc.player != null && sender.id().equals(mc.player.getUUID())) return;
                    boolean privateMessage = params != null
                            && (params.chatType().is(net.minecraft.network.chat.ChatType.MSG_COMMAND_INCOMING)
                            || params.chatType().is(net.minecraft.network.chat.ChatType.TEAM_MSG_COMMAND_INCOMING));
                    RUNNER.onChat(message.getString(), privateMessage);
                });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return; // action bar text is not chat
            String text = message.getString();
            // servers that send chat as system lines echo our own message back: it must not trigger us
            if (MinecraftInputSink.isOwnEcho(text) || ChatHeuristics.isFromPlayer(text, Minecraft.getInstance())) return;
            RUNNER.onChat(text, ChatHeuristics.looksPrivate(text));
        });
        ClientTickEvents.END_CLIENT_TICK.register(ActionSchedulerClient::onEndTick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "status"), RunHud::render);
        ServerPolicy.register();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ServerPolicy.reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ServerPolicy.reset();
            RUNNER.stop(ScriptRunner.StopReason.WORLD_LEFT, null);
            keepRecordingAfterDisconnect();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            RUNNER.stop(ScriptRunner.StopReason.WORLD_LEFT, null);
            SESSION.autosave();
        });
    }

    private static void onStartTick(Minecraft mc) {
        if (RUNNER.isActive()) {
            if (mc.player == null || mc.level == null) {
                RUNNER.stop(ScriptRunner.StopReason.WORLD_LEFT, null);
            } else {
                MinecraftInputSink.trackContainer(mc.player);
                // Any open screen (pause menu, chat, inventory, the editor) pauses the run,
                // except a chest the script opened itself.
                boolean scriptChest = mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                        && MinecraftInputSink.containerExpected() && mc.player.containerMenu != mc.player.inventoryMenu;
                RUNNER.setPaused(mc.screen != null && !scriptChest);
                try {
                    RUNNER.tick();
                } catch (RuntimeException e) {
                    LOG.error("Script run failed", e);
                    RUNNER.stop(ScriptRunner.StopReason.ERROR, e.toString());
                }
            }
        }
        RECORDER.onStartTick(mc);
    }

    private static void onEndTick(Minecraft mc) {
        SINK.applyCamera(mc.player);
        RECORDER.onEndTick(mc);
        while (openEditor.consumeClick()) {
            if (mc.screen == null) openEditor(mc);
        }
        while (runKey.consumeClick()) {
            if (mc.screen == null) toggleRun(mc);
        }
        while (recordKey.consumeClick()) {
            if (mc.screen == null) toggleRecording(mc);
        }
        if (hudMessageTicks > 0 && --hudMessageTicks == 0) hudMessage = null;
    }

    public static void openEditor(Minecraft mc) {
        mc.setScreen(new EditorScreen(SESSION));
    }

    /**
     * Starts the current script. In "selected part" mode, the part holding the selected block runs.
     * Returns null on success or a translation key explaining the problem.
     */
    public static String startRun(Minecraft mc) {
        if (RECORDER.isActive()) return "message.action_scheduler.busy_recording";
        if (mc.player == null) return "message.action_scheduler.no_world";
        String onlyStack = null;
        if (SESSION.document().settings().repeatMode() == ScriptSettings.RepeatMode.SELECTED) {
            List<ActionBlock> sel = SESSION.selectedBlocks();
            if (sel.isEmpty()) return "message.action_scheduler.no_part_selected";
            BlockStack stack = StackOps.stackOf(SESSION.document(), sel.get(0));
            if (stack == null) return "message.action_scheduler.no_part_selected";
            onlyStack = stack.id();
        }
        return startRun(mc, onlyStack);
    }

    /** Runs one specific stack (context menu / inspector "run this part"). */
    public static String startRun(Minecraft mc, String onlyStackId) {
        if (RECORDER.isActive()) return "message.action_scheduler.busy_recording";
        if (mc.player == null) return "message.action_scheduler.no_world";
        SESSION.autosave();
        String error = RUNNER.start(SESSION.document(), onlyStackId, RUN_COUNTDOWN_TICKS);
        if (error == null) mc.setScreen(null);
        return error;
    }

    public static void stopRun() {
        RUNNER.stop(ScriptRunner.StopReason.USER, null);
    }

    private static void toggleRun(Minecraft mc) {
        if (RUNNER.isActive()) {
            stopRun();
            return;
        }
        String error = startRun(mc);
        if (error != null) showHudMessage(I18n.get(error));
    }

    public static String startRecording(Minecraft mc) {
        if (RUNNER.isActive()) return "message.action_scheduler.busy_running";
        if (mc.player == null) return "message.action_scheduler.no_world";
        RECORDER.start(RECORD_COUNTDOWN_TICKS);
        mc.setScreen(null);
        return null;
    }

    /** Stops recording and opens the editor with the recorded part. */
    public static void finishRecording(Minecraft mc) {
        Recording rec = RECORDER.stop();
        if (rec == null || rec.lengthTicks() < 2) {
            showHudMessage(I18n.get("message.action_scheduler.nothing_recorded"));
            return;
        }
        List<ActionBlock> blocks = RecordingCompressor.compress(rec, SESSION.document().settings());
        if (blocks.size() <= 1) {
            showHudMessage(I18n.get("message.action_scheduler.nothing_recorded"));
            return;
        }
        SESSION.addRecordedStack(blocks);
        SESSION.autosave();
        mc.setScreen(new EditorScreen(SESSION, I18n.get("message.action_scheduler.recorded",
                blocks.size(), RunHud.time(rec.lengthTicks()))));
    }

    /** Leaving the world while recording: turn what was recorded into blocks instead of losing it. */
    static void keepRecordingAfterDisconnect() {
        if (RECORDER.state() != ActionRecorder.State.RECORDING) {
            RECORDER.cancel();
            return;
        }
        Recording rec = RECORDER.stop();
        if (rec == null || rec.lengthTicks() < 2) return;
        List<ActionBlock> blocks = RecordingCompressor.compress(rec, SESSION.document().settings());
        if (blocks.size() <= 1) return;
        SESSION.addRecordedStack(blocks);
        SESSION.autosave();
        showHudMessage(I18n.get("message.action_scheduler.recorded", blocks.size(), RunHud.time(rec.lengthTicks())));
    }

    private static void toggleRecording(Minecraft mc) {
        if (RECORDER.isActive()) {
            if (RECORDER.state() == ActionRecorder.State.COUNTDOWN) {
                RECORDER.cancel();
                showHudMessage(I18n.get("message.action_scheduler.record_cancelled"));
            } else {
                finishRecording(mc);
            }
            return;
        }
        String error = startRecording(mc);
        if (error != null) showHudMessage(I18n.get(error));
    }

    public static void showHudMessage(String message) {
        hudMessage = message;
        hudMessageTicks = 60;
    }

    static String hudMessage() { return hudMessage; }

    public static ScriptRunner runner() { return RUNNER; }
    public static ActionRecorder recorder() { return RECORDER; }
    public static EditorSession session() { return SESSION; }

    public static KeyMapping openEditorKey() { return openEditor; }
    public static KeyMapping runKey() { return runKey; }
    public static KeyMapping recordKey() { return recordKey; }

    static String runKeyName() { return runKey == null ? "F7" : runKey.getTranslatedKeyMessage().getString(); }
    static String recordKeyName() { return recordKey == null ? "F8" : recordKey.getTranslatedKeyMessage().getString(); }
}
