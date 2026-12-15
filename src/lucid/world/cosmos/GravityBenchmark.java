package lucid.world.cosmos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lucid.algorithms.BarnesHut;
import lucid.algorithms.Gravity;
import lucid.structures.QuadTree;
import lucid.util.Rng;

/**
 * Measures the two force methods against each other on real body sets: a
 * copy of the dream's current population and synthetic discs of fixed sizes.
 *
 * This is the one place in the void that reads the system clock
 * (System.nanoTime), because measuring real time is its purpose. Nothing it
 * measures is fed back into the simulation: it works on copies, with its own
 * tree, its own evaluator and its own random stream, so running it never
 * changes the dream.
 *
 * Every figure in a {@link Row} is measured or counted, none is estimated.
 * Timings vary from run to run and machine to machine; the interaction
 * counts do not.
 */
public final class GravityBenchmark {
    private GravityBenchmark() {
    }

    /** Sizes of the synthetic discs. */
    public static final int[] SYNTHETIC_SIZES = {500, 2000, 8000};

    /** The measurements for one body set. */
    public static final class Row {
        public String label;
        public int n;
        /** Milliseconds for one direct all-pairs evaluation. */
        public double directMs;
        /** n * (n - 1). */
        public long directInteractions;
        /** Milliseconds to build the quadtree. */
        public double buildMs;
        /** Milliseconds for one Barnes-Hut evaluation, not counting the build. */
        public double treeForceMs;
        public long treeInteractions;
        public long nodeVisits;
        public int nodes;
        public int depth;
        /** Median over the bodies of |a_bh - a_direct| / |a_direct|. */
        public double medianError;

        /** Build plus evaluation: what Barnes-Hut costs per step. */
        public double treeMs() {
            return buildMs + treeForceMs;
        }
    }

    /** One run of the benchmark. */
    public static final class Result {
        public double theta;
        /** Simulation step at which the benchmark was run. */
        public long atStep;
        public final List<Row> rows = new ArrayList<>();
    }

    /**
     * Runs the benchmark.
     *
     * @param current {x, y, mass} arrays copied from the live simulation
     */
    public static Result run(double[][] current, double theta, double g, double softening, long seed, long atStep) {
        Result result = new Result();
        result.theta = theta;
        result.atStep = atStep;
        double eps2 = softening * softening;

        // Let the JIT compile both kernels before anything is timed.
        double[][] warm = syntheticDisc(400, new Rng(seed ^ 0x51ED270B1L));
        for (int i = 0; i < 30; i++) {
            measure("warm-up", warm, theta, g, eps2, 1);
        }

        result.rows.add(measure("current", current, theta, g, eps2, 5));
        Rng rng = new Rng(seed ^ 0x7B3A9D1C55L);
        for (int size : SYNTHETIC_SIZES) {
            result.rows.add(measure("disc", syntheticDisc(size, rng), theta, g, eps2, size > 3000 ? 1 : 3));
        }
        return result;
    }

    /** A heavy central mass and n - 1 light bodies spread like the dream's accretion disc. */
    public static double[][] syntheticDisc(int n, Rng rng) {
        double[][] set = new double[3][n];
        set[2][0] = CosmicVoid.HOLE_MASS;
        for (int i = 1; i < n; i++) {
            double r = CosmicVoid.DISC_INNER
                + (CosmicVoid.DISC_OUTER - CosmicVoid.DISC_INNER) * Math.pow(rng.nextDouble(), 1.7);
            double angle = rng.range(0, Math.PI * 2);
            set[0][i] = Math.cos(angle) * r;
            set[1][i] = Math.sin(angle) * r;
            set[2][i] = rng.range(0.01, 0.05);
        }
        return set;
    }

    /** Times both methods on one body set, keeping the fastest of {@code repeats} runs of each. */
    private static Row measure(String label, double[][] set, double theta, double g, double eps2, int repeats) {
        double[] x = set[0];
        double[] y = set[1];
        double[] m = set[2];
        int n = x.length;
        double[] dax = new double[n];
        double[] day = new double[n];
        double[] tax = new double[n];
        double[] tay = new double[n];
        QuadTree tree = new QuadTree();
        BarnesHut bh = new BarnesHut();
        bh.theta = theta;

        Row row = new Row();
        row.label = label;
        row.n = n;
        row.directMs = Double.MAX_VALUE;
        row.buildMs = Double.MAX_VALUE;
        row.treeForceMs = Double.MAX_VALUE;
        for (int r = 0; r < repeats; r++) {
            long t0 = System.nanoTime();
            row.directInteractions = Gravity.direct(x, y, m, n, g, eps2, dax, day);
            long t1 = System.nanoTime();
            tree.build(x, y, m, n);
            long t2 = System.nanoTime();
            row.treeInteractions = bh.accelerations(tree, x, y, m, n, g, eps2, tax, tay);
            long t3 = System.nanoTime();
            row.directMs = Math.min(row.directMs, (t1 - t0) / 1e6);
            row.buildMs = Math.min(row.buildMs, (t2 - t1) / 1e6);
            row.treeForceMs = Math.min(row.treeForceMs, (t3 - t2) / 1e6);
        }
        row.nodeVisits = bh.nodeVisits;
        row.nodes = tree.nodeCount();
        row.depth = tree.depth();
        row.medianError = medianRelativeError(dax, day, tax, tay, n);
        return row;
    }

    /** Median over all bodies of the relative difference between two sets of accelerations. */
    public static double medianRelativeError(double[] ax, double[] ay, double[] bx, double[] by, int n) {
        if (n == 0) {
            return 0;
        }
        double[] errors = new double[n];
        for (int i = 0; i < n; i++) {
            double ex = bx[i] - ax[i];
            double ey = by[i] - ay[i];
            double magnitude = Math.sqrt(ax[i] * ax[i] + ay[i] * ay[i]);
            errors[i] = magnitude > 0 ? Math.sqrt(ex * ex + ey * ey) / magnitude : 0;
        }
        Arrays.sort(errors);
        return errors[n / 2];
    }
}
