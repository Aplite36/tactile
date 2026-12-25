package io.github.aplite36.tactile.core.haptics.grip;

import io.github.aplite36.tactile.core.device.OutputReport;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The live stage and encoders against the Python reference (gp_output), byte for byte. */
class GripOutputTest {
    @Test
    void ulawTablesMatch() {
        List<String[]> f = GripFixtures.lines("ulaw.txt");
        String[] dec = f.get(0);
        assertEquals("decode", dec[0]);
        for (int b = 0; b < 256; b++) assertEquals(Integer.parseInt(dec[1 + b]), MuLawEncoder.DECODE[b], "decode " + b);
        String[] enc = f.get(1);
        for (int i = 1; i < enc.length; i++) {
            String[] p = enc[i].split(":");
            int x = Integer.parseInt(p[0]);
            assertEquals(Integer.parseInt(p[1]), MuLawEncoder.ENCODE[x + 32768] & 0xFF, "encode " + x);
        }
        assertEquals((byte) 0xFF, MuLawEncoder.ENCODE[32768]);
    }

    @Test
    void ulawBlocksMatchWithAndWithoutNoiseShaping() {
        List<String[]> f = GripFixtures.lines("ulaw.txt");
        MuLawEncoder enc = null;
        int blocks = 0;
        for (String[] t : f.subList(2, f.size())) {
            switch (t[0]) {
                case "shaping" -> {
                    enc = new MuLawEncoder(2);
                    enc.noiseShaping = t[1].equals("1");
                }
                case "block" -> {
                    int n = Integer.parseInt(t[1]);
                    float[] l = new float[n], r = new float[n];
                    for (int i = 0; i < n; i++) {
                        l[i] = Float.parseFloat(t[2 + 2 * i]);
                        r[i] = Float.parseFloat(t[3 + 2 * i]);
                    }
                    byte[] cl = new byte[n], cr = new byte[n];
                    enc.encode(l, n, 0, cl, 0);
                    enc.encode(r, n, 1, cr, 0);
                    for (int i = 0; i < n; i++) {
                        assertEquals(Integer.parseInt(t[2 + 2 * n + 2 * i]), cl[i] & 0xFF, "block " + blocks + " left " + i);
                        assertEquals(Integer.parseInt(t[3 + 2 * n + 2 * i]), cr[i] & 0xFF, "block " + blocks + " right " + i);
                    }
                    blocks++;
                }
                case "eprev" -> {
                    assertEquals(Double.parseDouble(t[1]), enc.carriedError(0));
                    assertEquals(Double.parseDouble(t[2]), enc.carriedError(1));
                }
                default -> throw new AssertionError(t[0]);
            }
        }
        assertEquals(26, blocks);
    }

    @Test
    void pcm16BlocksMatchGivenTheSameDraws() {
        List<String[]> f = GripFixtures.lines("pcm16.txt");
        List<Double> draws = new ArrayList<>();
        int[] at = {0};
        Pcm16Encoder enc = new Pcm16Encoder(() -> draws.get(at[0]++));
        for (String[] t : f) {
            int n = Integer.parseInt(t[1]);
            float[] l = new float[n], r = new float[n];
            for (int i = 0; i < n; i++) {
                l[i] = Float.parseFloat(t[2 + 2 * i]);
                r[i] = Float.parseFloat(t[3 + 2 * i]);
            }
            int o = 2 + 2 * n;
            assertEquals("|", t[o]);
            for (int i = 0; i < 4 * n; i++) draws.add(Double.parseDouble(t[o + 1 + i]));
            o += 1 + 4 * n;
            assertEquals("|", t[o]);
            short[] ql = new short[n], qr = new short[n];
            enc.encode(l, r, n, ql, qr);
            for (int i = 0; i < n; i++) {
                assertEquals(Short.parseShort(t[o + 1 + 2 * i]), ql[i], "left " + i);
                assertEquals(Short.parseShort(t[o + 2 + 2 * i]), qr[i], "right " + i);
            }
        }
        assertEquals(draws.size(), at[0]);
    }

    @Test
    void decodeCorrectionMatches() {
        List<String[]> f = GripFixtures.lines("live.txt");
        double[][] curve = curve(f.get(0));
        DecodeCorrection dc = new DecodeCorrection(curve);
        assertTrue(dc.active);
        String[] lut = f.get(1), lutx = f.get(2);
        for (int i = 0; i < DecodeCorrection.N_LUT; i++) {
            assertEquals(Double.parseDouble(lut[1 + i]), dc.lutGainDb[i], 1e-12, "lut " + i);
            assertEquals(Double.parseDouble(lutx[1 + i]), dc.lutDbX[i], 1e-12, "lutx " + i);
        }
        String[] probe = f.get(3);
        int bar = indexOf(probe, "|");
        for (int i = 1; i < bar; i++) {
            float want = Float.parseFloat(probe[bar + i]);
            float got = dc.apply(Double.parseDouble(probe[i]));
            assertEquals(want, got, Math.ulp(want), "probe " + probe[i]);
        }
        assertEquals("inactive", f.get(4)[0]);
        assertFalse(new DecodeCorrection(new double[][] {{-30, -30.5}, {-10, -10.2}, {0, 0}}).active);
        assertFalse(new DecodeCorrection(null).active);
    }

    /** The whole live stage over 1800 packets: heat builds up, gain steps ramp, codes match. */
    @Test
    void liveChainMatchesOverTime() {
        List<String[]> f = GripFixtures.lines("live.txt");
        double[][] curve = curve(f.get(0));
        Map<Integer, Double> gainSteps = Map.of(50, 0.5, 51, 0.5, 300, 1.4, 600, 1.0);
        int chains = 0;
        for (int li = 5; li < f.size(); li++) {
            String[] h = f.get(li);
            assertEquals("chain", h[0]);
            String name = h[1];
            GripStream.Format fmt = h[2].equals("ulaw") ? GripStream.Format.ULAW_4K : GripStream.Format.PCM16_8K;
            int n = Integer.parseInt(h[3]), blocks = Integer.parseInt(h[4]);
            assertEquals(fmt.samplesPerPacket, n);
            GripFixtures.Lcg rng = new GripFixtures.Lcg(2026);
            GripOutput out = new GripOutput(fmt, h[5].equals("1") ? curve : null, rng::next);
            long seed = 1234;
            float[] l = new float[n], r = new float[n];
            int checked = 0;
            li++;
            for (int b = 0; b < blocks; b++) {
                double a = (b / 200) % 3 != 2 ? 0.9 : 0.9 * 0.05;
                seed = GripFixtures.lcgNoise(l, seed, (float) a);
                seed = GripFixtures.lcgNoise(r, seed, (float) (a * 0.8));
                Double g = gainSteps.get(b);
                if (g != null) out.setGain(g);
                OutputReport p = out.packet(l, r);
                String[] at = f.get(li);
                if (at[0].equals("at") && Integer.parseInt(at[1]) == b) {
                    assertEquals(Double.parseDouble(at[2]), out.heatRise(), 1e-13, name + " heat at " + b);
                    int[] codes = samples(p, fmt);
                    for (int i = 0; i < 2 * n; i++) {
                        assertEquals(Integer.parseInt(at[4 + i]), codes[i], name + " block " + b + " sample " + i);
                    }
                    checked++;
                    li++;
                }
            }
            assertEquals("endchain", f.get(li)[0], name);
            assertTrue(checked > 20, name);
            chains++;
        }
        assertEquals(3, chains);
    }

    @Test
    void silenceCoolsAndResetsTheShaping() {
        GripOutput out = new GripOutput(GripStream.Format.ULAW_4K);
        float[] l = new float[31], r = new float[31];
        java.util.Arrays.fill(l, 0.8f);
        java.util.Arrays.fill(r, -0.8f);
        for (int i = 0; i < 100; i++) out.packet(l, r);
        double warm = out.heatRise();
        assertTrue(warm > 0);
        assertTrue(out.mulaw().carriedError(0) != 0);
        OutputReport s = out.silence();
        assertTrue(out.heatRise() < warm);
        assertEquals(0.0, out.mulaw().carriedError(0));
        assertArrayEquals(GripStream.silencePacket(GripStream.Format.ULAW_4K).body(), s.body());
    }

    @Test
    void strengthScalesTheOutput() {
        GripOutput out = new GripOutput(GripStream.Format.PCM16_8K, null, () -> 0.5);   // no dither
        out.setHeatCompensation(false);
        float[] l = new float[15], r = new float[15];
        java.util.Arrays.fill(l, 0.5f);
        out.setStrengthDb(-6.0);
        out.packet(l, r);                       // ramps from 1 to 0.501 across this packet
        int[] q = samples(out.packet(l, r), GripStream.Format.PCM16_8K);
        assertEquals(Math.round(0.5 * Math.pow(10, -6 / 20.0) * 32767), q[0]);
        assertEquals(0, q[1]);
    }

    /** Interleaved samples (left, right) back out of a 0x88 packet. */
    static int[] samples(OutputReport p, GripStream.Format fmt) {
        byte[] b = p.body();
        int n = fmt.samplesPerPacket;
        int[] out = new int[2 * n];
        for (int i = 0; i < n; i++) {
            if (fmt.ulaw) {
                out[2 * i] = b[1 + i] & 0xFF;
                out[2 * i + 1] = b[1 + n + i] & 0xFF;
            } else {
                out[2 * i] = (short) ((b[1 + 2 * i] & 0xFF) | (b[2 + 2 * i] << 8));
                int o = 1 + 2 * n + 1;
                out[2 * i + 1] = (short) ((b[o + 2 * i] & 0xFF) | (b[o + 1 + 2 * i] << 8));
            }
        }
        return out;
    }

    private static double[][] curve(String[] t) {
        assertEquals("curve", t[0]);
        double[][] c = new double[t.length - 1][];
        for (int i = 1; i < t.length; i++) {
            String[] p = t[i].split(",");
            c[i - 1] = new double[] {Double.parseDouble(p[0]), Double.parseDouble(p[1])};
        }
        return c;
    }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(s)) return i;
        return -1;
    }
}
