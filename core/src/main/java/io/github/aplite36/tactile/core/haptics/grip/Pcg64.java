package io.github.aplite36.tactile.core.haptics.grip;

/**
 * numpy's PCG64 generator (128-bit LCG, XSL-RR output), so brought-down highs get the same
 * random phases as the reference converter. {@link #seeded12345()} is the state that
 * {@code numpy.random.default_rng(12345)} starts from (its SeedSequence already applied).
 */
final class Pcg64 {
    private static final long MUL_HI = 0x2360ED051FC65DA4L, MUL_LO = 0x4385DF649FCCF645L;

    private long hi, lo;
    private final long incHi, incLo;

    Pcg64(long stateHi, long stateLo, long incHi, long incLo) {
        this.hi = stateHi;
        this.lo = stateLo;
        this.incHi = incHi;
        this.incLo = incLo;
    }

    /** numpy.random.default_rng(12345). */
    static Pcg64 seeded12345() {
        return new Pcg64(0x1905e0335aae9634L, 0x9199b0d09775add5L, 0xc9c7353e6e2b1f28L, 0x7d761f2d4027fae7L);
    }

    long nextLong() {
        // state = state * MUL + inc (mod 2^128)
        long pLo = lo * MUL_LO;
        long pHi = unsignedMultiplyHigh(lo, MUL_LO) + lo * MUL_HI + hi * MUL_LO;
        long nLo = pLo + incLo;
        long carry = Long.compareUnsigned(nLo, pLo) < 0 ? 1 : 0;
        hi = pHi + incHi + carry;
        lo = nLo;
        return Long.rotateRight(hi ^ lo, (int) (hi >>> 58));
    }

    /** Uniform in [0, 1), as Generator.random(). */
    double nextDouble() {
        return (nextLong() >>> 11) * 0x1.0p-53;
    }

    private static long unsignedMultiplyHigh(long a, long b) {
        return Math.multiplyHigh(a, b) + ((a >> 63) & b) + ((b >> 63) & a);
    }
}
