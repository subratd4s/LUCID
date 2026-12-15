package lucid.algorithms;

import java.util.Arrays;
import lucid.structures.QuadTree;

/**
 * The Barnes-Hut approximation of gravity (Barnes and Hut, 1986).
 *
 * Summing the pull of every body on every other body costs n * (n - 1)
 * interactions. Barnes-Hut observes that a distant group of bodies pulls
 * almost exactly like one body with the group's total mass placed at the
 * group's centre of mass. A quadtree already knows those two numbers for
 * every square, so for each body we walk the tree from the root and ask of
 * each node:
 *
 *     size of the node's square
 *     ------------------------------------  <  theta ?
 *     distance to the node's centre of mass
 *
 *   yes  the node is small and far: use it as ONE interaction and stop there
 *   no   the node is too close or too big: open it and ask its children
 *
 * theta is the "opening angle". theta = 0 never accepts a node and gives the
 * direct sum exactly; larger theta accepts more and is faster but less
 * accurate. Around 0.5 to 0.7 is the usual compromise.
 *
 * Cost: for bodies that are reasonably spread out and a fixed theta, each
 * body interacts with about O(log n) nodes, so one evaluation is typically
 * about O(n log n). That is a typical figure, not a guarantee: the tree must
 * also be built, and for small n or tiny theta the direct sum can be faster.
 * This class counts what it actually did ({@link #interactions},
 * {@link #nodeVisits}) so the claim can be checked against measurement.
 *
 * One safeguard beyond the textbook rule: a node whose square contains the
 * body being evaluated is always opened, because its aggregate would include
 * the body itself (this matters for theta above about 0.7).
 */
public final class BarnesHut {
    /** Opening angle. See the class comment. */
    public double theta = 0.6;

    /** Body-node and body-body interactions in the last {@link #accelerations} call. */
    public long interactions;
    /** Tree nodes looked at in the last {@link #accelerations} call. */
    public long nodeVisits;

    // --- the record of one body's evaluation, kept for the inspector ---
    private int traceBody = -1;
    private boolean tracing;
    private QuadTree.Node[] accepted = new QuadTree.Node[64];
    private int acceptedCount;
    private QuadTree.Node[] opened = new QuadTree.Node[64];
    private int openedCount;
    private int[] directBodies = new int[64];
    private int directCount;
    private long traceInteractions;
    private long traceVisits;

    // --- the body currently being evaluated (fields, so the recursion passes nothing) ---
    private QuadTree tree;
    private double[] xs;
    private double[] ys;
    private double[] ms;
    private int self;
    private double selfX;
    private double selfY;
    private double theta2;
    private double eps2;
    private double sumX;
    private double sumY;

    /**
     * Computes the acceleration of every body from the tree. The tree must
     * have been built from the same arrays. Overwrites ax, ay for 0..n-1.
     *
     * @return the number of interactions evaluated (also left in {@link #interactions})
     */
    public long accelerations(QuadTree quadTree, double[] x, double[] y, double[] mass, int n,
                              double g, double softening2, double[] ax, double[] ay) {
        interactions = 0;
        nodeVisits = 0;
        clearTrace();
        for (int i = 0; i < n; i++) {
            long before = interactions;
            long visitsBefore = nodeVisits;
            tracing = i == traceBody;
            evaluate(quadTree, x, y, mass, i, softening2);
            ax[i] = g * sumX;
            ay[i] = g * sumY;
            if (tracing) {
                traceInteractions = interactions - before;
                traceVisits = nodeVisits - visitsBefore;
                tracing = false;
            }
        }
        return interactions;
    }

    /**
     * The (unscaled, G = 1) pull on a single body, left in {@link #lastX} and
     * {@link #lastY}. Counters keep accumulating.
     */
    public void evaluate(QuadTree quadTree, double[] x, double[] y, double[] mass, int i, double softening2) {
        tree = quadTree;
        xs = x;
        ys = y;
        ms = mass;
        self = i;
        selfX = x[i];
        selfY = y[i];
        theta2 = theta * theta;
        eps2 = softening2;
        sumX = 0;
        sumY = 0;
        walk(quadTree.root());
        // Bodies the tree refused (outside its root square) are summed one by one.
        for (int k = 0; k < quadTree.outsideCount(); k++) {
            int j = quadTree.outside(k);
            if (j != i) {
                pull(xs[j], ys[j], ms[j]);
                interactions++;
            }
        }
    }

    public double lastX() {
        return sumX;
    }

    public double lastY() {
        return sumY;
    }

    /** The recursive tree walk for the current body. Depth is bounded by the tree's maximum depth. */
    private void walk(QuadTree.Node node) {
        nodeVisits++;
        if (node.count == 0) {
            return; // an empty leaf pulls on nobody
        }
        if (node.isLeaf()) {
            // One body, or a short chain of bodies sharing a maximum-depth leaf: exact pair forces.
            for (int j = node.body; j >= 0; j = tree.nextInLeaf(j)) {
                if (j != self) {
                    pull(xs[j], ys[j], ms[j]);
                    interactions++;
                    if (tracing) {
                        recordDirect(j);
                    }
                }
            }
            return;
        }
        double dx = node.comX - selfX;
        double dy = node.comY - selfY;
        double d2 = dx * dx + dy * dy;
        double size = node.half * 2;
        // size / distance < theta, written without the square root or the division.
        if (size * size < theta2 * d2 && !node.contains(selfX, selfY)) {
            pull(node.comX, node.comY, node.mass);
            interactions++;
            if (tracing) {
                accepted = record(accepted, acceptedCount++, node);
            }
            return;
        }
        if (tracing) {
            opened = record(opened, openedCount++, node);
        }
        if (node.nw != null) {
            walk(node.nw);
        }
        if (node.ne != null) {
            walk(node.ne);
        }
        if (node.sw != null) {
            walk(node.sw);
        }
        if (node.se != null) {
            walk(node.se);
        }
    }

    /** Adds the softened pull of a point mass at (px, py) to the running sum. */
    private void pull(double px, double py, double m) {
        double dx = px - selfX;
        double dy = py - selfY;
        double d2 = dx * dx + dy * dy + eps2;
        double inv = 1.0 / Math.sqrt(d2);
        double f = m * inv * inv * inv;
        sumX += dx * f;
        sumY += dy * f;
    }

    // ------------------------------------------------------------------ trace

    /**
     * Asks the next {@link #accelerations} call to remember how it treated
     * body {@code index}: which nodes it used whole, which it opened and
     * which bodies it summed individually. -1 switches the record off.
     */
    public void setTraceBody(int index) {
        traceBody = index;
    }

    public int traceBody() {
        return traceBody;
    }

    public void clearTrace() {
        Arrays.fill(accepted, 0, acceptedCount, null);
        Arrays.fill(opened, 0, openedCount, null);
        acceptedCount = 0;
        openedCount = 0;
        directCount = 0;
        traceInteractions = 0;
        traceVisits = 0;
    }

    /** Nodes used as a single aggregate mass for the traced body. */
    public int acceptedCount() {
        return acceptedCount;
    }

    public QuadTree.Node accepted(int k) {
        return accepted[k];
    }

    /** Nodes that failed the theta test for the traced body and were opened. */
    public int openedCount() {
        return openedCount;
    }

    public QuadTree.Node opened(int k) {
        return opened[k];
    }

    /** Individual bodies (leaves) the traced body interacted with one to one. */
    public int directCount() {
        return directCount;
    }

    public int directBody(int k) {
        return directBodies[k];
    }

    public long traceInteractions() {
        return traceInteractions;
    }

    public long traceVisits() {
        return traceVisits;
    }

    private static QuadTree.Node[] record(QuadTree.Node[] list, int at, QuadTree.Node node) {
        if (at == list.length) {
            list = Arrays.copyOf(list, at * 2);
        }
        list[at] = node;
        return list;
    }

    private void recordDirect(int j) {
        if (directCount == directBodies.length) {
            directBodies = Arrays.copyOf(directBodies, directCount * 2);
        }
        directBodies[directCount++] = j;
    }
}
