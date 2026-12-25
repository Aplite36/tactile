package io.github.aplite36.tactile.core.device;

import io.github.aplite36.tactile.core.haptics.grip.GripStream;
import io.github.aplite36.tactile.core.hid.HidBackend;
import io.github.aplite36.tactile.core.hid.HidConnection;
import io.github.aplite36.tactile.core.hid.HidDeviceInfo;
import io.github.aplite36.tactile.core.hid.HidUnavailableException;
import io.github.aplite36.tactile.core.platform.MacInputMonitoring;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Finds the controller, keeps it in full-report mode and publishes its latest state.
 *
 * <p>Three daemon threads, none of them the game's:
 * <ul>
 *   <li><b>reader</b>: discovery, reading, reconnecting. Listeners are called on it.</li>
 *   <li><b>keepalive</b>: resends the settings report every 2.5 s. If this stops, the
 *       firmware drops back to mouse-and-keyboard mode within a few seconds.</li>
 *   <li><b>output</b>: haptic reports, so a slow Bluetooth write never stalls a frame.</li>
 * </ul>
 * The grip audio stream, when one runs, writes from its own thread through {@link #sendNow}.
 * When the controller goes away, {@link #state()} returns {@link ControllerState#NEUTRAL},
 * which releases every held input.
 */
public final class ControllerService implements AutoCloseable {
    public static final int VALVE = 0x28DE;
    public static final int PID_USB = 0x1302;
    public static final int PID_BLE = 0x1303;
    public static final int PID_PUCK_PROTEUS = 0x1304;
    public static final int PID_PUCK_NEREID = 0x1305;

    public enum Status { STARTING, NO_CONTROLLER, NEEDS_PERMISSION, BLOCKED, CONNECTED, HID_UNAVAILABLE, STOPPED }

    /** Which device and interface the controller's data is coming from. */
    public record Connection(ConnectionType type, int productId, int interfaceNumber, String path) {
    }

    /** All callbacks run on the reader thread and must not block. */
    public interface Listener {
        default void onStatus(Status status, Connection connection) {
        }

        default void onState(ControllerState state) {
        }

        default void onBattery(BatteryStatus battery) {
        }

        /** Report 0x44, while the grip audio stream runs. For logging and debug readouts. */
        default void onStreamFeedback(StreamFeedback feedback) {
        }
    }

    /** Timing knobs, shortened in tests. */
    public record Timing(long keepaliveMs, long silenceMs, long probeMs, long rescanMs, int readTimeoutMs) {
        public static final Timing DEFAULT = new Timing(2500, 2000, 500, 1000, 50);

        /** No state for this long lets go of everything held, well before the controller counts as gone. */
        long staleMs() {
            return silenceMs / 8;
        }
    }

    private static final int MAX_QUEUED_HAPTICS = 8;
    /** The longest wait for a controller that may have gone, when looking for the next one and when quitting. */
    private static final long LET_GO_MS = 1000, QUIT_MS = 250;

    private final HidBackend backend;
    private final Supplier<MacInputMonitoring.Access> permission;
    private final Timing timing;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    private volatile ControllerState state = ControllerState.NEUTRAL;
    /** Buttons down when reports stopped, left out until they're up, so a gap doesn't press them twice. Triggers carry on. */
    private int heldThroughGap;
    private volatile BatteryStatus battery;
    private volatile StreamFeedback streamFeedback;
    private volatile long lastHeardNs, lastInputNs;
    private volatile Status status = Status.STARTING;
    private volatile Connection connection;
    private volatile HidConnection device;
    private volatile String lastError;
    /** Tries in a row where the system listed a controller but opened none of it. Read thread only. */
    private int refusals;
    private volatile double rateHz;
    private long rateWindowNs;
    private int rateCount;
    private volatile boolean running;

    private long lastStateNs;
    private Thread reader;
    private ScheduledExecutorService keepalive;
    private ThreadPoolExecutor output;

    public ControllerService(HidBackend backend) {
        this(backend, MacInputMonitoring::check, Timing.DEFAULT);
    }

    public ControllerService(HidBackend backend, Supplier<MacInputMonitoring.Access> permission, Timing timing) {
        this.backend = backend;
        this.permission = permission;
        this.timing = timing;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        reader = new Thread(this::readLoop, "Tactile controller reader");
        reader.setDaemon(true);
        reader.start();
        keepalive = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "Tactile controller keepalive"));
        // Not at a fixed rate: after a stalled write or the computer sleeping, that would send every
        // one it missed at once.
        keepalive.scheduleWithFixedDelay(this::sendKeepalive, timing.keepaliveMs(), timing.keepaliveMs(),
                TimeUnit.MILLISECONDS);
        output = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(),
                r -> daemon(r, "Tactile controller output"));
    }

    @Override
    public synchronized void close() {
        if (keepalive == null) return;
        running = false;
        keepalive.shutdownNow();
        output.shutdownNow();
        reader.interrupt(); // it may be waiting to look for a controller again
        try {
            reader.join(QUIT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        disconnect(Status.STOPPED, QUIT_MS);
    }

    public void addListener(Listener l) {
        listeners.add(l);
    }

    /** The latest state, or {@link ControllerState#NEUTRAL} when nothing is connected. */
    public ControllerState state() {
        return state;
    }

    public Status status() {
        return status;
    }

    /** Null when not connected. */
    public Connection connection() {
        return connection;
    }

    /** Null until the controller reports its battery. */
    public BatteryStatus battery() {
        return battery;
    }

    /** The last grip stream feedback (report 0x44), or null if none has come. */
    public StreamFeedback streamFeedback() {
        return streamFeedback;
    }

    /**
     * When the controller last sent any report, on {@link System#nanoTime}'s clock, or 0 if it
     * hasn't since connecting. The grip stream uses it to resend its setup after a quiet spell.
     */
    public long lastHeardNanos() {
        return lastHeardNs;
    }

    /**
     * When the controller was last in someone's hands, on {@link System#nanoTime}'s clock, or 0 when
     * not connected: anything pressed, touched, gripped or pushed, for as long as it is.
     */
    public long lastInputNanos() {
        return lastInputNs;
    }

    /** Measured state reports per second, or 0 when not connected. */
    public double rateHz() {
        return rateHz;
    }

    /** The last connection problem worth showing to the user, or null. */
    public String lastError() {
        return lastError;
    }

    /**
     * Queues a haptic report. Returns at once. Dropped when nothing is connected or the
     * queue is backed up, because a late haptic is worse than none.
     */
    public boolean send(OutputReport report) {
        HidConnection d = device;
        ThreadPoolExecutor out = output;
        if (d == null || out == null || out.getQueue().size() >= MAX_QUEUED_HAPTICS) return false;
        try {
            out.execute(() -> sendNow(report));
            return true;
        } catch (RuntimeException rejected) {
            return false;
        }
    }

    /**
     * Writes a report now, on the calling thread, skipping the output queue. For the grip audio
     * stream only, whose own thread keeps a steady clock and must not wait behind the queue.
     * Anything else should use {@link #send}, so a slow write never stalls the caller.
     *
     * <p>Safe alongside the reader: hidapi allows one thread to read a device while another
     * writes it, and this service already relies on that (keepalive and output threads write
     * while the reader reads). Writes from different threads are serialised by the connection,
     * so a stream packet can wait behind one queued haptic or keepalive report, never overlap it.
     *
     * @return false when nothing is connected or the write failed
     */
    public boolean sendNow(OutputReport report) {
        HidConnection d = device;
        if (d == null) return false;
        try {
            return d.send(report);
        } catch (RuntimeException | Error e) {
            return false;
        }
    }

    // ---- reader thread ------------------------------------------------------------------

    private void readLoop() {
        byte[] buf = new byte[64];
        long triedNs = System.nanoTime() - timing.rescanMs() * 1_000_000L;
        while (running) {
            try {
                HidConnection d = device;
                if (d == null) {
                    // A controller that connects and drops straight away mustn't be retried flat out.
                    long early = timing.rescanMs() - (System.nanoTime() - triedNs) / 1_000_000L;
                    if (early > 0) {
                        sleep(early);
                        continue;
                    }
                    triedNs = System.nanoTime();
                    if (!connect(buf)) sleep(timing.rescanMs());
                    continue;
                }
                int n = d.read(buf, timing.readTimeoutMs());
                long now = System.nanoTime();
                if (n < 0) {
                    lastError = "The controller stopped responding.";
                    disconnect(Status.NO_CONTROLLER);
                    continue;
                }
                if (n > 0) {
                    lastHeardNs = now;
                    handle(buf, n, now);
                }
                if (device == d && now - lastStateNs > timing.staleMs() * 1_000_000L) letGo();
                // Other reports can keep coming when states don't, and the last state would stay held.
                if (device == d && now - lastStateNs > timing.silenceMs() * 1_000_000L) disconnect(Status.NO_CONTROLLER);
            } catch (HidUnavailableException e) {
                lastError = e.getMessage();
                setStatus(Status.HID_UNAVAILABLE);
                running = false;
            } catch (RuntimeException | Error e) {
                // JNA reports a bad native call as an Error. Whatever it was, this thread has to live:
                // without it the last state stays held and nothing reconnects.
                lastError = String.valueOf(e);
                disconnect(Status.NO_CONTROLLER);
                sleep(timing.rescanMs());
            }
        }
    }

    private void handle(byte[] buf, int n, long now) {
        ControllerState s = Report.state(buf, n);
        if (s != null) {
            // Count reports over whole seconds: timing single gaps swings wildly when the OS
            // hands over reports in bunches.
            if (rateWindowNs == 0) rateWindowNs = now;
            rateCount++;
            long span = now - rateWindowNs;
            if (span >= 1_000_000_000L) {
                double measured = rateCount * 1e9 / span;
                rateHz = rateHz == 0 ? measured : rateHz * 0.6 + measured * 0.4;
                rateCount = 0;
                rateWindowNs = now;
            }
            heldThroughGap &= s.buttons();
            ControllerState seen = heldThroughGap == 0 ? s : s.without(heldThroughGap);
            lastStateNs = now;
            if (s.inUse()) lastInputNs = now;
            state = seen;
            tell(l -> l.onState(seen));
            return;
        }
        BatteryStatus b = Report.battery(buf, n);
        if (b != null) {
            battery = b;
            tell(l -> l.onBattery(b));
            return;
        }
        StreamFeedback f = Report.streamFeedback(buf, n);
        if (f != null) {
            streamFeedback = f;
            tell(l -> l.onStreamFeedback(f));
            return;
        }
        if (Report.wireless(buf, n) == Report.Wireless.DISCONNECTED) {
            // The puck stays plugged in but the controller went away (turned off, out of range).
            disconnect(Status.NO_CONTROLLER);
        }
    }

    private void letGo() {
        if (state == ControllerState.NEUTRAL) return;
        for (Button b : Button.values()) if (!b.isSensor() && state.pressed(b)) heldThroughGap |= b.bit;
        state = ControllerState.NEUTRAL;
        tell(l -> l.onState(ControllerState.NEUTRAL));
    }

    /** Tries each candidate interface in turn; keeps the first that sends controller state. */
    private boolean connect(byte[] buf) throws HidUnavailableException {
        List<HidDeviceInfo> found = candidates(backend.enumerate(VALVE));
        boolean openFailed = false, opened = false;
        for (HidDeviceInfo info : found) {
            if (!running) return false;
            HidConnection h = backend.open(info.path());
            if (h == null) {
                openFailed = true;
                continue;
            }
            opened = true;
            int n = 0;
            try {
                h.send(Commands.fullReports());
                long deadline = System.nanoTime() + timing.probeMs() * 1_000_000L;
                while (running && n >= 0 && !Report.isState(buf, n) && System.nanoTime() < deadline) {
                    n = h.read(buf, timing.readTimeoutMs());
                }
            } catch (RuntimeException | Error e) {
                // This one is broken, but the next may be fine.
                lastError = String.valueOf(e);
                n = -1;
            }
            if (!Report.isState(buf, n)) {
                h.close();
                continue;
            }
            device = h;
            connection = new Connection(typeOf(info.productId()), info.productId(),
                    info.interfaceNumber(), info.path());
            lastError = null;
            rateHz = 0;
            rateWindowNs = 0;
            rateCount = 0;
            long now = System.nanoTime();
            lastStateNs = now;
            lastHeardNs = now;
            lastInputNs = now;
            handle(buf, n, now);
            setStatus(Status.CONNECTED);
            return true;
        }
        MacInputMonitoring.Access access = permission.get();
        boolean blocked = access == MacInputMonitoring.Access.DENIED || access == MacInputMonitoring.Access.NOT_ASKED;
        // Twice in a row, because a controller that was just plugged in can take a moment to open.
        refusals = openFailed && !opened ? refusals + 1 : 0;
        setStatus(openFailed && blocked ? Status.NEEDS_PERMISSION
                : refusals > 1 ? Status.BLOCKED : Status.NO_CONTROLLER);
        return false;
    }

    /** Puck slots first (faster link), then a cable, then Bluetooth. One entry per path. */
    static List<HidDeviceInfo> candidates(List<HidDeviceInfo> all) {
        List<HidDeviceInfo> puck = new ArrayList<>(), usb = new ArrayList<>(), ble = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (HidDeviceInfo d : all) {
            if (d.vendorId() != VALVE || !seen.add(d.path())) continue;
            int pid = d.productId();
            if ((pid == PID_PUCK_PROTEUS || pid == PID_PUCK_NEREID)
                    && d.interfaceNumber() >= 2 && d.interfaceNumber() <= 5) puck.add(d);
            else if (pid == PID_USB) usb.add(d);
            else if (pid == PID_BLE) ble.add(d);
            else seen.remove(d.path());
        }
        List<HidDeviceInfo> out = new ArrayList<>(puck);
        out.addAll(usb);
        out.addAll(ble);
        return out;
    }

    static ConnectionType typeOf(int pid) {
        return switch (pid) {
            case PID_BLE -> ConnectionType.BLUETOOTH;
            case PID_USB -> ConnectionType.USB;
            default -> ConnectionType.PUCK;
        };
    }

    private void disconnect(Status next) {
        disconnect(next, LET_GO_MS);
    }

    private void disconnect(Status next, long waitMs) {
        HidConnection d = device;
        Connection c = connection;
        device = null;
        connection = null;
        battery = null;
        streamFeedback = null;
        lastHeardNs = 0;
        lastInputNs = 0;
        rateHz = 0;
        rateWindowNs = 0;
        rateCount = 0;
        state = ControllerState.NEUTRAL;
        if (d != null) tell(l -> l.onState(ControllerState.NEUTRAL));
        setStatus(next);
        if (d != null) closeSoon(d, c, waitMs);
    }

    /**
     * Stops the haptics, then closes. Both wait for a write in progress, and one can hang on a
     * controller that has gone. Neither quitting nor finding the next controller may hang with it,
     * so this waits {@code waitMs} at most.
     */
    private void closeSoon(HidConnection d, Connection c, long waitMs) {
        Thread t = daemon(() -> {
            try {
                if (c != null && GripStream.Format.forConnection(c.type()) != null) d.send(GripStream.stopReport());
                for (int side : Commands.HAPTIC_SIDES) d.send(Commands.hapticsOff(side));
            } catch (RuntimeException | Error e) {
                lastError = String.valueOf(e);
            }
            try {
                d.close();
            } catch (RuntimeException | Error e) {
                lastError = String.valueOf(e);
            }
        }, "Tactile controller close");
        t.start();
        try {
            t.join(waitMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void setStatus(Status s) {
        Connection c = connection;
        if (status == s && s != Status.CONNECTED) return;
        status = s;
        tell(l -> l.onStatus(s, c));
    }

    /** A listener that throws mustn't cost the player their controller, or the others their news. */
    private void tell(Consumer<Listener> news) {
        for (Listener l : listeners) {
            try {
                news.accept(l);
            } catch (RuntimeException e) {
                lastError = String.valueOf(e);
            }
        }
    }

    // ---- keepalive thread ---------------------------------------------------------------

    private void sendKeepalive() {
        HidConnection d = device;
        if (d != null) {
            try {
                d.send(Commands.fullReports());
            } catch (RuntimeException | Error ignored) {
                // Thrown on, it would end the keepalives for good. The reader notices a dead device on its next read.
            }
        }
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }
}
