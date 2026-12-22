package com.ispepelitel.actionscheduler.editor;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UndoHistoryTest {
    @Test
    void undoRedoRestoresDocuments() {
        UndoHistory h = new UndoHistory(10);
        ScriptDocument d = new ScriptDocument();
        h.record(d);
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(ActionBlock.of(BlockKind.WAIT)))));
        ScriptDocument before = h.undo(d);
        assertEquals(0, before.blockCount());
        ScriptDocument after = h.redo(before);
        assertEquals(1, after.blockCount());
        assertFalse(h.canRedo());
        assertTrue(h.canUndo());
    }

    @Test
    void limitDropsOldest() {
        UndoHistory h = new UndoHistory(3);
        ScriptDocument d = new ScriptDocument();
        for (int i = 0; i < 10; i++) h.record(d);
        assertEquals(3, h.undoSize());
    }

    @Test
    void newChangeClearsRedo() {
        UndoHistory h = new UndoHistory(10);
        ScriptDocument d = new ScriptDocument();
        h.record(d);
        ScriptDocument prev = h.undo(d);
        assertTrue(h.canRedo());
        h.record(prev);
        assertFalse(h.canRedo());
    }
}
