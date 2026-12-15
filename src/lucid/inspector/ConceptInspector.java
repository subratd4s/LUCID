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
 *
 * Beside the levels, {@link #explain} answers "what is happening to this one
 * thing right now?" for the element the concept's label points at.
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

    /**
     * A live explanation of the one element this concept's label points at:
     * what the element is, what the structure or algorithm is doing to it at
     * this moment, and why that makes it move, glow, appear or stay still.
     * Every number must be read from the running objects now, the same rule
     * as {@link #describe}. Lines may be long sentences; the box wraps them.
     * A line starting with '#' is a heading, '~' is secondary text.
     *
     * @return false if the element cannot be explained at this moment (the box then says so)
     */
    default boolean explain(List<String> lines) {
        return false;
    }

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
