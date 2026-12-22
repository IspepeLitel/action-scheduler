package com.ispepelitel.actionscheduler.editor;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;

import java.util.function.Consumer;

/** Minimal single-line text input drawn by the editor itself (keeps the dark look consistent). */
final class TextField {
    enum Result { HANDLED, COMMIT, CANCEL, IGNORED }

    final String id;
    final boolean numeric;
    final int maxLength;
    final Consumer<String> onCommit;
    String text;
    /** First typed character replaces the whole text (like a selected field). */
    boolean replaceOnType = true;

    TextField(String id, String text, boolean numeric, int maxLength, Consumer<String> onCommit) {
        this.id = id;
        this.text = text == null ? "" : text;
        this.numeric = numeric;
        this.maxLength = maxLength;
        this.onCommit = onCommit;
    }

    boolean charTyped(int codepoint) {
        if (codepoint < 32 || codepoint == 127) return false;
        if (numeric && !(Character.isDigit(codepoint) || codepoint == '.' || codepoint == ',' || codepoint == '-')) {
            return true;
        }
        if (replaceOnType) {
            text = "";
            replaceOnType = false;
        }
        if (text.codePointCount(0, text.length()) >= maxLength) return true;
        text += numeric && codepoint == ',' ? "." : new String(Character.toChars(codepoint));
        return true;
    }

    Result keyPressed(KeyEvent event, String clipboard) {
        int key = event.key();
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_TAB) {
            return Result.COMMIT;
        }
        if (key == InputConstants.KEY_ESCAPE) return Result.CANCEL;
        if (key == InputConstants.KEY_BACKSPACE) {
            if (replaceOnType) {
                text = "";
                replaceOnType = false;
            } else if (!text.isEmpty()) {
                int cut = text.offsetByCodePoints(text.length(), -1);
                text = text.substring(0, cut);
            }
            return Result.HANDLED;
        }
        if (event.isSelectAll()) {
            replaceOnType = true;
            return Result.HANDLED;
        }
        if (event.isPaste() && clipboard != null) {
            if (replaceOnType) {
                text = "";
                replaceOnType = false;
            }
            String clean = clipboard.replaceAll("[\\r\\n\\t]", " ");
            for (int i = 0; i < clean.length(); ) {
                int cp = clean.codePointAt(i);
                charTyped(cp);
                i += Character.charCount(cp);
            }
            return Result.HANDLED;
        }
        return Result.HANDLED; // swallow everything else while typing
    }

    void commit() {
        onCommit.accept(text);
    }

    /** Parses a number field; returns NaN when the text is not a number. */
    static double parseNumber(String text) {
        try {
            String t = text.strip().replace(',', '.');
            if (t.isEmpty() || t.equals("-") || t.equals(".")) return Double.NaN;
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
