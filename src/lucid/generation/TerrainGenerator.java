package lucid.generation;

import lucid.algorithms.MidpointDisplacement;
import lucid.entities.MountainRange;
import lucid.math.MathUtil;
import lucid.util.Rng;

/**
 * Builds a mountain range from recursive midpoint displacement and rescales
 * it to the height the composition needs.
 *
 * The rescale is an affine map (multiply and add), which keeps every
 * "midpoint = average of its two ends + offset" relationship intact, so the
 * recursion inspector can still read the intermediate levels back out of the
 * final array.
 */
public final class TerrainGenerator {
    private TerrainGenerator() {
    }

    /**
     * @param width     screen columns the range must cover
     * @param base      lowest height in rows above the horizon
     * @param amplitude height range in rows (peak = base + amplitude)
     */
    public static MountainRange range(String name, Rng rng, int width, double base, double amplitude,
                                      double roughness, int color, double haze) {
        int segments = MathUtil.nextPowerOfTwo(Math.max(2, width));
        MidpointDisplacement md = new MidpointDisplacement();
        double[] h = md.generate(segments, rng.range(0.2, 0.8), rng.range(0.2, 0.8), 1.0, roughness, rng);

        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (int i = 0; i < width && i < h.length; i++) {
            min = Math.min(min, h[i]);
            max = Math.max(max, h[i]);
        }
        double scale = amplitude / Math.max(1e-6, max - min);
        for (int i = 0; i < h.length; i++) {
            h[i] = Math.max(0.15, base + (h[i] - min) * scale);
        }
        return new MountainRange(name, h, color, haze, roughness, scale, md.calls(), md.maxDepth());
    }
}
