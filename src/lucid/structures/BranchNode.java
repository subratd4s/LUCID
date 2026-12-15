package lucid.structures;

import java.util.ArrayList;
import java.util.List;

/**
 * One branch of a recursively grown tree, and at the same time one node of a
 * tree data structure: it knows its parent, owns a list of children, and
 * stores its geometry relative to the parent (an angle and a length).
 *
 * World positions are never stored independently. {@link #pose} walks down
 * the hierarchy and derives every branch's end points from its parent's, so
 * bending one branch carries its whole subtree with it - which is exactly how
 * the wind moves the twigs and leaves while the trunk stands still.
 *
 * Units: x in screen cells, y in half-rows ("square units", a terminal cell
 * being twice as tall as wide), y growing downward. Angle 0 points straight
 * up; positive angles lean to the right.
 */
public final class BranchNode {
    public final BranchNode parent;
    public final List<BranchNode> children = new ArrayList<>(3);

    /** Angle relative to the parent branch (relative to "straight up" for the root). */
    public final double restAngle;
    public final double length;
    /** Width of the branch in cells, at its far end. */
    public final double thickness;
    /** Recursion depth at which this branch was created; the trunk is 0. */
    public final int depth;
    /** Position in creation order: the n-th call of the recursive generator made this node. */
    public final int index;
    /** Per-branch random offset so no two branches sway in unison. */
    public final double phase;
    /** Size of the leaf cluster carried at the tip, in cells; 0 for a bare branch. */
    public double leaves;

    // Derived by pose(): absolute direction and end points.
    public double worldAngle;
    public double x0;
    public double y0;
    public double x1;
    public double y1;

    public BranchNode(BranchNode parent, double restAngle, double length, double thickness, int depth,
                      int index, double phase) {
        this.parent = parent;
        this.restAngle = restAngle;
        this.length = length;
        this.thickness = thickness;
        this.depth = depth;
        this.index = index;
        this.phase = phase;
        if (parent != null) {
            parent.children.add(this);
        }
    }

    public boolean isRoot() {
        return parent == null;
    }

    public boolean isLeaf() {
        return children.isEmpty();
    }

    /**
     * Recomputes this branch's absolute angle and end points from its parent's
     * and then does the same for every child: a pre-order traversal, O(n) for
     * a subtree of n branches.
     *
     * @param startX     where this branch begins (the parent's far end)
     * @param parentAngle absolute direction of the parent
     * @param time       simulation time, for the sway
     * @param wind       current wind; 0 gives the rest pose
     * @param stiffDepth branches at or above this depth do not bend at all
     */
    public void pose(double startX, double startY, double parentAngle, double time, double wind, int stiffDepth) {
        double sway = 0;
        if (depth >= stiffDepth) {
            // Deeper (thinner) branches bend more; a steady lean with the wind plus a slow oscillation.
            double flex = 0.009 * (depth - stiffDepth + 1);
            double strength = 0.35 + Math.abs(wind) * 0.55;
            sway = flex * (wind * 0.35 + strength * Math.sin(time * (0.9 + 0.13 * depth) + phase));
        }
        worldAngle = parentAngle + restAngle + sway;
        x0 = startX;
        y0 = startY;
        x1 = startX + Math.sin(worldAngle) * length;
        y1 = startY - Math.cos(worldAngle) * length;
        for (int i = 0; i < children.size(); i++) {
            children.get(i).pose(x1, y1, worldAngle, time, wind, stiffDepth);
        }
    }

    /** Number of nodes in this subtree, counted by recursion. */
    public int count() {
        int n = 1;
        for (int i = 0; i < children.size(); i++) {
            n += children.get(i).count();
        }
        return n;
    }

    /** Height of this subtree: the largest depth value found below (or at) this node. */
    public int deepest() {
        int d = depth;
        for (int i = 0; i < children.size(); i++) {
            d = Math.max(d, children.get(i).deepest());
        }
        return d;
    }
}
