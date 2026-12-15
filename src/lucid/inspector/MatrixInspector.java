package lucid.inspector;

import java.util.List;
import lucid.math.MathUtil;
import lucid.physics.WaterSurface;
import lucid.rendering.Color;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Palette;
import lucid.util.Telemetry;
import lucid.world.ForgottenSky;

/**
 * 2D arrays. Shows that the screen itself is a set of matrices, and follows
 * one cell of the lake's reflection matrix back to the scene cell it mirrors.
 */
public final class MatrixInspector implements ConceptInspector {
    private final ForgottenSky world;
    private final FrameBuffer frame;
    private final Telemetry telemetry;

    public MatrixInspector(ForgottenSky world, FrameBuffer frame, Telemetry telemetry) {
        this.world = world;
        this.frame = frame;
        this.telemetry = telemetry;
    }

    @Override
    public Concept concept() {
        return Concept.MATRIX;
    }

    private int probeRow() {
        return world.water.rows / 2;
    }

    /** The probed column wanders slowly around the moon's reflection. */
    private int probeCol() {
        double c = world.moon.centerX + 7 * Math.sin(world.time() * 0.15);
        return MathUtil.clamp((int) c, 1, world.width - 2);
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        int r = probeRow();
        int c = probeCol();
        int y = world.horizon + r;
        o.label(Concept.MATRIX, c, y, focused ? "2D MATRIX  reflection[" + r + "][" + c + "]" : "2D MATRIX");
        if (!focused) {
            return;
        }
        WaterSurface water = world.water;
        int sx = water.sourceCol(r, c, world.time());
        int sy = water.sourceRow(r, c, world.time());
        o.link(c, y, sx, sy, '·', Palette.UI_LINK);
        o.highlight(c, y, Palette.UI_ACCENT);
        o.mark(c - 1, y, '[', Palette.UI_ACCENT);
        o.mark(c + 1, y, ']', Palette.UI_ACCENT);
        o.highlight(sx, sy, Palette.UI_HILITE);
        o.mark(sx - 1, sy, '[', Palette.UI_HILITE);
        o.mark(sx + 1, sy, ']', Palette.UI_HILITE);
    }

    @Override
    public boolean explain(List<String> lines) {
        int r = probeRow();
        int c = probeCol();
        WaterSurface water = world.water;
        double t = world.time();
        int sx = water.sourceCol(r, c, t);
        int sy = water.sourceRow(r, c, t);
        lines.add("#2D MATRIX  ->  lake cell reflection[" + r + "][" + c + "]");
        lines.add("The lake is a 2D array, " + water.rows + " rows x " + water.width + " columns. Each frame, "
            + "cell [" + r + "][" + c + "] copies the colour of one sky cell: row " + sy + ", column " + sx
            + " (the bracketed cell the dots lead to).");
        lines.add("Row: mirrored around the horizon (row " + world.horizon + "), so the lake shows the sky upside down.");
        lines.add(String.format("Column: shifted by the wave function, %+.2f cells now, a sum of sines of row, "
            + "column and time.", water.displacement(r, c, t)));
        lines.add("Why it shimmers: that shift changes every frame, so the cell keeps sampling a slightly different "
            + "sky cell. Nothing in the lake is drawn by hand; it is all index arithmetic on two matrices.");
        return true;
    }

    @Override
    public void describe(List<String> lines) {
        WaterSurface water = world.water;
        int r = probeRow();
        int c = probeCol();
        int sx = water.sourceCol(r, c, world.time());
        int sy = water.sourceRow(r, c, world.time());
        int cells = frame.width * frame.height;
        lines.add("#2D MATRIX INSPECTOR");
        lines.add("Frame buffer    " + frame.width + " x " + frame.height + " = " + cells + " cells");
        lines.add("Per cell        glyph[][] fg[][] bg[][]");
        lines.add("Layers          " + Compositor.LAYER_COUNT + " matrices, composited");
        if (telemetry.totalCells > 0) {
            lines.add(String.format("Redrawn cells   %d of %d (%.0f%%)", telemetry.changedCells,
                telemetry.totalCells, 100.0 * telemetry.changedCells / telemetry.totalCells));
        }
        lines.add("");
        lines.add("#Water reflection matrix");
        lines.add("int[" + water.rows + "][" + water.width + "] reflection");
        lines.add("reflection[" + r + "][" + c + "] = scene[" + sy + "][" + sx + "]");
        lines.add("  mirror row    " + sy + "  (flip about row " + world.horizon + ")");
        lines.add("  wave shift    " + (sx - c) + " column(s)");
        lines.add("  scene colour  " + Color.hex(water.reflection[r][c]));
        int y = world.horizon + r;
        lines.add("  lake colour   " + Color.hex(frame.bg[y][c]));
        lines.add("~Access by index is O(1); a full");
        lines.add("~refresh is O(rows x cols) per frame.");
    }
}
