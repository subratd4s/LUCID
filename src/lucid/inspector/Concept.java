package lucid.inspector;

/**
 * The data structures and algorithms that can be inspected. Every concept
 * here is implemented and running somewhere in the dream universe; a world
 * only offers the concepts it genuinely uses.
 */
public enum Concept {
    MATRIX("matrix", "2D MATRIX", "every dream"),
    PARTICLES("particles", "LINKED LIST", "every dream"),
    TREE("tree", "TREE", "The Forgotten Sky and The Silent Forest"),
    RECURSION("recursion", "RECURSION", "The Forgotten Sky and The Silent Forest"),
    BOIDS("boids", "BOIDS ALGORITHM", "The Forgotten Sky"),
    SPATIAL("spatial", "SPATIAL HASH", "The Forgotten Sky and The Silent Forest"),
    EVENTS("events", "PRIORITY QUEUE", "every dream"),
    BFS("bfs", "QUEUE + BFS", "The Silent Forest"),
    DFS("dfs", "STACK + DFS", "The Silent Forest"),
    FLOODFILL("floodfill", "FLOOD FILL", "The Silent Forest"),
    QUADTREE("quadtree", "QUADTREE", "The Cosmic Void"),
    RINGBUFFER("circularbuffer", "CIRCULAR BUFFER", "The Cosmic Void"),
    HASHMAP("hashmap", "HASH MAP", "The Cosmic Void"),
    GRAPH("graph", "DREAM GRAPH", "every dream"),
    STACK("stack", "DREAM STACK", "every dream");

    /** Word used in the "inspect" command. */
    public final String command;
    /** Text shown in the on-screen annotation. */
    public final String label;
    /** Where the concept can be seen, for the "not in this world" message. */
    public final String home;

    Concept(String command, String label, String home) {
        this.command = command;
        this.label = label;
        this.home = home;
    }

    public static Concept fromCommand(String word) {
        if (word == null) {
            return null;
        }
        String w = word.toLowerCase();
        switch (w) {
            case "list":
            case "linkedlist":
                return PARTICLES;
            case "flood":
            case "fill":
                return FLOODFILL;
            case "ring":
            case "buffer":
            case "trail":
            case "circular":
                return RINGBUFFER;
            case "queue":
                return BFS;
            case "heap":
            case "pq":
                return EVENTS;
            case "map":
            case "hash":
                return HASHMAP;
            case "history":
                return STACK;
            case "network":
                return GRAPH;
            default:
                break;
        }
        for (Concept c : values()) {
            if (c.command.equals(w) || c.name().equalsIgnoreCase(w)) {
                return c;
            }
        }
        return null;
    }
}
