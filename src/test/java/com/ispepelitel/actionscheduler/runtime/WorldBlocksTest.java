package com.ispepelitel.actionscheduler.runtime;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.ScriptSettings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 0.5.0: inventory full, chests, aiming, fair hits, server policy, drift correction. */
class WorldBlocksTest {

    /** A fake world: the camera of the sink is the player's camera, so aiming really converges. */
    static class World extends NewBlocksTest.Probe {
        final FakeSink sink;
        int free = 10;
        boolean chestOpen;
        double[] chest;
        double[] mob; // {id, x, y, z}
        float strength = 1f;
        final Set<String> disabled = new HashSet<>();

        World(FakeSink sink) {
            this.sink = sink;
            eye = new double[]{0, 64, 0};
        }

        public float yaw() { return (float) sink.yaw; }
        public float pitch() { return (float) sink.pitch; }
        public int freeSlots() { return free; }
        public boolean containerOpen() { return chestOpen; }
        public double[] nearestContainer(double r) {
            return chest != null && dist(chest[0], chest[1], chest[2]) <= r ? chest : null;
        }
        public double[] nearestEntity(String filter, double r) {
            if (mob == null || dist(mob[1], mob[2], mob[3]) > r) return null;
            return new double[]{mob[0], mob[1], mob[2], mob[3], dist(mob[1], mob[2], mob[3])};
        }
        /** The crosshair is on the mob when the camera points within 3 degrees of it. */
        public int crosshairEntityId() {
            if (mob == null) return -1;
            double dx = mob[1] - eye[0], dy = mob[2] - eye[1], dz = mob[3] - eye[2];
            double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
            double pitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            return Math.abs(ScriptRunner.wrap(yaw - sink.yaw)) < 3 && Math.abs(pitch - sink.pitch) < 3 ? (int) mob[0] : -1;
        }
        public float attackStrength() { return strength; }
        public boolean allowed(String f) { return !disabled.contains(f) && !disabled.contains("scripts"); }
        double dist(double x, double y, double z) { return Math.sqrt(Math.pow(x - eye[0], 2) + Math.pow(y - eye[1], 2) + Math.pow(z - eye[2], 2)); }
    }

    static ActionBlock b(BlockKind k) { return ActionBlock.of(k); }

    static ScriptDocument doc(List<ActionBlock>... stacks) {
        ScriptDocument d = new ScriptDocument();
        int y = 0;
        for (List<ActionBlock> s : stacks) {
            d.stacks().add(new BlockStack(0, y, new ArrayList<>(s)));
            y += 100;
        }
        return d;
    }

    static int run(ScriptRunner r, FakeSink s, int max) {
        int t = 0;
        while (r.isActive() && t < max) {
            s.tick = ++t;
            r.tick();
        }
        return t;
    }

    static long count(FakeSink s, String part) {
        return s.log.stream().filter(l -> l.contains(part)).count();
    }

    @Test
    void inventoryFullHatAndConditions() {
        FakeSink s = new FakeSink();
        World w = new World(s);
        ScriptRunner r = new ScriptRunner(s, w);
        ActionBlock say = b(BlockKind.SAY);
        say.setValue("full");
        r.start(doc(List.of(b(BlockKind.WHEN_INVENTORY_FULL), say)), null, 0);
        for (int t = 1; t <= 5; t++) { s.tick = t; r.tick(); }
        assertEquals(0, count(s, ":say:full"));
        w.free = 0;
        for (int t = 6; t <= 60; t++) { s.tick = t; r.tick(); }
        assertEquals(1, count(s, ":say:full"), "fires once when it becomes full");
        r.stop(ScriptRunner.StopReason.USER, null);

        ActionBlock below = b(BlockKind.COND_FREE_SLOTS_BELOW);
        below.setNumber(3);
        assertEquals(3, below.number(), 1e-9);
        w.free = 2;
        assertTrue(r.eval(below));
        w.free = 5;
        assertFalse(r.eval(below));
        assertFalse(r.eval(b(BlockKind.COND_INVENTORY_FULL)));
        w.free = 0;
        assertTrue(r.eval(b(BlockKind.COND_INVENTORY_FULL)));
    }

    @Test
    void openChestAimsThenPressesUseAndWaitsForTheScreen() {
        FakeSink s = new FakeSink();
        World w = new World(s);
        w.chest = new double[]{2.5, 63.5, 1.5};
        ScriptRunner r = new ScriptRunner(s, w);
        r.start(doc(List.of(b(BlockKind.EVENT_START), b(BlockKind.OPEN_CONTAINER), b(BlockKind.COND_INVENTORY_FULL) /* ignored */)), null, 0);
        int pressTick = -1;
        for (int t = 1; t <= 80 && r.isActive(); t++) {
            s.tick = t;
            r.tick();
            if (pressTick < 0 && s.log.stream().anyMatch(l -> l.contains(":press:key.mouse.right"))) {
                pressTick = t;
                w.chestOpen = true; // the server opens the chest
            }
        }
        assertTrue(pressTick > 1, "turned toward the chest first, then pressed use (tick " + pressTick + ")");
        double dx = 2.5, dz = 1.5;
        double wantYaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
        assertEquals(0, ScriptRunner.wrap(wantYaw - s.yaw), 1.6, "camera points at the chest");
        assertTrue(count(s, ":release:key.mouse.right") >= 1);
        assertFalse(r.isActive());
    }

    @Test
    void openChestSkipsWhenNothingIsInReach() {
        FakeSink s = new FakeSink();
        World w = new World(s);
        w.chest = new double[]{10.5, 64.5, 0.5}; // 10 blocks away, reach is 4
        ScriptRunner r = new ScriptRunner(s, w);
        r.start(doc(List.of(b(BlockKind.EVENT_START), b(BlockKind.OPEN_CONTAINER))), null, 0);
        run(r, s, 20);
        assertEquals(0, count(s, "key.mouse.right"));
    }

    @Test
    void depositMovesItemsAtHumanPaceUntilNothingIsLeft() {
        List<String> clicks = new ArrayList<>();
        FakeSink s = new FakeSink() {
            int left = 5;
            @Override public boolean transferOne(String filter, boolean into, boolean keepHotbar) {
                if (left == 0) return false;
                left--;
                clicks.add(tick + ":" + filter + ":" + into + ":" + keepHotbar);
                return true;
            }
        };
        World w = new World(s);
        w.chestOpen = true;
        ScriptRunner r = new ScriptRunner(s, w);
        ActionBlock dep = b(BlockKind.DEPOSIT_ITEMS);
        dep.setValue("#minecraft:logs");
        r.start(doc(List.of(b(BlockKind.EVENT_START), dep)), null, 0);
        run(r, s, 100);
        assertEquals(5, clicks.size());
        assertTrue(clicks.get(0).endsWith(":#minecraft:logs:true:true"), clicks.toString());
        int t0 = Integer.parseInt(clicks.get(0).split(":")[0]);
        int t1 = Integer.parseInt(clicks.get(1).split(":")[0]);
        assertEquals(ScriptRunner.TRANSFER_INTERVAL_TICKS, t1 - t0);
    }

    @Test
    void withdrawStopsAfterTheRequestedStacks() {
        int[] taken = {0};
        FakeSink s = new FakeSink() {
            @Override public boolean transferOne(String filter, boolean into, boolean keepHotbar) {
                assertFalse(into);
                taken[0]++;
                return true;
            }
        };
        World w = new World(s);
        w.chestOpen = true;
        ScriptRunner r = new ScriptRunner(s, w);
        ActionBlock take = b(BlockKind.WITHDRAW_ITEMS);
        take.setNumber(3);
        r.start(doc(List.of(b(BlockKind.EVENT_START), take, b(BlockKind.CLOSE_CONTAINER))), null, 0);
        run(r, s, 100);
        assertEquals(3, taken[0]);
    }

    @Test
    void depositDoesNothingWithoutAnOpenChest() {
        int[] calls = {0};
        FakeSink s = new FakeSink() {
            @Override public boolean transferOne(String f, boolean i, boolean k) { calls[0]++; return true; }
        };
        ScriptRunner r = new ScriptRunner(s, new World(s));
        r.start(doc(List.of(b(BlockKind.EVENT_START), b(BlockKind.DEPOSIT_ITEMS))), null, 0);
        run(r, s, 20);
        assertEquals(0, calls[0]);
    }

    @Test
    void attackTurnsLikeAPersonAndHitsOnlyWhenAimedAndCharged() {
        FakeSink s = new FakeSink();
        World w = new World(s);
        w.mob = new double[]{42, 2, 64, 1}; // to the side, 2.2 blocks away
        w.strength = 0.5f;
        ScriptRunner r = new ScriptRunner(s, w);
        r.start(doc(List.of(b(BlockKind.EVENT_START), b(BlockKind.ATTACK_NEAREST))), null, 0);
        double lastYaw = s.yaw;
        double maxStep = 0;
        for (int t = 1; t <= 20; t++) {
            s.tick = t;
            r.tick();
            maxStep = Math.max(maxStep, Math.abs(ScriptRunner.wrap(s.yaw - lastYaw)));
            lastYaw = s.yaw;
        }
        assertTrue(maxStep <= ScriptRunner.AIM_MAX_STEP + 1e-9, "turn speed " + maxStep);
        assertEquals(0, count(s, "key.mouse.left"), "no hit while the attack is not charged");
        w.strength = 1f;
        run(r, s, 60);
        assertEquals(1, count(s, ":press:key.mouse.left"), "exactly one hit");
    }

    @Test
    void attackIgnoresMobsOutOfReach() {
        FakeSink s = new FakeSink();
        World w = new World(s);
        w.mob = new double[]{7, 0, 64, 5}; // 5 blocks away
        ScriptRunner r = new ScriptRunner(s, w);
        ActionBlock hit = b(BlockKind.ATTACK_NEAREST);
        hit.setNumber(10); // asked for more than the reach limit
        r.start(doc(List.of(b(BlockKind.EVENT_START), hit)), null, 0);
        run(r, s, 60);
        assertEquals(0, count(s, "key.mouse.left"));
        assertEquals(0, s.yaw, 1e-9, "does not even turn toward it");
    }

    @Test
    void lookAtNearestFollowsForTheGivenTime() {
        FakeSink s = new FakeSink();
        World w = new World(s);
        w.mob = new double[]{3, 0, 64, 6};
        ScriptRunner r = new ScriptRunner(s, w);
        ActionBlock look = b(BlockKind.LOOK_AT_NEAREST);
        look.setDuration(2);
        r.start(doc(List.of(b(BlockKind.EVENT_START), look)), null, 0);
        int ticks = run(r, s, 200);
        assertTrue(ticks >= 40 && ticks <= 45, "followed for ~2 s: " + ticks);
        assertEquals(3, w.crosshairEntityId());
    }

    @Test
    void serverPolicySkipsBlocksAndCanStopEverything() {
        List<String> blocked = new ArrayList<>();
        FakeSink s = new FakeSink();
        World w = new World(s);
        w.mob = new double[]{1, 1, 64, 1};
        w.disabled.add("combat");
        ScriptRunner r = new ScriptRunner(s, w);
        r.setListener(new ScriptRunner.Listener() {
            public void onStopped(ScriptRunner.StopReason reason, String detail) { blocked.add("stop:" + reason); }
            public void onBlocked(BlockKind kind, String feature) { blocked.add(kind + ":" + feature); }
        });
        ActionBlock say = b(BlockKind.SAY);
        say.setValue("after");
        r.start(doc(List.of(b(BlockKind.EVENT_START), b(BlockKind.ATTACK_NEAREST), say)), null, 0);
        run(r, s, 40);
        assertTrue(blocked.contains("ATTACK_NEAREST:combat"), blocked.toString());
        assertEquals(0, count(s, "key.mouse.left"));
        assertEquals(1, count(s, ":say:after"), "the rest of the script still runs");

        w.disabled.add("scripts");
        r.start(doc(List.of(b(BlockKind.EVENT_START), say)), null, 0);
        run(r, s, 40);
        assertTrue(blocked.contains("stop:SERVER_POLICY"), blocked.toString());
    }

    @Test
    void cameraLookGivesTheGameOneTickBeforeTheNextBlock() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, new World(s));
        ActionBlock look = b(BlockKind.CAMERA_LOOK);
        ActionBlock click = b(BlockKind.MOUSE_CLICK);
        r.start(doc(List.of(b(BlockKind.EVENT_START), look, click)), null, 0);
        run(r, s, 20);
        int lookTick = Integer.parseInt(s.log.stream().filter(l -> l.endsWith(":look")).findFirst().orElseThrow().split(":")[0]);
        int clickTick = Integer.parseInt(s.log.stream().filter(l -> l.contains(":press:")).findFirst().orElseThrow().split(":")[0]);
        assertEquals(lookTick + 1, clickTick);
    }

    @Test
    void recordingAimsAtTheClickedBlockAndReturnsToCheckpoints() {
        ScriptSettings settings = new ScriptSettings();
        Recording rec = new Recording(0, 0);
        rec.setStartPosition(0, 64, 0);
        for (int i = 0; i < 4; i++) rec.addTick(0, 0);
        rec.addEvent(RecordedEvent.Type.PRESS, "key.keyboard.w");
        for (int i = 0; i < 20; i++) rec.addTick(0, 0);
        rec.addEvent(RecordedEvent.Type.RELEASE, "key.keyboard.w");
        for (int i = 0; i < 6; i++) rec.addTick(0, 0);
        rec.addCheckpoint(0.31, 64, 4.12, 15, 20);
        for (int i = 0; i < 3; i++) rec.addTick(0, 0);
        rec.addEvent(RecordedEvent.Type.TAP, "key.mouse.right", new double[]{1.25, 63.999, 5.5});
        for (int i = 0; i < 5; i++) rec.addTick(0, 0);
        List<ActionBlock> blocks = RecordingCompressor.compress(rec, settings);
        List<BlockKind> kinds = blocks.stream().map(ActionBlock::kind).toList();
        int go = kinds.lastIndexOf(BlockKind.GO_TO);
        assertTrue(go > 2, "a checkpoint after the walk: " + kinds);
        assertEquals(4.12, blocks.get(go).number3(), 1e-9);
        assertEquals(BlockKind.CAMERA_LOOK, kinds.get(go + 1));
        assertEquals(15, blocks.get(go + 1).number(), 1e-9);
        int click = kinds.indexOf(BlockKind.MOUSE_CLICK);
        assertEquals(BlockKind.CAMERA_LOOK_AT, kinds.get(click - 1), "aims at the clicked point first: " + kinds);
        assertEquals(5.5, blocks.get(click - 1).number3(), 1e-9);

        settings.setRecordPosition(false);
        List<BlockKind> noPos = RecordingCompressor.compress(rec, settings).stream().map(ActionBlock::kind).toList();
        assertFalse(noPos.contains(BlockKind.GO_TO));
        settings.setRecordPosition(true);
        settings.setRecordCamera(false);
        List<BlockKind> noCam = RecordingCompressor.compress(rec, settings).stream().map(ActionBlock::kind).toList();
        assertFalse(noCam.contains(BlockKind.CAMERA_LOOK_AT), "no aiming when the camera is not recorded");
    }

    @Test
    void newBlocksSurviveSaveAndLoad() throws Exception {
        ActionBlock dep = b(BlockKind.DEPOSIT_ITEMS);
        dep.setValue("#minecraft:logs");
        ActionBlock ifb = b(BlockKind.IF);
        ifb.slotA().add(b(BlockKind.COND_INVENTORY_FULL));
        ifb.children().add(dep);
        ScriptDocument d = doc(List.of(b(BlockKind.WHEN_INVENTORY_FULL), ifb));
        ScriptDocument back = com.ispepelitel.actionscheduler.storage.ScriptCodec.fromJson(
                com.ispepelitel.actionscheduler.storage.ScriptCodec.toJson(d));
        ActionBlock ifBack = back.stacks().get(0).blocks().get(1);
        assertEquals(BlockKind.COND_INVENTORY_FULL, ifBack.slotA().get(0).kind());
        assertEquals("#minecraft:logs", ifBack.children().get(0).value());
        assertEquals(1, ifBack.children().get(0).number2(), 1e-9, "keep hotbar by default");
    }

    @Test
    void healthTriggerPlusOffhandIsNeverInstant() {
        for (int round = 0; round < 15; round++) {
            List<Integer> swaps = new ArrayList<>();
            boolean[] offhand = {false};
            FakeSink s = new FakeSink() {
                @Override public boolean equipOffhand(String filter) {
                    swaps.add(tick);
                    offhand[0] = true;
                    return true;
                }
            };
            World w = new World(s) {
                @Override public boolean offhandMatches(String item) { return offhand[0]; }
            };
            w.health = 20;
            ScriptRunner r = new ScriptRunner(s, w);
            ActionBlock hat = b(BlockKind.WHEN_HEALTH_BELOW);
            hat.setNumber(8);
            r.start(doc(List.of(hat, b(BlockKind.EQUIP_OFFHAND))), null, 0);
            for (int t = 1; t <= 3; t++) { s.tick = t; r.tick(); }
            w.health = 5; // hit hard at tick 4
            for (int t = 4; t <= 60; t++) { s.tick = t; r.tick(); }
            assertEquals(1, swaps.size(), "one swap");
            int delay = swaps.get(0) - 4;
            // trigger reaction (6-12 ticks) + offhand reaction (6-14 ticks)
            assertTrue(delay >= 11 && delay <= 28, "human reaction, was " + delay + " ticks");
            r.stop(ScriptRunner.StopReason.USER, null);
        }
    }

    @Test
    void offhandDoesNothingWhenTheTotemIsAlreadyThere() {
        int[] swaps = {0};
        FakeSink s = new FakeSink() {
            @Override public boolean equipOffhand(String filter) { swaps[0]++; return true; }
        };
        World w = new World(s) {
            @Override public boolean offhandMatches(String item) { return true; }
        };
        ScriptRunner r = new ScriptRunner(s, w);
        r.start(doc(List.of(b(BlockKind.EVENT_START), b(BlockKind.EQUIP_OFFHAND))), null, 0);
        int ticks = run(r, s, 40);
        assertEquals(0, swaps[0]);
        assertTrue(ticks <= 2, "no waiting when nothing is needed");
    }

    @Test
    void reactionTimeCannotBeSetBelowTheMinimum() {
        ActionBlock e = b(BlockKind.EQUIP_OFFHAND);
        e.setNumber(0);
        e.setNumber2(0);
        e.normalize();
        assertEquals(ActionBlock.MIN_REACTION_SECONDS, e.number(), 1e-9);
        assertTrue(e.number2() >= e.number());
    }

    @Test
    void worldTriggersWaitAReactionTimeButKeysDoNot() {
        for (int round = 0; round < 10; round++) {
            FakeSink s = new FakeSink();
            World w = new World(s);
            ScriptRunner r = new ScriptRunner(s, w);
            ActionBlock full = b(BlockKind.WHEN_INVENTORY_FULL);
            ActionBlock key = b(BlockKind.WHEN_KEY);
            key.setValue("key.keyboard.g");
            ActionBlock a = b(BlockKind.KEY_TAP);
            a.setValue("key.keyboard.a");
            ActionBlock k = b(BlockKind.KEY_TAP);
            k.setValue("key.keyboard.k");
            r.start(doc(List.of(full, a), List.of(key, k)), null, 0);
            s.tick = 1;
            r.tick();
            w.free = 0;
            w.keyDown = "key.keyboard.g";
            int fullAt = -1, keyAt = -1;
            for (int t = 2; t <= 40; t++) {
                s.tick = t;
                r.tick();
                if (fullAt < 0 && count(s, ":press:key.keyboard.a") > 0) fullAt = t;
                if (keyAt < 0 && count(s, ":press:key.keyboard.k") > 0) keyAt = t;
            }
            assertEquals(2, keyAt, "a key the player presses starts at once");
            assertTrue(fullAt - 2 >= ScriptRunner.REACTION_MIN && fullAt - 2 <= ScriptRunner.REACTION_MAX,
                    "inventory trigger waits a reaction time: " + (fullAt - 2));
            r.stop(ScriptRunner.StopReason.USER, null);
        }
    }

    @Test
    void healthConditionSeesTheHealthOfAMomentAgo() {
        FakeSink s = new FakeSink();
        World w = new World(s);
        w.health = 20;
        ScriptRunner r = new ScriptRunner(s, w);
        ActionBlock wait = b(BlockKind.WAIT_UNTIL);
        ActionBlock low = b(BlockKind.COND_HEALTH_BELOW);
        low.setNumber(8);
        wait.slotA().add(low);
        ActionBlock a = b(BlockKind.KEY_TAP);
        a.setValue("key.keyboard.a");
        r.start(doc(List.of(b(BlockKind.EVENT_START), wait, a)), null, 0);
        for (int t = 1; t <= 10; t++) { s.tick = t; r.tick(); }
        w.health = 4;
        int at = -1;
        for (int t = 11; t <= 40 && at < 0; t++) {
            s.tick = t;
            r.tick();
            if (count(s, ":press:key.keyboard.a") > 0) at = t;
        }
        assertTrue(at - 11 >= ScriptRunner.REACTION_TICKS - 1, "noticed after " + (at - 11) + " ticks");
    }

    @Test
    void neverHitsPlayers() {
        FakeSink s = new FakeSink();
        World w = new World(s) {
            @Override public double[] nearestMobToHit(String f, double r) { return null; } // only a player is near
        };
        w.mob = new double[]{9, 1, 64, 1};
        ScriptRunner r = new ScriptRunner(s, w);
        ActionBlock hit = b(BlockKind.ATTACK_NEAREST);
        hit.setValue("player");
        r.start(doc(List.of(b(BlockKind.EVENT_START), hit)), null, 0);
        run(r, s, 40);
        assertEquals(0, count(s, "key.mouse.left"));
    }
}
