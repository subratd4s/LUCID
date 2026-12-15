package lucid.events;

/**
 * What a scheduled event is. Each dream defines its own enum of kinds (the
 * sky has meteor showers, the forest has firefly emergences, the void has
 * gravity shifts), and all of them travel through the same priority queue.
 */
public interface EventKind {
    /** Word used by the "event" command. */
    String command();

    /** Short human description for the inspector. */
    String description();
}
