package com.ispepelitel.actionscheduler.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** Pure tree operations on a {@link ScriptDocument}. No rendering, no Minecraft. */
public final class StackOps {
    private StackOps() {}

    /** Where a block lives: the sequence holding it, its index, its stack and its container (if nested). */
    public record Location(BlockStack stack, List<ActionBlock> sequence, int index, ActionBlock container) {
        public boolean topLevel() { return container == null; }
    }

    public static void forEachBlock(ScriptDocument doc, BiConsumer<ActionBlock, List<ActionBlock>> visitor) {
        for (BlockStack stack : doc.stacks()) forEachBlock(stack.blocks(), visitor);
    }

    public static void forEachBlock(List<ActionBlock> seq, BiConsumer<ActionBlock, List<ActionBlock>> visitor) {
        for (ActionBlock b : seq) {
            visitor.accept(b, seq);
            if (!b.children().isEmpty()) forEachBlock(b.children(), visitor);
            if (!b.elseChildren().isEmpty()) forEachBlock(b.elseChildren(), visitor);
            if (!b.slotA().isEmpty()) forEachBlock(b.slotA(), visitor);
            if (!b.slotB().isEmpty()) forEachBlock(b.slotB(), visitor);
        }
    }

    public static Location find(ScriptDocument doc, ActionBlock target) {
        for (BlockStack stack : doc.stacks()) {
            Location loc = find(stack, stack.blocks(), null, target);
            if (loc != null) return loc;
        }
        return null;
    }

    private static Location find(BlockStack stack, List<ActionBlock> seq, ActionBlock container, ActionBlock target) {
        for (int i = 0; i < seq.size(); i++) {
            ActionBlock b = seq.get(i);
            if (b == target) return new Location(stack, seq, i, container);
            if (!b.children().isEmpty()) {
                Location inner = find(stack, b.children(), b, target);
                if (inner != null) return inner;
            }
            if (!b.elseChildren().isEmpty()) {
                Location inner = find(stack, b.elseChildren(), b, target);
                if (inner != null) return inner;
            }
            for (List<ActionBlock> slot : List.of(b.slotA(), b.slotB())) {
                if (slot.isEmpty()) continue;
                Location inner = find(stack, slot, b, target);
                if (inner != null) return inner;
            }
        }
        return null;
    }

    public static ActionBlock findById(ScriptDocument doc, String id) {
        ActionBlock[] found = {null};
        forEachBlock(doc, (b, seq) -> { if (found[0] == null && b.id().equals(id)) found[0] = b; });
        return found[0];
    }

    public static BlockStack stackOf(ScriptDocument doc, ActionBlock block) {
        Location loc = find(doc, block);
        return loc == null ? null : loc.stack();
    }

    /** True if {@code inner} is {@code outer} or nested anywhere inside it. */
    public static boolean contains(ActionBlock outer, ActionBlock inner) {
        if (outer == inner) return true;
        for (ActionBlock c : outer.children()) if (contains(c, inner)) return true;
        for (ActionBlock c : outer.elseChildren()) if (contains(c, inner)) return true;
        for (ActionBlock c : outer.slotA()) if (contains(c, inner)) return true;
        for (ActionBlock c : outer.slotB()) if (contains(c, inner)) return true;
        return false;
    }

    /**
     * Scratch drag semantics: removes {@code block} and every block after it in the same
     * sequence, returning them in order. Empty stacks are removed from the document.
     */
    public static List<ActionBlock> detachTail(ScriptDocument doc, ActionBlock block) {
        Location loc = find(doc, block);
        if (loc == null) return List.of();
        List<ActionBlock> tail = new ArrayList<>(loc.sequence().subList(loc.index(), loc.sequence().size()));
        loc.sequence().subList(loc.index(), loc.sequence().size()).clear();
        if (loc.stack().blocks().isEmpty()) doc.stacks().remove(loc.stack());
        return tail;
    }

    /**
     * Deletes one block (with its inner blocks). Blocks below it close the gap, like Scratch's delete.
     */
    public static boolean deleteBlock(ScriptDocument doc, ActionBlock block) {
        Location loc = find(doc, block);
        if (loc == null) return false;
        loc.sequence().remove(loc.index());
        if (loc.stack().blocks().isEmpty()) doc.stacks().remove(loc.stack());
        else if (loc.topLevel() && loc.index() == 0 && block.kind().isHat()) {
            // Stack lost its hat: nothing else to fix, it simply becomes a loose stack.
        }
        return true;
    }

    /** Deletes every block in the collection. Blocks nested inside another deleted block are skipped. */
    public static int deleteAll(ScriptDocument doc, Collection<ActionBlock> blocks) {
        int n = 0;
        for (ActionBlock b : outermost(doc, blocks)) if (deleteBlock(doc, b)) n++;
        return n;
    }

    /** Filters out blocks that are nested inside another block of the same collection. */
    public static List<ActionBlock> outermost(ScriptDocument doc, Collection<ActionBlock> blocks) {
        List<ActionBlock> result = new ArrayList<>();
        for (ActionBlock b : blocks) {
            boolean nested = false;
            for (ActionBlock other : blocks) {
                if (other != b && contains(other, b)) { nested = true; break; }
            }
            if (!nested) result.add(b);
        }
        return result;
    }

    /**
     * Checks Scratch connection rules for inserting {@code group} into {@code seq} at {@code index}.
     * {@code topLevel} is true when {@code seq} is a stack's own sequence (not a container body).
     */
    public static boolean canInsert(List<ActionBlock> seq, int index, boolean topLevel, List<ActionBlock> group) {
        if (group.isEmpty() || index < 0 || index > seq.size()) return false;
        // Condition blocks only go into condition slots (see canInsertIntoSlot) or float alone.
        for (ActionBlock b : group) if (b.kind().isBoolean()) return false;
        if (!seq.isEmpty() && seq.get(0).kind().isBoolean()) return false;
        ActionBlock first = group.get(0);
        ActionBlock last = group.get(group.size() - 1);
        for (int i = 1; i < group.size(); i++) if (group.get(i).kind().isHat()) return false;
        for (int i = 0; i < group.size() - 1; i++) if (group.get(i).kind().isCap()) return false;
        if (first.kind().isHat()) {
            // A hat can only go on top of a stack that does not already have one,
            // and a group ending in a cap cannot have blocks below it.
            if (!topLevel || index != 0) return false;
            if (seq.isEmpty()) return true;
            return !seq.get(0).kind().isHat() && !last.kind().isCap();
        }
        if (index > 0 && seq.get(index - 1).kind().isCap()) return false;
        if (topLevel && index == 0 && !seq.isEmpty() && seq.get(0).kind().isHat()) return false;
        if (last.kind().isCap() && index < seq.size()) return false;
        return true;
    }

    /** A condition slot takes exactly one condition block, and only while it is empty. */
    public static boolean canInsertIntoSlot(List<ActionBlock> slot, List<ActionBlock> group) {
        return slot.isEmpty() && group.size() == 1 && group.get(0).kind().isBoolean();
    }

    public static void insert(List<ActionBlock> seq, int index, List<ActionBlock> group) {
        seq.addAll(Math.max(0, Math.min(index, seq.size())), group);
    }

    public static List<ActionBlock> deepCopy(List<ActionBlock> blocks, boolean freshIds) {
        List<ActionBlock> out = new ArrayList<>(blocks.size());
        for (ActionBlock b : blocks) out.add(b.copy(freshIds));
        return out;
    }

    /**
     * Groups the selected blocks into runs of consecutive siblings (outermost only), so copying
     * "Tap W, Wait 1" from one stack pastes them still connected.
     */
    public static List<List<ActionBlock>> consecutiveRuns(ScriptDocument doc, Collection<ActionBlock> selection) {
        List<ActionBlock> outer = outermost(doc, selection);
        Map<List<ActionBlock>, List<Integer>> bySeq = new IdentityHashMap<>();
        List<List<ActionBlock>> seqOrder = new ArrayList<>();
        for (ActionBlock b : outer) {
            Location loc = find(doc, b);
            if (loc == null) continue;
            List<Integer> idx = bySeq.get(loc.sequence());
            if (idx == null) {
                idx = new ArrayList<>();
                bySeq.put(loc.sequence(), idx);
                seqOrder.add(loc.sequence());
            }
            idx.add(loc.index());
        }
        List<List<ActionBlock>> runs = new ArrayList<>();
        for (List<ActionBlock> seq : seqOrder) {
            List<Integer> idx = bySeq.get(seq);
            idx.sort(Integer::compare);
            List<ActionBlock> run = new ArrayList<>();
            int prev = -2;
            for (int i : idx) {
                if (i != prev + 1 && !run.isEmpty()) {
                    runs.add(run);
                    run = new ArrayList<>();
                }
                run.add(seq.get(i));
                prev = i;
            }
            if (!run.isEmpty()) runs.add(run);
        }
        return runs;
    }

    /** Splits a run so it obeys connection rules: hats start new runs, caps end them. */
    public static List<List<ActionBlock>> splitIntoValidStacks(List<ActionBlock> run) {
        List<List<ActionBlock>> out = new ArrayList<>();
        List<ActionBlock> cur = new ArrayList<>();
        for (ActionBlock b : run) {
            if (b.kind().isBoolean()) {
                if (!cur.isEmpty()) out.add(cur);
                out.add(new ArrayList<>(List.of(b)));
                cur = new ArrayList<>();
                continue;
            }
            if (b.kind().isHat() && !cur.isEmpty()) {
                out.add(cur);
                cur = new ArrayList<>();
            }
            cur.add(b);
            if (b.kind().isCap()) {
                out.add(cur);
                cur = new ArrayList<>();
            }
        }
        if (!cur.isEmpty()) out.add(cur);
        return out;
    }
}
