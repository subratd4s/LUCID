package lucid.structures;

/**
 * The navigation grid of a dream: a set of parallel 2D arrays, one entry per
 * cell, indexed {@code [row][col]}. Each cell is a vertex of an implicit
 * graph whose edges join the four orthogonal neighbours; nothing else is
 * stored, so the whole graph costs O(rows x cols) memory.
 *
 *   terrain[row][col]      what stands on the cell (ground, tree, rock, water, ford, gate)
 *   blocked[row][col]      true if nothing can walk there
 *   water[row][col]        true if the cell is water (a ford is water that can be crossed)
 *   region[row][col]       id of the connected walkable region, or -1 (filled in by depth-first search)
 *   waterRegion[row][col]  id of the connected body of water, or -1 (filled in by flood fill)
 *
 * Search algorithms name a cell by one int, {@code row * cols + col}, so a
 * frontier can be a plain queue or stack of ints.
 *
 * An edge between two neighbouring cells can also be closed on its own
 * ("a wall between two cells"). The forest floor never does that, but the
 * coarse waypoint lattice built on top of it does, to say "these two
 * waypoints are neighbours on paper, but the river lies between them".
 */
public final class NavGrid {
    public static final byte GROUND = 0;
    public static final byte TREE = 1;
    public static final byte ROCK = 2;
    public static final byte WATER = 3;
    public static final byte FORD = 4;
    public static final byte GATE = 5;

    /** Neighbour directions in the fixed order every search uses: up, right, down, left. */
    public static final int[] DCOL = {0, 1, 0, -1};
    public static final int[] DROW = {-1, 0, 1, 0};
    public static final int DIRECTIONS = 4;

    private static final String[] TERRAIN_NAMES = {"ground", "tree", "rock", "water", "ford", "gate"};

    public final int cols;
    public final int rows;
    public final byte[][] terrain;
    public final boolean[][] blocked;
    public final boolean[][] water;
    public final int[][] region;
    public final int[][] waterRegion;

    /** closed[dir][cell]: the edge leaving {@code cell} in direction {@code dir} is shut. Null until first used. */
    private boolean[][] closed;

    public NavGrid(int cols, int rows) {
        this.cols = Math.max(1, cols);
        this.rows = Math.max(1, rows);
        terrain = new byte[this.rows][this.cols];
        blocked = new boolean[this.rows][this.cols];
        water = new boolean[this.rows][this.cols];
        region = new int[this.rows][this.cols];
        waterRegion = new int[this.rows][this.cols];
        for (int r = 0; r < this.rows; r++) {
            java.util.Arrays.fill(region[r], -1);
            java.util.Arrays.fill(waterRegion[r], -1);
        }
    }

    public int cellCount() {
        return cols * rows;
    }

    public int index(int col, int row) {
        return row * cols + col;
    }

    public int colOf(int cell) {
        return cell % cols;
    }

    public int rowOf(int cell) {
        return cell / cols;
    }

    public boolean inBounds(int col, int row) {
        return col >= 0 && row >= 0 && col < cols && row < rows;
    }

    /** Sets what stands on a cell and derives the blocked and water flags from it. */
    public void set(int col, int row, byte type) {
        if (!inBounds(col, row)) {
            return;
        }
        terrain[row][col] = type;
        water[row][col] = type == WATER || type == FORD;
        blocked[row][col] = type == TREE || type == ROCK || type == WATER || type == GATE;
    }

    public boolean walkable(int col, int row) {
        return inBounds(col, row) && !blocked[row][col];
    }

    public boolean walkable(int cell) {
        return cell >= 0 && cell < cols * rows && !blocked[cell / cols][cell % cols];
    }

    /**
     * The cell reached by one step from {@code cell} in direction {@code dir},
     * or -1 if that step leaves the grid, enters a blocked cell or crosses a
     * closed edge. This one method is the whole "graph" that breadth-first
     * and depth-first search walk over.
     */
    public int neighbour(int cell, int dir) {
        int col = cell % cols + DCOL[dir];
        int row = cell / cols + DROW[dir];
        if (col < 0 || row < 0 || col >= cols || row >= rows || blocked[row][col]) {
            return -1;
        }
        if (closed != null && closed[dir][cell]) {
            return -1;
        }
        return row * cols + col;
    }

    /** Shuts the edge between {@code cell} and its neighbour in direction {@code dir}, both ways. */
    public void closeEdge(int cell, int dir) {
        int col = cell % cols + DCOL[dir];
        int row = cell / cols + DROW[dir];
        if (!inBounds(col, row)) {
            return;
        }
        if (closed == null) {
            closed = new boolean[DIRECTIONS][cols * rows];
        }
        closed[dir][cell] = true;
        closed[(dir + 2) % DIRECTIONS][row * cols + col] = true;
    }

    public boolean edgeClosed(int cell, int dir) {
        return closed != null && closed[dir][cell];
    }

    public int walkableCount() {
        int n = 0;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (!blocked[r][c]) {
                    n++;
                }
            }
        }
        return n;
    }

    public int waterCount() {
        int n = 0;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (water[r][c]) {
                    n++;
                }
            }
        }
        return n;
    }

    public static String terrainName(byte type) {
        return type >= 0 && type < TERRAIN_NAMES.length ? TERRAIN_NAMES[type] : "?";
    }
}
