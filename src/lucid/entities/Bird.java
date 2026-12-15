package lucid.entities;

import lucid.math.Vec2;

/**
 * One autonomous bird (a "boid"). Position and velocity are in world units,
 * where one unit is the width of a terminal cell in both directions (see
 * Flock for why). The three steering vectors from the last simulation step
 * are kept so the inspector can show the real values.
 */
public final class Bird {
    public final int id;
    public final Vec2 position = new Vec2();
    public final Vec2 velocity = new Vec2();
    public final Vec2 acceleration = new Vec2();

    /** Last computed steering contributions (before weighting). */
    public final Vec2 separation = new Vec2();
    public final Vec2 alignment = new Vec2();
    public final Vec2 cohesion = new Vec2();
    public int neighbourCount;

    /** Wing-beat phase, advanced by the simulation. */
    public double flap;

    public Bird(int id) {
        this.id = id;
    }
}
