package lucid.inspector.cosmos;

import java.util.List;
import java.util.Locale;
import lucid.algorithms.BarnesHut;
import lucid.algorithms.Gravity;
import lucid.engine.Simulation;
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
    /**
     * Set by {@link #explain}, read by the next {@link #annotate}: while the
     * explanation box is open the overview label points at the selected body
     * (the element the box explains) instead of at a dividing point.
     */
    private boolean explaining;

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

        boolean explained = explaining;
        explaining = false;
        if (!focused && explained && !labOn && onScreen(sx, sy)) {
            // The explanation box is about the selected body, so the label points at it.
            o.mark(sx - 1, sy, '[', Palette.UI_HILITE);
            o.mark(sx + 1, sy, ']', Palette.UI_HILITE);
            o.label(Concept.QUADTREE, sx, sy, "QUADTREE  " + selected.label());
            return;
        }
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
    public boolean explain(List<String> lines) {
        explaining = true;
        if (labOn) {
            return explainLab(lines);
        }
        GravitySim sim = world.sim;
        QuadTree tree = sim.tree;
        BarnesHut bh = sim.barnesHut;
        Body b = world.selected();
        if (!onScreen(col(b.x), row(b.y))) {
            return false;
        }
        int others = sim.size() - 1;
        if (sim.method == GravitySim.Method.DIRECT) {
            lines.add("#QUADTREE  ->  " + b.label() + ": not used for forces");
            lines.add(String.format(Locale.ROOT, "Direct mode: the tree is still rebuilt each step (%d nodes) so it "
                + "can be drawn, but no force reads it.", tree.nodeCount()));
            lines.add(String.format(Locale.ROOT, "%s's pull sums all %d other bodies one by one; the whole step "
                + "costs n(n-1) = %d.", b.label(), others, sim.lastInteractions));
            whyItMoves(lines, b);
            lines.add("~'gravity bh' puts the tree back to work.");
            return true;
        }
        if (bh.traceBody() != b.index) {
            return false; // the trace is recorded on the next force evaluation
        }
        long interactions = bh.traceInteractions();
        long outside = interactions - bh.acceptedCount() - bh.directCount();
        lines.add("#QUADTREE + BARNES-HUT  ->  " + b.label() + " (" + b.kind.label + ")");
        lines.add(String.format(Locale.ROOT, "Rebuilt this step: %d bodies, %d nodes, depth %d.", tree.bodyCount(),
            tree.nodeCount(), tree.depth()));
        lines.add(String.format(Locale.ROOT, "%s's walk: %d far squares used whole, as one mass (shaded), %d "
            + "opened, %d bod%s added singly (amber)%s: %d interactions, not %d.", b.label(), bh.acceptedCount(),
            bh.openedCount(), bh.directCount(), bh.directCount() == 1 ? "y" : "ies",
            outside > 0 ? ", " + outside + " outside the root" : "", interactions, others));
        whyItMoves(lines, b);
        lines.add(String.format(Locale.ROOT, "~theta %.2f: used whole if size/distance < %.2f", bh.theta, bh.theta));
        return true;
    }

    /**
     * Why the body moves the way it does: its stored acceleration (from the
     * force evaluation just made), the share of it that is the hole's, and
     * its speed against the circular speed at its distance. Reads only.
     */
    private void whyItMoves(List<String> lines, Body b) {
        Body hole = world.hole;
        double a = Math.hypot(b.ax, b.ay);
        double eps2 = world.sim.softening * world.sim.softening;
        if (b == hole) {
            lines.add(String.format(Locale.ROOT, "Why it barely moves: it is the heaviest body (mass %.0f); "
                + "everything else pulls it only %.3f u/s², so its speed is %.2f u/s.", b.mass, a, b.speed()));
            return;
        }
        double rx = hole.x - b.x;
        double ry = hole.y - b.y;
        double r = Math.hypot(rx, ry);
        double holePull = world.sim.g * hole.mass * r / Math.pow(r * r + eps2, 1.5);
        double angle = a > 0 && r > 0
            ? Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, (b.ax * rx + b.ay * ry) / (a * r))))) : 0;
        double v = Math.hypot(b.vx - hole.vx, b.vy - hole.vy);
        double circular = Gravity.circularSpeed(world.sim.g, hole.mass, r, eps2);
        double escape = Gravity.escapeSpeed(world.sim.g, hole.mass, r, eps2);
        String orbit;
        if (v >= escape) {
            orbit = String.format(Locale.ROOT, "above the %.1f escape speed, so it will leave", escape);
        } else if (Math.abs(v - circular) < 0.03 * circular) {
            orbit = String.format(Locale.ROOT, "a circle here needs %.1f, so it nearly circles", circular);
        } else {
            orbit = String.format(Locale.ROOT, "a circle here needs %.1f, so its orbit is an ellipse", circular);
        }
        Body core = b.coreId >= 0 ? world.sim.byId.get(b.coreId) : null;
        String corePart = "";
        if (core != null) {
            double cd = Math.hypot(core.x - b.x, core.y - b.y);
            corePart = String.format(Locale.ROOT, ", its core %s (mass %.0f, %.1f away) %.2f", core.label(),
                core.mass, cd, world.sim.g * core.mass * cd / Math.pow(cd * cd + eps2, 1.5));
        }
        lines.add(String.format(Locale.ROOT, "Why it moves: the pull sums to %.2f u/s², %.0f° off the hole's "
            + "direction; the hole alone (mass %.0f, %.0f away) gives %.2f%s.", a, angle, hole.mass, r, holePull,
            corePart));
        lines.add(String.format(Locale.ROOT, "Leapfrog turns it into velocity, then position, every 1/%.0f s. "
            + "Speed %.1f; %s.", 1 / Simulation.DT, v, orbit));
    }

    /** The leaf of the tree whose square holds the point, or null if the point is outside the root. */
    private static QuadTree.Node leafOf(QuadTree tree, double x, double y) {
        QuadTree.Node node = tree.root();
        if (node == null || !node.contains(x, y)) {
            return null;
        }
        while (node.internal) {
            QuadTree.Node child = node.child(QuadTree.quadrantOf(node, x, y));
            if (child == null) {
                break;
            }
            node = child;
        }
        return node;
    }

    /** The laboratory's label points at the body it inserted last; explain that insertion. */
    private boolean explainLab(List<String> lines) {
        if (lab.inserted() == 0) {
            return false;
        }
        int[] at = lab.lastCell();
        if (!onScreen(at[0], at[1])) {
            return false;
        }
        int i = lab.inserted() - 1;
        QuadTree.Node leaf = leafOf(lab.tree, lab.set[0][i], lab.set[1][i]);
        lines.add("#QUADTREE LAB  ->  B" + lab.ids[i] + ", just inserted");
        lines.add(String.format(Locale.ROOT, "A private copy of the %d bodies is inserted one per step; %d are in "
            + "and the tree has %d nodes, depth %d.", lab.total(), lab.inserted(), lab.tree.nodeCount(),
            lab.tree.depth()));
        lines.add(String.format(Locale.ROOT, "Inserting B%d walked down %d nodes from the root and split %d "
            + "square%s.", lab.ids[i], lab.lastVisits, lab.lastSplits, lab.lastSplits == 1 ? "" : "s"));
        if (leaf != null) {
            lines.add(String.format(Locale.ROOT, "It now sits in a leaf %.1f units wide at depth %d.", leaf.size(),
                leaf.depth));
        }
        lines.add("Why squares appear: a leaf holds one body. When a second lands in it, the leaf splits into "
            + "four and both bodies move down a level, until they are apart.");
        lines.add("~The dream's own tree is untouched.");
        return true;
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
        double[][] set = new double[3][0];
        int[] ids = new int[0];
        private int next;
        long lastVisits;
        long lastSplits;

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
