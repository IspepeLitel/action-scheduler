package com.ispepelitel.actionscheduler.runtime;

/**
 * One thing captured by the recorder, at a tick offset from the start of the recording.
 *
 * @param data extra numbers: for a click on a block, the exact point clicked {x, y, z};
 *             for a {@link Type#CHECKPOINT}, where the player stood {x, y, z, yaw, pitch}; else null
 */
public record RecordedEvent(int tick, Type type, String key, double[] data) {
    public RecordedEvent(int tick, Type type, String key) {
        this(tick, type, key, null);
    }

    public enum Type {
        PRESS,
        RELEASE,
        /** Pressed and released between two ticks. */
        TAP,
        /** The player stopped moving here (used to correct drift on playback). */
        CHECKPOINT
    }
}
