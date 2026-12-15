package lucid.inspector;

import java.util.List;

/**
 * One inspector explains one concept by reading the live engine objects.
 * Nothing an inspector shows is hard-coded: positions, counts and values are
 * all read from the running simulation at the moment of drawing.
 *
 * The three levels of inspection map onto this interface:
 *   1. annotation   {@link #annotate} with focused = false: an arrow and a name
 *   2. detail       {@link #annotate} with focused = true, plus {@link #describe}
 *   3. laboratory   {@link #lab}: the algorithm run one operation at a time
 */
public interface ConceptInspector {
    Concept concept();

    /**
     * Registers this concept's arrow label and, when {@code focused}, draws
     * its detailed highlights (links, grids, vectors) over the scene.
     */
    void annotate(Overlay overlay, boolean focused);

    /**
     * Appends the text of the side panel: real contents and statistics of the
     * structure. A line starting with '#' is a heading, '~' is secondary text.
     */
    void describe(List<String> lines);

    /** Moves to the next inspectable item, if the concept has one. Returns a status message or null. */
    default String next() {
        return null;
    }

    /** Whether "inspect all" shows this concept; secondary concepts stay out of the overview. */
    default boolean overview() {
        return true;
    }

    /** The step-by-step version of this concept's algorithm, or null if it has none. */
    default Lab lab() {
        return null;
    }

    /** Told when the laboratory is switched on or off, so drawing can follow the lab's state. */
    default void labMode(boolean on) {
    }
}
