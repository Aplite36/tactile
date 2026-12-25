package io.github.aplite36.tactile.core.haptics.grip;

/**
 * Motor warm-up compensation, as in the Grip Player's {@code HeatModel}: a one-pole estimate
 * of the motors' temperature rise from the power sent to them (60 s time constant, capped at
 * 40 degrees), and a small boost for the drive a warm motor loses (0.035 dB per degree, at
 * most 1.5 dB).
 */
final class HeatModel {
    static final double TAU_S = 60.0;
    static final double DT_CAP = 40.0;
    /** The Grip Player's "100% volume" loudness. */
    static final double REFERENCE_RMS = 9194 / 32767.0;

    private final int rate;
    private double[] squares = new double[0];
    boolean enabled = true;
    double dT;

    HeatModel(int rate) {
        this.rate = rate;
    }

    /** Adds one block's heating. {@code block} is interleaved left, right. */
    void update(double[] block, int frames) {
        if (frames == 0) return;
        int m = 2 * frames;
        if (squares.length < m) squares = new double[m];
        for (int i = 0; i < m; i++) squares[i] = block[i] * block[i];
        double p = OutputMath.pairwiseSum(squares, 0, m) / m / (REFERENCE_RMS * REFERENCE_RMS);
        double target = Math.min(20.0 * p, DT_CAP);
        double dtS = (double) frames / rate;
        double alpha = Math.exp(-dtS / TAU_S);
        dT = dT + (target - dT) * (1.0 - alpha);
        dT = Math.min(Math.max(dT, 0.0), DT_CAP);
    }

    double gain() {
        if (!enabled) return 1.0;
        return OutputMath.undb(Math.min(1.5, 0.035 * dT));
    }
}
