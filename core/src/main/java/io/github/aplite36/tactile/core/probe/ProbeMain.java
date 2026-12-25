package io.github.aplite36.tactile.core.probe;

import io.github.aplite36.tactile.core.device.BatteryStatus;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.Commands;
import io.github.aplite36.tactile.core.device.ControllerService;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.hid.Hid4javaBackend;
import io.github.aplite36.tactile.core.hid.HidDeviceInfo;
import io.github.aplite36.tactile.core.hid.HidUnavailableException;
import io.github.aplite36.tactile.core.platform.MacInputMonitoring;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks the core library on real hardware, outside Minecraft. Run with {@code ./dev probe}.
 * Connects, buzzes once, then shows live values for 20 seconds and prints a summary.
 */
public final class ProbeMain {
    private ProbeMain() {
    }

    public static void main(String[] args) throws Exception {
        int seconds = args.length > 0 ? Integer.parseInt(args[0]) : 20;
        System.out.println("Tactile probe (Java). Java " + System.getProperty("java.version")
                + ", " + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        System.out.println("Input Monitoring: " + MacInputMonitoring.check());

        Hid4javaBackend hid = new Hid4javaBackend();
        List<HidDeviceInfo> devices;
        try {
            devices = hid.enumerate(ControllerService.VALVE);
        } catch (HidUnavailableException e) {
            System.out.println("FAIL: " + e.getMessage());
            System.exit(1);
            return;
        }
        System.out.println("Valve HID entries: " + devices.size());
        for (HidDeviceInfo d : devices) {
            System.out.printf(Locale.ROOT, "  pid 0x%04x  interface %d  usage %04x/%04x  %s%n",
                    d.productId(), d.interfaceNumber(), d.usagePage(), d.usage(), d.product());
        }

        ControllerService service = new ControllerService(hid);
        service.start();
        long waitUntil = System.currentTimeMillis() + 8000;
        while (service.status() != ControllerService.Status.CONNECTED && System.currentTimeMillis() < waitUntil) {
            Thread.sleep(50);
        }
        if (service.status() != ControllerService.Status.CONNECTED) {
            System.out.println("FAIL: not connected. Status " + service.status()
                    + (service.lastError() == null ? "" : ", " + service.lastError()));
            if (service.status() == ControllerService.Status.NEEDS_PERMISSION) {
                System.out.println("Turn on Input Monitoring for Terminal in System Settings, quit and reopen Terminal.");
                MacInputMonitoring.request();
            }
            service.close();
            System.exit(1);
        }
        ControllerService.Connection c = service.connection();
        System.out.printf(Locale.ROOT, "Connected over %s (pid 0x%04x, interface %d).%n",
                c.type().label, c.productId(), c.interfaceNumber());
        service.send(Commands.pulse(Commands.SIDE_BOTH, 4000, 6000, 3));
        System.out.println("You should feel three short buzzes now.");
        System.out.println("For the next " + seconds + " s: press every button, move both sticks, squeeze both triggers,");
        System.out.println("touch both pads, hold and let go of the grips, and tilt the controller.");
        System.out.println();

        Set<Button> seen = EnumSet.noneOf(Button.class);
        float maxGyro = 0;
        int maxLt = 0, maxRt = 0, maxStick = 0;
        boolean quat = false;
        long end = System.currentTimeMillis() + seconds * 1000L;
        while (System.currentTimeMillis() < end) {
            ControllerState s = service.state();
            for (Button b : Button.values()) if (s.pressed(b)) seen.add(b);
            maxGyro = Math.max(maxGyro, Math.max(Math.abs(s.gyroXDps()), Math.max(Math.abs(s.gyroYDps()), Math.abs(s.gyroZDps()))));
            maxLt = Math.max(maxLt, s.leftTrigger());
            maxRt = Math.max(maxRt, s.rightTrigger());
            maxStick = Math.max(maxStick, Math.max(Math.max(Math.abs(s.leftX()), Math.abs(s.leftY())),
                    Math.max(Math.abs(s.rightX()), Math.abs(s.rightY()))));
            quat |= s.hasQuaternion();
            System.out.print("\r\u001b[2K" + line(service, s, (end - System.currentTimeMillis()) / 1000));
            System.out.flush();
            Thread.sleep(50);
        }
        System.out.println();
        System.out.println();

        double rate = service.rateHz();
        BatteryStatus bat = service.battery();
        ControllerService.Status status = service.status();
        service.close();

        Set<Button> missing = EnumSet.allOf(Button.class);
        missing.removeAll(seen);
        System.out.println("Summary (paste this back):");
        System.out.println("  connection: " + c.type().label + ", status at end: " + status);
        System.out.printf(Locale.ROOT, "  rate: %.0f Hz%n", rate);
        System.out.println("  battery: " + (bat == null ? "not reported" : bat.percent() + "% (state " + bat.chargeState() + ")"));
        System.out.println("  inputs seen: " + seen.size() + " of " + Button.values().length);
        System.out.println("  not seen: " + (missing.isEmpty() ? "none" : missing));
        System.out.printf(Locale.ROOT, "  max stick %.0f%%, LT %.0f%%, RT %.0f%%, max gyro %.0f deg/s, quaternion %s%n",
                maxStick / 327.67, maxLt / 327.67, maxRt / 327.67, maxGyro, quat ? "yes" : "no");
        System.exit(0);
    }

    private static String line(ControllerService service, ControllerState s, long left) {
        StringBuilder b = new StringBuilder();
        b.append(String.format(Locale.ROOT, "%2ds %3.0fHz L(%+.2f,%+.2f) R(%+.2f,%+.2f) LT%.2f RT%.2f gyro(%+5.0f,%+5.0f,%+5.0f) ",
                left, service.rateHz(), s.leftStickX(), s.leftStickY(), s.rightStickX(), s.rightStickY(),
                s.leftTriggerValue(), s.rightTriggerValue(), s.gyroXDps(), s.gyroYDps(), s.gyroZDps()));
        for (Button btn : Button.values()) if (s.pressed(btn)) b.append(btn.name()).append(' ');
        return b.length() > 200 ? b.substring(0, 200) : b.toString();
    }
}
