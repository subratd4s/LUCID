package lucid.events;

/**
 * A scheduled happening. Events are ordered by the simulation time at which
 * they are due; the sequence number breaks ties so that events scheduled for
 * the same instant run in the order they were scheduled (and so that runs are
 * reproducible).
 */
public final class WorldEvent implements Comparable<WorldEvent> {
    public final double time;
    public final EventKind type;
    public final long sequence;
    /** Meaning depends on the type (meteor count, fog level, wind speed...). */
    public final double magnitude;
    /** Recurring events schedule their own successor when they run. */
    public final boolean recurring;

    public WorldEvent(double time, EventKind type, long sequence, double magnitude, boolean recurring) {
        this.time = time;
        this.type = type;
        this.sequence = sequence;
        this.magnitude = magnitude;
        this.recurring = recurring;
    }

    @Override
    public int compareTo(WorldEvent other) {
        int byTime = Double.compare(time, other.time);
        return byTime != 0 ? byTime : Long.compare(sequence, other.sequence);
    }

    @Override
    public String toString() {
        return String.format("%s@%.1fs", type, time);
    }
}
