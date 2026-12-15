package lucid.world.forest;

import java.util.ArrayList;
import java.util.List;
import lucid.math.MathUtil;
import lucid.particles.Particle;
import lucid.particles.ParticleType;
import lucid.rendering.Color;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Glyphs;
import lucid.rendering.Layer;
import lucid.structures.BranchNode;
import lucid.structures.NavGrid;
import lucid.structures.ParticleList;

/**
 * Turns the state of The Silent Forest into layers. It reads the world and
 * writes layers; it changes nothing in the simulation, so the same state
 * always paints the same frame and a paused forest holds perfectly still.
 *
 * Layer use in this dream, back to front:
 *   SKY           the dark between the far trunks, the far trees, the forest floor and its water
 *   MOUNTAINS     light lying on the floor: mushroom glow and the bioluminescent pulse (tints)
 *   FOG           fog between the far trees and the standing trees (tints)
 *   ARCHITECTURE  everything that stands on the floor, drawn from back row to front row:
 *                 rocks, gates, mushrooms, trees, creatures (the painter's algorithm, by row)
 *   ENTITIES      thin mist in front of the standing trees (tints)
 *   FOREGROUND    the huge dark trunks that frame the picture
 *   PARTICLES     fireflies and gate sparks
 *
 * Things that never change (the backdrop gradient, the far trees, the ground)
 * are painted once into caches and copied each frame.
 */
public final class SilentForestPainter {

    /** The colours one depth layer of trees is drawn with. */
    private static final class Tone {
        int trunk;
        int rim;
        int branch;
        int leafDark;
        int leaf;
        int leafLit;
        int leafBright;
        boolean detail;
        /** Branches thinner than this (in cells) are too fine to see at this distance. */
        double minTwig;
    }

    private SilentForest cachedFor;
    private int[][] backdropBase;
    private float[][] backdropGlow;
    private Layer farCache;
    private int[][] groundColor;
    private char[][] groundGlyph;
    private int[][] groundFg;
    /** Scratch buffer in which one tree's leaf clusters are summed before being drawn. */
    private float[][] cover;
    private List<List<ForestTree>> treesByRow;
    private List<List<SilentForest.Rock>> rocksByRow;
    private List<List<SilentForest.Mushroom>> capsByRow;
    private final Tone tone = new Tone();
    private boolean farMode;
    private int coverLeft;
    private int coverRight;
    private int coverTop;
    private int coverBottom;

    public void render(SilentForest w, Compositor c, FrameBuffer target) {
        if (cachedFor != w) {
            buildCaches(w);
        }
        c.clear(Compositor.SKY, Compositor.PARTICLES);
        Layer sky = c.layer(Compositor.SKY);
        paintBackdrop(w, sky);
        paintFloor(w, sky);
        paintFloorLight(w, c.layer(Compositor.MOUNTAINS));
        paintFog(w, c.layer(Compositor.FOG), c.layer(Compositor.ENTITIES));
        paintStanding(w, c.layer(Compositor.ARCHITECTURE));
        paintNear(w, c.layer(Compositor.FOREGROUND));
        paintParticles(w, c.layer(Compositor.PARTICLES));
        c.compose(target, Compositor.SKY, Compositor.PARTICLES);
    }

    // ------------------------------------------------------------------ caches

    private void buildCaches(SilentForest w) {
        cachedFor = w;
        int width = w.width;
        int height = w.height;
        cover = new float[height][width];

        // Backdrop: a black-teal gradient with a cold glow low between the trunks, strongest behind the hero.
        backdropBase = new int[w.floorTop][width];
        backdropGlow = new float[w.floorTop][width];
        double glowX = w.hero.baseX + (w.heroLeft ? width * 0.08 : -width * 0.08);
        for (int y = 0; y < w.floorTop; y++) {
            double v = w.floorTop <= 1 ? 1 : (double) y / (w.floorTop - 1);
            int base = Color.lerp(ForestPalette.NIGHT_TOP, ForestPalette.NIGHT_MID, MathUtil.smoothstep(0, 0.55, v));
            base = Color.lerp(base, ForestPalette.NIGHT_LOW, MathUtil.smoothstep(0.4, 1, v));
            for (int x = 0; x < width; x++) {
                double side = (x + 0.5 - glowX) / (width * 0.36);
                double glow = Math.pow(v, 2.4) * (0.42 + 0.58 * Math.exp(-side * side))
                    * (0.75 + 0.5 * w.noise.fbm2(x * 0.045 + 9, y * 0.22 + 4, 2));
                backdropBase[y][x] = base;
                backdropGlow[y][x] = (float) glow;
            }
        }

        // Far trees: grown by the same recursive generator, but they never move, so they are drawn once.
        // They are pure silhouettes: each is drawn as "the backdrop behind it, darkened", so a far
        // trunk shows against the glow and dissolves into the dark higher up. While drawing, the
        // colour holds only the darkening factor (as a grey level); the pass below applies it.
        farCache = new Layer("far-trees", width, height);
        farMode = true;
        for (ForestTree t : w.farTrees) {
            farTone(t.tone);
            drawTree(w, farCache, t, 0);
        }
        farMode = false;
        for (int y = 0; y < w.floorTop; y++) {
            for (int x = 0; x < width; x++) {
                int behind = Color.lerp(backdropBase[y][x], ForestPalette.COLD_GLOW,
                    Math.min(0.9, backdropGlow[y][x]));
                if (farCache.bg[y][x] != Layer.NONE) {
                    farCache.bg[y][x] = Color.scale(behind, Color.r(farCache.bg[y][x]) / 255.0);
                }
                if (farCache.glyph[y][x] != 0) {
                    farCache.fg[y][x] = Color.scale(behind, Color.r(farCache.fg[y][x]) / 255.0);
                }
            }
        }

        // Ground.
        groundColor = new int[w.floorRows][width];
        groundGlyph = new char[w.floorRows][width];
        groundFg = new int[w.floorRows][width];
        NavGrid grid = w.grid;
        char[] tufts = {',', '\'', '`', '.', '"', ','};
        for (int r = 0; r < w.floorRows; r++) {
            double t = w.floorRows <= 1 ? 0 : (double) r / (w.floorRows - 1);
            int base = Color.lerp(ForestPalette.GROUND_FAR, ForestPalette.GROUND_NEAR, Math.pow(t, 0.75));
            for (int x = 0; x < width; x++) {
                double moss = w.noise.fbm2(x * 0.09 + 21, r * 0.55 + 7, 3);
                int color = Color.lerp(base, ForestPalette.MOSS, MathUtil.smoothstep(0.5, 0.78, moss) * 0.55);
                color = Color.lerp(color, ForestPalette.SHADOW, MathUtil.smoothstep(0.48, 0.2, moss) * 0.45);
                if (touchesWater(grid, x, r)) {
                    color = Color.lerp(color, ForestPalette.WATER_SHALLOW, 0.4); // wet bank
                }
                groundColor[r][x] = color;
                double h = w.noise.lattice(x * 7 + 1, r * 11 + 3);
                if (grid.terrain[r][x] == NavGrid.GROUND && h > 0.93) {
                    groundGlyph[r][x] = tufts[(int) ((h - 0.93) / 0.07 * tufts.length) % tufts.length];
                    groundFg[r][x] = Color.lerp(color, ForestPalette.TUFT, 0.75 - 0.3 * t);
                }
            }
        }
        // Each standing tree lays a soft shadow around its foot.
        for (ForestTree tree : w.standing) {
            double reach = (tree.footRight - tree.footLeft) / 2.0 + 3.5;
            double centre = (tree.footLeft + tree.footRight) / 2.0;
            for (int r = tree.gridRow; r <= Math.min(w.floorRows - 1, tree.gridRow + 1); r++) {
                for (int x = (int) (centre - reach); x <= (int) (centre + reach); x++) {
                    if (x < 0 || x >= width) {
                        continue;
                    }
                    double d = Math.abs(x - centre) / reach;
                    double a = (1 - d * d) * (r == tree.gridRow ? 0.6 : 0.3);
                    if (a > 0) {
                        groundColor[r][x] = Color.lerp(groundColor[r][x], ForestPalette.SHADOW, a);
                    }
                }
            }
        }

        // Buckets by floor row, so standing things can be drawn back to front.
        treesByRow = new ArrayList<>();
        rocksByRow = new ArrayList<>();
        capsByRow = new ArrayList<>();
        for (int r = 0; r < w.floorRows; r++) {
            treesByRow.add(new ArrayList<>());
            rocksByRow.add(new ArrayList<>());
            capsByRow.add(new ArrayList<>());
        }
        for (ForestTree tree : w.standing) {
            treesByRow.get(MathUtil.clamp(tree.gridRow, 0, w.floorRows - 1)).add(tree);
        }
        for (SilentForest.Rock rock : w.rocks) {
            rocksByRow.get(rock.row).add(rock);
        }
        for (SilentForest.MushroomCluster cluster : w.clusters) {
            for (SilentForest.Mushroom m : cluster.caps) {
                capsByRow.get(m.row).add(m);
            }
        }
    }

    private static boolean touchesWater(NavGrid grid, int col, int row) {
        if (grid.water[row][col]) {
            return false;
        }
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (grid.inBounds(col + dc, row + dr) && grid.water[row + dr][col + dc]) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- backdrop

    private void paintBackdrop(SilentForest w, Layer sky) {
        double light = w.atmosphere.moonlight;
        for (int y = 0; y < w.floorTop; y++) {
            for (int x = 0; x < w.width; x++) {
                int bg = Color.lerp(backdropBase[y][x], ForestPalette.COLD_GLOW,
                    Math.min(0.9, backdropGlow[y][x] * light));
                int cachedBg = farCache.bg[y][x];
                char g = farCache.glyph[y][x];
                if (cachedBg != Layer.NONE) {
                    bg = cachedBg;
                }
                sky.put(x, y, g == 0 ? ' ' : g, farCache.fg[y][x], bg);
            }
        }
    }

    // ------------------------------------------------------------------- floor

    private void paintFloor(SilentForest w, Layer sky) {
        NavGrid grid = w.grid;
        double time = w.time();
        double light = 0.85 + 0.15 * w.atmosphere.moonlight;
        for (int r = 0; r < w.floorRows; r++) {
            int y = w.floorTop + r;
            double centre = w.riverCentre[r];
            double half = w.riverHalf[r];
            for (int x = 0; x < w.width; x++) {
                if (!grid.water[r][x]) {
                    char g = groundGlyph[r][x];
                    sky.put(x, y, g == 0 ? ' ' : g, groundFg[r][x], Color.scale(groundColor[r][x], light));
                    continue;
                }
                // What a water cell looks like depends on the region flood fill put it in.
                int id = grid.waterRegion[r][x];
                boolean river = id >= 0 && id < w.waters.size() && w.waters.get(id).river;
                int color;
                char glyph = ' ';
                int fg = 0;
                if (river) {
                    // A river flows: wave crests travel downstream (toward the viewer), following the meander.
                    double across = (x + 0.5 - centre) / Math.max(1, half);
                    double depth = Math.max(0, 1 - across * across);
                    double phase = r * 1.9 - time * 2.6 + w.noise.value1(x * 0.41 + 5) * 4 + (x - centre) * 0.25;
                    double crest = Math.sin(phase);
                    color = Color.lerp(ForestPalette.WATER_SHALLOW, ForestPalette.WATER_DEEP, 0.25 + 0.6 * depth);
                    color = Color.lerp(color, ForestPalette.WATER_FLOW, 0.34 + 0.24 * crest);
                    // Far up the river the water mirrors the cold glow between the trunks.
                    color = Color.lerp(color, ForestPalette.COLD_GLOW, 0.3 * Math.max(0, 1 - r / (w.floorRows * 0.45)));
                    if (crest > 0.78 && w.noise.value2(x * 0.7 + 3, r * 1.3 - time * 1.1) > 0.42) {
                        glyph = crest > 0.94 ? '━' : '─';
                        fg = Color.lerp(color, ForestPalette.WATER_GLINT, 0.35 + 0.35 * depth);
                    }
                } else {
                    // A pond is still: it only breathes with a faint glow and a slow ring of ripples.
                    SilentForest.WaterBody body = id >= 0 && id < w.waters.size() ? w.waters.get(id) : null;
                    double cx = body == null ? x : body.region.centreCol();
                    double cy = body == null ? r : body.region.centreRow();
                    double dx = x - cx;
                    double dy = (r - cy) * SilentForest.ASPECT;
                    double d = Math.sqrt(dx * dx + dy * dy);
                    double breath = 0.5 + 0.5 * Math.sin(time * 0.45 + cx);
                    color = Color.lerp(ForestPalette.WATER_DEEP, ForestPalette.POND_GLOW,
                        (0.16 + 0.14 * breath) * Math.exp(-d * d / 60.0) + 0.06);
                    double ring = d - ((time * 0.7 + cx) % 9.0);
                    if (Math.abs(ring) < 0.5 && w.noise.lattice(x * 5 + 2, r * 3 + 9) > 0.45) {
                        glyph = '─';
                        fg = Color.lerp(color, ForestPalette.WATER_GLINT, 0.28);
                    }
                }
                if (grid.terrain[r][x] == NavGrid.FORD) {
                    SilentForest.Ford ford = fordAt(w, r);
                    if (ford != null && ford.log) {
                        boolean end = x == ford.colFrom || x == ford.colTo;
                        sky.put(x, y, end ? '━' : '═', ForestPalette.LOG_LIT, ForestPalette.LOG);
                    } else {
                        boolean big = (x + r) % 2 == 0;
                        sky.put(x, y, big ? '▄' : '▂', Color.scale(ForestPalette.STEPPING_STONE, big ? 1.0 : 0.7),
                            color);
                    }
                } else {
                    sky.put(x, y, glyph, fg, Color.scale(color, light));
                }
            }
        }
    }

    private static SilentForest.Ford fordAt(SilentForest w, int row) {
        for (SilentForest.Ford f : w.fords) {
            if (f.row == row) {
                return f;
            }
        }
        return null;
    }

    /** Light lying on the ground: the steady glow of each mushroom ring and the travelling pulse. */
    private void paintFloorLight(SilentForest w, Layer layer) {
        double time = w.time();
        double light = w.atmosphere.moonlight;
        for (SilentForest.MushroomCluster cluster : w.clusters) {
            double glow = (0.2 + 0.06 * Math.sin(time * 0.6 + cluster.col)) * light + 0.5 * w.flare(cluster);
            double reach = 5.5;
            for (int r = cluster.row - 3; r <= cluster.row + 3; r++) {
                for (int x = cluster.col - 6; x <= cluster.col + 6; x++) {
                    double dx = (x - cluster.col) / reach;
                    double dy = (r - cluster.row) * SilentForest.ASPECT / reach;
                    double d = dx * dx + dy * dy;
                    if (d < 1 && r >= 0) {
                        layer.tint(x, w.floorTop + r, ForestPalette.BIO_GLOW, glow * (1 - d) * (1 - d));
                    }
                }
            }
        }
        if (w.pulseActive()) {
            for (int r = 0; r < w.floorRows; r++) {
                for (int x = 0; x < w.width; x++) {
                    double p = w.pulseAt(x, r);
                    if (p > 0.03) {
                        layer.tint(x, w.floorTop + r, ForestPalette.BIO_GLOW, 0.5 * p);
                    }
                }
            }
        }
    }

    // --------------------------------------------------------------------- fog

    /**
     * Two sheets of fog: a thick one behind the standing trees (it swallows
     * the feet of the far trees) and a thin one in front of them.
     */
    private void paintFog(SilentForest w, Layer behind, Layer front) {
        double fog = w.atmosphere.fog;
        double time = w.time();
        int bandTop = Math.max(0, w.floorTop - Math.max(3, (int) (w.floorTop * (0.3 + 0.35 * fog))));
        int bandBottom = Math.min(w.height - 1, w.floorTop + Math.max(1, w.floorRows / 4));
        for (int y = bandTop; y <= bandBottom; y++) {
            double v = y < w.floorTop ? (double) (y - bandTop + 1) / (w.floorTop - bandTop + 1)
                : 1 - (double) (y - w.floorTop + 1) / (bandBottom - w.floorTop + 2);
            double envelope = v * v;
            for (int x = 0; x < w.width; x++) {
                double n = w.noise.fbm2(x * 0.05 + w.fogOffset * 6, y * 0.42 + time * 0.012, 2);
                double a = fog * envelope * (0.25 + 0.95 * n) * 0.75;
                if (a > 0.02) {
                    behind.tint(x, y, ForestPalette.FOG, Math.min(0.6, a));
                }
                double n2 = w.noise.value2(x * 0.035 - w.fogOffset * 9 + 50, y * 0.6 + 13 + time * 0.02);
                double a2 = fog * envelope * MathUtil.smoothstep(0.45, 0.9, n2) * 0.3;
                if (a2 > 0.02) {
                    front.tint(x, y, ForestPalette.FOG, a2);
                }
            }
        }
    }

    // ---------------------------------------------------------- standing things

    /** Draws everything that stands on the floor, one grid row at a time from the back to the front. */
    private void paintStanding(SilentForest w, Layer layer) {
        double time = w.time();
        for (int r = 0; r < w.floorRows; r++) {
            int y = w.floorTop + r;
            List<SilentForest.Rock> rocks = rocksByRow.get(r);
            for (int i = 0; i < rocks.size(); i++) {
                SilentForest.Rock rock = rocks.get(i);
                for (int k = 0; k < rock.width; k++) {
                    layer.put(rock.col + k, y, (k == 0 && rock.width == 2) ? '▄' : '▆',
                        k == 0 ? ForestPalette.ROCK_LIT : ForestPalette.ROCK);
                }
            }
            for (SilentForest.GateSite g : w.gateSites) {
                if (g.row == r) {
                    paintGate(w, layer, g);
                }
            }
            List<SilentForest.Mushroom> caps = capsByRow.get(r);
            for (int i = 0; i < caps.size(); i++) {
                paintMushroom(w, layer, caps.get(i), time);
            }
            List<ForestTree> trees = treesByRow.get(r);
            for (int i = 0; i < trees.size(); i++) {
                ForestTree t = trees.get(i);
                standingTone(t);
                drawTree(w, layer, t, time);
            }
            for (Creature c : w.creatures) {
                if (c.row() == r) {
                    paintCreature(w, layer, c, time);
                }
            }
        }
    }

    private void paintMushroom(SilentForest w, Layer layer, SilentForest.Mushroom m, double time) {
        SilentForest.MushroomCluster cluster = clusterOf(w, m);
        double flare = cluster == null ? 0 : w.flare(cluster);
        double glow = MathUtil.clamp(0.5 + 0.2 * Math.sin(time * 0.8 + m.phase) + 0.6 * flare, 0, 1)
            * Math.min(1.1, 0.7 + 0.3 * w.atmosphere.moonlight);
        int cap = Color.lerp(ForestPalette.MUSHROOM, ForestPalette.MUSHROOM_BRIGHT, MathUtil.clamp(glow - 0.35, 0, 1));
        cap = Color.scale(cap, 0.55 + 0.45 * Math.min(1, glow));
        int y = w.floorTop + m.row;
        if (m.size == 2) {
            layer.put(m.col, y - 1, '▄', cap);
            layer.put(m.col, y, '┃', ForestPalette.MUSHROOM_STEM);
        } else if (m.size == 1) {
            layer.put(m.col, y, '▄', cap);
        } else {
            layer.put(m.col, y, '▂', cap);
        }
    }

    private static SilentForest.MushroomCluster clusterOf(SilentForest w, SilentForest.Mushroom m) {
        for (SilentForest.MushroomCluster c : w.clusters) {
            if (Math.abs(c.col - m.col) <= 3 && Math.abs(c.row - m.row) <= 1) {
                return c;
            }
        }
        return null;
    }

    /** A gate: two stone posts and a lintel (the moon gate) or a full ring (the hollow gate), with light inside. */
    private void paintGate(SilentForest w, Layer layer, SilentForest.GateSite g) {
        double e = g.energy;
        double time = w.time();
        int base = w.floorTop + g.row;
        int top = base - g.tall + 1;
        int left = g.col - g.halfWidth;
        int right = g.col + g.halfWidth;
        int glow = g.ring ? ForestPalette.HOLLOW_GATE : ForestPalette.MOON_GATE;
        int core = g.ring ? ForestPalette.HOLLOW_GATE_CORE : ForestPalette.MOON_GATE_CORE;
        int stone = Color.lerp(ForestPalette.GATE_STONE, ForestPalette.GATE_STONE_LIT, 0.25 + 0.6 * e);
        // The opening: a slow swirl whose strength follows the gate's energy.
        for (int y = top + 1; y <= (g.ring ? base - 1 : base); y++) {
            for (int x = left + 1; x <= right - 1; x++) {
                double dx = x - g.col;
                double dy = (y - (top + base) / 2.0) * SilentForest.ASPECT;
                double swirl = 0.5 + 0.5 * Math.sin(Math.atan2(dy, dx + 0.01) * 2 + time * 1.6
                    - Math.sqrt(dx * dx + dy * dy) * 1.2 + g.col);
                double strength = MathUtil.clamp(e * (0.5 + 0.5 * swirl), 0, 1);
                int color = Color.lerp(glow, core, Math.max(0, e - 0.55) * 1.6);
                char shade = Glyphs.shade(0.14 + 0.86 * strength);
                layer.put(x, y, shade == 0 ? ' ' : shade, color, ForestPalette.GATE_DARK);
            }
        }
        for (int y = top + 1; y <= base; y++) {
            layer.put(left, y, '│', stone);
            layer.put(right, y, '│', stone);
        }
        for (int x = left + 1; x <= right - 1; x++) {
            layer.put(x, top, '─', stone);
            if (g.ring) {
                layer.put(x, base, '─', stone, ForestPalette.GATE_DARK);
            }
        }
        layer.put(left, top, '╭', stone);
        layer.put(right, top, '╮', stone);
        if (g.ring) {
            layer.put(left, base, '╰', stone);
            layer.put(right, base, '╯', stone);
        }
        // A halo that spills over the ground and the air around an awakened gate.
        if (e > 0.3) {
            double cy = (top + base) / 2.0;
            for (int y = top - 2; y <= base + 2; y++) {
                for (int x = left - 7; x <= right + 7; x++) {
                    double dx = (x + 0.5 - (g.col + 0.5)) / SilentForest.ASPECT;
                    double dy = y + 0.5 - cy;
                    double a = (e - 0.3) * 0.5 * Math.exp(-(dx * dx + dy * dy) / 6.0);
                    if (a > 0.02) {
                        layer.tint(x, y, glow, a);
                    }
                }
            }
        }
    }

    /**
     * A creature: a low, hunched shape of two block cells with one small
     * light where its head is. The light dims when it rests.
     */
    private void paintCreature(SilentForest w, Layer layer, Creature c, double time) {
        int x = c.col();
        int y = w.floorTop + c.row();
        int f = c.facing >= 0 ? 1 : -1;
        int body = ForestPalette.CREATURE;
        switch (c.state) {
            case REST: {
                double breath = 0.5 + 0.5 * Math.sin(time * 1.1 + c.phase);
                body = Color.lerp(ForestPalette.CREATURE_DIM, ForestPalette.CREATURE, 0.25 * breath);
                layer.put(x - f, y, '▂', body);
                layer.put(x, y, '▃', body);
                layer.put(x + f, y, '▂', body);
                break;
            }
            case FEED: {
                double flicker = 0.6 + 0.4 * Math.sin(time * 5 + c.phase);
                layer.put(x - f, y, '▃', body);
                layer.put(x, y, '▅', body);
                layer.put(x + f, y, '.', Color.scale(ForestPalette.CREATURE_EYE, flicker));
                layer.tint(x + f, y, ForestPalette.BIO_GLOW, 0.25 * flicker);
                break;
            }
            default: {
                // The back rises and falls as it walks.
                boolean up = ((int) Math.floor(c.stepT * 2 + c.x + c.y)) % 2 == 0;
                layer.put(x - f, y, up ? '▂' : '▃', body);
                layer.put(x, y, up ? '▆' : '▅', body);
                layer.put(x + f, y, '•', ForestPalette.CREATURE_EYE);
                layer.tint(x + f, y, ForestPalette.BIO_GLOW, 0.22);
                layer.tint(x + 2 * f, y, ForestPalette.BIO_GLOW, 0.1);
                break;
            }
        }
    }

    // ------------------------------------------------------------------- trees

    /** Far trees are drawn as grey levels meaning "how dark against the backdrop"; see buildCaches. */
    private void farTone(double depth) {
        double keep = 0.78 - 0.36 * depth; // the farthest trees stay closest to the backdrop colour
        int level = (int) Math.round(255 * keep);
        int leafLevel = (int) Math.round(255 * Math.min(1, keep + 0.06));
        tone.trunk = Color.rgb(level, level, level);
        tone.rim = tone.trunk;
        tone.branch = tone.trunk;
        tone.leafDark = Color.rgb(leafLevel, leafLevel, leafLevel);
        tone.leaf = tone.leafDark;
        tone.leafLit = tone.leafDark;
        tone.leafBright = tone.leafDark;
        tone.detail = false;
        tone.minTwig = 0.45;
    }

    private void standingTone(ForestTree t) {
        if (t.layer == ForestTree.Layer.HERO) {
            tone.trunk = ForestPalette.HERO_TRUNK;
            tone.rim = ForestPalette.HERO_RIM;
            tone.branch = ForestPalette.MID_BRANCH;
            tone.leafDark = ForestPalette.LEAF_DARK;
            tone.leaf = ForestPalette.LEAF;
            tone.leafLit = ForestPalette.LEAF_LIT;
            tone.leafBright = ForestPalette.LEAF_BRIGHT;
        } else {
            // Trees standing farther back take on a little of the haze.
            double haze = 0.32 * (1 - t.tone);
            tone.trunk = Color.lerp(ForestPalette.MID_TRUNK, ForestPalette.FAR_TRUNK, haze);
            tone.rim = Color.lerp(ForestPalette.MID_RIM, ForestPalette.FAR_TRUNK, haze);
            tone.branch = Color.lerp(ForestPalette.MID_BRANCH, ForestPalette.FAR_TRUNK, haze);
            tone.leafDark = Color.lerp(ForestPalette.LEAF_DARK, ForestPalette.FAR_LEAF, haze);
            tone.leaf = Color.lerp(ForestPalette.LEAF, ForestPalette.FAR_LEAF, haze);
            tone.leafLit = Color.lerp(ForestPalette.LEAF_LIT, ForestPalette.FAR_LEAF, haze);
            tone.leafBright = Color.lerp(ForestPalette.LEAF_BRIGHT, ForestPalette.LEAF_LIT, 0.3 + haze);
        }
        tone.detail = true;
        tone.minTwig = 0;
    }

    private void nearTone() {
        tone.trunk = ForestPalette.NEAR_TRUNK;
        tone.rim = ForestPalette.NEAR_RIM;
        tone.branch = ForestPalette.NEAR_TRUNK;
        tone.leafDark = ForestPalette.NEAR_LEAF;
        tone.leaf = ForestPalette.NEAR_LEAF;
        tone.leafLit = Color.lerp(ForestPalette.NEAR_LEAF, ForestPalette.LEAF_DARK, 0.5);
        tone.leafBright = tone.leafLit;
        tone.detail = false;
        tone.minTwig = 0;
    }

    private void paintNear(SilentForest w, Layer layer) {
        nearTone();
        for (int i = 0; i < w.nearTrees.size(); i++) {
            drawTree(w, layer, w.nearTrees.get(i), w.time());
        }
    }

    /**
     * Draws one tree from its branch nodes, using the current {@link #tone}.
     * The wood is drawn in creation order (parents before children, so limbs
     * overlap the trunk correctly); the leaves are then summed into a
     * coverage buffer and drawn as soft shade clusters.
     */
    private void drawTree(SilentForest w, Layer layer, ForestTree t, double time) {
        List<BranchNode> nodes = t.tree.nodes;
        boolean rimRight = t.baseX < w.hero.baseX || (t == w.hero && !w.heroLeft);
        for (int i = 0; i < nodes.size(); i++) {
            BranchNode n = nodes.get(i);
            if (n.thickness >= 1.3) {
                drawLimb(w, layer, n, rimRight);
            } else if (n.thickness >= tone.minTwig) {
                drawTwig(layer, n);
            }
        }
        if (t.tree.leafNodes == 0) {
            return;
        }
        coverLeft = Integer.MAX_VALUE;
        coverRight = -1;
        coverTop = Integer.MAX_VALUE;
        coverBottom = -1;
        for (int i = 0; i < nodes.size(); i++) {
            BranchNode n = nodes.get(i);
            if (n.leaves > 0) {
                stampLeaves(layer, n);
            }
        }
        if (coverRight < 0) {
            return;
        }
        int salt = (int) (t.baseX * 13) + t.tree.nodeCount();
        for (int y = coverTop; y <= coverBottom; y++) {
            for (int x = coverLeft; x <= coverRight; x++) {
                float cv = cover[y][x];
                if (cv <= 0f) {
                    continue;
                }
                cover[y][x] = 0f;
                double grain = w.noise.lattice(x * 3 + salt, y * 5 + 1);
                double v = Math.min(1.0, cv) * (0.55 + 0.45 * grain);
                if (v <= 0.12) {
                    continue;
                }
                // Leaves vary in soft clumps (smooth noise), not cell by cell, so the crown is not speckled.
                double clump = w.noise.value2(x * 0.42 + salt, y * 0.85 + 3);
                double tint = w.noise.lattice(x * 5 + salt + 7, y * 3 + 2);
                int color = Color.lerp(tone.leafDark, tone.leaf, clump * (cv > 1.5 ? 0.6 : 1.0));
                boolean topEdge = y > 0 && layer.glyph[y - 1][x] == 0;
                if (topEdge) {
                    color = Color.lerp(color, tone.leafLit, 0.35);
                }
                if (tone.detail && tint > 0.965) {
                    color = Color.lerp(tone.leafLit, tone.leafBright, (tint - 0.965) * 20);
                }
                if (v > 0.6) {
                    // Dense foliage is a solid cell; texture comes from the colour varying cell to cell.
                    layer.put(x, y, ' ', 0, color);
                } else if (layer.glyph[y][x] == 0 || layer.glyph[y][x] == ' ') {
                    // The fringe is partly transparent: blend toward what is behind it.
                    layer.put(x, y, ' ', 0, Color.lerp(behind(w, layer, x, y), color, v > 0.35 ? 0.6 : 0.3));
                }
            }
        }
        if (t.layer == ForestTree.Layer.HERO) {
            // The great tree carries a few small lights of its own among the leaves.
            for (int i = 0; i < nodes.size(); i++) {
                BranchNode n = nodes.get(i);
                if (n.leaves > 0 && n.index % 5 == 0) {
                    double glow = 0.5 + 0.5 * Math.sin(time * 0.7 + n.phase);
                    int fx = (int) Math.floor(n.x1);
                    int fy = (int) Math.floor(n.y1 / SilentForest.ASPECT);
                    if (glow > 0.25 && layer.inBounds(fx, fy) && layer.bg[fy][fx] != Layer.NONE) {
                        layer.put(fx, fy,
                            glow > 0.8 ? '•' : '·',
                            Color.lerp(ForestPalette.LEAF_LIT, ForestPalette.FIREFLY_CYAN, glow));
                    }
                }
            }
        }
    }

    /**
     * The colour a half-covered cell should blend toward: what this layer
     * already shows there, otherwise the static scene behind (backdrop or
     * ground). Blending here, instead of leaving a shade glyph, keeps soft
     * edges intact when a firefly's glyph later lands on the same cell.
     */
    private int behind(SilentForest w, Layer layer, int x, int y) {
        if (layer.bg[y][x] != Layer.NONE) {
            return layer.bg[y][x];
        }
        if (farMode) {
            return 0xFFFFFF; // far trees are drawn as darkening factors; white means "the backdrop itself"
        }
        if (y < w.floorTop) {
            return Color.lerp(backdropBase[y][x], ForestPalette.COLD_GLOW, Math.min(0.9, backdropGlow[y][x]));
        }
        return groundColor[Math.min(w.floorRows - 1, y - w.floorTop)][x];
    }

    /** A thick branch: a filled band, anti-aliased at its edges with shade blocks, with a faint lit rim. */
    private void drawLimb(SilentForest w, Layer layer, BranchNode n, boolean rimRight) {
        double startThickness = n.parent == null ? n.thickness * 1.3 : Math.min(n.parent.thickness, n.thickness * 1.5);
        double dx = n.x1 - n.x0;
        double dy = n.y1 - n.y0;
        if (Math.abs(dx) > Math.abs(dy) * 0.75) {
            // Mostly sideways: walk the columns and fill a short vertical run in each.
            int from = (int) Math.floor(Math.min(n.x0, n.x1));
            int to = (int) Math.floor(Math.max(n.x0, n.x1));
            for (int x = from; x <= to; x++) {
                double s = Math.abs(dx) < 1e-9 ? 0.5 : MathUtil.clamp((x + 0.5 - n.x0) / dx, 0, 1);
                double yc = (n.y0 + dy * s) / SilentForest.ASPECT;
                double halfRows = MathUtil.lerp(startThickness, n.thickness, s) / SilentForest.ASPECT / 2;
                int top = (int) Math.floor(yc - halfRows + 0.25);
                int bottom = (int) Math.floor(yc + halfRows - 0.25);
                for (int y = top; y <= Math.max(top, bottom); y++) {
                    layer.put(x, y, ' ', 0, y == top ? tone.rim : tone.trunk);
                }
            }
            return;
        }
        int rowA = (int) Math.floor(Math.min(n.y0, n.y1) / SilentForest.ASPECT);
        int rowB = (int) Math.floor((Math.max(n.y0, n.y1) - 1e-6) / SilentForest.ASPECT);
        for (int y = rowA; y <= rowB; y++) {
            if (y < 0 || y >= layer.height) {
                continue;
            }
            double yc = MathUtil.clamp((y + 0.5) * SilentForest.ASPECT, Math.min(n.y0, n.y1), Math.max(n.y0, n.y1));
            double s = Math.abs(dy) < 1e-9 ? 0.5 : MathUtil.clamp((yc - n.y0) / dy, 0, 1);
            double xc = n.x0 + dx * s;
            double thickness = MathUtil.lerp(startThickness, n.thickness, s);
            double left = xc - thickness / 2;
            double right = xc + thickness / 2;
            int first = (int) Math.floor(left);
            int last = (int) Math.floor(right - 1e-9);
            for (int x = first; x <= last; x++) {
                double covered = Math.min(right, x + 1) - Math.max(left, x);
                if (covered >= 0.8) {
                    boolean edge = rimRight ? x == last || (x == last - 1 && right - last < 0.8)
                        : x == first || (x == first + 1 && first + 1 - left < 0.8);
                    int bg = edge ? tone.rim : tone.trunk;
                    char bark = ' ';
                    int fg = 0;
                    if (tone.detail && !edge && w.noise.lattice(x * 9 + 4, y * 2 + 7) > 0.78) {
                        bark = '│';
                        fg = Color.lerp(tone.trunk, tone.rim, 0.55);
                    }
                    layer.put(x, y, bark, fg, bg);
                } else if (covered >= 0.2 && x >= 0 && x < layer.width && layer.bg[y][x] == Layer.NONE) {
                    layer.put(x, y, ' ', 0, Color.lerp(behind(w, layer, x, y), tone.trunk, covered)); // soft edge
                }
            }
        }
    }

    /** A thin branch: a line of slope glyphs (│ ╱ ╲ ─) plotted with Bresenham's algorithm. */
    private void drawTwig(Layer layer, BranchNode n) {
        int x0 = (int) Math.floor(n.x0);
        int y0 = (int) Math.floor(n.y0 / SilentForest.ASPECT);
        int x1 = (int) Math.floor(n.x1);
        int y1 = (int) Math.floor(n.y1 / SilentForest.ASPECT);
        double dx = n.x1 - n.x0;
        double rows = (n.y1 - n.y0) / SilentForest.ASPECT;
        boolean heavy = n.thickness >= 0.75;
        char glyph;
        if (Math.abs(dx) < Math.abs(rows) * 0.5) {
            glyph = heavy ? '┃' : '│';
        } else if (Math.abs(dx) > Math.abs(rows) * 2.6) {
            glyph = heavy ? '━' : '─';
        } else {
            glyph = (dx > 0) == (rows < 0) ? '╱' : '╲';
        }
        int color = n.depth >= 3 ? Color.lerp(tone.branch, tone.leaf, 0.35) : tone.branch;
        // Bresenham's line algorithm, written out here so that drawing a twig allocates nothing.
        int stepX = x0 < x1 ? 1 : -1;
        int stepY = y0 < y1 ? 1 : -1;
        int spanX = Math.abs(x1 - x0);
        int spanY = -Math.abs(y1 - y0);
        int error = spanX + spanY;
        boolean first = n.parent != null; // the first cell belongs to the parent branch
        int x = x0;
        int y = y0;
        while (true) {
            if (!first) {
                layer.put(x, y, glyph, color);
            }
            first = false;
            if (x == x1 && y == y1) {
                break;
            }
            int twice = 2 * error;
            if (twice >= spanY) {
                error += spanY;
                x += stepX;
            }
            if (twice <= spanX) {
                error += spanX;
                y += stepY;
            }
        }
    }

    /** Adds one leaf cluster to the coverage buffer: a soft disc around the branch tip. */
    private void stampLeaves(Layer layer, BranchNode n) {
        double radius = n.leaves;
        double cy = n.y1 / SilentForest.ASPECT;
        int top = (int) Math.floor(cy - radius / SilentForest.ASPECT - 0.5);
        int bottom = (int) Math.floor(cy + radius / SilentForest.ASPECT + 0.5);
        int left = (int) Math.floor(n.x1 - radius);
        int right = (int) Math.floor(n.x1 + radius);
        for (int y = Math.max(0, top); y <= Math.min(layer.height - 1, bottom); y++) {
            for (int x = Math.max(0, left); x <= Math.min(layer.width - 1, right); x++) {
                double dx = (x + 0.5 - n.x1) / radius;
                double dy = ((y + 0.5) * SilentForest.ASPECT - n.y1) / radius;
                double d = dx * dx + dy * dy;
                if (d < 1) {
                    cover[y][x] += (float) ((1 - d) * 0.95);
                    coverLeft = Math.min(coverLeft, x);
                    coverRight = Math.max(coverRight, x);
                    coverTop = Math.min(coverTop, y);
                    coverBottom = Math.max(coverBottom, y);
                }
            }
        }
    }

    // --------------------------------------------------------------- particles

    /** Walks the particle linked list once and draws each light. */
    private void paintParticles(SilentForest w, Layer layer) {
        for (ParticleList.Node n = w.particles.list.head(); n != null; n = n.next) {
            Particle p = n.particle;
            double b = p.brightness;
            if (b < 0.14) {
                continue;
            }
            int x = (int) Math.floor(p.x);
            int y = (int) Math.floor(p.y);
            if (p.type == ParticleType.FREE) {
                layer.put(x, y, b > 0.8 ? Glyphs.BULLET : Glyphs.DOT, Color.scale(p.color, 0.3 + 0.7 * b));
                if (b > 0.55) {
                    layer.tint(x, y, p.color, 0.14 * b); // a breath of light on whatever is behind it
                }
            } else {
                layer.put(x, y, p.glyph, Color.scale(p.color, b));
            }
        }
    }
}
