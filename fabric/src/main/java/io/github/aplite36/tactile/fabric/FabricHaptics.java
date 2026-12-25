package io.github.aplite36.tactile.fabric;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.ConnectionType;
import io.github.aplite36.tactile.core.device.ControllerService;
import io.github.aplite36.tactile.core.device.OutputReport;
import io.github.aplite36.tactile.core.haptics.grip.GripConvert;
import io.github.aplite36.tactile.core.haptics.grip.GripInputs;
import io.github.aplite36.tactile.core.haptics.grip.GripLibrary;
import io.github.aplite36.tactile.core.haptics.grip.GripMixer;
import io.github.aplite36.tactile.core.haptics.grip.GripOutput;
import io.github.aplite36.tactile.core.haptics.grip.GripRouter;
import io.github.aplite36.tactile.core.haptics.grip.GripStream;
import io.github.aplite36.tactile.core.haptics.grip.HaptifyParams;
import io.github.aplite36.tactile.core.input.PadClickFeel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * The game's side of the grip haptics. Each effect is made from the game sound it belongs to:
 * the file the game picked is decoded, converted to a grip clip (off the game thread, cached),
 * panned and mixed into the stream that runs while the controller is on its puck or a cable.
 * Over Bluetooth only the simplified built-in pulses play. Everything tunable comes from
 * effects.json.
 */
public final class FabricHaptics {
    private static final Gson GSON = new GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();
    /** The group whose on/off switch is the accessibility cues setting. */
    public static final String CUES_GROUP = "Accessibility cues";
    /** An effect to play when a group's setting changes. */
    private static final Map<String, String> SAMPLES = Map.ofEntries(
            Map.entry("Combat", "hurt"), Map.entry("Mining", "break_block"), Map.entry("Movement", "footsteps"),
            Map.entry("Body", "heartbeat"), Map.entry("World", "explosion"), Map.entry("Ambience", "rain"), Map.entry("Rewards", "level_up"),
            Map.entry("Music", "note_block"), Map.entry(CUES_GROUP, "cue_hostile"),
            Map.entry("Items and blocks", "place_block"), Map.entry("Creatures", "mob_hurt"),
            Map.entry("Menus", "menu_tick"), Map.entry("Trackpad", "pad_full"));
    /** Startup tune: note-block notes, played this far apart. */
    private static final int[] STARTUP_NOTES = {6, 10, 13, 18};
    private static final long STARTUP_GAP_MS = 160;
    /** An effect held up this long, by many new sounds at once, is dropped: it would be felt after its moment. */
    private static final long LATE_MS = 500;
    /** Converted clips kept, oldest dropped first. */
    private static final int KEEP_CLIPS = 256;

    /** What runs while the controller can take the stream. */
    private record Engine(GripStream.Format format, GripMixer mixer, GripOutput output, GripStream stream) {
    }

    private final ControllerService service;
    private final SoundFiles files = new SoundFiles();
    private final GripRouter router = new GripRouter();
    private final ScheduledExecutorService worker;
    private final Map<String, float[]> clips = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, float[]> eldest) {
            return size() > KEEP_CLIPS;
        }
    };
    private final Map<String, Long> builtinLast = new HashMap<>();
    private final Deque<String> recent = new ArrayDeque<>();
    private GripLibrary library;
    private GripMixer.Config mixing;
    private volatile Engine engine;
    private volatile boolean bluetooth;

    // Player watch state.
    private long lastAttackMs = -1;
    private Vec3 hitFrom;
    private boolean inWorld;
    /** The startup tune waits for this: its sound can't be found until the game has loaded. */
    private boolean tuneDue;
    private boolean wasSwinging;
    private float lastFall;
    private long nextBeatMs, nextHungerMs;
    private boolean hungry;
    private int lastBowTicks;
    private long nextBowMs;
    private Item lastTool = Items.AIR;
    private int lastToolDamage;
    private long lastPreviewMs;
    private final Loop elytra = new Loop("elytra"), minecart = new Loop("minecart");

    FabricHaptics(ControllerService service) {
        this.service = service;
        ScheduledThreadPoolExecutor w = new ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, "Tactile haptics");
            t.setDaemon(true);
            return t;
        });
        w.setRemoveOnCancelPolicy(true);
        this.worker = w;
        setLibrary(load());
    }

    private void setLibrary(GripLibrary lib) {
        library = lib;
        mixing = GripMixer.Config.fromMixing(lib.mixing);
    }

    /** The built-in effects, or config/tactile_controller/effects.json instead if there is one. */
    static GripLibrary load() {
        GripLibrary lib = null;
        Path own = TactileClient.loader().configDir().resolve("tactile_controller").resolve("effects.json");
        if (Files.isRegularFile(own)) {
            try (Reader r = Files.newBufferedReader(own, StandardCharsets.UTF_8)) {
                lib = GSON.fromJson(r, GripLibrary.class);
                if (lib != null) TactileClient.LOG.info("Tactile: using your haptic effects from {}", own);
            } catch (Exception e) {
                TactileClient.LOG.error("Tactile: couldn't read {}, using the built-in effects", own, e);
            }
        }
        if (lib == null) {
            try (InputStream in = FabricHaptics.class.getResourceAsStream("/assets/tactile_controller/haptics/effects.json")) {
                if (in != null) {
                    try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                        lib = GSON.fromJson(r, GripLibrary.class);
                    }
                }
            } catch (Exception e) {
                TactileClient.LOG.error("Tactile: couldn't read the built-in haptic effects", e);
            }
        }
        if (lib == null) lib = new GripLibrary();
        lib.index();
        for (String p : lib.problems()) TactileClient.LOG.warn("Tactile haptics: {}", p);
        return lib;
    }

    public GripLibrary library() {
        return library;
    }

    /** The resource packs changed: read and convert their sounds afresh. */
    void forgetSounds() {
        // On the worker, after any conversion still running, or that would put an old sound back.
        worker.execute(() -> {
            files.clear();
            synchronized (clips) {
                clips.clear();
            }
        });
    }

    /** Ids of the effects that played most recently, oldest first. For tests. */
    public List<String> recent() {
        synchronized (recent) {
            return new ArrayList<>(recent);
        }
    }

    private void remember(String id) {
        synchronized (recent) {
            recent.addLast(id);
            while (recent.size() > 64) recent.removeFirst();
        }
    }

    private static TactileConfig.Haptics cfg() {
        return TactileClient.config().haptics;
    }

    // ---- connection

    /** How the controller is connected now, or null when it isn't. */
    public ConnectionType connectionType() {
        if (service.status() != ControllerService.Status.CONNECTED) return null;
        ControllerService.Connection c = service.connection();
        return c == null ? null : c.type();
    }

    /** The grip stream format in use, or null (Bluetooth, or nothing connected). */
    public GripStream.Format format() {
        Engine e = engine;
        return e == null ? null : e.format();
    }

    /** On the game thread, when the controller connects. */
    public void connected() {
        ConnectionType type = connectionType();
        bluetooth = type == ConnectionType.BLUETOOTH;
        GripStream.Format f = GripStream.Format.forConnection(type);
        Engine old = engine;
        if (old == null || old.format() != f) {
            closeEngine();
            if (f != null) {
                GripMixer mixer = new GripMixer(f.rate, mixing);
                GripOutput output = new GripOutput(f);
                output.setStrengthDb(strengthDb());
                GripStream stream = new GripStream(f, mixer, output, service::sendNow, service::lastHeardNanos);
                stream.restWhenIdle(service::lastInputNanos);
                // After the old stream has closed, on the same thread: closing tells the controller to stop its grips.
                worker.execute(stream::start);
                engine = new Engine(f, mixer, output, stream);
            }
        }
        tuneDue = cfg().startupJingle;
    }

    /** When the controller goes away. */
    public void stop() {
        closeEngine();
        tuneDue = false;
        bluetooth = false;
        elytra.stop();
        minecart.stop();
    }

    private void closeEngine() {
        Engine e = engine;
        engine = null;
        if (e != null) {
            e.mixer().stopAll();
            worker.execute(e.stream()::close);
        }
    }

    private double strengthDb() {
        return library.overallStrengthDb + cfg().overallDb;
    }

    // ---- playing

    /** The gain in dB the settings give an effect, or NaN when its group is off. */
    private float settingDb(GripLibrary.Effect e) {
        if (CUES_GROUP.equals(e.category) && !cfg().soundCues) return Float.NaN;
        return cfg().groupDb(e.category);
    }

    /**
     * Plays an effect from a {@link GripRouter.Play}. {@code file} is the recording the game
     * picked, or null to pick one like the game would.
     */
    private void play(GripRouter.Play p, Sound file, boolean preview) {
        GripLibrary.Effect e = library.get(p.effect());
        if (e == null || cfg().off) return;
        float db = settingDb(e);
        if (Float.isNaN(db)) {
            if (!preview) return;
            db = 0;
        }
        remember(e.id);
        if (bluetooth) {
            GripLibrary.Effect fb = e.builtin() ? e : library.bluetoothFallback(e.id);
            if (fb != null) builtin(fb, "both", e.builtin() ? db + gainDb(p) : db, p.delayMs());
            return;
        }
        if (e.builtin()) {
            builtin(e, p.pan() > 0.3f ? "right" : p.pan() < -0.3f ? "left" : "both", db + gainDb(p), p.delayMs());
            return;
        }
        Engine en = engine;
        if (en == null || e.loops) return;
        Sound s = file != null ? file : files.pick(event(e.soundEvent));
        if (s == null) return;
        double gain = p.gain() * Math.pow(10, db / 20.0);
        String voice = p.effect();
        if (p.runtime().containsKey("voice")) voice += "#" + p.runtime().get("voice").intValue();
        String v = voice;
        long dueMs = Util.getMillis() + p.delayMs();
        Runnable job = () -> {
            float[] clip = clip(en.format().rate, e, s, p.runtime(), p.pitch());
            if (clip == null || !preview && Util.getMillis() - dueMs > LATE_MS) return;
            float[] out = scale(clip, gain);
            GripMixer.Tier tier = GripMixer.Tier.of(e.priority);
            double cool = preview ? 0 : e.cooldownMs;
            if (e.ownStereoMovement && !Float.isNaN(p.panTo())) {
                en.mixer().startMoving(out, p.pan(), p.panTo(), v, tier, cool, false);
            } else {
                en.mixer().startPanned(out, e.followsSoundSide || e.ownStereoMovement ? p.pan() : 0, v, tier, cool, false);
            }
        };
        if (p.delayMs() > 0) worker.schedule(job, p.delayMs(), TimeUnit.MILLISECONDS);
        else worker.execute(job);
    }

    private static float gainDb(GripRouter.Play p) {
        return (float) (20 * Math.log10(p.gain()));
    }

    /** Plays an effect by id, centred. */
    public void play(String id) {
        play(new GripRouter.Play(id, null, 0, Float.NaN, 1, 1, 0, Map.of()), null, false);
    }

    private static Identifier event(String name) {
        return name.contains(":") ? Identifier.parse(name) : Identifier.withDefaultNamespace(name);
    }

    /**
     * A sound converted for one effect, at the tier's level. On the worker thread. Cached by
     * file, effect, settings and pitch (in quarter semitones).
     */
    private float[] clip(int rate, GripLibrary.Effect e, Sound s, Map<String, Double> runtime, float gamePitch) {
        Map<String, Object> haptify = library.haptifyFor(e);
        GripInputs.Applied a = GripInputs.apply(e.id, runtime, e.settings, haptify, gamePitch);
        double pitch = gamePitch * a.pitch();
        long q = Math.round(48 * Math.log(Math.max(0.05, pitch)) / Math.log(2));
        double qp = Math.pow(2, q / 48.0);
        double vol = a.volume();
        long qv = Math.round(vol * 20);
        String key = s.getPath() + "|" + e.id + "|" + a.over() + "|" + q + "|" + qv + "|" + rate;
        synchronized (clips) {
            float[] have = clips.get(key);
            if (have != null) return have;
        }
        SoundFiles.Pcm pcm = files.load(s);
        if (pcm == null) return null;
        HaptifyParams params = HaptifyParams.fromMap(haptify);
        for (Map.Entry<String, Object> o : a.over().entrySet()) {
            if (o.getValue() instanceof Number n) params = params.with(o.getKey(), n.doubleValue());
        }
        double level = mixing.tierGain(GripMixer.Tier.of(e.priority)) * qv / 20.0;
        float[] clip;
        try {
            clip = GripConvert.haptify(pcm.mono(), pcm.rate(), rate, params, level, qp);
        } catch (RuntimeException ex) {
            TactileClient.LOG.debug("Tactile: couldn't convert {} for {}", s.getPath(), e.id, ex);
            return null;
        }
        synchronized (clips) {
            clips.put(key, clip);
        }
        return clip;
    }

    /** Converts an effect's sound now, on this thread, and says how long the clip is (0 if it can't). For tests. */
    public int convertNow(String id, int rate) {
        GripLibrary.Effect e = library.get(id);
        if (e == null || e.builtin()) return 0;
        Sound s = files.pick(event(e.soundEvent));
        float[] clip = s == null ? null : clip(rate, e, s, Map.of(), 1);
        return clip == null ? 0 : clip.length;
    }

    private static float[] scale(float[] clip, double gain) {
        if (Math.abs(gain - 1) < 1e-4) return clip;
        float[] out = new float[clip.length];
        for (int i = 0; i < clip.length; i++) out[i] = (float) (clip[i] * gain);
        return out;
    }

    /**
     * Sends a built-in effect: the report for that side, with its strength byte moved by the
     * settings, as many times as it repeats.
     */
    private void builtin(GripLibrary.Effect e, String side, float db, long delayMs) {
        if (service.status() != ControllerService.Status.CONNECTED) return;
        long now = Util.getMillis();
        synchronized (builtinLast) {
            Long last = builtinLast.get(e.id);
            if (e.cooldownMs > 0 && last != null && now - last < e.cooldownMs) return;
            builtinLast.put(e.id, now);
        }
        byte[] b = e.report(side);
        if (b == null || b.length < 2) return;
        OutputReport r = withGain(b, db + cfg().overallDb + library.overallStrengthDb);
        if (r == null) return;
        int times = Math.max(1, e.repeat.times);
        long gap = Math.max(0, Math.round(e.repeat.gapMs));
        for (int i = 0; i < times; i++) {
            long at = delayMs + i * gap;
            if (at <= 0) service.send(r);
            else worker.schedule(() -> service.send(r), at, TimeUnit.MILLISECONDS);
        }
    }

    /**
     * The report with its gain byte raised or lowered by {@code db}. The pad tick and click
     * report (0x82) keeps its gain in the fourth byte, the tone report (0x83) in the third;
     * other reports are sent as they are. Null when the result is too quiet to feel.
     */
    static OutputReport withGain(byte[] b, double db) {
        byte[] body = new byte[b.length - 1];
        System.arraycopy(b, 1, body, 0, body.length);
        int id = b[0] & 0xFF;
        int at = id == 0x82 ? 2 : id == 0x83 ? 1 : -1;
        if (at >= 0 && at < body.length) {
            int g = body[at] + (int) Math.round(db);
            if (g < -40) return null;
            body[at] = (byte) Math.min(6, g);
        }
        return new OutputReport(id, body, false);
    }

    // ---- what triggers effects

    /** From the sound mixin: every sound the game starts. */
    public void onSound(SoundInstance sound) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || sound == null) return;
        Identifier id = sound.getIdentifier();
        String name = id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
        double dx = Double.NaN, dy = Double.NaN, dz = Double.NaN;
        if (!sound.isRelative() && sound.getAttenuation() != SoundInstance.Attenuation.NONE) {
            Vec3 eye = p.getEyePosition();
            dx = sound.getX() - eye.x;
            dy = sound.getY() - eye.y;
            dz = sound.getZ() - eye.z;
        }
        // With the game's sound off (or not started) the instance is never resolved: pick a file.
        Sound file = sound.getSound();
        float pitch, volume;
        if (file != null && file.getPath() != null && !file.getPath().getPath().contains("empty")) {
            pitch = sound.getPitch();
            volume = Math.min(1, sound.getVolume());
        } else {
            file = null;
            pitch = sound instanceof io.github.aplite36.tactile.fabric.mixin.AbstractSoundInstanceAccessor a ? a.tactile$rawPitch() : 1;
            volume = sound instanceof io.github.aplite36.tactile.fabric.mixin.AbstractSoundInstanceAccessor a ? Math.min(1, a.tactile$rawVolume()) : 1;
        }
        // A mod can ask for any pitch, but the game plays between these.
        pitch = Float.isFinite(pitch) ? Math.clamp(pitch, 0.5f, 2f) : 1;
        if (!Float.isFinite(volume)) volume = 1;
        long now = Util.getMillis();
        List<GripRouter.Play> plays = router.route(new GripRouter.Sound(name, dx, dy, dz, volume, pitch, now), context(mc, p));
        for (GripRouter.Play play : plays) {
            GripRouter.Play scaled = new GripRouter.Play(play.effect(), play.event(), play.pan(), play.panTo(),
                    play.gain() * Math.max(0.2f, volume), play.pitch(), play.delayMs(), play.runtime());
            play(scaled, file, false);
        }
    }

    /** Where the hit now landing on the player came from, or null for harm from nowhere, such as hunger. */
    public void hitFrom(Vec3 from) {
        hitFrom = from;
    }

    private GripRouter.Context context(Minecraft mc, LocalPlayer p) {
        float hurtPan = hitFrom == null ? 0 : GripRouter.pan(hitFrom.x - p.getX(), hitFrom.z - p.getZ(), p.getYRot());
        var v = p.getVehicle();
        return new GripRouter.Context(p.getYRot(), mc.gameMode != null && mc.gameMode.isDestroying(),
                p.isFallFlying(), v instanceof AbstractMinecart, v instanceof AbstractHorse, v instanceof AbstractBoat,
                p.fishing != null, lastAttackMs, Math.max(lastFall, (float) p.fallDistance), hurtPan,
                cfg().soundCues && !Float.isNaN(cfg().groupDb(CUES_GROUP)));
    }

    /** Every client tick: strength, loops, and the effects with no game sound of their own. */
    public void tick(Minecraft mc) {
        Engine en = engine;
        if (en != null) en.output().setStrengthDb(strengthDb());
        if (tuneDue && mc.gui.overlay() == null) {
            tuneDue = false;
            startup();
        }
        long now = Util.getMillis();
        LocalPlayer p = mc.player;
        if (p == null || mc.isPaused()) {
            elytra.stop();
            minecart.stop();
            if (p == null) {
                resetWatch();
                if (inWorld && en != null) en.mixer().stopAll();
                inWorld = false;
            }
            return;
        }
        inWorld = true;

        boolean swinging = p.isSwinging();
        if (swinging && !wasSwinging) lastAttackMs = now;
        wasSwinging = swinging;

        // Heartbeat at four hearts or less, once per beat.
        float health = p.getHealth();
        if (p.isAlive() && health <= 8 && !p.getAbilities().instabuild) {
            if (now >= nextBeatMs) {
                double bpm = GripInputs.heartbeatBpm(health);
                play(new GripRouter.Play("heartbeat", null, 0, Float.NaN, 1, 1, 0, Map.of("bpm", bpm)), null, false);
                nextBeatMs = now + Math.round(60_000 / bpm);
            }
        } else {
            nextBeatMs = 0;
        }

        // Hunger: when the bar first drops to 3 or less, then every 20 seconds.
        boolean low = p.getFoodData().getFoodLevel() <= 6 && !p.getAbilities().instabuild;
        if (low && (!hungry || now >= nextHungerMs)) {
            play("hunger");
            nextHungerMs = now + 20_000;
        }
        hungry = low;

        // Bow: a creak every ~280 ms while drawing, then a click at full draw.
        if (p.isUsingItem() && p.getUseItem().getItem() instanceof BowItem) {
            int t = p.getTicksUsingItem();
            if (t < 20 && now >= nextBowMs) {
                play(new GripRouter.Play("bow_draw", null, 0, Float.NaN, 1, 1, 0, Map.of("draw", t / 20.0)), null, false);
                nextBowMs = now + 280;
            }
            if (t >= 20 && lastBowTicks < 20) play("bow_ready");
            lastBowTicks = t;
        } else {
            lastBowTicks = 0;
            nextBowMs = 0;
        }

        // A tool about to break: twice, 160 ms apart, as it drops under 5%.
        ItemStack tool = p.getMainHandItem();
        if (tool.isDamageableItem() && tool.is(lastTool)) {
            int max = tool.getMaxDamage(), dmg = tool.getDamageValue();
            int floor = Math.max(1, max / 20);
            if (max - dmg <= floor && max - lastToolDamage > floor) {
                play("tool_low");
                play(new GripRouter.Play("tool_low", null, 0, Float.NaN, 1, 1, 160, Map.of()), null, false);
            }
        }
        lastTool = tool.getItem();
        lastToolDamage = tool.getDamageValue();

        // Remember the fall until the landing sound has been heard.
        lastFall = p.onGround() ? lastFall * 0.5f : (float) p.fallDistance;

        double speed = p.getDeltaMovement().length();
        elytra.update(p.isFallFlying(), Math.min(1, speed / 2.0), "fly_speed");
        double cart = p.getVehicle() instanceof AbstractMinecart m ? m.getDeltaMovement().horizontalDistance() : 0;
        minecart.update(p.getVehicle() instanceof AbstractMinecart && cart > 0.02, Math.min(1, cart / 0.4), "cart_speed");
    }

    /**
     * A looping effect (elytra wind, minecart wheels): its sound repeats while it applies, and is
     * restarted at a new strength when the speed changes enough to feel.
     */
    private final class Loop {
        private final String id;
        private boolean on;
        private double speed = -1;
        private long changedMs;

        Loop(String id) {
            this.id = id;
        }

        void update(boolean active, double v, String input) {
            Engine en = engine;
            GripLibrary.Effect e = library.get(id);
            float db = e == null ? Float.NaN : settingDb(e);
            if (!active || en == null || e == null || Float.isNaN(db) || bluetooth) {
                stop();
                return;
            }
            long now = Util.getMillis();
            double q = Math.round(v * 10) / 10.0;
            // Stronger effects can push it out of the mix for good.
            boolean pushedOut = on && now - changedMs > 1000 && !en.mixer().playing(id);
            if (on && !pushedOut && (q == speed || now - changedMs < 250)) return;
            if (!on) remember(id);
            on = true;
            speed = q;
            changedMs = now;
            Sound s = files.pick(event(e.soundEvent));
            if (s == null) return;
            double gain = Math.pow(10, db / 20.0);
            worker.execute(() -> {
                float[] clip = clip(en.format().rate, e, s, Map.of(input, q), 1);
                if (clip == null) return;
                synchronized (this) {
                    if (!on || engine != en) return;
                    en.mixer().stop(id);
                    en.mixer().startPanned(scale(clip, gain), 0, id, GripMixer.Tier.of(e.priority), 0, true);
                }
            });
        }

        synchronized void stop() {
            if (!on) return;
            on = false;
            speed = -1;
            Engine en = engine;
            if (en != null) en.mixer().stop(id);
        }
    }

    private void resetWatch() {
        lastAttackMs = -1;
        wasSwinging = false;
        lastFall = 0;
        nextBeatMs = 0;
        hungry = false;
        lastBowTicks = 0;
        lastTool = Items.AIR;
    }

    // ---- built-in feel and previews

    /** Four rising plings, left to right. Its own switch decides, not the Music group. */
    public void startup() {
        for (int i = 0; i < STARTUP_NOTES.length; i++) {
            float pitch = (float) Math.pow(2, (STARTUP_NOTES[i] - 12) / 12.0);
            float pan = -1 + 2f * i / (STARTUP_NOTES.length - 1);
            play(new GripRouter.Play("startup", null, pan, Float.NaN, 1, pitch, i * STARTUP_GAP_MS,
                    Map.of("voice", (double) i)), null, true);
        }
    }

    /** A trackpad click stage, on the pad's own side. */
    public void padFeel(PadClickFeel.Event e, boolean right) {
        String id = switch (e) {
            case LIGHT -> "pad_light";
            case CLICK -> "pad_full";
            case RELEASE -> "pad_release";
        };
        play(new GripRouter.Play(id, null, right ? 1 : -1, Float.NaN, 1, 1, 0, Map.of()), null, false);
    }

    /** The light tick as the cursor reaches a new slot or a setting changes. */
    public void slotTick() {
        play(new GripRouter.Play("menu_tick", null, 1, Float.NaN, 1, 1, 0, Map.of()), null, false);
    }

    /** How loud moving between keys is next to a menu tick, so clicking a key stands out from it. */
    private static final float KEY_TICK_GAIN = 0.5f;

    /** A thumb moved onto another key: softer than any press, and on its own side. */
    public void keyTick(int side) {
        play(new GripRouter.Play("menu_tick", null, side, Float.NaN, KEY_TICK_GAIN, 1, 0, Map.of()), null, false);
    }

    /** A key typed on the on-screen keyboard with a button. */
    public void keyTap() {
        play(new GripRouter.Play("menu_tick", null, 0, Float.NaN, 1, 1, 0, Map.of()), null, false);
    }

    /** The overall test: the startup tune, or a single thump over Bluetooth. */
    public void preview() {
        if (throttled()) return;
        // The tune can't be sent over Bluetooth, but a hit has a simpler version that can.
        if (bluetooth) play(new GripRouter.Play("hurt", null, 0, Float.NaN, 1, 1, 0, Map.of()), null, true);
        else startup();
    }

    /** A group's sample, when its setting changes. At most a few a second. */
    public void preview(String group) {
        if (throttled()) return;
        String id = SAMPLES.get(group);
        if (id == null) return;
        GripLibrary.Effect e = library.get(id);
        if (e == null || Float.isNaN(settingDb(e))) return;
        float pan = CUES_GROUP.equals(group) ? 0.8f : 0;
        play(new GripRouter.Play(id, null, pan, Float.NaN, 1, 1, 0, Map.of()), null, true);
    }

    private boolean throttled() {
        long now = Util.getMillis();
        if (now - lastPreviewMs < 300) return true;
        lastPreviewMs = now;
        return false;
    }
}
