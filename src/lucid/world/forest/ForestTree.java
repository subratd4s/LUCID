package lucid.world.forest;

import lucid.algorithms.RecursiveTree;
import lucid.structures.BranchNode;

/**
 * One tree standing in the forest: the recursively grown branch hierarchy
 * plus where it stands and which depth layer it belongs to.
 */
public final class ForestTree {
    /** Depth layers, far to near. The hero is the one great tree of the middle layer. */
    public enum Layer { FAR, MID, HERO, NEAR }

    public final RecursiveTree tree;
    public final Layer layer;
    /** Base of the trunk: x in cells, y in half-rows. */
    public final double baseX;
    public final double baseY;
    /** Grid row the tree stands on, or -1 if it stands outside the navigation grid. */
    public final int gridRow;
    /** First and last grid column covered by the trunk and roots (blocked cells). */
    public int footLeft;
    public int footRight;
    /** 0..1, used by the far layer: 0 is the most distant and palest. */
    public final double tone;

    // Bounds of the rest pose, in cells / screen rows.
    public double minX;
    public double maxX;
    public double topY;
    /** Centre of the leaf mass in the rest pose (cells, half-rows). */
    public double crownX;
    public double crownY;

    public ForestTree(RecursiveTree tree, Layer layer, double baseX, double baseY, int gridRow, double tone) {
        this.tree = tree;
        this.layer = layer;
        this.baseX = baseX;
        this.baseY = baseY;
        this.gridRow = gridRow;
        this.tone = tone;
        pose(0, 0);
        measure();
    }

    /** Recomputes all branch end points for the given moment (recursion down the hierarchy). */
    public void pose(double time, double wind) {
        tree.pose(baseX, baseY, time, wind);
    }

    private void measure() {
        minX = baseX;
        maxX = baseX;
        topY = baseY;
        double sx = 0;
        double sy = 0;
        int leaves = 0;
        for (BranchNode n : tree.nodes) {
            minX = Math.min(minX, n.x1);
            maxX = Math.max(maxX, n.x1);
            topY = Math.min(topY, n.y1);
            if (n.leaves > 0) {
                sx += n.x1;
                sy += n.y1;
                leaves++;
            }
        }
        if (leaves > 0) {
            crownX = sx / leaves;
            crownY = sy / leaves;
        } else {
            crownX = baseX;
            crownY = (baseY + topY) / 2;
        }
    }

    /** Height of the rest pose in half-rows. */
    public double heightUnits() {
        return baseY - topY;
    }

    public String species() {
        return tree.shape.name;
    }
}
