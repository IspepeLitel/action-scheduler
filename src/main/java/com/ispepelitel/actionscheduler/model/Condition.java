package com.ispepelitel.actionscheduler.model;

/** What an "If / Wait until / Repeat until" block checks. Parameters live on the block. */
public enum Condition {
    ON_GROUND("on_ground", Param.NONE),
    IN_WATER("in_water", Param.NONE),
    HEALTH_BELOW("health_below", Param.NUMBER),
    FOOD_BELOW("food_below", Param.NUMBER),
    HOLDING("holding", Param.TEXT),
    PLAYER_NEAR("player_near", Param.NUMBER),
    KEY_DOWN("key_down", Param.KEY),
    SNEAKING("sneaking", Param.NONE),
    HAS_ITEM("has_item", Param.TEXT),
    LOOKING_AT("looking_at", Param.TEXT),
    CHANCE("chance", Param.NUMBER),
    INVENTORY_FULL("inventory_full", Param.NONE),
    FREE_SLOTS_BELOW("free_slots_below", Param.NUMBER),
    CONTAINER_OPEN("container_open", Param.NONE),
    MOB_NEAR("mob_near", Param.TEXT),
    OFFHAND_HOLDING("offhand_holding", Param.TEXT);

    /** Which block field the condition reads: number (threshold), value as text, or value as key. */
    public enum Param { NONE, NUMBER, TEXT, KEY }

    private final String id;
    private final Param param;

    Condition(String id, Param param) {
        this.id = id;
        this.param = param;
    }

    public String id() { return id; }
    public Param param() { return param; }
    public String translationKey() { return "cond.action_scheduler." + id; }
    public Condition next() { return values()[(ordinal() + 1) % values().length]; }

    public double defaultNumber() {
        return switch (this) {
            case HEALTH_BELOW -> 10;
            case FOOD_BELOW -> 6;
            case PLAYER_NEAR -> 8;
            case CHANCE -> 50;
            case FREE_SLOTS_BELOW -> 3;
            case MOB_NEAR -> 6;
            default -> 0;
        };
    }
}
