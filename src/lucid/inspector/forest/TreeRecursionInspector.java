package lucid.inspector.forest;

import java.util.List;
import lucid.algorithms.RecursiveTree;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Lab;
import lucid.inspector.Overlay;
import lucid.rendering.Palette;
import lucid.structures.BranchNode;
import lucid.world.forest.ForestTree;
import lucid.world.forest.SilentForest;

/**
 * Recursion. Shows the selected tree as the recursion that produced it.
 * Left alone, it reveals the tree one depth level at a time. In the
 * laboratory it replays the recorded calls of {@code RecursiveTree.grow} in
 * the order they happened, one call (= one node) per step.
 */
public final class TreeRecursionInspector implements ConceptInspector {
    private final SilentForest world;
    private boolean labOn;
    private int revealed;
    private ForestTree labTree;

    private final Lab lab = new Lab() {
        @Override
        public void reset() {
            labTree = world.selectedTreeObject();
            revealed = 0;
        }

        @Override
        public boolean step() {
            if (labTree == null) {
                reset();
            }
            if (revealed >= labTree.tree.nodeCount()) {
                return false;
            }
            revealed++;
            return true;
        }

        @Override
        public boolean finished() {
            return labTree != null && revealed >= labTree.tree.nodeCount();
        }

        @Override
        public long operations() {
            return revealed;
        }

        @Override
        public String status() {
            if (labTree == null || revealed == 0) {
                return "recursion: no call made yet";
            }
            BranchNode n = labTree.tree.nodes.get(revealed - 1);
            return "call " + revealed + " of " + labTree.tree.nodeCount() + ": grow(depth " + n.depth + ") made node "
                + n.index + (n.parent == null ? " (root)" : " under node " + n.parent.index);
        }
    };

    public TreeRecursionInspector(SilentForest world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.RECURSION;
    }

    @Override
    public boolean overview() {
        return false;
    }

    @Override
    public Lab lab() {
        return lab;
    }

    @Override
    public void labMode(boolean on) {
        labOn = on;
        if (on) {
            lab.reset();
        }
    }

    private ForestTree tree() {
        if (labOn && labTree != null) {
            return labTree;
        }
        return world.selectedTreeObject();
    }

    /** Depth level shown when the laboratory is off: climbs one level every 1.4 s, then starts over. */
    private int shownDepth(RecursiveTree tree) {
        return (int) (world.time() / 1.4) % (tree.maxDepth + 2);
    }

    private boolean shown(RecursiveTree tree, BranchNode n) {
        return labOn ? n.index < revealed : n.depth <= shownDepth(tree);
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        ForestTree t = tree();
        RecursiveTree tree = t.tree;
        int[] at = TreeInspector.anchor(world, t);
        String text = "RECURSION";
        if (focused) {
            text = labOn ? "RECURSION  call " + revealed + " of " + tree.recursiveCalls
                : "RECURSION  depth " + Math.min(tree.maxDepth, shownDepth(tree)) + " of " + tree.maxDepth;
        }
        o.label(Concept.RECURSION, at[0], at[1], text);
        if (!focused) {
            return;
        }
        BranchNode newest = labOn && revealed > 0 ? tree.nodes.get(revealed - 1) : null;
        for (BranchNode n : tree.nodes) {
            if (!shown(tree, n)) {
                continue;
            }
            boolean fresh = labOn ? n == newest : n.depth == shownDepth(tree);
            int color = fresh ? Palette.UI_HILITE : Palette.UI_ACCENT;
            o.link(TreeInspector.startCol(n), TreeInspector.startRow(n), TreeInspector.col(n), TreeInspector.row(n),
                '·', color);
            o.mark(TreeInspector.col(n), TreeInspector.row(n), fresh ? '○' : '•', color);
        }
        if (newest != null) {
            // The call stack at this moment is the chain of ancestors of the newest node.
            for (BranchNode n = newest; n != null; n = n.parent) {
                o.highlight(TreeInspector.col(n), TreeInspector.row(n), 0x4A3A12);
            }
        }
    }

    @Override
    public void describe(List<String> lines) {
        ForestTree t = tree();
        RecursiveTree tree = t.tree;
        lines.add("#RECURSION INSPECTOR");
        lines.add("RecursiveTree.grow, species " + t.species());
        lines.add("");
        lines.add("grow(parent, angle, len, thick, depth):");
        lines.add("  node = new BranchNode(parent, ...)");
        lines.add("  if depth, len or thick at limit:");
        lines.add("    give leaves; return     (base case)");
        lines.add("  for each of 1..n children:");
        lines.add("    grow(node, angle+a, len*r, .., d+1)");
        lines.add("");
        lines.add("Recursive calls  " + tree.recursiveCalls);
        lines.add("Nodes created    " + tree.nodeCount() + "  (one per call)");
        lines.add("Deepest call     " + tree.maxDepth + "  (limit " + tree.shape.maxDepth + ")");
        if (labOn) {
            lines.add("Replayed so far  " + revealed + " calls");
            if (revealed > 0) {
                BranchNode n = tree.nodes.get(revealed - 1);
                lines.add("Call stack now   " + (n.depth + 1) + " frames deep");
            }
            lines.add("~Calls replay in recorded (pre-order)");
            lines.add("~order; shaded = the live call stack.");
        } else {
            int d = Math.min(tree.maxDepth, shownDepth(tree));
            lines.add("Showing depth    0.." + d + " = " + countTo(tree, d) + " nodes");
            lines.add("~Children 2-3 per call: about b^d nodes");
            lines.add("~at depth d. 'lab' replays call by call.");
        }
    }

    private static int countTo(RecursiveTree tree, int depth) {
        int n = 0;
        for (BranchNode node : tree.nodes) {
            if (node.depth <= depth) {
                n++;
            }
        }
        return n;
    }

    @Override
    public String next() {
        world.selectedTree = (world.selectedTree + 1) % world.standing.size();
        if (labOn) {
            lab.reset();
        }
        ForestTree t = world.selectedTreeObject();
        return "tree " + (world.selectedTree + 1) + " of " + world.standing.size() + ": " + t.species() + ", "
            + t.tree.recursiveCalls + " calls";
    }
}
