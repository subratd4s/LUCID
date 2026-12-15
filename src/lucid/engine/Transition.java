package lucid.engine;

import lucid.math.MathUtil;
import lucid.rendering.Color;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Glyphs;

/**
 * The passage between two dreams, drawn entirely from the two frames
 * involved - nothing is prerecorded.
 *
 *   1. dissolve     the dream being left ripples, then breaks cell by cell
 *                   into motes of its own colours that fall into the portal
 *   2. darkness     the motes gather; the name of the next dream appears
 *   3. reconstruct  the next dream grows outward from its own portal, behind
 *                   a ragged front of light
 *
 * The transition runs on real time, not simulation time: the dream being
 * left is frozen for the whole passage and the next one starts moving only
 * while it is being revealed.
 */
public final class Transition {
    /** Seconds for the whole passage. */
    public static final double DURATION = 3.8;
    private static final double DISSOLVE_END = 0.42;
    private static final double REVEAL_START = 0.60;
    private static final double ASPECT = 2.0;

    private final FrameBuffer from;
    private final int width;
    private final int height;
    private final double focusX;
    private final double focusY;
    private final double arriveX;
    private final double arriveY;
    private final String title;
    private final String tagline;
    private final int accent;
    private final float[][] grain;
    private final float[][] moteChance;
    private final double reach;
    private double elapsed;

    /**
     * @param leaving  the last frame of the dream being left (copied)
     * @param focusX   portal in the dream being left, in cells
     * @param arriveX  portal in the dream being entered, in cells
     * @param accent   signature colour of the dream being entered
     * @param salt     varies the grain; derived from the seed so a passage is reproducible
     */
    public Transition(FrameBuffer leaving, double focusX, double focusY, double arriveX, double arriveY,
                      String title, String tagline, int accent, long salt) {
        this.width = leaving.width;
        this.height = leaving.height;
        this.from = new FrameBuffer(width, height);
        for (int y = 0; y < height; y++) {
            System.arraycopy(leaving.glyph[y], 0, from.glyph[y], 0, width);
            System.arraycopy(leaving.fg[y], 0, from.fg[y], 0, width);
            System.arraycopy(leaving.bg[y], 0, from.bg[y], 0, width);
        }
        this.focusX = MathUtil.clamp(focusX, 0, width - 1);
        this.focusY = MathUtil.clamp(focusY, 0, height - 1);
        this.arriveX = MathUtil.clamp(arriveX, 0, width - 1);
        this.arriveY = MathUtil.clamp(arriveY, 0, height - 1);
        this.title = spaced(title.toUpperCase());
        this.tagline = tagline;
        this.accent = accent;
        this.grain = new float[height][width];
        this.moteChance = new float[height][width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                grain[y][x] = hash(x, y, salt);
                moteChance[y][x] = hash(x, y, salt * 31 + 7);
            }
        }
        this.reach = Math.hypot(width, height * ASPECT);
    }

    private static String spaced(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    /** A repeatable pseudo-random value in [0, 1) for a cell. */
    private static float hash(int x, int y, long salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    public void update(double realSeconds) {
        elapsed += realSeconds;
    }

    public void skip() {
        elapsed = DURATION;
    }

    public boolean finished() {
        return elapsed >= DURATION;
    }

    /** Progress 0..1. */
    public double progress() {
        return Math.min(1, elapsed / DURATION);
    }

    /** True once the next dream is being revealed and should be simulated. */
    public boolean revealing() {
        return progress() >= REVEAL_START;
    }

    /**
     * Turns {@code frame}, which holds the next dream's current picture, into
     * the picture of the passage at this moment.
     */
    public void apply(FrameBuffer frame) {
        double p = progress();
        if (p >= 1) {
            return;
        }
        if (p < REVEAL_START) {
            dissolve(frame, p);
            if (p > DISSOLVE_END * 0.8) {
                double w = (p - DISSOLVE_END * 0.8) / (REVEAL_START - DISSOLVE_END * 0.8);
                titleCard(frame, MathUtil.envelope(w, 0.3, 0.01));
            }
        } else {
            double v = (p - REVEAL_START) / (1 - REVEAL_START);
            reveal(frame, v);
            if (v < 0.4) {
                titleCard(frame, 1 - v / 0.4);
            }
        }
    }

    // ------------------------------------------------------------- phase 1 + 2

    private void dissolve(FrameBuffer frame, double p) {
        double u = p / DISSOLVE_END; // runs past 1 during the darkness so late motes finish their fall
        double ripple = Math.min(1, u) * Math.min(1, u) * 3.0;
        double dim = 1 - 0.4 * Math.min(1, u);
        for (int y = 0; y < height; y++) {
            int shift = (int) Math.round(Math.sin(y * 0.55 + elapsed * 5.0) * ripple);
            for (int x = 0; x < width; x++) {
                if (gone(x, y, u) > 0) {
                    frame.glyph[y][x] = ' ';
                    frame.fg[y][x] = 0;
                    frame.bg[y][x] = 0;
                } else {
                    int sx = MathUtil.clamp(x + shift, 0, width - 1);
                    frame.glyph[y][x] = from.glyph[y][sx];
                    frame.fg[y][x] = Color.scale(from.fg[y][sx], dim);
                    frame.bg[y][x] = Color.scale(from.bg[y][sx], dim);
                }
            }
        }
        // Motes: a share of the dissolved cells fall toward the portal, taking their colour with them.
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (moteChance[y][x] > 0.2) {
                    continue;
                }
                double g = gone(x, y, u);
                if (g <= 0 || g >= 0.55) {
                    continue;
                }
                double k = g / 0.55;
                double fall = k * k;
                int mx = (int) Math.round(MathUtil.lerp(x, focusX, fall));
                int my = (int) Math.round(MathUtil.lerp(y, focusY, fall));
                if (!frame.inBounds(mx, my)) {
                    continue;
                }
                int colour = Color.lerp(brighten(from.visualColor(x, y)), accent, k * 0.8);
                frame.glyph[my][mx] = k < 0.5 ? Glyphs.DOT : '.';
                frame.fg[my][mx] = Color.scale(colour, 1 - k * 0.45);
            }
        }
        // A small light where everything is gathering.
        double glow = MathUtil.smoothstep(0.5, 1.2, u) * (1 - MathUtil.smoothstep(1.25, 1.42, u));
        if (glow > 0.01) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -5; dx <= 5; dx++) {
                    int gx = (int) Math.round(focusX) + dx;
                    int gy = (int) Math.round(focusY) + dy;
                    double d = Math.hypot(dx, dy * ASPECT);
                    if (frame.inBounds(gx, gy) && d < 5.5) {
                        frame.bg[gy][gx] = Color.lerp(frame.bg[gy][gx], accent, glow * 0.5 * (1 - d / 5.5));
                    }
                }
            }
        }
    }

    /** How far past its dissolve threshold a cell is; positive means it has dissolved. */
    private double gone(int x, int y, double u) {
        double d = Math.hypot(x - focusX, (y - focusY) * ASPECT) / reach;
        // Cells far from the portal let go first; the grain makes the edge ragged.
        double threshold = grain[y][x] * 0.62 + (1 - d) * 0.38;
        return u * 1.18 - threshold;
    }

    private static int brighten(int c) {
        return Color.lerp(c, 0xFFFFFF, 0.35);
    }

    // ----------------------------------------------------------------- phase 3

    private void reveal(FrameBuffer frame, double v) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double d = Math.hypot(x - arriveX, (y - arriveY) * ASPECT) / reach;
                double edge = v * 1.5 - (d + grain[y][x] * 0.24);
                if (edge <= 0) {
                    frame.glyph[y][x] = ' ';
                    frame.fg[y][x] = 0;
                    frame.bg[y][x] = 0;
                } else if (edge < 0.14) {
                    // The front: the dream first appears as a thin haze of light, then gains its detail.
                    double e = edge / 0.14;
                    int scene = frame.visualColor(x, y);
                    if (e < 0.55) {
                        frame.glyph[y][x] = e < 0.25 ? Glyphs.DOT : Glyphs.LIGHT;
                        frame.fg[y][x] = Color.lerp(accent, scene, e);
                        frame.bg[y][x] = Color.scale(frame.bg[y][x], e * 0.6);
                    } else {
                        frame.fg[y][x] = Color.lerp(accent, frame.fg[y][x], e);
                        frame.bg[y][x] = Color.lerp(Color.scale(accent, 0.25), frame.bg[y][x], e);
                    }
                } else if (edge < 0.5) {
                    double b = 0.72 + 0.28 * (edge - 0.14) / 0.36;
                    frame.fg[y][x] = Color.scale(frame.fg[y][x], b);
                    frame.bg[y][x] = Color.scale(frame.bg[y][x], b);
                }
            }
        }
    }

    private void titleCard(FrameBuffer frame, double alpha) {
        if (alpha <= 0.02) {
            return;
        }
        int ty = Math.max(1, height / 2 - 1);
        text(frame, (width - title.length()) / 2, ty, title, Color.scale(Color.lerp(accent, 0xFFFFFF, 0.55), alpha));
        if (tagline != null && tagline.length() < width - 4) {
            text(frame, (width - tagline.length()) / 2, ty + 2, tagline, Color.scale(accent, alpha * 0.6));
        }
    }

    private static void text(FrameBuffer frame, int x, int y, String s, int colour) {
        for (int i = 0; i < s.length(); i++) {
            if (frame.inBounds(x + i, y) && s.charAt(i) != ' ') {
                frame.glyph[y][x + i] = s.charAt(i);
                frame.fg[y][x + i] = colour;
            }
        }
    }
}
