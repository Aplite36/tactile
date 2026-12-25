package io.github.aplite36.tactile.core.haptics.grip;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class GripMixerTest {
    /** Clips are float32 here and float64 in the Python: outputs agree to float32 rounding. */
    private static final double TOLERANCE = 2e-6;

    /** Replays every scenario in mixer.txt (ducking, voice cap, max same, cooldown, drop fade, loops, clip, pan). */
    @TestFactory
    List<DynamicTest> matchesPythonScenarios() {
        List<DynamicTest> tests = new ArrayList<>();
        List<String[]> lines = GripFixtures.lines("mixer.txt");
        int i = 0;
        while (i < lines.size()) {
            int from = i;
            while (!lines.get(i)[0].equals("end")) i++;
            List<String[]> body = lines.subList(from, i);
            i++;
            tests.add(DynamicTest.dynamicTest(body.get(0)[1], () -> replay(body)));
        }
        assertEquals(9, tests.size());
        return tests;
    }

    private static void replay(List<String[]> body) {
        String name = body.get(0)[1];
        int rate = Integer.parseInt(body.get(1)[1]);
        GripMixer m = new GripMixer(rate);
        Map<String, float[][]> stereo = new HashMap<>();
        Map<String, float[]> mono = new HashMap<>();
        int mixes = 0;
        for (int li = 2; li < body.size(); li++) {
            String[] t = body.get(li);
            switch (t[0]) {
                case "const" -> {
                    int n = Integer.parseInt(t[2]);
                    float[] l = new float[n], r = new float[n];
                    java.util.Arrays.fill(l, (float) Double.parseDouble(t[3]));
                    java.util.Arrays.fill(r, (float) Double.parseDouble(t[4]));
                    stereo.put(t[1], new float[][] {l, r});
                }
                case "lin" -> {
                    int n = Integer.parseInt(t[2]);
                    stereo.put(t[1], new float[][] {
                            toFloat(DecodeCorrection.linspace(d(t[3]), d(t[4]), n)),
                            toFloat(DecodeCorrection.linspace(d(t[5]), d(t[6]), n))});
                }
                case "clip" -> {
                    int n = Integer.parseInt(t[2]);
                    float[] l = new float[n], r = new float[n];
                    for (int k = 0; k < n; k++) {
                        l[k] = Float.parseFloat(t[3 + 2 * k]);
                        r[k] = Float.parseFloat(t[4 + 2 * k]);
                    }
                    stereo.put(t[1], new float[][] {l, r});
                }
                case "mono" -> {
                    int n = Integer.parseInt(t[2]);
                    float[] y = new float[n];
                    for (int k = 0; k < n; k++) y[k] = Float.parseFloat(t[3 + k]);
                    mono.put(t[1], y);
                }
                case "start", "startpan", "startmove" -> {
                    String id = t[2];
                    GripMixer.Tier tier = GripMixer.Tier.of(t[3]);
                    double cool = d(t[4]);
                    boolean loop = t[5].equals("1");
                    boolean ok;
                    int arrow;
                    if (t[0].equals("start")) {
                        float[][] c = stereo.get(t[1]);
                        ok = m.start(c[0], c[1], id, tier, cool, loop);
                        arrow = 6;
                    } else if (t[0].equals("startpan")) {
                        ok = m.startPanned(mono.get(t[1]), d(t[6]), id, tier, cool, loop);
                        arrow = 7;
                    } else {
                        ok = m.startMoving(mono.get(t[1]), d(t[6]), d(t[7]), id, tier, cool, loop);
                        arrow = 8;
                    }
                    assertEquals("->", t[arrow]);
                    assertEquals(t[arrow + 1].equals("1"), ok, name + " line " + li + ": start result");
                    assertEquals(Long.parseLong(t[arrow + 2]), m.dropped(), name + " line " + li + ": dropped");
                }
                case "stop" -> {
                    if (t[1].equals("*")) m.stopAll();
                    else m.stop(t[1]);
                }
                case "mix" -> {
                    int n = Integer.parseInt(t[1]);
                    float[] l = new float[n], r = new float[n];
                    m.mix(l, r, n);
                    for (int k = 0; k < n; k++) {
                        check(name, mixes, k, "left", Float.parseFloat(t[2 + k]), l[k]);
                        check(name, mixes, k, "right", Float.parseFloat(t[2 + n + k]), r[k]);
                    }
                    mixes++;
                }
                default -> fail("unknown fixture line " + t[0]);
            }
        }
    }

    private static void check(String scenario, int block, int k, String side, float want, float got) {
        if (Math.abs(want - got) > TOLERANCE) {
            fail(scenario + " block " + block + " sample " + k + " " + side + ": want " + want + ", got " + got);
        }
    }

    @Test
    void duckingSettlesAtTheTierAmount() {
        GripMixer m = new GripMixer(4000);
        float[] bed = filled(40000, 0.5f);
        m.start(bed, bed, "rain", GripMixer.Tier.AMBIENT, 0, true);
        float[] hit = filled(40000, 0f);
        m.start(hit, hit, "hurt", GripMixer.Tier.DANGER, 0, false);
        float[] l = new float[31], r = new float[31];
        for (int i = 0; i < 40; i++) m.mix(l, r, 31);   // 310 ms, far past the 10 ms attack
        assertEquals(0.5 * Math.pow(10, -12 / 20.0), l[0], 1e-6);
        m.stop("hurt");
        for (int i = 0; i < 4; i++) m.mix(l, r, 31);    // 31 ms of a 250 ms release: still well down
        assertTrue(l[0] < 0.5 * Math.pow(10, -6 / 20.0));
        for (int i = 0; i < 400; i++) m.mix(l, r, 31);
        assertEquals(0.5, l[0], 1e-5);
    }

    @Test
    void sumIsClippedAt098() {
        GripMixer m = new GripMixer(4000);
        float[] a = filled(100, 0.7f), b = filled(100, -0.7f);
        m.start(a, b, "x", GripMixer.Tier.NORMAL, 0, false);
        m.start(a, b, "y", GripMixer.Tier.NORMAL, 0, false);
        float[] l = new float[31], r = new float[31];
        assertTrue(m.mix(l, r, 31));
        assertEquals(0.98f, l[0]);
        assertEquals(-0.98f, r[0]);
    }

    @Test
    void idleMixIsSilentAndSaysSo() {
        GripMixer m = new GripMixer(4000);
        float[] l = {1, 1, 1}, r = {1, 1, 1};
        assertFalse(m.mix(l, r, 3));
        assertEquals(0f, l[0]);
        assertEquals(0f, r[2]);
        assertFalse(m.start(new float[0], new float[0], "empty", GripMixer.Tier.NORMAL, 0, true));
    }

    @Test
    void fadingClipEndsAtItsEnd() {
        // A clip with 8 samples left when it makes way plays those 8, faded, then stops
        // (the Python wraps around and plays the start again).
        GripMixer m = new GripMixer(4000);
        float[] c = filled(70, 0.2f);
        m.start(c, c, "s", GripMixer.Tier.NORMAL, 0, false);
        float[] l = new float[62], r = new float[62];
        m.mix(l, r, 62);
        m.start(c, c, "s", GripMixer.Tier.NORMAL, 0, false);
        m.start(c, c, "s", GripMixer.Tier.NORMAL, 0, false);   // the first copy fades
        m.mix(l, r, 62);
        // first copy: 8 samples, ramp from 60/60 down; the others at full 0.2
        assertEquals(0.6, l[0], 1e-6);
        assertEquals(0.4 + 0.2 * 53 / 60.0, l[7], 1e-6);
        assertEquals(0.4, l[8], 1e-6);
        assertEquals(2, m.voiceCount());
    }

    @Test
    void configReadsTheMixingBlock() {
        Map<String, Object> mixing = new LinkedHashMap<>();
        mixing.put("tiers", List.of("ambient", "frequent", "normal", "important", "danger"));
        mixing.put("tier_level_db", Map.of("ambient", -9.0, "frequent", -4.5));
        mixing.put("duck_db", Map.of("danger", -15.0, "bogus", 3.0));
        mixing.put("max_voices", 4.0);
        mixing.put("max_same_effect", 1);
        mixing.put("duck_attack_ms", 5.0);
        mixing.put("duck_release_ms", 300.0);
        GripMixer.Config c = GripMixer.Config.fromMixing(mixing);
        assertEquals(-9.0, c.tierLevelDb[0]);
        assertEquals(-4.5, c.tierLevelDb[1]);
        assertEquals(0.0, c.tierLevelDb[2]);
        assertEquals(-15.0, c.duckDb[4]);
        assertEquals(-9.0, c.duckDb[3]);
        assertEquals(4, c.maxVoices);
        assertEquals(1, c.maxSame);
        assertEquals(5.0, c.duckAttackMs);
        assertEquals(300.0, c.duckReleaseMs);
        assertEquals(15.0, c.dropFadeMs);
        assertEquals(Math.pow(10, -9 / 20.0), c.tierGain(GripMixer.Tier.AMBIENT), 1e-12);
        assertEquals(GripMixer.Tier.NORMAL, GripMixer.Tier.of("whatever"));
        assertEquals(GripMixer.Tier.DANGER, GripMixer.Tier.of("danger"));

        GripMixer m = new GripMixer(4000, c);
        float[] x = filled(1000, 0.1f);
        assertTrue(m.start(x, x, "a", GripMixer.Tier.NORMAL, 0, false));
        assertTrue(m.start(x, x, "a", GripMixer.Tier.NORMAL, 0, false));   // max same 1: first fades
        assertEquals(2, m.voiceCount());
    }

    @Test
    void startFromAnotherThreadWhileMixing() throws Exception {
        GripMixer m = new GripMixer(4000);
        AtomicBoolean stop = new AtomicBoolean();
        AtomicInteger started = new AtomicInteger();
        Thread game = new Thread(() -> {
            float[] c = filled(200, 0.01f);
            int i = 0;
            while (!stop.get()) {
                if (m.startPanned(c, (i % 21 - 10) / 10.0, "e" + (i % 9), GripMixer.Tier.values()[i % 5], 0, i % 7 == 0)) {
                    started.incrementAndGet();
                }
                if (i % 50 == 0) m.stop("e3");
                i++;
            }
        });
        game.start();
        float[] l = new float[31], r = new float[31];
        for (int b = 0; b < 20000; b++) {
            m.mix(l, r, 31);
            for (int k = 0; k < 31; k++) assertTrue(Math.abs(l[k]) <= 0.98f && Math.abs(r[k]) <= 0.98f);
        }
        stop.set(true);
        game.join();
        assertTrue(started.get() > 0);
        assertTrue(m.voiceCount() <= 6 + 64);
    }

    private static float[] filled(int n, float v) {
        float[] a = new float[n];
        java.util.Arrays.fill(a, v);
        return a;
    }

    private static float[] toFloat(double[] a) {
        float[] f = new float[a.length];
        for (int i = 0; i < a.length; i++) f[i] = (float) a[i];
        return f;
    }

    private static double d(String s) {
        return Double.parseDouble(s);
    }

    @Test
    void aClipWithABrokenSampleDoesntSpreadIt() {
        GripMixer m = new GripMixer(4000);
        float[] clip = {0.5f, Float.NaN, Float.POSITIVE_INFINITY, 0.5f};
        m.start(clip, clip, "x", GripMixer.Tier.NORMAL, 0, false);
        float[] l = new float[4], r = new float[4];
        m.mix(l, r, 4);
        for (int i = 0; i < 4; i++) assertTrue(Float.isFinite(l[i]) && Float.isFinite(r[i]), "sample " + i + " is " + l[i]);
    }

    @Test
    void saysWhetherAnEffectIsStillPlaying() {
        GripMixer.Config one = new GripMixer.Config();
        one.maxVoices = 1;
        GripMixer m = new GripMixer(4000, one);
        float[] clip = new float[4000];
        m.start(clip, clip, "wind", GripMixer.Tier.NORMAL, 0, true);
        assertTrue(m.playing("wind"));
        m.start(clip, clip, "hurt", GripMixer.Tier.IMPORTANT, 0, false);
        assertFalse(m.playing("wind"), "pushed out by something that matters more");
    }
}
