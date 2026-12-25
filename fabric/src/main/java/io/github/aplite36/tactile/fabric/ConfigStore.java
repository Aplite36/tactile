package io.github.aplite36.tactile.fabric;

import io.github.aplite36.tactile.core.config.TactileConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/tactile_controller.json. Read at start and again whenever the file changes, so numbers can be
 * tuned in a text editor while playing.
 */
public final class ConfigStore {
    private static final Logger LOG = LoggerFactory.getLogger("tactile");

    private final Path file;
    private long lastModified = -1;

    public ConfigStore(Path file) {
        this.file = file;
    }

    /** The settings to start with. If the file is gone or can't be read, the copy in the profile last saved is used. */
    public TactileConfig load(ProfileStore profiles) {
        TactileConfig cfg = null;
        boolean there = Files.exists(file);
        if (there) cfg = SavedConfig.read(file);
        if (cfg == null) {
            cfg = profiles.lastSaved();
            TactileClient.settingsRestored |= there && cfg != null;
        }
        if (cfg == null) cfg = new TactileConfig();
        cfg.repair();
        save(cfg);
        return cfg;
    }

    /**
     * Returns a new config if the file changed since the last load or save, otherwise null. A file
     * that can't be read, such as one with a typo, changes nothing.
     */
    public TactileConfig reloadIfChanged() {
        long modified = modified();
        if (modified < 0 || modified == lastModified) return null;
        lastModified = modified;
        LOG.info("Tactile: {} changed, reloading", file);
        TactileConfig cfg = SavedConfig.read(file);
        if (cfg == null) return null;
        cfg.repair();
        save(cfg);
        return cfg;
    }

    public void save(TactileConfig cfg) {
        try {
            SavedConfig.write(file, cfg);
        } catch (IOException e) {
            LOG.warn("Tactile: couldn't save {} ({})", file, e.toString());
            TactileClient.saveFailed = true;
        }
        // Even when saving failed: what is in the file is older than the settings in use.
        lastModified = modified();
    }

    private long modified() {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return -1;
        }
    }
}
