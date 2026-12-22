package com.ispepelitel.actionscheduler.model;

/**
 * Every block type the editor and runtime understand.
 *
 * <p>The original constants, display names and colors are kept unchanged so existing
 * scripts keep loading. New kinds are appended.</p>
 */
public enum BlockKind {
    EVENT_START("When started", 0xFFB7791F, BlockCategory.EVENTS, Shape.HAT),
    WAIT("Wait", 0xFF2563A6, BlockCategory.TIME, Shape.COMMAND),
    KEY_TAP("Tap key", 0xFF23834B, BlockCategory.KEYBOARD, Shape.COMMAND),
    KEY_HOLD("Hold key", 0xFF23834B, BlockCategory.KEYBOARD, Shape.COMMAND),
    CAMERA_TURN("Turn camera", 0xFF7650B5, BlockCategory.CAMERA, Shape.COMMAND),
    MOUSE_CLICK("Mouse click", 0xFFB3475B, BlockCategory.MOUSE, Shape.COMMAND),
    REPEAT("Repeat", 0xFF2563A6, BlockCategory.CONTROL, Shape.CONTAINER),
    REPEAT_FOREVER("Repeat forever", 0xFF2563A6, BlockCategory.CONTROL, Shape.CONTAINER_CAP),
    STOP("Stop script", 0xFF555F6E, BlockCategory.CONTROL, Shape.CAP),
    // --- added in 0.2.0 ---
    KEY_PRESS("Press key", 0xFF23834B, BlockCategory.KEYBOARD, Shape.COMMAND),
    KEY_RELEASE("Release key", 0xFF23834B, BlockCategory.KEYBOARD, Shape.COMMAND),
    CAMERA_LOOK("Look at", 0xFF7650B5, BlockCategory.CAMERA, Shape.COMMAND),
    // --- added in 0.3.0 ---
    WHEN_KEY("When key pressed", 0xFFB7791F, BlockCategory.EVENTS, Shape.HAT),
    WHEN_PLAYER_NEAR("When a player is near", 0xFFB7791F, BlockCategory.EVENTS, Shape.HAT),
    WHEN_HEALTH_BELOW("When health drops below", 0xFFB7791F, BlockCategory.EVENTS, Shape.HAT),
    CAMERA_LOOK_AT("Look at point", 0xFF7650B5, BlockCategory.CAMERA, Shape.COMMAND),
    WAIT_UNTIL("Wait until", 0xFF2563A6, BlockCategory.TIME, Shape.COMMAND),
    IF("If", 0xFFCF8B17, BlockCategory.CONTROL, Shape.CONTAINER),
    IF_ELSE("If / else", 0xFFCF8B17, BlockCategory.CONTROL, Shape.CONTAINER),
    REPEAT_UNTIL("Repeat until", 0xFF2563A6, BlockCategory.CONTROL, Shape.CONTAINER),
    WAIT_RANDOM("Wait random", 0xFF2563A6, BlockCategory.TIME, Shape.COMMAND),
    SELECT_SLOT("Select hotbar slot", 0xFF8B5A2B, BlockCategory.INVENTORY, Shape.COMMAND),
    TAKE_ITEM("Take item to slot", 0xFF8B5A2B, BlockCategory.INVENTORY, Shape.COMMAND),
    SAY("Say", 0xFF9966FF, BlockCategory.LOOKS, Shape.COMMAND),
    BROADCAST("Broadcast", 0xFFB7791F, BlockCategory.EVENTS, Shape.COMMAND),
    WHEN_RECEIVE("When I receive", 0xFFB7791F, BlockCategory.EVENTS, Shape.HAT),
    // --- added in 0.4.0 ---
    WHEN_CHAT("When chat message", 0xFF9966FF, BlockCategory.LOOKS, Shape.HAT),
    SEND_CHAT("Send to chat", 0xFF9966FF, BlockCategory.LOOKS, Shape.COMMAND),
    GO_TO("Walk to point", 0xFF2E8B8B, BlockCategory.MOVEMENT, Shape.COMMAND),
    COND_ON_GROUND("on ground", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_IN_WATER("in water", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_SNEAKING("sneaking", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_HEALTH_BELOW("health below", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_FOOD_BELOW("food below", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_HOLDING("holding", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_HAS_ITEM("has item", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_LOOKING_AT("looking at block", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_PLAYER_NEAR("player near", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_KEY_DOWN("key down", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_CHANCE("chance", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    AND("and", 0xFF3D8C3D, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    OR("or", 0xFF3D8C3D, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    NOT("not", 0xFF3D8C3D, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    // --- added in 0.5.0 ---
    WHEN_INVENTORY_FULL("When inventory is full", 0xFFB7791F, BlockCategory.EVENTS, Shape.HAT),
    COND_INVENTORY_FULL("inventory full", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_FREE_SLOTS_BELOW("free slots below", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_CONTAINER_OPEN("container open", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    COND_MOB_NEAR("mob near", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN),
    OPEN_CONTAINER("Open nearest chest", 0xFF8B5A2B, BlockCategory.INVENTORY, Shape.COMMAND),
    DEPOSIT_ITEMS("Put items into chest", 0xFF8B5A2B, BlockCategory.INVENTORY, Shape.COMMAND),
    WITHDRAW_ITEMS("Take items from chest", 0xFF8B5A2B, BlockCategory.INVENTORY, Shape.COMMAND),
    CLOSE_CONTAINER("Close chest", 0xFF8B5A2B, BlockCategory.INVENTORY, Shape.COMMAND),
    LOOK_AT_NEAREST("Look at nearest", 0xFFB5523B, BlockCategory.WORLD, Shape.COMMAND),
    ATTACK_NEAREST("Hit nearest mob", 0xFFB5523B, BlockCategory.WORLD, Shape.COMMAND),
    // --- added in 0.5.1 ---
    EQUIP_OFFHAND("Put item into offhand", 0xFF8B5A2B, BlockCategory.INVENTORY, Shape.COMMAND),
    COND_OFFHAND("offhand holds", 0xFF4FA34F, BlockCategory.CONDITIONS, Shape.BOOLEAN);

    /** Visual/connection shape, mirrors Scratch semantics. */
    public enum Shape {
        /** Starts a stack; nothing can attach above it. */
        HAT,
        /** Normal block: attaches above and below. */
        COMMAND,
        /** C-shaped block with an inner sequence; attaches above and below. */
        CONTAINER,
        /** C-shaped block that never finishes; nothing can attach below it. */
        CONTAINER_CAP,
        /** Ends a stack; nothing can attach below it. */
        CAP,
        /** Hexagonal true/false block that plugs into a condition slot. */
        BOOLEAN
    }

    private final String displayName;
    private final int color;
    private final BlockCategory category;
    private final Shape shape;

    BlockKind(String displayName, int color, BlockCategory category, Shape shape) {
        this.displayName = displayName;
        this.color = color;
        this.category = category;
        this.shape = shape;
    }

    public String displayName() { return displayName; }
    public int color() { return color; }
    public BlockCategory category() { return category; }
    public Shape shape() { return shape; }

    public boolean isHat() { return shape == Shape.HAT; }
    public boolean isContainer() { return shape == Shape.CONTAINER || shape == Shape.CONTAINER_CAP; }
    /** True when no block may be attached directly below this one. */
    public boolean isCap() { return shape == Shape.CAP || shape == Shape.CONTAINER_CAP; }

    public boolean usesKey() {
        return this == KEY_TAP || this == KEY_HOLD || this == KEY_PRESS || this == KEY_RELEASE || this == WHEN_KEY
                || this == COND_KEY_DOWN;
    }

    public boolean isBoolean() { return shape == Shape.BOOLEAN; }

    /** Number of condition slots ({a}, {b}) a block has. */
    public int slotCount() {
        if (usesCondition() || this == NOT) return 1;
        if (this == AND || this == OR) return 2;
        return 0;
    }

    /** The check a condition block performs, or null for operators and non-boolean blocks. */
    public Condition conditionOf() {
        return switch (this) {
            case COND_ON_GROUND -> Condition.ON_GROUND;
            case COND_IN_WATER -> Condition.IN_WATER;
            case COND_SNEAKING -> Condition.SNEAKING;
            case COND_HEALTH_BELOW -> Condition.HEALTH_BELOW;
            case COND_FOOD_BELOW -> Condition.FOOD_BELOW;
            case COND_HOLDING -> Condition.HOLDING;
            case COND_HAS_ITEM -> Condition.HAS_ITEM;
            case COND_LOOKING_AT -> Condition.LOOKING_AT;
            case COND_PLAYER_NEAR -> Condition.PLAYER_NEAR;
            case COND_KEY_DOWN -> Condition.KEY_DOWN;
            case COND_CHANCE -> Condition.CHANCE;
            case COND_INVENTORY_FULL -> Condition.INVENTORY_FULL;
            case COND_FREE_SLOTS_BELOW -> Condition.FREE_SLOTS_BELOW;
            case COND_CONTAINER_OPEN -> Condition.CONTAINER_OPEN;
            case COND_MOB_NEAR -> Condition.MOB_NEAR;
            case COND_OFFHAND -> Condition.OFFHAND_HOLDING;
            default -> null;
        };
    }

    /** The condition block that performs {@code c} (used to migrate 0.3.0 scripts). */
    public static BlockKind forCondition(Condition c) {
        for (BlockKind k : values()) if (k.conditionOf() == c) return k;
        return null;
    }

    /** Blocks that evaluate a {@link Condition}. */
    public boolean usesCondition() {
        return this == IF || this == IF_ELSE || this == WAIT_UNTIL || this == REPEAT_UNTIL;
    }

    /** Hats that start their part by themselves when something happens. */
    public boolean isEventHat() {
        return this == WHEN_KEY || this == WHEN_PLAYER_NEAR || this == WHEN_HEALTH_BELOW || this == WHEN_RECEIVE
                || this == WHEN_CHAT || this == WHEN_INVENTORY_FULL;
    }

    /**
     * Blocks hidden in the palette's simple mode and listed under "Advanced" in each folder:
     * the ones that need some programming experience to use well.
     */
    public boolean isAdvanced() {
        return switch (this) {
            case KEY_PRESS, KEY_RELEASE, CAMERA_TURN, WHEN_RECEIVE, BROADCAST, REPEAT_UNTIL, WAIT_UNTIL, IF_ELSE,
                 AND, OR, NOT, WAIT_RANDOM, COND_KEY_DOWN, COND_CHANCE, COND_FREE_SLOTS_BELOW, COND_CONTAINER_OPEN,
                 COND_PLAYER_NEAR, WHEN_PLAYER_NEAR, WHEN_HEALTH_BELOW, CAMERA_LOOK_AT, STOP, SEND_CHAT,
                 WITHDRAW_ITEMS, COND_OFFHAND -> true;
            default -> false;
        };
    }

    public boolean hasElse() { return this == IF_ELSE; }

    public boolean usesMouseButton() { return this == MOUSE_CLICK; }

    public boolean isCamera() { return this == CAMERA_TURN || this == CAMERA_LOOK || this == CAMERA_LOOK_AT; }

    public String translationKey() { return "block.action_scheduler." + name().toLowerCase(java.util.Locale.ROOT); }
}
