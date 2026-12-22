package com.ispepelitel.actionscheduler.runtime;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.KeyNames;
import com.ispepelitel.actionscheduler.model.ScriptSettings;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Turns a raw {@link Recording} into a readable block sequence.
 *
 * <p>Timing is kept tick-exact: every emitted wait/turn/hold is a whole number of ticks, so
 * replaying the blocks reproduces the recording's timing. Camera movement is cut into short
 * segments and segments with a similar angular velocity are merged, so a smooth turn becomes
 * one "Turn camera" block instead of dozens.</p>
 */
public final class RecordingCompressor {
    /** Longest camera segment before it is cut (ticks). */
    static final int SEGMENT_TICKS = 10;
    /** Movement below this (degrees per segment) counts as standing still. */
    static final double IDLE_DEGREES = 0.4;
    /** Relative velocity difference under which two turn segments merge. */
    static final double MERGE_TOLERANCE = 0.25;
    /** A press shorter than this (ticks) becomes a tap. */
    static final int TAP_MAX_TICKS = 2;

    private RecordingCompressor() {}

    public static List<ActionBlock> compress(Recording rec, ScriptSettings settings) {
        ScriptSettings.CameraMode mode = settings.cameraMode();
        boolean camYaw = settings.recordCamera() && mode.yaw();
        boolean camPitch = settings.recordCamera() && mode.pitch();

        List<Item> items = new ArrayList<>();
        Set<String> held = new HashSet<>();
        int cursor = 0;
        int debt = 0;
        double[] carry = {0, 0};
        List<RecordedEvent> events = filterEvents(rec.events(), settings);
        int i = 0;
        while (i < events.size()) {
            int t = Math.min(events.get(i).tick(), rec.lengthTicks());
            // Taps take one tick on playback; pay that tick back from the following idle/motion time.
            int start = Math.min(t, cursor + debt);
            debt -= start - cursor;
            carryOver(rec, cursor, start, camYaw, camPitch, carry);
            motion(rec, start, t, camYaw, camPitch, carry, items);
            cursor = Math.max(cursor, t);
            while (i < events.size() && Math.min(events.get(i).tick(), rec.lengthTicks()) == t) {
                RecordedEvent e = events.get(i++);
                switch (e.type()) {
                    case TAP -> {
                        if (aimFirst(e, camYaw && camPitch, items, carry)) debt++;
                        items.add(Item.block(tap(e.key())));
                        debt++;
                    }
                    case PRESS -> {
                        if (!held.contains(e.key()) && aimFirst(e, camYaw && camPitch, items, carry)) debt++;
                        if (held.add(e.key())) items.add(Item.press(e.key()));
                    }
                    case CHECKPOINT -> {
                        double[] d = e.data();
                        if (d == null || d.length < 5 || !held.isEmpty()) break;
                        ActionBlock go = ActionBlock.of(BlockKind.GO_TO);
                        go.setNumber(round2(d[0]));
                        go.setNumber2(round2(d[1]));
                        go.setNumber3(round2(d[2]));
                        go.setDuration(CHECKPOINT_TIMEOUT_SECONDS);
                        items.add(Item.block(go));
                        if (camYaw || camPitch) {
                            ActionBlock look = ActionBlock.of(BlockKind.CAMERA_LOOK);
                            look.setNumber(camYaw ? round2(wrapDegrees(d[3])) : 0);
                            look.setNumber2(camPitch ? round2(d[4]) : 0);
                            items.add(Item.block(look));
                            carry[0] = 0;
                            carry[1] = 0;
                            debt++;
                        }
                    }
                    case RELEASE -> {
                        if (held.remove(e.key())) items.add(Item.release(e.key()));
                    }
                }
            }
        }
        int start = Math.min(rec.lengthTicks(), cursor + debt);
        carryOver(rec, cursor, start, camYaw, camPitch, carry);
        motion(rec, start, rec.lengthTicks(), camYaw, camPitch, carry, items);
        if (Math.abs(carry[0]) >= 0.05 || Math.abs(carry[1]) >= 0.05) {
            items.add(Item.turn(carry[0], carry[1], 0));
        }
        for (String key : held) items.add(Item.release(key));

        List<ActionBlock> body = collapse(items);
        trimIdleEdges(body);

        List<ActionBlock> out = new ArrayList<>();
        out.add(ActionBlock.of(BlockKind.EVENT_START));
        double[] pos = rec.startPosition();
        if (settings.recordPosition() && pos != null) {
            // Every run (and every repeat) first walks back to where the recording started,
            // so small movement errors do not add up from one repeat to the next.
            ActionBlock go = ActionBlock.of(BlockKind.GO_TO);
            go.setNumber(round2(pos[0]));
            go.setNumber2(round2(pos[1]));
            go.setNumber3(round2(pos[2]));
            go.setDuration(10);
            out.add(go);
        }
        if (camYaw || camPitch) {
            ActionBlock look = ActionBlock.of(BlockKind.CAMERA_LOOK);
            look.setNumber(camYaw ? round2(wrapDegrees(rec.startYaw())) : 0);
            look.setNumber2(camPitch ? round2(rec.startPitch()) : 0);
            out.add(look);
        }
        out.addAll(body);
        return out;
    }

    /** Seconds a checkpoint "Walk to" may take before playback goes on anyway. */
    static final double CHECKPOINT_TIMEOUT_SECONDS = 3;

    /**
     * Before a click on a block, aim exactly at the point that was clicked while recording, so
     * small camera errors cannot add up over many repeats. Returns true when a block was added
     * (it takes one tick on playback).
     */
    private static boolean aimFirst(RecordedEvent e, boolean camera, List<Item> items, double[] carry) {
        double[] d = e.data();
        if (!camera || d == null || d.length < 3) return false;
        ActionBlock look = ActionBlock.of(BlockKind.CAMERA_LOOK_AT);
        look.setNumber(round3(d[0]));
        look.setNumber2(round3(d[1]));
        look.setNumber3(round3(d[2]));
        look.setDuration(0);
        items.add(Item.block(look));
        carry[0] = 0;
        carry[1] = 0;
        return true;
    }

    static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    private static List<RecordedEvent> filterEvents(List<RecordedEvent> events, ScriptSettings settings) {
        List<RecordedEvent> out = new ArrayList<>();
        for (RecordedEvent e : events) {
            if (e.type() == RecordedEvent.Type.CHECKPOINT) {
                if (settings.recordPosition()) out.add(e);
                continue;
            }
            boolean mouse = KeyNames.isMouse(e.key());
            if (mouse ? settings.recordMouse() : settings.recordKeys()) out.add(e);
        }
        out.sort((a, b) -> Integer.compare(a.tick(), b.tick()));
        return out;
    }

    private static ActionBlock tap(String key) {
        String button = KeyNames.mouseButtonOf(key);
        if (button != null) {
            ActionBlock click = ActionBlock.of(BlockKind.MOUSE_CLICK);
            click.setValue(button);
            return click;
        }
        ActionBlock tap = ActionBlock.of(BlockKind.KEY_TAP);
        tap.setValue(key);
        return tap;
    }

    /** Ticks given up to pay for tap playback still move the camera: keep their rotation. */
    private static void carryOver(Recording rec, int from, int to, boolean camYaw, boolean camPitch, double[] carry) {
        for (int k = from; k < to; k++) {
            if (camYaw) carry[0] += rec.yawDelta(k);
            if (camPitch) carry[1] += rec.pitchDelta(k);
        }
    }

    /** Emits waits and camera turns covering ticks [from, to). */
    private static void motion(Recording rec, int from, int to, boolean camYaw, boolean camPitch,
                               double[] carry, List<Item> items) {
        int t = from;
        while (t < to) {
            int len = Math.min(SEGMENT_TICKS, to - t);
            double yaw = 0;
            double pitch = 0;
            for (int k = t; k < t + len; k++) {
                if (camYaw) yaw += rec.yawDelta(k);
                if (camPitch) pitch += rec.pitchDelta(k);
            }
            yaw += carry[0];
            pitch += carry[1];
            if (Math.abs(yaw) < IDLE_DEGREES && Math.abs(pitch) < IDLE_DEGREES) {
                carry[0] = yaw;
                carry[1] = pitch;
                addWait(items, len);
            } else {
                carry[0] = 0;
                carry[1] = 0;
                addTurn(items, yaw, pitch, len);
            }
            t += len;
        }
    }

    private static void addWait(List<Item> items, int ticks) {
        if (ticks <= 0) return;
        Item last = items.isEmpty() ? null : items.get(items.size() - 1);
        if (last != null && last.kind == Item.Kind.WAIT) last.ticks += ticks;
        else items.add(Item.waitTicks(ticks));
    }

    private static void addTurn(List<Item> items, double yaw, double pitch, int ticks) {
        Item last = items.isEmpty() ? null : items.get(items.size() - 1);
        if (last != null && last.kind == Item.Kind.TURN && last.ticks > 0 && similar(last, yaw, pitch, ticks)) {
            last.yaw += yaw;
            last.pitch += pitch;
            last.ticks += ticks;
            return;
        }
        items.add(Item.turn(yaw, pitch, ticks));
    }

    private static boolean similar(Item a, double yaw, double pitch, int ticks) {
        double ay = a.yaw / a.ticks;
        double ap = a.pitch / a.ticks;
        double by = yaw / ticks;
        double bp = pitch / ticks;
        double diff = Math.hypot(ay - by, ap - bp);
        double mag = Math.max(Math.hypot(ay, ap), Math.hypot(by, bp));
        return mag > 0 && diff <= MERGE_TOLERANCE * mag;
    }

    /** Converts items to blocks, folding press/wait/release of one key into hold or tap blocks. */
    private static List<ActionBlock> collapse(List<Item> items) {
        List<ActionBlock> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (it.kind == Item.Kind.PRESS) {
                // press, release
                if (i + 1 < items.size() && items.get(i + 1).isRelease(it.key)) {
                    out.add(tap(it.key));
                    i += 1;
                    continue;
                }
                // press, wait, release
                if (i + 2 < items.size() && items.get(i + 1).kind == Item.Kind.WAIT && items.get(i + 2).isRelease(it.key)) {
                    int ticks = items.get(i + 1).ticks;
                    if (ticks <= TAP_MAX_TICKS) {
                        out.add(tap(it.key));
                        // keep the remaining time so the timeline stays exact
                        if (ticks > 1) out.add(waitBlock(ticks - 1));
                    } else {
                        ActionBlock hold = ActionBlock.of(BlockKind.KEY_HOLD);
                        hold.setValue(it.key);
                        hold.setNumber(ticks / 20.0);
                        out.add(hold);
                    }
                    i += 2;
                    continue;
                }
            }
            out.add(it.toBlock());
        }
        return out;
    }

    private static void trimIdleEdges(List<ActionBlock> body) {
        while (!body.isEmpty() && body.get(0).kind() == BlockKind.WAIT) body.remove(0);
        while (!body.isEmpty() && body.get(body.size() - 1).kind() == BlockKind.WAIT) body.remove(body.size() - 1);
    }

    static ActionBlock waitBlock(int ticks) {
        ActionBlock wait = ActionBlock.of(BlockKind.WAIT);
        wait.setNumber(ticks / 20.0);
        return wait;
    }

    static double wrapDegrees(double deg) {
        double d = deg % 360.0;
        if (d >= 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return d;
    }

    static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static final class Item {
        enum Kind { WAIT, TURN, PRESS, RELEASE, BLOCK }

        Kind kind;
        int ticks;
        double yaw;
        double pitch;
        String key;
        ActionBlock block;

        static Item waitTicks(int ticks) { Item i = new Item(); i.kind = Kind.WAIT; i.ticks = ticks; return i; }
        static Item turn(double yaw, double pitch, int ticks) {
            Item i = new Item(); i.kind = Kind.TURN; i.yaw = yaw; i.pitch = pitch; i.ticks = ticks; return i;
        }
        static Item press(String key) { Item i = new Item(); i.kind = Kind.PRESS; i.key = key; return i; }
        static Item release(String key) { Item i = new Item(); i.kind = Kind.RELEASE; i.key = key; return i; }
        static Item block(ActionBlock b) { Item i = new Item(); i.kind = Kind.BLOCK; i.block = b; return i; }

        boolean isRelease(String k) { return kind == Kind.RELEASE && key.equals(k); }

        ActionBlock toBlock() {
            return switch (kind) {
                case WAIT -> waitBlock(ticks);
                case TURN -> {
                    ActionBlock b = ActionBlock.of(BlockKind.CAMERA_TURN);
                    b.setNumber(round2(yaw));
                    b.setNumber2(round2(pitch));
                    b.setDuration(ticks / 20.0);
                    yield b;
                }
                case PRESS -> { ActionBlock b = ActionBlock.of(BlockKind.KEY_PRESS); b.setValue(key); yield b; }
                case RELEASE -> { ActionBlock b = ActionBlock.of(BlockKind.KEY_RELEASE); b.setValue(key); yield b; }
                case BLOCK -> block;
            };
        }
    }
}
