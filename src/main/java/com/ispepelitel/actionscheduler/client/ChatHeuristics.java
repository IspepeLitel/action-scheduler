package com.ispepelitel.actionscheduler.client;

import java.util.Locale;

/**
 * Server plugins (Essentials and similar) deliver private messages as plain system text, so the
 * only way to tell them apart is how they look: "[Steve -> me] hi", "Steve whispers to you: hi"...
 */
final class ChatHeuristics {
    private ChatHeuristics() { }

    /**
     * True if a system chat line is the player's own public message in a usual chat format:
     * "<Name> text", "Name: text", "[Rank] Name: text", "Name » text".
     */
    static boolean isFromPlayer(String text, net.minecraft.client.Minecraft mc) {
        if (text == null || mc.player == null) return false;
        String name = mc.player.getGameProfile().name();
        if (name == null || name.isEmpty()) return false;
        String t = text.strip();
        if (t.startsWith("<" + name + ">")) return true;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(?:\\[[^\\]]{1,24}\\]\\s*)*" + java.util.regex.Pattern.quote(name) + "\\s*(?::|»|>>|->)\\s")
                .matcher(t);
        return m.find();
    }

    static boolean looksPrivate(String text) {
        if (text == null) return false;
        String t = text.toLowerCase(Locale.ROOT);
        return t.contains("whispers to you") || t.contains("шепчет вам") || t.contains("шепчет тебе")
                || t.contains("-> me]") || t.contains("-> me ") || t.contains("-> you") || t.contains("-> я]")
                || t.contains("-> вам") || t.contains("-> тебе") || t.contains("-> мне")
                || t.startsWith("[msg]") || t.startsWith("[pm]") || t.startsWith("[лс]")
                || t.startsWith("pm from") || t.startsWith("лс от") || t.contains("сообщение от");
    }
}
