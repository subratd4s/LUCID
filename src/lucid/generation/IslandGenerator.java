package lucid.generation;

import lucid.math.MathUtil;
import lucid.math.Noise;
import lucid.rendering.Color;
import lucid.rendering.Glyphs;
import lucid.rendering.Layer;
import lucid.rendering.Palette;
import lucid.rendering.Sprite;
import lucid.structures.SceneNode;
import lucid.util.Rng;

/**
 * Procedurally builds one floating island as a scene tree:
 *
 *   island
 *   ├── rock                    irregular underside, tapering to points
 *   ├── temple                  (optional)
 *   │   ├── stylobate           the stepped base
 *   │   ├── column[0..n]        some broken short
 *   │   ├── entablature         the beam, missing where columns fell
 *   │   ├── pediment            the triangular gable
 *   │   └── lamp                a small warm light
 *   ├── arch / wall / portal    (optional ruins)
 *   └── chain[0..k]             hanging from the rock, each ending in a lantern
 *
 * Local coordinates: (0, 0) is the left end of the island's top surface;
 * y grows downward, so architecture has negative y and rock has positive y.
 */
public final class IslandGenerator {
    private IslandGenerator() {
    }

    /** What to build. */
    public static final class Spec {
        public String name = "island";
        public int width = 20;
        /** Maximum rock thickness in rows. */
        public double maxDepth = 5;
        /** Temple columns; 0 for no temple. */
        public int columns;
        public int columnHeight = 4;
        public boolean arch;
        public boolean wall;
        public boolean portal;
        /** Rows available below the surface before the horizon; rock and chains must fit in it. */
        public int clearance = 99;
        /** +1 if the moon is to the right of this island, -1 if to the left. */
        public int moonDir = 1;
    }

    public static SceneNode build(Spec s, Rng rng, Noise noise) {
        SceneNode island = new SceneNode(s.name, "island");
        int w = s.width;
        double noiseOffset = rng.range(0, 500);

        // --- Rock: a depth profile, thick in the middle and ragged underneath ---
        double[] depth = new double[w];
        double centre = w * rng.range(0.42, 0.58);
        for (int x = 0; x < w; x++) {
            double u = edgeDistance(x, centre, w);
            double profile = Math.pow(Math.max(0, 1 - Math.pow(Math.abs(u), 1.8)), 0.75);
            depth[x] = s.maxDepth * profile * (0.55 + 0.45 * noise.value1(noiseOffset + x * 0.4));
        }
        int spikes = 1 + w / 9;
        for (int i = 0; i < spikes; i++) {
            int x = rng.rangeInt(2, Math.max(2, w - 3));
            double extra = rng.range(0.7, 2.0) * Math.min(1.0, depth[x] / 1.5);
            depth[x] += extra;
            if (x + 1 < w) {
                depth[x + 1] += extra * 0.35;
            }
        }

        // Never let the rock reach below the space the composition allows.
        for (int x = 0; x < w; x++) {
            depth[x] = Math.min(depth[x], Math.max(0.3, s.clearance - 0.6));
        }

        Sprite rock = new Sprite();
        for (int x = 0; x < w; x++) {
            double u = edgeDistance(x, centre, w);
            double moonSide = Math.max(0, u * s.moonDir);
            double bottom = 0.5 + depth[x]; // the rock spans rows 0.5 .. bottom
            double grain = noise.value1(noiseOffset + 90 + x * 0.7);
            int lip = Color.lerp(Palette.ROCK_LIT, Palette.LIP, 0.3 + 0.5 * grain + 0.2 * moonSide);
            rock.put(x, 0, Glyphs.UPPER_HALF, lip,
                depth[x] > 0.25 ? rockColor(noise, noiseOffset, x, 0, s.maxDepth, moonSide) : Layer.NONE);
            for (int r = 1; r < 40; r++) {
                int color = rockColor(noise, noiseOffset, x, r, s.maxDepth, moonSide);
                if (bottom >= r + 1) {
                    rock.put(x, r, Glyphs.FULL, color, color);
                } else {
                    if (bottom >= r + 0.5) {
                        rock.put(x, r, Glyphs.UPPER_HALF, color);
                    }
                    break;
                }
            }
        }
        island.add(new SceneNode("rock", "rock", 0, 0, rock));

        // --- Architecture on the surface ---
        int cursor = 2; // next free column on the surface
        if (s.columns > 0) {
            int templeWidth = s.columns * 3;
            int tx = Math.max(1, (w - templeWidth) / 2);
            island.add(temple(s, rng, tx));
            cursor = tx + templeWidth + 1;
        }
        if (s.portal) {
            int px = Math.max(1, (w - 7) / 2);
            island.add(portalRing(px));
            cursor = px + 8;
        }
        if (s.arch && cursor + 5 <= w - 1) {
            island.add(arch(rng, cursor));
            cursor += 7;
        } else if (s.arch) {
            island.add(arch(rng, Math.max(0, (w - 5) / 2)));
            cursor = w;
        }
        if (s.wall) {
            int wallWidth = rng.rangeInt(3, 5);
            int wx = (cursor + wallWidth <= w - 1) ? cursor : 1;
            if (wx + wallWidth <= w) {
                island.add(wall(rng, wx, wallWidth));
            }
        }

        // --- Chains with lanterns hanging beneath the rock ---
        int chains = Math.max(1, w / 10);
        int lastX = -10;
        for (int i = 0; i < chains; i++) {
            int x = rng.rangeInt(2, Math.max(2, w - 3));
            int length = rng.rangeInt(1, 3);
            if (depth[x] < 1.2 || Math.abs(x - lastX) < 4) {
                continue;
            }
            int top = (int) Math.ceil(0.5 + depth[x]);
            length = Math.min(length, s.clearance - top - 1);
            if (length < 1) {
                continue;
            }
            lastX = x;
            SceneNode chain = new SceneNode("chain[" + i + "]", "chain", x, top, null);
            Sprite links = new Sprite();
            for (int k = 0; k < length; k++) {
                links.put(0, k, '┆', Palette.STONE_DARK);
            }
            chain.sprite = links;
            Sprite lantern = new Sprite().put(0, 0, Glyphs.DIAMOND, Palette.WARM);
            chain.add(new SceneNode("lantern", "light", 0, length, lantern));
            island.add(chain);
        }
        return island;
    }

    /** -1 at the left edge, 0 at the (off-centre) middle, +1 at the right edge. */
    private static double edgeDistance(int x, double centre, int w) {
        double half = (x + 0.5 < centre) ? centre : (w - centre);
        return (x + 0.5 - centre) / half;
    }

    private static int rockColor(Noise noise, double offset, int x, int row, double maxDepth, double moonSide) {
        double t = MathUtil.clamp(row / (maxDepth + 1), 0, 1);
        int base = Color.lerp(Palette.ROCK_MID, Palette.ROCK_DARK, t);
        double n = noise.value2(offset + x * 0.55, row * 0.9);
        base = Color.lerp(base, Palette.ROCK_LIT, Math.max(0, n - 0.55) * 1.1 * (1 - t));
        return Color.lerp(base, Palette.ROCK_LIT, 0.25 * moonSide);
    }

    private static SceneNode temple(Spec s, Rng rng, int tx) {
        int n = s.columns;
        int full = s.columnHeight;
        int width = n * 3;
        SceneNode temple = new SceneNode("temple", "temple");
        temple.x = tx;

        Sprite base = new Sprite();
        for (int x = 0; x < width; x++) {
            base.put(x, -1, Glyphs.LOWER_HALF, Palette.STONE_SHADE);
        }
        temple.add(new SceneNode("stylobate", "stylobate", 0, 0, base));

        // Columns: most stand to full height, a few are broken.
        boolean[] intact = new boolean[n];
        for (int i = 0; i < n; i++) {
            boolean broken = n > 2 && i != 0 && rng.chance(0.24);
            int height = broken ? rng.rangeInt(1, Math.max(1, full - 2)) : full;
            intact[i] = !broken;
            double light = s.moonDir > 0 ? (double) i / Math.max(1, n - 1) : 1 - (double) i / Math.max(1, n - 1);
            int color = Color.lerp(Palette.STONE_SHADE, Palette.STONE, 0.35 + 0.65 * light);
            Sprite shaft = new Sprite();
            for (int k = 0; k < height; k++) {
                shaft.put(0, -2 - k, '║', color);
            }
            temple.add(new SceneNode("column[" + i + "]", "column", 1 + 3 * i, 0, shaft));
        }

        // The beam survives only where both of the columns carrying it survive.
        boolean[] roofed = new boolean[width];
        for (int x = 0; x < width; x++) {
            int left = MathUtil.clamp((x - 1) / 3, 0, n - 1);
            int right = MathUtil.clamp((x + 1) / 3, 0, n - 1);
            roofed[x] = intact[left] && intact[right];
        }
        int beamRow = -2 - full;
        Sprite beam = new Sprite();
        Sprite gable = new Sprite();
        double peak = MathUtil.clamp(width * 0.13, 1.2, 2.8);
        int gableColor = Color.lerp(Palette.STONE, Palette.STONE_SHADE, 0.35);
        for (int x = 0; x < width; x++) {
            if (!roofed[x]) {
                continue;
            }
            beam.put(x, beamRow, Glyphs.LOWER_HALF, Palette.STONE);
            double rise = peak * (1 - Math.abs(x + 0.5 - width / 2.0) / (width / 2.0));
            int fullRows = (int) Math.floor(rise);
            int eighths = (int) Math.round((rise - fullRows) * 8);
            for (int k = 0; k < fullRows; k++) {
                gable.put(x, beamRow - 1 - k, Glyphs.FULL, gableColor, gableColor);
            }
            if (eighths >= 1) {
                gable.put(x, beamRow - 1 - fullRows, Glyphs.lowerBlock(Math.min(8, eighths)), gableColor);
            }
        }
        if (!beam.isEmpty()) {
            temple.add(new SceneNode("entablature", "entablature", 0, 0, beam));
            temple.add(new SceneNode("pediment", "pediment", 0, 0, gable));
        }

        Sprite lamp = new Sprite().put(0, 0, Glyphs.BULLET, Palette.WARM);
        temple.add(new SceneNode("lamp", "light", 2 + 3 * (n / 2), -2, lamp));
        return temple;
    }

    private static SceneNode arch(Rng rng, int x) {
        Sprite sprite = new Sprite();
        boolean ruined = rng.chance(0.5);
        int rightHeight = ruined ? 1 : 3;
        for (int k = 0; k < 3; k++) {
            sprite.put(0, -1 - k, '║', Palette.STONE);
        }
        for (int k = 0; k < rightHeight; k++) {
            sprite.put(4, -1 - k, '║', Palette.STONE_SHADE);
        }
        int span = ruined ? 3 : 5;
        for (int i = 0; i < span; i++) {
            sprite.put(i, -4, Glyphs.LOWER_HALF, Palette.STONE);
        }
        return new SceneNode("arch", "arch", x, 0, sprite);
    }

    private static SceneNode wall(Rng rng, int x, int width) {
        Sprite sprite = new Sprite();
        double height = rng.range(1.2, 2.6);
        for (int i = 0; i < width; i++) {
            height = MathUtil.clamp(height + rng.range(-0.9, 0.9), 0.6, 3.0);
            int fullRows = (int) Math.floor(height);
            int eighths = (int) Math.round((height - fullRows) * 8);
            int color = Color.lerp(Palette.STONE_DARK, Palette.STONE_SHADE, rng.range(0.2, 0.9));
            for (int k = 0; k < fullRows; k++) {
                sprite.put(i, -1 - k, Glyphs.FULL, color, color);
            }
            if (eighths >= 1) {
                sprite.put(i, -1 - fullRows, Glyphs.lowerBlock(Math.min(8, eighths)), color);
            }
        }
        return new SceneNode("wall", "wall", x, 0, sprite);
    }

    /** A standing stone ring, 7 cells wide and 4 rows tall. The glow inside is painted live. */
    private static SceneNode portalRing(int x) {
        Sprite ring = new Sprite();
        int stone = Palette.STONE_SHADE;
        ring.put(1, -4, Glyphs.LOWER_HALF, stone);
        ring.put(2, -4, Glyphs.UPPER_HALF, stone);
        ring.put(3, -4, Glyphs.UPPER_HALF, Palette.STONE);
        ring.put(4, -4, Glyphs.UPPER_HALF, stone);
        ring.put(5, -4, Glyphs.LOWER_HALF, stone);
        for (int row = -3; row <= -2; row++) {
            ring.put(0, row, Glyphs.FULL, stone, stone);
            ring.put(6, row, Glyphs.FULL, stone, stone);
        }
        ring.put(1, -1, Glyphs.UPPER_HALF, stone);
        ring.put(2, -1, Glyphs.LOWER_HALF, stone);
        ring.put(3, -1, Glyphs.LOWER_HALF, stone);
        ring.put(4, -1, Glyphs.LOWER_HALF, stone);
        ring.put(5, -1, Glyphs.UPPER_HALF, stone);
        return new SceneNode("portal", "portal", x, 0, ring);
    }
}
