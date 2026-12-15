package lucid.inspector.forest;

import java.util.List;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Overlay;
import lucid.math.MathUtil;
import lucid.rendering.Palette;
import lucid.structures.SpatialHash;
import lucid.world.forest.ForestPalette;
import lucid.world.forest.SilentForest;

/**
 * Spatial hashing. Follows one firefly and draws the real hash grid around
 * it: the cells its separation query looks into, how many fireflies each
 * nearby cell holds, and links to the neighbours that are actually pushing
 * it away.
 */
public final class FireflyHashInspector implements ConceptInspector {
    private final SilentForest world;
    private final int[] buffer = new int[96];

    public FireflyHashInspector(SilentForest world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.SPATIAL;
    }

    @Override
    public boolean overview() {
        return false;
    }

    private static int screenRow(double unitsY) {
        return (int) Math.floor(unitsY / SilentForest.ASPECT);
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        if (world.flyCount == 0) {
            return;
        }
        SpatialHash hash = world.fireflyHash;
        int i = MathUtil.clamp(world.selectedFly, 0, world.flyCount - 1);
        double px = world.flyX[i];
        double py = world.flyY[i];
        double size = hash.cellSize();
        int cx = hash.cellOf(px);
        int cy = hash.cellOf(py);
        int fx = MathUtil.clamp((int) px, 0, world.width - 1);
        int fy = MathUtil.clamp(screenRow(py), 0, world.height - 1);
        o.label(Concept.SPATIAL, fx, fy, focused
            ? "SPATIAL HASH  cell (" + cx + "," + cy + ") -> bucket " + hash.bucketIndex(cx, cy) : "SPATIAL HASH");
        if (!focused) {
            return;
        }
        // The cells the separation query overlaps.
        double radius = SilentForest.SEPARATION;
        int qx0 = hash.cellOf(px - radius);
        int qx1 = hash.cellOf(px + radius);
        int qy0 = hash.cellOf(py - radius);
        int qy1 = hash.cellOf(py + radius);
        for (int y = screenRow(qy0 * size); y < screenRow((qy1 + 1) * size); y++) {
            for (int x = (int) (qx0 * size); x < (int) ((qx1 + 1) * size); x++) {
                o.highlight(x, y, ForestPalette.UI_CELL);
            }
        }
        // Grid corners and populations for the neighbourhood (the hash itself has no edges).
        for (int gy = cy - 3; gy <= cy + 4; gy++) {
            for (int gx = cx - 4; gx <= cx + 5; gx++) {
                int x = (int) (gx * size);
                int y = screenRow(gy * size);
                if (x < 0 || x >= world.width || y < 0 || y >= world.height) {
                    continue;
                }
                o.mark(x, y, '┼', Palette.UI_DIM);
                int count = hash.countInCell(gx, gy);
                if (count > 0) {
                    o.text(x + 1, y, String.valueOf(count), Palette.UI_ACCENT, Palette.UI_BG);
                }
            }
        }
        // Candidates the query returns; the ones truly within the radius are linked.
        int found = hash.query(px, py, radius, buffer);
        for (int k = 0; k < found; k++) {
            int j = buffer[k];
            if (j == i || j >= world.flyCount) {
                continue;
            }
            double dx = world.flyX[j] - px;
            double dy = world.flyY[j] - py;
            int ox = (int) world.flyX[j];
            int oy = screenRow(world.flyY[j]);
            if (dx * dx + dy * dy < radius * radius) {
                o.link(fx, fy, ox, oy, '·', Palette.UI_LINK);
                o.highlight(ox, oy, 0x4A3A12);
            }
        }
        o.highlight(fx, fy, Palette.UI_ACCENT);
    }

    @Override
    public void describe(List<String> lines) {
        SpatialHash hash = world.fireflyHash;
        long n = world.flyCount;
        long brute = n * (n - 1);
        lines.add("#SPATIAL HASH INSPECTOR");
        lines.add("Firefly " + (Math.min(world.selectedFly, Math.max(0, world.flyCount - 1)) + 1) + " of " + n
            + "   ('next')");
        lines.add(String.format("Cell size       %.0f x %.0f units", hash.cellSize(), hash.cellSize()));
        lines.add("                = 4 columns x 2 rows");
        lines.add("Hash table      " + hash.bucketCount() + " buckets");
        lines.add("Items           " + hash.itemCount() + " fireflies");
        lines.add("Buckets in use  " + hash.occupiedBuckets());
        lines.add("Longest chain   " + hash.longestChain());
        lines.add("");
        lines.add("#Last simulation step");
        lines.add("Queries            " + world.lastQueries);
        lines.add("Candidates tested  " + world.lastCandidates);
        lines.add("Too close (pushed) " + world.lastSeparations);
        lines.add("Brute force        " + brute + "  n(n-1)");
        if (brute > 0) {
            lines.add(String.format("Work avoided       %.1f%%", 100.0 * (1 - (double) world.lastCandidates / brute)));
        }
        lines.add("");
        lines.add("~Each firefly asks only the cells");
        lines.add(String.format("~within %.1f units, then moves away", SilentForest.SEPARATION));
        lines.add("~from neighbours: no clumps.");
    }

    @Override
    public String next() {
        if (world.flyCount == 0) {
            return null;
        }
        world.selectedFly = (world.selectedFly + 7) % world.flyCount;
        return "following firefly " + (world.selectedFly + 1) + " of " + world.flyCount;
    }
}
