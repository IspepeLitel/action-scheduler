package com.ispepelitel.actionscheduler.storage;

import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.runtime.InputSink;
import com.ispepelitel.actionscheduler.runtime.ScriptRunner;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QaLegacyTest {
    /** A 0.1.0 script "When started" with a Tap snapped right under it. */
    @Test
    void migratedLegacyChainStillRuns() throws Exception {
        String v1 = "{\"name\":\"old\",\"blocks\":[" +
                "{\"id\":\"a\",\"kind\":\"EVENT_START\",\"x\":10.0,\"y\":20.0,\"value\":\"\",\"number\":0.0,\"repeatCount\":3,\"children\":[]}," +
                "{\"id\":\"b\",\"kind\":\"KEY_TAP\",\"x\":10.0,\"y\":44.0,\"value\":\"SPACE\",\"number\":0.0,\"repeatCount\":3,\"children\":[]}]}";
        ScriptDocument d = ScriptCodec.fromJson(v1);
        List<String> log = new ArrayList<>();
        ScriptRunner r = new ScriptRunner(new InputSink() {
            public void press(String k, boolean c) { log.add("press " + k); }
            public void release(String k) { log.add("release " + k); }
            public void turn(double y, double p) { }
            public void look(double y, double p) { }
        });
        assertNull(r.start(d, null, 0));
        for (int i = 0; i < 20 && r.isActive(); i++) r.tick();
        assertEquals(1, d.stacks().size(), "stacks after migration: " + d.stacks().size());
        assertTrue(log.contains("press key.keyboard.space"), "run log: " + log);
    }
}
