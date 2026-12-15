package lucid.inspector.forest;

import java.util.List;
import java.util.Locale;
import lucid.algorithms.RecursiveTree;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Overlay;
import lucid.math.MathUtil;
import lucid.rendering.Palette;
import lucid.structures.BranchNode;
import lucid.world.forest.ForestTree;
import lucid.world.forest.SilentForest;

/**
 * Tree structure. Highlights one tree and draws the parent-to-child links of
 * its real {@link BranchNode}s, marks the root, and walks a probe from one
 * branch tip back to the root by following parent references.
 */
public final class TreeInspector implements ConceptInspector {
    private static final int[] DEPTH_COLORS = {Palette.UI_ACCENT, Palette.UI_HILITE, Palette.UI_LINK,
        Palette.UI_TEXT, Palette.UI_HILITE, Palette.UI_LINK, Palette.UI_DIM, Palette.UI_DIM};
    private final SilentForest world;

    public TreeInspector(SilentForest world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.TREE;
    }

    static int col(BranchNode n) {
        return (int) Math.floor(n.x1);
    }

    static int row(BranchNode n) {
        return (int) Math.floor(n.y1 / SilentForest.ASPECT);
    }

    static int startCol(BranchNode n) {
        return (int) Math.floor(n.x0);
    }

    static int startRow(BranchNode n) {
        return (int) Math.floor(n.y0 / SilentForest.ASPECT);
    }

    /** Where a tree's label points: a visible spot high on its trunk. */
    static int[] anchor(SilentForest world, ForestTree t) {
        BranchNode root = t.tree.root;
        int x = MathUtil.clamp(col(root), 1, world.width - 2);
        int y = MathUtil.clamp(row(root), 3, world.height - 2);
        return new int[] {x, y};
    }

    /** The node the probe currently sits on; it moves to another branch tip every few seconds. */
    private BranchNode probe(RecursiveTree tree) {
        int n = tree.nodeCount();
        int start = (int) ((long) (world.time() / 3.0) * 37 % n);
        for (int i = 0; i < n; i++) {
            BranchNode node = tree.nodes.get((start + i) % n);
            if (node.isLeaf()) {
                return node;
            }
        }
        return tree.root;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        ForestTree t = world.selectedTreeObject();
        RecursiveTree tree = t.tree;
        int[] at = anchor(world, t);
        o.label(Concept.TREE, at[0], at[1], focused
            ? "RECURSIVE TREE  depth " + tree.maxDepth + "  nodes " + tree.nodeCount() : "RECURSIVE TREE");
        if (!focused) {
            return;
        }
        // Every parent -> child link, coloured by the child's depth.
        for (BranchNode n : tree.nodes) {
            int color = DEPTH_COLORS[Math.min(n.depth, DEPTH_COLORS.length - 1)];
            o.link(startCol(n), startRow(n), col(n), row(n), '·', color);
            if (!n.isRoot()) {
                o.mark(col(n), row(n), n.isLeaf() ? '○' : (char) ('0' + Math.min(9, n.depth)), color);
            }
        }
        // The probe: follow parent references from a tip all the way down to the root.
        for (BranchNode n = probe(tree); n != null; n = n.parent) {
            o.highlight(col(n), row(n), 0x4A3A12);
        }
        BranchNode root = tree.root;
        o.text(startCol(root) - 2, Math.min(world.height - 1, startRow(root)), "ROOT", Palette.UI_BG,
            Palette.UI_ACCENT);
    }

    @Override
    public void describe(List<String> lines) {
        ForestTree t = world.selectedTreeObject();
        RecursiveTree tree = t.tree;
        int leaves = 0;
        int widest = 0;
        for (BranchNode n : tree.nodes) {
            if (n.isLeaf()) {
                leaves++;
            }
            widest = Math.max(widest, n.children.size());
        }
        lines.add("#TREE INSPECTOR");
        lines.add("Tree " + (world.selectedTree + 1) + " of " + world.standing.size() + ": " + t.species()
            + "   ('next')");
        lines.add("Root            node 0, the trunk");
        lines.add("Nodes           " + tree.nodeCount());
        lines.add("Height          " + tree.maxDepth + "  (deepest node)");
        lines.add("Leaf nodes      " + leaves + "  (no children)");
        lines.add("Most children   " + widest);
        lines.add("");
        lines.add("#Nodes at each depth");
        int[] per = tree.nodesPerDepth();
        StringBuilder sb = new StringBuilder();
        for (int d = 0; d < per.length; d++) {
            sb.append('d').append(d).append(':').append(per[d]).append(' ');
            if (sb.length() > 30 || d == per.length - 1) {
                lines.add(sb.toString().trim());
                sb.setLength(0);
            }
        }
        lines.add("");
        lines.add("#Probe: tip to root by .parent");
        sb.setLength(0);
        int hops = 0;
        for (BranchNode n = probe(tree); n != null; n = n.parent) {
            sb.append(n.index).append(n.parent == null ? "" : " > ");
            hops++;
        }
        lines.add(sb.toString());
        lines.add("~" + (hops - 1) + " hops = that tip's depth. A node");
        lines.add("~stores parent, children[] and its");
        lines.add("~angle and length relative to the");
        lines.add("~parent; positions are derived.");
    }

    @Override
    public boolean explain(List<String> lines) {
        ForestTree t = world.selectedTreeObject();
        RecursiveTree tree = t.tree;
        int leaves = 0;
        for (BranchNode n : tree.nodes) {
            if (n.isLeaf()) {
                leaves++;
            }
        }
        lines.add("#TREE  ->  tree " + (world.selectedTree + 1) + " of " + world.standing.size() + ", " + t.species());
        lines.add(tree.nodeCount() + " BranchNodes, trunk as root, " + leaves + " leaf nodes, height "
            + tree.maxDepth + ". A node keeps its parent, children, and angle and length relative to the parent.");
        lines.add("Each frame pose() walks down from the root, deriving each branch's end from its parent's, so a"
            + " bent branch carries its subtree.");
        lines.add(String.format(Locale.ROOT, "Wind %.2f: trunk and depth-1 boughs are stiff; from depth 2"
            + " down branches sway, deeper ones more.", world.atmosphere.wind));
        // The probe tip: its bend at its own joint, and how far from rest all the inherited bends have carried it.
        BranchNode tip = probe(tree);
        double own = tip.worldAngle - tip.restAngle - (tip.parent == null ? 0 : tip.parent.worldAngle);
        BranchNode[] chain = new BranchNode[tip.depth + 1];
        int k = 0;
        for (BranchNode n = tip; n != null && k < chain.length; n = n.parent) {
            chain[k++] = n;
        }
        double angle = 0;
        double rx = tree.root.x0;
        double ry = tree.root.y0;
        for (int i = k - 1; i >= 0; i--) {
            angle += chain[i].restAngle;
            rx += Math.sin(angle) * chain[i].length;
            ry -= Math.cos(angle) * chain[i].length;
        }
        double dx = tip.x1 - rx;
        double dy = (tip.y1 - ry) / SilentForest.ASPECT;
        lines.add(String.format(Locale.ROOT, "Probe tip node %d (depth %d) bends %+.1f deg at its joint and"
            + " sits %.2f cells off rest, adding its %d ancestors' bends.", tip.index, tip.depth,
            Math.toDegrees(own), Math.sqrt(dx * dx + dy * dy), tip.depth));
        lines.add("~The probe hops to another tip every 3 s.");
        return true;
    }

    @Override
    public String next() {
        world.selectedTree = (world.selectedTree + 1) % world.standing.size();
        ForestTree t = world.selectedTreeObject();
        return "tree " + (world.selectedTree + 1) + " of " + world.standing.size() + ": " + t.species() + ", "
            + t.tree.nodeCount() + " nodes";
    }
}
