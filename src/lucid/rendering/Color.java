package lucid.rendering;

/**
 * Colours are plain ints (0xRRGGBB) so colour buffers are simple int[][]
 * matrices with no per-cell objects.
 */
public final class Color {
    private Color() {
    }

    public static int rgb(int r, int g, int b) {
        return (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    public static int r(int c) {
        return (c >> 16) & 0xFF;
    }

    public static int g(int c) {
        return (c >> 8) & 0xFF;
    }

    public static int b(int c) {
        return c & 0xFF;
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    /** Linear blend from {@code a} (t = 0) to {@code b} (t = 1). */
    public static int lerp(int a, int b, double t) {
        if (t <= 0) {
            return a;
        }
        if (t >= 1) {
            return b;
        }
        int r = (int) (r(a) + (r(b) - r(a)) * t + 0.5);
        int g = (int) (g(a) + (g(b) - g(a)) * t + 0.5);
        int bl = (int) (b(a) + (b(b) - b(a)) * t + 0.5);
        return (r << 16) | (g << 8) | bl;
    }

    /** Multiplies brightness by {@code f}. */
    public static int scale(int c, double f) {
        return rgb((int) (r(c) * f + 0.5), (int) (g(c) * f + 0.5), (int) (b(c) * f + 0.5));
    }

    /** Perceived brightness, 0..255. */
    public static int luminance(int c) {
        return (r(c) * 54 + g(c) * 183 + b(c) * 19) >> 8;
    }

    /** Nearest colour in the xterm 256-colour palette (6x6x6 cube or grey ramp). */
    public static int to256(int c) {
        int r = r(c);
        int g = g(c);
        int b = b(c);
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        if (max - min < 12) {
            int grey = (r + g + b) / 3;
            if (grey < 5) {
                return 16;
            }
            if (grey > 244) {
                return 231;
            }
            return 232 + Math.min(23, (grey - 8 + 5) / 10);
        }
        return 16 + 36 * cube(r) + 6 * cube(g) + cube(b);
    }

    private static int cube(int v) {
        if (v < 48) {
            return 0;
        }
        if (v < 115) {
            return 1;
        }
        return Math.min(5, (v - 35) / 40);
    }

    public static String hex(int c) {
        return String.format("#%06X", c & 0xFFFFFF);
    }
}
