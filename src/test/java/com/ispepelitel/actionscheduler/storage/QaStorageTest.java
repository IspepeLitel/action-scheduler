package com.ispepelitel.actionscheduler.storage;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import org.junit.jupiter.api.Test;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Regression tests for storage bugs found by the QA review. */
class QaStorageTest {
    static ScriptDocument doc(String name, int blocks) {
        ScriptDocument d = new ScriptDocument();
        d.setName(name);
        List<ActionBlock> l = new ArrayList<>();
        for (int i = 0; i < blocks; i++) l.add(ActionBlock.of(BlockKind.WAIT));
        d.stacks().add(new BlockStack(0, 0, l));
        return d;
    }

    @Test
    void savingAnotherScriptWithTheSameNameNeedsConfirmation() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-qa"));
        ScriptDocument first = doc("New script", 25);
        st.saveScript(first);
        ScriptDocument second = doc("New script", 1);
        assertTrue(st.wouldReplaceOther(second));
        try {
            st.saveScript(second);
            fail("must not silently replace another script");
        } catch (FileAlreadyExistsException expected) {
            // ok
        }
        assertEquals(25, st.loadScript("New script.json").blockCount());
        // confirmed: the old one goes to trash, never destroyed
        st.saveScript(second, true);
        assertEquals(1, st.loadScript("New script.json").blockCount());
        assertEquals(1, Files.list(st.root().resolve("trash")).count());
    }

    @Test
    void savingOwnFileAgainJustUpdatesIt() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-qa"));
        ScriptDocument d = doc("Farm", 2);
        st.saveScript(d);
        d.stacks().get(0).blocks().add(ActionBlock.of(BlockKind.WAIT));
        assertFalse(st.wouldReplaceOther(d));
        st.saveScript(d);
        assertEquals(3, st.loadScript("Farm.json").blockCount());
        assertFalse(Files.exists(st.root().resolve("trash")));
        // an opened script owns its file even after a restart (sourceFile is saved with it)
        ScriptDocument reopened = st.loadScript("Farm.json");
        assertFalse(st.wouldReplaceOther(reopened));
    }

    @Test
    void namesThatCleanUpAlikeAreProtected() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-qa"));
        st.saveScript(doc("Farm: wheat", 5));
        assertTrue(st.wouldReplaceOther(doc("Farm? wheat", 1)));
    }

    @Test
    void longFancyNamesDoNotSplitSurrogates() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-qa"));
        StringBuilder name = new StringBuilder("My ");
        for (int i = 0; i < 40; i++) name.appendCodePoint(0x1D4D5); // MATHEMATICAL BOLD SCRIPT CAPITAL F
        String file = st.saveScript(doc(name.toString(), 1));
        assertEquals(1, st.loadScript(file).blockCount());
        assertTrue(file.endsWith(".json"));
        assertFalse(Character.isHighSurrogate(file.charAt(file.length() - 6)), "cut in the middle of a character");
    }

    @Test
    void listedFileWithParenthesesCanBeOpenedAndDeleted() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-qa"));
        Files.createDirectories(st.scriptsDir());
        Files.writeString(st.scriptsDir().resolve("farm (1).json"), ScriptCodec.toJson(doc("farm", 3)));
        ScriptStorage.ScriptEntry e = st.listScripts().get(0);
        assertEquals("farm (1).json", e.fileName());
        assertEquals(3, st.loadScript(e.fileName()).blockCount());
        st.deleteScript(e.fileName());
        assertFalse(Files.exists(st.scriptsDir().resolve("farm (1).json")));
    }

    @Test
    void cannotEscapeTheScriptsFolder() throws Exception {
        ScriptStorage st = new ScriptStorage(Files.createTempDirectory("as-qa"));
        Files.createDirectories(st.scriptsDir());
        try {
            st.loadScript("../autosave.json");
            fail("path traversal must be refused");
        } catch (java.io.IOException expected) {
            // ok
        }
    }
}
