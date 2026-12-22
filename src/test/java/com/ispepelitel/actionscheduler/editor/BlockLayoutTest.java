package com.ispepelitel.actionscheduler.editor;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.KeyNames;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BlockLayoutTest {
    static final BlockLabels LABELS = new BlockLabels(k -> k, KeyNames::shortName, b -> b);

    static BlockLayout layout(ScriptDocument d) {
        BlockLayout l = new BlockLayout(LABELS, s -> s.length() * 6);
        l.layout(d);
        return l;
    }

    @Test
    void labelsFromTemplates() {
        ActionBlock hold = ActionBlock.of(BlockKind.KEY_HOLD);
        hold.setNumber(1.5);
        assertEquals("Hold W for 1.5 s", LABELS.plainText(hold));
        ActionBlock turn = ActionBlock.of(BlockKind.CAMERA_TURN);
        assertEquals(4, LABELS.segments(turn).stream().filter(BlockLabels.Segment::isValue).count() + 1);
        assertEquals("90", BlockLabels.number(90.0));
        assertEquals("0.05", BlockLabels.number(0.05));
    }

    @Test
    void stackAndContainerGeometry() {
        ScriptDocument d = new ScriptDocument();
        ActionBlock hat = ActionBlock.of(BlockKind.EVENT_START), rep = ActionBlock.of(BlockKind.REPEAT),
                inner = ActionBlock.of(BlockKind.WAIT), after = ActionBlock.of(BlockKind.KEY_TAP);
        rep.children().add(inner);
        d.stacks().add(new BlockStack(100, 50, new ArrayList<>(List.of(hat, rep, after))));
        BlockLayout l = layout(d);
        assertEquals(50, l.box(hat).y, 1e-9);
        assertEquals(50 + BlockLayout.HEADER_H, l.box(rep).y, 1e-9);
        assertEquals(100 + BlockLayout.INDENT, l.box(inner).x, 1e-9);
        double repH = BlockLayout.HEADER_H * 2 + BlockLayout.FOOTER_H;
        assertEquals(repH, l.box(rep).h, 1e-9);
        assertEquals(l.box(rep).y + repH, l.box(after).y, 1e-9);
        // hit test: inner area of the C belongs to the inner block, the arm to the container
        BlockLayout.Box hitInner = l.hit(100 + BlockLayout.INDENT + 5, l.box(inner).y + 5);
        assertSame(inner, hitInner.block);
        assertSame(rep, l.hit(100 + 3, l.box(inner).y + 5).block);
        assertNull(l.hit(0, 0));
        // slots: top + after each of 3 top-level blocks + container body (2 slots)
        assertEquals(6, l.slots().size());
    }

    @Test
    void snapFindsNearestValidSlot() {
        ScriptDocument d = new ScriptDocument();
        ActionBlock hat = ActionBlock.of(BlockKind.EVENT_START), w = ActionBlock.of(BlockKind.WAIT);
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(hat, w))));
        BlockLayout l = layout(d);
        List<ActionBlock> group = List.of(ActionBlock.of(BlockKind.KEY_TAP));
        BlockLayout.Snap snap = l.findSnap(d, group, BlockLayout.HEADER_H, 3, 2 * BlockLayout.HEADER_H + 4, 20);
        assertNotNull(snap);
        assertEquals(2, snap.slot().index());
        assertNull(l.findSnap(d, group, BlockLayout.HEADER_H, 300, 300, 20));
        // a hat group cannot attach above a stack that already has a hat
        assertNull(l.findSnap(d, List.of(ActionBlock.of(BlockKind.EVENT_START)), BlockLayout.HEADER_H, 0, -BlockLayout.HEADER_H, 20));
    }

    @Test
    void attachAboveStack() {
        ScriptDocument d = new ScriptDocument();
        d.stacks().add(new BlockStack(0, 100, new ArrayList<>(List.of(ActionBlock.of(BlockKind.WAIT)))));
        BlockLayout l = layout(d);
        BlockLayout.Snap snap = l.findSnap(d, List.of(ActionBlock.of(BlockKind.EVENT_START)), BlockLayout.HEADER_H,
                1, 100 - BlockLayout.HEADER_H - 2, 20);
        assertNotNull(snap);
        assertTrue(snap.above());
        assertEquals(0, snap.slot().index());
    }

    @Test
    void dragPreviewDoesNotAccumulateCopies() {
        BlockLayout l = new BlockLayout(LABELS, x -> x.length() * 6);
        BlockStack drag = new BlockStack(0, 0, new ArrayList<>(List.of(ActionBlock.of(BlockKind.EVENT_START),
                ActionBlock.of(BlockKind.WAIT))));
        for (int frame = 0; frame < 50; frame++) {
            drag.setPosition(frame * 3, frame * 2);
            l.layoutPreview(drag);
        }
        assertEquals(2, l.drawOrder().size(), "only the current drag position may be drawn");
        assertEquals(147, l.drawOrder().get(0).x, 1e-9);
    }
}
