package lucid.world.cosmos;

/** What a body in The Cosmic Void is. The physics treats every kind identically; the kind decides how it is drawn and managed. */
public enum BodyKind {
    /** The black hole: simply the most massive body in the simulation. */
    HOLE("black hole"),
    /** One of the hundreds of small bodies of the accretion disc. */
    DISC("disc body"),
    /** A larger body on an eccentric orbit; it is tracked and leaves a trail. */
    WANDERER("wanderer"),
    /** The massive centre of a small star cluster; tracked, leaves a trail. */
    CORE("cluster core"),
    /** A star belonging to (or stripped from) a cluster. */
    MEMBER("cluster star"),
    /** A fast body on an open trajectory that passes through once. */
    METEOR("meteor");

    public final String label;

    BodyKind(String label) {
        this.label = label;
    }
}
