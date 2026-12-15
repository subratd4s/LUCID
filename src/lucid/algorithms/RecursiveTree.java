package lucid.algorithms;

import java.util.ArrayList;
import java.util.List;
import lucid.structures.BranchNode;
import lucid.util.Rng;

/**
 * Grows a tree by recursion.
 *
 *   grow(parent, angle, length, thickness, depth):
 *       make one branch node under parent
 *       if the branch is too deep, too short, or the seed says stop:
 *           give it leaves and return                      (base case)
 *       for each of 1..n children:
 *           grow(node, angle + offset, length x r, thickness x t, depth + 1)
 *
 * Every call creates exactly one {@link BranchNode}, so the number of nodes
 * equals the number of calls, and the list {@link #nodes} - filled in the
 * order the calls happen - is the pre-order traversal of the finished tree.
 *
 * All variation comes from the seeded {@link Rng}: how many children a branch
 * has, their angles, how much shorter and thinner they are, when a branch
 * stops early and whether it carries leaves. The {@link Shape} only sets the
 * ranges those draws come from, which is what makes an oak look different
 * from a pine while both are produced by the same function.
 *
 * The base case has three triggers - depth, length and thickness - so thin
 * side boughs end quickly while a thick leader keeps climbing.
 *
 * Cost: one node per call, O(n) for a tree of n branches; the call stack is
 * never deeper than {@code shape.maxDepth + 1}.
 */
public final class RecursiveTree {

    /** The ranges a species draws its random decisions from. */
    public static final class Shape {
        public String name = "tree";
        /** Length of the trunk in square units (one unit is one cell wide, half a cell tall). */
        public double trunkLength = 8;
        /** Width of the trunk in cells. */
        public double trunkThickness = 2;
        public int maxDepth = 5;
        /** Branches may stop early from this depth on. */
        public int minDepth = 3;
        public double stopChance = 0.15;
        public int minChildren = 2;
        public int maxChildren = 3;
        /** Half-angle of the fan the children are spread over, in radians. */
        public double spread = 0.6;
        public double angleJitter = 0.18;
        /** Child length as a fraction of its parent's. */
        public double lengthRatio = 0.72;
        public double thicknessRatio = 0.62;
        /** A branch thinner than this (in cells) grows no further. */
        public double minThickness = 0.1;
        /** 0..1: how strongly children bend back toward vertical (negative values droop). */
        public double upward = 0.15;
        /** If true, one child continues the parent's line (a leader) and the others are side branches. */
        public boolean leader;
        /** Angle of side branches away from a leader, in radians. */
        public double sideAngle = 1.25;
        public double sideRatio = 0.55;
        /** Chance that a finished tip carries a leaf cluster. */
        public double leafDensity = 0.9;
        /** Radius of a leaf cluster in cells. */
        public double leafSize = 2.2;
        /** Lean of the trunk, radians. */
        public double lean;

        /** Returns a copy scaled to a different size, keeping the proportions. */
        public Shape scaled(double factor) {
            Shape s = copy();
            s.trunkLength *= factor;
            s.trunkThickness *= factor;
            s.minThickness *= factor;
            s.leafSize *= Math.sqrt(factor);
            return s;
        }

        public Shape copy() {
            Shape s = new Shape();
            s.name = name;
            s.trunkLength = trunkLength;
            s.trunkThickness = trunkThickness;
            s.maxDepth = maxDepth;
            s.minDepth = minDepth;
            s.stopChance = stopChance;
            s.minChildren = minChildren;
            s.maxChildren = maxChildren;
            s.spread = spread;
            s.angleJitter = angleJitter;
            s.lengthRatio = lengthRatio;
            s.thicknessRatio = thicknessRatio;
            s.minThickness = minThickness;
            s.upward = upward;
            s.leader = leader;
            s.sideAngle = sideAngle;
            s.sideRatio = sideRatio;
            s.leafDensity = leafDensity;
            s.leafSize = leafSize;
            s.lean = lean;
            return s;
        }

        /** Broad, round crown on a short trunk. */
        public static Shape oak() {
            Shape s = new Shape();
            s.name = "oak";
            s.trunkLength = 7.5;
            s.trunkThickness = 2.2;
            s.maxDepth = 5;
            s.minDepth = 3;
            s.stopChance = 0.12;
            s.minChildren = 2;
            s.maxChildren = 3;
            s.spread = 0.72;
            s.lengthRatio = 0.74;
            s.thicknessRatio = 0.6;
            s.upward = 0.1;
            s.leafDensity = 0.95;
            s.leafSize = 2.4;
            return s;
        }

        /** Tall spire: a straight leader with short, nearly horizontal side branches. */
        public static Shape pine() {
            Shape s = new Shape();
            s.name = "pine";
            s.trunkLength = 6.0;
            s.trunkThickness = 1.5;
            s.maxDepth = 6;
            s.minDepth = 5;
            s.stopChance = 0.1;
            s.minChildren = 3;
            s.maxChildren = 3;
            s.leader = true;
            s.sideAngle = 1.32;
            s.sideRatio = 0.42;
            s.minThickness = 0.36;
            s.lengthRatio = 0.8;
            s.thicknessRatio = 0.78;
            s.angleJitter = 0.1;
            s.upward = -0.08;
            s.leafDensity = 1.0;
            s.leafSize = 1.6;
            return s;
        }

        /** Slender and open: long trunk, narrow fan, few leaves. */
        public static Shape birch() {
            Shape s = new Shape();
            s.name = "birch";
            s.trunkLength = 11.0;
            s.trunkThickness = 1.2;
            s.maxDepth = 4;
            s.minDepth = 3;
            s.stopChance = 0.2;
            s.minChildren = 2;
            s.maxChildren = 2;
            s.spread = 0.42;
            s.lengthRatio = 0.68;
            s.thicknessRatio = 0.66;
            s.upward = 0.3;
            s.leafDensity = 0.75;
            s.leafSize = 1.9;
            return s;
        }

        /** A dead snag: crooked bare branches, no leaves. */
        public static Shape snag() {
            Shape s = new Shape();
            s.name = "snag";
            s.trunkLength = 8.0;
            s.trunkThickness = 1.6;
            s.maxDepth = 4;
            s.minDepth = 2;
            s.stopChance = 0.3;
            s.minChildren = 2;
            s.maxChildren = 2;
            s.spread = 0.85;
            s.angleJitter = 0.35;
            s.lengthRatio = 0.66;
            s.thicknessRatio = 0.6;
            s.upward = 0.05;
            s.leafDensity = 0.0;
            return s;
        }

        /** The great old tree: thick, wide, deep, heavy with leaves. */
        public static Shape ancient() {
            Shape s = new Shape();
            s.name = "ancient oak";
            s.trunkLength = 9.0;
            s.trunkThickness = 4.2;
            s.maxDepth = 6;
            s.minDepth = 4;
            s.stopChance = 0.1;
            s.minChildren = 2;
            s.maxChildren = 3;
            s.spread = 0.86;
            s.angleJitter = 0.22;
            s.lengthRatio = 0.76;
            s.thicknessRatio = 0.58;
            s.upward = 0.06;
            s.leafDensity = 0.95;
            s.leafSize = 2.8;
            return s;
        }
    }

    public final Shape shape;
    public final BranchNode root;
    /** Every node in creation order (the order of the recursive calls, which is pre-order). */
    public final List<BranchNode> nodes = new ArrayList<>();
    /** Calls of {@link #grow} made while building this tree. */
    public int recursiveCalls;
    /** Largest depth any node reached. */
    public int maxDepth;
    /** Nodes that carry a leaf cluster. */
    public int leafNodes;

    private final Rng rng;
    private static final double MIN_LENGTH = 0.9;

    private RecursiveTree(Shape shape, Rng rng) {
        this.shape = shape;
        this.rng = rng;
        this.root = grow(null, shape.lean + rng.range(-0.06, 0.06), shape.trunkLength * rng.range(0.9, 1.12),
            shape.trunkThickness, 0);
    }

    /** Grows one tree. Different {@code rng} states give different trees of the same species. */
    public static RecursiveTree grow(Shape shape, Rng rng) {
        return new RecursiveTree(shape, rng);
    }

    /**
     * The recursive step. {@code angle} is the absolute direction of the new
     * branch (0 = up); the node stores it relative to its parent.
     */
    private BranchNode grow(BranchNode parent, double angle, double length, double thickness, int depth) {
        recursiveCalls++;
        double parentAngle = parent == null ? 0 : absoluteAngle(parent);
        BranchNode node = new BranchNode(parent, angle - parentAngle, length, thickness, depth, nodes.size(),
            rng.range(0, Math.PI * 2));
        nodes.add(node);
        maxDepth = Math.max(maxDepth, depth);

        // Base case: deep enough, too short to matter, or the seed ends this branch early.
        boolean stop = depth >= shape.maxDepth || length * shape.lengthRatio < MIN_LENGTH
            || thickness < shape.minThickness
            || (depth >= shape.minDepth && rng.chance(shape.stopChance));
        if (stop) {
            giveLeaves(node, shape.leafDensity);
            return node;
        }
        // Twigs near the outside carry a few extra leaves so the crown has no holes.
        if (depth >= shape.maxDepth - 1) {
            giveLeaves(node, shape.leafDensity * 0.6);
        }

        int children = rng.rangeInt(shape.minChildren, shape.maxChildren);
        if (shape.leader) {
            // One child carries on along the parent's line; the others leave to alternate sides
            // as much thinner boughs, which is why they run out (thickness base case) after a level or two.
            double onward = angle - angle * shape.upward + rng.range(-shape.angleJitter, shape.angleJitter) * 0.5;
            grow(node, onward, length * shape.lengthRatio * rng.range(0.9, 1.1),
                thickness * shape.thicknessRatio, depth + 1);
            for (int i = 1; i < children; i++) {
                double side = (i % 2 == 1) ? 1 : -1;
                double a = angle + side * (shape.sideAngle + rng.range(-shape.angleJitter, shape.angleJitter));
                grow(node, a, length * shape.sideRatio * (1.6 - 0.16 * depth) * rng.range(0.85, 1.15),
                    thickness * 0.3, depth + 1);
            }
        } else {
            for (int i = 0; i < children; i++) {
                double fan = children == 1 ? 0 : ((double) i / (children - 1) - 0.5) * 2;
                double a = angle + fan * shape.spread + rng.range(-shape.angleJitter, shape.angleJitter);
                a -= a * shape.upward; // pull toward vertical
                grow(node, a, length * shape.lengthRatio * rng.range(0.78, 1.14),
                    thickness * shape.thicknessRatio * rng.range(0.9, 1.08), depth + 1);
            }
        }
        return node;
    }

    private void giveLeaves(BranchNode node, double chance) {
        if (node.leaves <= 0 && chance > 0 && rng.chance(chance)) {
            node.leaves = shape.leafSize * rng.range(0.75, 1.2);
            leafNodes++;
        }
    }

    /** Sum of the relative angles from the root down to {@code node}. */
    private static double absoluteAngle(BranchNode node) {
        double a = 0;
        for (BranchNode n = node; n != null; n = n.parent) {
            a += n.restAngle;
        }
        return a;
    }

    /** Shortest child branch worth growing: a call whose children would be shorter stops (a base case). */
    public static double minLength() {
        return MIN_LENGTH;
    }

    public int nodeCount() {
        return nodes.size();
    }

    /** Number of nodes at each depth, 0..maxDepth. */
    public int[] nodesPerDepth() {
        int[] counts = new int[maxDepth + 1];
        for (BranchNode n : nodes) {
            counts[n.depth]++;
        }
        return counts;
    }

    /**
     * Places the tree with its base at (x, y) and recomputes every branch's
     * end points down the hierarchy. With {@code wind} = 0 this is the rest pose.
     */
    public void pose(double baseX, double baseY, double time, double wind) {
        root.pose(baseX, baseY, 0, time, wind, 2);
    }
}
