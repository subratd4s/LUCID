package lucid.rendering;

/**
 * Differential terminal renderer.
 *
 * It remembers what is already on screen (the front buffer) and, for each new
 * frame (the back buffer), emits ANSI only for the cells that changed: a
 * cursor jump to the start of each changed run, colour codes only when the
 * colour actually differs from the last one sent, then the characters.
 * Everything is appended to one StringBuilder so the caller can send the
 * whole frame to the terminal in a single write - no flicker, no scrolling.
 *
 * This class produces text only; it never touches System.out, which keeps it
 * testable and keeps simulation code independent of the terminal.
 */
public final class TerminalRenderer {
    private static final int UNSET = Integer.MIN_VALUE;

    private final int width;
    private final int height;
    private final ColorMode colorMode;
    private final boolean unicode;
    private final int rowOffset;

    private final char[][] frontGlyph;
    private final int[][] frontFg;
    private final int[][] frontBg;
    private boolean frontValid;
    private int lastChanged;

    public TerminalRenderer(int width, int height, ColorMode colorMode, boolean unicode, int rowOffset) {
        this.width = width;
        this.height = height;
        this.colorMode = colorMode;
        this.unicode = unicode;
        this.rowOffset = rowOffset;
        frontGlyph = new char[height][width];
        frontFg = new int[height][width];
        frontBg = new int[height][width];
    }

    /** Forgets the front buffer so the next frame repaints every cell. */
    public void invalidate() {
        frontValid = false;
    }

    /** Number of cells the last call to {@link #render} had to repaint. */
    public int lastChangedCells() {
        return lastChanged;
    }

    public int cellCount() {
        return width * height;
    }

    /** Appends the ANSI needed to turn the screen into {@code back}. */
    public void render(FrameBuffer back, StringBuilder out) {
        int changed = 0;
        int curFg = UNSET;
        int curBg = UNSET;
        int cursorX = -1;
        int cursorY = -1;
        int h = Math.min(height, back.height);
        int w = Math.min(width, back.width);

        for (int y = 0; y < h; y++) {
            char[] bgl = back.glyph[y];
            int[] bfg = back.fg[y];
            int[] bbg = back.bg[y];
            for (int x = 0; x < w; x++) {
                char ch = bgl[x];
                int fg = bfg[x];
                int bg = bbg[x];

                // Resolve the cell to what this terminal can actually show.
                if (colorMode == ColorMode.TRUECOLOR) {
                    float cov = Glyphs.shadeCoverage(ch);
                    if (cov > 0f) {
                        bg = Color.lerp(bg, fg, cov);
                        ch = ' ';
                    }
                }
                if (!unicode) {
                    ch = Glyphs.toAscii(ch);
                }
                if (colorMode == ColorMode.ANSI256) {
                    fg = Color.to256(fg);
                    bg = Color.to256(bg);
                } else if (colorMode == ColorMode.NONE) {
                    fg = 0;
                    bg = 0;
                }
                if (ch == ' ') {
                    fg = 0;
                }

                if (frontValid && frontGlyph[y][x] == ch && frontFg[y][x] == fg && frontBg[y][x] == bg) {
                    continue;
                }
                frontGlyph[y][x] = ch;
                frontFg[y][x] = fg;
                frontBg[y][x] = bg;
                changed++;

                if (cursorX != x || cursorY != y) {
                    out.append("\u001b[").append(y + 1 + rowOffset).append(';').append(x + 1).append('H');
                }
                if (colorMode != ColorMode.NONE) {
                    if (bg != curBg) {
                        appendColor(out, bg, false);
                        curBg = bg;
                    }
                    if (ch != ' ' && fg != curFg) {
                        appendColor(out, fg, true);
                        curFg = fg;
                    }
                }
                out.append(ch);
                cursorX = x + 1;
                cursorY = y;
            }
        }
        frontValid = true;
        lastChanged = changed;
    }

    private void appendColor(StringBuilder out, int color, boolean foreground) {
        out.append("\u001b[").append(foreground ? "38" : "48");
        if (colorMode == ColorMode.TRUECOLOR) {
            out.append(";2;").append(Color.r(color)).append(';').append(Color.g(color)).append(';')
                .append(Color.b(color));
        } else {
            out.append(";5;").append(color);
        }
        out.append('m');
    }
}
