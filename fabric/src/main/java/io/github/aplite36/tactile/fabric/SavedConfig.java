package io.github.aplite36.tactile.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.input.Control;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Reads and writes saved settings, and reads profile codes, including ones from other versions of Tactile. */
public final class SavedConfig {
    private static final Logger LOG = LoggerFactory.getLogger("tactile");
    private static final Gson GSON = new Gson();
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> CONTROLS = Arrays.stream(Control.values()).map(Enum::name).collect(Collectors.toSet());

    private SavedConfig() {
    }

    /**
     * Settings from their JSON, not repaired yet, or null if there are none. Buttons this version
     * doesn't know are left out: with two of them, Gson refuses the whole file, and the player
     * would lose every setting.
     */
    public static TactileConfig read(String json) {
        JsonElement root = JsonParser.parseString(json);
        if (root instanceof JsonObject o) {
            if (o.get("bindings") instanceof JsonObject bindings) bindings.keySet().retainAll(CONTROLS);
            else o.remove("bindings"); // An empty list would read as no buttons at all.
        }
        return GSON.fromJson(root, TactileConfig.class);
    }

    /** Settings from a file, not repaired yet, or null if it can't be read or has none in it. */
    static TactileConfig read(Path file) {
        try {
            return read(Files.readString(file, StandardCharsets.UTF_8));
        } catch (Exception e) {
            LOG.warn("Tactile: {} couldn't be read ({})", file, e.toString());
            return null;
        }
    }

    /**
     * Saves settings in one step, so a crash, a full disk or a second game never leaves half a file.
     * Whatever is there that this version can't read, or would lose part of, is kept beside it.
     */
    static void write(Path file, TactileConfig cfg) throws IOException {
        String json = PRETTY.toJson(cfg);
        Files.createDirectories(file.getParent());
        if (Files.exists(file) && !makeWay(file, json)) return;
        Path tmp = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Backs up a file that is about to be replaced, if it needs it. False if it already says the same. */
    private static boolean makeWay(Path file, String json) throws IOException {
        String ending = ".broken";
        try {
            String there = Files.readString(file, StandardCharsets.UTF_8);
            if (there.equals(json)) return false;
            TactileConfig old = read(there);
            if (old != null && old.version <= TactileConfig.CURRENT_VERSION) return true;
            if (old != null) ending = ".newer";
        } catch (IOException | RuntimeException e) {
            // Kept as broken.
        }
        backUp(file, ending);
        return true;
    }

    /** Moves a file aside under a name nothing has yet. Moving works even on a file that can't be opened. */
    private static void backUp(Path file, String ending) throws IOException {
        Path to = file.resolveSibling(file.getFileName() + ending);
        for (int i = 2; Files.exists(to); i++) to = file.resolveSibling(file.getFileName() + ending + "-" + i);
        Files.move(file, to);
        LOG.warn("Tactile: kept the old {} as {}", file.getFileName(), to.getFileName());
    }
}
