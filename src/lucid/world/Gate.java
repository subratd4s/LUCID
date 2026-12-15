package lucid.world;

/**
 * A portal as the dream network sees it: where it is on screen and which
 * dream it leads to. Each world owns its gates and keeps their position and
 * glow up to date; the universe turns them into edges of the dream graph.
 */
public final class Gate {
    /** Id of the dream on the other side. */
    public final String target;
    /** Short name shown by "portal list". */
    public final String name;
    /** Centre of the opening, in screen cells. */
    public double x;
    public double y;
    /** Glow 0..1. */
    public double energy;
    /** A locked gate is visible in the graph but cannot be entered yet. */
    public boolean locked;

    public Gate(String target, String name, boolean locked) {
        this.target = target;
        this.name = name;
        this.locked = locked;
    }
}
