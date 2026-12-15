package lucid.inspector.forest;

import java.util.List;
import lucid.algorithms.GridDfs;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Lab;
import lucid.inspector.Overlay;
import lucid.rendering.Palette;
import lucid.structures.IntStack;
import lucid.structures.NavGrid;
import lucid.world.forest.Creature;
import lucid.world.forest.ForestPalette;
import lucid.world.forest.SilentForest;

/**
 * Stack + depth-first search. Shows the followed creature's real exploration
 * of the waypoint lattice: which waypoints its search has visited and the
 * stack of waypoints leading back to where it started. In the laboratory a
 * fresh {@link GridDfs} runs on the full navigation grid from the creature's
 * cell, one push or pop per step.
 */
public final class DfsInspector implements ConceptInspector {
    private final SilentForest world;
    private final GridDfs labDfs;
    private boolean labOn;
    private boolean labStarted;
    private int lastResult = GridDfs.DONE;

    private final Lab lab = new Lab() {
        @Override
        public void reset() {
            labDfs.start(world.selected().cell);
            labStarted = true;
            lastResult = GridDfs.ADVANCE;
        }

        @Override
        public boolean step() {
            if (!labStarted) {
                reset();
            }
            int result = labDfs.step();
            if (result == GridDfs.DONE) {
                return false;
            }
            lastResult = result;
            return true;
        }

        @Override
        public boolean finished() {
            return labStarted && labDfs.finished();
        }

        @Override
        public long operations() {
            return labStarted ? labDfs.advances() + labDfs.backtracks() : 0;
        }

        @Override
        public String status() {
            if (!labStarted) {
                return "dfs: not started";
            }
            if (labDfs.finished()) {
                return "dfs: stack empty - visited all " + labDfs.visitedCount() + " connected cells, each once";
            }
            return "dfs: " + (lastResult == GridDfs.ADVANCE ? "pushed " : "dead end, popped back to ")
                + ForestInspectors.cellName(world.grid, labDfs.current()) + ", stack depth " + labDfs.stack().size()
                + ", visited " + labDfs.visitedCount();
        }
    };

    public DfsInspector(SilentForest world) {
        this.world = world;
        this.labDfs = new GridDfs(world.grid);
    }

    @Override
    public Concept concept() {
        return Concept.DFS;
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

    /** Screen cell of a lattice waypoint, or null if the waypoint is not open. */
    private int[] waypoint(int node) {
        int cell = node < 0 ? -1 : world.latticeCell[node];
        if (cell < 0) {
            return null;
        }
        return new int[] {world.grid.colOf(cell), ForestInspectors.screenY(world, world.grid.rowOf(cell))};
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        Creature c = world.selected();
        GridDfs dfs = c.dfs;
        int[] top = waypoint(dfs.current());
        int lx = top != null ? top[0] : c.col();
        int ly = top != null ? top[1] : ForestInspectors.screenY(world, c.row());
        String text = "STACK + DFS";
        if (focused) {
            text = labOn ? "STACK + DFS  lab: depth " + labDfs.stack().size() + ", visited " + labDfs.visitedCount()
                : "STACK + DFS  creature #" + c.id + "  stack " + dfs.stack().size() + ", visited "
                    + dfs.visitedCount();
        }
        if (labOn && labStarted && focused) {
            annotateLab(o);
            int cur = labDfs.current() >= 0 ? labDfs.current() : labDfs.lastVisited();
            o.label(Concept.DFS, world.grid.colOf(cur), ForestInspectors.screenY(world, world.grid.rowOf(cur)), text);
            return;
        }
        o.label(Concept.DFS, lx, ly, text);
        if (!focused) {
            return;
        }
        // Every waypoint: visited ones as rings, the rest as dots.
        for (int node = 0; node < world.latticeCell.length; node++) {
            int[] at = waypoint(node);
            if (at != null) {
                boolean seen = dfs.visited(node);
                o.mark(at[0], at[1], seen ? '○' : '·', seen ? Palette.UI_HILITE : Palette.UI_DIM);
            }
        }
        // The stack, bottom to top: the trail the creature would walk back along.
        IntStack stack = dfs.stack();
        int[] previous = null;
        for (int i = 0; i < stack.size(); i++) {
            int[] at = waypoint(stack.get(i));
            if (at == null) {
                continue;
            }
            if (previous != null) {
                o.link(previous[0], previous[1], at[0], at[1], '·', Palette.UI_LINK);
            }
            o.highlight(at[0], at[1], ForestPalette.UI_STACK);
            o.mark(at[0], at[1], i == stack.size() - 1 ? '◆' : '•', Palette.UI_ACCENT);
            previous = at;
        }
        o.highlight(c.col(), ForestInspectors.screenY(world, c.row()), Palette.UI_ACCENT);
    }

    private void annotateLab(Overlay o) {
        NavGrid g = world.grid;
        for (int i = 0; i < labDfs.visitedCount(); i++) {
            int cell = labDfs.visitedCell(i);
            o.highlight(g.colOf(cell), ForestInspectors.screenY(world, g.rowOf(cell)), ForestPalette.UI_EXPLORED);
        }
        IntStack stack = labDfs.stack();
        for (int i = 0; i < stack.size(); i++) {
            int cell = stack.get(i);
            o.highlight(g.colOf(cell), ForestInspectors.screenY(world, g.rowOf(cell)), ForestPalette.UI_STACK);
        }
        int start = labDfs.startCell();
        o.text(g.colOf(start), ForestInspectors.screenY(world, g.rowOf(start)), "S", Palette.UI_BG, Palette.UI_HILITE);
        if (labDfs.current() >= 0) {
            int cur = labDfs.current();
            o.highlight(g.colOf(cur), ForestInspectors.screenY(world, g.rowOf(cur)), Palette.UI_ACCENT);
        }
    }

    @Override
    public void describe(List<String> lines) {
        Creature c = world.selected();
        lines.add("#DFS INSPECTOR");
        if (labOn && labStarted) {
            lines.add("Laboratory: DFS over the whole floor");
            lines.add("Start           grid" + ForestInspectors.cellName(world.grid, labDfs.startCell()));
            lines.add("Visited         " + labDfs.visitedCount() + " cells, each once");
            lines.add("Stack depth     " + labDfs.stack().size() + "  (deepest " + labDfs.stack().deepest() + ")");
            lines.add("Pushes          " + labDfs.advances());
            lines.add("Pops            " + labDfs.backtracks() + "  (dead ends)");
            lines.add("Edges examined  " + labDfs.edgeChecks());
            lines.add("Top of stack    grid" + ForestInspectors.cellName(world.grid, labDfs.current()));
        } else {
            GridDfs dfs = c.dfs;
            NavGrid lattice = world.lattice;
            lines.add("Creature #" + c.id + ", " + c.state.word + "   ('next')");
            lines.add("Waypoint lattice  " + lattice.cols + " x " + lattice.rows + ", "
                + lattice.walkableCount() + " open");
            lines.add("Visited           " + dfs.visitedCount() + "  (round " + (c.explorationRounds + 1) + ")");
            lines.add("Stack depth       " + dfs.stack().size() + "  (deepest " + dfs.stack().deepest() + ")");
            lines.add("Advances          " + dfs.advances());
            lines.add("Backtracks        " + dfs.backtracks());
            StringBuilder sb = new StringBuilder("Stack: ");
            IntStack stack = dfs.stack();
            int from = Math.max(0, stack.size() - 3);
            if (from > 0) {
                sb.append("... ");
            }
            for (int i = from; i < stack.size(); i++) {
                int node = stack.get(i);
                sb.append('(').append(lattice.colOf(node)).append(',').append(lattice.rowOf(node)).append(") ");
            }
            lines.add(stack.isEmpty() ? "Stack: (empty)" : sb.toString().trim() + " <top");
        }
        lines.add("");
        lines.add("~LIFO stack: go as deep as possible,");
        lines.add("~pop back at a dead end. Visits every");
        lines.add("~connected cell exactly once.");
        lines.add("#Not a shortest-path method");
        lines.add("~BFS (queue) spreads in rings and finds");
        lines.add("~shortest paths; DFS (stack) dives and");
        lines.add("~its trail wanders. The walks between");
        lines.add("~waypoints here are planned by BFS.");
    }

    @Override
    public String next() {
        world.selectedCreature = (world.selectedCreature + 1) % world.creatures.length;
        if (labOn) {
            lab.reset();
        }
        Creature c = world.selected();
        return "following creature #" + c.id + " (" + c.state.word + ")";
    }
}
