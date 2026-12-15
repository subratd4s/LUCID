package lucid.algorithms;

import lucid.entities.Bird;
import lucid.math.Vec2;

/**
 * Craig Reynolds' Boids (1987): three local rules that, applied to every bird
 * independently, produce flocking without any leader or script.
 *
 *   1. Separation - steer away from birds that are too close
 *   2. Alignment  - steer toward the average heading of nearby birds
 *   3. Cohesion   - steer toward the centre of nearby birds
 *
 * Each rule yields a "steering" vector: the velocity the bird would like,
 * minus the velocity it has, limited to a maximum force. All methods write
 * into a caller-supplied vector and allocate nothing.
 */
public final class Boids {
    private Boids() {
    }

    /** Tunable flock behaviour. */
    public static final class Params {
        public double perception = 9.0;
        public double separationRadius = 3.4;
        public double maxSpeed = 7.0;
        public double minSpeed = 3.2;
        public double maxForce = 9.0;
        public double separationWeight = 1.7;
        public double alignmentWeight = 1.0;
        public double cohesionWeight = 0.85;
    }

    /**
     * Rule 1. Sums vectors pointing away from each neighbour closer than
     * {@code radius}, weighted by 1/distance so the nearest push hardest.
     */
    public static void separation(Bird self, Bird[] birds, int[] neighbours, int count,
                                  double radius, Params p, Vec2 out) {
        out.set(0, 0);
        int close = 0;
        for (int i = 0; i < count; i++) {
            Bird other = birds[neighbours[i]];
            double dx = self.position.x - other.position.x;
            double dy = self.position.y - other.position.y;
            double d2 = dx * dx + dy * dy;
            if (d2 > 1e-9 && d2 < radius * radius) {
                out.add(dx / d2, dy / d2); // unit direction (d/|d|) scaled by 1/|d|
                close++;
            }
        }
        if (close > 0) {
            steerToward(self, out, p);
        }
    }

    /** Rule 2. Desired velocity = average velocity of the neighbours. */
    public static void alignment(Bird self, Bird[] birds, int[] neighbours, int count,
                                 Params p, Vec2 out) {
        out.set(0, 0);
        if (count == 0) {
            return;
        }
        for (int i = 0; i < count; i++) {
            out.add(birds[neighbours[i]].velocity);
        }
        out.scale(1.0 / count);
        steerToward(self, out, p);
    }

    /** Rule 3. Desired direction = from this bird to the neighbours' centre of mass. */
    public static void cohesion(Bird self, Bird[] birds, int[] neighbours, int count,
                                Params p, Vec2 out) {
        out.set(0, 0);
        if (count == 0) {
            return;
        }
        for (int i = 0; i < count; i++) {
            out.add(birds[neighbours[i]].position);
        }
        out.scale(1.0 / count);
        out.sub(self.position);
        steerToward(self, out, p);
    }

    /**
     * Reynolds steering: turn a desired direction into a bounded force.
     * steering = desired velocity (at full speed) - current velocity.
     */
    private static void steerToward(Bird self, Vec2 desired, Params p) {
        if (desired.lengthSq() < 1e-12) {
            desired.set(0, 0);
            return;
        }
        desired.setMagnitude(p.maxSpeed);
        desired.sub(self.velocity);
        desired.limit(p.maxForce);
    }
}
