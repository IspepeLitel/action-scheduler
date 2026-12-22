package com.ispepelitel.actionscheduler.model;

import java.util.ArrayList;
import java.util.List;

/** A whole script: named, a set of stacks on the canvas, and playback settings. */
public final class ScriptDocument {
    public static final int FORMAT_VERSION = 2;

    private int version = FORMAT_VERSION;
    private String name = "New script";
    private List<BlockStack> stacks = new ArrayList<>();
    private ScriptSettings settings = new ScriptSettings();
    /** File under scripts/ this document was opened from or last saved to (null for a new script). */
    private String sourceFile;
    /** 0.1.0 format: free-floating blocks. Migrated into {@link #stacks} on load, then cleared. */
    private List<ActionBlock> blocks;

    public ScriptDocument() {
    }

    public ScriptDocument copy() {
        ScriptDocument c = new ScriptDocument();
        c.name = name;
        c.sourceFile = sourceFile;
        c.settings = settings.copy();
        for (BlockStack s : stacks) c.stacks.add(s.copy(false));
        return c;
    }

    /**
     * Upgrades legacy content and repairs anything a hand-edited or partially written file
     * may contain. Safe to call more than once.
     */
    public ScriptDocument normalize() {
        if (name == null || name.isBlank()) name = "New script";
        if (settings == null) settings = new ScriptSettings();
        settings.normalize();
        if (stacks == null) stacks = new ArrayList<>();
        if (blocks != null) {
            migrateLegacyBlocks(blocks);
            blocks = null;
        }
        stacks.removeIf(s -> s == null || !s.normalize());
        version = FORMAT_VERSION;
        return this;
    }

    /** 0.1.0 height of a block, used to recognise blocks the player placed one under another. */
    private static final double LEGACY_BLOCK_H = 30;

    /**
     * 0.1.0 had no connections: every block floated freely at x/y. Blocks placed in a column
     * (same x, each just under the previous one) are re-joined into one stack, so a
     * "When started" with blocks under it still runs as one part.
     */
    private void migrateLegacyBlocks(List<ActionBlock> legacy) {
        List<ActionBlock> sorted = new ArrayList<>();
        for (ActionBlock b : legacy) if (b != null && b.kind() != null) sorted.add(b);
        sorted.sort((a, b) -> Double.compare(legacyY(a), legacyY(b)));
        List<BlockStack> chains = new ArrayList<>();
        List<double[]> tails = new ArrayList<>(); // x, y of each chain's last block
        for (ActionBlock b : sorted) {
            double bx = legacyX(b);
            double by = legacyY(b);
            b.clearLegacyPosition();
            int target = -1;
            for (int i = 0; i < chains.size(); i++) {
                double[] t = tails.get(i);
                double gap = by - t[1];
                if (Math.abs(bx - t[0]) <= 10 && gap >= LEGACY_BLOCK_H - 8 && gap <= LEGACY_BLOCK_H + 10
                        && StackOps.canInsert(chains.get(i).blocks(), chains.get(i).blocks().size(), true, List.of(b))) {
                    target = i;
                    break;
                }
            }
            if (target >= 0) {
                chains.get(target).blocks().add(b);
                tails.get(target)[0] = bx;
                tails.get(target)[1] = by;
            } else {
                chains.add(new BlockStack(bx, by, List.of(b)));
                tails.add(new double[]{bx, by});
            }
        }
        stacks.addAll(chains);
    }

    private static double legacyX(ActionBlock b) { return b.legacyX() == null ? 0 : b.legacyX(); }
    private static double legacyY(ActionBlock b) { return b.legacyY() == null ? 0 : b.legacyY(); }

    public String sourceFile() { return sourceFile; }
    public void setSourceFile(String sourceFile) { this.sourceFile = sourceFile; }

    public int version() { return version; }
    public String name() { return name; }
    public void setName(String name) { this.name = name == null || name.isBlank() ? "New script" : name.strip(); }
    public List<BlockStack> stacks() { return stacks; }
    public ScriptSettings settings() { return settings; }

    public int blockCount() {
        int[] n = {0};
        StackOps.forEachBlock(this, (b, seq) -> n[0]++);
        return n[0];
    }
}
