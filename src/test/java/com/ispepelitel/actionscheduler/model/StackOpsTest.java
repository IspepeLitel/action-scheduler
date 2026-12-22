package com.ispepelitel.actionscheduler.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StackOpsTest {
    static ActionBlock b(BlockKind k) { return ActionBlock.of(k); }

    @Test
    void hatOnlyOnTopOfStack() {
        List<ActionBlock> seq = new ArrayList<>(List.of(b(BlockKind.WAIT)));
        assertTrue(StackOps.canInsert(seq, 0, true, List.of(b(BlockKind.EVENT_START))));
        assertFalse(StackOps.canInsert(seq, 1, true, List.of(b(BlockKind.EVENT_START))));
        assertFalse(StackOps.canInsert(seq, 0, false, List.of(b(BlockKind.EVENT_START))), "no hats inside containers");
        List<ActionBlock> withHat = new ArrayList<>(List.of(b(BlockKind.EVENT_START)));
        assertFalse(StackOps.canInsert(withHat, 0, true, List.of(b(BlockKind.WAIT))), "nothing above a hat");
        assertTrue(StackOps.canInsert(withHat, 1, true, List.of(b(BlockKind.WAIT))));
    }

    @Test
    void capRules() {
        List<ActionBlock> seq = new ArrayList<>(List.of(b(BlockKind.WAIT), b(BlockKind.STOP)));
        assertFalse(StackOps.canInsert(seq, 2, true, List.of(b(BlockKind.WAIT))), "nothing below STOP");
        assertTrue(StackOps.canInsert(seq, 1, true, List.of(b(BlockKind.WAIT))));
        List<ActionBlock> two = new ArrayList<>(List.of(b(BlockKind.WAIT), b(BlockKind.WAIT)));
        assertFalse(StackOps.canInsert(two, 1, true, List.of(b(BlockKind.REPEAT_FOREVER))), "forever must be last");
        assertTrue(StackOps.canInsert(two, 2, true, List.of(b(BlockKind.REPEAT_FOREVER))));
    }

    @Test
    void detachTailAndDelete() {
        ScriptDocument doc = new ScriptDocument();
        ActionBlock a = b(BlockKind.EVENT_START), w = b(BlockKind.WAIT), t = b(BlockKind.KEY_TAP), rep = b(BlockKind.REPEAT);
        ActionBlock inner = b(BlockKind.KEY_HOLD);
        rep.children().add(inner);
        doc.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(a, w, t, rep))));
        assertEquals(5, doc.blockCount());
        StackOps.Location loc = StackOps.find(doc, inner);
        assertSame(rep, loc.container());
        List<ActionBlock> tail = StackOps.detachTail(doc, t);
        assertEquals(List.of(t, rep), tail);
        assertEquals(2, doc.blockCount());
        assertTrue(StackOps.deleteBlock(doc, a));
        assertEquals(1, doc.stacks().get(0).blocks().size());
        StackOps.deleteBlock(doc, w);
        assertTrue(doc.stacks().isEmpty(), "empty stack removed");
    }

    @Test
    void consecutiveRunsKeepNeighboursTogether() {
        ScriptDocument doc = new ScriptDocument();
        ActionBlock a = b(BlockKind.WAIT), c = b(BlockKind.KEY_TAP), d = b(BlockKind.WAIT), e = b(BlockKind.KEY_TAP);
        doc.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(a, c, d, e))));
        List<List<ActionBlock>> runs = StackOps.consecutiveRuns(doc, List.of(e, a, c));
        assertEquals(2, runs.size());
        assertEquals(List.of(a, c), runs.get(0));
        assertEquals(List.of(e), runs.get(1));
    }

    @Test
    void outermostSkipsNestedSelection() {
        ScriptDocument doc = new ScriptDocument();
        ActionBlock rep = b(BlockKind.REPEAT), inner = b(BlockKind.WAIT);
        rep.children().add(inner);
        doc.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(rep))));
        assertEquals(List.of(rep), StackOps.outermost(doc, List.of(inner, rep)));
        assertEquals(1, StackOps.deleteAll(doc, List.of(inner, rep)));
        assertTrue(doc.stacks().isEmpty());
    }

    @Test
    void splitIntoValidStacks() {
        List<List<ActionBlock>> parts = StackOps.splitIntoValidStacks(List.of(b(BlockKind.WAIT), b(BlockKind.STOP),
                b(BlockKind.EVENT_START), b(BlockKind.WAIT)));
        assertEquals(2, parts.size());
        assertEquals(2, parts.get(0).size());
        assertEquals(BlockKind.EVENT_START, parts.get(1).get(0).kind());
    }

    @Test
    void keyNames() {
        assertEquals("key.keyboard.w", KeyNames.normalizeKey("W"));
        assertEquals("key.keyboard.space", KeyNames.normalizeKey("space"));
        assertEquals("key.mouse.left", KeyNames.normalizeKey("LMB"));
        assertEquals("key.keyboard.left.shift", KeyNames.normalizeKey("shift"));
        assertEquals("RIGHT", KeyNames.normalizeMouseButton("rmb"));
        assertEquals("key.mouse.middle", KeyNames.mouseButtonKey("MIDDLE"));
        assertEquals("W", KeyNames.shortName("key.keyboard.w"));
        assertEquals("LEFT SHIFT", KeyNames.shortName("key.keyboard.left.shift"));
    }
}
