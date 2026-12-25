package io.github.aplite36.tactile.core.haptics.grip;

import io.github.aplite36.tactile.core.device.ConnectionType;
import io.github.aplite36.tactile.core.device.OutputReport;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GripStreamTest {
    // ---- packet layout ------------------------------------------------------------------

    @Test
    void setupReports() {
        assertReport(GripStream.stopReport(), 0x86, 0x01, 0x02, 0x00);
        assertReport(GripStream.setupReport(GripStream.Format.ULAW_4K), 0x86, 0x02, 0x02, 0x09);
        assertReport(GripStream.setupReport(GripStream.Format.PCM16_4K), 0x86, 0x02, 0x02, 0x01);
        assertReport(GripStream.setupReport(GripStream.Format.PCM16_8K), 0x86, 0x02, 0x02, 0x00);
    }

    @Test
    void ulawPacketLayout() {
        byte[] l = new byte[31], r = new byte[31];
        for (int i = 0; i < 31; i++) {
            l[i] = (byte) i;
            r[i] = (byte) (0x80 + i);
        }
        OutputReport p = GripStream.ulawPacket(l, r);
        assertEquals(0x88, p.id());
        assertFalse(p.feature());
        byte[] b = p.body();
        assertEquals(63, b.length);
        assertEquals(0x1f, b[0]);
        for (int i = 0; i < 31; i++) {
            assertEquals(i, b[1 + i]);
            assertEquals((byte) (0x80 + i), b[32 + i]);
        }
    }

    @Test
    void pcm16PacketLayout() {
        short[] l = new short[15], r = new short[15];
        for (int i = 0; i < 15; i++) {
            l[i] = (short) (0x0102 * (i + 1));
            r[i] = (short) -(i + 1);
        }
        l[14] = Short.MIN_VALUE;
        r[14] = Short.MAX_VALUE;
        byte[] b = GripStream.pcm16Packet(l, r).body();
        assertEquals(63, b.length);
        assertEquals(0x1e, b[0]);
        assertEquals(0x02, b[1]);   // 0x0102 little-endian
        assertEquals(0x01, b[2]);
        assertEquals((byte) 0x00, b[29]);   // l[14] = 0x8000
        assertEquals((byte) 0x80, b[30]);
        assertEquals(0, b[31]);              // pad
        assertEquals((byte) 0xff, b[32]);   // -1
        assertEquals((byte) 0xff, b[33]);
        assertEquals((byte) 0xfe, b[34]);   // -2
        assertEquals((byte) 0xff, b[35]);
        assertEquals((byte) 0xff, b[60]);   // r[14] = 0x7fff
        assertEquals((byte) 0x7f, b[61]);
        assertEquals(0, b[62]);              // pad
    }

    @Test
    void silencePackets() {
        byte[] u = GripStream.silencePacket(GripStream.Format.ULAW_4K).body();
        assertEquals(0x1f, u[0]);
        for (int i = 1; i < 63; i++) assertEquals((byte) 0xff, u[i]);
        for (GripStream.Format f : new GripStream.Format[] {GripStream.Format.PCM16_4K, GripStream.Format.PCM16_8K}) {
            byte[] p = GripStream.silencePacket(f).body();
            assertEquals(0x1e, p[0]);
            for (int i = 1; i < 63; i++) assertEquals(0, p[i]);
        }
    }

    @Test
    void formats() {
        assertEquals(7_750_000L, GripStream.Format.ULAW_4K.periodNanos());
        assertEquals(3_750_000L, GripStream.Format.PCM16_4K.periodNanos());
        assertEquals(1_875_000L, GripStream.Format.PCM16_8K.periodNanos());
        assertEquals(GripStream.Format.ULAW_4K, GripStream.Format.forConnection(ConnectionType.PUCK));
        assertEquals(GripStream.Format.PCM16_8K, GripStream.Format.forConnection(ConnectionType.USB));
        assertNull(GripStream.Format.forConnection(ConnectionType.BLUETOOTH));
        // due times are exact, with no rounding build-up, even after days
        GripStream.Format f = GripStream.Format.PCM16_8K;
        assertEquals(1_875_000L * 1_000_000_007L, f.dueNanos(1_000_000_007L));
        assertEquals(7_750_000L * 123_456_789L, GripStream.Format.ULAW_4K.dueNanos(123_456_789L));
        assertThrows(IllegalArgumentException.class, () -> new GripStream(null, new GripMixer(4000),
                new GripOutput(GripStream.Format.ULAW_4K), r -> true, null));
    }

    // ---- the clock, simulated -----------------------------------------------------------

    private static final class Recorder implements GripStream.Sink {
        final List<OutputReport> sent = Collections.synchronizedList(new ArrayList<>());
        final List<Long> times = Collections.synchronizedList(new ArrayList<>());
        volatile boolean ok = true;
        volatile long now;

        @Override
        public boolean send(OutputReport r) {
            if (!ok) return false;
            sent.add(r);
            times.add(now == 0 ? System.nanoTime() : now);
            return true;
        }

        int audio() {
            synchronized (sent) {
                return (int) sent.stream().filter(r -> r.id() == 0x88).count();
            }
        }

        int setups() {
            synchronized (sent) {
                return (int) sent.stream().filter(r -> r.id() == 0x86 && r.body()[0] == 0x02).count();
            }
        }
    }

    private static GripStream stream(GripStream.Format f, GripMixer m, Recorder rec, AtomicLong heard) {
        return new GripStream(f, m, new GripOutput(f), rec, heard == null ? null : heard::get,
                new GripStream.Clock() {
                    @Override
                    public long nanoTime() {
                        throw new AssertionError("driven by pump");
                    }

                    @Override
                    public void parkUntil(long deadline, boolean exact) {
                        throw new AssertionError("driven by pump");
                    }
                });
    }

    @Test
    void steadyClockWithJitterDoesNotDrift() {
        GripStream.Format f = GripStream.Format.ULAW_4K;
        Recorder rec = new Recorder();
        GripStream s = stream(f, new GripMixer(4000), rec, null);
        long t0 = 5_000_000_000L;
        long next = s.pump(t0);
        assertEquals(6, rec.sent.size(), "stop and setup, then 3 primed packets and packet 0");
        assertEquals(0x86, rec.sent.get(0).id());
        assertEquals(0x86, rec.sent.get(1).id());
        assertEquals(t0 + f.periodNanos(), next);
        java.util.Random jitter = new java.util.Random(1);
        long now = t0;
        long k = 1;
        // ten simulated seconds of wake-ups 0 to 3 ms late
        while (now < t0 + 10_000_000_000L) {
            now = next + jitter.nextInt(3_000_000);
            next = s.pump(now);
            k = (next - t0) / f.periodNanos();
            assertEquals(t0 + f.dueNanos(k), next, "deadlines stay on the grid");
        }
        long due = (now - t0) / f.periodNanos() + 1;   // packets 0..floor((now - t0) / period)
        assertEquals(due + GripStream.PRIME_PACKETS, rec.audio());
        assertEquals(k, due);
        assertEquals(1, rec.setups());
        assertEquals(0, s.packetsSkipped());
    }

    @Test
    void lateWakeCatchesUpAndStallSkips() {
        GripStream.Format f = GripStream.Format.PCM16_8K;
        Recorder rec = new Recorder();
        GripStream s = stream(f, new GripMixer(8000), rec, null);
        long t0 = 1_000_000L;
        s.pump(t0);
        int before = rec.audio();
        // five periods late: the five missed packets and the current one go at once
        long next = s.pump(t0 + 5 * f.periodNanos() + 1000);
        assertEquals(before + 5, rec.audio());
        assertEquals(t0 + 6 * f.periodNanos(), next);
        // a 1 s stall: skip ahead instead of flooding the controller's ~10-packet buffer
        before = rec.audio();
        long late = next + 1_000_000_000L;
        next = s.pump(late);
        assertTrue(rec.audio() - before <= GripStream.MAX_CATCH_UP + 1, "sent " + (rec.audio() - before));
        assertTrue(s.packetsSkipped() > 500);
        assertTrue(next > late && next - late <= f.periodNanos());
        assertEquals(0, (next - t0) % f.periodNanos(), "still on the grid");
    }

    @Test
    void resendsSetupAfterFailedWritesAndAfterQuiet() {
        GripStream.Format f = GripStream.Format.ULAW_4K;
        Recorder rec = new Recorder();
        AtomicLong heard = new AtomicLong();
        GripStream s = stream(f, new GripMixer(4000), rec, heard);
        long t = 10_000_000_000L;
        heard.set(t);
        long next = s.pump(t);
        assertEquals(1, rec.setups());
        // the controller goes away: writes fail, nothing is sent, the clock keeps going
        rec.ok = false;
        for (int i = 0; i < 20; i++) next = s.pump(next);
        assertTrue(s.failedWrites() > 0);
        rec.ok = true;
        int before = rec.sent.size();
        heard.set(next);
        next = s.pump(next);
        assertEquals(2, rec.setups(), "setup again once writes work");
        assertEquals(0x86, rec.sent.get(before).id());
        assertEquals(0x01, rec.sent.get(before).body()[0], "stop first");
        // quiet for 1.6 s while packets keep going: no new setup until it's heard again
        long quietFrom = next;
        while (next < quietFrom + 1_600_000_000L) next = s.pump(next);
        assertEquals(2, rec.setups());
        heard.set(next);
        next = s.pump(next);
        assertEquals(3, rec.setups(), "heard again after a quiet spell");
        // short gaps don't count
        long gapFrom = next;
        while (next < gapFrom + 1_000_000_000L) next = s.pump(next);
        heard.set(next);
        s.pump(next);
        assertEquals(3, rec.setups());
    }

    @Test
    void sendsMixedAudioThenSilence() {
        GripStream.Format f = GripStream.Format.ULAW_4K;
        Recorder rec = new Recorder();
        GripMixer m = new GripMixer(4000);
        GripStream s = stream(f, m, rec, null);
        float[] clip = new float[62];
        java.util.Arrays.fill(clip, 0.5f);
        m.startPanned(clip, -1.0, "hit", GripMixer.Tier.NORMAL, 0, false);
        long next = s.pump(0);                 // setup + 3 primed + 1: the clip lasts two packets
        for (int i = 0; i < 3; i++) next = s.pump(next);
        List<OutputReport> audio = rec.sent.stream().filter(r -> r.id() == 0x88).toList();
        byte[] silence = GripStream.silencePacket(f).body();
        assertFalse(java.util.Arrays.equals(silence, audio.get(0).body()));
        assertEquals((byte) 0xff, audio.get(0).body()[40], "right grip silent: panned left");
        assertFalse(java.util.Arrays.equals(silence, audio.get(1).body()));
        for (int i = 2; i < audio.size(); i++) assertArrayEquals(silence, audio.get(i).body());
    }

    @Test
    void restsWhenTheControllerIsLeftAlone() {
        GripStream.Format f = GripStream.Format.ULAW_4K;
        Recorder rec = new Recorder();
        GripMixer m = new GripMixer(4000);
        GripStream s = stream(f, m, rec, null);
        long minute = 60_000_000_000L, t0 = minute;
        AtomicLong input = new AtomicLong(t0);
        s.restWhenIdle(input::get);
        long next = s.pump(t0);
        // an effect four minutes in counts as use: whoever is watching still feels it
        while (next < t0 + 4 * minute) next = s.pump(next);
        m.startPanned(new float[62], 0, "hit", GripMixer.Tier.NORMAL, 1000, false);
        while (next < t0 + 9 * minute - f.periodNanos()) next = s.pump(next);
        assertEquals(0, s.packetsSkipped());
        assertEquals((next - t0) / f.periodNanos() + GripStream.PRIME_PACKETS, rec.audio(), "every packet sent until then");
        while (next < t0 + 9 * minute + 1_000_000_000L) next = s.pump(next);
        int sent = rec.sent.size();
        assertReport(rec.sent.get(sent - 1), 0x86, 0x01, 0x02, 0x00);
        while (next < t0 + 30 * minute) next = s.pump(next);
        assertEquals(sent, rec.sent.size(), "nothing at all while it rests");

        // the first input brings it back with the next packet, on the same clock
        input.set(next - 1);
        next = s.pump(next);
        assertEquals(2, rec.setups());
        assertEquals(sent + 6, rec.sent.size(), "stop, setup, three primed packets and this one");
        assertEquals(0, (next - t0) % f.periodNanos());
        while (next < t0 + 34 * minute) next = s.pump(next);
        assertEquals(2, rec.setups(), "no resting before five minutes");
        while (next < t0 + 40 * minute) next = s.pump(next);

        // so does an effect, which is in the first packet after the setup, its cooldown long over
        sent = rec.sent.size();
        float[] clip = new float[31];
        java.util.Arrays.fill(clip, 0.5f);
        assertTrue(m.startPanned(clip, 0, "hit", GripMixer.Tier.NORMAL, 1000, false));
        s.pump(next);
        assertReport(rec.sent.get(sent + 1), 0x86, 0x02, 0x02, 0x09);
        assertFalse(java.util.Arrays.equals(GripStream.silencePacket(f).body(), rec.sent.get(sent + 2).body()));
    }

    // ---- the clock, for real ------------------------------------------------------------

    @Test
    void realThreadKeepsTime() throws Exception {
        GripStream.Format f = GripStream.Format.ULAW_4K;
        Recorder rec = new Recorder();
        AtomicBoolean ranOnOtherThread = new AtomicBoolean();
        Thread me = Thread.currentThread();
        GripStream s = new GripStream(f, new GripMixer(4000), new GripOutput(f), r -> {
            if (Thread.currentThread() != me) ranOnOtherThread.set(true);
            return rec.send(r);
        }, null);
        long t0 = System.nanoTime();
        s.start();
        assertTrue(s.running());
        Thread.sleep(800);
        s.close();
        long t1 = System.nanoTime();
        assertFalse(s.running());
        assertTrue(ranOnOtherThread.get());
        OutputReport last = rec.sent.get(rec.sent.size() - 1);
        assertEquals(0x86, last.id(), "a clean stop: 86 01 02 00 last");
        assertEquals(0x01, last.body()[0]);

        // timestamps of the audio packets after priming, against the ideal grid
        List<Long> at = new ArrayList<>();
        synchronized (rec.sent) {
            for (int i = 0; i < rec.sent.size(); i++) if (rec.sent.get(i).id() == 0x88) at.add(rec.times.get(i));
        }
        List<Long> steady = at.subList(GripStream.PRIME_PACKETS, at.size());
        long first = steady.get(0);
        double expected = (t1 - t0) / (double) f.periodNanos();
        assertTrue(Math.abs(steady.size() - expected) < 8, steady.size() + " packets, expected about " + expected);
        long worst = 0;
        for (int i = 0; i < steady.size(); i++) {
            long late = steady.get(i) - (first + f.dueNanos(i));
            assertTrue(late > -1_000_000, "packet " + i + " early by " + -late + " ns");
            worst = Math.max(worst, late);
        }
        // the last packet is on time: lateness doesn't pile up
        long lastLate = steady.get(steady.size() - 1) - (first + f.dueNanos(steady.size() - 1));
        assertTrue(lastLate < 20_000_000, "last packet late by " + lastLate + " ns (worst " + worst + ")");
    }

    @Test
    void waitsExactlyOnlyWhileSomethingPlays() throws Exception {
        GripStream.Format f = GripStream.Format.ULAW_4K;
        GripMixer m = new GripMixer(4000);
        List<Boolean> waits = Collections.synchronizedList(new ArrayList<>());
        GripStream s = new GripStream(f, m, new GripOutput(f), r -> true, null, new GripStream.Clock() {
            @Override
            public long nanoTime() {
                return waits.size() * f.periodNanos();
            }

            @Override
            public void parkUntil(long deadline, boolean exact) {
                if (waits.size() == 2) m.startPanned(new float[62], 0, "hit", GripMixer.Tier.NORMAL, 0, false);
                if (waits.size() < 7) waits.add(exact);
                else java.util.concurrent.locks.LockSupport.park();
            }
        });
        s.start();
        for (int i = 0; i < 300 && waits.size() < 7; i++) Thread.sleep(10);
        s.close();
        // the clip starts during the third wait and lasts two packets
        assertEquals(List.of(false, false, false, true, true, false, false), waits);
    }

    private static void assertReport(OutputReport r, int id, int... body) {
        assertEquals(id, r.id());
        assertFalse(r.feature());
        byte[] want = new byte[body.length];
        for (int i = 0; i < body.length; i++) want[i] = (byte) body[i];
        assertArrayEquals(want, r.body());
    }
}
