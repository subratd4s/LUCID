package lucid.inspector.cosmos;

import java.util.List;
import java.util.Locale;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Overlay;
import lucid.math.MathUtil;
import lucid.rendering.Color;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Palette;
import lucid.util.Telemetry;
import lucid.world.cosmos.CosmicVoid;
import lucid.world.cosmos.CosmicVoidPainter;

/**
 * 2D arrays. The accretion disc is drawn from a density matrix: every body
 * adds its brightness to one cell, and the cell's glyph is chosen from the
 * total. This inspector probes one cell of that matrix and shows the numbers
 * behind the character on screen.
 */
public final class DensityMatrixInspector implements ConceptInspector {
    private final CosmicVoid world;
    private final FrameBuffer frame;
    private final Telemetry telemetry;

    public DensityMatrixInspector(CosmicVoid world, FrameBuffer frame, Telemetry telemetry) {
        this.world = world;
        this.frame = frame;
        this.telemetry = telemetry;
    }

    @Override
    public Concept concept() {
        return Concept.MATRIX;
    }

    /** The probed row: just in front of the hole, where the disc is densest. */
    private int probeRow() {
        return MathUtil.clamp((int) world.centreY + 1, 0, world.height - 1);
    }

    /** The probed column wanders slowly across the bright inner disc beside the hole. */
    private int probeCol() {
        double radius = 24 + 7 * Math.sin(world.time() * 0.15);
        return MathUtil.clamp((int) (world.centreX + radius * world.kx), 2, world.width - 3);
    }

    @Override
    public boolean overview() {
        return false;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        int r = probeRow();
        int c = probeCol();
        CosmicVoidPainter painter = world.painter();
        o.label(Concept.MATRIX, c, r, focused
            ? String.format(Locale.ROOT, "2D MATRIX  density[%d][%d] = %.2f", r, c, painter.density[r][c])
            : "2D MATRIX");
        if (!focused) {
            return;
        }
        o.highlight(c, r, Palette.UI_ACCENT);
        o.mark(c - 1, r, '[', Palette.UI_ACCENT);
        o.mark(c + 1, r, ']', Palette.UI_ACCENT);
    }

    @Override
    public void describe(List<String> lines) {
        CosmicVoidPainter painter = world.painter();
        int r = probeRow();
        int c = probeCol();
        float d = painter.density[r][c];
        float b = painter.brightness(r, c);
        char glyph = CosmicVoidPainter.glyphFor(b);
        lines.add("#2D MATRIX INSPECTOR");
        lines.add("Frame buffer    " + frame.width + " x " + frame.height + " = " + frame.width * frame.height
            + " cells");
        lines.add("Per cell        glyph[][] fg[][] bg[][]");
        if (telemetry.totalCells > 0) {
            lines.add(String.format(Locale.ROOT, "Redrawn cells   %d of %d (%.0f%%)", telemetry.changedCells,
                telemetry.totalCells, 100.0 * telemetry.changedCells / telemetry.totalCells));
        }
        lines.add("#Density matrix of the disc");
        lines.add("float[" + world.height + "][" + world.width + "] density, refilled per frame");
        lines.add(String.format(Locale.ROOT, "density[%d][%d]   %.2f", r, c, d));
        lines.add(String.format(Locale.ROOT, "glow[%d][%d]      %.2f  (blurred)", r, c, painter.glow[r][c]));
        lines.add(String.format(Locale.ROOT, "brightness       %.2f  → glyph %s", b,
            glyph == 0 ? "none" : "'" + glyph + "'"));
        lines.add("colour           " + (d > 0 ? Color.hex(painter.cellColor(r, c)) : "-")
            + String.format(Locale.ROOT, "  r = %.0f units", painter.cellRadius(r, c)));
        lines.add("#density[" + (r - 1) + ".." + (r + 1) + "][" + (c - 2) + ".." + (c + 2) + "]");
        for (int y = r - 1; y <= r + 1; y++) {
            StringBuilder sb = new StringBuilder();
            for (int x = c - 2; x <= c + 2; x++) {
                boolean inside = y >= 0 && y < world.height && x >= 0 && x < world.width;
                sb.append(String.format(Locale.ROOT, "%6.2f", inside ? painter.density[y][x] : 0f));
            }
            lines.add(sb.toString());
        }
        lines.add("~Each body adds to one cell: O(bodies).");
        lines.add("~Ramp by brightness: · ∙ • ░ ▒ ▓ █");
    }
}
