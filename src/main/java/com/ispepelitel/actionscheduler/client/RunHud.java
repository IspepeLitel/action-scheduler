package com.ispepelitel.actionscheduler.client;

import com.ispepelitel.actionscheduler.runtime.ScriptRunner;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** Small status panel in the top-left corner while a script runs or a recording is going on. */
final class RunHud {
    private RunHud() {}

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        String say = MinecraftInputSink.sayText();
        if (say != null && !say.isEmpty() && !mc.options.hideGui) {
            int sw = Math.min(font.width(say), g.guiWidth() - 40);
            int sx = (g.guiWidth() - sw) / 2;
            int sy = g.guiHeight() - 78;
            g.fill(sx - 6, sy - 5, sx + sw + 6, sy + 12, 0xE0FFFFFF);
            g.fill(sx + sw / 2 - 3, sy + 12, sx + sw / 2 + 3, sy + 15, 0xE0FFFFFF);
            g.drawString(font, font.plainSubstrByWidth(say, sw), sx, sy, 0xFF1B1F27, false);
        }
        ScriptRunner runner = ActionSchedulerClient.runner();
        ActionRecorder recorder = ActionSchedulerClient.recorder();
        String line1 = null;
        String line2 = null;
        int accent = 0xFF4C9AFF;
        long now = System.currentTimeMillis();
        if (recorder.isActive()) {
            accent = 0xFFE5484D;
            String key = ActionSchedulerClient.recordKeyName();
            if (recorder.state() == ActionRecorder.State.COUNTDOWN) {
                line1 = I18n.get("hud.action_scheduler.record_countdown", (recorder.countdownTicks() + 19) / 20);
            } else {
                boolean blink = (now / 500) % 2 == 0;
                line1 = (blink ? "\u25cf " : "  ") + I18n.get("hud.action_scheduler.recording", time(recorder.lengthTicks()));
                if (recorder.isPaused()) line1 += "  " + I18n.get("hud.action_scheduler.paused");
            }
            line2 = I18n.get("hud.action_scheduler.stop_hint", key);
        } else if (runner.isActive()) {
            accent = 0xFF3FB950;
            String key = ActionSchedulerClient.runKeyName();
            if (runner.isCountingDown()) {
                line1 = I18n.get("hud.action_scheduler.run_countdown", runner.scriptName());
            } else {
                String cycles = runner.totalCycles() == 0
                        ? I18n.get("hud.action_scheduler.cycle_forever", runner.currentCycle())
                        : I18n.get("hud.action_scheduler.cycle", runner.currentCycle(), runner.totalCycles());
                line1 = "\u25b6 " + runner.scriptName() + "  " + time(runner.elapsedTicks()) + "  " + cycles;
                if (runner.isPaused()) line1 += "  " + I18n.get("hud.action_scheduler.paused");
            }
            line2 = I18n.get("hud.action_scheduler.stop_hint", key);
        } else if (ActionSchedulerClient.hudMessage() != null) {
            line1 = ActionSchedulerClient.hudMessage();
            accent = 0xFF8D9BAE;
        }
        if (line1 == null) return;
        int w = Math.max(font.width(line1), line2 == null ? 0 : font.width(line2)) + 14;
        int h = line2 == null ? 16 : 27;
        int x = 6;
        int y = 6;
        g.fill(x, y, x + w, y + h, 0xD0111720);
        g.fill(x, y, x + 2, y + h, accent);
        g.drawString(font, line1, x + 8, y + 4, 0xFFE7EDF5, false);
        if (line2 != null) g.drawString(font, line2, x + 8, y + 15, 0xFF8D9BAE, false);
    }

    static String time(long ticks) {
        long s = ticks / 20;
        return String.format("%d:%02d", s / 60, s % 60);
    }
}
