package lucid.algorithms;

/**
 * Newtonian gravity between point masses, the direct way.
 *
 * The acceleration body j causes on body i is
 *
 *     a = G * m_j * d / (|d|^2 + eps^2)^(3/2)        d = position_j - position_i
 *
 * eps is the "softening length". Without it the force grows without limit as
 * two bodies approach (1 / r^2 at r = 0), and a simulation with a finite time
 * step would fling them apart at absurd speed. With it the force stays finite
 * and falls smoothly to zero at zero distance. Far beyond eps it is ordinary
 * inverse-square gravity.
 *
 * {@link #direct} sums that expression over every ordered pair of bodies:
 * n * (n - 1) interactions, O(n^2). It is exact (for the softened law) and is
 * the reference that {@link BarnesHut} is measured against.
 *
 * Bodies are passed as parallel arrays (x, y, mass), so nothing is allocated.
 */
public final class Gravity {
    private Gravity() {
    }

    /**
     * Direct all-pairs accelerations. Overwrites ax, ay for bodies 0..n-1.
     *
     * @param eps2 softening length squared
     * @return the number of body-body interactions evaluated: n * (n - 1)
     */
    public static long direct(double[] x, double[] y, double[] mass, int n, double g, double eps2,
                              double[] ax, double[] ay) {
        for (int i = 0; i < n; i++) {
            double xi = x[i];
            double yi = y[i];
            double sumX = 0;
            double sumY = 0;
            for (int j = 0; j < n; j++) {
                if (j == i) {
                    continue;
                }
                double dx = x[j] - xi;
                double dy = y[j] - yi;
                double d2 = dx * dx + dy * dy + eps2;
                double inv = 1.0 / Math.sqrt(d2);
                double f = mass[j] * inv * inv * inv;
                sumX += dx * f;
                sumY += dy * f;
            }
            ax[i] = g * sumX;
            ay[i] = g * sumY;
        }
        return (long) n * (n - 1);
    }

    /**
     * Speed of a circular orbit of radius r around a mass M under the
     * softened law: v^2 / r = G M r / (r^2 + eps^2)^(3/2). With eps = 0 this
     * is the familiar v = sqrt(G M / r).
     */
    public static double circularSpeed(double g, double centralMass, double r, double eps2) {
        double d2 = r * r + eps2;
        return Math.sqrt(g * centralMass * r * r / (d2 * Math.sqrt(d2)));
    }

    /** Speed needed at distance r to escape a mass M to infinity (softened potential). */
    public static double escapeSpeed(double g, double centralMass, double r, double eps2) {
        return Math.sqrt(2 * g * centralMass / Math.sqrt(r * r + eps2));
    }

    /** Sum of 1/2 m v^2 over bodies 0..n-1. */
    public static double kineticEnergy(double[] vx, double[] vy, double[] mass, int n) {
        double sum = 0;
        for (int i = 0; i < n; i++) {
            sum += 0.5 * mass[i] * (vx[i] * vx[i] + vy[i] * vy[i]);
        }
        return sum;
    }

    /**
     * Potential energy of the softened law, -G m_i m_j / sqrt(d^2 + eps^2)
     * summed once per pair. O(n^2); used by tests and the stats panel, never
     * by the simulation step.
     */
    public static double potentialEnergy(double[] x, double[] y, double[] mass, int n, double g, double eps2) {
        double sum = 0;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                double dx = x[j] - x[i];
                double dy = y[j] - y[i];
                sum -= g * mass[i] * mass[j] / Math.sqrt(dx * dx + dy * dy + eps2);
            }
        }
        return sum;
    }
}
