package lucid.math;

/**
 * Seeded value noise. Random values live on an integer lattice (produced by a
 * hash, so no table is stored) and are smoothly interpolated between lattice
 * points. Summing octaves ("fbm") gives cloud-like detail.
 *
 * Deterministic: the same seed and coordinates always give the same value.
 */
public final class Noise {
    private final long seed;

    public Noise(long seed) {
        this.seed = seed;
    }

    /** Hash of a lattice point to [0, 1). */
    public double lattice(int x, int y) {
        long h = seed;
        h ^= x * 0x9E3779B97F4A7C15L;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h ^= y * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) * 0x1.0p-53;
    }

    /** Smooth 1D noise in [0, 1). */
    public double value1(double x) {
        int x0 = (int) Math.floor(x);
        double t = x - x0;
        t = t * t * (3 - 2 * t);
        return MathUtil.lerp(lattice(x0, 0), lattice(x0 + 1, 0), t);
    }

    /** Smooth 2D noise in [0, 1): bilinear blend of the four surrounding lattice values. */
    public double value2(double x, double y) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double tx = x - x0;
        double ty = y - y0;
        tx = tx * tx * (3 - 2 * tx);
        ty = ty * ty * (3 - 2 * ty);
        double top = MathUtil.lerp(lattice(x0, y0), lattice(x0 + 1, y0), tx);
        double bottom = MathUtil.lerp(lattice(x0, y0 + 1), lattice(x0 + 1, y0 + 1), tx);
        return MathUtil.lerp(top, bottom, ty);
    }

    /** Fractal sum of octaves, normalised back to [0, 1). */
    public double fbm2(double x, double y, int octaves) {
        double sum = 0;
        double amp = 0.5;
        double total = 0;
        for (int i = 0; i < octaves; i++) {
            sum += value2(x, y) * amp;
            total += amp;
            x = x * 2 + 17.3;
            y = y * 2 + 9.1;
            amp *= 0.5;
        }
        return sum / total;
    }
}
