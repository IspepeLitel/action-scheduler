package com.ispepelitel.actionscheduler.client;

import com.ispepelitel.actionscheduler.editor.UndoHistory;
import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.StackOps;
import com.ispepelitel.actionscheduler.storage.ScriptStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Editor state that outlives the editor screen: the open document, undo history, selection,
 * view position and the clipboard. One per game session.
 */
public final class EditorSession {
    private static final Logger LOG = LoggerFactory.getLogger("action_scheduler");

    private ScriptDocument document;
    private final UndoHistory history = new UndoHistory(100);
    private final Set<String> selectedIds = new LinkedHashSet<>();
    private List<BlockStack> clipboard = new ArrayList<>();
    private boolean dirty;
    private boolean loaded;
    private String loadWarning;
    /** Block the editor should scroll to the next time it opens (e.g. a fresh recording). */
    private String focusBlockId;

    public double cameraX = 30;
    public double cameraY = 30;
    public double zoom = 1.0;
    /** Palette folders that are folded shut / whose "Advanced" sub-folder is open. */
    public final java.util.Set<com.ispepelitel.actionscheduler.model.BlockCategory> collapsedFolders =
            java.util.EnumSet.noneOf(com.ispepelitel.actionscheduler.model.BlockCategory.class);
    public final java.util.Set<com.ispepelitel.actionscheduler.model.BlockCategory> openAdvanced =
            java.util.EnumSet.noneOf(com.ispepelitel.actionscheduler.model.BlockCategory.class);
    /** Simple mode: only the basic blocks are shown (for beginners and kids). */
    public boolean simplePalette;
    public int pasteCount;

    public ScriptDocument document() {
        ensureLoaded();
        return document;
    }

    private void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        ScriptStorage storage = ScriptStorage.get();
        if (storage.hasAutosave()) {
            try {
                document = storage.loadAutosave();
            } catch (IOException | RuntimeException e) {
                LOG.warn("Could not read autosave, starting fresh: {}", e.toString());
                loadWarning = e.getMessage();
                backupBrokenAutosave(storage);
            }
        }
        if (document == null) document = starterDocument();
    }

    private static void backupBrokenAutosave(ScriptStorage storage) {
        try {
            Path src = storage.root().resolve(ScriptStorage.AUTOSAVE + ".json");
            Files.copy(src, storage.root().resolve("autosave.broken-" + System.currentTimeMillis() + ".json"),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            // nothing else we can do; the editor still opens with a fresh script
        }
    }

    public static ScriptDocument starterDocument() {
        ScriptDocument doc = new ScriptDocument();
        doc.stacks().add(new BlockStack(40, 40, new ArrayList<>(List.of(ActionBlock.of(BlockKind.EVENT_START)))));
        return doc;
    }

    /** Call before every change. */
    public void beginChange() {
        history.record(document());
        dirty = true;
    }

    /** Replaces the whole document (load, new, undo...). */
    public void replaceDocument(ScriptDocument doc, boolean recordUndo) {
        if (recordUndo) history.record(document());
        document = doc;
        retainExistingSelection();
    }

    public boolean undo() {
        ScriptDocument prev = history.undo(document());
        if (prev == null) return false;
        document = prev;
        dirty = true;
        retainExistingSelection();
        return true;
    }

    public boolean redo() {
        ScriptDocument next = history.redo(document());
        if (next == null) return false;
        document = next;
        dirty = true;
        retainExistingSelection();
        return true;
    }

    /** Cancels a change that called {@link #beginChange()} but should leave no trace (e.g. aborted drag). */
    public void revertLastChange() {
        ScriptDocument prev = history.popWithoutRedo();
        if (prev != null) {
            document = prev;
            retainExistingSelection();
        }
    }

    public boolean canUndo() { return history.canUndo(); }
    public boolean canRedo() { return history.canRedo(); }

    private void retainExistingSelection() {
        selectedIds.removeIf(id -> StackOps.findById(document, id) == null);
    }

    public Set<String> selectedIds() { return selectedIds; }

    public List<ActionBlock> selectedBlocks() {
        List<ActionBlock> out = new ArrayList<>();
        for (String id : selectedIds) {
            ActionBlock b = StackOps.findById(document(), id);
            if (b != null) out.add(b);
        }
        return out;
    }

    public ActionBlock singleSelection() {
        if (selectedIds.size() != 1) return null;
        return StackOps.findById(document(), selectedIds.iterator().next());
    }

    public void select(ActionBlock block) {
        selectedIds.clear();
        if (block != null) selectedIds.add(block.id());
    }

    public List<BlockStack> clipboard() { return clipboard; }
    public void setClipboard(List<BlockStack> stacks) { clipboard = stacks; pasteCount = 0; }

    public boolean isDirty() { return dirty; }
    public void markSaved() { dirty = false; }

    public String takeLoadWarning() {
        String w = loadWarning;
        loadWarning = null;
        return w;
    }

    public String takeFocusBlockId() {
        String id = focusBlockId;
        focusBlockId = null;
        return id;
    }

    /** Adds a recorded part next to the existing content and selects it. */
    public void addRecordedStack(List<ActionBlock> blocks) {
        beginChange();
        double x = 40;
        double y = 40;
        if (!document.stacks().isEmpty()) {
            double maxX = Double.NEGATIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            for (BlockStack s : document.stacks()) {
                maxX = Math.max(maxX, s.x());
                minY = Math.min(minY, s.y());
            }
            x = Math.round(maxX + 320);
            y = Math.round(minY);
        }
        document.stacks().add(new BlockStack(x, y, new ArrayList<>(blocks)));
        select(blocks.get(0));
        focusBlockId = blocks.get(0).id();
    }

    public void autosave() {
        if (!loaded) return;
        try {
            ScriptStorage.get().saveAutosave(document);
        } catch (IOException e) {
            LOG.error("Autosave failed: {}", e.toString());
        }
    }
}
