package io.github.aplite36.tactile.core.device;

import io.github.aplite36.tactile.core.hid.HidBackend;
import io.github.aplite36.tactile.core.hid.HidConnection;
import io.github.aplite36.tactile.core.hid.HidDeviceInfo;
import io.github.aplite36.tactile.core.hid.HidUnavailableException;
import io.github.aplite36.tactile.core.platform.MacInputMonitoring;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class ControllerServiceTest {
    static final ControllerService.Timing FAST = new ControllerService.Timing(30, 200, 100, 20, 5);

    /** A fake device that emits a state report every few ms while "on". */
    static final class FakeDevice implements HidConnection {
        final boolean sendsState;
        final List<OutputReport> sent = new CopyOnWriteArrayList<>();
        volatile boolean gone, closed, silent;
        volatile int buttons;
        volatile byte[] pending;
        int seq;

        FakeDevice(boolean sendsState) {
            this.sendsState = sendsState;
        }

        @Override
        public int read(byte[] buf, int timeoutMs) {
            if (gone || closed) return -1;
            byte[] p = pending;
            if (p != null) {
                pending = null;
                System.arraycopy(p, 0, buf, 0, p.length);
                return p.length;
            }
            try {
                Thread.sleep(2);
            } catch (InterruptedException e) {
                return 0;
            }
            if (!sendsState || silent) return 0;
            java.util.Arrays.fill(buf, (byte) 0);
            buf[0] = (byte) Report.ID_STATE;
            buf[1] = (byte) seq++;
            int b = buttons;
            buf[2] = (byte) b;
            buf[3] = (byte) (b >> 8);
            return 54;
        }

        @Override
        public boolean send(OutputReport r) {
            if (gone || closed) return false;
            sent.add(r);
            return true;
        }

        @Override
        public void close() {
            closed = true;
        }

        long keepalives() {
            return sent.stream().filter(OutputReport::feature).count();
        }
    }

    static final class FakeBackend implements HidBackend {
        final List<HidDeviceInfo> listed = new CopyOnWriteArrayList<>();
        final Map<String, java.util.function.Supplier<FakeDevice>> factories = new ConcurrentHashMap<>();
        final Map<String, FakeDevice> opened = new ConcurrentHashMap<>();

        void add(int pid, int iface, String path, java.util.function.Supplier<FakeDevice> factory) {
            listed.add(new HidDeviceInfo(path, ControllerService.VALVE, pid, iface, 0xFF00, 1, "fake"));
            factories.put(path, factory);
        }

        @Override
        public List<HidDeviceInfo> enumerate(int vendorId) {
            return new ArrayList<>(listed);
        }

        @Override
        public HidConnection open(String path) {
            var f = factories.get(path);
            if (f == null) return null;
            FakeDevice d = f.get();
            if (d == null) return null;
            opened.put(path, d);
            return d;
        }
    }

    ControllerService service;

    @AfterEach
    void stop() {
        if (service != null) service.close();
    }

    static void await(BooleanSupplier c, String what) throws InterruptedException {
        long end = System.currentTimeMillis() + 3000;
        while (!c.getAsBoolean()) {
            if (System.currentTimeMillis() > end) fail("timed out waiting for " + what);
            Thread.sleep(5);
        }
    }

    @Test
    void findsTheLivePuckSlotAndSkipsEmptyOnes() throws Exception {
        FakeBackend hid = new FakeBackend();
        hid.add(ControllerService.PID_PUCK_PROTEUS, 6, "mgmt", () -> new FakeDevice(false));
        hid.add(ControllerService.PID_PUCK_PROTEUS, 2, "slot2", () -> new FakeDevice(false));
        hid.add(ControllerService.PID_PUCK_PROTEUS, 3, "slot3", () -> new FakeDevice(true));
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.start();
        await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
        assertEquals(ConnectionType.PUCK, service.connection().type());
        assertEquals(3, service.connection().interfaceNumber());
        assertFalse(hid.opened.containsKey("mgmt"), "management interface must not be used");
        assertTrue(hid.opened.get("slot2").closed, "empty slot closed again");
        await(() -> service.rateHz() > 0, "rate");
    }

    @Test
    void sendNowWritesOnTheCallersThreadAndStreamFeedbackIsDecoded() throws Exception {
        FakeBackend hid = new FakeBackend();
        hid.add(ControllerService.PID_USB, 0, "usb", () -> new FakeDevice(true));
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        OutputReport packet = new OutputReport(0x86, new byte[] {1, 2, 0}, false);
        assertFalse(service.sendNow(packet), "nothing connected yet");
        List<StreamFeedback> heard = new CopyOnWriteArrayList<>();
        service.addListener(new ControllerService.Listener() {
            @Override
            public void onStreamFeedback(StreamFeedback f) {
                heard.add(f);
            }
        });
        service.start();
        await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
        FakeDevice d = hid.opened.get("usb");
        assertTrue(service.sendNow(packet));
        assertTrue(d.sent.contains(packet));
        long before = service.lastHeardNanos();
        assertTrue(before > 0);
        d.pending = new byte[] {0x44, 0x00, 0x24, 0x00};
        await(() -> !heard.isEmpty(), "stream feedback");
        StreamFeedback f = heard.get(0);
        assertTrue(f.needsMore() && f.configAccepted() && !f.overrun() && !f.stopped() && !f.hasEnough());
        assertEquals("needs more, config accepted", f.describe());
        assertEquals(f, service.streamFeedback());
        assertTrue(service.lastHeardNanos() >= before);
        assertNull(Report.streamFeedback(new byte[] {0x43, 0, 1}, 3));
        assertEquals("overrun, stopped, has enough, other 0x40", new StreamFeedback(0x4b).describe());
        hid.listed.clear();
        d.gone = true;
        await(() -> service.status() == ControllerService.Status.NO_CONTROLLER, "disconnect");
        assertFalse(service.sendNow(packet));
        assertEquals(0, service.lastHeardNanos());
    }

    @Test
    void prefersPuckOverBluetooth() {
        List<HidDeviceInfo> all = List.of(
                new HidDeviceInfo("ble", ControllerService.VALVE, ControllerService.PID_BLE, -1, 1, 2, ""),
                new HidDeviceInfo("ble", ControllerService.VALVE, ControllerService.PID_BLE, -1, 0xFF00, 1, ""),
                new HidDeviceInfo("p2", ControllerService.VALVE, ControllerService.PID_PUCK_NEREID, 2, 0xFF00, 1, ""),
                new HidDeviceInfo("other", 0x1234, ControllerService.PID_BLE, -1, 1, 2, ""));
        List<HidDeviceInfo> c = ControllerService.candidates(all);
        assertEquals(List.of("p2", "ble"), c.stream().map(HidDeviceInfo::path).toList());
    }

    @Test
    void keepaliveRunsOnItsOwnThread() throws Exception {
        FakeBackend hid = new FakeBackend();
        hid.add(ControllerService.PID_BLE, -1, "ble", () -> new FakeDevice(true));
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.start();
        await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
        FakeDevice d = hid.opened.get("ble");
        assertEquals(ConnectionType.BLUETOOTH, service.connection().type());
        await(() -> d.keepalives() >= 4, "keepalives");
        assertEquals(Commands.fullReports().id(), d.sent.get(0).id());
    }

    @Test
    void stateUpdatesAndNeutralOnDisconnectThenReconnects() throws Exception {
        FakeBackend hid = new FakeBackend();
        AtomicReference<FakeDevice> current = new AtomicReference<>();
        hid.add(ControllerService.PID_BLE, -1, "ble", () -> {
            FakeDevice d = new FakeDevice(true);
            current.set(d);
            return d;
        });
        List<ControllerService.Status> statuses = new CopyOnWriteArrayList<>();
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.addListener(new ControllerService.Listener() {
            @Override
            public void onStatus(ControllerService.Status s, ControllerService.Connection c) {
                statuses.add(s);
            }
        });
        service.start();
        await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
        current.get().buttons = Button.A.bit;
        await(() -> service.state().pressed(Button.A), "A pressed");

        FakeDevice first = current.get();
        first.gone = true;
        await(() -> !service.state().pressed(Button.A), "release on disconnect");
        await(() -> current.get() != first && service.status() == ControllerService.Status.CONNECTED, "reconnect");
        assertTrue(statuses.contains(ControllerService.Status.NO_CONTROLLER));
        assertTrue(first.closed);
    }

    @Test
    void silenceCountsAsDisconnect() throws Exception {
        FakeBackend hid = new FakeBackend();
        AtomicReference<FakeDevice> current = new AtomicReference<>();
        hid.add(ControllerService.PID_BLE, -1, "ble", () -> {
            FakeDevice d = new FakeDevice(true);
            current.set(d);
            return d;
        });
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.start();
        await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
        FakeDevice first = current.get();
        first.silent = true;
        await(() -> first.closed, "silent device dropped");
    }

    @Test
    void puckWirelessDisconnectDropsTheSlot() throws Exception {
        FakeBackend hid = new FakeBackend();
        AtomicReference<FakeDevice> current = new AtomicReference<>();
        hid.add(ControllerService.PID_PUCK_PROTEUS, 2, "slot2", () -> {
            FakeDevice d = new FakeDevice(true);
            current.set(d);
            return d;
        });
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.start();
        await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
        FakeDevice first = current.get();
        first.pending = new byte[]{(byte) Report.ID_WIRELESS, 1};
        await(() -> first.closed, "slot dropped on wireless disconnect");
    }

    @Test
    void reportsMissingPermission() throws Exception {
        FakeBackend hid = new FakeBackend();
        hid.add(ControllerService.PID_BLE, -1, "ble", () -> null); // OS refuses to open it
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.DENIED, FAST);
        service.start();
        await(() -> service.status() == ControllerService.Status.NEEDS_PERMISSION, "permission status");
    }

    @Test
    void saysSoWhenTheSystemWontOpenTheController() throws Exception {
        FakeBackend hid = new FakeBackend();
        hid.add(ControllerService.PID_USB, 0, "hidraw3", () -> null); // Linux without a udev rule
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.NOT_APPLICABLE, FAST);
        service.start();
        await(() -> service.status() == ControllerService.Status.BLOCKED, "blocked status");
    }

    @Test
    void noControllerWhenNothingListed() throws Exception {
        service = new ControllerService(new FakeBackend(), () -> MacInputMonitoring.Access.NOT_APPLICABLE, FAST);
        service.start();
        await(() -> service.status() == ControllerService.Status.NO_CONTROLLER, "no controller");
        assertSame(ControllerState.NEUTRAL, service.state());
        assertFalse(service.send(Commands.pulse(3, 1, 1, 1)));
    }

    @Test
    void hapticsGoOutOnTheOutputThread() throws Exception {
        FakeBackend hid = new FakeBackend();
        hid.add(ControllerService.PID_BLE, -1, "ble", () -> new FakeDevice(true));
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.start();
        await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
        assertTrue(service.send(Commands.pulse(3, 500, 500, 1)));
        FakeDevice d = hid.opened.get("ble");
        await(() -> d.sent.stream().anyMatch(r -> r.id() == 0x81), "pulse sent");
    }

    private AtomicReference<FakeDevice> connected(ControllerService.Timing timing) throws InterruptedException {
        FakeBackend hid = new FakeBackend();
        AtomicReference<FakeDevice> current = new AtomicReference<>();
        hid.add(ControllerService.PID_PUCK_PROTEUS, 2, "slot2", () -> {
            FakeDevice d = new FakeDevice(true);
            current.set(d);
            return d;
        });
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, timing);
        service.start();
        await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
        return current;
    }

    @Test
    void aQuietLinkLetsGoOfButtonsBeforeItCountsAsGone() throws Exception {
        FakeDevice d = connected(new ControllerService.Timing(30, 4000, 100, 20, 5)).get();
        d.buttons = Button.A.bit;
        await(() -> service.state().pressed(Button.A), "A pressed");
        d.silent = true;
        await(() -> !service.state().pressed(Button.A), "release");
        assertEquals(ControllerService.Status.CONNECTED, service.status());
        assertFalse(d.closed);
        d.silent = false;
        d.buttons = Button.A.bit | Button.B.bit;
        await(() -> service.state().pressed(Button.B), "input back when reports are");
        assertFalse(service.state().pressed(Button.A), "A held right through the gap isn't pressed a second time");
        d.buttons = 0;
        await(() -> !service.state().pressed(Button.B), "both let go");
        d.buttons = Button.A.bit;
        await(() -> service.state().pressed(Button.A), "a new press counts");
    }

    @Test
    void batteryIsForgottenOnDisconnect() throws Exception {
        AtomicReference<FakeDevice> current = connected(FAST);
        FakeDevice first = current.get();
        first.pending = new byte[]{0x43, 2, 10};
        await(() -> service.battery() != null, "battery");
        first.gone = true;
        await(() -> current.get() != first && service.status() == ControllerService.Status.CONNECTED, "reconnect");
        assertNull(service.battery());
    }

    @Test
    void closingAfterHidFailedEndsTheThreads() throws Exception {
        HidBackend broken = new HidBackend() {
            @Override
            public List<HidDeviceInfo> enumerate(int vendorId) throws HidUnavailableException {
                throw new HidUnavailableException("no library", null);
            }

            @Override
            public HidConnection open(String path) {
                return null;
            }
        };
        service = new ControllerService(broken, () -> MacInputMonitoring.Access.GRANTED, FAST);
        service.start();
        await(() -> service.status() == ControllerService.Status.HID_UNAVAILABLE, "unavailable");
        BooleanSupplier keepalive = () -> Thread.getAllStackTraces().keySet().stream()
                .anyMatch(t -> t.getName().equals("Tactile controller keepalive"));
        await(keepalive, "keepalive thread");
        service.close();
        await(() -> !keepalive.getAsBoolean(), "keepalive to end");
    }

    @Test
    void hapticsAreStoppedLastBeforeTheControllerIsLetGo() throws Exception {
        for (int pid : new int[]{ControllerService.PID_USB, ControllerService.PID_BLE}) {
            for (boolean quit : new boolean[]{true, false}) {
                FakeBackend hid = new FakeBackend();
                hid.add(pid, 0, "path", () -> new FakeDevice(true));
                service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
                service.start();
                await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
                FakeDevice d = hid.opened.get("path");
                hid.listed.clear();
                assertTrue(service.sendNow(Commands.tone(3, 0, 110, 60_000, 0, 0)));
                if (quit) service.close();
                else d.silent = true;
                await(() -> d.closed, "let go");
                List<Integer> ids = d.sent.stream().filter(r -> !r.feature()).map(OutputReport::id).toList();
                assertEquals(pid == ControllerService.PID_USB ? List.of(0x83, 0x86, 0x82, 0x82) : List.of(0x83, 0x82, 0x82), ids);
                assertArrayEquals(new byte[]{5, 0, 0}, d.sent.get(d.sent.size() - 1).body());
                service.close();
            }
        }
    }

    @Test
    void anUntouchedControllerIsIdleButStillKeptOn() throws Exception {
        FakeBackend hid = new FakeBackend();
        hid.add(ControllerService.PID_PUCK_PROTEUS, 2, "slot2", () -> new FakeDevice(true));
        service = new ControllerService(hid, () -> MacInputMonitoring.Access.GRANTED, FAST);
        assertEquals(0, service.lastInputNanos());
        service.start();
        await(() -> service.status() == ControllerService.Status.CONNECTED, "connect");
        FakeDevice d = hid.opened.get("slot2");
        long idle = service.lastInputNanos(), keepalives = d.keepalives();
        assertNotEquals(0, idle, "connecting counts as use");
        await(() -> d.keepalives() > keepalives + 3, "keepalives go on");
        assertEquals(idle, service.lastInputNanos());
        d.buttons = Button.A.bit;
        await(() -> service.lastInputNanos() != idle, "a press");
        long held = service.lastInputNanos();
        await(() -> service.lastInputNanos() != held, "holding counts too");
        d.gone = true;
        hid.listed.clear();
        await(() -> service.status() != ControllerService.Status.CONNECTED, "gone");
        assertEquals(0, service.lastInputNanos());
    }
}
