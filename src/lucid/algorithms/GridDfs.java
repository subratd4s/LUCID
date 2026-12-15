package lucid.algorithms;

import lucid.structures.IntStack;
import lucid.structures.NavGrid;

/**
 * Depth-first search on a navigation grid, written iteratively with an
 * explicit stack ({@link IntStack}) instead of recursion.
 *
 * The stack always holds the trail from the start to the cell being explored.
 * Each {@link #step} looks at the cell on top: if it still has an unvisited
 * neighbour the search ADVANCES onto it (push); if not, it is a dead end and
 * the search BACKTRACKS (pop) to the cell it came from.
 *
 * Depth-first search visits every cell of the start's connected component
 * exactly once, which makes it right for two jobs in the forest:
 *   - labelling connected regions of the floor when the dream is generated;
 *   - driving a creature that explores the whole forest, going as far as it
 *     can and walking back along its own trail when it gets stuck.
 * It is NOT a shortest-path algorithm: the trail it leaves wanders. Paths
 * come from {@link GridBfs}.
 *
 *   time   O(V + E): every cell is pushed once, popped once, and each of its
 *          four edges is examined once (nextDir remembers where it got to)
 *   space  O(V) for the marks plus the stack
 */
public final class GridDfs {
    public static final int DONE = 0;
    public static final int ADVANCE = 1;
    public static final int BACKTRACK = 2;

    private final NavGrid grid;
    private final IntStack stack;
    private final boolean[] visited;
    /** Next neighbour direction to try for each cell, so no edge is looked at twice. */
    private final byte[] nextDir;
    /** order[cell] = 0-based position of the cell in visiting order, or -1. */
    private final int[] order;
    /** visitedCells[i] = the i-th cell visited. */
    private final int[] visitedCells;
    private int visitedCount;
    private int start = -1;
    private int lastVisited = -1;
    private long advances;
    private long backtracks;
    private long edgeChecks;

    public GridDfs(NavGrid grid) {
        this.grid = grid;
        int n = grid.cellCount();
        stack = new IntStack(Math.max(16, n / 4));
        visited = new boolean[n];
        nextDir = new byte[n];
        order = new int[n];
        visitedCells = new int[n];
        java.util.Arrays.fill(order, -1);
    }

    /** Forgets everything and begins a new traversal at {@code cell}. */
    public void start(int cell) {
        java.util.Arrays.fill(visited, false);
        java.util.Arrays.fill(nextDir, (byte) 0);
        java.util.Arrays.fill(order, -1);
        visitedCount = 0;
        advances = 0;
        backtracks = 0;
        edgeChecks = 0;
        restart(cell);
    }

    /**
     * Begins a traversal at {@code cell} while keeping the marks of earlier
     * traversals. Calling this once for every still-unvisited cell labels all
     * the connected components of the grid.
     */
    public void restart(int cell) {
        stack.clear();
        start = cell;
        if (!visited[cell]) {
            visit(cell);
        }
    }

    private void visit(int cell) {
        visited[cell] = true;
        order[cell] = visitedCount;
        visitedCells[visitedCount++] = cell;
        lastVisited = cell;
        stack.push(cell);
    }

    /**
     * One elementary operation: either push one new cell or pop one finished
     * cell.
     *
     * @return ADVANCE, BACKTRACK, or DONE if the stack was already empty
     */
    public int step() {
        if (stack.isEmpty()) {
            return DONE;
        }
        int top = stack.peek();
        while (nextDir[top] < NavGrid.DIRECTIONS) {
            int dir = nextDir[top]++;
            edgeChecks++;
            int next = grid.neighbour(top, dir);
            if (next >= 0 && !visited[next]) {
                visit(next);
                advances++;
                return ADVANCE;
            }
        }
        stack.pop(); // dead end: every neighbour is visited or blocked
        backtracks++;
        return BACKTRACK;
    }

    /** Runs until the stack is empty; returns how many cells this traversal visited in total so far. */
    public int run() {
        while (step() != DONE) {
            // each call is one push or one pop
        }
        return visitedCount;
    }

    public boolean finished() {
        return stack.isEmpty();
    }

    public boolean visited(int cell) {
        return cell >= 0 && cell < visited.length && visited[cell];
    }

    /** Position of {@code cell} in visiting order (0 = start), or -1 if unvisited. */
    public int order(int cell) {
        return cell >= 0 && cell < order.length ? order[cell] : -1;
    }

    /** The i-th cell visited. */
    public int visitedCell(int i) {
        return visitedCells[i];
    }

    public int visitedCount() {
        return visitedCount;
    }

    /** The trail from the start (bottom) to the cell being explored (top). */
    public IntStack stack() {
        return stack;
    }

    /** The cell on top of the stack, or -1 when the traversal has finished. */
    public int current() {
        return stack.isEmpty() ? -1 : stack.peek();
    }

    public int lastVisited() {
        return lastVisited;
    }

    public int startCell() {
        return start;
    }

    public NavGrid grid() {
        return grid;
    }

    public long advances() {
        return advances;
    }

    public long backtracks() {
        return backtracks;
    }

    public long edgeChecks() {
        return edgeChecks;
    }
}
