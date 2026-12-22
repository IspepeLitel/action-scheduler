package com.ispepelitel.actionscheduler.storage;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.ScriptSettings;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScriptCodecTest {

    @Test
    void roundTripKeepsEverything() throws Exception {
        ScriptDocument d = new ScriptDocument();
        d.setName("Ферма");
        ActionBlock rep = ActionBlock.of(BlockKind.REPEAT);
        rep.setRepeatCount(7);
        ActionBlock turn = ActionBlock.of(BlockKind.CAMERA_TURN);
        turn.setNumber(45);
        turn.setNumber2(-12.5);
        turn.setDuration(0.75);
        rep.children().add(turn);
        d.stacks().add(new BlockStack(12, 34, new ArrayList<>(List.of(ActionBlock.of(BlockKind.EVENT_START), rep))));
        d.settings().setCameraMode(ScriptSettings.CameraMode.VERTICAL);
        d.settings().setRepeatCount(0);
        String json = ScriptCodec.toJson(d);
        assertTrue(json.contains("\"allparts\""), json);
        assertTrue(json.contains("\"vertical\""), json);
        assertFalse(json.contains("\"blocks\": null"));
        ScriptDocument back = ScriptCodec.fromJson(json);
        assertEquals("Ферма", back.name());
        assertEquals(3, back.blockCount());
        ActionBlock r2 = back.stacks().get(0).blocks().get(1);
        assertEquals(7, r2.repeatCount());
        assertEquals(-12.5, r2.children().get(0).number2(), 1e-9);
        assertEquals(0.75, r2.children().get(0).duration(), 1e-9);
        assertEquals(ScriptSettings.CameraMode.VERTICAL, back.settings().cameraMode());
        assertEquals(0, back.settings().repeatCount());
        assertEquals(rep.id(), r2.id());
    }

    @Test
    void migratesVersion1Files() throws Exception {
        String v1 = "{\"name\":\"New script\",\"blocks\":[" +
                "{\"id\":\"a\",\"kind\":\"KEY_TAP\",\"x\":10.0,\"y\":20.0,\"value\":\"W\",\"number\":0.0,\"repeatCount\":3,\"children\":[]}," +
                "{\"id\":\"b\",\"kind\":\"MOUSE_CLICK\",\"x\":100.0,\"y\":200.0,\"value\":\"LEFT\",\"number\":0.0,\"repeatCount\":3,\"children\":[]}," +
                "{\"id\":\"c\",\"kind\":\"SOMETHING_NEW\",\"x\":1.0,\"y\":2.0}]}";
        ScriptDocument d = ScriptCodec.fromJson(v1);
        assertEquals(2, d.stacks().size(), "unknown kinds are dropped, known ones become stacks");
        assertEquals(10.0, d.stacks().get(0).x(), 1e-9);
        assertEquals("key.keyboard.w", d.stacks().get(0).blocks().get(0).value());
        assertEquals(ScriptSettings.RepeatMode.ALL_PARTS, d.settings().repeatMode());
        assertEquals(ScriptSettings.CameraMode.BOTH, d.settings().cameraMode());
        String again = ScriptCodec.toJson(d);
        com.google.gson.JsonObject block = com.google.gson.JsonParser.parseString(again).getAsJsonObject()
                .getAsJsonArray("stacks").get(0).getAsJsonObject().getAsJsonArray("blocks").get(0).getAsJsonObject();
        assertFalse(block.has("x"), "legacy per-block positions are not written back");
        assertFalse(com.google.gson.JsonParser.parseString(again).getAsJsonObject().has("blocks"));
    }

    @Test
    void rejectsGarbage() {
        assertThrowsIo("not json at all {");
        assertThrowsIo("");
    }

    private static void assertThrowsIo(String text) {
        try {
            ScriptCodec.fromJson(text);
            fail("expected IOException for: " + text);
        } catch (java.io.IOException expected) {
            // ok
        }
    }

    @Test
    void clipboardRoundTrip() {
        BlockStack s = new BlockStack(5, 6, new ArrayList<>(List.of(ActionBlock.of(BlockKind.WAIT))));
        String text = ScriptCodec.clipboardToJson(List.of(s));
        List<BlockStack> back = ScriptCodec.clipboardFromJson(text);
        assertNotNull(back);
        assertEquals(1, back.size());
        assertEquals(BlockKind.WAIT, back.get(0).blocks().get(0).kind());
        assertNull(ScriptCodec.clipboardFromJson("hello"));
        assertNull(ScriptCodec.clipboardFromJson("{\"actionSchedulerClipboard\":1, broken"));
    }

    @Test
    void storageSavesListsAndTrashes() throws Exception {
        Path dir = Files.createTempDirectory("as-test");
        ScriptStorage st = new ScriptStorage(dir);
        ScriptDocument d = new ScriptDocument();
        d.setName("My / bad:name");
        d.stacks().add(new BlockStack(0, 0, new ArrayList<>(List.of(ActionBlock.of(BlockKind.WAIT)))));
        String file = st.saveScript(d);
        assertEquals("My _ bad_name.json", file);
        assertEquals(1, st.listScripts().size());
        assertEquals(1, st.loadScript(file).blockCount());
        st.saveAutosave(d);
        assertTrue(st.hasAutosave());
        st.deleteScript(file);
        assertEquals(0, st.listScripts().size());
        assertTrue(Files.list(dir.resolve("trash")).findAny().isPresent(), "deleted scripts go to trash");
    }
}
