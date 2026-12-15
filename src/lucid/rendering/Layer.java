package lucid.rendering;

import java.util.Arrays;

/**
 * One transparent sheet of the scene: three parallel 2D matrices (glyph,
 * foreground colour, background colour) plus an optional "tint" used for
 * translucent effects such as fog, cloud and glow.
 *
 * Transparency rules:
 *   glyph 0      - this layer draws no character here (lower layers show through)
 *   bg NONE      - this layer has no background here
 *   tintAlpha 0  - no tint
 *
 * Every write is bounds-checked, so callers can draw shapes that hang off the
 * edge of the screen without any clipping code of their own.
 */
public final class Layer {
    public static final int NONE = -1;

    public final String name;
    public final int width;
    public final int height;
    public final char[][] glyph;
    public final int[][] fg;
    public final int[][] bg;
    public final float[][] tintAlpha;
    public final int[][] tintColor;

    public Layer(String name, int width, int height) {
        this.name = name;
        this.width = width;
        this.height = height;
        glyph = new char[height][width];
        fg = new int[height][width];
        bg = new int[height][width];
        tintAlpha = new float[height][width];
        tintColor = new int[height][width];
        clear();
    }

    public void clear() {
        for (int y = 0; y < height; y++) {
            Arrays.fill(glyph[y], (char) 0);
            Arrays.fill(bg[y], NONE);
            Arrays.fill(tintAlpha[y], 0f);
        }
    }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    /** Draws a character, keeping whatever background is already underneath. */
    public void put(int x, int y, char ch, int fgColor) {
        if (inBounds(x, y)) {
            glyph[y][x] = ch;
            fg[y][x] = fgColor;
        }
    }

    /** Draws a character on an opaque background. */
    public void put(int x, int y, char ch, int fgColor, int bgColor) {
        if (inBounds(x, y)) {
            glyph[y][x] = ch;
            fg[y][x] = fgColor;
            bg[y][x] = bgColor;
        }
    }

    /** Sets only the background, leaving any character from lower layers visible. */
    public void setBg(int x, int y, int bgColor) {
        if (inBounds(x, y)) {
            bg[y][x] = bgColor;
        }
    }

    public void text(int x, int y, String s, int fgColor) {
        for (int i = 0; i < s.length(); i++) {
            put(x + i, y, s.charAt(i), fgColor);
        }
    }

    public void text(int x, int y, String s, int fgColor, int bgColor) {
        for (int i = 0; i < s.length(); i++) {
            put(x + i, y, s.charAt(i), fgColor, bgColor);
        }
    }

    /**
     * Adds a translucent wash of {@code color}. Repeated tints on one cell
     * accumulate like overlapping sheets of glass.
     */
    public void tint(int x, int y, int color, double alpha) {
        if (!inBounds(x, y) || alpha <= 0) {
            return;
        }
        float old = tintAlpha[y][x];
        float a = (float) Math.min(1.0, alpha);
        if (old <= 0f) {
            tintAlpha[y][x] = a;
            tintColor[y][x] = color;
        } else {
            float combined = 1f - (1f - old) * (1f - a);
            tintColor[y][x] = Color.lerp(tintColor[y][x], color, a / (old + a));
            tintAlpha[y][x] = combined;
        }
    }
}
