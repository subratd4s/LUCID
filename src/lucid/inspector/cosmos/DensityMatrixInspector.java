package lucid.inspector.cosmos;

import java.util.List;
import java.util.Locale;
import lucid.algorithms.Gravity;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Overlay;
import lucid.math.MathUtil;
import lucid.rendering.Color;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Palette;
import lucid.util.Telemetry;
import lucid.world.cosmos.Body;
import lucid.world.cosmos.BodyKind;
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
    public boolean explain(List<String> lines) {
        CosmicVoidPainter painter = world.painter();
        int r = probeRow();
        int c = probeCol();
        float d = painter.density[r][c];
        float glow = painter.glow[r][c];
        float b = painter.brightness(r, c);
        boolean nearOnly = painter.onSilhouette(r, c);

        // Which bodies the painter put in this cell: the same projection it uses, read only.
        Body hole = world.hole;
        List<Body> bodies = world.sim.bodies;
        int disc = 0;
        int other = 0;
        double speedSum = 0;
        for (int i = 1; i < bodies.size(); i++) {
            Body body = bodies.get(i);
            double rx = body.x - hole.x;
            double ry = body.y - hole.y;
            if (world.hiddenByHole(rx, ry)
                || (int) Math.floor(world.centreX + rx * world.kx) != c
                || (int) Math.floor(world.centreY + ry * world.ky) != r) {
                continue;
            }
            if (body.kind == BodyKind.DISC || body.kind == BodyKind.MEMBER) {
                disc++;
                speedSum += Math.hypot(body.vx - hole.vx, body.vy - hole.vy);
            } else {
                other++;
            }
        }

        // The glyph paintDisc draws from these numbers.
        char glyph = CosmicVoidPainter.glyphFor(b);
        String drawn;
        if (nearOnly) {
            drawn = glyph == 0 ? "at most a dot" : "'" + glyph + "'";
        } else if (d > 0) {
            drawn = "'" + (glyph == 0 ? '·' : glyph) + "'";
        } else if (b >= CosmicVoidPainter.fillLevel()) {
            drawn = "a shade block filled in from its neighbours' glow";
        } else {
            drawn = "nothing";
        }
        float nextLevel = -1;
        for (float level : CosmicVoidPainter.GLYPH_LEVELS) {
            if (level > b) {
                nextLevel = level;
                break;
            }
        }

        lines.add(String.format(Locale.ROOT, "#2D MATRIX  ->  density[%d][%d] = %.2f", r, c, d));
        lines.add(String.format(Locale.ROOT, "Each frame the painter clears float[%d][%d] density, then every disc "
            + "body adds its brightness to the one cell it projects into: %d here now%s.", world.height,
            world.width, disc, other > 0 ? ", plus " + other + " large (glow only)" : ""));
        lines.add(String.format(Locale.ROOT, "glow = %.2f: the light around it, blurred 1 2 3 2 1 across and 1 2 1 "
            + "down.", glow));
        lines.add(String.format(Locale.ROOT, "%s = %.2f: %s%s.",
            nearOnly ? "Over the hole only the near half counts; brightness" : "brightness = 0.3 x density + 2.1 x glow",
            b, drawn.equals("nothing") ? "no glyph" : "shows " + drawn, nextLevel < 0 ? " (top of the ramp)"
                : String.format(Locale.ROOT, "; %.2f would show '%s'", nextLevel,
                    CosmicVoidPainter.glyphFor(nextLevel))));
        double radius = painter.cellRadius(r, c);
        double eps2 = world.sim.softening * world.sim.softening;
        double speed = disc > 0 ? speedSum / disc : Gravity.circularSpeed(world.sim.g, hole.mass, radius, eps2);
        double cellWidth = 1 / world.kx;
        lines.add(String.format(Locale.ROOT, "Why it changes: the cell looks at the disc %.0f units out; %s %.1f "
            + "u/s and cross its %.2f units in %.2f s, so bodies keep coming and going.", radius,
            disc > 0 ? "bodies here move" : "orbits there move", speed, cellWidth, cellWidth / speed));
        lines.add("~The probe drifts across the inner disc.");
        return true;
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
