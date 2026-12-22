package com.ispepelitel.actionscheduler.runtime;

import java.util.ArrayList;
import java.util.List;

/** Raw recorder output: key events plus per-tick camera deltas. */
public final class Recording {
    private final List<RecordedEvent> events = new ArrayList<>();
    private final List<double[]> cameraDeltas = new ArrayList<>();
    private double startYaw;
    private double startPitch;

    public Recording(double startYaw, double startPitch) {
        this.startYaw = startYaw;
        this.startPitch = startPitch;
    }

    /** Appends one tick of camera movement; the tick index is the list size. */
    public void addTick(double yawDelta, double pitchDelta) {
        cameraDeltas.add(new double[]{yawDelta, pitchDelta});
    }

    public void addEvent(RecordedEvent.Type type, String key) {
        events.add(new RecordedEvent(lengthTicks(), type, key));
    }

    public void addEvent(RecordedEvent.Type type, String key, double[] data) {
        events.add(new RecordedEvent(lengthTicks(), type, key, data));
    }

    /** The player stopped moving at this spot (feet) looking this way. */
    public void addCheckpoint(double x, double y, double z, double yaw, double pitch) {
        events.add(new RecordedEvent(lengthTicks(), RecordedEvent.Type.CHECKPOINT, null, new double[]{x, y, z, yaw, pitch}));
    }

    public List<RecordedEvent> events() { return events; }
    public int lengthTicks() { return cameraDeltas.size(); }
    public double yawDelta(int tick) { return cameraDeltas.get(tick)[0]; }
    public double pitchDelta(int tick) { return cameraDeltas.get(tick)[1]; }
    private double[] startPosition;

    /** Where the player stood when recording started (feet), or null if unknown. */
    public double[] startPosition() { return startPosition; }
    public void setStartPosition(double x, double y, double z) { startPosition = new double[]{x, y, z}; }

    public double startYaw() { return startYaw; }
    public double startPitch() { return startPitch; }
}
