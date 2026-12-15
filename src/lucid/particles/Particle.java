package lucid.particles;

/**
 * One particle with fully independent state. Positions and velocities are in
 * screen cells (and cells per second). Instances are recycled by the particle
 * system, so fields are public and mutable.
 */
public final class Particle {
    public int id;
    public ParticleType type;
    public double x;
    public double y;
    public double vx;
    public double vy;
    /** Seconds lived so far. */
    public double age;
    /** Seconds this particle is allowed to live. */
    public double life;
    /** Current brightness 0..1, recomputed every step. */
    public double brightness;
    /** Per-particle random offset so no two animate in unison. */
    public double phase;
    /** Radius in cells (fog patches only). */
    public double size;
    /** Free for the owning world to use (a sub-kind, a home index...). */
    public int tag;
    public char glyph;
    public int color;

    public boolean expired() {
        return age >= life;
    }

    public String label() {
        return String.format("P%04d", id);
    }
}
