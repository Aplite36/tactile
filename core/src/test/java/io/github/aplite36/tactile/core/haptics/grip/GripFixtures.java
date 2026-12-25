package io.github.aplite36.tactile.core.haptics.grip;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the fixtures in /grip, made by gen_fixtures.py from the Python reference, and repeats
 * the deterministic noise that script feeds through the chain.
 */
final class GripFixtures {
    private GripFixtures() {
    }

    /** The non-comment lines of a fixture, split on spaces. */
    static List<String[]> lines(String name) {
        try (InputStream in = GripFixtures.class.getResourceAsStream("/grip/" + name)) {
            if (in == null) throw new IllegalStateException("missing fixture " + name);
            List<String[]> out = new ArrayList<>();
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                out.add(line.trim().split(" "));
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** gen_fixtures.lcg_noise: float32 noise from an integer LCG. Returns the next seed. */
    static long lcgNoise(float[] out, long seed, float amp) {
        long s = seed;
        for (int i = 0; i < out.length; i++) {
            s = (s * 1103515245L + 12345L) % 2147483648L;
            long k = s % 20001 - 10000;
            out[i] = (float) k / 10000.0f * amp;
        }
        return s;
    }

    /** gen_fixtures.LcgRng: a 64-bit LCG giving doubles in [0, 1). */
    static final class Lcg {
        private long s;

        Lcg(long seed) {
            s = seed;
        }

        double next() {
            s = s * 6364136223846793005L + 1442695040888963407L;
            return (s >>> 11) * 0x1.0p-53;
        }
    }
}
