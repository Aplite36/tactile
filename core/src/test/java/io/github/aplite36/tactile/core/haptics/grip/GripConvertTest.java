package io.github.aplite36.tactile.core.haptics.grip;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static io.github.aplite36.tactile.core.haptics.grip.Fixtures.*;
import static org.junit.jupiter.api.Assertions.*;

/** The Java converter against clips rendered by the Python reference from synthetic sounds. */
class GripConvertTest {
    /** Required: the difference at least this far below the reference clip. */
    static final double MAX_ERROR_DB = -40;

    @TestFactory
    List<DynamicTest> matchesTheReference() {
        Map<String, Object> manifest = map(json("manifest.json"));
        Map<String, Object> inputs = map(manifest.get("inputs"));
        List<DynamicTest> tests = new ArrayList<>();
        for (Object o : list(manifest.get("cases"))) {
            Map<String, Object> c = map(o);
            String name = (String) c.get("name");
            tests.add(DynamicTest.dynamicTest(name, () -> {
                String input = (String) c.get("input");
                int fsIn = ((Number) map(inputs.get(input)).get("fs")).intValue();
                float[] x = floats(input + ".in.bin");
                float[] want = floats(name + ".out.bin");
                HaptifyParams p = HaptifyParams.fromMap(map(c.get("params")));
                int fsOut = ((Number) c.get("fsOut")).intValue();
                double volume = ((Number) c.get("volume")).doubleValue();
                double pitch = ((Number) c.get("pitch")).doubleValue();
                float[] got = GripConvert.haptify(x, fsIn, fsOut, p, volume, pitch);
                assertEquals(want.length, got.length, "length");
                double err = errorDb(widen(got), widen(want));
                System.out.printf("grip fixture %-18s error %7.1f dB%n", name, err);
                assertTrue(err < MAX_ERROR_DB, name + ": error " + err + " dB");
            }));
        }
        return tests;
    }

    @Test
    void silenceAndTinyInputsGiveSilence() {
        float[] z = GripConvert.haptify(new float[44100], 44100, 4000, HaptifyParams.defaults(), 1, 1);
        assertEquals(4000, z.length);
        for (float v : z) assertEquals(0, v);
        assertEquals(1, GripConvert.haptify(new float[10], 44100, 4000, HaptifyParams.defaults(), 1, 1).length);
    }

    @Test
    void staysWithinTheCeiling() {
        float[] x = new float[22050];
        for (int i = 0; i < x.length; i++) x[i] = (float) Math.sin(2 * Math.PI * 180 * i / 44100.0);
        HaptifyParams loud = HaptifyParams.defaults().with("strength", 12).with("buzz", 1);
        for (float v : GripConvert.haptify(x, 44100, 8000, loud, 2, 1)) assertTrue(Math.abs(v) <= 0.98f);
    }

    @Test
    void paramsFillMissingKeysFromDefaults() {
        HaptifyParams p = HaptifyParams.fromMap(Map.of("strength", 3, "auto_lower", 1, "length", 15000.0, "name", "x"));
        assertEquals(3, p.strength());
        assertEquals(1, p.autoLower());
        assertEquals(15000, p.length());
        assertEquals(HaptifyParams.defaults().tone(), p.tone());
        assertEquals(new HaptifyParams(0, 0, 1, 0, 200, 0.3, 0.15, 0.15, 60, 600, 0, 0, 0, 0.5), HaptifyParams.defaults());
    }

    /** Timing on a 2 s, 44.1 kHz sound at 4 kHz (printed, not asserted: machines differ). */
    @Test
    void timing() {
        float[] x = new float[88200];
        java.util.Random r = new java.util.Random(1);
        for (int i = 0; i < x.length; i++) {
            double t = i / 44100.0;
            x[i] = (float) (Math.exp(-t * 2) * (0.3 * Math.sin(2 * Math.PI * 2500 * t) + 0.1 * r.nextGaussian()));
        }
        HaptifyParams plain = HaptifyParams.defaults().with("length", 15000);
        HaptifyParams lowered = plain.with("lower", 24);
        System.out.printf("grip timing: 2 s at 44.1 kHz -> 4 kHz: %.1f ms, with lower_notes %.1f ms (median)%n",
                medianMs(() -> GripConvert.haptify(x, 44100, 4000, plain, 1, 1)),
                medianMs(() -> GripConvert.haptify(x, 44100, 4000, lowered, 1, 1)));
    }

    static double medianMs(Runnable r) {
        for (int i = 0; i < 20; i++) r.run();
        double[] t = new double[15];
        for (int i = 0; i < t.length; i++) {
            long t0 = System.nanoTime();
            r.run();
            t[i] = (System.nanoTime() - t0) / 1e6;
        }
        java.util.Arrays.sort(t);
        return t[t.length / 2];
    }

    static double[] widen(float[] f) {
        double[] d = new double[f.length];
        for (int i = 0; i < f.length; i++) d[i] = f[i];
        return d;
    }
}
