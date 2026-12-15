package lucid.math;

/** Small numeric helpers shared by generation, simulation and rendering. */
public final class MathUtil {
    private MathUtil() {
    }

    public static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Hermite ease between two edges; 0 below {@code e0}, 1 above {@code e1}. */
    public static double smoothstep(double e0, double e1, double v) {
        if (e0 == e1) {
            return v < e0 ? 0 : 1;
        }
        double t = clamp((v - e0) / (e1 - e0), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Fade-in / hold / fade-out envelope over a normalised lifetime 0..1. */
    public static double envelope(double u, double in, double out) {
        return smoothstep(0, in, u) * (1 - smoothstep(1 - out, 1, u));
    }

    /**
     * Frame-rate independent exponential approach of {@code current} toward
     * {@code target}. {@code rate} is "how much of the gap closes per second".
     */
    public static double approach(double current, double target, double rate, double dt) {
        return current + (target - current) * (1 - Math.exp(-rate * dt));
    }

    public static int nextPowerOfTwo(int v) {
        int p = 1;
        while (p < v) {
            p <<= 1;
        }
        return p;
    }
}
