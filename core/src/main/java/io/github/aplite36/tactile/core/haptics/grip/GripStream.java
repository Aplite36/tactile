package io.github.aplite36.tactile.core.haptics.grip;

import io.github.aplite36.tactile.core.device.ConnectionType;
import io.github.aplite36.tactile.core.device.OutputReport;

import java.util.Arrays;
import java.util.concurrent.locks.LockSupport;
import java.util.function.LongSupplier;

/**
 * Streams grip audio to the controller: the {@code 0x86} setup, then one {@code 0x88} packet
 * on a steady clock, from a thread that does nothing else. Each packet is pulled from the
 * mixer and run through the live stage; when nothing plays it's plain silence.
 *
 * <p>The clock: packet k is due at start + k x period, worked out from the start time, never
 * by adding up sleeps, so it can't drift. A packet sent late is followed at once by the ones
 * that are due, so a late wake-up is caught up; after a stall of more than {@link #MAX_CATCH_UP}
 * packets (a GC pause, the computer sleeping) the missed ones are skipped instead of flooding
 * the controller, which only buffers about 10. It is not trimmed from the controller's feedback.
 *
 * <p>The setup is sent at start, again after any failed write (the controller went away), and
 * again when the controller is heard from after being quiet for more than 1.5 s. Each setup is
 * followed by {@link #PRIME_PACKETS} packets at once, so the controller has a little in hand.
 *
 * <p>With {@link #restWhenIdle}, a controller left alone for {@link #REST_NANOS} with nothing playing
 * gets the stop report and no more packets, so silence doesn't keep it awake. The first input or
 * effect sends the setup again, on the same clock, so nothing starts later for it.
 *
 * <p>Bluetooth can't carry the stream: {@link Format#forConnection} returns null for it, and
 * no stream should be started.
 */
public final class GripStream implements AutoCloseable {
    /** Report IDs. */
    public static final int SETUP_REPORT = 0x86;
    public static final int AUDIO_REPORT = 0x88;
    /** Packets sent at once after each setup. */
    public static final int PRIME_PACKETS = 3;
    /** Behind by more than this many packets, the missed ones are skipped. */
    public static final int MAX_CATCH_UP = 8;
    /** The controller silent this long means it may have dropped the stream setup. */
    public static final long QUIET_NANOS = 1_500_000_000L;

    /** No input and nothing played for this long rests the stream. */
    public static final long REST_NANOS = 5 * 60 * 1_000_000_000L;

    /** The grip sample formats. */
    public enum Format {
        /** u-law, 4 kHz, 31 samples a side every 7.75 ms. For the puck. */
        ULAW_4K(9, 4000, 31, true),
        /** 16-bit, 4 kHz, 15 samples a side every 3.75 ms. */
        PCM16_4K(1, 4000, 15, false),
        /** 16-bit, 8 kHz, 15 samples a side every 1.875 ms. USB cable only. */
        PCM16_8K(0, 8000, 15, false);

        /** The {@code <param>} byte of {@code 86 02 02 <param>}. */
        public final int param;
        public final int rate;
        public final int samplesPerPacket;
        public final boolean ulaw;

        Format(int param, int rate, int samplesPerPacket, boolean ulaw) {
            this.param = param;
            this.rate = rate;
            this.samplesPerPacket = samplesPerPacket;
            this.ulaw = ulaw;
        }

        /** Time between packets. Exact: 7 750 000, 3 750 000 or 1 875 000 ns. */
        public long periodNanos() {
            return samplesPerPacket * 1_000_000_000L / rate;
        }

        /** When packet {@code k} is due, counted from the first. Exact, so it never drifts. */
        long dueNanos(long k) {
            long whole = samplesPerPacket * 1_000_000_000L;
            return (k / rate) * whole + (k % rate) * whole / rate;
        }

        /** Puck: u-law 4 kHz (it carries about 250 packets/s). USB cable: 16-bit 8 kHz. Bluetooth: null. */
        public static Format forConnection(ConnectionType type) {
            if (type == null) return null;
            return switch (type) {
                case PUCK -> ULAW_4K;
                case USB -> PCM16_8K;
                case BLUETOOTH -> null;
            };
        }
    }

    /** Writes a report to the controller now, on the calling thread. False if it failed. */
    public interface Sink {
        boolean send(OutputReport report);
    }

    /** Time and waiting, replaced in tests. */
    interface Clock {
        long nanoTime();

        /** Waits until {@code deadline} or an interrupt. {@code exact} costs processor time: for when something plays. */
        void parkUntil(long deadline, boolean exact);
    }

    static final Clock SYSTEM_CLOCK = new Clock() {
        private static final long SPIN_NANOS = 100_000;

        @Override
        public long nanoTime() {
            return System.nanoTime();
        }

        @Override
        public void parkUntil(long deadline, boolean exact) {
            long spin = exact ? SPIN_NANOS : 0, left;
            while ((left = deadline - System.nanoTime()) > spin && !Thread.currentThread().isInterrupted()) {
                LockSupport.parkNanos(left - spin);
            }
            while (exact && System.nanoTime() - deadline < 0 && !Thread.currentThread().isInterrupted()) Thread.onSpinWait();
        }
    };

    // ---- packet builders ---------------------------------------------------------------

    /** {@code 86 01 02 00}: stop the grip stream. */
    public static OutputReport stopReport() {
        return new OutputReport(SETUP_REPORT, new byte[] {0x01, 0x02, 0x00}, false);
    }

    /** {@code 86 02 02 <param>}: start the grip stream in a format. */
    public static OutputReport setupReport(Format format) {
        return new OutputReport(SETUP_REPORT, new byte[] {0x02, 0x02, (byte) format.param}, false);
    }

    /** {@code 88 1f} + 31 left + 31 right u-law bytes. */
    public static OutputReport ulawPacket(byte[] left, byte[] right) {
        int n = Format.ULAW_4K.samplesPerPacket;
        byte[] body = new byte[1 + 2 * n];
        body[0] = 0x1f;
        System.arraycopy(left, 0, body, 1, n);
        System.arraycopy(right, 0, body, 1 + n, n);
        return new OutputReport(AUDIO_REPORT, body, false);
    }

    /** {@code 88 1e} + 15 left int16 LE + 1 pad byte + 15 right int16 LE + 1 pad byte. */
    public static OutputReport pcm16Packet(short[] left, short[] right) {
        int n = Format.PCM16_4K.samplesPerPacket;
        byte[] body = new byte[1 + 2 * (2 * n + 1)];
        body[0] = 0x1e;
        int o = 1;
        for (int i = 0; i < n; i++) {
            body[o++] = (byte) left[i];
            body[o++] = (byte) (left[i] >> 8);
        }
        o++;
        for (int i = 0; i < n; i++) {
            body[o++] = (byte) right[i];
            body[o++] = (byte) (right[i] >> 8);
        }
        return new OutputReport(AUDIO_REPORT, body, false);
    }

    /** A silent packet: u-law {@code ff}, 16-bit {@code 00}. */
    public static OutputReport silencePacket(Format format) {
        int n = format.samplesPerPacket;
        if (format.ulaw) {
            byte[] s = new byte[n];
            Arrays.fill(s, MuLawEncoder.SILENCE);
            return ulawPacket(s, s);
        }
        short[] z = new short[n];
        return pcm16Packet(z, z);
    }

    // ---- the stream ---------------------------------------------------------------------

    private final Format format;
    private final GripMixer mixer;
    private final GripOutput output;
    private final Sink sink;
    private final LongSupplier lastHeardNanos;
    private LongSupplier lastInputNanos;
    private final Clock clock;
    private final float[] left, right;

    private Thread thread;
    private volatile boolean running;

    // owned by the stream thread (or the test calling pump)
    private boolean begun;
    private long startNs;
    private long k;
    private boolean needSetup = true;
    private boolean quiet;
    /** Whether the last packet had anything in it. */
    private boolean playing;
    private long lastPlayedNs;
    private boolean resting;

    private volatile long packets, failures, setups, skipped;

    /**
     * @param lastHeardNanos when the controller last sent anything, on {@link System#nanoTime}'s
     *                       clock (0 if never), for the quiet rule; null to skip that rule
     */
    public GripStream(Format format, GripMixer mixer, GripOutput output, Sink sink, LongSupplier lastHeardNanos) {
        this(format, mixer, output, sink, lastHeardNanos, SYSTEM_CLOCK);
    }

    GripStream(Format format, GripMixer mixer, GripOutput output, Sink sink, LongSupplier lastHeardNanos,
               Clock clock) {
        if (format == null) throw new IllegalArgumentException("no stream format (Bluetooth can't carry the stream)");
        if (output.format() != format) throw new IllegalArgumentException("output is for " + output.format());
        if (mixer.rate() != format.rate) throw new IllegalArgumentException("mixer runs at " + mixer.rate() + " Hz");
        this.format = format;
        this.mixer = mixer;
        this.output = output;
        this.sink = sink;
        this.lastHeardNanos = lastHeardNanos;
        this.clock = clock;
        left = new float[format.samplesPerPacket];
        right = new float[format.samplesPerPacket];
    }

    public Format format() {
        return format;
    }

    /**
     * Lets the stream rest while the controller lies unused. Call before {@link #start}.
     *
     * @param lastInputNanos when the controller was last used, on {@link System#nanoTime}'s clock (0 if unknown)
     */
    public void restWhenIdle(LongSupplier lastInputNanos) {
        this.lastInputNanos = lastInputNanos;
    }

    /** Starts the sender thread. Does nothing if it's running. */
    public synchronized void start() {
        if (running) return;
        running = true;
        begun = false;
        needSetup = true;
        thread = new Thread(this::run, "Tactile grip stream");
        thread.setDaemon(true);
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    /**
     * Stops the sender thread and waits for it. Its last act is to tell the controller to stop
     * the grips, so the caller's thread never writes to the device.
     */
    @Override
    public synchronized void close() {
        if (!running) return;
        running = false;
        Thread t = thread;
        thread = null;
        t.interrupt();
        try {
            t.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public boolean running() {
        return running;
    }

    /** Writes that failed. */
    public long failedWrites() {
        return failures;
    }

    /** Packets skipped after a stall. */
    public long packetsSkipped() {
        return skipped;
    }

    private void run() {
        while (running) {
            long next = pump(clock.nanoTime());
            if (!running) break;
            clock.parkUntil(next, playing);
        }
        write(stopReport());
    }

    /**
     * Sends everything due by {@code now} and returns when the next packet is due. The whole
     * clock lives here, so tests can drive it with made-up times.
     */
    long pump(long now) {
        if (!begun) {
            begun = true;
            startNs = lastPlayedNs = now;
            resting = false;
            k = 0;
        }
        checkQuiet(now);
        checkRest(now);
        long behind = (now - (startNs + format.dueNanos(k))) / format.periodNanos();
        if (behind > MAX_CATCH_UP) {
            k += behind;
            skipped += behind;
        }
        while (startNs + format.dueNanos(k) - now <= 0) {
            if (resting || needSetup && !sendSetup()) {
                k++;               // resting or no controller: let the packet go by, keep the clock
                continue;
            }
            sendPacket();
            k++;
        }
        return startNs + format.dueNanos(k);
    }

    private void checkQuiet(long now) {
        if (lastHeardNanos == null) return;
        long heard = lastHeardNanos.getAsLong();
        if (heard == 0) return;
        if (now - heard > QUIET_NANOS) {
            quiet = true;
        } else if (quiet) {
            quiet = false;
            needSetup = true;
        }
    }

    private void checkRest(long now) {
        if (lastInputNanos == null) return;
        if (playing) lastPlayedNs = now;
        long input = lastInputNanos.getAsLong();
        boolean idle = input != 0 && now - input > REST_NANOS && now - lastPlayedNs > REST_NANOS && mixer.voiceCount() == 0;
        if (idle == resting) return;
        resting = idle;
        if (idle) write(stopReport());
        else needSetup = true;
    }

    private boolean sendSetup() {
        if (!write(stopReport()) || !write(setupReport(format))) return false;
        needSetup = false;
        setups++;
        for (int i = 0; i < PRIME_PACKETS && !needSetup; i++) sendPacket();
        return true;
    }

    private void sendPacket() {
        playing = mixer.mix(left, right, format.samplesPerPacket);
        OutputReport r = playing ? output.packet(left, right) : output.silence();
        if (write(r)) packets++;
    }

    private boolean write(OutputReport r) {
        boolean ok;
        try {
            ok = sink.send(r);
        } catch (RuntimeException e) {
            ok = false;
        }
        if (!ok) {
            failures++;
            needSetup = true;
        }
        return ok;
    }
}
