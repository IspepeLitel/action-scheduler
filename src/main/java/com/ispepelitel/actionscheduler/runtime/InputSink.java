package com.ispepelitel.actionscheduler.runtime;

/** Where the runner sends simulated input. Minecraft implementation lives in the client package. */
public interface InputSink {
    /** Puts the key down. With {@code click} the press also counts as a fresh key press (hotbar, attack...). */
    void press(String keyName, boolean click);

    void release(String keyName);

    /** Relative camera rotation in degrees. */
    void turn(double yawDegrees, double pitchDegrees);

    /** Absolute camera rotation in degrees; {@link Double#NaN} keeps that axis unchanged. */
    void look(double yawDegrees, double pitchDegrees);

    /** Selects hotbar slot 0..8. */
    default void selectSlot(int slot) { }

    /** Moves the first inventory item matching {@code item} (id or name part) into hotbar slot 0..8. */
    default void takeItem(String item, int slot) { }

    /** Shows a message on screen for the given number of ticks. */
    default void say(String text, int ticks) { }

    /** Sends a chat message, or a command when it starts with "/". */
    default void sendChat(String text) { }

    /** Holds or lets go of the player's own forward / sneak / jump controls. */
    default void walk(boolean forward, boolean sneak, boolean jump) { }

    /** Key the player has bound to "attack" or "use" (so rebinding the mouse buttons still works). */
    default String actionKey(String action) { return "attack".equals(action) ? "key.mouse.left" : "key.mouse.right"; }

    /**
     * One shift-click between the open container and the player's inventory, for the first item that
     * matches {@code filter} ("" = any). Returns false when there is nothing (more) to move.
     */
    default boolean transferOne(String filter, boolean intoContainer, boolean keepHotbar) { return false; }

    /** Closes the open container screen. */
    default void closeContainer() { }

    /** The next container screen is opened by the script: keep running while it is open. */
    default void expectContainer(boolean expect) { }

    /**
     * Swaps the first inventory item matching {@code filter} into the offhand, like pressing the
     * "swap offhand" key over it in the inventory. Returns false when there is none.
     */
    default boolean equipOffhand(String filter) { return false; }
}
