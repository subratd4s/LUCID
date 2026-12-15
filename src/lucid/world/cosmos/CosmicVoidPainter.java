package lucid.world.cosmos;

import java.util.Arrays;
import java.util.List;
import lucid.math.MathUtil;
import lucid.particles.Particle;
import lucid.particles.ParticleType;
import lucid.rendering.Color;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Glyphs;
import lucid.rendering.Layer;
import lucid.structures.CircularBuffer;
import lucid.structures.ParticleList;
import lucid.util.Rng;
import lucid.world.Gate;

/**
 * Turns the state of The Cosmic Void into layers. Reads the world, writes
 * layers, changes nothing in the simulation, and takes all of its animation
 * from the world's simulation time - so the same state always paints the same
 * frame and a paused world holds perfectly still.
 *
 * The disc is not drawn body by body. Every visible body adds its brightness
 * to one cell of a 2D density matrix; the glyph and colour of a cell are then
 * chosen from how much light landed in it (a lone body is a dot, a crowd is a
 * solid block), and a blurred copy of the matrix becomes the soft glow around
 * the dense parts.
 *
 * Layers, back to front:
 *   SKY           nebula haze and the star field
 *   MOUNTAINS     disc glow, and the parts of the trails that pass behind the hole
 *   FOG           the black disc of the hole and its bright ring
 *   ARCHITECTURE  the nearer parts of the trails, and the two gates
 *   ENTITIES      the disc itself (from the density matrix)
 *   FOREGROUND    the larger bodies and meteors
 *   PARTICLES     dust motes and sparks
 */
public final class CosmicVoidPainter {
    /** Density at which each glyph of the ramp begins: dot, small bullet, bullet, then the four shades. */
    public static final float[] GLYPH_LEVELS = {0.05f, 0.95f, 1.8f, 2.7f, 3.9f, 5.8f, 8.5f};
    private static final char[] GLYPH_RAMP = {
        Glyphs.DOT, '∙', Glyphs.BULLET, Glyphs.LIGHT, Glyphs.MEDIUM, Glyphs.DARK, Glyphs.FULL
    };

    /** Brightness at which a cell with no body of its own is still filled in from its neighbours' glow. */
    private static final float FILL_LEVEL = 1.9f;

    private final CosmicVoid world;
    private final int width;
    private final int height;

    // --- matrices that never change: the camera rides on the hole, so they are computed once ---
    /** Distance from the hole of the point of the orbital plane seen through each cell (world units). */
    private final float[][] cellRadius;
    /** Disc colour at that distance. */
    private final int[][] cellTint;
    /** True where the hole's silhouette covers at least half the cell. */
    private final boolean[][] holeMask;
    private final float[][] holeCover;
    private final float[][] ringUpper;
    private final float[][] ringLower;
    private final float[][] ringAngle;
    private final float[][] halo;
    private final float[][] nebulaFade;

    // --- matrices refilled every frame ---
    /** density[row][col]: brightness deposited in each cell by the bodies seen there. */
    public final float[][] density;
    /** The part of the density that comes from bodies nearer to the viewer than the hole. */
    private final float[][] nearDensity;
    private final float[][] sumR;
    private final float[][] sumG;
    private final float[][] sumB;
    /** The density blurred over neighbouring cells: the disc's glow. */
    public final float[][] glow;
    /** The glow blurred again, much wider: the faint luminous body of the disc. */
    public final float[][] haze;
    /** Light of every visible body, large ones included, before blurring. */
    private final float[][] light;
    private final float[][] scratch;
    /** The glow of the nearer half of the disc only (what may be drawn over the hole). */
    private final float[][] nearGlow;

    // --- nebula cache: recomputed only when the slow drift has moved a quarter of a cell ---
    private final float[][] nebulaAlpha;
    private final float[][] nebulaMix;
    private long nebulaKey = Long.MIN_VALUE;

    // --- stars: parallel arrays ---
    private final int starCount;
    private final double[] starX;
    private final int[] starY;
    private final double[] starDrift;
    private final char[] starGlyph;
    private final int[] starColor;
    private final double[] starBase;
    private final double[] starPhase;
    private final double[] starRate;

    CosmicVoidPainter(CosmicVoid world, Rng rng) {
        this.world = world;
        this.width = world.width;
        this.height = world.height;
        int w = width;
        int h = height;
        cellRadius = new float[h][w];
        cellTint = new int[h][w];
        holeMask = new boolean[h][w];
        holeCover = new float[h][w];
        ringUpper = new float[h][w];
        ringLower = new float[h][w];
        ringAngle = new float[h][w];
        halo = new float[h][w];
        nebulaFade = new float[h][w];
        density = new float[h][w];
        nearDensity = new float[h][w];
        sumR = new float[h][w];
        sumG = new float[h][w];
        sumB = new float[h][w];
        glow = new float[h][w];
        scratch = new float[h][w];
        nearGlow = new float[h][w];
        haze = new float[h][w];
        light = new float[h][w];
        nebulaAlpha = new float[h][w];
        nebulaMix = new float[h][w];

        precomputeGeometry();

        // Stars: three depths; the deeper a star, the dimmer it is and the slower it drifts.
        int wanted = w * h / 20;
        starX = new double[wanted];
        starY = new int[wanted];
        starDrift = new double[wanted];
        starGlyph = new char[wanted];
        starColor = new int[wanted];
        starBase = new double[wanted];
        starPhase = new double[wanted];
        starRate = new double[wanted];
        int[] colors = {VoidPalette.STAR_SILVER, VoidPalette.STAR_SILVER, VoidPalette.STAR_BLUE,
            VoidPalette.STAR_LAVENDER, VoidPalette.STAR_LAVENDER, VoidPalette.STAR_WARM};
        int count = 0;
        for (int i = 0; i < wanted; i++) {
            double x = rng.range(0, w);
            int y = rng.nextInt(h);
            double depth = rng.nextDouble();
            double pick = rng.nextDouble();
            double base = rng.nextDouble();
            double phase = rng.range(0, Math.PI * 2);
            double rate = rng.range(0.4, 1.6);
            int color = rng.pick(colors);
            // Stars gather into loose drifts instead of being spread evenly.
            double crowd = world.noise.fbm2(x * 0.045 + 3, y * 0.11 + 8, 2);
            if (rng.nextDouble() > 0.25 + 0.75 * MathUtil.smoothstep(0.35, 0.65, crowd)) {
                continue;
            }
            starX[count] = x;
            starY[count] = y;
            starPhase[count] = phase;
            starRate[count] = rate;
            starColor[count] = color;
            if (depth < 0.6) {
                starDrift[count] = 0.012;
                starBase[count] = 0.34 + 0.2 * base;
                starGlyph[count] = pick < 0.7 ? '.' : Glyphs.DOT;
            } else if (depth < 0.9) {
                starDrift[count] = 0.03;
                starBase[count] = 0.52 + 0.26 * base;
                starGlyph[count] = pick < 0.5 ? '.' : Glyphs.DOT;
            } else {
                starDrift[count] = 0.055;
                starBase[count] = 0.8 + 0.2 * base;
                starGlyph[count] = pick < 0.6 ? Glyphs.DOT : (pick < 0.88 ? '+' : Glyphs.SPARK);
            }
            count++;
        }
        starCount = count;
    }

    /** Everything that depends only on the camera: radii, the hole's silhouette, its ring and halo. */
    private void precomputeGeometry() {
        double cx = world.centreX;
        double cy = world.centreY;
        double holeRows = world.holeRows();
        double ringWidth = 0.75; // in rows: a column and a half at the sides, most of a row above and below
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double wx = (x + 0.5 - cx) / world.kx;
                double wy = (y + 0.5 - cy) / world.ky;
                double r = Math.sqrt(wx * wx + wy * wy);
                cellRadius[y][x] = (float) r;
                cellTint[y][x] = temperatureColor(r);

                // Sample the cell at 2 x 4 points to see how much of it the hole and the ring cover.
                int inHole = 0;
                int upper = 0;
                int lower = 0;
                for (int j = 0; j < 4; j++) {
                    for (int i = 0; i < 2; i++) {
                        double dx = (x + (i + 0.5) / 2 - cx) / 2; // columns to rows
                        double dy = y + (j + 0.5) / 4 - cy;
                        double d = Math.sqrt(dx * dx + dy * dy);
                        if (d < holeRows) {
                            inHole++;
                        } else if (d < holeRows + ringWidth) {
                            if (j < 2) {
                                upper++;
                            } else {
                                lower++;
                            }
                        }
                    }
                }
                holeCover[y][x] = inHole / 8f;
                holeMask[y][x] = inHole >= 4;
                ringUpper[y][x] = upper / 4f;
                ringLower[y][x] = lower / 4f;

                double dx = (x + 0.5 - cx) / 2;
                double dy = y + 0.5 - cy;
                double d = Math.sqrt(dx * dx + dy * dy);
                ringAngle[y][x] = (float) Math.atan2(dy, dx);
                double beyond = d - holeRows - ringWidth;
                double reach = Math.max(2.0, holeRows * 0.9);
                halo[y][x] = beyond > 0 && beyond < reach ? (float) Math.pow(1 - beyond / reach, 2) : 0f;

                double ex = (x + 0.5 - cx) / (width / 2.0);
                double ey = (y + 0.5 - cy) / (height / 2.0);
                nebulaFade[y][x] = (float) (0.2 + 0.8 * MathUtil.smoothstep(0.3, 0.9, Math.sqrt(ex * ex + ey * ey)));
            }
        }
    }

    /**
     * Colour of disc material at distance r from the hole: silver-white at
     * the hot inner edge, a little amber, then electric violet cooling to
     * deep indigo at the rim.
     */
    public static int temperatureColor(double r) {
        if (r < 16) {
            return VoidPalette.DISC_WHITE;
        }
        if (r < 23) {
            return Color.lerp(VoidPalette.DISC_WHITE, VoidPalette.DISC_AMBER, (r - 16) / 7);
        }
        if (r < 42) {
            return Color.lerp(VoidPalette.DISC_AMBER, VoidPalette.DISC_VIOLET, (r - 23) / 19);
        }
        if (r < 72) {
            return Color.lerp(VoidPalette.DISC_VIOLET, VoidPalette.DISC_INDIGO, (r - 42) / 30);
        }
        return Color.lerp(VoidPalette.DISC_INDIGO, VoidPalette.DISC_DEEP, MathUtil.clamp((r - 72) / 35, 0, 1));
    }

    /** The glyph drawn for a cell holding this much density, or 0 for none. */
    public static char glyphFor(float d) {
        char g = 0;
        for (int i = 0; i < GLYPH_LEVELS.length && d >= GLYPH_LEVELS[i]; i++) {
            g = GLYPH_RAMP[i];
        }
        return g;
    }

    // ------------------------------------------------------------------ render

    public void render(Compositor c, FrameBuffer target) {
        c.clear(Compositor.SKY, Compositor.PARTICLES);
        accumulate();
        paintSky(c.layer(Compositor.SKY));
        paintTrails(c.layer(Compositor.MOUNTAINS), c.layer(Compositor.ARCHITECTURE));
        paintHoleAndGlow(c.layer(Compositor.MOUNTAINS), c.layer(Compositor.FOG));
        paintGates(c.layer(Compositor.ARCHITECTURE));
        paintDisc(c.layer(Compositor.ENTITIES));
        paintLargeBodies(c.layer(Compositor.FOREGROUND));
        paintParticles(c.layer(Compositor.PARTICLES));
        c.compose(target, Compositor.SKY, Compositor.PARTICLES);
    }

    // ---------------------------------------------------------- density matrix

    /**
     * Fills the density matrix: one pass over the body list, each body adding
     * its brightness and colour to the cell it is seen in. O(bodies), then
     * the blur is O(cells).
     */
    private void accumulate() {
        for (int y = 0; y < height; y++) {
            Arrays.fill(density[y], 0f);
            Arrays.fill(nearDensity[y], 0f);
            Arrays.fill(sumR[y], 0f);
            Arrays.fill(sumG[y], 0f);
            Arrays.fill(sumB[y], 0f);
            Arrays.fill(light[y], 0f);
        }
        Body hole = world.hole;
        List<Body> bodies = world.sim.bodies;
        for (int i = 1; i < bodies.size(); i++) {
            Body b = bodies.get(i);
            double rx = b.x - hole.x;
            double ry = b.y - hole.y;
            if (world.hiddenByHole(rx, ry)) {
                continue;
            }
            int col = (int) Math.floor(world.centreX + rx * world.kx);
            int row = (int) Math.floor(world.centreY + ry * world.ky);
            if (col < 0 || col >= width || row < 0 || row >= height) {
                continue;
            }
            double r = Math.sqrt(rx * rx + ry * ry);
            double weight;
            int color;
            if (b.kind == BodyKind.DISC || (b.kind == BodyKind.MEMBER && b.coreId < 0)) {
                // Hotter (inner) material is brighter.
                weight = 0.6 + 1.1 * (1 - MathUtil.smoothstep(18, 75, r)) + 0.7 * (1 - MathUtil.smoothstep(15, 28, r));
                color = temperatureColor(r);
            } else if (b.kind == BodyKind.MEMBER) {
                weight = 1.0;
                color = b.color;
            } else {
                // Large bodies and meteors are drawn as their own glyphs; here they only add glow.
                weight = b.kind == BodyKind.METEOR ? 0.8 : 1.6;
                color = b.color;
            }
            // The side of the disc moving toward the viewer is drawn a little brighter. This
            // imitates the look of a real disc (Doppler beaming); it is a drawing rule, not physics.
            double vy = b.vy - hole.vy;
            double vx = b.vx - hole.vx;
            double speed = Math.sqrt(vx * vx + vy * vy);
            if (speed > 0) {
                weight *= 1 + 0.3 * vy / speed;
            }
            weight *= Math.min(1.0, b.age / 3.0); // newcomers fade in
            float wgt = (float) weight;
            if (b.kind == BodyKind.DISC || b.kind == BodyKind.MEMBER) {
                density[row][col] += wgt;
                if (ry >= 0) {
                    nearDensity[row][col] += wgt;
                }
                sumR[row][col] += wgt * Color.r(color);
                sumG[row][col] += wgt * Color.g(color);
                sumB[row][col] += wgt * Color.b(color);
            }
            light[row][col] += wgt;
        }

        // Two blurred copies of the light: a tight one (glow) and a wide one (haze).
        blur(light, glow);
        blur(nearDensity, nearGlow);
        blur(glow, haze);
        blur(haze, haze);
    }

    /**
     * Blurs one matrix into another: horizontally with weights 1 2 3 2 1,
     * then vertically with 1 2 1. {@code dst} may be the same matrix as {@code src}.
     */
    private void blur(float[][] src, float[][] dst) {
        for (int y = 0; y < height; y++) {
            float[] row = src[y];
            float[] out = scratch[y];
            for (int x = 0; x < width; x++) {
                float s = 3 * row[x];
                if (x > 0) {
                    s += 2 * row[x - 1];
                }
                if (x > 1) {
                    s += row[x - 2];
                }
                if (x < width - 1) {
                    s += 2 * row[x + 1];
                }
                if (x < width - 2) {
                    s += row[x + 2];
                }
                out[x] = s / 9f;
            }
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                float s = 2 * scratch[y][x];
                if (y > 0) {
                    s += scratch[y - 1][x];
                }
                if (y < height - 1) {
                    s += scratch[y + 1][x];
                }
                dst[y][x] = s / 4f;
            }
        }
    }

    // --------------------------------------------------------------------- sky

    private void paintSky(Layer sky) {
        double time = world.time();
        double warmth = world.nebulaWarmth();

        // Nebula: two noise fields, one for where the haze is and one for its hue.
        long key = (long) Math.floor(time * 0.2);
        if (key != nebulaKey) {
            nebulaKey = key;
            double offset = key * 0.0075;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    double n = world.noise.fbm2(x * 0.03 + offset, y * 0.065 + 11, 3);
                    nebulaAlpha[y][x] = (float) (MathUtil.smoothstep(0.48, 0.78, n) * 0.5 * nebulaFade[y][x]);
                    nebulaMix[y][x] = (float) MathUtil.smoothstep(0.35, 0.7,
                        world.noise.fbm2(x * 0.02 + 40 + offset, y * 0.05 + 7, 2));
                }
            }
        }
        int warm = Color.lerp(VoidPalette.NEBULA_VIOLET, VoidPalette.NEBULA_MAGENTA, warmth);
        double level = 0.7 + 0.5 * warmth;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                float a = nebulaAlpha[y][x];
                if (a > 0.015f) {
                    sky.tint(x, y, Color.lerp(VoidPalette.NEBULA_INDIGO, warm, nebulaMix[y][x]), a * level);
                }
            }
        }

        // Stars drift sideways by depth: parallax you sense rather than see.
        for (int i = 0; i < starCount; i++) {
            double x = (starX[i] + starDrift[i] * time * world.spin) % width;
            if (x < 0) {
                x += width;
            }
            double b = starBase[i] * (0.78 + 0.22 * Math.sin(time * starRate[i] + starPhase[i]));
            sky.put((int) x, starY[i], starGlyph[i], Color.scale(starColor[i], b));
        }
    }

    // ------------------------------------------------------------ hole and glow

    private void paintHoleAndGlow(Layer back, Layer layer) {
        double time = world.time();
        double flare = Math.min(1.0, world.flare());
        double rippleAge = time - world.rippleStart();
        boolean ripple = rippleAge >= 0 && rippleAge < 4.0;
        double rippleRadius = CosmicVoid.HOLE_RADIUS + 4 + rippleAge * 34;
        double rippleFade = ripple ? (1 - rippleAge / 4.0) * 0.4 : 0;
        double haloLevel = 0.30 + 0.35 * flare;
        double ringLevel = 0.94 + 0.2 * flare;

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean hole = holeMask[y][x];
                if (hole) {
                    // The hole itself: an opaque black cell that hides the stars behind it.
                    layer.put(x, y, ' ', 0, VoidPalette.BLACK);
                }
                // The glow goes on the layer behind the hole, so the hole and its ring cover it;
                // only the part of the disc that passes in front of the hole glows over it.
                float g = haze[y][x] * 3f + glow[y][x] * 0.3f;
                if (g > 0.03f) {
                    double alpha = Math.min(0.6, 0.27 * Math.sqrt(g) - 0.045);
                    if (!hole) {
                        back.tint(x, y, cellTint[y][x], alpha);
                    } else if (nearDensity[y][x] > 0) {
                        layer.tint(x, y, cellTint[y][x], alpha);
                    }
                }
                if (hole) {
                    continue;
                }
                if (halo[y][x] > 0) {
                    back.tint(x, y, VoidPalette.HALO, halo[y][x] * haloLevel);
                }
                if (ripple) {
                    double a = 1 - Math.abs(cellRadius[y][x] - rippleRadius) / 7.0;
                    if (a > 0) {
                        back.tint(x, y, VoidPalette.RIPPLE, a * rippleFade);
                    }
                }

                // The thin bright ring hugging the silhouette, drawn with half blocks where it is
                // only half a cell thick.
                float up = ringUpper[y][x];
                float low = ringLower[y][x];
                if (up + low < 0.24f) {
                    continue;
                }
                double side = Math.cos(ringAngle[y][x]) * world.spin; // -1 receding .. +1 approaching
                double shimmer = 0.5 + 0.5 * Math.sin(time * 1.3 + ringAngle[y][x] * 3);
                double bright = MathUtil.clamp(ringLevel * (0.84 + 0.12 * side + 0.04 * shimmer), 0, 1);
                int color = Color.scale(Color.lerp(VoidPalette.RING_COOL, VoidPalette.RING, 0.5 + 0.5 * side), bright);
                char glyph;
                if (up >= 0.5f && low >= 0.5f) {
                    glyph = Glyphs.FULL;
                } else if (up >= 0.5f) {
                    glyph = Glyphs.UPPER_HALF;
                } else if (low >= 0.5f) {
                    glyph = Glyphs.LOWER_HALF;
                } else {
                    glyph = Glyphs.shade((up + low) * 0.5 + 0.12);
                }
                if (glyph == 0) {
                    continue;
                }
                if (holeCover[y][x] > 0.2f) {
                    layer.put(x, y, glyph, color, VoidPalette.BLACK);
                } else {
                    layer.put(x, y, glyph, color);
                }
            }
        }
    }

    // ------------------------------------------------------------------ trails

    /**
     * Draws each tracked body's history straight out of its circular buffer,
     * from the oldest entry (dim) to the newest (bright).
     */
    private void paintTrails(Layer behind, Layer front) {
        List<Body> tracked = world.tracked;
        for (int t = 0; t < tracked.size(); t++) {
            Body b = tracked.get(t);
            CircularBuffer trail = b.trail;
            int size = trail.size();
            double fade = Math.min(1.0, b.age / 3.0);
            for (int i = 0; i < size; i++) {
                double rx = trail.x(i);
                double ry = trail.y(i);
                if (world.hiddenByHole(rx, ry)) {
                    continue;
                }
                double u = (i + 1.0) / size; // 0 = oldest, 1 = newest
                if (u < 0.06) {
                    continue;
                }
                int col = (int) Math.floor(world.centreX + rx * world.kx);
                int row = (int) Math.floor(world.centreY + ry * world.ky);
                char glyph = u < 0.55 ? Glyphs.DOT : (u < 0.88 ? '∙' : Glyphs.BULLET);
                // Behind the hole's plane the trail goes on a layer the hole and its ring cover.
                (ry < 0 ? behind : front).put(col, row, glyph, Color.scale(b.color, (0.10 + 0.72 * u * u) * fade));
            }
        }
    }

    // ------------------------------------------------------------------- gates

    private void paintGates(Layer layer) {
        double time = world.time();

        // The hollow gate: a small ring of light with a glimpse of green inside.
        Gate gate = world.hollowGate();
        int gx = (int) gate.x;
        int gy = (int) gate.y;
        double e = gate.energy;
        int ring = Color.lerp(VoidPalette.GATE_DIM, VoidPalette.GATE_RING, e);
        layer.put(gx - 2, gy - 1, '╭', ring);
        layer.put(gx + 2, gy - 1, '╮', ring);
        layer.put(gx - 2, gy + 1, '╰', ring);
        layer.put(gx + 2, gy + 1, '╯', ring);
        for (int i = -1; i <= 1; i++) {
            layer.put(gx + i, gy - 1, '─', ring);
            layer.put(gx + i, gy + 1, '─', ring);
            layer.tint(gx + i, gy, VoidPalette.GATE_GLOW, 0.25 + 0.6 * e);
        }
        layer.put(gx - 2, gy, '│', ring);
        layer.put(gx + 2, gy, '│', ring);
        if (e > 0.5) {
            layer.put(gx, gy, Glyphs.DOT, Color.scale(VoidPalette.GATE_SPARK, e));
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -4; dx <= 4; dx++) {
                    if (Math.abs(dx) > 2 || Math.abs(dy) > 1) {
                        layer.tint(gx + dx, gy + dy, VoidPalette.GATE_GLOW, (e - 0.5) * 0.3);
                    }
                }
            }
        }

        // The rift: while locked only a faint scar; once unlocked, an open tear of light.
        Gate rift = world.riftGate();
        int rx = (int) rift.x;
        int ry = (int) rift.y;
        double re = rift.energy;
        if (rift.locked) {
            int scar = Color.lerp(VoidPalette.RIFT_SCAR, VoidPalette.RIFT_EDGE, MathUtil.clamp((re - 0.1) * 0.8, 0, 1));
            for (int i = -1; i <= 1; i++) {
                layer.put(rx + i, ry + i, '╲', scar);
            }
        } else {
            int reach = height >= 26 ? 2 : 1;
            for (int i = -reach; i <= reach; i++) {
                double taper = 1 - Math.abs(i) / (reach + 1.0);
                double flicker = 0.85 + 0.15 * Math.sin(time * 2.6 + i * 1.7);
                int edge = Color.scale(VoidPalette.RIFT_EDGE, Math.min(1.0, (0.7 + 0.4 * re) * flicker));
                int gap = Color.lerp(VoidPalette.RIFT_SKY, VoidPalette.RIFT_GLOW, taper * (0.3 + 0.5 * re));
                layer.put(rx + i, ry + i, '╲', edge, gap);
                layer.tint(rx + i - 1, ry + i, VoidPalette.RIFT_GLOW, (0.4 + 0.45 * re) * taper);
                layer.tint(rx + i + 1, ry + i, VoidPalette.RIFT_GLOW, (0.4 + 0.45 * re) * taper);
                layer.tint(rx + i - 2, ry + i, VoidPalette.RIFT_GLOW, (0.15 + 0.25 * re) * taper);
                layer.tint(rx + i + 2, ry + i, VoidPalette.RIFT_GLOW, (0.15 + 0.25 * re) * taper);
            }
        }
    }

    // -------------------------------------------------------------------- disc

    /**
     * Turns the density matrix into glyphs: O(cells). A cell that holds
     * bodies always shows at least a dot; a cell that holds none still
     * shows a shade block if its neighbourhood is crowded, so the dense
     * inner disc reads as a continuous band rather than a scatter of blocks.
     */
    private void paintDisc(Layer layer) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                // Over the hole's silhouette and its ring only the nearer half of the disc is visible.
                boolean nearOnly = holeMask[y][x] || ringUpper[y][x] + ringLower[y][x] >= 0.24f;
                float own = nearOnly ? nearDensity[y][x] : density[y][x];
                float b = brightness(y, x);
                char glyph = glyphFor(b);
                if (own <= 0) {
                    if (b < (holeMask[y][x] ? FILL_LEVEL * 0.5f : FILL_LEVEL)) {
                        continue;
                    }
                    int tint = cellTint[y][x];
                    if (Glyphs.shadeCoverage(glyph) <= 0) {
                        glyph = Glyphs.LIGHT;
                    }
                    layer.put(x, y, glyph, tint, Color.scale(tint, MathUtil.clamp(0.22 + 0.085 * b, 0.3, 0.9)));
                    continue;
                }
                if (glyph == 0) {
                    glyph = Glyphs.DOT;
                }
                float d = density[y][x];
                int color = Color.rgb((int) (sumR[y][x] / d), (int) (sumG[y][x] / d), (int) (sumB[y][x] / d));
                if (Glyphs.shadeCoverage(glyph) > 0) {
                    // A crowded cell: a shade block over a lit background, so it reads as solid light.
                    layer.put(x, y, glyph, color, Color.scale(color, MathUtil.clamp(0.22 + 0.085 * b, 0.3, 0.9)));
                } else {
                    layer.put(x, y, glyph, Color.scale(color, 0.62 + 0.38 * Math.min(1.0, own / 1.6)));
                }
            }
        }
    }

    // ------------------------------------------------------------ large bodies

    private void paintLargeBodies(Layer layer) {
        Body hole = world.hole;
        List<Body> bodies = world.sim.bodies;
        for (int i = 1; i < bodies.size(); i++) {
            Body b = bodies.get(i);
            char glyph;
            switch (b.kind) {
                case WANDERER:
                    glyph = '◆';
                    break;
                case CORE:
                    glyph = Glyphs.SPARK;
                    break;
                case METEOR:
                    glyph = Glyphs.BULLET;
                    break;
                default:
                    continue;
            }
            double rx = b.x - hole.x;
            double ry = b.y - hole.y;
            if (world.hiddenByHole(rx, ry)) {
                continue;
            }
            int col = (int) Math.floor(world.centreX + rx * world.kx);
            int row = (int) Math.floor(world.centreY + ry * world.ky);
            if (ry < 0 && onSilhouette(row, col)) {
                continue; // behind the hole's edge or its ring
            }
            layer.put(col, row, glyph, Color.scale(b.color, Math.min(1.0, 0.25 + b.age / 2.0)));
        }
    }

    // --------------------------------------------------------------- particles

    private void paintParticles(Layer layer) {
        for (ParticleList.Node n = world.particles.list.head(); n != null; n = n.next) {
            Particle p = n.particle;
            double b = p.type == ParticleType.EMBER ? p.brightness * p.brightness : p.brightness;
            if (b < 0.08) {
                continue;
            }
            int col = (int) Math.floor(p.x);
            int row = (int) Math.floor(p.y);
            if (p.type == ParticleType.FREE && p.y < world.centreY && onSilhouette(row, col)) {
                continue; // dust on the far side does not drift across the hole
            }
            layer.put(col, row, p.glyph, Color.scale(p.color, Math.min(1.0, b)));
        }
    }

    // ---------------------------------------------------------------- queries

    /** True if the cell belongs to the hole's silhouette or to its ring. */
    public boolean onSilhouette(int row, int col) {
        if (row < 0 || row >= height || col < 0 || col >= width) {
            return false;
        }
        return holeMask[row][col] || ringUpper[row][col] + ringLower[row][col] >= 0.24f;
    }

    /**
     * The value a cell's glyph is chosen from: a little of its own density
     * plus its neighbourhood's (the glow), so crowded regions shade smoothly
     * instead of flickering between blocks as single bodies cross cells.
     * Over the hole only the nearer half of the disc counts.
     */
    public float brightness(int row, int col) {
        boolean nearOnly = holeMask[row][col] || ringUpper[row][col] + ringLower[row][col] >= 0.24f;
        if (nearOnly) {
            return nearDensity[row][col] * 0.3f + nearGlow[row][col] * 2.1f;
        }
        return density[row][col] * 0.3f + glow[row][col] * 2.1f;
    }

    /** The colour the disc glyph of a cell was last drawn with (0 if the cell is empty). */
    public int cellColor(int row, int col) {
        float d = density[row][col];
        if (d <= 0) {
            return 0;
        }
        return Color.rgb((int) (sumR[row][col] / d), (int) (sumG[row][col] / d), (int) (sumB[row][col] / d));
    }

    /** Distance from the hole of the plane point seen through a cell, in world units. */
    public double cellRadius(int row, int col) {
        return cellRadius[row][col];
    }

    /** Brightness at which a cell holding no body is still filled in from its neighbours' glow (read-only). */
    public static float fillLevel() {
        return FILL_LEVEL;
    }

    public boolean holeCovers(int row, int col) {
        return holeMask[row][col];
    }
}
