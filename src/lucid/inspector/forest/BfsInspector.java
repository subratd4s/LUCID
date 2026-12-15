package lucid.inspector.forest;

import java.util.List;
import java.util.Locale;
import lucid.algorithms.GridBfs;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Lab;
import lucid.inspector.Overlay;
import lucid.rendering.Palette;
import lucid.structures.IntQueue;
import lucid.structures.NavGrid;
import lucid.world.forest.Creature;
import lucid.world.forest.ForestPalette;
import lucid.world.forest.SilentForest;

/**
 * Queue + breadth-first search. Shows the followed creature's most recent
 * real search - every cell it explored, the cells still waiting in the queue
 * and the shortest path it reconstructed. In the laboratory a fresh
 * {@link GridBfs} runs from the creature to its destination one dequeue at a
 * time, on its own instance, so the creature itself is not disturbed.
 */
public final class BfsInspector implements ConceptInspector {
    private final SilentForest world;
    private final GridBfs labBfs;
    private boolean labOn;

    private final Lab lab = new Lab() {
        @Override
        public void reset() {
            Creature c = world.selected();
            // A demonstration wants a long search: aim for whichever portal is farther from the creature.
            int col = world.grid.colOf(c.cell);
            int moon = world.moonGate.approachCell;
            int hollow = world.hollowGate.approachCell;
            int goal = moon;
            if (hollow >= 0 && (moon < 0
                || Math.abs(world.grid.colOf(hollow) - col) > Math.abs(world.grid.colOf(moon) - col))) {
                goal = hollow;
            }
            if (goal < 0 || goal == c.cell) {
                goal = c.goalCell;
            }
            if (goal < 0 || goal == c.cell) {
                goal = world.mainCells.length > 0 ? world.mainCells[world.mainCells.length - 1] : c.cell;
            }
            labBfs.start(c.cell, goal);
        }

        @Override
        public boolean step() {
            if (labBfs.startCell() < 0) {
                reset();
            }
            return labBfs.step();
        }

        @Override
        public boolean finished() {
            return labBfs.startCell() >= 0 && labBfs.finished();
        }

        @Override
        public long operations() {
            return labBfs.startCell() < 0 ? 0 : labBfs.expandedCount();
        }

        @Override
        public String status() {
            NavGrid g = world.grid;
            if (labBfs.startCell() < 0) {
                return "bfs: not started";
            }
            if (labBfs.found()) {
                return "bfs: goal dequeued - shortest path " + labBfs.pathSteps() + " steps, "
                    + labBfs.visitedCount() + " cells visited";
            }
            if (labBfs.finished()) {
                return "bfs: queue empty - goal unreachable";
            }
            return "bfs: dequeued " + ForestInspectors.cellName(g, labBfs.current()) + ", queue holds "
                + labBfs.frontier().size() + ", visited " + labBfs.visitedCount();
        }
    };

    public BfsInspector(SilentForest world) {
        this.world = world;
        this.labBfs = new GridBfs(world.grid);
    }

    @Override
    public Concept concept() {
        return Concept.BFS;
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

    private GridBfs shown() {
        return labOn && labBfs.startCell() >= 0 ? labBfs : world.selected().bfs;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        Creature c = world.selected();
        GridBfs bfs = shown();
        NavGrid g = world.grid;
        int cx = c.col();
        int cy = ForestInspectors.screenY(world, c.row());
        String text = "QUEUE + BFS";
        if (focused) {
            text = bfs.startCell() < 0 ? "QUEUE + BFS  creature #" + c.id + " has not searched yet"
                : "QUEUE + BFS  creature #" + c.id + "  visited " + bfs.visitedCount()
                    + (bfs.found() ? "  path " + bfs.pathSteps() : "");
        }
        o.label(Concept.BFS, cx, cy, text);
        if (!focused || bfs.startCell() < 0) {
            return;
        }
        // Explored cells, then the frontier (what is in the queue right now) on top.
        for (int cell = 0; cell < g.cellCount(); cell++) {
            if (bfs.visited(cell)) {
                o.highlight(g.colOf(cell), ForestInspectors.screenY(world, g.rowOf(cell)), ForestPalette.UI_EXPLORED);
            }
        }
        IntQueue frontier = bfs.frontier();
        for (int i = 0; i < frontier.size(); i++) {
            int cell = frontier.get(i);
            o.highlight(g.colOf(cell), ForestInspectors.screenY(world, g.rowOf(cell)), ForestPalette.UI_FRONTIER);
        }
        // The shortest path: follow parent links back from the goal.
        if (bfs.found()) {
            for (int cell = bfs.goalCell(); cell != -1; cell = bfs.parent(cell)) {
                int x = g.colOf(cell);
                int y = ForestInspectors.screenY(world, g.rowOf(cell));
                o.highlight(x, y, ForestPalette.UI_PATH);
                o.mark(x, y, '•', Palette.UI_ACCENT);
            }
        }
        int s = bfs.startCell();
        int t = bfs.goalCell();
        o.text(g.colOf(s), ForestInspectors.screenY(world, g.rowOf(s)), "S", Palette.UI_BG, Palette.UI_HILITE);
        if (t >= 0) {
            o.text(g.colOf(t), ForestInspectors.screenY(world, g.rowOf(t)), "G", Palette.UI_BG, Palette.UI_ACCENT);
        }
    }

    @Override
    public void describe(List<String> lines) {
        Creature c = world.selected();
        GridBfs bfs = shown();
        NavGrid g = world.grid;
        lines.add("#BFS INSPECTOR");
        lines.add("Creature #" + c.id + " of " + world.creatures.length + ", " + c.state.word + "   ('next')");
        lines.add(String.format("Energy %.0f%%   notices things within %.0f", c.energy * 100, c.awareness));
        lines.add("Its searches    " + c.searches + "   (forest total " + world.pathSearches() + ")");
        lines.add("");
        lines.add(labOn ? "#Laboratory search (step by step)" : "#Its most recent search");
        if (bfs.startCell() < 0) {
            lines.add("~none yet - it is still exploring");
        } else {
            lines.add("Start     S     grid" + ForestInspectors.cellName(g, bfs.startCell()));
            lines.add("Goal      G     grid" + ForestInspectors.cellName(g, bfs.goalCell()));
            lines.add("Visited         " + bfs.visitedCount() + " of " + world.mainCells.length + " cells");
            lines.add("Dequeued        " + bfs.expandedCount());
            lines.add("In the queue    " + bfs.frontier().size() + "  (the frontier)");
            lines.add("Shortest path   " + (bfs.found() ? bfs.pathSteps() + " steps"
                : (bfs.finished() ? "none: unreachable" : "not found yet")));
            StringBuilder sb = new StringBuilder("Front: ");
            IntQueue q = bfs.frontier();
            for (int i = 0; i < Math.min(3, q.size()); i++) {
                sb.append(ForestInspectors.cellName(g, q.get(i))).append(' ');
            }
            lines.add(q.isEmpty() ? "Front: (queue empty)" : sb.toString().trim() + " ...");
        }
        lines.add("");
        lines.add("~FIFO queue: cells leave in the order");
        lines.add("~found, nearest first, so the first");
        lines.add("~time the goal leaves, its parent");
        lines.add("~chain is a shortest path. O(cells).");
    }

    /** What a creature's goal cell is, in words: the point of interest it chose, or the other bank. */
    private String goalName(Creature c) {
        if (c.goalPoi >= 0 && c.goalPoi < world.pois.size()) {
            SilentForest.Poi p = world.pois.get(c.goalPoi);
            if (p.kind == SilentForest.Poi.GATE && p.index < world.gateSites.size()) {
                return world.gateSites.get(p.index).ring ? "the hollow gate" : "the moon gate";
            }
            return "a " + p.name();
        }
        return c.migrating ? "open ground on the other bank (migration)" : "a cell it chose";
    }

    /** "[r][c] -> [r][c], 40% across, at 2.1 columns/s" for a creature in mid-step. */
    private String stepText(Creature c) {
        NavGrid g = world.grid;
        boolean vertical = g.rowOf(c.nextCell) != g.rowOf(c.cell);
        double pace = c.speed * (0.55 + 0.45 * c.energy); // the formula SilentForest.updateCreature uses
        if (g.terrain[g.rowOf(c.nextCell)][g.colOf(c.nextCell)] == NavGrid.FORD) {
            pace *= 0.6;
        }
        return ForestInspectors.cellName(g, c.cell) + " -> " + ForestInspectors.cellName(g, c.nextCell)
            + String.format(Locale.ROOT, ", %.0f%% across, at %.1f %s per second", c.stepT * 100,
                vertical ? pace / SilentForest.ASPECT : pace, vertical ? "rows" : "columns");
    }

    /** Cells of the current route still to walk, counting the step in progress. */
    static int cellsLeft(Creature c) {
        return Math.max(0, c.pathLength - 1 - c.pathPosition + (c.moving() ? 1 : 0));
    }

    @Override
    public boolean explain(List<String> lines) {
        Creature c = world.selected();
        NavGrid g = world.grid;
        GridBfs bfs = c.bfs;
        lines.add("#QUEUE + BFS  ->  creature #" + c.id + " (" + c.state.word + ")");
        if (c.state == Creature.State.SEEK && bfs.found() && bfs.goalCell() == c.goalCell) {
            lines.add("Goal: " + goalName(c) + " at grid" + ForestInspectors.cellName(g, c.goalCell) + ", "
                + bfs.pathSteps() + " steps away by its BFS path.");
            lines.add("When it chose that goal, BFS began at its cell " + ForestInspectors.cellName(g, bfs.startCell())
                + " and dequeued cells nearest-first until the goal came out: " + bfs.visitedCount()
                + " cells visited.");
            lines.add("Each visited cell stored its parent; the route is that chain walked back from the goal.");
            lines.add(c.moving() ? "Why it moves now: it steps along the route, " + stepText(c) + "."
                : "It stands on " + ForestInspectors.cellName(g, c.cell) + " and takes the next route cell now.");
            lines.add("~Step " + c.pathPosition + " of " + bfs.pathSteps()
                + ". No shorter route exists: BFS reaches cells in order of distance.");
        } else {
            int left = cellsLeft(c);
            if (c.state == Creature.State.EXPLORE) {
                lines.add("Exploring: DFS picks the next waypoint and a shared BFS plans the walk there"
                    + (c.pathLength > 1 ? " (" + left + (left == 1 ? " cell" : " cells") + " left)." : "."));
                lines.add(String.format(Locale.ROOT, "Its own BFS runs when it is hungry (energy %.0f%%, below"
                    + " 60%% needed) and notices a ring, pond or gate within %.0f units, or on a rare whim.",
                    c.energy * 100, c.awareness));
            } else if (c.state == Creature.State.FEED) {
                lines.add(String.format(Locale.ROOT, "Its BFS route has ended at the goal, so it feeds: still for"
                    + " %.1f s more while energy refills (%.0f%%). No search runs.", Math.max(0, c.stateTimer),
                    c.energy * 100));
            } else if (c.state == Creature.State.REST) {
                lines.add(String.format(Locale.ROOT, "Out of energy, it lies still until it is back to 90%%"
                    + " (%.0f%% now). No search runs.", c.energy * 100));
            } else {
                lines.add("It is between decisions on " + ForestInspectors.cellName(g, c.cell) + ".");
            }
            if (bfs.startCell() < 0) {
                lines.add("~It has not run a BFS of its own yet.");
            } else {
                lines.add("Its last own BFS: " + ForestInspectors.cellName(g, bfs.startCell()) + " to "
                    + ForestInspectors.cellName(g, bfs.goalCell()) + ", " + bfs.visitedCount() + " cells visited, "
                    + (bfs.found() ? "shortest path " + bfs.pathSteps() + " steps." : "goal unreachable."));
            }
            if (c.moving()) {
                lines.add("Why it moves now: " + stepText(c) + ".");
            }
            lines.add("~FIFO queue: cells leave nearest-first, so the parent chain is a shortest path.");
        }
        if (labOn && labBfs.startCell() >= 0) {
            lines.add("~Lab (its own GridBfs, the creature is untouched): "
                + lab.status().replaceFirst("^bfs: ", "") + ".");
        }
        return true;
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
