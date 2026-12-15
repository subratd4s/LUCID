package lucid.rendering;

import java.util.Arrays;

/**
 * A small set of cells positioned relative to an origin. Scene tree nodes own
 * sprites; the procedural generators build them cell by cell.
 */
public final class Sprite {
    public int count;
    public int[] dx = new int[16];
    public int[] dy = new int[16];
    public char[] ch = new char[16];
    public int[] fg = new int[16];
    public int[] bg = new int[16];

    public int minX = Integer.MAX_VALUE;
    public int minY = Integer.MAX_VALUE;
    public int maxX = Integer.MIN_VALUE;
    public int maxY = Integer.MIN_VALUE;

    /** Adds a cell with a transparent background. */
    public Sprite put(int x, int y, char c, int fgColor) {
        return put(x, y, c, fgColor, Layer.NONE);
    }

    public Sprite put(int x, int y, char c, int fgColor, int bgColor) {
        if (count == dx.length) {
            int n = count * 2;
            dx = Arrays.copyOf(dx, n);
            dy = Arrays.copyOf(dy, n);
            ch = Arrays.copyOf(ch, n);
            fg = Arrays.copyOf(fg, n);
            bg = Arrays.copyOf(bg, n);
        }
        dx[count] = x;
        dy[count] = y;
        ch[count] = c;
        fg[count] = fgColor;
        bg[count] = bgColor;
        count++;
        minX = Math.min(minX, x);
        minY = Math.min(minY, y);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
        return this;
    }

    public boolean isEmpty() {
        return count == 0;
    }
}
