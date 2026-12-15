package lucid.algorithms;

import java.util.ArrayList;
import java.util.List;
import lucid.structures.IntQueue;

/**
 * Flood fill: finds every cell connected to a seed cell through 4-neighbour
 * steps that stay inside a mask.
 *
 * The mask says which cells are "inside" (in the forest: which cells are
 * water). Flood fill does not decide that - separate terrain rules do. What
 * flood fill adds is CONNECTIVITY: starting from one water cell it spreads to
 * all water touching it, so the forest learns that "these 212 cells are one
 * body of water and those 31 are another", how big each is and which edges of
 * the map it touches.
 *
 * The frontier is a queue ({@link IntQueue}), so the fill spreads outward in
 * rings from the seed. A cell is labelled at the moment it is enqueued, so it
 * can never be enqueued twice.
 *
 *   time   O(cells in the region) per fill, O(rows x cols) to label everything
 *   space  O(rows x cols) for the labels
 */
public final class FloodFill {

    /** What was measured about one connected region. */
    public static final class Region {
        public final int id;
        public final int seedCol;
        public final int seedRow;
        public int size;
        public int minCol;
        public int maxCol;
        public int minRow;
        public int maxRow;
        public long sumCol;
        public long sumRow;

        Region(int id, int seedCol, int seedRow) {
            this.id = id;
            this.seedCol = seedCol;
            this.seedRow = seedRow;
            minCol = seedCol;
            maxCol = seedCol;
            minRow = seedRow;
            maxRow = seedRow;
        }

        public double centreCol() {
            return size == 0 ? seedCol : (double) sumCol / size;
        }

        public double centreRow() {
            return size == 0 ? seedRow : (double) sumRow / size;
        }
    }

    private final boolean[][] mask;
    public final int rows;
    public final int cols;
    /** label[row][col] = id of the region the cell belongs to, or -1. */
    public final int[][] label;
    /** order[row][col] = position of the cell in its region's fill order (0 = the seed), or -1. */
    public final int[][] order;
    private final IntQueue frontier;
    private final List<Region> regions = new ArrayList<>();
    private Region current;
    private long processed;
    private int lastCol = -1;
    private int lastRow = -1;

    /** @param mask mask[row][col] is true for cells that may be filled; the array is read, never changed */
    public FloodFill(boolean[][] mask) {
        this.mask = mask;
        rows = mask.length;
        cols = rows == 0 ? 0 : mask[0].length;
        label = new int[rows][cols];
        order = new int[rows][cols];
        frontier = new IntQueue(Math.max(16, rows * cols / 8));
        clear();
    }

    /** Forgets every label and region. */
    public void clear() {
        for (int r = 0; r < rows; r++) {
            java.util.Arrays.fill(label[r], -1);
            java.util.Arrays.fill(order[r], -1);
        }
        regions.clear();
        frontier.clear();
        current = null;
        processed = 0;
        lastCol = -1;
        lastRow = -1;
    }

    /**
     * Seeds a new region at a cell. Returns the region, or null if the seed is
     * outside the mask or already belongs to a region.
     */
    public Region begin(int seedCol, int seedRow) {
        if (seedRow < 0 || seedCol < 0 || seedRow >= rows || seedCol >= cols
            || !mask[seedRow][seedCol] || label[seedRow][seedCol] != -1) {
            return null;
        }
        frontier.clear();
        current = new Region(regions.size(), seedCol, seedRow);
        regions.add(current);
        claim(seedCol, seedRow);
        return current;
    }

    /** Labels a cell and puts it on the frontier. */
    private void claim(int col, int row) {
        label[row][col] = current.id;
        frontier.enqueue(row * cols + col);
    }

    /**
     * One elementary operation: take one cell from the queue, count it into
     * the region, and enqueue its unlabelled neighbours that are in the mask.
     *
     * @return false if the current fill had already finished
     */
    public boolean step() {
        if (current == null || frontier.isEmpty()) {
            return false;
        }
        int cell = frontier.dequeue();
        int col = cell % cols;
        int row = cell / cols;
        order[row][col] = current.size;
        current.size++;
        current.sumCol += col;
        current.sumRow += row;
        current.minCol = Math.min(current.minCol, col);
        current.maxCol = Math.max(current.maxCol, col);
        current.minRow = Math.min(current.minRow, row);
        current.maxRow = Math.max(current.maxRow, row);
        processed++;
        lastCol = col;
        lastRow = row;
        tryClaim(col, row - 1);
        tryClaim(col + 1, row);
        tryClaim(col, row + 1);
        tryClaim(col - 1, row);
        return true;
    }

    private void tryClaim(int col, int row) {
        if (row >= 0 && col >= 0 && row < rows && col < cols && mask[row][col] && label[row][col] == -1) {
            claim(col, row);
        }
    }

    /** Finishes the current fill and returns the size of its region. */
    public int run() {
        while (step()) {
            // each call processes one cell
        }
        return current == null ? 0 : current.size;
    }

    /** Fills from a seed to completion. Returns the region, or null if the seed was not fillable. */
    public Region fill(int seedCol, int seedRow) {
        Region region = begin(seedCol, seedRow);
        if (region != null) {
            run();
        }
        return region;
    }

    /**
     * Labels every connected region of the mask: scans the grid row by row
     * and starts a fill at each masked cell that no earlier fill reached.
     *
     * @return the number of regions found
     */
    public int labelAll() {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (mask[r][c] && label[r][c] == -1) {
                    fill(c, r);
                }
            }
        }
        return regions.size();
    }

    public boolean finished() {
        return frontier.isEmpty();
    }

    public List<Region> regions() {
        return regions;
    }

    public Region region(int id) {
        return regions.get(id);
    }

    /** The region being filled (or last filled), or null. */
    public Region current() {
        return current;
    }

    /** Cells claimed but not yet processed, oldest first; each value is row * cols + col. */
    public IntQueue frontier() {
        return frontier;
    }

    /** Cells taken from the queue since the last {@link #clear}. */
    public long processed() {
        return processed;
    }

    public int lastCol() {
        return lastCol;
    }

    public int lastRow() {
        return lastRow;
    }
}
