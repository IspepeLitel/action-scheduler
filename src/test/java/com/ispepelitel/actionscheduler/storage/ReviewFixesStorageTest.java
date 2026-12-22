package com.ispepelitel.actionscheduler.storage;

import com.ispepelitel.actionscheduler.model.ScriptDocument;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Fixes from the 0.5.3 code review: storage edge cases. */
class ReviewFixesStorageTest {
    @Test
    void importingALongNameManyTimesNeverHangs() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-long"));
        ScriptDocument d = new ScriptDocument();
        d.setName("A".repeat(70));
        Path friend = Files.createTempDirectory("friend").resolve("long.json");
        Files.writeString(friend, ScriptCodec.toJson(d));
        Set<String> files = new HashSet<>();
        for (int i = 0; i < 12; i++) files.add(st.importScript(friend));
        assertEquals(12, files.size(), "every copy gets its own file");
    }

    @Test
    void windowsDeviceNamesWithExtensionsAreRenamed() {
        assertEquals("_nul.txt.json", ScriptStorage.safeFileName("nul.txt"));
        assertEquals("_CON.json", ScriptStorage.safeFileName("CON."));
        assertEquals("_COM1.old.json", ScriptStorage.safeFileName("COM1.old"));
        assertEquals("Console.json", ScriptStorage.safeFileName("Console"));
    }

    @Test
    void fileNamesStayUnderTheByteLimit() {
        String fancy = "\uD835\uDC05".repeat(64); // 64 mathematical bold letters, 4 bytes each
        String file = ScriptStorage.safeFileName(fancy);
        assertTrue(file.getBytes(StandardCharsets.UTF_8).length <= 205, file.getBytes(StandardCharsets.UTF_8).length + " bytes");
    }
}
