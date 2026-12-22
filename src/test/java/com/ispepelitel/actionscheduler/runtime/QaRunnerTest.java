package com.ispepelitel.actionscheduler.runtime;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QaRunnerTest {
    /** REPEAT whose body is instant must yield once per iteration ("Scratch yields once per loop iteration"). */
    @Test
    void instantRepeatBodyRunsOneIterationPerTick() {
        FakeSink s = new FakeSink();
        ScriptRunner r = new ScriptRunner(s);
        ActionBlock rep = ActionBlock.of(BlockKind.REPEAT);
        rep.setRepeatCount(6);
        ActionBlock turn = ActionBlock.of(BlockKind.CAMERA_TURN);
        turn.setNumber(10);      // 10 degrees, instant
        turn.setNumber2(0);
        turn.setDuration(0);
        rep.children().add(turn);
        ScriptDocument d = new ScriptDocument();
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(ActionBlock.of(BlockKind.EVENT_START), rep))));
        r.start(d, null, 0);
        List<Double> yawAfterTick = new ArrayList<>();
        for (int t = 1; t <= 6; t++) { s.tick = t; r.tick(); yawAfterTick.add(s.yaw); }
        // expected 10,20,30,40,50,60 (one instant iteration per tick)
        assertEquals(List.of(10.0, 20.0, 30.0, 40.0, 50.0, 60.0), yawAfterTick);
    }
}
