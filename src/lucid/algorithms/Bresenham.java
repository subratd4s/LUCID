package lucid.algorithms;

/**
 * Bresenham's line algorithm: visits the grid cells closest to a straight
 * line using only integer addition. The inspector uses it for connector lines.
 */
public final class Bresenham {
    private Bresenham() {
    }

    /** Receives each cell on the line, with its index along the line. */
    public interface Plotter {
        void plot(int x, int y, int step);
    }

    public static void line(int x0, int y0, int x1, int y1, Plotter plotter) {
        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        int step = 0;
        while (true) {
            plotter.plot(x0, y0, step++);
            if (x0 == x1 && y0 == y1) {
                return;
            }
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }
}
