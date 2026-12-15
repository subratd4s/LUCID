package lucid.particles;

/** The kinds of particle the engine can simulate. Each has its own motion rule. */
public enum ParticleType {
    /** Warm blinking lights that wander near the ruins. */
    FIREFLY,
    /** Slow, twinkling motes sinking through the sky. */
    STARDUST,
    /** Faint dust carried by the wind near the lake. */
    DUST,
    /** The bright head of a shooting star. */
    METEOR,
    /** The fading streak a meteor leaves behind. */
    METEOR_TRAIL,
    /** A soft patch of fog drifting along the horizon. */
    FOG,
    /** Sparks spiralling out of the awakened portal. */
    PORTAL_SPARK,
    /**
     * Moves in a straight line at its own velocity; the owning world steers it
     * (and sets its brightness) by walking the list itself.
     */
    FREE,
    /** Drifts at its own velocity and simply fades out over its life. */
    EMBER
}
