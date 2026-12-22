package com.ispepelitel.actionscheduler.client;

import java.util.Locale;

/**
 * Server plugins (Essentials and similar) deliver private messages as plain system text, so the
 * only way to tell them apart is how they look: "[Steve -> me] hi", "Steve whispers to you: hi"...
 */
final class ChatHeuristics {
    private ChatHeuristics() { }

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
