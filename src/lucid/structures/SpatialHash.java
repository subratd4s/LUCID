package lucid.structures;

import java.util.Arrays;

/**
 * Uniform-grid spatial hash for fast "who is near me?" queries.
 *
 * Space is cut into square cells of side {@code cellSize}. A point's cell
 * (cx, cy) is hashed to a bucket; each bucket is a chain of item ids threaded
 * through the {@code next} array (separate chaining, with no per-item
 * objects). To find neighbours within a radius, only the few cells the query
 * circle overlaps are inspected instead of every item in the world.
 *
 *   rebuild   O(n)
 *   query     O(k) where k = items in the overlapped cells (about 3x3 cells)
 *   all-pairs O(n * k) instead of the brute-force O(n^2)
 *
 * The structure is rebuilt from scratch every simulation step; clearing is
 * one Arrays.fill and insertion is O(1), so that is cheaper than tracking
 * which birds changed cells.
 */
public final class SpatialHash {
    private final double cellSize;
    private final int[] bucketHead;
    private final int[] next;
    private final int[] itemCellX;
    private final int[] itemCellY;
    private final int mask;
    private int itemCount;

    private long queries;
    private long candidates;

    /**
     * @param cellSize side of one grid cell (use the largest query radius)
     * @param capacity maximum number of items
     */
    public SpatialHash(double cellSize, int capacity) {
        this.cellSize = cellSize;
        int buckets = 16;
        while (buckets < capacity * 2) {
            buckets <<= 1;
        }
        bucketHead = new int[buckets];
        mask = buckets - 1;
        next = new int[capacity];
        itemCellX = new int[capacity];
        itemCellY = new int[capacity];
        clear();
    }

    public void clear() {
        Arrays.fill(bucketHead, -1);
        itemCount = 0;
    }

    /** Grid coordinate containing world coordinate {@code v}. */
    public int cellOf(double v) {
        return (int) Math.floor(v / cellSize);
    }

    /** Hash of a grid cell to a bucket index. */
    public int bucketIndex(int cx, int cy) {
        int h = (cx * 73856093) ^ (cy * 19349663);
        h ^= h >>> 15;
        return h & mask;
    }

    /** Inserts item {@code id} at the head of its cell's chain. O(1). */
    public void insert(int id, double x, double y) {
        int cx = cellOf(x);
        int cy = cellOf(y);
        int b = bucketIndex(cx, cy);
        itemCellX[id] = cx;
        itemCellY[id] = cy;
        next[id] = bucketHead[b];
        bucketHead[b] = id;
        itemCount++;
    }

    /**
     * Collects the ids of every item in the cells overlapped by the circle
     * (x, y, radius). These are candidates: the caller still applies the exact
     * distance test. Two different cells can share a bucket (a hash
     * collision), so each chained item is checked against the wanted cell.
     *
     * @return number of ids written to {@code out}
     */
    public int query(double x, double y, double radius, int[] out) {
        int minX = cellOf(x - radius);
        int maxX = cellOf(x + radius);
        int minY = cellOf(y - radius);
        int maxY = cellOf(y + radius);
        int n = 0;
        for (int cy = minY; cy <= maxY; cy++) {
            for (int cx = minX; cx <= maxX; cx++) {
                for (int id = bucketHead[bucketIndex(cx, cy)]; id != -1; id = next[id]) {
                    if (itemCellX[id] == cx && itemCellY[id] == cy && n < out.length) {
                        out[n++] = id;
                    }
                }
            }
        }
        queries++;
        candidates += n;
        return n;
    }

    /** Number of items stored in one grid cell. */
    public int countInCell(int cx, int cy) {
        int n = 0;
        for (int id = bucketHead[bucketIndex(cx, cy)]; id != -1; id = next[id]) {
            if (itemCellX[id] == cx && itemCellY[id] == cy) {
                n++;
            }
        }
        return n;
    }

    public int occupiedBuckets() {
        int n = 0;
        for (int head : bucketHead) {
            if (head != -1) {
                n++;
            }
        }
        return n;
    }

    public int longestChain() {
        int longest = 0;
        for (int head : bucketHead) {
            int len = 0;
            for (int id = head; id != -1; id = next[id]) {
                len++;
            }
            longest = Math.max(longest, len);
        }
        return longest;
    }

    public double cellSize() {
        return cellSize;
    }

    public int bucketCount() {
        return bucketHead.length;
    }

    public int itemCount() {
        return itemCount;
    }

    public long queries() {
        return queries;
    }

    public long candidates() {
        return candidates;
    }

    public void resetStats() {
        queries = 0;
        candidates = 0;
    }
}
