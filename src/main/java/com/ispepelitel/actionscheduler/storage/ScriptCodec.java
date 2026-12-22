package com.ispepelitel.actionscheduler.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** JSON encoding of scripts and of the copy/paste clipboard. Pure, no file IO. */
public final class ScriptCodec {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Gson COMPACT = new GsonBuilder().disableHtmlEscaping().create();
    private static final String CLIPBOARD_MARKER = "actionSchedulerClipboard";

    private ScriptCodec() {}

    public static String toJson(ScriptDocument document) {
        return GSON.toJson(document);
    }

    public static ScriptDocument fromJson(String json) throws IOException {
        try {
            ScriptDocument document = GSON.fromJson(json, ScriptDocument.class);
            if (document == null) throw new IOException("Empty script file");
            return document.normalize();
        } catch (JsonParseException | IllegalStateException e) {
            throw new IOException("Not a valid script: " + e.getMessage(), e);
        } catch (StackOverflowError e) {
            // absurdly deep nesting in a hand-made file: refuse it instead of crashing the game
            throw new IOException("Not a valid script: nested too deeply");
        }
    }

    /** Clipboard text that can be pasted into any editor instance (even in another world). */
    public static String clipboardToJson(List<BlockStack> stacks) {
        JsonObject root = new JsonObject();
        root.addProperty(CLIPBOARD_MARKER, 1);
        root.add("stacks", COMPACT.toJsonTree(stacks));
        return COMPACT.toJson(root);
    }

    /** Returns null when the text is not Action Scheduler clipboard content. */
    public static List<BlockStack> clipboardFromJson(String text) {
        if (text == null || !text.contains(CLIPBOARD_MARKER)) return null;
        try {
            JsonElement el = JsonParser.parseString(text);
            if (!el.isJsonObject() || !el.getAsJsonObject().has("stacks")) return null;
            ScriptDocument holder = new ScriptDocument();
            for (JsonElement s : el.getAsJsonObject().getAsJsonArray("stacks")) {
                BlockStack stack = GSON.fromJson(s, BlockStack.class);
                if (stack != null) holder.stacks().add(stack);
            }
            holder.normalize();
            return new ArrayList<>(holder.stacks());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
