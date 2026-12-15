package lucid.inspector;

import java.util.List;
import lucid.algorithms.Boids;
import lucid.entities.Bird;
import lucid.entities.Flock;
import lucid.math.Vec2;
import lucid.rendering.Palette;
import lucid.world.ForgottenSky;

/**
 * Boids. Follows one bird, draws a link to each of its real neighbours and an
 * arrow along its velocity, and prints the three steering vectors computed
 * for it in the last simulation step.
 */
public final class BoidsInspector implements ConceptInspector {
    private static final int NEIGHBOUR_BG = 0x2B2166;
    private static final char[] ARROWS = {'→', '↘', '↓', '↙', '←', '↖', '↑', '↗'};
    private final ForgottenSky world;

    public BoidsInspector(ForgottenSky world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.BOIDS;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        Flock flock = world.flock;
        Bird bird = flock.selectedBird();
        int col = Flock.column(bird);
        int row = Flock.row(bird);
        o.label(Concept.BOIDS, col, row, focused
            ? "BOIDS ALGORITHM  bird #" + bird.id + ", " + bird.neighbourCount + " neighbours"
            : "BOIDS ALGORITHM");
        if (!focused) {
            return;
        }
        for (int i = 0; i < flock.selectedNeighbourCount; i++) {
            Bird other = flock.birds[flock.selectedNeighbours[i]];
            int oc = Flock.column(other);
            int or = Flock.row(other);
            o.link(col, row, oc, or, '·', Palette.UI_LINK);
            o.highlight(oc, or, NEIGHBOUR_BG);
        }
        o.highlight(col, row, Palette.UI_ACCENT);
        o.mark(col, row, 'v', Palette.UI_BG);

        // Velocity arrow, three world units ahead of the bird.
        Vec2 v = bird.velocity;
        double speed = v.length();
        if (speed > 1e-6) {
            int ax = col + (int) Math.round(v.x / speed * 3);
            int ay = row + (int) Math.round(v.y / speed * 3 / Flock.ASPECT);
            if (ax != col || ay != row) {
                int octant = (int) Math.round(Math.atan2(v.y, v.x) / (Math.PI / 4));
                o.mark(ax, ay, ARROWS[Math.floorMod(octant, 8)], Palette.UI_HILITE);
            }
        }
    }

    @Override
    public void describe(List<String> lines) {
        Flock flock = world.flock;
        Bird b = flock.selectedBird();
        Boids.Params p = flock.params;
        lines.add("#BOIDS INSPECTOR");
        lines.add("Bird #" + b.id + " of " + flock.size() + "     ('next' follows another)");
        lines.add(String.format("Position      (%.1f, %.1f)", b.position.x, b.position.y));
        lines.add(String.format("Velocity      (%+.2f, %+.2f)  |v| %.2f", b.velocity.x, b.velocity.y,
            b.velocity.length()));
        lines.add("Neighbours    " + b.neighbourCount + " within radius " + p.perception);
        lines.add("");
        lines.add("#Steering vectors (last step)");
        lines.add(vector("1 Separation", b.separation, p.separationWeight));
        lines.add(vector("2 Alignment ", b.alignment, p.alignmentWeight));
        lines.add(vector("3 Cohesion  ", b.cohesion, p.cohesionWeight));
        lines.add(String.format("Acceleration  (%+.2f, %+.2f)", b.acceleration.x, b.acceleration.y));
        lines.add("");
        lines.add(String.format("Speed limits  %.1f … %.1f units/s", p.minSpeed, p.maxSpeed));
        lines.add(String.format("Max force     %.1f", p.maxForce));
        lines.add("~Each bird sees only its neighbours;");
        lines.add("~the flock shape is never scripted.");
    }

    private static String vector(String name, Vec2 v, double weight) {
        return String.format("%s (%+.2f, %+.2f) ×%.2f", name, v.x, v.y, weight);
    }

    @Override
    public String next() {
        Flock flock = world.flock;
        flock.select(flock.selectedIndex() + 1);
        return "following bird #" + flock.selectedBird().id;
    }
}
