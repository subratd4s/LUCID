package lucid.world.cosmos;

import java.util.ArrayList;
import java.util.HashMap;
import lucid.algorithms.BarnesHut;
import lucid.algorithms.Gravity;
import lucid.structures.QuadTree;

/**
 * The gravitational N-body core of The Cosmic Void: the bodies, the two ways
 * of computing their mutual forces, and the integrator that moves them.
 *
 * Storage, and why each structure is there:
 *
 *   ArrayList&lt;Body&gt;           the bodies in a fixed order; every step walks it
 *                             from front to back (kick, drift, kick)
 *   HashMap&lt;Integer, Body&gt;    id -> body in O(1) expected time, for the things
 *                             that know a body only by its id (the selected
 *                             body, a cluster star looking up its core, the
 *                             "body 17" command)
 *   QuadTree                  rebuilt from the positions every step; gives
 *                             Barnes-Hut its aggregates
 *
 * Integration is the leapfrog scheme in its kick-drift-kick form (also
 * called velocity Verlet):
 *
 *     v += a(x) * dt/2        half kick with the current accelerations
 *     x += v * dt             drift
 *     a  = forces(x)          one force evaluation at the new positions
 *     v += a * dt/2           half kick with the new accelerations
 *
 * It is second-order accurate and symplectic: it does not conserve energy
 * exactly, but the error oscillates within a bound instead of growing, so
 * orbits neither spiral inward nor outward over thousands of periods. Plain
 * Euler integration (x += v dt; v += a dt) gains energy every step and its
 * orbits visibly unwind. The accelerations computed at the end of one step
 * are reused as the first half kick of the next, so a step costs one force
 * evaluation.
 *
 * This is Newtonian gravity with a softening length. The black hole is just
 * a very massive body here; nothing in this class is general relativity.
 */
public final class GravitySim {

    /** How the accelerations are computed. */
    public enum Method {
        BARNES_HUT("barnes-hut"),
        DIRECT("direct");

        public final String label;

        Method(String label) {
            this.label = label;
        }
    }

    public final ArrayList<Body> bodies = new ArrayList<>();
    public final HashMap<Integer, Body> byId = new HashMap<>();
    public final QuadTree tree = new QuadTree();
    public final BarnesHut barnesHut = new BarnesHut();

    /** Gravitational constant in simulation units. The dream eases this up and down ("gravity shift"). */
    public double g = 1.0;
    /** Softening length; see {@link Gravity}. */
    public final double softening;
    public Method method = Method.BARNES_HUT;

    /** Interactions evaluated by the most recent force evaluation. */
    public long lastInteractions;
    /** Tree nodes visited by the most recent Barnes-Hut evaluation (0 for the direct method). */
    public long lastNodeVisits;
    /** Force evaluations since the simulation began. */
    public long forceEvaluations;
    /** Lookups made in the id -> body hash map. */
    public long mapLookups;
    /** Id of the body whose Barnes-Hut evaluation is recorded for the inspector, or -1. */
    public int traceId = -1;

    private int nextId = 1;
    /** True when bodies were added or removed, or parameters changed, since the last force evaluation. */
    private boolean stale = true;

    // Scratch arrays handed to the tree and the force kernels; they grow, they are never reallocated per step.
    private double[] px = new double[64];
    private double[] py = new double[64];
    private double[] pm = new double[64];
    private double[] ax = new double[64];
    private double[] ay = new double[64];

    public GravitySim(double softening) {
        this.softening = softening;
    }

    // ------------------------------------------------------------- population

    /** Creates a body, appends it to the list and registers it in the hash map. O(1). */
    public Body add(BodyKind kind, double x, double y, double vx, double vy, double mass, double radius, int color) {
        Body b = new Body(nextId++, kind);
        b.x = x;
        b.y = y;
        b.vx = vx;
        b.vy = vy;
        b.mass = mass;
        b.radius = radius;
        b.color = color;
        b.index = bodies.size();
        bodies.add(b);
        byId.put(b.id, b);
        stale = true;
        return b;
    }

    /** Looks a body up by id through the hash map. O(1) expected. Returns null if it no longer exists. */
    public Body find(int id) {
        mapLookups++;
        return byId.get(id);
    }

    /**
     * Removes every body marked dead from both the list and the map. The
     * list is compacted in place in one pass, keeping the survivors' order,
     * so this is O(n) however many bodies died.
     *
     * @return the number removed
     */
    public int removeDead() {
        int kept = 0;
        int n = bodies.size();
        for (int i = 0; i < n; i++) {
            Body b = bodies.get(i);
            if (b.dead) {
                byId.remove(b.id);
            } else {
                b.index = kept;
                bodies.set(kept++, b);
            }
        }
        for (int i = n - 1; i >= kept; i--) {
            bodies.remove(i);
        }
        if (kept != n) {
            stale = true;
        }
        return n - kept;
    }

    public int size() {
        return bodies.size();
    }

    /** Marks the stored accelerations as out of date (after changing a mass, theta or the method). */
    public void invalidate() {
        stale = true;
    }

    // -------------------------------------------------------------- stepping

    /** Advances every body by one kick-drift-kick step of length dt. */
    public void step(double dt) {
        if (stale) {
            computeForces();
        }
        double half = dt * 0.5;
        int n = bodies.size();
        for (int i = 0; i < n; i++) {
            Body b = bodies.get(i);
            b.vx += b.ax * half;
            b.vy += b.ay * half;
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            b.age += dt;
        }
        computeForces();
        for (int i = 0; i < n; i++) {
            Body b = bodies.get(i);
            b.vx += b.ax * half;
            b.vy += b.ay * half;
        }
    }

    /**
     * Brings the tree and the accelerations up to date if the population
     * changed after the last step, so that readers (the painter, the
     * inspectors) always see a tree that matches the body list.
     */
    public void refresh() {
        if (stale) {
            computeForces();
        }
    }

    /**
     * One force evaluation: copy positions and masses into the scratch
     * arrays, rebuild the quadtree, then fill in every body's acceleration
     * by the chosen method. The tree is rebuilt in both modes (it is cheap,
     * and the inspector draws it), but only Barnes-Hut reads it for forces.
     */
    public void computeForces() {
        int n = bodies.size();
        ensureCapacity(n);
        for (int i = 0; i < n; i++) {
            Body b = bodies.get(i);
            b.index = i;
            px[i] = b.x;
            py[i] = b.y;
            pm[i] = b.mass;
        }
        tree.build(px, py, pm, n);
        double eps2 = softening * softening;
        if (method == Method.BARNES_HUT) {
            Body traced = traceId < 0 ? null : find(traceId);
            barnesHut.setTraceBody(traced == null ? -1 : traced.index);
            lastInteractions = barnesHut.accelerations(tree, px, py, pm, n, g, eps2, ax, ay);
            lastNodeVisits = barnesHut.nodeVisits;
        } else {
            barnesHut.setTraceBody(-1);
            barnesHut.clearTrace();
            lastInteractions = Gravity.direct(px, py, pm, n, g, eps2, ax, ay);
            lastNodeVisits = 0;
        }
        for (int i = 0; i < n; i++) {
            Body b = bodies.get(i);
            b.ax = ax[i];
            b.ay = ay[i];
        }
        forceEvaluations++;
        stale = false;
    }

    private void ensureCapacity(int n) {
        if (px.length < n) {
            int size = Math.max(n, px.length * 2);
            px = new double[size];
            py = new double[size];
            pm = new double[size];
            ax = new double[size];
            ay = new double[size];
        }
    }

    // ------------------------------------------------------------ diagnostics

    /** Kinetic plus (softened) potential energy of all bodies. O(n^2): for tests and on-demand statistics only. */
    public double totalEnergy() {
        int n = bodies.size();
        double[] x = new double[n];
        double[] y = new double[n];
        double[] m = new double[n];
        double[] vx = new double[n];
        double[] vy = new double[n];
        for (int i = 0; i < n; i++) {
            Body b = bodies.get(i);
            x[i] = b.x;
            y[i] = b.y;
            m[i] = b.mass;
            vx[i] = b.vx;
            vy[i] = b.vy;
        }
        return Gravity.kineticEnergy(vx, vy, m, n) + Gravity.potentialEnergy(x, y, m, n, g, softening * softening);
    }

    /** n * (n - 1): the interactions a direct evaluation of the current population costs. */
    public long directPairs() {
        long n = bodies.size();
        return n * (n - 1);
    }

    /** Copies positions and masses into fresh arrays {x, y, mass} (for the benchmark and the laboratory). */
    public double[][] snapshot() {
        int n = bodies.size();
        double[][] copy = new double[3][n];
        for (int i = 0; i < n; i++) {
            Body b = bodies.get(i);
            copy[0][i] = b.x;
            copy[1][i] = b.y;
            copy[2][i] = b.mass;
        }
        return copy;
    }
}
