package lucid.world.cosmos;

import lucid.structures.CircularBuffer;

/**
 * One gravitating body. Positions are in world units on the orbital plane,
 * velocities in units per second. Fields are public and mutable because the
 * integrator updates hundreds of these every step.
 */
public final class Body {
    /** Unique for the lifetime of the dream; the key of the id -> body hash map. */
    public final int id;
    public BodyKind kind;
    public double x;
    public double y;
    public double vx;
    public double vy;
    /** Acceleration from the most recent force evaluation. */
    public double ax;
    public double ay;
    public double mass;
    /** Physical radius, used for merging and capture. */
    public double radius;
    /** Own colour (0xRRGGBB). Disc bodies are instead coloured by their temperature. */
    public int color;
    /** Seconds since this body entered the simulation; new bodies fade in. */
    public double age;
    /** Id of the cluster core this body orbits, or -1. Resolved through the hash map. */
    public int coreId = -1;
    /** Orbital history; only tracked bodies (wanderers and cores) own one. */
    public CircularBuffer trail;
    /** Position of this body in the body list during the latest force evaluation. */
    public int index;
    /** Set when the body has been captured, merged or has escaped; it is removed at the end of the step. */
    public boolean dead;

    public Body(int id, BodyKind kind) {
        this.id = id;
        this.kind = kind;
    }

    public boolean tracked() {
        return trail != null;
    }

    public double speed() {
        return Math.sqrt(vx * vx + vy * vy);
    }

    public String label() {
        return "B" + id;
    }
}
