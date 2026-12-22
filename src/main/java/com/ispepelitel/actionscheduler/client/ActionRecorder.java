package com.ispepelitel.actionscheduler.client;

import com.ispepelitel.actionscheduler.mixin.KeyMappingAccessor;
import com.ispepelitel.actionscheduler.runtime.RecordedEvent;
import com.ispepelitel.actionscheduler.runtime.Recording;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Captures what the player does into a {@link Recording}.
 *
 * <p>Sampling happens at the start of every client tick, before the game handles key presses:
 * key state comes from the gameplay {@link KeyMapping}s (so only keys that actually do something
 * in the game are recorded), quick taps are caught through the mappings' pending click counters,
 * and camera movement is the change of the player's rotation since the previous tick.</p>
 *
 * <p>While any screen is open (pause menu, inventory, the editor) recording is paused and
 * the paused time is not part of the recording.</p>
 */
public final class ActionRecorder {
    public enum State { IDLE, COUNTDOWN, RECORDING }

    private State state = State.IDLE;
    private int countdown;
    private Recording recording;
    private float lastYaw;
    private float lastPitch;
    private boolean paused;
    private List<KeyMapping> tracked = List.of();
    private final Map<String, Boolean> keyDown = new HashMap<>();
    private final Map<KeyMapping, Integer> clickBaseline = new IdentityHashMap<>();
    /** Mappings whose presses move the player (a checkpoint is recorded when all are let go). */
    private Set<KeyMapping> movement = Set.of();
    /** attack / use: clicks on a block remember the exact point clicked. */
    private Set<KeyMapping> clickers = Set.of();
    private boolean movedSinceCheckpoint;
    private int stillTicks;
    /** Ticks the player must stand still (on the ground) before a checkpoint is recorded. */
    static final int CHECKPOINT_STILL_TICKS = 6;

    public State state() { return state; }
    public boolean isActive() { return state != State.IDLE; }
    public boolean isPaused() { return state == State.RECORDING && paused; }
    public int countdownTicks() { return countdown; }
    public int lengthTicks() { return recording == null ? 0 : recording.lengthTicks(); }

    public void start(int countdownTicks) {
        state = State.COUNTDOWN;
        countdown = Math.max(1, countdownTicks);
        recording = null;
    }

    public void cancel() {
        state = State.IDLE;
        recording = null;
        keyDown.clear();
        clickBaseline.clear();
    }

    /** Ends the recording and returns it (null if it never started). */
    public Recording stop() {
        Recording rec = state == State.RECORDING ? recording : null;
        state = State.IDLE;
        recording = null;
        keyDown.clear();
        clickBaseline.clear();
        return rec;
    }

    public void onStartTick(Minecraft mc) {
        if (state == State.IDLE) return;
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            // Left the world: keep what was recorded (the client turns it into blocks).
            if (state == State.RECORDING) ActionSchedulerClient.keepRecordingAfterDisconnect();
            else cancel();
            return;
        }
        if (state == State.COUNTDOWN) {
            if (mc.screen == null && --countdown <= 0) begin(mc, player);
            return;
        }
        if (mc.screen != null) {
            if (!paused) {
                paused = true;
                // Opening a screen releases every key; record that so playback does the same.
                for (Map.Entry<String, Boolean> e : keyDown.entrySet()) {
                    if (e.getValue()) recording.addEvent(RecordedEvent.Type.RELEASE, e.getKey());
                    e.setValue(false);
                }
            }
            return;
        }
        if (paused) {
            paused = false;
            lastYaw = player.getYRot();
            lastPitch = player.getXRot();
            resetBaselines();
        }
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        recording.addTick(yaw - lastYaw, pitch - lastPitch);
        lastYaw = yaw;
        lastPitch = pitch;
        sampleKeys(mc);
        trackCheckpoint(player);
    }

    /** After the player walked somewhere and stopped, remember where and how they look. */
    private void trackCheckpoint(LocalPlayer player) {
        boolean moving = false;
        for (KeyMapping m : movement) if (m.isDown()) moving = true;
        if (moving) {
            movedSinceCheckpoint = true;
            stillTicks = 0;
            return;
        }
        stillTicks++;
        if (movedSinceCheckpoint && stillTicks >= CHECKPOINT_STILL_TICKS && player.onGround()) {
            recording.addCheckpoint(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            movedSinceCheckpoint = false;
        }
    }

    /** Exact point under the crosshair when it is on a block, else null. */
    private static double[] clickedPoint(Minecraft mc) {
        if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            net.minecraft.world.phys.Vec3 v = hit.getLocation();
            return new double[]{v.x, v.y, v.z};
        }
        return null;
    }

    public void onEndTick(Minecraft mc) {
        if (state == State.RECORDING && mc.screen == null) resetBaselines();
    }

    private void begin(Minecraft mc, LocalPlayer player) {
        state = State.RECORDING;
        paused = false;
        recording = new Recording(player.getYRot(), player.getXRot());
        recording.setStartPosition(player.getX(), player.getY(), player.getZ());
        lastYaw = player.getYRot();
        lastPitch = player.getXRot();
        tracked = trackedMappings(mc.options);
        Options o = mc.options;
        movement = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        movement.addAll(List.of(o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint));
        clickers = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        clickers.addAll(List.of(o.keyAttack, o.keyUse));
        movedSinceCheckpoint = false;
        stillTicks = 0;
        keyDown.clear();
        for (KeyMapping m : tracked) {
            String key = keyName(m);
            if (key != null) keyDown.merge(key, m.isDown(), Boolean::logicalOr);
        }
        // Keys already held when recording starts count as pressed at tick 0.
        for (Map.Entry<String, Boolean> e : keyDown.entrySet()) {
            if (e.getValue()) recording.addEvent(RecordedEvent.Type.PRESS, e.getKey());
        }
        resetBaselines();
    }

    private void resetBaselines() {
        for (KeyMapping m : tracked) clickBaseline.put(m, clicks(m));
    }

    private void sampleKeys(Minecraft mc) {
        Map<String, int[]> now = new LinkedHashMap<>(); // key -> {down(0/1), clicks}
        Set<String> clickKeys = new java.util.HashSet<>();
        for (KeyMapping m : tracked) {
            String key = keyName(m);
            if (key == null) continue;
            if (clickers.contains(m)) clickKeys.add(key);
            int count = clicks(m);
            int base = clickBaseline.getOrDefault(m, 0);
            int newClicks = count >= base ? count - base : count;
            int[] agg = now.computeIfAbsent(key, k -> new int[2]);
            if (m.isDown()) agg[0] = 1;
            agg[1] = Math.max(agg[1], newClicks);
        }
        double[] point = clickedPoint(mc);
        for (Map.Entry<String, int[]> e : now.entrySet()) {
            String key = e.getKey();
            boolean down = e.getValue()[0] == 1;
            int clicks = e.getValue()[1];
            boolean prev = keyDown.getOrDefault(key, false);
            double[] aim = clickKeys.contains(key) ? point : null;
            if (!prev && down) {
                recording.addEvent(RecordedEvent.Type.PRESS, key, aim);
            } else if (prev && !down) {
                recording.addEvent(RecordedEvent.Type.RELEASE, key);
            } else if (!prev && clicks > 0) {
                for (int i = 0; i < Math.min(clicks, 4); i++) recording.addEvent(RecordedEvent.Type.TAP, key, aim);
            } else if (prev && clicks > 0) {
                recording.addEvent(RecordedEvent.Type.RELEASE, key);
                recording.addEvent(RecordedEvent.Type.PRESS, key);
            }
            keyDown.put(key, down);
        }
    }

    private static int clicks(KeyMapping m) {
        return ((KeyMappingAccessor) m).actionScheduler$getClickCount();
    }

    private static String keyName(KeyMapping m) {
        if (m.isUnbound()) return null;
        String name = m.saveString();
        return name == null || name.isEmpty() ? null : name;
    }

    /**
     * Gameplay mappings only: movement, attack/use, hotbar... Screens (inventory, chat),
     * debug keys, screenshots and other mods' utility keys are never recorded, because
     * replaying them would open menus or toggle unrelated features.
     */
    static List<KeyMapping> trackedMappings(Options options) {
        Set<KeyMapping> excluded = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        excluded.add(options.keyInventory);
        excluded.add(options.keyChat);
        excluded.add(options.keyCommand);
        excluded.add(options.keyScreenshot);
        excluded.add(options.keyFullscreen);
        excluded.add(options.keyAdvancements);
        excluded.add(options.keySocialInteractions);
        excluded.add(options.keyQuickActions);
        excluded.add(options.keyToggleGui);
        List<KeyMapping> out = new ArrayList<>();
        for (KeyMapping m : options.keyMappings) {
            if (excluded.contains(m)) continue;
            KeyMapping.Category c = m.getCategory();
            boolean gameplay = c.equals(KeyMapping.Category.MOVEMENT) || c.equals(KeyMapping.Category.GAMEPLAY)
                    || c.equals(KeyMapping.Category.INVENTORY) || c.equals(KeyMapping.Category.CREATIVE);
            if (gameplay || m == options.keyTogglePerspective || m == options.keySmoothCamera) out.add(m);
        }
        return out;
    }
}
