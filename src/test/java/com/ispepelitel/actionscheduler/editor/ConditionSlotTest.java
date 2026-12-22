package com.ispepelitel.actionscheduler.editor;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.KeyNames;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.StackOps;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Condition blocks plugged into the slots of If / and / or / not. */
class ConditionSlotTest {
    static final BlockLabels LABELS = new BlockLabels(k -> k, KeyNames::shortName, b -> b);

    static BlockLayout layout(ScriptDocument d) {
        BlockLayout l = new BlockLayout(LABELS, s -> s.length() * 6);
        l.layout(d);
        return l;
    }

    @Test
    void nestedConditionSitsInsideHeaderAndWidensIt() {
        ScriptDocument d = new ScriptDocument();
        ActionBlock hat = ActionBlock.of(BlockKind.EVENT_START);
        ActionBlock ifb = ActionBlock.of(BlockKind.IF);
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(hat, ifb))));
        double emptyW = layout(d).box(ifb).w;

        ActionBlock and = ActionBlock.of(BlockKind.AND);
        ActionBlock ground = ActionBlock.of(BlockKind.COND_ON_GROUND);
        ActionBlock water = ActionBlock.of(BlockKind.COND_IN_WATER);
        and.slotA().add(ground);
        and.slotB().add(water);
        ifb.slotA().add(and);
        BlockLayout l = layout(d);
        BlockLayout.Box ib = l.box(ifb), ab = l.box(and), gb = l.box(ground);
        assertTrue(ib.w > emptyW, "header grows with the condition");
        assertNotNull(ab);
        assertTrue(ab.y >= ib.y && ab.y + ab.h <= ib.y + BlockLayout.HEADER_H, "condition fits in the header");
        assertTrue(gb.x > ab.x && gb.y > ab.y, "nested condition sits inside 'and'");
        assertEquals(BlockLayout.BOOL_H + BlockLayout.BOOL_NEST, ab.h, 1e-9);
        // clicking the nested condition picks the deepest block
        assertSame(ground, l.hit(gb.x + 3, gb.y + gb.h / 2).block);
        assertSame(and, l.hit(ab.x + 2, ab.y + ab.h / 2).block);
        assertEquals(1, StackOps.find(d, ground).sequence().size());
    }

    @Test
    void conditionSnapsIntoEmptySlotOnly() {
        ScriptDocument d = new ScriptDocument();
        ActionBlock hat = ActionBlock.of(BlockKind.EVENT_START);
        ActionBlock ifb = ActionBlock.of(BlockKind.IF);
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(hat, ifb))));
        BlockLayout l = layout(d);
        BlockLayout.Slot slot = l.slots().stream().filter(BlockLayout.Slot::condition).findFirst().orElseThrow();
        List<ActionBlock> cond = List.of(ActionBlock.of(BlockKind.COND_SNEAKING));
        BlockLayout.Snap snap = l.findSnap(d, cond, BlockLayout.BOOL_H, slot.x() + 3, slot.y() + 2, 30);
        assertNotNull(snap);
        assertSame(ifb.slotA(), snap.slot().sequence());
        // a command block never snaps into a condition slot, and a condition never into a stack
        BlockLayout.Snap cmd = l.findSnap(d, List.of(ActionBlock.of(BlockKind.WAIT)), 24, slot.x(), slot.y(), 30);
        assertTrue(cmd == null || !cmd.slot().condition());
        assertFalse(StackOps.canInsert(hat == null ? null : d.stacks().get(0).blocks(), 2, true, cond));
        ifb.slotA().add(cond.get(0));
        l = layout(d);
        assertNull(l.findSnap(d, List.of(ActionBlock.of(BlockKind.COND_IN_WATER)), BlockLayout.BOOL_H,
                slot.x(), slot.y(), 30), "slot is taken");
    }

    @Test
    void draggingConditionOutEmptiesSlot() {
        ScriptDocument d = new ScriptDocument();
        ActionBlock ifb = ActionBlock.of(BlockKind.IF);
        ActionBlock c = ActionBlock.of(BlockKind.COND_ON_GROUND);
        ifb.slotA().add(c);
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(ActionBlock.of(BlockKind.EVENT_START), ifb))));
        List<ActionBlock> tail = StackOps.detachTail(d, c);
        assertEquals(List.of(c), tail);
        assertTrue(ifb.slotA().isEmpty());
        assertEquals(1, d.stacks().size());
    }

    @Test
    void copyKeepsSlotsAndPasteSplitsConditionsIntoOwnStacks() {
        ActionBlock ifb = ActionBlock.of(BlockKind.IF);
        ActionBlock not = ActionBlock.of(BlockKind.NOT);
        not.slotA().add(ActionBlock.of(BlockKind.COND_IN_WATER));
        ifb.slotA().add(not);
        ActionBlock copy = ifb.copy(true);
        assertEquals(BlockKind.COND_IN_WATER, copy.slotA().get(0).slotA().get(0).kind());
        assertNotSame(ifb.slotA().get(0), copy.slotA().get(0));
        List<List<ActionBlock>> stacks = StackOps.splitIntoValidStacks(
                List.of(ActionBlock.of(BlockKind.WAIT), ActionBlock.of(BlockKind.COND_SNEAKING), ActionBlock.of(BlockKind.WAIT)));
        assertEquals(3, stacks.size());
    }

    @Test
    void labelsForConditions() {
        ActionBlock h = ActionBlock.of(BlockKind.COND_HEALTH_BELOW);
        assertEquals("health < 10", LABELS.plainText(h));
        assertEquals("_ and _", LABELS.plainText(ActionBlock.of(BlockKind.AND)));
    }
}
