package io.github.aplite36.tactile.core.hid;

import io.github.aplite36.tactile.core.device.OutputReport;
import org.hid4java.jna.HidApi;
import org.hid4java.jna.HidDeviceInfoStructure;
import org.hid4java.jna.HidDeviceStructure;

import java.util.ArrayList;
import java.util.List;

/**
 * Talks to hidapi through hid4java's thin JNA bindings. hid4java's own device manager isn't
 * used: it runs its own scan and read threads, and this mod schedules its own.
 */
public final class Hid4javaBackend implements HidBackend {
    private static final Object INIT_LOCK = new Object();
    private static boolean initialised;
    private static Throwable initFailure;

    private static void ensureInit() throws HidUnavailableException {
        synchronized (INIT_LOCK) {
            if (!initialised && initFailure == null) {
                try {
                    // Share the device on macOS so Steam (or a second game instance) doesn't lock us out.
                    HidApi.darwinOpenDevicesNonExclusive = true;
                    HidApi.init();
                    initialised = true;
                } catch (Throwable t) {
                    initFailure = t;
                }
            }
            if (initFailure != null) {
                throw new HidUnavailableException("Could not load the HID library: " + initFailure, initFailure);
            }
        }
    }

    @Override
    public List<HidDeviceInfo> enumerate(int vendorId) throws HidUnavailableException {
        ensureInit();
        List<HidDeviceInfo> out = new ArrayList<>();
        HidDeviceInfoStructure first = HidApi.enumerateDevices(vendorId, 0);
        if (first == null) return out;
        try {
            for (HidDeviceInfoStructure d = first; d != null; d = d.next()) {
                out.add(new HidDeviceInfo(d.path, d.vendor_id & 0xFFFF, d.product_id & 0xFFFF,
                        d.interface_number, d.usage_page & 0xFFFF, d.usage & 0xFFFF,
                        d.product_string == null ? "" : d.product_string.toString()));
            }
        } finally {
            HidApi.freeEnumeration(first);
        }
        return out;
    }

    @Override
    public HidConnection open(String path) throws HidUnavailableException {
        ensureInit();
        HidDeviceStructure dev = HidApi.open(path);
        return dev == null ? null : new Connection(dev);
    }

    private static final class Connection implements HidConnection {
        private final Object writeLock = new Object();
        private volatile HidDeviceStructure dev;

        Connection(HidDeviceStructure dev) {
            this.dev = dev;
        }

        @Override
        public int read(byte[] buf, int timeoutMs) {
            HidDeviceStructure d = dev;
            if (d == null) return -1;
            return HidApi.read(d, buf, timeoutMs);
        }

        @Override
        public boolean send(OutputReport r) {
            synchronized (writeLock) {
                HidDeviceStructure d = dev;
                if (d == null) return false;
                int n = r.feature()
                        ? HidApi.sendFeatureReport(d, r.body(), (byte) r.id())
                        : HidApi.write(d, r.body(), r.body().length, (byte) r.id());
                return n >= 0;
            }
        }

        @Override
        public void close() {
            synchronized (writeLock) {
                HidDeviceStructure d = dev;
                dev = null;
                if (d != null) HidApi.close(d);
            }
        }
    }
}
