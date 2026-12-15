package lucid.rendering;

import java.util.Arrays;

/**
 * A fully opaque frame: one glyph, one foreground colour and one background
 * colour per terminal cell. The compositor flattens all layers into the "back"
 * frame buffer; the terminal renderer keeps a "front" copy of what is already
 * on screen and only sends the difference.
 */
public final class FrameBuffer {
    public final int width;
    public final int height;
    public final char[][] glyph;
    public final int[][] fg;
    public final int[][] bg;

    public FrameBuffer(int width, int height) {
        this.width = width;
        this.height = height;
        glyph = new char[height][width];
        fg = new int[height][width];
        bg = new int[height][width];
        clear(0);
    }

    public void clear(int bgColor) {
        for (int y = 0; y < height; y++) {
            Arrays.fill(glyph[y], ' ');
            Arrays.fill(fg[y], 0);
            Arrays.fill(bg[y], bgColor);
        }
    }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    public void set(int x, int y, char ch, int fgColor, int bgColor) {
        if (inBounds(x, y)) {
            glyph[y][x] = ch;
            fg[y][x] = fgColor;
            bg[y][x] = bgColor;
        }
    }

    public void text(int x, int y, String s, int fgColor) {
        for (int i = 0; i < s.length(); i++) {
            if (inBounds(x + i, y)) {
                glyph[y][x + i] = s.charAt(i);
                fg[y][x + i] = fgColor;
            }
        }
    }

    /** The colour a viewer perceives in a cell: background mixed with glyph ink. */
    public int visualColor(int x, int y) {
        float cov = Glyphs.coverage(glyph[y][x]);
        return cov <= 0 ? bg[y][x] : Color.lerp(bg[y][x], fg[y][x], cov);
    }

    /** Plain-text dump of one row (used by headless snapshots and tests). */
    public String rowText(int y, boolean unicode) {
        StringBuilder sb = new StringBuilder(width);
        for (int x = 0; x < width; x++) {
            char c = glyph[y][x];
            sb.append(unicode ? c : Glyphs.toAscii(c));
        }
        return sb.toString();
    }
}
