package com.ispepelitel.actionscheduler.model;

/** Palette categories. Order here is the order shown in the editor palette. */
public enum BlockCategory {
    EVENTS("events", 0xFFB7791F),
    TIME("time", 0xFF2563A6),
    KEYBOARD("keyboard", 0xFF23834B),
    MOUSE("mouse", 0xFFB3475B),
    CAMERA("camera", 0xFF7650B5),
    MOVEMENT("movement", 0xFF2E8B8B),
    INVENTORY("inventory", 0xFF8B5A2B),
    WORLD("world", 0xFFB5523B),
    LOOKS("looks", 0xFF9966FF),
    CONTROL("control", 0xFF2563A6),
    CONDITIONS("conditions", 0xFF4FA34F);

    private final String id;
    private final int color;

    BlockCategory(String id, int color) {
        this.id = id;
        this.color = color;
    }

    public String id() { return id; }
    public int color() { return color; }
    public String translationKey() { return "category.action_scheduler." + id; }
}
