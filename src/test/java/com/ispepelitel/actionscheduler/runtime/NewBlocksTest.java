package com.ispepelitel.actionscheduler.runtime;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.Condition;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.storage.ScriptCodec;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Conditions, If/else, event hats, look-at-point, inventory and Scratch-style blocks. */
class NewBlocksTest {

    static class Probe implements WorldProbe {
        boolean ground, water, sneak;
        float health = 20;
        int food = 20;
        String held = "";
        List<String> inventory = new ArrayList<>();
        double playerDist = Double.POSITIVE_INFINITY;
        String keyDown = "";
        double[] eye = {0, 64, 0};
        public boolean onGround() { return ground; }
        public boolean inWater() { return water; }
        public boolean sneaking() { return sneak; }
        public float health() { return health; }
        public int food() { return food; }
        public String heldItemId() { return held; }
        public double nearestPlayerDistance() { return playerDist; }
        public boolean keyDown(String k) { return k.equals(keyDown); }
        public double[] eyePosition() { return eye; }
        public boolean hasItem(String item) {
            for (String id : inventory) if (ItemMatch.matches(id, item)) return true;
            return false;
        }
        public float yaw() { return 0; }
        public float pitch() { return 0; }
    }

    static ActionBlock b(BlockKind k) { return ActionBlock.of(k); }

    static ActionBlock tap(String key) {
        ActionBlock t = b(BlockKind.KEY_TAP);
        t.setValue(key);
        return t;
    }

    static ActionBlock cond(BlockKind k, Condition c, ActionBlock... inside) {
        ActionBlock x = b(k);
        x.setCondition(c);
        x.children().addAll(List.of(inside));
        return x;
    }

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

    static boolean pressed(FakeSink s, String key) {
        return s.log.stream().anyMatch(l -> l.contains(":press:" + key));
    }

    @Test
    void ifRunsBodyOnlyWhenTrue() {
        Probe p = new Probe();
        p.ground = true;
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        r.start(doc(List.of(b(BlockKind.EVENT_START), cond(BlockKind.IF, Condition.ON_GROUND, tap("key.keyboard.a")),
                cond(BlockKind.IF, Condition.IN_WATER, tap("key.keyboard.b")))), null, 0);
        run(r, s, 50);
        assertTrue(pressed(s, "key.keyboard.a"));
        assertFalse(pressed(s, "key.keyboard.b"));
    }

    @Test
    void ifElsePicksBranch() {
        Probe p = new Probe();
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        ActionBlock ie = cond(BlockKind.IF_ELSE, Condition.SNEAKING, tap("key.keyboard.a"));
        ie.elseChildren().add(tap("key.keyboard.b"));
        r.start(doc(List.of(b(BlockKind.EVENT_START), ie)), null, 0);
        run(r, s, 50);
        assertFalse(pressed(s, "key.keyboard.a"));
        assertTrue(pressed(s, "key.keyboard.b"));
    }

    @Test
    void waitUntilBlocksUntilTrue() {
        Probe p = new Probe();
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        r.start(doc(List.of(b(BlockKind.EVENT_START), cond(BlockKind.WAIT_UNTIL, Condition.ON_GROUND), tap("key.keyboard.a"))), null, 0);
        for (int t = 1; t <= 10; t++) { s.tick = t; r.tick(); }
        assertFalse(pressed(s, "key.keyboard.a"));
        p.ground = true;
        run(r, s, 50);
        assertTrue(pressed(s, "key.keyboard.a"));
        assertFalse(r.isActive());
    }

    @Test
    void repeatUntilStopsWhenConditionTurnsTrue() {
        Probe p = new Probe();
        p.health = 20;
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        ActionBlock ru = cond(BlockKind.REPEAT_UNTIL, Condition.HEALTH_BELOW, tap("key.keyboard.a"));
        ru.setNumber(10);
        r.start(doc(List.of(b(BlockKind.EVENT_START), ru)), null, 0);
        for (int t = 1; t <= 9; t++) { s.tick = t; r.tick(); }
        long before = s.log.stream().filter(l -> l.contains("press")).count();
        assertTrue(before >= 3, "loop body ran: " + before);
        p.health = 5;
        run(r, s, 50);
        assertFalse(r.isActive());
    }

    @Test
    void holdingAndHasItemMatchByPartOfName() {
        Probe p = new Probe();
        p.held = "minecraft:diamond_pickaxe";
        p.inventory.add("minecraft:cooked_beef");
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        ActionBlock holding = cond(BlockKind.IF, Condition.HOLDING, tap("key.keyboard.a"));
        holding.setValue("pickaxe");
        ActionBlock has = cond(BlockKind.IF, Condition.HAS_ITEM, tap("key.keyboard.b"));
        has.setValue("beef");
        ActionBlock hasNot = cond(BlockKind.IF, Condition.HAS_ITEM, tap("key.keyboard.c"));
        hasNot.setValue("minecraft:bread");
        r.start(doc(List.of(b(BlockKind.EVENT_START), holding, has, hasNot)), null, 0);
        run(r, s, 50);
        assertTrue(pressed(s, "key.keyboard.a"));
        assertTrue(pressed(s, "key.keyboard.b"));
        assertFalse(pressed(s, "key.keyboard.c"));
    }

    @Test
    void playerNearHatFiresOnApproachOnly() {
        Probe p = new Probe();
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        ActionBlock hat = b(BlockKind.WHEN_PLAYER_NEAR);
        hat.setNumber(8);
        r.start(doc(List.of(hat, tap("key.keyboard.a"))), null, 0);
        for (int t = 1; t <= 5; t++) { s.tick = t; r.tick(); }
        assertFalse(pressed(s, "key.keyboard.a"));
        p.playerDist = 4;
        for (int t = 6; t <= 30; t++) { s.tick = t; r.tick(); }
        assertEquals(1, s.log.stream().filter(l -> l.contains("press:key.keyboard.a")).count(),
                "fires once per approach, not every tick while near");
        assertTrue(r.isActive(), "keeps listening");
        p.playerDist = 50;
        for (int t = 31; t <= 35; t++) { s.tick = t; r.tick(); }
        p.playerDist = 3;
        for (int t = 36; t <= 60; t++) { s.tick = t; r.tick(); }
        assertEquals(2, s.log.stream().filter(l -> l.contains("press:key.keyboard.a")).count());
        r.stop(ScriptRunner.StopReason.USER, null);
    }

    @Test
    void whenKeyAndHealthHats() {
        Probe p = new Probe();
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        ActionBlock k = b(BlockKind.WHEN_KEY);
        k.setValue("key.keyboard.g");
        ActionBlock h = b(BlockKind.WHEN_HEALTH_BELOW);
        h.setNumber(6);
        r.start(doc(List.of(k, tap("key.keyboard.a")), List.of(h, tap("key.keyboard.b"))), null, 0);
        p.keyDown = "key.keyboard.g";
        p.health = 4;
        for (int t = 1; t <= 30; t++) { s.tick = t; r.tick(); }
        assertTrue(pressed(s, "key.keyboard.a"));
        assertTrue(pressed(s, "key.keyboard.b"));
        r.stop(ScriptRunner.StopReason.USER, null);
    }

    @Test
    void broadcastStartsReceiversAndRunEnds() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, new Probe());
        ActionBlock send = b(BlockKind.BROADCAST);
        send.setValue("go");
        ActionBlock recv = b(BlockKind.WHEN_RECEIVE);
        recv.setValue("go");
        ActionBlock other = b(BlockKind.WHEN_RECEIVE);
        other.setValue("other");
        r.start(doc(List.of(b(BlockKind.EVENT_START), send), List.of(recv, tap("key.keyboard.a")),
                List.of(other, tap("key.keyboard.b"))), null, 0);
        run(r, s, 100);
        assertTrue(pressed(s, "key.keyboard.a"));
        assertFalse(pressed(s, "key.keyboard.b"));
        assertFalse(r.isActive(), "nothing left that could send a message");
    }

    @Test
    void lookAtPointAimsAtCoordinates() {
        Probe p = new Probe();
        p.eye = new double[]{0, 64, 0};
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        ActionBlock look = b(BlockKind.CAMERA_LOOK_AT);
        look.setNumber(0);
        look.setNumber2(64);
        look.setNumber3(10); // straight south (+Z) -> yaw 0
        look.setDuration(0);
        r.start(doc(List.of(b(BlockKind.EVENT_START), look)), null, 0);
        run(r, s, 20);
        assertEquals(0, ((s.yaw % 360) + 360) % 360, 0.01);
        assertEquals(0, s.pitch, 0.01);

        ActionBlock east = b(BlockKind.CAMERA_LOOK_AT);
        east.setNumber(10);
        east.setNumber2(54);
        east.setNumber3(0); // east (+X) and 45 degrees down -> yaw -90, pitch 45
        east.setDuration(0);
        r.start(doc(List.of(b(BlockKind.EVENT_START), east)), null, 0);
        run(r, s, 20);
        assertEquals(270, ((s.yaw % 360) + 360) % 360, 0.01);
        assertEquals(45, s.pitch, 0.01);
    }

    @Test
    void inventoryAndSayBlocksReachTheSink() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, new Probe());
        ActionBlock take = b(BlockKind.TAKE_ITEM);
        take.setValue("pickaxe");
        take.setNumber(3);
        ActionBlock sel = b(BlockKind.SELECT_SLOT);
        sel.setNumber(9);
        ActionBlock say = b(BlockKind.SAY);
        say.setValue("Привет");
        say.setNumber(1);
        r.start(doc(List.of(b(BlockKind.EVENT_START), take, sel, say)), null, 0);
        run(r, s, 100);
        assertTrue(s.log.contains("1:take:pickaxe:2"), s.log.toString());
        assertTrue(s.log.stream().anyMatch(l -> l.endsWith(":slot:8")), s.log.toString());
        assertTrue(s.log.stream().anyMatch(l -> l.contains(":say:Привет:20")), s.log.toString());
    }

    @Test
    void waitRandomStaysInRange() {
        for (int i = 0; i < 20; i++) {
            FakeSink s = new FakeSink();
            ScriptRunner r = new ScriptRunner(s, new Probe());
            ActionBlock w = b(BlockKind.WAIT_RANDOM);
            w.setNumber(0.5);
            w.setNumber2(1.0);
            r.start(doc(List.of(b(BlockKind.EVENT_START), w, tap("key.keyboard.a"))), null, 0);
            run(r, s, 100);
            int at = Integer.parseInt(s.log.get(0).split(":")[0]);
            assertTrue(at >= 10 && at <= 22, "pressed at tick " + at);
        }
    }

    @Test
    void newFieldsSurviveSaveAndLoad() throws Exception {
        ActionBlock ie = cond(BlockKind.IF_ELSE, Condition.HAS_ITEM, tap("key.keyboard.a"));
        ie.setValue("bread");
        ie.elseChildren().add(tap("key.keyboard.b"));
        ActionBlock look = b(BlockKind.CAMERA_LOOK_AT);
        look.setNumber(1.5);
        look.setNumber2(70);
        look.setNumber3(-3.5);
        ScriptDocument d = doc(List.of(b(BlockKind.EVENT_START), ie, look));
        ScriptDocument back = ScriptCodec.fromJson(ScriptCodec.toJson(d));
        List<ActionBlock> blocks = back.stacks().get(0).blocks();
        ActionBlock ie2 = blocks.get(1);
        assertEquals(BlockKind.IF_ELSE, ie2.kind());
        // 0.3.0 kept the condition on the If block; loading moves it into a condition block in the slot
        assertNull(ie2.condition());
        assertEquals(BlockKind.COND_HAS_ITEM, ie2.slotA().get(0).kind());
        assertEquals("bread", ie2.slotA().get(0).value());
        assertEquals(1, ie2.children().size());
        assertEquals("key.keyboard.b", ie2.elseChildren().get(0).value());
        assertEquals(-3.5, blocks.get(2).number3(), 1e-9);
    }

    @Test
    void itemMatchRules() {
        assertTrue(ItemMatch.matches("minecraft:diamond_pickaxe", "pickaxe"));
        assertTrue(ItemMatch.matches("minecraft:diamond_pickaxe", "Diamond Pickaxe"));
        assertTrue(ItemMatch.matches("minecraft:diamond_pickaxe", "minecraft:diamond_pickaxe"));
        assertFalse(ItemMatch.matches("minecraft:diamond_pickaxe", "minecraft:pickaxe"));
        assertFalse(ItemMatch.matches("", "pickaxe"));
        assertEquals(2, ItemMatch.score("minecraft:stone", "stone"));
        assertEquals(1, ItemMatch.score("minecraft:stone_bricks", "stone"));
    }

    static ActionBlock condBlock(BlockKind k) { return ActionBlock.of(k); }

    static ActionBlock ifWith(ActionBlock condition, ActionBlock... inside) {
        ActionBlock x = b(BlockKind.IF);
        if (condition != null) x.slotA().add(condition);
        x.children().addAll(List.of(inside));
        return x;
    }

    @Test
    void andOrNotCombineConditionBlocks() {
        Probe p = new Probe();
        p.ground = true;
        p.health = 5;
        ActionBlock and = b(BlockKind.AND);
        and.slotA().add(condBlock(BlockKind.COND_ON_GROUND));
        ActionBlock hp = condBlock(BlockKind.COND_HEALTH_BELOW);
        hp.setNumber(8);
        and.slotB().add(hp);
        ActionBlock or = b(BlockKind.OR);
        or.slotA().add(condBlock(BlockKind.COND_IN_WATER));
        or.slotB().add(condBlock(BlockKind.COND_SNEAKING));
        ActionBlock not = b(BlockKind.NOT);
        not.slotA().add(condBlock(BlockKind.COND_IN_WATER));
        ActionBlock halfAnd = b(BlockKind.AND);
        halfAnd.slotA().add(condBlock(BlockKind.COND_ON_GROUND));
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        r.start(doc(List.of(b(BlockKind.EVENT_START), ifWith(and, tap("key.keyboard.a")), ifWith(or, tap("key.keyboard.b")),
                ifWith(not, tap("key.keyboard.c")), ifWith(null, tap("key.keyboard.d")),
                ifWith(halfAnd, tap("key.keyboard.e")))), null, 0);
        run(r, s, 50);
        assertTrue(pressed(s, "key.keyboard.a"), "ground and health<8");
        assertFalse(pressed(s, "key.keyboard.b"), "water or sneaking");
        assertTrue(pressed(s, "key.keyboard.c"), "not in water");
        assertFalse(pressed(s, "key.keyboard.d"), "empty slot is false");
        assertFalse(pressed(s, "key.keyboard.e"), "'and' with an empty side is false");
    }

    @Test
    void chanceAndLookingAt() {
        Probe p = new Probe() {
            public String lookingAtBlockId() { return "minecraft:oak_log"; }
        };
        ActionBlock look = condBlock(BlockKind.COND_LOOKING_AT);
        look.setValue("log");
        ActionBlock never = condBlock(BlockKind.COND_CHANCE);
        never.setNumber(0);
        ActionBlock always = condBlock(BlockKind.COND_CHANCE);
        always.setNumber(100);
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        r.start(doc(List.of(b(BlockKind.EVENT_START), ifWith(look, tap("key.keyboard.a")), ifWith(never, tap("key.keyboard.b")),
                ifWith(always, tap("key.keyboard.c")))), null, 0);
        run(r, s, 50);
        assertTrue(pressed(s, "key.keyboard.a"));
        assertFalse(pressed(s, "key.keyboard.b"));
        assertTrue(pressed(s, "key.keyboard.c"));
    }

    @Test
    void chatHatFiresOnMatchingMessagesAndPrivateFilter() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, new Probe());
        ActionBlock any = b(BlockKind.WHEN_CHAT);
        any.setValue("привет");
        ActionBlock pm = b(BlockKind.WHEN_CHAT);
        pm.setValue("");
        pm.setNumber(1);
        r.start(doc(List.of(any, tap("key.keyboard.a")), List.of(pm, tap("key.keyboard.b"))), null, 0);
        s.tick = 1;
        r.tick();
        r.onChat("<Steve> ПРИВЕТ всем", false);
        for (int t = 2; t <= 20; t++) { s.tick = t; r.tick(); }
        assertTrue(pressed(s, "key.keyboard.a"), "case-insensitive match");
        assertFalse(pressed(s, "key.keyboard.b"), "public message does not fire the private-only hat");
        r.onChat("Alex whispers to you: hi", true);
        for (int t = 21; t <= 40; t++) { s.tick = t; r.tick(); }
        assertTrue(pressed(s, "key.keyboard.b"));
        assertTrue(r.isActive());
        r.stop(ScriptRunner.StopReason.USER, null);
    }

    @Test
    void sendChatIsRateLimited() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, new Probe());
        ActionBlock a = b(BlockKind.SEND_CHAT);
        a.setValue("one");
        ActionBlock c = b(BlockKind.SEND_CHAT);
        c.setValue("/home");
        r.start(doc(List.of(b(BlockKind.EVENT_START), a, c)), null, 0);
        run(r, s, 100);
        List<String> chats = s.log.stream().filter(l -> l.contains(":chat:")).toList();
        assertEquals(2, chats.size(), s.log.toString());
        int t1 = Integer.parseInt(chats.get(0).split(":")[0]);
        int t2 = Integer.parseInt(chats.get(1).split(":")[0]);
        assertTrue(t2 - t1 >= ScriptRunner.CHAT_INTERVAL_TICKS, "second message waits: " + chats);
        assertTrue(chats.get(1).endsWith(":/home"));
    }

    /** Fake player that walks 0.2 blocks/tick (0.06 sneaking) towards where the camera faces. */
    static final class Walker extends Probe {
        double x, z, yaw;
        boolean forward, sneak;
        final double[] wall; // optional {minZ}: cannot go past this z unless jumping
        boolean jumped;
        Walker(double x, double z, double[] wall) { this.x = x; this.z = z; this.wall = wall; }
        public double[] position() { return new double[]{x, 64, z}; }
        public float yaw() { return (float) yaw; }
        void step() {
            if (!forward) return;
            double speed = sneak ? 0.06 : 0.2;
            double rad = Math.toRadians(yaw);
            double nz = z + Math.cos(rad) * speed;
            if (wall != null && nz > wall[0] && z <= wall[0] && !jumped) nz = z;
            x += -Math.sin(rad) * speed;
            z = nz;
        }
    }

    @Test
    void goToWalksBackToTheStartPoint() {
        Walker w = new Walker(3, -2, null);
        FakeSink s = new FakeSink() {
            @Override public void look(double y, double p) { super.look(y, p); if (!Double.isNaN(y)) w.yaw = y; }
            @Override public void walk(boolean f, boolean sn, boolean j) { super.walk(f, sn, j); w.forward = f; w.sneak = sn; if (j) w.jumped = true; }
        };
        ScriptRunner r = new ScriptRunner(s, w);
        ActionBlock go = b(BlockKind.GO_TO);
        go.setNumber(0);
        go.setNumber2(64);
        go.setNumber3(0);
        r.start(doc(List.of(b(BlockKind.EVENT_START), go, tap("key.keyboard.a"))), null, 0);
        int t = 0;
        while (r.isActive() && t < 400) {
            s.tick = ++t;
            r.tick();
            w.step();
        }
        assertFalse(r.isActive());
        assertTrue(Math.hypot(w.x, w.z) <= ScriptRunner.GO_TO_PRECISION + 0.07, "ended at " + w.x + "," + w.z);
        assertFalse(w.forward, "keys released");
        assertTrue(pressed(s, "key.keyboard.a"), "continues after arriving");
        assertTrue(s.log.stream().anyMatch(l -> l.endsWith(":walk:true:true:false")), "sneaks near the point");
    }

    @Test
    void goToJumpsWhenStuckAndGivesUpAfterTimeout() {
        Walker w = new Walker(0, 0, new double[]{0.5});
        FakeSink s = new FakeSink() {
            @Override public void look(double y, double p) { super.look(y, p); if (!Double.isNaN(y)) w.yaw = y; }
            @Override public void walk(boolean f, boolean sn, boolean j) { super.walk(f, sn, j); w.forward = f; w.sneak = sn; if (j) w.jumped = true; }
        };
        ScriptRunner r = new ScriptRunner(s, w);
        ActionBlock go = b(BlockKind.GO_TO);
        go.setNumber3(3);
        go.setDuration(2);
        r.start(doc(List.of(b(BlockKind.EVENT_START), go)), null, 0);
        int t = 0;
        while (r.isActive() && t < 400) {
            s.tick = ++t;
            r.tick();
            w.step();
        }
        assertTrue(w.jumped, "jumped over the obstacle");
        assertFalse(r.isActive());

        Walker stuck = new Walker(0, 0, null);
        FakeSink s2 = new FakeSink();
        ScriptRunner r2 = new ScriptRunner(s2, stuck); // never moves
        ActionBlock go2 = b(BlockKind.GO_TO);
        go2.setNumber3(5);
        go2.setDuration(1);
        r2.start(doc(List.of(b(BlockKind.EVENT_START), go2)), null, 0);
        int ticks = run(r2, s2, 400);
        assertTrue(ticks <= 25, "gives up after its timeout: " + ticks);
        assertTrue(s2.log.get(s2.log.size() - 1).endsWith(":walk:false:false:false"));
    }

    @Test
    void stoppingReleasesWalkKeys() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, new Walker(0, 0, null));
        ActionBlock go = b(BlockKind.GO_TO);
        go.setNumber3(50);
        r.start(doc(List.of(b(BlockKind.EVENT_START), go)), null, 0);
        for (int t = 1; t <= 3; t++) { s.tick = t; r.tick(); }
        r.stop(ScriptRunner.StopReason.USER, null);
        assertTrue(s.log.get(s.log.size() - 1).endsWith(":walk:false:false:false"));
    }

    @Test
    void legacyIfConditionMigratesIntoSlot() throws Exception {
        String json = "{\"stacks\":[{\"x\":0,\"y\":0,\"blocks\":[{\"id\":\"h\",\"kind\":\"EVENT_START\"},"
                + "{\"id\":\"i\",\"kind\":\"IF\",\"condition\":\"HEALTH_BELOW\",\"number\":7,"
                + "\"children\":[{\"id\":\"t\",\"kind\":\"KEY_TAP\",\"value\":\"key.keyboard.a\"}]}]}]}";
        ScriptDocument d = ScriptCodec.fromJson(json);
        ActionBlock ifb = d.stacks().get(0).blocks().get(1);
        assertEquals(BlockKind.COND_HEALTH_BELOW, ifb.slotA().get(0).kind());
        assertEquals(7, ifb.slotA().get(0).number(), 1e-9);
        Probe p = new Probe();
        p.health = 3;
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s, p);
        r.start(d, null, 0);
        run(r, s, 50);
        assertTrue(pressed(s, "key.keyboard.a"));
    }
}
