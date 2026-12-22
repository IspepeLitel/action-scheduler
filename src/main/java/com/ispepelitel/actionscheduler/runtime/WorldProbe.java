package com.ispepelitel.actionscheduler.runtime;

/** Read-only view of the player and world that conditions, event hats and "look at point" need. */
public interface WorldProbe {
    boolean onGround();
    boolean inWater();
    boolean sneaking();
    /** Health in half-hearts (20 = full). */
    float health();
    /** Food level 0..20. */
    int food();
    /** Registry id of the item in the main hand, e.g. "minecraft:diamond_pickaxe"; "" when empty. */
    String heldItemId();
    /** Distance to the nearest other player, or {@link Double#POSITIVE_INFINITY}. */
    double nearestPlayerDistance();
    /** Is this key physically held down by the player right now? */
    boolean keyDown(String keyName);
    /** Eye position {x, y, z}, or null when there is no player. */
    double[] eyePosition();
    /** Is an item matching {@code item} (id or name part) anywhere in the inventory? */
    default boolean hasItem(String item) { return false; }
    /** Feet position {x, y, z}, or null when there is no player. */
    default double[] position() { return null; }
    /** Id of the block under the crosshair ("minecraft:stone"), "" when none. */
    default String lookingAtBlockId() { return ""; }
    float yaw();
    float pitch();

    // ---- added in 0.5.0 -------------------------------------------------------------

    /** Main-hand item matches: an id, part of an id, or an item tag like "#minecraft:logs". */
    default boolean heldMatches(String item) { return ItemMatch.matches(heldItemId(), item); }
    /** Block under the crosshair matches: an id, part of an id, or a block tag like "#minecraft:logs". */
    default boolean lookingAtMatches(String block) { return ItemMatch.matches(lookingAtBlockId(), block); }
    /** Empty slots among the 36 main inventory slots (hotbar included). */
    default int freeSlots() { return 36; }
    /** Is a chest / barrel / other container screen open? */
    default boolean containerOpen() { return false; }
    /** Center of the nearest chest, barrel or shulker box within {@code radius} of the eyes, or null. */
    default double[] nearestContainer(double radius) { return null; }
    /**
     * Nearest living entity matching {@code filter} ("hostile", "animal", "player", "any", an entity id
     * like "zombie" or "#minecraft:undead") within {@code radius} that the player can see.
     * Returns {networkId, aimX, aimY, aimZ, distance}, or null.
     */
    default double[] nearestEntity(String filter, double radius) { return null; }
    /** Network id of the entity under the crosshair, or -1. */
    default int crosshairEntityId() { return -1; }
    /**
     * Like {@link #nearestEntity} but never another player: scripts may hit mobs, never players
     * (no automated PvP).
     */
    default double[] nearestMobToHit(String filter, double radius) { return nearestEntity(filter, radius); }
    /** Attack cooldown, 0..1 (1 = a full-strength hit). */
    default float attackStrength() { return 1f; }
    /**
     * May scripts use this feature on the current server? Features: "scripts" (everything),
     * "combat", "aim", "containers", "movement", "chat". Servers can turn them off (see README).
     */
    default boolean allowed(String feature) { return true; }

    /** Offhand item matches: an id, part of an id or an item tag. */
    default boolean offhandMatches(String item) { return false; }

    /** Probe for tests and for running without a world: nothing is ever true. */
    WorldProbe NONE = new WorldProbe() {
        public boolean onGround() { return false; }
        public boolean inWater() { return false; }
        public boolean sneaking() { return false; }
        public float health() { return 20; }
        public int food() { return 20; }
        public String heldItemId() { return ""; }
        public double nearestPlayerDistance() { return Double.POSITIVE_INFINITY; }
        public boolean keyDown(String keyName) { return false; }
        public double[] eyePosition() { return null; }
        public float yaw() { return 0; }
        public float pitch() { return 0; }
    };
}
