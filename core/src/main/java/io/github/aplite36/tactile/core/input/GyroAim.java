package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.ControllerState;

import java.util.function.Consumer;

/**
 * Gyro aiming: turns the controller's rotation into camera turns.
 *
 * <ul>
 *   <li><b>Calibration.</b> The gyro reads slightly off zero at rest. Whenever the controller is
 *       still for a second (set down on a desk), that reading is taken as the new zero. A manual
 *       calibration does the same on request.</li>
 *   <li><b>Player space.</b> Turning left and right follows gravity, not the controller's own
 *       axes: yaw works the same whether the controller is held flat, tilted towards you, or
 *       turned like a steering wheel. Pitch stays on the controller's own left-right axis.</li>
 *   <li><b>Smoothing.</b> Only very slow movement (hand shake) is smoothed, over about two
 *       reports, so it adapts to Bluetooth (72 a second) and the puck (about 250). Faster
 *       movement goes straight through, so aiming never lags.</li>
 * </ul>
 *
 * <p>Axes, from the BLE capture: raw Z is yaw with the controller flat, and turning left reads
 * positive. Raw X is pitch, assumed positive when the far edge tilts up.
 */
public final class GyroAim {
    /** Allowed spread, degrees a second, for the controller to count as still while calibrating. */
    static final float STILL_RANGE_DPS = 1.0f;
    static final long AUTO_STILL_MS = 1000;
    static final long MANUAL_STILL_MS = 1500;
    static final long MANUAL_TIMEOUT_MS = 8000;
    /** Readings this far from zero are motion, never bias. */
    static final float MAX_BIAS_DPS = 8f;
    /** Below this speed, output is scaled down towards zero, so sensor noise doesn't creep the view. */
    static final float TIGHTEN_DPS = 0.75f;
    /** Player-space yaw may borrow this much from roll, as in Jibb Smart's write-up. */
    static final float YAW_RELAX = 1.41f;
    static final double GRAVITY_TAU_S = 0.25;

    private int lastSeq = Integer.MIN_VALUE;
    private long lastMs = -1;
    // Up direction, in g, smoothed.
    private double gx, gy = 0, gz = 1;
    private boolean haveGravity;

    // Stillness window.
    private long windowStartMs = -1;
    private int windowCount;
    private final double[] sum = new double[3], min = new double[3], max = new double[3];

    private long manualStartMs = -1;
    private Consumer<Boolean> manualDone;

    // Smoothing.
    private double smoothYaw, smoothPitch;

    /**
     * Feeds one state. Call every game tick, menus open or not; only new reports count.
     * Updates gravity and the zero point.
     */
    public void observe(ControllerState s, long nowMs, TactileConfig.Gyro cfg) {
        if (s.seq() == lastSeq) return;
        lastSeq = s.seq();
        double dt = lastMs < 0 ? 0 : Math.min(0.1, (nowMs - lastMs) / 1000.0);
        lastMs = nowMs;

        double ax = s.accelX() * ControllerState.ACCEL_G_PER_LSB;
        double ay = s.accelY() * ControllerState.ACCEL_G_PER_LSB;
        double az = s.accelZ() * ControllerState.ACCEL_G_PER_LSB;
        if (Math.abs(ax) + Math.abs(ay) + Math.abs(az) > 0.2) {
            if (!haveGravity) {
                gx = ax;
                gy = ay;
                gz = az;
                haveGravity = true;
            } else {
                double k = dt <= 0 ? 0 : 1 - Math.exp(-dt / GRAVITY_TAU_S);
                gx += (ax - gx) * k;
                gy += (ay - gy) * k;
                gz += (az - gz) * k;
            }
        }

        double[] raw = {s.gyroXDps(), s.gyroYDps(), s.gyroZDps()};
        boolean still = windowStartMs >= 0;
        if (still) {
            for (int i = 0; i < 3; i++) {
                double lo = Math.min(min[i], raw[i]), hi = Math.max(max[i], raw[i]);
                if (hi - lo > (manualStartMs >= 0 ? 3 * STILL_RANGE_DPS : STILL_RANGE_DPS)) still = false;
            }
        }
        if (!still) {
            windowStartMs = nowMs;
            windowCount = 0;
            for (int i = 0; i < 3; i++) {
                sum[i] = 0;
                min[i] = max[i] = raw[i];
            }
        }
        windowCount++;
        for (int i = 0; i < 3; i++) {
            sum[i] += raw[i];
            min[i] = Math.min(min[i], raw[i]);
            max[i] = Math.max(max[i], raw[i]);
        }

        long need = manualStartMs >= 0 ? MANUAL_STILL_MS : AUTO_STILL_MS;
        boolean allowed = manualStartMs >= 0 || cfg.autoCalibrate;
        if (allowed && nowMs - windowStartMs >= need && windowCount >= 10) {
            double bx = sum[0] / windowCount, by = sum[1] / windowCount, bz = sum[2] / windowCount;
            if (Math.abs(bx) < MAX_BIAS_DPS && Math.abs(by) < MAX_BIAS_DPS && Math.abs(bz) < MAX_BIAS_DPS) {
                cfg.biasX = (float) bx;
                cfg.biasY = (float) by;
                cfg.biasZ = (float) bz;
                finishManual(true);
            }
            windowStartMs = -1;
        }
        if (manualStartMs >= 0 && nowMs - manualStartMs > MANUAL_TIMEOUT_MS) finishManual(false);
    }

    /** Starts a manual calibration: hold still (or set it down) for a moment. */
    public void calibrate(long nowMs, Consumer<Boolean> done) {
        manualStartMs = nowMs;
        manualDone = done;
        windowStartMs = -1;
    }

    public boolean calibrating() {
        return manualStartMs >= 0;
    }

    private void finishManual(boolean ok) {
        if (manualStartMs < 0) return;
        manualStartMs = -1;
        Consumer<Boolean> d = manualDone;
        manualDone = null;
        if (d != null) d.accept(ok);
    }

    /** Clears smoothing, e.g. when the gyro switches off, so it starts fresh next time. */
    public void resetMotion() {
        smoothYaw = smoothPitch = 0;
    }

    /**
     * Camera turn for one frame, in degrees: {yaw, pitch}, Minecraft's signs (right and down are
     * positive). {@code rateHz} is the controller's report rate, or 0 if not known yet.
     */
    public float[] frame(ControllerState s, double dt, double rateHz, TactileConfig.Gyro cfg, float[] out) {
        double x = s.gyroXDps() - cfg.biasX, y = s.gyroYDps() - cfg.biasY, z = s.gyroZDps() - cfg.biasZ;

        double yawDps;
        if (cfg.playerSpace && haveGravity) {
            double len = Math.sqrt(gx * gx + gy * gy + gz * gz);
            double ux = gx / len, uy = gy / len, uz = gz / len;
            double world = x * ux + y * uy + z * uz;
            double limit = Math.sqrt(y * y + z * z);
            yawDps = Math.signum(world) * Math.min(Math.abs(world) * YAW_RELAX, limit);
        } else {
            yawDps = z;
        }
        double pitchDps = x;

        // Turning left reads positive; Minecraft's yaw grows to the right.
        yawDps = -yawDps;
        pitchDps = -pitchDps;
        if (cfg.invertPitch) pitchDps = -pitchDps;

        // Tightening: scale the slowest movement down to nothing.
        double speed = Math.hypot(yawDps, pitchDps);
        if (speed < TIGHTEN_DPS && speed > 0) {
            double k = speed / TIGHTEN_DPS;
            yawDps *= k;
            pitchDps *= k;
            speed *= k;
        }

        // Soft tiered smoothing: below the threshold blend towards a short moving average.
        double tau = Math.max(0.03, rateHz > 0 ? 2 / rateHz : 0.03);
        double a = 1 - Math.exp(-dt / tau);
        smoothYaw += (yawDps - smoothYaw) * a;
        smoothPitch += (pitchDps - smoothPitch) * a;
        double t1 = cfg.smoothing, t2 = cfg.smoothing * 2;
        double direct = t2 <= 0 ? 1 : Math.max(0, Math.min(1, (speed - t1) / (t2 - t1)));
        double outYaw = yawDps * direct + smoothYaw * (1 - direct);
        double outPitch = pitchDps * direct + smoothPitch * (1 - direct);

        out[0] = (float) (outYaw * cfg.sensitivity * dt);
        out[1] = (float) (outPitch * cfg.sensitivity * cfg.verticalRatio * dt);
        return out;
    }
}
