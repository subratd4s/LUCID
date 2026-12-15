package lucid.world;

/**
 * Workload preset. A preset scales how many things a dream simulates (motes,
 * fireflies, celestial bodies); it never changes what the dream is.
 */
public enum Quality {
    LOW("low", 0.55),
    BALANCED("balanced", 1.0),
    HIGH("high", 1.6);

    public final String command;
    /** Multiplier applied to population targets. */
    public final double scale;

    Quality(String command, double scale) {
        this.command = command;
        this.scale = scale;
    }

    /** Scales a population target, never below {@code minimum}. */
    public int scaled(int balancedCount, int minimum) {
        return Math.max(minimum, (int) Math.round(balancedCount * scale));
    }

    public static Quality fromCommand(String word) {
        for (Quality q : values()) {
            if (q.command.equalsIgnoreCase(word) || q.name().equalsIgnoreCase(word)) {
                return q;
            }
        }
        return null;
    }
}
