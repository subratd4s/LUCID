package lucid.algorithms;

import lucid.structures.IntQueue;
import lucid.structures.NavGrid;

/**
 * Breadth-first search on a navigation grid.
 *
 * The frontier is a first-in, first-out queue ({@link IntQueue}), so cells
 * are expanded in order of their distance from the start: first the start,
 * then everything 1 step away, then everything 2 steps away... The first
 * time the goal comes out of the queue, the chain of "parent" links leading
 * back from it is therefore a shortest path (fewest grid steps).
 *
 * The search can be run to the end with {@link #run}, or one dequeue at a
 * time with {@link #step}; the creatures use the first, the inspector's
 * laboratory uses the second, and both execute this same code.
 *
 *   time   O(V + E) = O(cells), each cell enters the queue at most once
 *   space  O(cells) for the visited marks, parents and distances
 */
public final class GridBfs {
    private final NavGrid grid;
    private final IntQueue frontier;
    /** mark[cell] == epoch means "visited in the current search"; bumping epoch clears every mark in O(1). */
    private final int[] mark;
    private final int[] parent;
    private final int[] distance;
    private int epoch;

    private int start = -1;
    private int goal = -1;
    private boolean found;
    private boolean finished = true;
    private int visitedCount;
    private int expanded;
    private int current = -1;
    private long searches;

    public GridBfs(NavGrid grid) {
        this.grid = grid;
        int n = grid.cellCount();
        frontier = new IntQueue(Math.max(16, n / 4));
        mark = new int[n];
        parent = new int[n];
        distance = new int[n];
    }

    /**
     * Begins a new search. Pass a goal of -1 to explore everything reachable
     * (which leaves the distance of every reachable cell in {@link #distance}).
     */
    public void start(int startCell, int goalCell) {
        epoch++;
        frontier.clear();
        start = startCell;
        goal = goalCell;
        found = false;
        finished = false;
        visitedCount = 0;
        expanded = 0;
        current = -1;
        searches++;
        visit(startCell, -1, 0);
    }

    private void visit(int cell, int from, int dist) {
        mark[cell] = epoch;
        parent[cell] = from;
        distance[cell] = dist;
        visitedCount++;
        frontier.enqueue(cell);
    }

    /**
     * One elementary operation: take the oldest cell from the queue and
     * enqueue each of its unvisited neighbours.
     *
     * @return false if the search had already finished
     */
    public boolean step() {
        if (finished) {
            return false;
        }
        if (frontier.isEmpty()) {
            finished = true; // everything reachable has been seen and the goal was not among it
            return false;
        }
        int cell = frontier.dequeue();
        current = cell;
        expanded++;
        if (cell == goal) {
            found = true;
            finished = true;
            return true;
        }
        for (int dir = 0; dir < NavGrid.DIRECTIONS; dir++) {
            int next = grid.neighbour(cell, dir);
            if (next >= 0 && mark[next] != epoch) {
                visit(next, cell, distance[cell] + 1);
            }
        }
        if (frontier.isEmpty()) {
            finished = true;
        }
        return true;
    }

    /** Runs the search to the end. Returns true if the goal was reached. */
    public boolean run() {
        while (step()) {
            // each call is one dequeue
        }
        return found;
    }

    /**
     * Writes the shortest path, start first and goal last, into {@code out}
     * by following parent links back from the goal and then reversing.
     *
     * @return the number of cells written, or 0 if the goal was not reached
     */
    public int path(int[] out) {
        if (!found) {
            return 0;
        }
        int n = 0;
        for (int cell = goal; cell != -1 && n < out.length; cell = parent[cell]) {
            out[n++] = cell;
        }
        for (int i = 0, j = n - 1; i < j; i++, j--) {
            int t = out[i];
            out[i] = out[j];
            out[j] = t;
        }
        return n;
    }

    /** True if {@code cell} lies on the reconstructed path of a successful search. O(path length). */
    public boolean onPath(int cell) {
        if (!found) {
            return false;
        }
        for (int c = goal; c != -1; c = parent[c]) {
            if (c == cell) {
                return true;
            }
        }
        return false;
    }

    public boolean visited(int cell) {
        return cell >= 0 && cell < mark.length && epoch > 0 && mark[cell] == epoch;
    }

    /** Steps from the start to a visited cell, or -1 if the search has not reached it. */
    public int distance(int cell) {
        return visited(cell) ? distance[cell] : -1;
    }

    /** The cell this one was discovered from, or -1 for the start and for unvisited cells. */
    public int parent(int cell) {
        return visited(cell) ? parent[cell] : -1;
    }

    /** Cells discovered but not yet expanded, oldest first. */
    public IntQueue frontier() {
        return frontier;
    }

    public NavGrid grid() {
        return grid;
    }

    public int startCell() {
        return start;
    }

    public int goalCell() {
        return goal;
    }

    public boolean found() {
        return found;
    }

    public boolean finished() {
        return finished;
    }

    /** Cells discovered so far in this search (every one of them entered the queue exactly once). */
    public int visitedCount() {
        return visitedCount;
    }

    /** Cells taken out of the queue so far in this search. */
    public int expandedCount() {
        return expanded;
    }

    /** The cell most recently taken from the queue, or -1. */
    public int current() {
        return current;
    }

    /** Length of the found path in steps (cells - 1), or -1. */
    public int pathSteps() {
        return found ? distance[goal] : -1;
    }

    /** Searches started on this instance since it was created. */
    public long searches() {
        return searches;
    }
}
