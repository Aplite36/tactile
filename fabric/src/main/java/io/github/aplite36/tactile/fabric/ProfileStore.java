package io.github.aplite36.tactile.fabric;

import com.google.gson.Gson;
import io.github.aplite36.tactile.core.config.ProfileCode;
import io.github.aplite36.tactile.core.config.TactileConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Profiles: whole sets of settings saved as config/tactile_controller/profiles/&lt;name&gt;.json. The one in
 * use is also config/tactile_controller.json, which stays the live file you can edit while playing.
 * Switching saves the current profile's file, then loads the other one.
 */
public final class ProfileStore {
    private static final Logger LOG = LoggerFactory.getLogger("tactile");
    private static final Gson GSON = new Gson();

    private final Path dir;

    public ProfileStore(Path dir) {
        this.dir = dir;
    }

    /** The file a profile is in, whatever its capitals, or the one it would be saved to. */
    private Path file(String name) {
        for (Path p : files()) if (sameFile(stem(p), name)) return p;
        return dir.resolve(fileName(name) + ".json");
    }

    private static String fileName(String name) {
        String n = ProfileCode.fileName(name);
        try {
            Path.of(n);
            return n;
        } catch (InvalidPathException e) {
            // Some Linux set-ups only take plain letters in file names.
            return n.chars().mapToObj(c -> c < 128 ? String.valueOf((char) c) : "u" + Integer.toHexString(c)).collect(Collectors.joining());
        }
    }

    private static boolean sameFile(String a, String b) {
        return fileName(a).equalsIgnoreCase(fileName(b));
    }

    private List<Path> files() {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        } catch (IOException e) {
            LOG.warn("Tactile: couldn't list profiles ({})", e.toString());
            return List.of();
        }
    }

    private static String stem(Path p) {
        String n = p.getFileName().toString();
        return n.substring(0, n.length() - ".json".length());
    }

    /** Every profile's name, the one in use included, in alphabetical order. */
    public List<String> names(TactileConfig current) {
        List<String> out = new ArrayList<>();
        for (Path p : files()) {
            TactileConfig c = read(p);
            if (c != null && !containsIgnoreCase(out, c.profile)) out.add(c.profile);
        }
        if (!containsIgnoreCase(out, current.profile)) out.add(current.profile);
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** The profile saved most recently, which is the one last in use, or null if there are none. */
    TactileConfig lastSaved() {
        return files().stream().sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed())
                .map(ProfileStore::read).filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** Saves the profile in use to its own file. Returns false if it couldn't be written. */
    public boolean saveCurrent(TactileConfig current) {
        Path file = file(current.profile);
        if (!write(file, current)) return false;
        file.toFile().setLastModified(System.currentTimeMillis()); // even when nothing changed, for lastSaved
        return true;
    }

    /** Loads a profile, saving the current one first. Returns null if that fails or it can't be read. */
    public TactileConfig load(TactileConfig current, String name) {
        if (!saveCurrent(current)) return null;
        TactileConfig c = read(file(name));
        if (c == null) return null;
        c.profile = name;
        c.keepSeen(current);
        return c.repair();
    }

    /** A new profile with default settings, saved and ready to switch to. Null if it couldn't be saved. */
    public TactileConfig create(TactileConfig current) {
        TactileConfig c = new TactileConfig();
        c.profile = freeName(current, "Profile");
        c.keepSeen(current);
        return saveCurrent(current) && write(file(c.profile), c) ? c : null;
    }

    /** A copy of the current profile under a new name. Null if it couldn't be saved. */
    public TactileConfig duplicate(TactileConfig current) {
        TactileConfig c = copy(current);
        c.profile = freeName(current, current.profile + " copy");
        return saveCurrent(current) && write(file(c.profile), c) ? c : null;
    }

    /** Why the current profile can't have a name: "empty", "taken" or "too_close", or null when it can. */
    public String nameProblem(TactileConfig current, String name) {
        String clean = name == null ? "" : ProfileCode.cleanName(name);
        if (clean.isEmpty()) return "empty";
        if (sameFile(clean, current.profile) || !taken(current, clean)) return null;
        return containsIgnoreCase(names(current), clean) ? "taken" : "too_close";
    }

    /** Renames the current profile. Returns false if the name is taken or empty, or it couldn't be saved. */
    public boolean rename(TactileConfig current, String name) {
        if (nameProblem(current, name) != null) return false;
        String clean = ProfileCode.cleanName(name);
        String was = current.profile;
        Path old = file(was);
        current.profile = clean;
        if (!saveCurrent(current)) {
            current.profile = was;
            return false;
        }
        Path now = file(clean);
        try {
            if (!now.equals(old) && Files.exists(now)) Files.deleteIfExists(old);
        } catch (IOException ignored) {
        }
        return true;
    }

    /** Deletes a profile other than the one in use. */
    public void delete(TactileConfig current, String name) {
        Path gone = file(name);
        if (gone.equals(file(current.profile))) return;
        try {
            Files.deleteIfExists(gone);
        } catch (IOException e) {
            LOG.warn("Tactile: couldn't delete profile {} ({})", name, e.toString());
        }
    }

    /** The current profile as a one-line code to share. */
    public String export(TactileConfig current) {
        TactileConfig c = copy(current);
        c.firstRunDone = true;
        return ProfileCode.encode(GSON.toJson(c));
    }

    /** Reads a shared code into a new profile, saved but not switched to. Null if the text isn't a code or it couldn't be saved. */
    public TactileConfig importCode(TactileConfig current, String text) {
        String json = ProfileCode.decode(text);
        if (json == null) return null;
        TactileConfig c;
        try {
            c = SavedConfig.read(json);
        } catch (Exception e) {
            return null;
        }
        if (c == null) return null;
        c.repair();
        c.keepSeen(current);
        c.profile = freeName(current, c.profile);
        return saveCurrent(current) && write(file(c.profile), c) ? c : null;
    }

    private String freeName(TactileConfig current, String base) {
        String b = ProfileCode.cut(base, 34).trim();
        if (!taken(current, b)) return b;
        for (int i = 2; ; i++) {
            String n = b + " " + i;
            if (!taken(current, n)) return n;
        }
    }

    /**
     * Whether another profile has this name or the file it would be saved to. Names that differ only
     * in marks share a file, and a file that can't be read has no name but is still someone's.
     */
    private boolean taken(TactileConfig current, String name) {
        return Files.exists(file(name)) || sameFile(name, current.profile);
    }

    private static boolean containsIgnoreCase(List<String> names, String n) {
        for (String s : names) if (s.toLowerCase(Locale.ROOT).equals(n.toLowerCase(Locale.ROOT))) return true;
        return false;
    }

    private static TactileConfig copy(TactileConfig c) {
        return GSON.fromJson(GSON.toJson(c), TactileConfig.class).repair();
    }

    private static TactileConfig read(Path p) {
        TactileConfig c = Files.exists(p) ? SavedConfig.read(p) : null;
        if (c == null) return null;
        c.repair();
        // A file copied or renamed by hand goes by its file name.
        if (!sameFile(c.profile, stem(p))) c.profile = stem(p);
        return c;
    }

    private static boolean write(Path p, TactileConfig c) {
        try {
            SavedConfig.write(p, c);
            return true;
        } catch (IOException e) {
            LOG.warn("Tactile: couldn't save profile {} ({})", p.getFileName(), e.toString());
            TactileClient.saveFailed = true;
            return false;
        }
    }
}
