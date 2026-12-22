package com.ispepelitel.actionscheduler.model;

import java.util.Locale;

/**
 * Canonical key names are Minecraft's own ({@code key.keyboard.w}, {@code key.mouse.left}),
 * so they round-trip through {@code InputConstants.getKey(String)}.
 */
public final class KeyNames {
    public static final String MOUSE_LEFT = "key.mouse.left";
    public static final String MOUSE_RIGHT = "key.mouse.right";
    public static final String MOUSE_MIDDLE = "key.mouse.middle";

    private KeyNames() {}

    /** Accepts canonical names and the short 0.1.0 forms ("W", "SPACE"). */
    public static String normalizeKey(String raw) {
        if (raw == null || raw.isBlank()) return "key.keyboard.w";
        String s = raw.strip();
        if (s.startsWith("key.")) return s.toLowerCase(Locale.ROOT);
        String lower = s.toLowerCase(Locale.ROOT).replace(' ', '.').replace('_', '.');
        return switch (lower) {
            case "lmb", "mouse.left" -> MOUSE_LEFT;
            case "rmb", "mouse.right" -> MOUSE_RIGHT;
            case "mmb", "mouse.middle" -> MOUSE_MIDDLE;
            case "shift", "lshift" -> "key.keyboard.left.shift";
            case "ctrl", "control", "lctrl" -> "key.keyboard.left.control";
            case "alt", "lalt" -> "key.keyboard.left.alt";
            case "esc" -> "key.keyboard.escape";
            default -> "key.keyboard." + lower;
        };
    }

    public static String normalizeMouseButton(String raw) {
        if (raw == null) return "LEFT";
        String s = raw.strip().toUpperCase(Locale.ROOT);
        return switch (s) {
            case "RIGHT", "RMB", "KEY.MOUSE.RIGHT" -> "RIGHT";
            case "MIDDLE", "MMB", "KEY.MOUSE.MIDDLE" -> "MIDDLE";
            default -> "LEFT";
        };
    }

    /** MOUSE_CLICK value -> canonical key name. */
    public static String mouseButtonKey(String button) {
        return switch (normalizeMouseButton(button)) {
            case "RIGHT" -> MOUSE_RIGHT;
            case "MIDDLE" -> MOUSE_MIDDLE;
            default -> MOUSE_LEFT;
        };
    }

    /** Canonical mouse key -> MOUSE_CLICK value, or null for non-mouse keys. */
    public static String mouseButtonOf(String keyName) {
        if (MOUSE_LEFT.equals(keyName)) return "LEFT";
        if (MOUSE_RIGHT.equals(keyName)) return "RIGHT";
        if (MOUSE_MIDDLE.equals(keyName)) return "MIDDLE";
        return null;
    }

    public static boolean isMouse(String keyName) {
        return keyName != null && keyName.startsWith("key.mouse.");
    }

    /** Readable fallback used when Minecraft's localized key names are unavailable. */
    public static String shortName(String keyName) {
        if (keyName == null) return "?";
        if (MOUSE_LEFT.equals(keyName)) return "LMB";
        if (MOUSE_RIGHT.equals(keyName)) return "RMB";
        if (MOUSE_MIDDLE.equals(keyName)) return "MMB";
        String s = keyName;
        if (s.startsWith("key.keyboard.")) s = s.substring("key.keyboard.".length());
        else if (s.startsWith("key.mouse.")) s = "Mouse " + s.substring("key.mouse.".length());
        return s.replace('.', ' ').toUpperCase(Locale.ROOT);
    }
}
