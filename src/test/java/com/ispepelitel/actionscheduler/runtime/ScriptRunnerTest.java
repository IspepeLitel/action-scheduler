package com.ispepelitel.actionscheduler.runtime;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.ScriptSettings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScriptRunnerTest {

    static ActionBlock b(BlockKind k) { return ActionBlock.of(k); }

    static ActionBlock key(BlockKind k, String key, double sec) {
        ActionBlock b = ActionBlock.of(k);
        b.setValue(key);
        b.setNumber(sec);
        return b;
    }

    static ScriptDocument doc(ActionBlock... blocks) {
        ScriptDocument d = new ScriptDocument();
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(blocks))));
        return d;
    }

    /** Runs until the runner stops (or a tick limit), advancing the fake clock. */
    static int run(ScriptRunner r, FakeSink s, int maxTicks) {
        int t = 0;
        while (r.isActive() && t < maxTicks) {
            s.tick = ++t;
            r.tick();
        }
        return t;
    }

    @Test
    void holdKeyPressesForExactDuration() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        assertNull(r.start(doc(b(BlockKind.EVENT_START), key(BlockKind.KEY_HOLD, "key.keyboard.w", 1.0)), null, 0));
        run(r, s, 100);
        assertEquals(List.of("1:press:key.keyboard.w:click", "21:release:key.keyboard.w"), s.log);
        assertFalse(r.isActive());
        assertTrue(s.down.isEmpty());
    }

    @Test
    void waitDelaysNextBlock() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ActionBlock wait = b(BlockKind.WAIT);
        wait.setNumber(0.5);
        r.start(doc(b(BlockKind.EVENT_START), wait, key(BlockKind.KEY_PRESS, "key.keyboard.space", 0),
                key(BlockKind.KEY_RELEASE, "key.keyboard.space", 0)), null, 0);
        run(r, s, 100);
        assertEquals(List.of("11:press:key.keyboard.space:click", "11:release:key.keyboard.space"), s.log);
    }

    @Test
    void tapReleasesNextTick() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        r.start(doc(b(BlockKind.EVENT_START), key(BlockKind.KEY_TAP, "key.keyboard.1", 0),
                key(BlockKind.KEY_TAP, "key.keyboard.2", 0)), null, 0);
        run(r, s, 100);
        assertEquals(List.of("1:press:key.keyboard.1:click", "2:release:key.keyboard.1",
                "2:press:key.keyboard.2:click", "3:release:key.keyboard.2"), s.log);
    }

    @Test
    void mouseClickUsesMouseKey() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ActionBlock click = b(BlockKind.MOUSE_CLICK);
        click.setValue("RIGHT");
        r.start(doc(b(BlockKind.EVENT_START), click), null, 0);
        run(r, s, 10);
        assertEquals("1:press:key.mouse.right:click", s.log.get(0));
    }

    @Test
    void repeatRunsBodyNTimes() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ActionBlock rep = b(BlockKind.REPEAT);
        rep.setRepeatCount(3);
        rep.children().add(key(BlockKind.KEY_TAP, "key.keyboard.e", 0));
        r.start(doc(b(BlockKind.EVENT_START), rep), null, 0);
        run(r, s, 100);
        long presses = s.log.stream().filter(l -> l.contains("press:key.keyboard.e")).count();
        assertEquals(3, presses);
        assertTrue(s.down.isEmpty());
    }

    @Test
    void cameraTurnIsSpreadOverDuration() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ActionBlock turn = b(BlockKind.CAMERA_TURN);
        turn.setNumber(90);
        turn.setNumber2(-30);
        turn.setDuration(0.5);
        r.start(doc(b(BlockKind.EVENT_START), turn), null, 0);
        s.tick = 1;
        r.tick();
        assertEquals(9.0, s.yaw, 1e-9, "first tick gets 1/10 of the turn");
        run(r, s, 100);
        assertEquals(90.0, s.yaw, 1e-6);
        assertEquals(-30.0, s.pitch, 1e-6);
    }

    @Test
    void cameraModeHorizontalIgnoresPitch() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ActionBlock turn = b(BlockKind.CAMERA_TURN);
        turn.setNumber(45);
        turn.setNumber2(20);
        turn.setDuration(0);
        ScriptDocument d = doc(b(BlockKind.EVENT_START), turn);
        d.settings().setCameraMode(ScriptSettings.CameraMode.HORIZONTAL);
        r.start(d, null, 0);
        run(r, s, 10);
        assertEquals(45.0, s.yaw, 1e-9);
        assertEquals(0.0, s.pitch, 1e-9);
    }

    @Test
    void allPartsRunInParallelAndRepeat() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ScriptDocument d = new ScriptDocument();
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(b(BlockKind.EVENT_START),
                key(BlockKind.KEY_HOLD, "key.keyboard.w", 0.5)))));
        d.stacks().add(new BlockStack(200, 0, new ArrayList<>(List.of(b(BlockKind.EVENT_START),
                key(BlockKind.KEY_HOLD, "key.keyboard.d", 0.25)))));
        // a loose stack without a hat must not run
        d.stacks().add(new BlockStack(0, 300, new ArrayList<>(List.of(key(BlockKind.KEY_TAP, "key.keyboard.q", 0)))));
        d.settings().setRepeatCount(2);
        r.start(d, null, 0);
        run(r, s, 200);
        assertTrue(s.log.contains("1:press:key.keyboard.w:click"));
        assertTrue(s.log.contains("1:press:key.keyboard.d:click"));
        assertTrue(s.log.contains("6:release:key.keyboard.d"));
        assertTrue(s.log.contains("11:release:key.keyboard.w"));
        // the second cycle starts in the same tick the first one ends: W never drops for a tick
        assertTrue(s.log.contains("11:press:key.keyboard.w:click"), s.log.toString());
        assertFalse(s.log.stream().anyMatch(l -> l.contains("key.keyboard.q")));
        assertEquals(4, s.log.stream().filter(l -> l.contains(":press:")).count());
    }

    @Test
    void foreverLoopKeepsGoingUntilStopped() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ActionBlock forever = b(BlockKind.REPEAT_FOREVER);
        forever.children().add(key(BlockKind.KEY_PRESS, "key.keyboard.a", 0));
        forever.children().add(key(BlockKind.KEY_RELEASE, "key.keyboard.a", 0));
        r.start(doc(b(BlockKind.EVENT_START), forever), null, 0);
        int ticks = run(r, s, 50);
        assertEquals(50, ticks, "an instant forever loop must not finish or freeze");
        assertTrue(r.isActive());
        r.stop(ScriptRunner.StopReason.USER, null);
        assertFalse(r.isActive());
        assertTrue(s.down.isEmpty());
    }

    @Test
    void stopBlockEndsEverythingAndReleasesKeys() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ScriptRunner.StopReason[] reason = {null};
        r.setListener((why, detail) -> reason[0] = why);
        ScriptDocument d = new ScriptDocument();
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(b(BlockKind.EVENT_START),
                key(BlockKind.KEY_HOLD, "key.keyboard.w", 5)))));
        ActionBlock wait = b(BlockKind.WAIT);
        wait.setNumber(0.25);
        d.stacks().add(new BlockStack(0, 100, new ArrayList<>(List.of(b(BlockKind.EVENT_START), wait,
                b(BlockKind.STOP)))));
        r.start(d, null, 0);
        int ticks = run(r, s, 500);
        assertEquals(6, ticks);
        assertEquals(ScriptRunner.StopReason.STOP_BLOCK, reason[0]);
        assertTrue(s.down.isEmpty(), "held W must be released by STOP");
    }

    @Test
    void pauseReleasesAndResumeRepresses() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        r.start(doc(b(BlockKind.EVENT_START), key(BlockKind.KEY_HOLD, "key.keyboard.w", 1.0)), null, 0);
        s.tick = 1;
        r.tick();
        assertTrue(s.down.contains("key.keyboard.w"));
        r.setPaused(true);
        assertFalse(s.down.contains("key.keyboard.w"));
        for (int i = 0; i < 100; i++) r.tick(); // no progress while paused
        r.setPaused(false);
        assertTrue(s.down.contains("key.keyboard.w"));
        assertTrue(s.log.get(s.log.size() - 1).endsWith("press:key.keyboard.w"), "re-press must not click");
        int more = run(r, s, 100);
        assertEquals(20, more);
    }

    @Test
    void countdownDelaysStart() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        r.start(doc(b(BlockKind.EVENT_START), key(BlockKind.KEY_TAP, "key.keyboard.w", 0)), null, 10);
        for (int i = 0; i < 10; i++) r.tick();
        assertTrue(s.log.isEmpty());
        r.tick();
        assertEquals(1, s.log.size());
    }

    @Test
    void selectedPartOnly() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ScriptDocument d = new ScriptDocument();
        BlockStack a = new BlockStack(0, 0, new ArrayList<>(List.of(b(BlockKind.EVENT_START), key(BlockKind.KEY_TAP, "key.keyboard.a", 0))));
        BlockStack c = new BlockStack(0, 100, new ArrayList<>(List.of(key(BlockKind.KEY_TAP, "key.keyboard.c", 0))));
        d.stacks().add(a);
        d.stacks().add(c);
        assertNull(r.start(d, c.id(), 0));
        run(r, s, 20);
        assertTrue(s.log.stream().allMatch(l -> l.contains("key.keyboard.c")), s.log.toString());
        assertNotNull(r.start(d, "missing", 0));
    }

    @Test
    void noHatFallsBackToAllStacks() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        assertNull(r.start(doc(key(BlockKind.KEY_TAP, "key.keyboard.x", 0)), null, 0));
        run(r, s, 10);
        assertEquals(2, s.log.size());
    }

    @Test
    void sharedKeyHeldByTwoPartsReleasedOnce() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ScriptDocument d = new ScriptDocument();
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(b(BlockKind.EVENT_START), key(BlockKind.KEY_HOLD, "key.keyboard.w", 1)))));
        d.stacks().add(new BlockStack(0, 50, new ArrayList<>(List.of(b(BlockKind.EVENT_START), key(BlockKind.KEY_HOLD, "key.keyboard.w", 0.5)))));
        r.start(d, null, 0);
        s.tick = 11;
        for (int i = 0; i < 11; i++) r.tick();
        assertTrue(s.down.contains("key.keyboard.w"), "still held by the longer part");
        run(r, s, 100);
        assertTrue(s.down.isEmpty());
    }
}
