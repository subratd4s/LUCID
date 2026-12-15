package lucid.physics;

import lucid.rendering.FrameBuffer;

/**
 * The lake, modelled as a mirror that ripples.
 *
 * The reflection is stored in 2D arrays with one row per water row and one
 * column per screen column. For every water cell [r][c] the wave functions
 * below say which cell of the scene above the horizon it reflects:
 *
 *   sourceRow - the mirror image row (flipped about the horizon, compressed
 *               so the whole sky fits), nudged by a vertical ripple
 *   sourceCol - the same column, pushed sideways by three sine waves of
 *               different frequency and speed
 *
 * {@link #sample} fills {@code reflection[r][c]} with the colour found there.
 * Everything is a pure function of position and simulation time, so pausing
 * the simulation freezes the water and stepping advances it by one frame.
 */
public final class WaterSurface {
    public final int width;
    public final int rows;
    public final int horizon;
    /** Reflected scene colour for each water cell. */
    public final int[][] reflection;
    /** Wave height -1..1 for each water cell; drives brightness and ripple marks. */
    public final float[][] wave;
    private final double stretch;

    public WaterSurface(int width, int horizon, int rows) {
        this.width = width;
        this.horizon = horizon;
        this.rows = Math.max(1, rows);
        this.reflection = new int[this.rows][width];
        this.wave = new float[this.rows][width];
        this.stretch = Math.max(1.0, horizon * 0.8 / this.rows);
    }

    /** Sideways displacement of the reflection, in cells. Grows toward the viewer. */
    public double displacement(int r, int c, double time) {
        double depth = (r + 0.5) / rows;
        double w = Math.sin(r * 1.7 + time * 1.25 + c * 0.11) * 0.6
            + Math.sin(r * 0.9 - time * 0.7 + c * 0.045) * 1.1
            + Math.sin(c * 0.021 + time * 0.33) * 0.8;
        return w * (0.3 + 1.3 * depth);
    }

    /** Scene column reflected by water cell [r][c]. */
    public int sourceCol(int r, int c, double time) {
        int sc = c + (int) Math.round(displacement(r, c, time));
        return sc < 0 ? 0 : (sc >= width ? width - 1 : sc);
    }

    /** Scene row reflected by water cell [r][c]. */
    public int sourceRow(int r, int c, double time) {
        double ripple = 0.5 * Math.sin(c * 0.07 + time * 0.9 + r);
        int sr = horizon - 1 - (int) (r * stretch + ripple + 0.5);
        return sr < 0 ? 0 : (sr >= horizon ? horizon - 1 : sr);
    }

    /** Surface wave height at a cell: long horizontal bands that slide slowly. */
    public double waveHeight(int r, int c, double time) {
        double depth = (r + 0.5) / rows;
        double band = Math.sin(c * 0.19 / (0.6 + depth) + r * 2.3 + time * 1.1
            + 2.0 * Math.sin(r * 0.8 - time * 0.4));
        double swell = Math.sin(c * 0.045 - time * 0.5 + r * 0.6);
        return band * 0.7 + swell * 0.3;
    }

    /** Refills both matrices from the composited scene above the horizon. */
    public void sample(FrameBuffer scene, double time) {
        for (int r = 0; r < rows; r++) {
            int[] row = reflection[r];
            float[] waveRow = wave[r];
            for (int c = 0; c < width; c++) {
                row[c] = scene.visualColor(sourceCol(r, c, time), sourceRow(r, c, time));
                waveRow[c] = (float) waveHeight(r, c, time);
            }
        }
    }
}
