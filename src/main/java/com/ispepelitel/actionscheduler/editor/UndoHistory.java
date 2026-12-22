package com.ispepelitel.actionscheduler.editor;

import com.ispepelitel.actionscheduler.model.ScriptDocument;

import java.util.ArrayDeque;
import java.util.Deque;

/** Snapshot-based undo/redo. Snapshots keep block ids, so selections survive undo. */
public final class UndoHistory {
    private final int limit;
    private final Deque<ScriptDocument> undo = new ArrayDeque<>();
    private final Deque<ScriptDocument> redo = new ArrayDeque<>();

    public UndoHistory(int limit) {
        this.limit = Math.max(1, limit);
    }

    /** Call before every change, with the document as it is before the change. */
    public void record(ScriptDocument before) {
        undo.push(before.copy());
        while (undo.size() > limit) undo.removeLast();
        redo.clear();
    }

    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }

    /** Returns the document to switch to, or null when there is nothing to undo. */
    public ScriptDocument undo(ScriptDocument current) {
        if (undo.isEmpty()) return null;
        redo.push(current.copy());
        return undo.pop();
    }

    public ScriptDocument redo(ScriptDocument current) {
        if (redo.isEmpty()) return null;
        undo.push(current.copy());
        return redo.pop();
    }

    /** Drops the latest snapshot and returns it (used to cancel an operation that already recorded). */
    public ScriptDocument popWithoutRedo() {
        return undo.isEmpty() ? null : undo.pop();
    }

    public void clear() {
        undo.clear();
        redo.clear();
    }

    public int undoSize() { return undo.size(); }
}
