package io.github.aplite36.tactile.core.haptics.grip;

/**
 * The few numpy routines the output stage depends on, written to give the same bits as
 * numpy so the Java port can be checked byte for byte against the Python reference.
 */
final class OutputMath {
    private OutputMath() {
    }

    /** numpy's pairwise sum (what {@code np.sum} and {@code np.mean} use for float64). */
    static double pairwiseSum(double[] a, int off, int n) {
        if (n < 8) {
            double res = 0.0;
            for (int i = 0; i < n; i++) res += a[off + i];
            return res;
        }
        if (n <= 128) {
            double r0 = a[off], r1 = a[off + 1], r2 = a[off + 2], r3 = a[off + 3];
            double r4 = a[off + 4], r5 = a[off + 5], r6 = a[off + 6], r7 = a[off + 7];
            int i = 8;
            for (; i < n - (n % 8); i += 8) {
                r0 += a[off + i];
                r1 += a[off + i + 1];
                r2 += a[off + i + 2];
                r3 += a[off + i + 3];
                r4 += a[off + i + 4];
                r5 += a[off + i + 5];
                r6 += a[off + i + 6];
                r7 += a[off + i + 7];
            }
            double res = ((r0 + r1) + (r2 + r3)) + ((r4 + r5) + (r6 + r7));
            for (; i < n; i++) res += a[off + i];
            return res;
        }
        int n2 = n / 2;
        n2 -= n2 % 8;
        return pairwiseSum(a, off, n2) + pairwiseSum(a, off + n2, n - n2);
    }

    /**
     * {@code np.interp} for one point: linear between the two neighbours in {@code xp}
     * (increasing), {@code left} below the first and {@code right} above the last.
     */
    static double interp(double x, double[] xp, double[] fp, double left, double right) {
        int last = xp.length - 1;
        if (x > xp[last]) return right;
        if (x < xp[0]) return left;
        if (x == xp[last]) return fp[last];
        int lo = 0, hi = last;               // xp[lo] <= x < xp[hi]
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (xp[mid] <= x) lo = mid;
            else hi = mid;
        }
        if (xp[lo] == x) return fp[lo];
        double slope = (fp[lo + 1] - fp[lo]) / (xp[lo + 1] - xp[lo]);
        double y = slope * (x - xp[lo]) + fp[lo];
        if (Double.isNaN(y)) {
            y = slope * (x - xp[lo + 1]) + fp[lo + 1];
            if (Double.isNaN(y) && fp[lo] == fp[lo + 1]) y = fp[lo];
        }
        return y;
    }

    /** {@code 10 ** (db / 20)}. */
    static double undb(double db) {
        return Math.pow(10.0, db / 20.0);
    }
}
