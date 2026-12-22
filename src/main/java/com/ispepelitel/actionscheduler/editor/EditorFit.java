package com.ispepelitel.actionscheduler.editor;

/**
 * How much smaller the editor is drawn so that it always gets at least {@link #MIN_WIDTH} × {@link #MIN_HEIGHT}
 * GUI pixels (palette + canvas + inspector). Prefers a whole number of screen pixels per editor pixel, so the
 * font stays sharp; only a really tiny window gets a fractional scale.
 */
public final class EditorFit {
    public static final int MIN_WIDTH = 640;
    public static final int MIN_HEIGHT = 360;

    private EditorFit() { }

    /**
     * @param framebufferW window width in screen pixels
     * @param framebufferH window height in screen pixels
     * @param guiScale     the game's current GUI scale (screen pixels per GUI pixel)
     * @return the factor to draw the editor with: 1 when it fits, smaller otherwise
     */
    public static double scale(int framebufferW, int framebufferH, int guiScale) {
        if (guiScale < 1 || framebufferW <= 0 || framebufferH <= 0) return 1.0;
        if (fits(framebufferW, framebufferH, guiScale)) return 1.0;
        for (int pixels = guiScale - 1; pixels >= 1; pixels--) {
            if (fits(framebufferW, framebufferH, pixels)) return pixels / (double) guiScale;
        }
        double fraction = Math.min(framebufferW / (double) MIN_WIDTH, framebufferH / (double) MIN_HEIGHT);
        return Math.max(0.25, fraction) / guiScale;
    }

    private static boolean fits(int w, int h, int pixelsPerUnit) {
        return w / (double) pixelsPerUnit >= MIN_WIDTH && h / (double) pixelsPerUnit >= MIN_HEIGHT;
    }
}
