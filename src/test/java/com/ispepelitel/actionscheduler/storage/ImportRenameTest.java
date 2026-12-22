package com.ispepelitel.actionscheduler.storage;

import com.ispepelitel.actionscheduler.model.ScriptDocument;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ImportRenameTest {
    @Test
    void importCopiesWithoutReplacing() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-imp"));
        ScriptDocument d = new ScriptDocument();
        d.setName("Ферма");
        st.saveScript(d);
        Path friend = Files.createTempDirectory("friend").resolve("from friend.json");
        ScriptDocument f = new ScriptDocument();
        f.setName("Ферма");
        Files.writeString(friend, ScriptCodec.toJson(f));
        String file = st.importScript(friend);
        assertEquals(2, st.listScripts().size());
        assertEquals("Ферма (2)", st.loadScript(file).name());
        assertTrue(Files.exists(friend), "the original stays where it was");
    }

    @Test
    void importRejectsNonScripts() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-imp"));
        Path junk = Files.createTempFile("junk", ".json");
        Files.writeString(junk, "not json at all {{{");
        assertThrows(Exception.class, () -> st.importScript(junk));
        assertEquals(0, st.listScripts().size());
    }

    @Test
    void renameMovesFileAndRefusesTakenName() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-ren"));
        ScriptDocument a = new ScriptDocument();
        a.setName("a");
        String fa = st.saveScript(a);
        ScriptDocument b = new ScriptDocument();
        b.setName("b");
        st.saveScript(b);
        assertThrows(java.nio.file.FileAlreadyExistsException.class, () -> st.renameScript(fa, "b"));
        String fc = st.renameScript(fa, "Копать шахту");
        assertEquals(2, st.listScripts().size());
        assertEquals("Копать шахту", st.loadScript(fc).name());
        assertFalse(Files.exists(st.scriptsDir().resolve(fa)));
    }
}
