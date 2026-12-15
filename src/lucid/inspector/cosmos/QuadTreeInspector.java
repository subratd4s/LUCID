package lucid.inspector.cosmos;

import java.util.List;
import java.util.Locale;
import lucid.algorithms.BarnesHut;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Lab;
import lucid.inspector.Overlay;
import lucid.rendering.Palette;
import lucid.structures.QuadTree;
import lucid.world.cosmos.Body;
import lucid.world.cosmos.CosmicVoid;
import lucid.world.cosmos.GravityBenchmark;
import lucid.world.cosmos.GravitySim;

/**
 * Quadtree and Barnes-Hut. Draws the squares of the live tree (the one the
 * simulation rebuilt on its last step) over the scene, and shows how the last
 * force evaluation treated the selected body: which squares were used whole,
 * as a single mass, and which bodies were summed one by one.
 *
 * The laboratory builds a second, private tree from a copy of the current
 * bodies, one insertion per step, so the subdivision can be watched.
 */
public final class QuadTreeInspector implements ConceptInspector {
    /** Squares smaller than this on screen are not outlined; the picture would turn to noise. */
    private static final double MIN_ROWS = 3.0;
    private static final int AGGREGATE_BG_A = 0x0F0D2A;
    private static final int AGGREGATE_BG_B = 0x1A1640;
    private static final int DIRECT_BG = 0x6A4A18;
    private static final int LINE = 0x4C4A86;
    private static final int LINE_DEEP = 0x34325E;

    private final CosmicVoid world;
    private final BuildLab lab = new BuildLab();
    private boolean labOn;

    public QuadTreeInspector(CosmicVoid world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.QUADTREE;
    }

    private int col(double worldX) {
        return (int) Math.floor(world.columnOf(worldX));
    }

    private int row(double worldY) {
        return (int) Math.floor(world.rowOf(worldY));
    }

    private boolean onScreen(int x, int y) {
        return x >= 0 && y >= 0 && x < world.width && y < world.height;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        QuadTree tree = labOn ? lab.tree : world.sim.tree;
        Body selected = world.selected();
        int sx = col(selected.x);
        int sy = row(selected.y);

        if (!focused) {
            // In the overview, point at a real dividing point of the tree rather than at a body.
            int[] at = visibleSplit(tree);
            if (at != null) {
                o.label(Concept.QUADTREE, at[0], at[1], "QUADTREE");
                o.mark(at[0], at[1], '┼', Palette.UI_LINK);
            } else if (onScreen(sx, sy)) {
                o.label(Concept.QUADTREE, sx, sy, "QUADTREE");
            }
            return;
        }

        if (labOn) {
            drawSplits(o, tree);
            lab.drawBodies(o);
            int[] at = lab.lastCell();
            if (at != null && onScreen(at[0], at[1])) {
                o.label(Concept.QUADTREE, at[0], at[1],
                    "QUADTREE LAB  " + lab.inserted() + "/" + lab.total() + " inserted, " + tree.nodeCount() + " nodes");
            }
            return;
        }

        BarnesHut bh = world.sim.barnesHut;
        boolean traced = world.sim.method == GravitySim.Method.BARNES_HUT && bh.traceBody() == selected.index;
        if (traced) {
            // Squares the selected body treated as one mass at their centre of mass.
            for (int k = 0; k < bh.acceptedCount(); k++) {
                QuadTree.Node node = bh.accepted(k);
                int bg = (node.depth & 1) == 0 ? AGGREGATE_BG_A : AGGREGATE_BG_B;
                int x0 = Math.max(0, col(node.cx - node.half));
                int x1 = Math.min(world.width - 1, col(node.cx + node.half));
                int y0 = Math.max(0, row(node.cy - node.half));
                int y1 = Math.min(world.height - 1, row(node.cy + node.half));
                for (int y = y0; y <= y1; y++) {
                    for (int x = x0; x <= x1; x++) {
                        if (!world.painter().holeCovers(y, x)) {
                            o.highlight(x, y, bg);
                        }
                    }
                }
            }
        }
        drawSplits(o, tree);
        if (traced) {
            // Bodies close enough that they were summed individually.
            List<Body> bodies = world.sim.bodies;
            for (int k = 0; k < bh.directCount(); k++) {
                int index = bh.directBody(k);
                if (index < bodies.size()) {
                    Body b = bodies.get(index);
                    o.highlight(col(b.x), row(b.y), DIRECT_BG);
                }
            }
        }
        if (onScreen(sx, sy)) {
            o.highlight(sx, sy, Palette.UI_HILITE);
            o.mark(sx - 1, sy, '[', Palette.UI_HILITE);
            o.mark(sx + 1, sy, ']', Palette.UI_HILITE);
            o.label(Concept.QUADTREE, sx, sy, String.format(Locale.ROOT, "QUADTREE  %s: %d interactions, not %d",
                selected.label(), traced ? bh.traceInteractions() : world.sim.size() - 1, world.sim.size() - 1));
        } else {
            int[] at = visibleSplit(tree);
            if (at != null) {
                o.label(Concept.QUADTREE, at[0], at[1], "QUADTREE  " + selected.label() + " is off screen");
            }
        }
    }

    /**
     * Outlines the tree: every internal node draws the cross that divides it
     * into four, as long as its square is big enough on screen to read.
     */
    private void drawSplits(Overlay o, QuadTree tree) {
        for (int k = 0; k < tree.nodeCount(); k++) {
            QuadTree.Node node = tree.node(k);
            if (!node.internal) {
                continue;
            }
            int x0 = col(node.cx - node.half);
            int x1 = col(node.cx + node.half);
            int y0 = row(node.cy - node.half);
            int y1 = row(node.cy + node.half);
            if (node.half * 2 * world.ky < MIN_ROWS) {
                continue;
            }
            int color = node.depth <= 2 ? LINE : LINE_DEEP;
            int cx = col(node.cx);
            int cy = row(node.cy);
            if (cy >= 0 && cy < world.height) {
                for (int x = Math.max(0, x0 + 1); x <= Math.min(world.width - 1, x1 - 1); x++) {
                    o.mark(x, cy, '─', color);
                }
            }
            if (cx >= 0 && cx < world.width) {
                for (int y = Math.max(0, y0 + 1); y <= Math.min(world.height - 1, y1 - 1); y++) {
                    o.mark(cx, y, y == cy ? '┼' : '│', color);
                }
            }
        }
    }

    /**
     * A real dividing point of the tree to point the overview label at: the
     * centre of the shallowest internal node that is on screen, clear of the
     * hole and (preferably) in the middle band of the screen, away from
     * where panels sit. Null if no dividing point is visible.
     */
    private int[] visibleSplit(QuadTree tree) {
        int bestScore = Integer.MAX_VALUE;
        int[] best = null;
        for (int k = 0; k < tree.nodeCount(); k++) {
            QuadTree.Node node = tree.node(k);
            if (!node.internal || node.half * 2 * world.ky < MIN_ROWS) {
                continue;
            }
            int x = col(node.cx);
            int y = row(node.cy);
            boolean nearHole = Math.abs(x - world.centreX) < world.holeRows() * 2 + 6
                && Math.abs(y - world.centreY) < world.holeRows() + 3;
            if (x < 2 || x >= world.width - 2 || y < 3 || y >= world.height - 3 || nearHole) {
                continue;
            }
            boolean central = x > world.width * 0.3 && x < world.width * 0.7;
            int score = node.depth * 2 + (central ? 0 : 5);
            if (score < bestScore) {
                bestScore = score;
                best = new int[] {x, y};
            }
        }
        return best;
    }

    @Override
    public void describe(List<String> lines) {
        GravitySim sim = world.sim;
        QuadTree tree = sim.tree;
        BarnesHut bh = sim.barnesHut;
        Body selected = world.selected();
        if (labOn) {
            lines.add("#QUADTREE LABORATORY");
            lines.add("Inserted        " + lab.inserted() + " of " + lab.total() + " bodies");
            lines.add("Nodes           " + lab.tree.nodeCount() + "   depth " + lab.tree.depth());
            lines.add("Node visits     " + lab.tree.descents());
            lines.add("Subdivisions    " + lab.tree.subdivisions());
            lines.add("");
            lines.add("~Each step inserts one body: walk");
            lines.add("~down from the root; if the leaf is");
            lines.add("~taken, split it into four and push");
            lines.add("~both bodies down. A private copy:");
            lines.add("~the dream's own tree is untouched.");
            return;
        }
        lines.add("#QUADTREE INSPECTOR");
        lines.add("Nodes           " + tree.nodeCount() + "   depth " + tree.depth());
        lines.add("Bodies          " + tree.bodyCount() + "   rebuilt every step");
        lines.add(String.format(Locale.ROOT, "Method          %s  theta %.2f", sim.method.label, bh.theta));
        lines.add("#Selected body " + selected.label() + " (" + selected.kind.label + ")");
        if (sim.method == GravitySim.Method.BARNES_HUT && bh.traceBody() == selected.index) {
            lines.add("Used as one mass  " + bh.acceptedCount() + " squares (shaded)");
            lines.add("Opened            " + bh.openedCount() + " squares");
            lines.add("Single bodies     " + bh.directCount() + " (amber)");
            lines.add("Interactions      " + bh.traceInteractions() + "  of " + (sim.size() - 1) + " direct");
        } else {
            lines.add("~direct method: every other body,");
            lines.add("~" + (sim.size() - 1) + " interactions; tree not used");
        }
        lines.add("#Whole step");
        lines.add("Interactions      " + sim.lastInteractions);
        lines.add("All pairs n(n-1)  " + sim.directPairs());
        GravityBenchmark.Result bench = world.lastBenchmark();
        if (bench == null) {
            lines.add("~'benchmark' measures both methods");
        } else {
            lines.add(String.format(Locale.ROOT, "#Measured ms: direct / tree (theta %.2f)", bench.theta));
            for (GravityBenchmark.Row r : bench.rows) {
                lines.add(String.format(Locale.ROOT, "n=%-5d %8.2f / %-7.2f err %.2f%%", r.n, r.directMs,
                    r.treeMs(), r.medianError * 100));
            }
        }
        lines.add("~Direct is O(n^2). Barnes-Hut is");
        lines.add("~typically about O(n log n) for well");
        lines.add("~spread bodies at a fixed theta.");
    }

    @Override
    public String next() {
        Body b = world.selectNextTracked();
        return b == null ? "there are no tracked bodies" : "selected " + b.label() + " (" + b.kind.label + ")";
    }

    @Override
    public Lab lab() {
        return lab;
    }

    @Override
    public void labMode(boolean on) {
        labOn = on;
    }

    /**
     * Builds a quadtree from a frozen copy of the dream's bodies, one
     * insertion per step. It uses the same QuadTree class as the simulation
     * but its own instance and its own arrays, so the dream is not disturbed.
     */
    private final class BuildLab implements Lab {
        final QuadTree tree = new QuadTree();
        private double[][] set = new double[3][0];
        private int[] ids = new int[0];
        private int next;
        private long lastVisits;
        private long lastSplits;

        @Override
        public void reset() {
            set = world.sim.snapshot();
            ids = new int[set[0].length];
            for (int i = 0; i < ids.length; i++) {
                ids[i] = world.sim.bodies.get(i).id;
            }
            tree.resetToBounds(set[0], set[1], set[2], ids.length);
            next = 0;
            lastVisits = 0;
            lastSplits = 0;
        }

        @Override
        public boolean step() {
            if (next >= ids.length) {
                return false;
            }
            long visits = tree.descents();
            long splits = tree.subdivisions();
            tree.insert(next);
            lastVisits = tree.descents() - visits;
            lastSplits = tree.subdivisions() - splits;
            next++;
            return true;
        }

        @Override
        public boolean finished() {
            return next >= ids.length;
        }

        @Override
        public long operations() {
            return tree.descents() + tree.subdivisions();
        }

        @Override
        public String status() {
            if (next == 0) {
                return "empty tree: " + ids.length + " bodies waiting";
            }
            return "B" + ids[next - 1] + ": " + lastVisits + " node visits, " + lastSplits + " subdivision"
                + (lastSplits == 1 ? "" : "s") + (finished() ? " - tree complete" : "");
        }

        int inserted() {
            return next;
        }

        int total() {
            return ids.length;
        }

        int[] lastCell() {
            if (next == 0) {
                return null;
            }
            return new int[] {col(set[0][next - 1]), row(set[1][next - 1])};
        }

        void drawBodies(Overlay o) {
            for (int i = 0; i < next; i++) {
                o.mark(col(set[0][i]), row(set[1][i]), i == next - 1 ? '◆' : '·',
                    i == next - 1 ? Palette.UI_ACCENT : Palette.UI_TEXT);
            }
        }
    }
}
