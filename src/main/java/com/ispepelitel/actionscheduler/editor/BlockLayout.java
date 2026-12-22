package com.ispepelitel.actionscheduler.editor;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.StackOps;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * Computes where every block sits on the canvas (world units) and where dragged blocks may snap.
 * Pure: text width comes from a measuring function, so this runs in unit tests.
 */
public final class BlockLayout {
    public static final int HEADER_H = 24;
    public static final int PAD_X = 8;
    public static final int MIN_W = 92;
    public static final int INDENT = 16;
    public static final int INNER_MIN_H = 18;
    public static final int FOOTER_H = 12;
    public static final int HAT_BUMP = 9;
    public static final int PILL_PAD = 4;
    public static final int SEG_GAP = 5;
    /** Height of the "else" bar of IF_ELSE. */
    public static final int ELSE_H = 18;
    /** Height of a condition block without nested conditions; each nesting level adds {@link #BOOL_NEST}. */
    public static final int BOOL_H = 16;
    public static final int BOOL_NEST = 4;
    /** Horizontal padding of condition blocks (room for the pointed ends). */
    public static final int BOOL_PAD = 9;
    /** Width of an empty condition slot. */
    public static final int EMPTY_SLOT_W = 26;

    /** A laid-out block. {@code h} includes the inner area and footer of containers. */
    public static final class Box {
        public final ActionBlock block;
        public final BlockStack stack;
        public final List<ActionBlock> sequence;
        public final int index;
        public final boolean topLevel;
        public final int depth;
        public double x;
        public double y;
        public double w;
        public double h;
        public double innerH;
        /** IF_ELSE only: height of the else body (starts below the else bar). */
        public double elseInnerH;
        public final List<BlockLabels.Segment> segments;
        /** Width of each segment (pills include their padding). */
        public final double[] segmentWidths;
        /** For condition-slot segments ({a}, {b}): the box of the plugged-in condition, or null if empty. */
        public final Box[] slotBoxes;

        Box(ActionBlock block, BlockStack stack, List<ActionBlock> sequence, int index, boolean topLevel, int depth,
            List<BlockLabels.Segment> segments, double[] segmentWidths) {
            this.block = block;
            this.stack = stack;
            this.sequence = sequence;
            this.index = index;
            this.topLevel = topLevel;
            this.depth = depth;
            this.segments = segments;
            this.segmentWidths = segmentWidths;
            this.slotBoxes = new Box[segments.size()];
        }

        public boolean isBoolean() { return block.kind().isBoolean(); }

        /** Height of the header row (the whole block for condition blocks). */
        public double headerH() { return isBoolean() ? h : HEADER_H; }

        /** Left edge of segment {@code i}. */
        public double segmentX(int i) {
            double cx = x + (isBoolean() ? BOOL_PAD : PAD_X);
            for (int k = 0; k < i; k++) cx += segmentWidths[k] + SEG_GAP;
            return cx;
        }

        public boolean isContainer() { return block.kind().isContainer(); }
        public boolean hasElse() { return block.kind().hasElse(); }
        /** Top of the else bar (IF_ELSE). */
        public double elseBarY() { return y + HEADER_H + innerH; }
        public double bottom() { return y + h; }

        /** Hit test against the visible shape (header, arm and footer for containers). */
        public boolean hit(double px, double py) {
            if (px < x || py < y || py > y + h) return false;
            if (isBoolean()) return px <= x + w;
            if (!isContainer()) return px <= x + w;
            if (py <= y + HEADER_H) return px <= x + w;
            if (hasElse()) {
                double bar = elseBarY();
                if (py >= bar && py <= bar + ELSE_H) return px <= x + w;
                if (py >= bar + ELSE_H + elseInnerH) return px <= x + w;
                return px <= x + INDENT;
            }
            if (py >= y + HEADER_H + innerH) return px <= x + w;
            return px <= x + INDENT;
        }
    }

    /** A place where a group of blocks can be inserted. (x, y) is where the group's top-left would go. */
    public record Slot(BlockStack stack, List<ActionBlock> sequence, int index, boolean topLevel, double x, double y,
                       boolean condition) {
        public Slot(BlockStack stack, List<ActionBlock> sequence, int index, boolean topLevel, double x, double y) {
            this(stack, sequence, index, topLevel, x, y, false);
        }
    }

    private final BlockLabels labels;
    private final ToIntFunction<String> textWidth;

    private final Map<ActionBlock, Box> boxes = new IdentityHashMap<>();
    private final List<Box> drawOrder = new ArrayList<>();
    private final List<Slot> slots = new ArrayList<>();
    private final Map<BlockStack, double[]> stackBounds = new IdentityHashMap<>();

    public BlockLayout(BlockLabels labels, ToIntFunction<String> textWidth) {
        this.labels = labels;
        this.textWidth = textWidth;
    }

    public void layout(ScriptDocument doc) {
        boxes.clear();
        drawOrder.clear();
        slots.clear();
        stackBounds.clear();
        for (BlockStack stack : doc.stacks()) layoutStack(stack, true);
    }

    /** Lays out a single free-floating stack (drag preview), replacing anything laid out before. */
    public double[] layoutPreview(BlockStack stack) {
        boxes.clear();
        drawOrder.clear();
        slots.clear();
        stackBounds.clear();
        return layoutStack(stack, false);
    }

    /** Lays out one stack, adding to what is already laid out. */
    public double[] layoutStack(BlockStack stack, boolean collectSlots) {
        double[] bounds = {stack.x(), stack.y(), stack.x(), stack.y()};
        double bottom = layoutSequence(stack, stack.blocks(), true, 0, stack.x(), stack.y(), bounds, collectSlots);
        bounds[3] = Math.max(bounds[3], bottom);
        if (!stack.blocks().isEmpty() && stack.blocks().get(0).kind().isHat()) bounds[1] -= HAT_BUMP;
        stackBounds.put(stack, bounds);
        return bounds;
    }

    private double layoutSequence(BlockStack stack, List<ActionBlock> seq, boolean topLevel, int depth,
                                  double x, double y, double[] bounds, boolean collectSlots) {
        if (collectSlots) slots.add(new Slot(stack, seq, 0, topLevel, x, y));
        double cy = y;
        for (int i = 0; i < seq.size(); i++) {
            ActionBlock b = seq.get(i);
            Box box = measure(b, stack, seq, i, topLevel, depth);
            box.x = x;
            box.y = cy;
            boxes.put(b, box);
            drawOrder.add(box);
            placeSlots(box, stack, collectSlots);
            if (b.kind().isContainer()) {
                double innerTop = cy + HEADER_H;
                double innerBottom = layoutSequence(stack, b.children(), false, depth + 1, x + INDENT, innerTop,
                        bounds, collectSlots);
                box.innerH = Math.max(INNER_MIN_H, innerBottom - innerTop);
                box.h = HEADER_H + box.innerH + FOOTER_H;
                if (b.kind().hasElse()) {
                    double elseTop = innerTop + box.innerH + ELSE_H;
                    double elseBottom = layoutSequence(stack, b.elseChildren(), false, depth + 1, x + INDENT, elseTop,
                            bounds, collectSlots);
                    box.elseInnerH = Math.max(INNER_MIN_H, elseBottom - elseTop);
                    box.h += ELSE_H + box.elseInnerH;
                }
            } else if (!b.kind().isBoolean()) {
                box.h = HEADER_H;
            }
            bounds[2] = Math.max(bounds[2], box.x + box.w);
            cy += box.h;
            if (collectSlots && !b.kind().isBoolean()) slots.add(new Slot(stack, seq, i + 1, topLevel, x, cy));
        }
        return cy;
    }

    private Box measure(ActionBlock b, BlockStack stack, List<ActionBlock> seq, int index, boolean topLevel, int depth) {
        List<BlockLabels.Segment> segs = labels.segments(b);
        double[] widths = new double[segs.size()];
        boolean bool = b.kind().isBoolean();
        double w = (bool ? BOOL_PAD : PAD_X) * 2;
        Box[] children = new Box[segs.size()];
        double h = BOOL_H;
        for (int i = 0; i < segs.size(); i++) {
            BlockLabels.Segment s = segs.get(i);
            List<ActionBlock> slot = s.isValue() ? b.slot(s.param()) : null;
            if (slot != null) {
                if (slot.isEmpty()) {
                    widths[i] = EMPTY_SLOT_W;
                } else {
                    children[i] = measure(slot.get(0), stack, slot, 0, false, depth + 1);
                    widths[i] = children[i].w;
                    h = Math.max(h, children[i].h + BOOL_NEST);
                }
            } else {
                widths[i] = textWidth.applyAsInt(s.text()) + (s.isValue() ? PILL_PAD * 2 : 0);
            }
            w += widths[i];
            if (i > 0) w += SEG_GAP;
        }
        Box box = new Box(b, stack, seq, index, topLevel, depth, segs, widths);
        System.arraycopy(children, 0, box.slotBoxes, 0, children.length);
        box.w = bool ? w : Math.max(MIN_W, w);
        if (bool) box.h = h;
        return box;
    }

    /** Positions the conditions plugged into a block's slots (and records empty slots as drop targets). */
    private void placeSlots(Box box, BlockStack stack, boolean collectSlots) {
        double headerH = box.headerH();
        for (int i = 0; i < box.segments.size(); i++) {
            BlockLabels.Segment s = box.segments.get(i);
            List<ActionBlock> slot = s.isValue() ? box.block.slot(s.param()) : null;
            if (slot == null) continue;
            double sx = box.segmentX(i);
            Box child = box.slotBoxes[i];
            if (child == null) {
                if (collectSlots) {
                    slots.add(new Slot(stack, slot, 0, false, sx, box.y + (headerH - BOOL_H) / 2, true));
                }
                continue;
            }
            child.x = sx;
            child.y = box.y + (headerH - child.h) / 2;
            boxes.put(child.block, child);
            drawOrder.add(child);
            placeSlots(child, stack, collectSlots);
        }
    }

    /** Rectangle of an empty condition slot segment, for drawing: {x, y, w, h}. */
    public static double[] emptySlotRect(Box box, int segment) {
        double headerH = box.headerH();
        return new double[]{box.segmentX(segment), box.y + (headerH - BOOL_H) / 2, EMPTY_SLOT_W, BOOL_H};
    }

    public Box box(ActionBlock block) { return boxes.get(block); }
    public List<Box> drawOrder() { return drawOrder; }
    public List<Slot> slots() { return slots; }
    /** [minX, minY, maxX, maxY] of a stack, including a hat's bump. */
    public double[] bounds(BlockStack stack) { return stackBounds.get(stack); }

    /** Deepest block under the point, or null. */
    public Box hit(double wx, double wy) {
        // Draw order puts later stacks and nested blocks last, so the last hit is the top-most one.
        Box best = null;
        for (Box box : drawOrder) {
            if (box.hit(wx, wy)) best = box;
        }
        return best;
    }

    /**
     * Nearest valid snap position for a dragged group whose top-left is at (gx, gy), within
     * {@code radius} world units. Also offers "attach on top of a stack" positions.
     */
    public Snap findSnap(ScriptDocument doc, List<ActionBlock> group, double groupHeight, double gx, double gy,
                         double radius) {
        Snap best = null;
        double bestDist = radius;
        if (group.size() == 1 && group.get(0).kind().isBoolean()) {
            for (Slot slot : slots) {
                if (!slot.condition() || !StackOps.canInsertIntoSlot(slot.sequence(), group)) continue;
                double d = Math.hypot(slot.x() - gx, slot.y() - gy);
                if (d < bestDist) {
                    bestDist = d;
                    best = new Snap(slot, slot.x(), slot.y(), false);
                }
            }
            return best;
        }
        for (Slot slot : slots) {
            if (slot.condition()) continue;
            if (!StackOps.canInsert(slot.sequence(), slot.index(), slot.topLevel(), group)) continue;
            // Top-of-stack slots are offered through the "attach above" rule below.
            if (slot.topLevel() && slot.index() == 0 && !slot.sequence().isEmpty()) continue;
            double d = Math.hypot(slot.x() - gx, slot.y() - gy);
            if (d < bestDist) {
                bestDist = d;
                best = new Snap(slot, slot.x(), slot.y(), false);
            }
        }
        ActionBlock last = group.get(group.size() - 1);
        if (!last.kind().isCap()) {
            for (BlockStack stack : doc.stacks()) {
                if (stack.blocks().isEmpty()) continue;
                if (!StackOps.canInsert(stack.blocks(), 0, true, group)) continue;
                double sx = stack.x();
                double sy = stack.y() - groupHeight;
                double d = Math.hypot(sx - gx, sy - gy);
                if (d < bestDist) {
                    bestDist = d;
                    best = new Snap(new Slot(stack, stack.blocks(), 0, true, stack.x(), stack.y()), sx, sy, true);
                }
            }
        }
        return best;
    }

    /** A chosen snap: the slot, where the group will appear, and whether it attaches above a stack. */
    public record Snap(Slot slot, double x, double y, boolean above) {}

    /** Bounding box of all content, or null when empty. */
    public double[] contentBounds() {
        double[] r = null;
        for (double[] b : stackBounds.values()) {
            if (r == null) r = b.clone();
            else {
                r[0] = Math.min(r[0], b[0]);
                r[1] = Math.min(r[1], b[1]);
                r[2] = Math.max(r[2], b[2]);
                r[3] = Math.max(r[3], b[3]);
            }
        }
        return r;
    }
}
