package com.ispepelitel.actionscheduler.runtime;

import java.util.Locale;

/**
 * How a block's item text matches an item id: "minecraft:diamond_pickaxe" (exact id),
 * "diamond_pickaxe" (exact path) or "pickaxe" (part of the path).
 */
public final class ItemMatch {
    private ItemMatch() { }

    public static boolean matches(String itemId, String query) {
        if (itemId == null || itemId.isEmpty()) return false;
        String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (q.isEmpty()) return true;
        String id = itemId.toLowerCase(Locale.ROOT);
        if (q.indexOf(':') >= 0) return id.equals(q);
        String path = id.substring(id.indexOf(':') + 1);
        return path.contains(q);
    }

    /** Better matches first: exact id/path beats a partial match. */
    public static int score(String itemId, String query) {
        if (!matches(itemId, query)) return -1;
        String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
        String id = itemId.toLowerCase(Locale.ROOT);
        String path = id.substring(id.indexOf(':') + 1);
        return id.equals(q) || path.equals(q) ? 2 : 1;
    }
}
