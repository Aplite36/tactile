package io.github.aplite36.tactile.core.haptics.grip;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The effects from effects.json: what each one is made from, how it's converted and mixed, and
 * the built-in report bytes for the ones the controller plays itself. Read with Gson (snake_case
 * names map to these fields); call {@link #index()} after reading.
 */
public final class GripLibrary {
    public String exported;
    public double overallStrengthDb;
    public Map<String, Object> haptifyDefaults = new LinkedHashMap<>();
    public Map<String, Object> mixing = new LinkedHashMap<>();
    public SettingsScreen settingsScreen = new SettingsScreen();
    public List<Effect> effects = new ArrayList<>();

    private static final List<String> SIDES = List.of("left", "right", "both", "grips");
    private static final Pattern SOUND_NAME = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_./-]+");

    private transient Map<String, Effect> byId = Map.of();
    private transient Map<String, Effect> fallbacks = Map.of();

    /** One effect. Sound effects have a {@code haptify} block, built-in ones {@code reportHex}. */
    public static final class Effect {
        public String id;
        public String category;
        public String name;
        public String kind;
        public Map<String, Object> settings = new LinkedHashMap<>();
        public String priority = "normal";
        public double priorityLevelDb;
        public double cooldownMs;
        public String soundEvent;
        public boolean loops;
        public boolean followsSoundSide = true;
        public boolean ownStereoMovement;
        public Map<String, Object> haptify = new LinkedHashMap<>();
        public Map<String, String> reportHex = new LinkedHashMap<>();
        public Repeat repeat = new Repeat();
        public String bluetoothFallbackFor;

        public boolean builtin() {
            return "builtin".equals(kind);
        }

        public double setting(String key, double otherwise) {
            Object v = settings.get(key);
            return v instanceof Number n ? n.doubleValue() : otherwise;
        }

        /** The report for a side: left, right, both or grips. Null if there's none, or it isn't hex bytes. */
        public byte[] report(String side) {
            String hex = reportHex.getOrDefault(side, reportHex.get("both"));
            try {
                return hex == null ? null : hexBytes(hex);
            } catch (NumberFormatException e) {
                return null;
            }
        }

        /** Why it can't play, or null if it can. */
        private String problem() {
            if (builtin()) {
                for (String side : SIDES) if (report(side) == null) return id + " has no report bytes for " + side;
                return null;
            }
            if (!"sound".equals(kind)) return id + " has an unknown kind: " + kind;
            if (soundEvent == null) return id + " has no sound event";
            return SOUND_NAME.matcher(soundEvent).matches() ? null : id + " has a sound event that isn't a sound's name: " + soundEvent;
        }
    }

    public static final class Repeat {
        public int times = 1;
        public double gapMs;
    }

    public static final class SettingsScreen {
        public List<String> groups = new ArrayList<>();
    }

    /**
     * Builds the lookups, from the effects that can play. Blocks written as null get their usual
     * values: the file may be the player's own. Returns this, for chaining.
     */
    public GripLibrary index() {
        if (haptifyDefaults == null) haptifyDefaults = new LinkedHashMap<>();
        if (settingsScreen == null) settingsScreen = new SettingsScreen();
        if (settingsScreen.groups == null) settingsScreen.groups = new ArrayList<>();
        if (effects == null) effects = new ArrayList<>();
        Map<String, Effect> ids = new LinkedHashMap<>(), fb = new LinkedHashMap<>();
        for (Effect e : effects) {
            if (e == null || e.id == null) continue;
            if (e.category == null) e.category = "";
            if (e.priority == null) e.priority = "normal";
            if (e.settings == null) e.settings = new LinkedHashMap<>();
            if (e.haptify == null) e.haptify = new LinkedHashMap<>();
            if (e.reportHex == null) e.reportHex = new LinkedHashMap<>();
            if (e.repeat == null) e.repeat = new Repeat();
            if (e.problem() != null) continue;
            ids.put(e.id, e);
            if (e.bluetoothFallbackFor != null) fb.put(e.bluetoothFallbackFor, e);
        }
        byId = Collections.unmodifiableMap(ids);
        fallbacks = Collections.unmodifiableMap(fb);
        return this;
    }

    public Effect get(String id) {
        return byId.get(id);
    }

    /** The built-in effect that stands in for this one over Bluetooth, or null. */
    public Effect bluetoothFallback(String id) {
        return fallbacks.get(id);
    }

    /** The settings groups, in order: Combat, Mining, and so on. */
    public List<String> groups() {
        return settingsScreen.groups;
    }

    /** The effect's converter settings: the defaults, then the effect's own on top. */
    public Map<String, Object> haptifyFor(Effect e) {
        Map<String, Object> out = new LinkedHashMap<>(haptifyDefaults);
        out.putAll(e.haptify);
        return out;
    }

    /** Problems worth a log line: unknown kinds, sound effects with no sound, built-ins with no bytes. */
    public List<String> problems() {
        List<String> out = new ArrayList<>();
        for (Effect e : effects) {
            if (e == null || e.id == null) {
                out.add("an effect with no id");
            } else if (e.problem() != null) {
                out.add(e.problem());
            }
        }
        return out;
    }

    static byte[] hexBytes(String hex) {
        String[] parts = hex.trim().split("\\s+");
        byte[] out = new byte[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = (byte) Integer.parseInt(parts[i], 16);
        return out;
    }
}
