package io.github.aplite36.tactile.core.config;

import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Everything the player can tune. Plain fields so any JSON library can read and write it.
 * Field names are stable; {@link #version} lets old files be upgraded.
 */
public final class TactileConfig {
    public static final int CURRENT_VERSION = 5;

    /** Trackpad speeds in the settings are shares of this: 100% there is this much of a one-to-one swipe. */
    public static final float PAD_BASE = 0.7f;

    public enum SprintMode { DOUBLE_FLICK, FULL_FORWARD, BUTTON }

    public enum SneakMode { HOLD, TOGGLE }

    public int version = CURRENT_VERSION;

    /** The name of the profile these settings belong to. Other profiles live in config/tactile/profiles. */
    public String profile = "Default";
    /** False until the player finishes (or skips) the first-run setup. */
    public boolean firstRunDone = false;
    /** Whether the player was told that Controlify is installed too. */
    public boolean controlifyNoticeShown = false;
    public Movement movement = new Movement();
    public Camera camera = new Camera();
    public Haptics haptics = new Haptics();
    public Gyro gyro = new Gyro();
    public Trackpads trackpads = new Trackpads();
    public Menus menus = new Menus();
    /** How far a trigger travels before it counts as pressed, 0..1. */
    public float triggerThreshold = 0.35f;
    public Grip grip = new Grip();
    /** What each button does: an action id (see {@link Action}) per control. */
    public Map<Control, String> bindings = defaultBindings();

    /** Takes over what the player has already been asked or told, which belongs to no profile. */
    public void keepSeen(TactileConfig from) {
        firstRunDone = from.firstRunDone;
        controlifyNoticeShown = from.controlifyNoticeShown;
    }

    public static final class Movement {
        /** Inner dead zone, 0..1. The sticks rest up to 5% off centre. */
        public float deadZone = 0.12f;
        public SprintMode sprintMode = SprintMode.DOUBLE_FLICK;
        /** Two forward flicks within this many ms start sprinting. */
        public int doubleFlickMs = 350;
        public SneakMode sneakMode = SneakMode.HOLD;
    }

    public static final class Camera {
        public float deadZone = 0.10f;
        /** Turn speed at full stick, degrees per second. */
        public float yawSpeed = 270f;
        public float pitchSpeed = 180f;
        /** 1 is linear; higher gives finer aim near the centre. */
        public float curve = 1.8f;
        public boolean invertY = false;
        /** Holding the stick near full speeds the turn up, for fast 180s. */
        public boolean acceleration = false;
        /** Turn speed multiplier once acceleration has fully built up. */
        public float accelerationMax = 2.0f;
        /** The right stick turns you to face where it points, and rotating it turns you round. Pitch is left to the gyro. */
        public boolean flickStick = false;
        /** How long a flick takes, in milliseconds. */
        public int flickMs = 100;
    }

    public static final class Grip {
        /** Putting the controller down lets go of everything it was holding (walking, mining…). */
        public boolean releaseWhenSetDown = true;
        /** Also pause a single-player game when the controller is put down. */
        public boolean pauseWhenSetDown = false;
    }

    public static final class Haptics {
        /** A light tick as the cursor moves onto each inventory slot. */
        public boolean slotTicks = true;
        /** A short tune when the controller connects. */
        public boolean startupJingle = true;
        /** Accessibility cues: feel footsteps, doors, mobs and danger from the side they're on. Offered in first-run setup. */
        public boolean soundCues = false;
        /** Switches every haptic off, menu clicks and previews included. What was picked is kept for later. */
        public boolean off = false;
        /** Overall grip strength in dB, -12 to +6. */
        public float overallDb = 0;
        /** On/off and strength per effect group (Combat, Mining and so on), by the group's name. */
        public Map<String, Group> groups = new java.util.LinkedHashMap<>();

        /** One effect group's setting. */
        public static final class Group {
            public boolean on = true;
            /** Strength in dB: one of the levels' values. Kept while the group is off. */
            public float db = 0;

            public Level level() {
                return on ? Level.nearest(db) : Level.OFF;
            }

            public void set(Level level) {
                on = level != Level.OFF;
                if (on) db = level.db;
            }
        }

        /**
         * How strong a group of effects is. Strong stays below what the mixer would cut off: on the
         * effects that are already near full power it still adds at least 3.5 dB.
         */
        public enum Level {
            OFF(Float.NaN), SOFT(-8), NORMAL(0), STRONG(5);

            public final float db;

            Level(float db) {
                this.db = db;
            }

            /** The level, other than OFF, closest to a strength. */
            static Level nearest(float db) {
                return db < SOFT.db / 2 ? SOFT : db > STRONG.db / 2 ? STRONG : NORMAL;
            }
        }

        /**
         * Groups that start switched off, so the default is light: the effects that tell you
         * something stay on, the ones that buzz all the time (every step, block and animal) don't.
         */
        public static final java.util.Set<String> OFF_BY_DEFAULT =
                java.util.Set.of("Mining", "Movement", "Items and blocks", "Creatures", "Music", "Ambience");

        /** Whether a group starts on. */
        public static boolean onByDefault(String name) {
            return !OFF_BY_DEFAULT.contains(name);
        }

        /** A group's setting, made if it isn't there yet. */
        public Group group(String name) {
            if (groups == null) groups = new java.util.LinkedHashMap<>();
            return groups.computeIfAbsent(name, k -> {
                Group g = new Group();
                g.on = onByDefault(k);
                return g;
            });
        }

        /** A group's gain in dB, or NaN when it's switched off. */
        public float groupDb(String name) {
            if (off) return Float.NaN;
            Group g = groups == null ? null : groups.get(name);
            if (g == null) return onByDefault(name) ? 0 : Float.NaN;
            if (!g.on) return Float.NaN;
            return g.db;
        }

        /** Every group on (full), or back to the light default. Strengths are kept. */
        public void setFull(java.util.List<String> names, boolean full) {
            for (String n : names) group(n).on = full || onByDefault(n);
        }

        /** Which of the ready-made amounts the groups match, or CUSTOM. */
        public HapticAmount amount(java.util.List<String> names) {
            return off ? HapticAmount.OFF : pickedAmount(names);
        }

        /** The same, looking past Off to the groups underneath. */
        public HapticAmount pickedAmount(java.util.List<String> names) {
            boolean light = true, full = true;
            for (String n : names) {
                Group g = groups == null ? null : groups.get(n);
                boolean on = g == null ? onByDefault(n) : g.on;
                full &= on;
                light &= on == onByDefault(n);
            }
            return light ? HapticAmount.LIGHT : full ? HapticAmount.FULL : HapticAmount.CUSTOM;
        }

        /** Sets a ready-made amount. Off keeps the groups as they are; CUSTOM only switches haptics back on. */
        public void setAmount(java.util.List<String> names, HapticAmount amount) {
            off = amount == HapticAmount.OFF;
            if (amount == HapticAmount.LIGHT || amount == HapticAmount.FULL) setFull(names, amount == HapticAmount.FULL);
        }
    }

    /** How much to feel, as one choice. CUSTOM is a hand-picked set of effect groups. */
    public enum HapticAmount { OFF, LIGHT, FULL, CUSTOM }

    public enum GyroMode { GRIPS, STICK_TOUCH, TOGGLE, ALWAYS }

    /** Which side of the screen the in-game button hints sit on. */
    public enum HintSide { LEFT, RIGHT }

    public static final class Gyro {
        public boolean enabled = false;
        /** When it aims: while both grips are held, while a thumb rests on the right stick, toggled by a button, or always. */
        public GyroMode mode = GyroMode.GRIPS;
        /** Camera degrees per degree the controller turns. */
        public float sensitivity = 2.0f;
        /** Up and down speed relative to left and right. */
        public float verticalRatio = 1.0f;
        public boolean invertPitch = false;
        /** Left and right follow gravity, so it works however the controller is tilted. */
        public boolean playerSpace = true;
        /** Movement slower than this (degrees a second) is smoothed to hide hand shake. 0 is off. */
        public float smoothing = 4f;
        /** Re-zero whenever the controller is still for a second. */
        public boolean autoCalibrate = true;
        /** The gyro's reading at rest, degrees a second, taken away from every reading. */
        public float biasX, biasY, biasZ;
    }

    public static final class Trackpads {
        /** Two-stage click feel on both pads: a soft tick on a light press, a firm click on a full one. */
        public boolean clickFeel = true;
        /** How hard a light press is, as a share of full pressure. */
        public float lightPress = 0.25f;
        /** Slide on the left pad to change hotbar slot. */
        public boolean hotbarStrip = true;
        /** How far to slide for one slot, as a share of the pad's width. */
        public float stripSpacing = 0.1f;
        /** The radial menu's eight slices, from the top, clockwise. */
        public List<String> radial = defaultRadial();
        /** Slide on the right pad to turn the camera, like a trackball. */
        public boolean trackball = false;
        public float trackballSpeed = 1.0f;
        /** 0 stops as soon as the thumb lifts; 1 coasts a long way. */
        public float trackballGlide = 0.5f;
    }

    public static List<String> defaultRadial() {
        return new ArrayList<>(List.of(Action.INVENTORY.id(), Action.SWAP_OFFHAND.id(), Action.PERSPECTIVE.id(),
                Action.key("key.screenshot"), Action.QUICK_MENU.id(), Action.CHAT.id(), Action.DROP.id(),
                Action.PICK_BLOCK.id()));
    }

    public static final class Menus {
        /** Multiplies the trackpad cursor's speed. 1 crosses about a quarter of the screen per slow swipe, more when fast. */
        public float trackpadSpeed = 1.0f;
        public boolean trackpadInvertY = false;
        /** Shows a keyboard to type with the controller whenever a text box has focus. */
        public boolean onScreenKeyboard = true;
        /** In inventories the left stick moves a pointer freely, slowing over slots, instead of stepping. */
        public boolean stickPointer = true;
        /** Stick pointer speed, as a multiple of the normal speed. */
        public float stickPointerSpeed = 1.0f;
        /** Shows which buttons do what at the bottom left of menus, while using the controller. */
        public boolean buttonHints = true;
        /** The same while playing, for the main buttons. */
        public boolean hudHints = false;
        /** Where the in-game hints sit. Menu hints always sit at the bottom left. */
        public HintSide hudHintsSide = HintSide.RIGHT;
        /** Type on the on-screen keyboard by touching and clicking the trackpads. */
        public boolean keyboardTrackpads = true;
    }

    public static Map<Control, String> defaultBindings() {
        Map<Control, String> b = new EnumMap<>(Control.class);
        b.put(Control.A, Action.JUMP.id());
        b.put(Control.B, Action.DROP.id());
        b.put(Control.X, Action.SWAP_OFFHAND.id());
        b.put(Control.Y, Action.INVENTORY.id());
        b.put(Control.LB, Action.HOTBAR_PREVIOUS.id());
        b.put(Control.RB, Action.HOTBAR_NEXT.id());
        b.put(Control.LT, Action.USE.id());
        b.put(Control.RT, Action.ATTACK.id());
        b.put(Control.L3, Action.SNEAK.id());
        b.put(Control.R3, Action.PERSPECTIVE.id());
        b.put(Control.DPAD_UP, Action.PICK_BLOCK.id());
        b.put(Control.DPAD_DOWN, Action.CHAT.id());
        b.put(Control.VIEW, Action.PLAYER_LIST.id());
        b.put(Control.MENU, Action.PAUSE.id());
        b.put(Control.STEAM, Action.QUICK_MENU.id());
        return b;
    }

    /** What a control does, or NONE. Steam always opens the quick menu, so there's always a way back to settings. */
    public String action(Control c) {
        if (c == Control.STEAM) return Action.QUICK_MENU.id();
        String a = bindings.get(c);
        return a == null || Parked.hides(a) ? Action.NONE.id() : a;
    }

    /** Fills anything a hand-edited or older file left out, and clamps silly values. */
    public TactileConfig repair() {
        upgrade();
        if (movement == null) movement = new Movement();
        if (camera == null) camera = new Camera();
        if (haptics == null) haptics = new Haptics();
        if (gyro == null) gyro = new Gyro();
        if (menus == null) menus = new Menus();
        if (grip == null) grip = new Grip();
        profile = profile == null ? "" : ProfileCode.cleanName(profile);
        if (profile.isBlank()) profile = "Default";
        camera.accelerationMax = clamp(camera.accelerationMax, 1, 4);
        menus.trackpadSpeed = clamp(menus.trackpadSpeed, 0.2f, 4);
        menus.stickPointerSpeed = clamp(menus.stickPointerSpeed, 0.2f, 4);
        haptics.overallDb = clamp(haptics.overallDb, -12, 6);
        if (haptics.groups == null) haptics.groups = new java.util.LinkedHashMap<>();
        haptics.groups.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
        haptics.groups.values().forEach(g -> g.db = Haptics.Level.nearest(g.db).db);
        if (bindings == null) bindings = defaultBindings();
        bindings.values().removeIf(v -> v == null || !Action.isValid(v));
        bindings.keySet().removeIf(k -> k == null);
        if (movement.sprintMode == null) movement.sprintMode = SprintMode.DOUBLE_FLICK;
        if (movement.sneakMode == null) movement.sneakMode = SneakMode.HOLD;
        if (menus.hudHintsSide == null) menus.hudHintsSide = HintSide.RIGHT;
        movement.deadZone = clamp(movement.deadZone, 0, 0.9f);
        movement.doubleFlickMs = Math.max(100, Math.min(1000, movement.doubleFlickMs));
        camera.deadZone = clamp(camera.deadZone, 0, 0.9f);
        camera.curve = clamp(camera.curve, 0.5f, 5);
        camera.yawSpeed = clamp(camera.yawSpeed, 10, 2000);
        camera.pitchSpeed = clamp(camera.pitchSpeed, 10, 2000);
        triggerThreshold = clamp(triggerThreshold, 0.05f, 0.95f);
        camera.flickMs = Math.max(0, Math.min(500, camera.flickMs));
        if (trackpads == null) trackpads = new Trackpads();
        trackpads.lightPress = clamp(trackpads.lightPress, 0.05f, 0.9f);
        trackpads.stripSpacing = clamp(trackpads.stripSpacing, 0.03f, 0.3f);
        trackpads.trackballSpeed = clamp(trackpads.trackballSpeed, 0.2f, 4);
        trackpads.trackballGlide = clamp(trackpads.trackballGlide, 0, 1);
        if (trackpads.radial == null) trackpads.radial = defaultRadial();
        trackpads.radial.replaceAll(v -> v == null || !Action.isValid(v) ? Action.NONE.id() : v);
        while (trackpads.radial.size() < 8) trackpads.radial.add(Action.NONE.id());
        while (trackpads.radial.size() > 8) trackpads.radial.remove(trackpads.radial.size() - 1);
        if (gyro.mode == null) gyro.mode = GyroMode.GRIPS;
        gyro.sensitivity = clamp(gyro.sensitivity, 0.1f, 10);
        gyro.verticalRatio = clamp(gyro.verticalRatio, 0.2f, 2);
        gyro.smoothing = clamp(gyro.smoothing, 0, 20);
        gyro.biasX = clamp(gyro.biasX, -8, 8);
        gyro.biasY = clamp(gyro.biasY, -8, 8);
        gyro.biasZ = clamp(gyro.biasZ, -8, 8);
        version = CURRENT_VERSION;
        return this;
    }

    /** Moves files written by older versions to new defaults, unless the player changed them. */
    private void upgrade() {
        if (version < 2 && camera != null
                && camera.yawSpeed == 330f && camera.pitchSpeed == 220f && camera.curve == 2.0f) {
            // Playtest 2026-12-13: full stick felt slightly fast, fine aim was right.
            Camera fresh = new Camera();
            camera.yawSpeed = fresh.yawSpeed;
            camera.pitchSpeed = fresh.pitchSpeed;
            camera.curve = fresh.curve;
        }
        if (version < 5) {
            // Playtest 2026-12-25: both trackpad speeds were too fast, so 100% is now what 70% was.
            // A speed someone chose keeps its feel; one left alone gets the new 100%.
            if (menus != null) menus.trackpadSpeed = sameFeel(menus.trackpadSpeed);
            if (trackpads != null) trackpads.trackballSpeed = sameFeel(trackpads.trackballSpeed);
        }
    }

    /** What {@link #PAD_BASE} takes off, put back, to the nearest 10% as the sliders have it. */
    private static float sameFeel(float old) {
        return old == 1 ? 1 : Math.round(old / PAD_BASE * 10) / 10f;
    }

    private static float clamp(float v, float lo, float hi) {
        return Float.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
    }
}
