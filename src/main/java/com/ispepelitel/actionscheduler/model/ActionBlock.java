package com.ispepelitel.actionscheduler.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * UI-independent node in a visual script.
 *
 * <p>Parameters by kind:</p>
 * <ul>
 *   <li>{@code value}: key name ({@code key.keyboard.w}, {@code key.mouse.left}) for key blocks,
 *       {@code LEFT/RIGHT/MIDDLE} for {@link BlockKind#MOUSE_CLICK}.</li>
 *   <li>{@code number}: seconds for WAIT / KEY_HOLD, yaw degrees for camera blocks.</li>
 *   <li>{@code number2}: pitch degrees for camera blocks.</li>
 *   <li>{@code duration}: seconds a CAMERA_TURN takes (0 = instant).</li>
 *   <li>{@code repeatCount}: iterations for REPEAT.</li>
 *   <li>{@code children}: inner sequence of container blocks.</li>
 * </ul>
 */
public final class ActionBlock {
    /** "Put item into offhand" never reacts faster than this (seconds). */
    public static final double MIN_REACTION_SECONDS = 0.2;
    public static final double MAX_SECONDS = 3600;
    public static final int MAX_REPEAT = 100_000;

    private String id;
    private BlockKind kind;
    /** Only present in 0.1.0 files, where every block was free-floating. Cleared by migration. */
    private Double x;
    private Double y;
    private String value;
    private double number;
    private double number2;
    private double duration;
    private int repeatCount = 3;
    private List<ActionBlock> children = new ArrayList<>();
    /** Second body of IF_ELSE ("else" branch). */
    private List<ActionBlock> elseChildren = new ArrayList<>();
    /** Z coordinate for CAMERA_LOOK_AT (number = X, number2 = Y). */
    private double number3;
    /**
     * What a condition block checks (set from its kind). Hosts (IF...) only carry one in 0.3.0
     * files; {@link #normalize()} moves it into a condition block in {@link #slotA}.
     */
    private Condition condition;
    /** Condition slots: at most one boolean block each. {@code slotB} is the right side of AND / OR. */
    private List<ActionBlock> slotA = new ArrayList<>();
    private List<ActionBlock> slotB = new ArrayList<>();

    /** Used by Gson so field initializers run for fields missing in the file. */
    private ActionBlock() {
    }

    public ActionBlock(BlockKind kind) {
        this.id = newId();
        this.kind = kind;
        this.value = defaultValue(kind);
        this.number = defaultNumber(kind);
        this.number2 = 0;
        this.duration = kind == BlockKind.CAMERA_TURN || kind == BlockKind.CAMERA_LOOK_AT ? 0.5 : 0;
        if (kind.conditionOf() != null) setCondition(kind.conditionOf());
        if (kind == BlockKind.COND_KEY_DOWN) this.value = "key.keyboard.left.shift";
        if (kind == BlockKind.OPEN_CONTAINER) this.number = 4;
        if (kind == BlockKind.LOOK_AT_NEAREST) this.number = 8;
        if (kind == BlockKind.ATTACK_NEAREST) {
            this.number = 3;
            this.value = "hostile";
        }
        if (kind == BlockKind.LOOK_AT_NEAREST) this.value = "hostile";
        if (kind == BlockKind.DEPOSIT_ITEMS) this.number2 = 1; // keep the hotbar
        if (kind == BlockKind.EQUIP_OFFHAND) {
            // a person needs a moment to react: 0.3 - 0.7 s
            this.value = "minecraft:shield";
            this.number = 0.3;
            this.number2 = 0.7;
        }
        if (kind == BlockKind.GO_TO) {
            this.number2 = 64;
            this.duration = 10;
        }
        if (kind == BlockKind.WAIT_RANDOM) this.number2 = 1.5;
        if (kind == BlockKind.CAMERA_LOOK_AT) {
            this.number = 0;
            this.number2 = 64;
            this.number3 = 0;
        }
        this.repeatCount = 3;
    }

    public static ActionBlock of(BlockKind kind) {
        return new ActionBlock(kind);
    }

    public static String newId() {
        return UUID.randomUUID().toString();
    }

    public static String defaultValue(BlockKind kind) {
        if (kind.usesKey()) return "key.keyboard.w";
        if (kind == BlockKind.MOUSE_CLICK) return "LEFT";
        if (kind == BlockKind.TAKE_ITEM) return "pickaxe";
        if (kind == BlockKind.SAY || kind == BlockKind.SEND_CHAT) return "Hello!";
        if (kind == BlockKind.BROADCAST || kind == BlockKind.WHEN_RECEIVE) return "signal";
        return "";
    }

    public static double defaultNumber(BlockKind kind) {
        return switch (kind) {
            case WAIT, KEY_HOLD -> 1.0;
            case CAMERA_TURN -> 90.0;
            case WHEN_PLAYER_NEAR -> 8.0;
            case WHEN_HEALTH_BELOW -> 10.0;
            case SELECT_SLOT, TAKE_ITEM -> 1.0;
            case SAY -> 2.0;
            case WAIT_RANDOM -> 0.5;
            default -> 0.0;
        };
    }

    /** Deep copy. With {@code freshIds} every copied block gets a new id (used by copy/paste). */
    public ActionBlock copy(boolean freshIds) {
        ActionBlock c = new ActionBlock();
        c.id = freshIds ? newId() : id;
        c.kind = kind;
        c.value = value;
        c.number = number;
        c.number2 = number2;
        c.duration = duration;
        c.repeatCount = repeatCount;
        c.number3 = number3;
        c.condition = condition;
        c.children = new ArrayList<>(children.size());
        for (ActionBlock child : children) c.children.add(child.copy(freshIds));
        c.elseChildren = new ArrayList<>(elseChildren.size());
        for (ActionBlock child : elseChildren) c.elseChildren.add(child.copy(freshIds));
        c.slotA = new ArrayList<>(1);
        for (ActionBlock child : slotA) c.slotA.add(child.copy(freshIds));
        c.slotB = new ArrayList<>(1);
        for (ActionBlock child : slotB) c.slotB.add(child.copy(freshIds));
        return c;
    }

    /**
     * Repairs values that are missing or out of range after loading a file.
     * Returns false when the block is unusable (unknown kind) and should be dropped.
     */
    public boolean normalize() {
        if (kind == null) return false;
        if (id == null || id.isEmpty()) id = newId();
        if (children == null) children = new ArrayList<>();
        children.removeIf(child -> child == null || !child.normalize());
        if (!kind.isContainer()) children.clear();
        if (elseChildren == null) elseChildren = new ArrayList<>();
        elseChildren.removeIf(child -> child == null || !child.normalize());
        if (!kind.hasElse()) elseChildren.clear();
        if (!Double.isFinite(number3)) number3 = 0;
        if (slotA == null) slotA = new ArrayList<>();
        if (slotB == null) slotB = new ArrayList<>();
        int slots = kind.slotCount();
        if (kind.usesCondition() && condition != null && slotA.isEmpty()) {
            // 0.3.0 kept the condition on the If block itself: turn it into a condition block.
            BlockKind ck = BlockKind.forCondition(condition);
            if (ck != null) {
                ActionBlock cb = new ActionBlock(ck);
                cb.value = value;
                cb.number = number;
                slotA.add(cb);
            }
            value = "";
            number = 0;
        }
        slotA.removeIf(child -> child == null || !child.normalize() || !child.kind.isBoolean());
        slotB.removeIf(child -> child == null || !child.normalize() || !child.kind.isBoolean());
        while (slotA.size() > 1) slotA.remove(slotA.size() - 1);
        while (slotB.size() > 1) slotB.remove(slotB.size() - 1);
        if (slots < 1) slotA.clear();
        if (slots < 2) slotB.clear();
        condition = kind.conditionOf();
        if (kind.usesKey()) value = KeyNames.normalizeKey(value);
        else if (kind == BlockKind.MOUSE_CLICK) value = KeyNames.normalizeMouseButton(value);
        else if (value == null) value = "";
        if (!Double.isFinite(number)) number = defaultNumber(kind);
        if (!Double.isFinite(number2)) number2 = 0;
        if (!Double.isFinite(duration)) duration = 0;
        if (kind == BlockKind.WAIT || kind == BlockKind.KEY_HOLD) number = clamp(number, 0, MAX_SECONDS);
        if (kind == BlockKind.CAMERA_TURN || kind == BlockKind.CAMERA_LOOK) {
            number = clamp(number, -36000, 36000);
            number2 = clamp(number2, kind == BlockKind.CAMERA_LOOK ? -90 : -180, kind == BlockKind.CAMERA_LOOK ? 90 : 180);
            duration = clamp(duration, 0, MAX_SECONDS);
        }
        repeatCount = (int) clamp(repeatCount, 1, MAX_REPEAT);
        if (kind == BlockKind.SELECT_SLOT || kind == BlockKind.TAKE_ITEM) number = Math.round(clamp(number, 1, 9));
        if (kind == BlockKind.SAY) number = clamp(number, 0, MAX_SECONDS);
        if (kind == BlockKind.OPEN_CONTAINER) number = clamp(number, 1, 5);
        if (kind == BlockKind.ATTACK_NEAREST) number = clamp(number, 1, 3);
        if (kind == BlockKind.LOOK_AT_NEAREST) {
            number = clamp(number, 1, 32);
            duration = clamp(duration, 0, MAX_SECONDS);
        }
        if (kind == BlockKind.WITHDRAW_ITEMS) number = Math.round(clamp(number, 0, 54));
        if (kind == BlockKind.EQUIP_OFFHAND) {
            // never faster than a quick human reaction
            number = clamp(number, MIN_REACTION_SECONDS, MAX_SECONDS);
            number2 = clamp(number2, number, MAX_SECONDS);
        }
        if (kind == BlockKind.WAIT_RANDOM) {
            number = clamp(number, 0, MAX_SECONDS);
            number2 = clamp(number2, number, MAX_SECONDS);
        }
        return true;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    public String id() { return id; }
    public BlockKind kind() { return kind; }

    /** Legacy free position (0.1.0 files). Null for blocks saved by 0.2.0+. */
    public Double legacyX() { return x; }
    public Double legacyY() { return y; }
    public void clearLegacyPosition() { x = null; y = null; }

    public String value() { return value; }
    public void setValue(String value) { this.value = value == null ? "" : value; }
    public double number() { return number; }
    public void setNumber(double number) { this.number = number; }
    public double number2() { return number2; }
    public void setNumber2(double number2) { this.number2 = number2; }
    public double duration() { return duration; }
    public void setDuration(double duration) { this.duration = Math.max(0, duration); }
    public int repeatCount() { return repeatCount; }
    public void setRepeatCount(int repeatCount) { this.repeatCount = Math.max(1, Math.min(MAX_REPEAT, repeatCount)); }
    public List<ActionBlock> children() { return children; }
    public List<ActionBlock> elseChildren() { return elseChildren; }
    public double number3() { return number3; }
    public void setNumber3(double number3) { this.number3 = number3; }
    public Condition condition() { return condition; }
    public List<ActionBlock> slotA() { return slotA; }
    public List<ActionBlock> slotB() { return slotB; }
    /** Slot list by placeholder name ("a" or "b"), or null. */
    public List<ActionBlock> slot(String param) {
        return "a".equals(param) ? slotA : "b".equals(param) ? slotB : null;
    }

    /** Switches the condition; resets its parameter to a sensible default. */
    public void setCondition(Condition condition) {
        this.condition = condition;
        this.number = condition == null ? 0 : condition.defaultNumber();
        if (condition == Condition.KEY_DOWN) this.value = "key.keyboard.left.shift";
        else if (condition == Condition.HOLDING || condition == Condition.HAS_ITEM) this.value = "pickaxe";
        else if (condition == Condition.LOOKING_AT) this.value = "#minecraft:logs";
        else if (condition == Condition.MOB_NEAR) this.value = "hostile";
        else if (condition == Condition.OFFHAND_HOLDING) this.value = "minecraft:shield";
        else this.value = "";
    }
}
