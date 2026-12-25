package io.github.aplite36.tactile.core.device;

import io.github.aplite36.tactile.core.hid.HidBackend;
import io.github.aplite36.tactile.core.hid.HidConnection;
import io.github.aplite36.tactile.core.hid.HidDeviceInfo;
import io.github.aplite36.tactile.core.platform.MacInputMonitoring;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static io.github.aplite36.tactile.core.device.ControllerServiceTest.FAST;
import static io.github.aplite36.tactile.core.device.ControllerServiceTest.await;
import static org.junit.jupiter.api.Assertions.*;

/** Controllers that misbehave: cut out, send rubbish, throw, hang or come and go. */
class ControllerFaultsTest {
    /** What a device does when it's read, called on the reader thread. */
    interface Reads {
        int read(byte[] buf, int timeoutMs, int count) throws InterruptedException;
    }

    interface Sends {
        boolean send(OutputReport r);
    }

    static final class Device implements HidConnection {
        final Reads reads;
        final Sends sends;
        final AtomicInteger readCount = new AtomicInteger();
        volatile boolean closed;

        Device(Reads reads, Sends sends) {
            this.reads = reads;
            this.sends = sends;
        }

        @Override
        public int read(byte[] buf, int timeoutMs) {
            if (closed) return -1;
            try {
                return reads.read(buf, timeoutMs, readCount.incrementAndGet());
            } catch (InterruptedException e) {
                return 0;
            }
        }

        @Override
        public boolean send(OutputReport r) {
            return !closed && sends.send(r);
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    static final class Backend implements HidBackend {
        final List<HidDeviceInfo> listed = new CopyOnWriteArrayList<>();
        final List<Device> opened = new CopyOnWriteArrayList<>();
        final ConcurrentHashMap<String, Supplier<Device>> makers = new ConcurrentHashMap<>();

        Backend with(int pid, int iface, String path, Supplier<Device> maker) {
            listed.add(new HidDeviceInfo(path, ControllerService.VALVE, pid, iface, 0xFF00, 1, "fake"));
            makers.put(path, maker);
            return this;
        }

        @Override
        public List<HidDeviceInfo> enumerate(int vendorId) {
            return new ArrayList<>(listed);
        }

        @Override
        public HidConnection open(String path) {
            Device d = makers.get(path).get();
            if (d != null) opened.add(d);
            return d;
        }

        long stillOpen() {
            return opened.stream().filter(d -> !d.closed).count();
        }
    }

    static int state(byte[] buf, int seq, int buttons) throws InterruptedException {
        Thread.sleep(2);
        java.util.Arrays.fill(buf, (byte) 0);
        buf[0] = Report.ID_STATE;
        buf[1] = (byte) seq;
        buf[2] = (byte) buttons;
        return 54;
    }

    static Device good(int buttons) {
        return new Device((buf, t, n) -> state(buf, n, buttons), r -> true);
    }

    static Backend one(Supplier<Device> maker) {
        return new Backend().with(ControllerService.PID_PUCK_PROTEUS, 2, "slot2", maker);
    }

    ControllerService service;

    ControllerService start(Backend b) {
        service = new ControllerService(b, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.start();
        return service;
    }

    @AfterEach
    void stop() {
        if (service != null) service.close();
    }

    boolean connected() {
        return service.status() == ControllerService.Status.CONNECTED;
    }

    @Test
    void aMillionRandomReportsDecodeOrAreRefused() {
        Random r = new Random(20261224);
        int[] ids = {0x42, 0x43, 0x44, 0x45, 0x46, 0x47, 0x79, 0x7b, 0x40, 0x41};
        int states = 0;
        for (int i = 0; i < 1_200_000; i++) {
            // An array of exactly the reported length: reading past the end throws.
            byte[] data = new byte[r.nextInt(3) == 0 ? r.nextInt(65) : 40 + r.nextInt(25)];
            r.nextBytes(data);
            if (data.length > 0 && r.nextInt(10) != 0) data[0] = (byte) ids[r.nextInt(ids.length)];
            ControllerState s = Report.state(data, data.length);
            assertEquals(s != null, Report.isState(data, data.length));
            Report.battery(data, data.length);
            StreamFeedback f = Report.streamFeedback(data, data.length);
            if (f != null) f.describe();
            Report.wireless(data, data.length);
            if (s == null) continue;
            states++;
            for (float v : new float[]{s.leftStickX(), s.leftStickY(), s.rightStickX(), s.rightStickY()}) {
                assertTrue(v >= -1 && v <= 1);
            }
            assertTrue(s.leftTriggerValue() >= 0 && s.leftTriggerValue() <= 1);
            assertTrue(s.rightTriggerValue() >= 0 && s.rightTriggerValue() <= 1);
            for (double v : new double[]{s.leftPadXShare(), s.leftPadYShare(), s.rightPadXShare(), s.rightPadYShare()}) {
                assertTrue(v >= 0 && v <= 1);
            }
        }
        assertTrue(states > 150_000, "states " + states);
    }

    @Test
    void anOpenThatHangsHoldsNothingUp() throws Exception {
        CountDownLatch slow = new CountDownLatch(1);
        Backend hid = one(() -> {
            try {
                slow.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return good(0);
        });
        start(hid);
        Thread.sleep(50);
        assertSame(ControllerState.NEUTRAL, service.state());
        assertFalse(service.send(Commands.pulse(3, 1, 1, 1)));
        slow.countDown();
        await(this::connected, "connect once the open returns");
    }

    @Test
    void theSecondControllerTakesOverWhenTheFirstGoes() throws Exception {
        Backend hid = one(() -> good(Button.A.bit))
                .with(ControllerService.PID_PUCK_PROTEUS, 3, "slot3", () -> good(Button.B.bit));
        start(hid);
        await(() -> connected() && service.state().pressed(Button.A), "first controller");
        assertFalse(service.state().pressed(Button.B), "only one is read");
        Device first = hid.opened.get(0);
        hid.listed.remove(0);
        first.closed = true;
        await(() -> connected() && service.state().pressed(Button.B), "second controller");
        assertFalse(service.state().pressed(Button.A));
    }

    @Test
    void aSlowDeviceNeverBuildsUpAQueueOfHaptics() throws Exception {
        AtomicInteger pulses = new AtomicInteger();
        Backend hid = one(() -> new Device((buf, t, n) -> state(buf, n, 0), r -> {
            if (!r.feature()) {
                pulses.incrementAndGet();
                try {
                    Thread.sleep(20);
                } catch (InterruptedException ignored) {
                }
            }
            return true;
        }));
        start(hid);
        await(this::connected, "connect");
        int taken = 0;
        for (int i = 0; i < 5000; i++) if (service.send(Commands.pulse(3, 1, 1, 1))) taken++;
        assertTrue(taken <= 20, "queued " + taken);
    }


    @Test
    void heldInputIsReleasedWhenOnlyOtherReportsKeepComing() throws Exception {
        // The puck's own status reports, or cut-short ones, arriving faster than the read timeout.
        Backend hid = one(() -> new Device((buf, t, n) -> {
            state(buf, n, Button.A.bit);
            if (n > 20) buf[0] = 0x7b;
            return n > 40 ? 12 : 54;
        }, r -> true));
        start(hid);
        await(this::connected, "connect");
        await(() -> service.state().pressed(Button.A), "A held");
        hid.listed.clear();
        await(() -> !service.state().pressed(Button.A), "A let go once no more states come");
        // Held input goes first. The controller only counts as gone after a longer silence.
        await(() -> !connected(), "counted as gone");
    }

    @Test
    void aDeviceThatThrowsWhileBeingTriedIsClosed() throws Exception {
        for (boolean onSend : new boolean[]{false, true}) {
            Backend hid = one(() -> new Device((buf, t, n) -> {
                if (!onSend) throw new IllegalStateException("read failed");
                return 0;
            }, r -> {
                if (onSend) throw new IllegalStateException("write failed");
                return true;
            }));
            start(hid);
            await(() -> hid.opened.size() >= 4, "four tries");
            service.close();
            assertEquals(0, hid.stillOpen(), "handles left open");
        }
    }

    @Test
    void theReaderSurvivesErrorsAndBadListeners() throws Exception {
        AtomicInteger made = new AtomicInteger();
        // JNA reports a bad native call as an Error, not an exception.
        Backend hid = one(() -> made.incrementAndGet() > 1 ? good(0) : new Device((buf, t, n) -> {
            if (n > 20) throw new Error("Invalid memory access");
            return state(buf, n, Button.A.bit);
        }, r -> true));
        AtomicInteger angry = new AtomicInteger();
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.addListener(new ControllerService.Listener() {
            @Override
            public void onStatus(ControllerService.Status s, ControllerService.Connection c) {
                if (angry.incrementAndGet() <= 3) throw new IllegalStateException("listener");
            }
        });
        service.start();
        await(() -> made.get() > 1 && connected(), "reconnect");
        assertFalse(service.state().pressed(Button.A));
    }

    @Test
    void aDeviceThatConnectsAndDropsAtOnceIsNotRetriedFlatOut() throws Exception {
        Backend hid = one(() -> new Device((buf, t, n) -> n == 1 ? state(buf, n, 0) : -1, r -> true));
        AtomicInteger statuses = new AtomicInteger();
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.addListener(new ControllerService.Listener() {
            @Override
            public void onStatus(ControllerService.Status s, ControllerService.Connection c) {
                statuses.incrementAndGet();
            }
        });
        service.start();
        Thread.sleep(500);
        service.close();
        // A rescan every 20 ms allows 25 tries.
        assertTrue(hid.opened.size() >= 3 && hid.opened.size() <= 30, "tries in half a second: " + hid.opened.size());
        assertTrue(statuses.get() <= 65, "status changes: " + statuses.get());
    }

    @Test
    void keepalivesMissedDuringAStallAreNotSentAllAtOnce() throws Exception {
        CountDownLatch stall = new CountDownLatch(1);
        AtomicInteger sent = new AtomicInteger();
        Backend hid = one(() -> new Device((buf, t, n) -> state(buf, n, 0), r -> {
            if (sent.incrementAndGet() == 3) {
                try {
                    stall.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }
            }
            return true;
        }));
        start(hid);
        await(() -> sent.get() >= 3, "keepalives");
        Thread.sleep(900); // thirty keepalives' worth
        int before = sent.get();
        stall.countDown();
        Thread.sleep(100);
        assertTrue(sent.get() - before <= 6, "sent at once after the stall: " + (sent.get() - before));
    }

    @Test
    void aWriteThatHangsDoesNotStopTheNextControllerConnecting() throws Exception {
        CountDownLatch never = new CountDownLatch(1), hanging = new CountDownLatch(1);
        AtomicInteger opened = new AtomicInteger();
        HidConnection stuck = new HidConnection() {
            @Override
            public int read(byte[] buf, int timeoutMs) {
                try {
                    return hanging.getCount() == 0 ? -1 : state(buf, 1, Button.A.bit);
                } catch (InterruptedException e) {
                    return 0;
                }
            }

            @Override
            public synchronized boolean send(OutputReport r) {
                if (r.id() != 0x82) return true;
                hanging.countDown();
                try {
                    never.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return false;
            }

            @Override
            public synchronized void close() {
            }
        };
        HidBackend backend = new HidBackend() {
            @Override
            public List<HidDeviceInfo> enumerate(int vendorId) {
                return List.of(new HidDeviceInfo("slot2", ControllerService.VALVE, ControllerService.PID_PUCK_PROTEUS, 2, 0xFF00, 1, "fake"));
            }

            @Override
            public HidConnection open(String path) {
                return opened.incrementAndGet() == 1 ? stuck : good(Button.B.bit);
            }
        };
        service = new ControllerService(backend, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.start();
        await(() -> service.state().pressed(Button.A), "the first controller");
        service.send(new OutputReport(0x82, new byte[3], false));
        await(() -> service.state().pressed(Button.B), "the second controller");
        never.countDown();
    }

    @Test
    void quittingDoesNotWaitForAWriteThatHangs() throws Exception {
        CountDownLatch never = new CountDownLatch(1);
        AtomicInteger sent = new AtomicInteger();
        Object writeLock = new Object();
        class Hanging implements HidConnection {
            int n;

            @Override
            public int read(byte[] buf, int timeoutMs) {
                try {
                    return state(buf, n++, 0);
                } catch (InterruptedException e) {
                    return 0;
                }
            }

            @Override
            public boolean send(OutputReport r) {
                synchronized (writeLock) { // as the real connection does, and close waits for it
                    if (sent.incrementAndGet() < 3) return true;
                    boolean interrupted = false;
                    while (never.getCount() > 0) {
                        try {
                            never.await(); // a native write can't be interrupted
                        } catch (InterruptedException e) {
                            interrupted = true;
                        }
                    }
                    if (interrupted) Thread.currentThread().interrupt();
                    return false;
                }
            }

            @Override
            public void close() {
                synchronized (writeLock) {
                    n = -1;
                }
            }
        }
        HidBackend hid = new HidBackend() {
            @Override
            public List<HidDeviceInfo> enumerate(int vendorId) {
                return List.of(new HidDeviceInfo("ble", ControllerService.VALVE, ControllerService.PID_BLE, -1, 1, 1, ""));
            }

            @Override
            public HidConnection open(String path) {
                return new Hanging();
            }
        };
        ControllerService s = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        s.start();
        await(() -> sent.get() >= 3, "the hanging write");
        try {
            Thread quit = new Thread(s::close);
            quit.setDaemon(true);
            quit.start();
            long from = System.nanoTime();
            quit.join(4000);
            assertFalse(quit.isAlive(), "close() is stuck behind the write");
            long ms = (System.nanoTime() - from) / 1_000_000;
            assertTrue(ms < 900, "quitting took " + ms + " ms");
            assertSame(ControllerState.NEUTRAL, s.state());
        } finally {
            never.countDown();
        }
    }

    @Test
    void quittingWithNoControllerIsImmediate() throws Exception {
        ControllerService s = new ControllerService(new Backend(), () -> MacInputMonitoring.Access.GRANTED,
                new ControllerService.Timing(2500, 2000, 500, 10_000, 50));
        s.start();
        await(() -> s.status() == ControllerService.Status.NO_CONTROLLER, "the first look");
        long from = System.nanoTime();
        s.close();
        long ms = (System.nanoTime() - from) / 1_000_000;
        assertTrue(ms < 200, "quitting took " + ms + " ms");
    }

    @Test
    void theBatteryIsForgottenWithTheController() throws Exception {
        Backend hid = one(() -> new Device((buf, t, n) -> {
            int len = state(buf, n, 0);
            if (n != 5) return len;
            buf[0] = Report.ID_BATTERY;
            buf[2] = 80;
            return 14;
        }, r -> true));
        start(hid);
        await(() -> service.battery() != null, "battery");
        hid.listed.clear();
        hid.opened.get(0).closed = true;
        await(() -> !connected(), "disconnect");
        assertNull(service.battery(), "the next controller's battery isn't known yet");
    }
    /** Anything can happen at any moment, then a good controller comes back and must work. */
    @Test
    void itAlwaysComesBackAfterRandomFaults() throws Exception {
        for (long seed = 1; seed <= 12; seed++) {
            Random r = new Random(seed);
            boolean[] calm = {false};
            Backend hid = new Backend();
            for (int i = 2; i <= 3; i++) {
                hid.with(ControllerService.PID_PUCK_PROTEUS, i, "slot" + i, () -> {
                    synchronized (r) {
                        if (!calm[0] && r.nextInt(6) == 0) return null;
                    }
                    byte[] last = new byte[64];
                    return new Device((buf, t, n) -> {
                        int what, extra;
                        synchronized (r) {
                            what = calm[0] ? 99 : r.nextInt(100);
                            extra = r.nextInt(1 << 16);
                        }
                        if (what == 0) return -1;
                        if (what == 1) throw new IllegalStateException("read error");
                        if (what == 2) throw new Error("native error");
                        if (what < 8) return 0;
                        if (what < 12) {
                            new Random(extra).nextBytes(buf);
                            return extra % 65;
                        }
                        if (what == 12) {
                            buf[0] = Report.ID_WIRELESS;
                            buf[1] = (byte) (1 + extra % 2);
                            return 2;
                        }
                        if (what < 16) { // the last report again, or half of it
                            System.arraycopy(last, 0, buf, 0, 64);
                            return what == 13 ? 54 : extra % 54;
                        }
                        int len = state(buf, extra, calm[0] ? 0 : extra);
                        System.arraycopy(buf, 0, last, 0, 64);
                        return len;
                    }, o -> {
                        synchronized (r) {
                            if (calm[0]) return true;
                            int f = r.nextInt(20);
                            if (f == 0) throw new IllegalStateException("write error");
                            return f != 1;
                        }
                    });
                });
            }
            start(hid);
            for (int i = 0; i < 60; i++) {
                service.send(Commands.pulse(3, 1, 1, 1));
                service.sendNow(Commands.pulse(3, 1, 1, 1));
                Thread.sleep(5);
            }
            synchronized (r) {
                calm[0] = true;
            }
            await(() -> connected() && service.state().buttons() == 0 && service.state() != ControllerState.NEUTRAL,
                    "a working controller again, seed " + seed);
            assertTrue(hid.stillOpen() <= 1, "open handles " + hid.stillOpen() + ", seed " + seed);
            service.close();
            assertEquals(0, hid.stillOpen(), "open after closing, seed " + seed);
            assertSame(ControllerState.NEUTRAL, service.state());
        }
    }
}
