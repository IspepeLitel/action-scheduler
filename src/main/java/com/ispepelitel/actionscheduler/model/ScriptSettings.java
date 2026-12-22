package com.ispepelitel.actionscheduler.model;

import com.google.gson.annotations.SerializedName;

/** Per-script playback and recording options. */
public final class ScriptSettings {

    /** What "Run" repeats. */
    public enum RepeatMode {
        /** Run every "When started" part together; when all parts finish, the whole script repeats. */
        @SerializedName("allparts") ALL_PARTS("allparts"),
        /** Run and repeat only the selected part. */
        @SerializedName("selected") SELECTED("selected");

        private final String id;
        RepeatMode(String id) { this.id = id; }
        public String id() { return id; }
        public RepeatMode next() { return values()[(ordinal() + 1) % values().length]; }
    }

    /** Which camera axes playback and recording use. */
    public enum CameraMode {
        /** Horizontal (yaw) and vertical (pitch). */
        @SerializedName("both") BOTH("both", true, true),
        @SerializedName("horizontal") HORIZONTAL("horizontal", true, false),
        @SerializedName("vertical") VERTICAL("vertical", false, true),
        @SerializedName("off") OFF("off", false, false);

        private final String id;
        private final boolean yaw;
        private final boolean pitch;

        CameraMode(String id, boolean yaw, boolean pitch) {
            this.id = id;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        public String id() { return id; }
        public boolean yaw() { return yaw; }
        public boolean pitch() { return pitch; }
        public CameraMode next() { return values()[(ordinal() + 1) % values().length]; }
    }

    public static final int MAX_REPEATS = 100_000;

    private RepeatMode repeatMode = RepeatMode.ALL_PARTS;
    /** How many times the run repeats; 0 means forever. */
    private int repeatCount = 1;
    private CameraMode cameraMode = CameraMode.BOTH;
    private boolean recordKeys = true;
    private boolean recordMouse = true;
    private boolean recordCamera = true;
    /** Recordings start with "Walk to" the spot where recording began. */
    private boolean recordPosition = true;

    public ScriptSettings copy() {
        ScriptSettings c = new ScriptSettings();
        c.repeatMode = repeatMode;
        c.repeatCount = repeatCount;
        c.cameraMode = cameraMode;
        c.recordKeys = recordKeys;
        c.recordMouse = recordMouse;
        c.recordCamera = recordCamera;
        c.recordPosition = recordPosition;
        return c;
    }

    void normalize() {
        if (repeatMode == null) repeatMode = RepeatMode.ALL_PARTS;
        if (cameraMode == null) cameraMode = CameraMode.BOTH;
        repeatCount = Math.max(0, Math.min(MAX_REPEATS, repeatCount));
    }

    public RepeatMode repeatMode() { return repeatMode; }
    public void setRepeatMode(RepeatMode repeatMode) { this.repeatMode = repeatMode; }
    public int repeatCount() { return repeatCount; }
    public void setRepeatCount(int repeatCount) { this.repeatCount = Math.max(0, Math.min(MAX_REPEATS, repeatCount)); }
    public CameraMode cameraMode() { return cameraMode; }
    public void setCameraMode(CameraMode cameraMode) { this.cameraMode = cameraMode; }
    public boolean recordKeys() { return recordKeys; }
    public void setRecordKeys(boolean recordKeys) { this.recordKeys = recordKeys; }
    public boolean recordMouse() { return recordMouse; }
    public void setRecordMouse(boolean recordMouse) { this.recordMouse = recordMouse; }
    public boolean recordCamera() { return recordCamera; }
    public void setRecordCamera(boolean recordCamera) { this.recordCamera = recordCamera; }
    public boolean recordPosition() { return recordPosition; }
    public void setRecordPosition(boolean recordPosition) { this.recordPosition = recordPosition; }
}
