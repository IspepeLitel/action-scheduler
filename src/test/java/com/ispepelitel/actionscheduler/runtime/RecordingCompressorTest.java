package com.ispepelitel.actionscheduler.runtime;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.ScriptSettings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class RecordingCompressorTest {

    static String describe(List<ActionBlock> blocks) {
        return blocks.stream().map(b -> switch (b.kind()) {
            case KEY_HOLD -> "HOLD " + b.value() + " " + b.number();
            case KEY_TAP, KEY_PRESS, KEY_RELEASE -> b.kind() + " " + b.value();
            case MOUSE_CLICK -> "CLICK " + b.value();
            case WAIT -> "WAIT " + b.number();
            case CAMERA_TURN -> "TURN " + b.number() + " " + b.number2() + " " + b.duration();
            default -> b.kind().name();
        }).collect(Collectors.joining(" | "));
    }

    static Recording idle(int ticks) {
        Recording r = new Recording(10, 5);
        return r;
    }

    static void ticks(Recording r, int n, double yawPerTick, double pitchPerTick) {
        for (int i = 0; i < n; i++) r.addTick(yawPerTick, pitchPerTick);
    }

    static ScriptSettings noCamera() {
        ScriptSettings s = new ScriptSettings();
        s.setRecordCamera(false);
        return s;
    }

    @Test
    void holdBecomesHoldBlock() {
        Recording r = new Recording(0, 0);
        ticks(r, 5, 0, 0);
        r.addEvent(RecordedEvent.Type.PRESS, "key.keyboard.w");
        ticks(r, 30, 0, 0);
        r.addEvent(RecordedEvent.Type.RELEASE, "key.keyboard.w");
        ticks(r, 3, 0, 0);
        List<ActionBlock> out = RecordingCompressor.compress(r, noCamera());
        assertEquals("EVENT_START | HOLD key.keyboard.w 1.5", describe(out));
    }

    @Test
    void quickTapBecomesTapAndMouseBecomesClick() {
        Recording r = new Recording(0, 0);
        ticks(r, 4, 0, 0);
        r.addEvent(RecordedEvent.Type.TAP, "key.keyboard.1");
        ticks(r, 20, 0, 0);
        r.addEvent(RecordedEvent.Type.PRESS, "key.mouse.left");
        ticks(r, 1, 0, 0);
        r.addEvent(RecordedEvent.Type.RELEASE, "key.mouse.left");
        List<ActionBlock> out = RecordingCompressor.compress(r, noCamera());
        // the tap's playback tick is paid back from the following wait: 20 -> 19 ticks
        assertEquals("EVENT_START | KEY_TAP key.keyboard.1 | WAIT 0.95 | CLICK LEFT", describe(out));
    }

    @Test
    void overlappingKeysStayAsPressRelease() {
        Recording r = new Recording(0, 0);
        r.addEvent(RecordedEvent.Type.PRESS, "key.keyboard.w");
        ticks(r, 10, 0, 0);
        r.addEvent(RecordedEvent.Type.PRESS, "key.keyboard.space");
        ticks(r, 4, 0, 0);
        r.addEvent(RecordedEvent.Type.RELEASE, "key.keyboard.space");
        ticks(r, 6, 0, 0);
        r.addEvent(RecordedEvent.Type.RELEASE, "key.keyboard.w");
        List<ActionBlock> out = RecordingCompressor.compress(r, noCamera());
        assertEquals("EVENT_START | KEY_PRESS key.keyboard.w | WAIT 0.5 | HOLD key.keyboard.space 0.2 | WAIT 0.3 | KEY_RELEASE key.keyboard.w",
                describe(out));
    }

    @Test
    void smoothTurnMergesIntoOneBlock() {
        Recording r = new Recording(370, -10);
        ticks(r, 40, 2.0, -0.5);
        List<ActionBlock> out = RecordingCompressor.compress(r, new ScriptSettings());
        assertEquals(BlockKind.EVENT_START, out.get(0).kind());
        assertEquals(BlockKind.CAMERA_LOOK, out.get(1).kind());
        assertEquals(10.0, out.get(1).number(), 1e-9, "start yaw is wrapped to -180..180");
        assertEquals(-10.0, out.get(1).number2(), 1e-9);
        assertEquals(3, out.size(), describe(out));
        ActionBlock turn = out.get(2);
        assertEquals(BlockKind.CAMERA_TURN, turn.kind());
        assertEquals(80.0, turn.number(), 1e-6);
        assertEquals(-20.0, turn.number2(), 1e-6);
        assertEquals(2.0, turn.duration(), 1e-9);
    }

    @Test
    void cameraModeHorizontalDropsPitch() {
        Recording r = new Recording(0, 0);
        ticks(r, 20, 0, 3.0);
        ScriptSettings s = new ScriptSettings();
        s.setCameraMode(ScriptSettings.CameraMode.HORIZONTAL);
        List<ActionBlock> out = RecordingCompressor.compress(r, s);
        assertEquals("EVENT_START | CAMERA_LOOK", describe(out));
    }

    @Test
    void tinyJitterIsNotLostButAccumulated() {
        Recording r = new Recording(0, 0);
        ticks(r, 100, 0.03, 0);
        List<ActionBlock> out = RecordingCompressor.compress(r, new ScriptSettings());
        double total = 0;
        for (ActionBlock b : out) if (b.kind() == BlockKind.CAMERA_TURN) total += b.number();
        assertEquals(3.0, total, 0.05, describe(out));
    }

    @Test
    void stillHeldKeyIsReleasedAtEnd() {
        Recording r = new Recording(0, 0);
        r.addEvent(RecordedEvent.Type.PRESS, "key.keyboard.left.shift");
        ticks(r, 15, 0, 0);
        List<ActionBlock> out = RecordingCompressor.compress(r, noCamera());
        assertEquals("EVENT_START | HOLD key.keyboard.left.shift 0.75", describe(out));
    }

    @Test
    void keysFilteredBySettings() {
        Recording r = new Recording(0, 0);
        r.addEvent(RecordedEvent.Type.TAP, "key.keyboard.e");
        r.addEvent(RecordedEvent.Type.TAP, "key.mouse.left");
        ticks(r, 2, 0, 0);
        ScriptSettings s = noCamera();
        s.setRecordMouse(false);
        assertEquals("EVENT_START | KEY_TAP key.keyboard.e", describe(RecordingCompressor.compress(r, s)));
    }

    @Test
    void replayReproducesRecordedTiming() {
        // press W at tick 10 for 25 ticks, then tap E at tick 50
        Recording r = new Recording(0, 0);
        ticks(r, 10, 0, 0);
        r.addEvent(RecordedEvent.Type.PRESS, "key.keyboard.w");
        ticks(r, 25, 0, 0);
        r.addEvent(RecordedEvent.Type.RELEASE, "key.keyboard.w");
        ticks(r, 15, 0, 0);
        r.addEvent(RecordedEvent.Type.TAP, "key.keyboard.e");
        ticks(r, 5, 0, 0);
        List<ActionBlock> blocks = RecordingCompressor.compress(r, noCamera());
        ScriptDocument d = new ScriptDocument();
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(blocks)));
        FakeSink sink = new FakeSink();
        ScriptRunner runner = new ScriptRunner(sink);
        runner.start(d, null, 0);
        ScriptRunnerTest.run(runner, sink, 200);
        // leading idle is trimmed, so W goes down on the first tick; gaps are preserved
        assertEquals(List.of("1:press:key.keyboard.w:click", "26:release:key.keyboard.w",
                "41:press:key.keyboard.e:click", "42:release:key.keyboard.e"), sink.log);
    }

    @Test
    void recordingStartsByWalkingBackToTheStartSpot() {
        com.ispepelitel.actionscheduler.model.ScriptSettings settings = new com.ispepelitel.actionscheduler.model.ScriptSettings();
        Recording rec = new Recording(45, 10);
        rec.setStartPosition(10.4567, 64, -3.2);
        for (int i = 0; i < 5; i++) rec.addTick(0, 0);
        rec.addEvent(RecordedEvent.Type.TAP, "key.keyboard.e");
        rec.addTick(0, 0);
        List<ActionBlock> blocks = RecordingCompressor.compress(rec, settings);
        assertEquals(BlockKind.EVENT_START, blocks.get(0).kind());
        assertEquals(BlockKind.GO_TO, blocks.get(1).kind());
        assertEquals(10.46, blocks.get(1).number(), 1e-9);
        assertEquals(-3.2, blocks.get(1).number3(), 1e-9);
        assertEquals(BlockKind.CAMERA_LOOK, blocks.get(2).kind());
        settings.setRecordPosition(false);
        assertTrue(RecordingCompressor.compress(rec, settings).get(1).kind() != BlockKind.GO_TO);
    }
}
