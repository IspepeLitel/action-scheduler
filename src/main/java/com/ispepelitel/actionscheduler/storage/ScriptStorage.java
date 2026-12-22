package com.ispepelitel.actionscheduler.storage;

import com.ispepelitel.actionscheduler.model.ScriptDocument;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Script files under {@code config/action-scheduler/}:
 * <ul>
 *   <li>{@code autosave.json} - the document currently open in the editor;</li>
 *   <li>{@code scripts/<name>.json} - named scripts;</li>
 *   <li>{@code trash/} - deleted scripts (moved, never destroyed).</li>
 * </ul>
 */
public final class ScriptStorage {
    public static final String AUTOSAVE = "autosave";

    private static ScriptStorage instance;

    private final Path root;

    public ScriptStorage(Path root) {
        this.root = root;
    }

    public static synchronized ScriptStorage get() {
        if (instance == null) {
            instance = new ScriptStorage(net.fabricmc.loader.api.FabricLoader.getInstance()
                    .getConfigDir().resolve("action-scheduler"));
        }
        return instance;
    }

    public record ScriptEntry(String fileName, String displayName, long lastModified) {}

    public Path root() { return root; }
    public Path scriptsDir() { return root.resolve("scripts"); }

    public boolean hasAutosave() {
        return Files.isRegularFile(root.resolve(AUTOSAVE + ".json"));
    }

    public void saveAutosave(ScriptDocument document) throws IOException {
        write(root.resolve(AUTOSAVE + ".json"), ScriptCodec.toJson(document));
    }

    public ScriptDocument loadAutosave() throws IOException {
        return read(root.resolve(AUTOSAVE + ".json"));
    }

    /** Saves a new script; refuses to replace another script's file. */
    public String saveScript(ScriptDocument document) throws IOException {
        return saveScript(document, false);
    }

    /**
     * Saves under the document's name and records the file in the document.
     *
     * <p>The document's own file (the one it was opened from or saved to before) is simply
     * updated. If the name points at a different existing script, this throws
     * {@link FileAlreadyExistsException} unless {@code replaceOther} is set; then the other
     * script is moved to {@code trash/} first, never destroyed.</p>
     */
    public String saveScript(ScriptDocument document, boolean replaceOther) throws IOException {
        String file = targetFile(document.name());
        Path target = scriptsDir().resolve(file);
        boolean own = document.sourceFile() != null && document.sourceFile().equalsIgnoreCase(file);
        if (Files.exists(target) && !own) {
            if (!replaceOther) throw new FileAlreadyExistsException(file);
            moveToTrash(target);
        }
        document.setSourceFile(file);
        write(target, ScriptCodec.toJson(document));
        return file;
    }

    /** Would saving this document replace a different script? */
    public boolean wouldReplaceOther(ScriptDocument document) {
        String file = targetFile(document.name());
        boolean own = document.sourceFile() != null && document.sourceFile().equalsIgnoreCase(file);
        return !own && Files.exists(scriptsDir().resolve(file));
    }

    /** Loads a script by the file name shown in {@link #listScripts()}. */
    public ScriptDocument loadScript(String fileName) throws IOException {
        ScriptDocument doc = read(listedFile(fileName));
        doc.setSourceFile(fileName);
        return doc;
    }

    /**
     * Copies a script file from anywhere (e.g. one a friend sent) into {@code scripts/}.
     * The file must be a valid script; an existing script with the same name is never
     * replaced, the copy gets " (2)", " (3)"... instead. Returns the new file name.
     */
    public String importScript(Path source) throws IOException {
        if (!Files.isRegularFile(source)) throw new java.nio.file.NoSuchFileException(source.toString());
        if (Files.size(source) > 4L * 1024 * 1024) throw new IOException("File is too large: " + source.getFileName());
        ScriptDocument doc = read(source); // throws on anything that is not a script
        String name = doc.name() == null || doc.name().isBlank()
                ? stripJson(source.getFileName().toString()) : doc.name();
        String base = name.strip();
        String file = targetFile(name);
        for (int i = 2; Files.exists(scriptsDir().resolve(file)); i++) {
            if (i > 10_000) throw new IOException("Too many copies of " + base);
            String suffix = " (" + i + ")";
            // shorten the name first so the suffix survives the file-name length limit
            name = cutCodePoints(base, MAX_NAME_CODE_POINTS - suffix.length()).strip() + suffix;
            file = targetFile(name);
        }
        doc.setName(name);
        doc.setSourceFile(file);
        write(scriptsDir().resolve(file), ScriptCodec.toJson(doc));
        return file;
    }

    /** Gives a saved script a new name (and file name). Refuses to replace another script. */
    public String renameScript(String fileName, String newName) throws IOException {
        if (newName == null || newName.isBlank()) throw new IOException("Empty name");
        Path src = listedFile(fileName);
        ScriptDocument doc = read(src);
        doc.setName(newName.strip());
        String file = targetFile(doc.name());
        Path target = scriptsDir().resolve(file);
        // the same file: an unchanged name, or only letter case changed on a case-insensitive disk
        boolean same = file.equals(fileName) || (Files.exists(target) && Files.isSameFile(src, target));
        if (!same && Files.exists(target)) throw new FileAlreadyExistsException(file);
        doc.setSourceFile(file);
        if (same) {
            write(src, ScriptCodec.toJson(doc));
            if (!file.equals(fileName)) {
                // case-only rename: go through a temporary name, a direct move would do nothing
                Path temp = src.resolveSibling(fileName + ".renaming");
                Files.move(src, temp, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temp, target);
            }
        } else {
            write(target, ScriptCodec.toJson(doc));
            Files.delete(src); // the content now lives in the renamed file
        }
        return file;
    }

    private static String stripJson(String file) {
        return file.toLowerCase(Locale.ROOT).endsWith(".json") ? file.substring(0, file.length() - 5) : file;
    }

    /** Moves the script to {@code trash/}; it can be restored by hand. */
    public void deleteScript(String fileName) throws IOException {
        Path src = listedFile(fileName);
        if (!Files.isRegularFile(src)) throw new java.nio.file.NoSuchFileException(fileName);
        moveToTrash(src);
    }

    private void moveToTrash(Path src) throws IOException {
        Path trash = root.resolve("trash");
        Files.createDirectories(trash);
        Path dst = trash.resolve(System.currentTimeMillis() + "-" + src.getFileName());
        Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Resolves a listed file name as-is (it may contain characters our own saves never produce,
     * e.g. "farm (1).json"), but only inside {@code scripts/}.
     */
    private Path listedFile(String fileName) throws IOException {
        if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".json")) {
            throw new IOException("Not a script file: " + fileName);
        }
        try {
            Path dir = scriptsDir().toAbsolutePath().normalize();
            Path p = dir.resolve(fileName).normalize();
            if (!dir.equals(p.getParent())) throw new IOException("Not inside the scripts folder: " + fileName);
            return p;
        } catch (java.nio.file.InvalidPathException e) {
            throw new IOException("Invalid file name: " + fileName, e);
        }
    }

    public List<ScriptEntry> listScripts() throws IOException {
        List<ScriptEntry> out = new ArrayList<>();
        Path dir = scriptsDir();
        if (!Files.isDirectory(dir)) return out;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (Path p : stream) {
                String file = p.getFileName().toString();
                String stem = file.substring(0, file.length() - ".json".length());
                out.add(new ScriptEntry(file, stem, Files.getLastModifiedTime(p).toMillis()));
            }
        }
        out.sort(Comparator.comparingLong(ScriptEntry::lastModified).reversed());
        return out;
    }

    public static String fileNameFor(String name) {
        return safeFileName(name == null ? "script" : name);
    }

    /**
     * The file name a script is saved under. Falls back to an ASCII name (with a short hash so
     * different names stay different) when the file system cannot store the characters.
     */
    String targetFile(String name) {
        String file = fileNameFor(name);
        try {
            scriptsDir().resolve(file);
            return file;
        } catch (java.nio.file.InvalidPathException e) {
            StringBuilder sb = new StringBuilder();
            String stem = file.substring(0, file.length() - ".json".length());
            for (int i = 0; i < stem.length(); i++) {
                char c = stem.charAt(i);
                sb.append(c < 128 && (Character.isLetterOrDigit(c) || c == ' ' || c == '-' || c == '_' || c == '.') ? c : '_');
            }
            return sb.toString().strip() + "-" + Integer.toHexString(name == null ? 0 : name.hashCode()) + ".json";
        }
    }

    private static final int MAX_NAME_CODE_POINTS = 64;
    private static final int MAX_NAME_BYTES = 200;

    private static String cutCodePoints(String s, int max) {
        if (max < 1) max = 1;
        return s.codePointCount(0, s.length()) <= max ? s : s.substring(0, s.offsetByCodePoints(0, max));
    }

    /** Keeps letters of any alphabet, digits, space, dot, dash and underscore. */
    static String safeFileName(String name) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); ) {
            int cp = name.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isLetterOrDigit(cp) || cp == ' ' || cp == '-' || cp == '_' || cp == '.') sb.appendCodePoint(cp);
            else sb.append('_');
        }
        String safe = sb.toString().strip();
        while (safe.startsWith(".")) safe = safe.substring(1);
        if (safe.toLowerCase(Locale.ROOT).endsWith(".json")) safe = safe.substring(0, safe.length() - 5);
        if (safe.isBlank()) safe = "script";
        // cut by code points: never split a surrogate pair (that would be an invalid path)
        safe = cutCodePoints(safe, MAX_NAME_CODE_POINTS).strip();
        // file systems limit names in bytes (255): fancy letters take 4 bytes each in UTF-8
        while (safe.getBytes(StandardCharsets.UTF_8).length > MAX_NAME_BYTES) {
            safe = cutCodePoints(safe, safe.codePointCount(0, safe.length()) - 1).strip();
        }
        while (safe.endsWith(".") || safe.endsWith(" ")) safe = safe.substring(0, safe.length() - 1);
        if (safe.isBlank()) safe = "script";
        // Windows reserves some device names, also with any extension ("nul.txt"); keep them usable.
        int dot = safe.indexOf('.');
        String stem = (dot < 0 ? safe : safe.substring(0, dot)).strip().toUpperCase(Locale.ROOT);
        if (stem.matches("CON|PRN|AUX|NUL|COM[0-9]|LPT[0-9]")) safe = "_" + safe;
        return safe + ".json";
    }

    private static ScriptDocument read(Path file) throws IOException {
        return ScriptCodec.fromJson(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** Writes through a temp file so a crash mid-write never corrupts the previous version. */
    private static void write(Path target, String json) throws IOException {
        Files.createDirectories(target.getParent());
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.writeString(temp, json, StandardCharsets.UTF_8);
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
