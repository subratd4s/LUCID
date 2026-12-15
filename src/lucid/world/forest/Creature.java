package lucid.world.forest;

import lucid.algorithms.GridBfs;
import lucid.algorithms.GridDfs;
import lucid.structures.NavGrid;

/**
 * One wandering creature of the forest floor.
 *
 * A creature always stands on, or walks between, walkable cells of the
 * navigation grid. It has a small state machine:
 *
 *   EXPLORE  follows a depth-first search over the coarse waypoint lattice,
 *            visiting every waypoint once and backtracking along its own
 *            stack at dead ends (its {@link #dfs} holds that stack);
 *   SEEK     walks to something it noticed (a mushroom ring, a pond, a gate)
 *            along the shortest path found by breadth-first search
 *            (its {@link #bfs} keeps the whole search for the inspector);
 *   FEED     lingers at what it found and regains energy;
 *   REST     lies down where it is when its energy runs low.
 *
 * The decisions themselves are made in {@link SilentForest}, which owns the
 * grid, the lattice and the random stream; this class is the creature's state.
 */
public final class Creature {
    /** Behavioural states. */
    public enum State {
        EXPLORE("exploring"),
        SEEK("seeking"),
        FEED("feeding"),
        REST("resting");

        public final String word;

        State(String word) {
            this.word = word;
        }
    }

    public final int id;
    /** The grid cell the creature last arrived on. */
    public int cell;
    /** The neighbouring cell it is walking to, or -1 while it stands still. */
    public int nextCell = -1;
    /** Progress 0..1 from {@link #cell} to {@link #nextCell}. */
    public double stepT;
    /** Continuous position in grid coordinates (column, row). */
    public double x;
    public double y;
    /** -1 facing left, +1 facing right. */
    public int facing = 1;

    /** Walking speed in square units per second (a column is 1 unit, a row is 2). */
    public final double speed;
    /** 0..1; falls while walking, rises while resting or feeding. */
    public double energy;
    /** Energy lost per second of walking. */
    public final double fatigue;
    /** How far (square units) the creature notices points of interest. */
    public final double awareness;
    public final double phase;

    public State state = State.EXPLORE;
    public double stateTimer;
    /** Destination cell of the walk in progress, or -1. */
    public int goalCell = -1;
    /** Index of the point of interest being sought, or -1. */
    public int goalPoi = -1;
    public boolean migrating;
    /** Requests made by events; acted on the next time the creature stands on a cell. */
    public int pendingPoi = -1;
    public boolean pendingMigration;

    /** The route being walked: cells from where the walk began to its end. */
    public final int[] path;
    public int pathLength;
    public int pathPosition;

    /** This creature's own breadth-first search; holds its most recent SEEK search. */
    public final GridBfs bfs;
    /** This creature's depth-first exploration of the waypoint lattice. */
    public final GridDfs dfs;
    /** Simulation time at which each point of interest was last visited. */
    public final double[] poiVisited;

    public int searches;
    public int lastPathSteps = -1;
    public int explorationRounds;
    public int restCount;

    Creature(int id, int startCell, NavGrid grid, NavGrid lattice, int poiCount, double speed, double fatigue,
             double awareness, double energy, double phase) {
        this.id = id;
        this.cell = startCell;
        this.x = grid.colOf(startCell);
        this.y = grid.rowOf(startCell);
        this.speed = speed;
        this.fatigue = fatigue;
        this.awareness = awareness;
        this.energy = energy;
        this.phase = phase;
        this.path = new int[grid.cellCount()];
        this.bfs = new GridBfs(grid);
        this.dfs = new GridDfs(lattice);
        this.poiVisited = new double[poiCount];
        java.util.Arrays.fill(poiVisited, -1e9);
    }

    public boolean moving() {
        return nextCell >= 0;
    }

    /** True while there are still cells of the current route ahead. */
    public boolean hasRoute() {
        return pathPosition + 1 < pathLength;
    }

    public void clearRoute() {
        pathLength = 0;
        pathPosition = 0;
    }

    /** Grid column nearest to the creature's position. */
    public int col() {
        return (int) Math.round(x);
    }

    public int row() {
        return (int) Math.round(y);
    }

    public String label() {
        return "creature #" + id;
    }
}
