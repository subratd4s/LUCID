package lucid.inspector;

import java.util.List;
import lucid.entities.Bird;
import lucid.entities.Flock;
import lucid.rendering.Palette;
import lucid.structures.SpatialHash;
import lucid.world.ForgottenSky;

/**
 * Spatial hashing. Draws the real grid the flock is hashed into, the number
 * of birds in each occupied cell, and the block of cells searched for the
 * followed bird's neighbours.
 */
public final class SpatialHashInspector implements ConceptInspector {
    private static final int QUERY_BG = 0x221E5C;
    private final ForgottenSky world;

    public SpatialHashInspector(ForgottenSky world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.SPATIAL;
    }

    /** The hash serves the flock, so the overview shows the flock and leaves this to 'inspect spatial'. */
    @Override
    public boolean overview() {
        return false;
    }

    private int screenRow(double worldY) {
        return (int) Math.floor(worldY / Flock.ASPECT);
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        Flock flock = world.flock;
        SpatialHash hash = flock.hash;
        double size = hash.cellSize();
        Bird bird = flock.selectedBird();
        int cx = hash.cellOf(bird.position.x);
        int cy = hash.cellOf(bird.position.y);
        int cellLeft = (int) (cx * size);
        int cellTop = screenRow(cy * size);
        o.label(Concept.SPATIAL, Math.max(0, Math.min(world.width - 1, cellLeft)),
            Math.max(0, Math.min(world.horizon - 1, cellTop)),
            focused ? "SPATIAL HASH  cell (" + cx + "," + cy + ") → bucket " + hash.bucketIndex(cx, cy)
                : "SPATIAL HASH");
        if (!focused) {
            return;
        }

        // The cells searched for this bird: every cell its perception circle overlaps.
        double radius = flock.params.perception;
        int qx0 = hash.cellOf(bird.position.x - radius);
        int qx1 = hash.cellOf(bird.position.x + radius);
        int qy0 = hash.cellOf(bird.position.y - radius);
        int qy1 = hash.cellOf(bird.position.y + radius);
        int left = (int) (qx0 * size);
        int right = (int) ((qx1 + 1) * size) - 1;
        int top = screenRow(qy0 * size);
        int bottom = screenRow((qy1 + 1) * size) - 1;
        for (int y = Math.max(0, top); y <= Math.min(world.horizon - 1, bottom); y++) {
            for (int x = Math.max(0, left); x <= Math.min(world.width - 1, right); x++) {
                o.highlight(x, y, QUERY_BG);
            }
        }

        // Grid corners and per-cell populations for the whole sky.
        int cellsX = (int) Math.ceil(world.width / size);
        int cellsY = (int) Math.ceil(world.horizon * Flock.ASPECT / size);
        for (int gy = 0; gy <= cellsY; gy++) {
            for (int gx = 0; gx <= cellsX; gx++) {
                int x = (int) (gx * size);
                int y = screenRow(gy * size);
                if (y >= world.horizon) {
                    continue;
                }
                o.mark(x, y, '┼', Palette.UI_DIM);
                int count = hash.countInCell(gx, gy);
                if (count > 0) {
                    o.text(x + 1, y, String.valueOf(count), Palette.UI_ACCENT, Palette.UI_BG);
                }
            }
        }
    }

    @Override
    public void describe(List<String> lines) {
        Flock flock = world.flock;
        SpatialHash hash = flock.hash;
        int n = flock.size();
        long brute = (long) n * (n - 1);
        lines.add("#SPATIAL HASH INSPECTOR");
        lines.add(String.format("Cell size       %.1f units (= perception)", hash.cellSize()));
        lines.add("Hash table      " + hash.bucketCount() + " buckets");
        lines.add("Items           " + hash.itemCount() + " birds");
        lines.add("Buckets in use  " + hash.occupiedBuckets());
        lines.add("Longest chain   " + hash.longestChain());
        lines.add("");
        lines.add("#Last simulation step");
        lines.add("Queries           " + flock.lastQueries);
        lines.add("Candidates tested " + flock.lastCandidates);
        lines.add("True neighbours   " + flock.lastNeighbourLinks);
        lines.add("Brute force       " + brute + "  (n × (n-1))");
        if (brute > 0) {
            lines.add(String.format("Work avoided      %.0f%%", 100.0 * (1 - (double) flock.lastCandidates / brute)));
        }
        lines.add("");
        lines.add("key = (x/size, y/size)");
        lines.add("bucket = hash(key) & (buckets-1)");
        lines.add("~Shaded block: cells searched for the");
        lines.add("~followed bird. Digits: birds per cell.");
    }

    @Override
    public boolean explain(List<String> lines) {
        Flock flock = world.flock;
        SpatialHash hash = flock.hash;
        Bird b = flock.selectedBird();
        double r = flock.params.perception;
        int cx = hash.cellOf(b.position.x);
        int cy = hash.cellOf(b.position.y);
        int qx0 = hash.cellOf(b.position.x - r);
        int qx1 = hash.cellOf(b.position.x + r);
        int qy0 = hash.cellOf(b.position.y - r);
        int qy1 = hash.cellOf(b.position.y + r);
        int cells = (qx1 - qx0 + 1) * (qy1 - qy0 + 1);
        int stored = 0;
        for (int y = qy0; y <= qy1; y++) {
            for (int x = qx0; x <= qx1; x++) {
                stored += hash.countInCell(x, y);
            }
        }
        lines.add("#SPATIAL HASH  ->  bird #" + b.id + "'s cell");
        lines.add(String.format("The bird at (%.1f, %.1f) is stored under key (%d, %d) = position / %.1f, "
            + "in bucket %d of %d.", b.position.x, b.position.y, cx, cy, hash.cellSize(), hash.bucketIndex(cx, cy),
            hash.bucketCount()));
        lines.add("To find its neighbours it does not test all " + (flock.size() - 1) + " other birds: it reads only "
            + "the " + cells + " cells its perception circle overlaps (shaded), which hold " + stored
            + " birds, then keeps the " + b.neighbourCount + " that are really within " + r + " units.");
        lines.add("Those neighbours are what Boids steers it by, so the hash decides which birds can influence it.");
        lines.add("~The table is cleared and refilled from every bird's position each step: O(n).");
        return true;
    }

    @Override
    public String next() {
        Flock flock = world.flock;
        flock.select(flock.selectedIndex() + 1);
        return "following bird #" + flock.selectedBird().id;
    }
}
