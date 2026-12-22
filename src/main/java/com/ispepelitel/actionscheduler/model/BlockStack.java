package com.ispepelitel.actionscheduler.model;

import java.util.ArrayList;
import java.util.List;

/** A vertical chain of snapped blocks placed somewhere on the infinite canvas. */
public final class BlockStack {
    private String id;
    private double x;
    private double y;
    private List<ActionBlock> blocks = new ArrayList<>();

    private BlockStack() {
    }

    public BlockStack(double x, double y) {
        this.id = ActionBlock.newId();
        this.x = x;
        this.y = y;
    }

    public BlockStack(double x, double y, List<ActionBlock> blocks) {
        this(x, y);
        this.blocks.addAll(blocks);
    }

    public BlockStack copy(boolean freshIds) {
        BlockStack c = new BlockStack(x, y);
        if (!freshIds) c.id = id;
        for (ActionBlock b : blocks) c.blocks.add(b.copy(freshIds));
        return c;
    }

    boolean normalize() {
        if (id == null || id.isEmpty()) id = ActionBlock.newId();
        if (blocks == null) blocks = new ArrayList<>();
        blocks.removeIf(b -> b == null || !b.normalize());
        if (!Double.isFinite(x)) x = 0;
        if (!Double.isFinite(y)) y = 0;
        return !blocks.isEmpty();
    }

    public String id() { return id; }
    public double x() { return x; }
    public double y() { return y; }
    public void setPosition(double x, double y) { this.x = x; this.y = y; }
    public List<ActionBlock> blocks() { return blocks; }

    public boolean startsWithHat() {
        return !blocks.isEmpty() && blocks.get(0).kind().isHat();
    }
}
