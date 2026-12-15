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
    public boolean explain(List<String> lines) {
        Flock flock = world.flock;
        Bird b = flock.selectedBird();
        Boids.Params p = flock.params;
        double sep = b.separation.length() * p.separationWeight;
        double ali = b.alignment.length() * p.alignmentWeight;
        double coh = b.cohesion.length() * p.cohesionWeight;
        String strongest = sep >= ali && sep >= coh ? "separation (too close to a neighbour)"
            : ali >= coh ? "alignment (matching its neighbours' heading)" : "cohesion (drifting toward their centre)";
        // Sign of the cross product of velocity and acceleration: which way the bird is turning.
        double cross = b.velocity.x * b.acceleration.y - b.velocity.y * b.acceleration.x;
        double along = b.velocity.x * b.acceleration.x + b.velocity.y * b.acceleration.y;
        String turn = Math.abs(cross) < 0.05 * b.velocity.length() * Math.max(1e-6, b.acceleration.length())
            ? "straight on" : (cross > 0 ? "clockwise on screen" : "anticlockwise on screen");
        lines.add("#BOIDS  ->  bird #" + b.id + " of " + flock.size());
        if (b.neighbourCount == 0) {
            lines.add("It has no other bird within " + fmt(p.perception) + " units, so all three rules give zero: "
                + "it flies on with its current velocity plus wind.");
        } else {
            lines.add("It sees " + b.neighbourCount + " birds within " + fmt(p.perception)
                + " units (the dotted links). Each step it computes three steering vectors from only those birds:");
            lines.add(String.format("  separation %.2f, alignment %.2f, cohesion %.2f (weighted)", sep, ali, coh));
            lines.add("Strongest now: " + strongest + ".");
        }
        lines.add(String.format("Why it moves: their sum is the acceleration (%+.1f, %+.1f); velocity += a*dt, "
            + "position += v*dt every 1/30 s, so it is turning %s and %s at %.1f units/s.",
            b.acceleration.x, b.acceleration.y, turn, along >= 0 ? "speeding up" : "slowing down",
            b.velocity.length()));
        lines.add("~No bird knows the flock's shape: it emerges from these local rules.");
        return true;
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    @Override
    public String next() {
        Flock flock = world.flock;
        flock.select(flock.selectedIndex() + 1);
        return "following bird #" + flock.selectedBird().id;
    }
}
