package io.github.aplite36.tactile.core.haptics.grip;

import io.github.aplite36.tactile.core.device.OutputReport;

import java.util.SplittableRandom;
import java.util.function.DoubleSupplier;

/**
 * The live stage, run on every packet after the mixer: overall strength (ramped across the
 * block when it changes), motor warm-up compensation, the decoder correction, then u-law with
 * noise shaping or 16-bit with dither, laid out as one {@code 0x88} report. This is the Grip
 * Player's {@code OutputChain} without its song reader, low-volume loudness compensation,
 * bass excursion limiter and true-peak limiter, which the README's live stage doesn't include.
 *
 * <p>Not thread safe: the stream thread owns it. The setters only write volatile fields and
 * may be called from any thread.
 */
public final class GripOutput {
    private final GripStream.Format format;
    private final HeatModel heat;
    private final DecodeCorrection decode;
    private final MuLawEncoder mulaw = new MuLawEncoder(2);
    private final Pcm16Encoder pcm16;
    private final double[] work;
    private final float[] outL, outR;
    private final byte[] codesL, codesR;
    private final short[] pcmL, pcmR;
    private volatile double gainTarget = 1.0;
    private volatile boolean heatComp = true, decodeFix = true, noiseShaping = true;
    private double gainCurrent = 1.0;

    /** With no decoder curve and a seeded dither source. */
    public GripOutput(GripStream.Format format) {
        this(format, null, new SplittableRandom(0)::nextDouble);
    }

    /**
     * @param decodeCurve measured {@code {inDb, outDb}} pairs, or null for none
     * @param dither      uniform doubles in [0, 1) for the 16-bit dither
     */
    public GripOutput(GripStream.Format format, double[][] decodeCurve, DoubleSupplier dither) {
        this.format = format;
        int n = format.samplesPerPacket;
        heat = new HeatModel(format.rate);
        decode = new DecodeCorrection(decodeCurve);
        pcm16 = new Pcm16Encoder(dither);
        work = new double[2 * n];
        outL = new float[n];
        outR = new float[n];
        codesL = new byte[n];
        codesR = new byte[n];
        pcmL = new short[n];
        pcmR = new short[n];
    }

    public GripStream.Format format() {
        return format;
    }

    /** Overall strength in dB (0 = x1). Changes ramp over the next packet. */
    public void setStrengthDb(double db) {
        setGain(OutputMath.undb(db));
    }

    void setGain(double linear) {
        gainTarget = linear;
    }

    public void setHeatCompensation(boolean on) {
        heatComp = on;
    }

    /** The motors' estimated temperature rise, in degrees, for a debug readout. */
    public double heatRise() {
        return heat.dT;
    }

    /** Runs the live stage on one packet's worth of mixed samples and returns the packet. */
    public OutputReport packet(float[] left, float[] right) {
        int n = format.samplesPerPacket;
        process(left, right, n);
        if (format.ulaw) {
            mulaw.encode(outL, n, 0, codesL, 0);
            mulaw.encode(outR, n, 1, codesR, 0);
            return GripStream.ulawPacket(codesL, codesR);
        }
        pcm16.encode(outL, outR, n, pcmL, pcmR);
        return GripStream.pcm16Packet(pcmL, pcmR);
    }

    /**
     * A silent packet for when nothing plays. The motors' heat estimate cools as it would on
     * zeros, and the noise shaping starts afresh.
     */
    public OutputReport silence() {
        int n = format.samplesPerPacket;
        java.util.Arrays.fill(work, 0.0);
        heat.update(work, n);
        mulaw.reset();
        gainCurrent = gainTarget;
        return GripStream.silencePacket(format);
    }

    /** The live stage up to the encoder. Leaves float samples in outL and outR. */
    void process(float[] left, float[] right, int n) {
        heat.enabled = heatComp;
        decode.enabled = decodeFix;
        mulaw.noiseShaping = noiseShaping;
        double g0 = gainCurrent, g1 = gainTarget;
        double step = n > 1 ? (g1 - g0) / (n - 1) : 0.0;
        gainCurrent = g1;
        double hg = heat.gain();
        boolean fix = decode.changesSignal();
        for (int i = 0; i < n; i++) {
            double ramp = (n == 1 || i == n - 1) ? g1 : i * step + g0;
            double l = left[i] * ramp * hg, r = right[i] * ramp * hg;
            if (fix) {
                l = decode.apply(l);
                r = decode.apply(r);
            }
            work[2 * i] = l;
            work[2 * i + 1] = r;
            outL[i] = (float) l;
            outR[i] = (float) r;
        }
        heat.update(work, n);
    }

    // for tests

    MuLawEncoder mulaw() {
        return mulaw;
    }
}
