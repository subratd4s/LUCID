package lucid.util;

/**
 * Seeded pseudo-random generator (SplitMix64).
 *
 * LUCID never uses Math.random(): every random decision comes from an Rng that
 * descends from the world seed, so the same seed rebuilds the same dream.
 * Independent subsystems use independent streams (see {@link #fork}) so that,
 * for example, adding a star never changes where the mountains are.
 */
public final class Rng {
    private long state;

    public Rng(long seed) {
        this.state = seed;
    }

    public long nextLong() {
        long z = (state += 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Uniform double in [0, 1). */
    public double nextDouble() {
        return (nextLong() >>> 11) * 0x1.0p-53;
    }

    /** Uniform int in [0, bound). */
    public int nextInt(int bound) {
        return (int) (nextDouble() * bound);
    }

    /** Uniform double in [lo, hi). */
    public double range(double lo, double hi) {
        return lo + (hi - lo) * nextDouble();
    }

    /** Uniform int in [lo, hi] inclusive. */
    public int rangeInt(int lo, int hi) {
        return lo + nextInt(hi - lo + 1);
    }

    public boolean chance(double probability) {
        return nextDouble() < probability;
    }

    public char pick(char[] options) {
        return options[nextInt(options.length)];
    }

    public int pick(int[] options) {
        return options[nextInt(options.length)];
    }

    /**
     * Derives an independent stream named by {@code label} without consuming
     * any numbers from this one.
     */
    public Rng fork(String label) {
        long h = state ^ (label.hashCode() * 0x9E3779B97F4A7C15L);
        h = (h ^ (h >>> 32)) * 0xD6E8FEB86659FD93L;
        return new Rng(h ^ (h >>> 32));
    }

    /** Current internal state; folded into world state hashes by the tests. */
    public long state() {
        return state;
    }
}
