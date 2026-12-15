package lucid.algorithms;

import lucid.util.Rng;

/**
 * Recursive midpoint displacement: the fractal terrain algorithm that draws
 * every mountain silhouette.
 *
 * Start with a straight line between two end heights. Find the midpoint, push
 * it up or down by a random amount, and recurse into the left half and the
 * right half with a smaller random amount. Large features are decided first
 * (near the root of the recursion), fine detail last (near the leaves).
 *
 *   T(n) = 2 T(n/2) + O(1)  =>  O(n) time, O(log n) recursion depth
 */
public final class MidpointDisplacement {
    private long calls;
    private int maxDepth;

    /**
     * @param segments     number of segments; must be a power of two
     * @param displacement maximum random offset applied at the first midpoint
     * @param roughness    factor (0..1) the offset shrinks by at each deeper level
     * @return {@code segments + 1} heights
     */
    public double[] generate(int segments, double left, double right, double displacement,
                             double roughness, Rng rng) {
        if (Integer.bitCount(segments) != 1) {
            throw new IllegalArgumentException("segments must be a power of two: " + segments);
        }
        double[] h = new double[segments + 1];
        h[0] = left;
        h[segments] = right;
        calls = 0;
        maxDepth = 0;
        subdivide(h, 0, segments, displacement, roughness, rng, 0);
        return h;
    }

    private void subdivide(double[] h, int lo, int hi, double displacement, double roughness,
                           Rng rng, int depth) {
        calls++;
        if (depth > maxDepth) {
            maxDepth = depth;
        }
        if (hi - lo < 2) {
            return; // base case: no sample left between the two ends
        }
        int mid = (lo + hi) >>> 1;
        h[mid] = (h[lo] + h[hi]) / 2 + rng.range(-displacement, displacement);
        subdivide(h, lo, mid, displacement * roughness, roughness, rng, depth + 1);
        subdivide(h, mid, hi, displacement * roughness, roughness, rng, depth + 1);
    }

    /**
     * The curve as it looked after only {@code depth} levels of recursion:
     * samples that existed at that depth, joined by straight lines. Midpoints
     * are never changed once set, so this can be read back from the finished
     * array. Used by the recursion inspector.
     */
    public static double approximate(double[] h, int depth, double x) {
        int segments = h.length - 1;
        int step = Math.max(1, segments >> depth);
        int lo = Math.min(segments - step, ((int) Math.floor(x)) / step * step);
        if (lo < 0) {
            lo = 0;
        }
        double t = Math.max(0, Math.min(1, (x - lo) / step));
        return h[lo] + (h[lo + step] - h[lo]) * t;
    }

    /** Total recursive calls made by the last {@link #generate}. */
    public long calls() {
        return calls;
    }

    /** Deepest recursion level reached by the last {@link #generate}. */
    public int maxDepth() {
        return maxDepth;
    }
}
