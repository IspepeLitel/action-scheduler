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

class QaCompressorTest {
    /** Turning steadily while clicking: the clicks must not eat camera rotation. */
    @Test
    void tapsDoNotLoseCameraRotation() {
        Recording r = new Recording(0, 0);
        for (int t = 0; t < 40; t++) {
            if (t == 10 || t == 20 || t == 30) r.addEvent(RecordedEvent.Type.TAP, "key.mouse.left");
            r.addTick(2.0, 0);            // 2 deg per tick, 80 deg total
        }
        List<ActionBlock> out = RecordingCompressor.compress(r, new ScriptSettings());
        double total = 0;
        for (ActionBlock b : out) if (b.kind() == BlockKind.CAMERA_TURN) total += b.number();
        // replay too
        ScriptDocument d = new ScriptDocument();
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(out)));
        FakeSink sink = new FakeSink();
        ScriptRunner runner = new ScriptRunner(sink);
        runner.start(d, null, 0);
        ScriptRunnerTest.run(runner, sink, 500);
        assertEquals(80.0, sink.yaw, 0.01, "replayed yaw; blocks: " + RecordingCompressorTest.describe(out));
        assertEquals(80.0, total, 0.01);
    }
}
