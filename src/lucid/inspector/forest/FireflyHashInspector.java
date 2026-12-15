package lucid.inspector.forest;

import java.util.List;
import java.util.Locale;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Overlay;
import lucid.math.MathUtil;
import lucid.particles.Particle;
import lucid.particles.ParticleType;
import lucid.rendering.Palette;
import lucid.structures.ParticleList;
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

    /** The particle behind firefly index i: the i-th FREE particle of the list, as indexFireflies counts them. */
    private Particle particleOf(int i) {
        int n = 0;
        for (ParticleList.Node node = world.particles.list.head(); node != null; node = node.next) {
            if (node.particle.type == ParticleType.FREE) {
                if (n == i) {
                    return node.particle;
                }
                n++;
            }
        }
        return null;
    }

    /** What a firefly's home attractor is, in the order SilentForest.buildAttractors adds them. */
    private String homeName(int home) {
        int k = home;
        if (k < world.clusters.size()) {
            return "a mushroom ring";
        }
        k -= world.clusters.size();
        int ponds = 0;
        for (SilentForest.WaterBody w : world.waters) {
            if (!w.river) {
                ponds++;
            }
        }
        if (k < ponds) {
            return "a pond";
        }
        k -= ponds;
        if (k == 0) {
            return "the great tree's crown";
        }
        if (k == 1) {
            return "the great tree's roots";
        }
        k -= 2;
        return k < world.gateSites.size() ? "a gate" : "a river crossing";
    }

    @Override
    public boolean explain(List<String> lines) {
        if (world.flyCount == 0) {
            return false;
        }
        SpatialHash hash = world.fireflyHash;
        int i = MathUtil.clamp(world.selectedFly, 0, world.flyCount - 1);
        double px = world.flyX[i];
        double py = world.flyY[i];
        double radius = SilentForest.SEPARATION;
        int cx = hash.cellOf(px);
        int cy = hash.cellOf(py);
        // The same query and distance test steerFireflies ran for this firefly on the last step.
        int found = hash.query(px, py, radius, buffer);
        int close = 0;
        double pushX = 0;
        double pushY = 0;
        for (int k = 0; k < found; k++) {
            int j = buffer[k];
            if (j == i || j >= world.flyCount) {
                continue;
            }
            double dx = px - world.flyX[j];
            double dy = py - world.flyY[j];
            double d2 = dx * dx + dy * dy;
            if (d2 < radius * radius && d2 > 1e-9) {
                double d = Math.sqrt(d2);
                double push = (1 - d / radius) * 3.2 / d;
                pushX += dx * push;
                pushY += dy * push;
                close++;
            }
        }
        lines.add("#SPATIAL HASH  ->  firefly " + (i + 1) + " of " + world.flyCount);
        lines.add(String.format(Locale.ROOT, "At (%.1f, %.1f) units last step: hash cell (%d,%d) = position / %.0f,"
            + " chained in bucket %d of %d.", px, py, cx, cy, hash.cellSize(), hash.bucketIndex(cx, cy),
            hash.bucketCount()));
        lines.add(String.format(Locale.ROOT, "Its separation query read only cells within %.1f units: %d"
            + " candidates (itself included) of %d fireflies.", radius, found, world.flyCount));
        lines.add(close == 0 ? String.format(Locale.ROOT, "None is closer than %.1f units, so nothing pushes it"
            + " apart.", radius)
            : String.format(Locale.ROOT, "%d %s closer than %.1f and push%s it away, harder the closer:"
                + " (%+.1f, %+.1f) units/s2.", close, close == 1 ? "is" : "are", radius, close == 1 ? "es" : "",
                pushX, pushY));
        Particle p = particleOf(i);
        if (p != null && Math.abs(p.x - px) < 2 && Math.abs(p.y * SilentForest.ASPECT - py) < 2) {
            int home = p.tag & 0xFF;
            String homeText = "";
            if (home < world.attractors.size()) {
                SilentForest.Attractor a = world.attractors.get(home);
                double hx = a.x - px;
                double hy = a.y * SilentForest.ASPECT - py;
                double d = Math.sqrt(hx * hx + hy * hy);
                homeText = String.format(Locale.ROOT, " and is pulled home to %s beyond %.0f (now %.1f: %s)",
                    homeName(home), a.radius, d, d > a.radius ? "pulling" : "no pull");
            }
            double vy = p.vy * SilentForest.ASPECT;
            lines.add(String.format(Locale.ROOT, "Why it moves: it also wanders on its own sines, leans with the"
                + " wind (%.2f)%s. Speed %.1f units/s.", world.atmosphere.wind, homeText,
                Math.sqrt(p.vx * p.vx + vy * vy)));
            lines.add(String.format(Locale.ROOT, "~Glow %.0f%%: its own blink, not the hash.",
                p.brightness * 100));
        }
        return true;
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
