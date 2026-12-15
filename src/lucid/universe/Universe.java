package lucid.universe;

import lucid.structures.IntStack;
import lucid.world.DreamWorld;
import lucid.world.Gate;
import lucid.world.Quality;
import lucid.world.Worlds;

/**
 * The connected dream universe.
 *
 *   graph    which dreams connect to which (adjacency lists)
 *   history  the way back: a stack of the dreams left behind
 *   worlds   each dream, built the first time it is entered and then kept
 *
 * Only the current dream is simulated. A dream that has been left is simply
 * not updated: it stays exactly as it was, and resumes when the dreamer
 * returns (world-state preservation costs nothing but memory).
 */
public final class Universe {
    public final long seed;
    public final int width;
    public final int height;
    public final Quality quality;

    public final DreamGraph graph = new DreamGraph();
    /** Vertex indices of the dreams left behind, most recent on top. */
    public final IntStack history = new IntStack(8);

    private final DreamWorld[] worlds;
    private final boolean[] discovered;
    private int current;
    private long travels;
    private String lastUnlock;

    /** Result of the most recent "dream route" query, for the graph inspector. */
    private int[] lastRoute;
    private int lastRouteTarget = -1;

    public Universe(long seed, int width, int height, Quality quality, String startId) {
        this.seed = seed;
        this.width = width;
        this.height = height;
        this.quality = quality;
        for (String id : Worlds.ALL) {
            graph.addVertex(id);
        }
        int sky = graph.indexOf(Worlds.SKY);
        int forest = graph.indexOf(Worlds.FOREST);
        int cosmos = graph.indexOf(Worlds.VOID);
        graph.addEdge(sky, forest, false);
        graph.addEdge(forest, cosmos, false);
        // A third connection exists but is sealed until a rift opens in the void.
        graph.addEdge(sky, cosmos, true);

        worlds = new DreamWorld[graph.vertexCount()];
        discovered = new boolean[graph.vertexCount()];
        current = Math.max(0, graph.indexOf(startId));
        world(current);
    }

    /** The dream at a vertex, built on first use. */
    private DreamWorld world(int v) {
        if (worlds[v] == null) {
            worlds[v] = Worlds.create(graph.id(v), seed, width, height, quality);
            syncGates(v);
        }
        discovered[v] = true;
        return worlds[v];
    }

    /** Copies each edge's locked flag onto the matching gate of a built dream. */
    private void syncGates(int v) {
        if (worlds[v] == null) {
            return;
        }
        for (Gate gate : worlds[v].gates()) {
            int target = graph.indexOf(gate.target);
            DreamGraph.Edge e = target < 0 ? null : graph.edge(v, target);
            gate.locked = e == null || e.locked;
        }
    }

    public DreamWorld current() {
        return worlds[current];
    }

    public int currentIndex() {
        return current;
    }

    public String currentId() {
        return graph.id(current);
    }

    public boolean discovered(int v) {
        return discovered[v];
    }

    public boolean built(int v) {
        return worlds[v] != null;
    }

    /** The dream at a vertex if it has been built, else null (never builds). */
    public DreamWorld peekWorld(int v) {
        return worlds[v];
    }

    public long travels() {
        return travels;
    }

    /**
     * Steps through the portal to a directly connected dream: the dream being
     * left is pushed on the history stack and stops being simulated.
     *
     * @return null on success, otherwise the reason it is not possible
     */
    public String enter(String targetId) {
        int target = graph.indexOf(targetId);
        if (target < 0) {
            return "there is no dream called '" + targetId + "'";
        }
        if (target == current) {
            return "you are already in " + Worlds.title(targetId);
        }
        DreamGraph.Edge e = graph.edge(current, target);
        if (e == null) {
            return "no portal here leads to " + Worlds.title(targetId);
        }
        if (e.locked) {
            return "the way to " + Worlds.title(targetId) + " is sealed";
        }
        history.push(current);
        current = target;
        world(current);
        travels++;
        return null;
    }

    /**
     * Returns to the dream on top of the history stack (pop). That dream
     * resumes from the exact state it was left in.
     *
     * @return null on success, otherwise the reason it is not possible
     */
    public String back() {
        if (history.isEmpty()) {
            return "the history stack is empty - this is where the dreaming began";
        }
        current = history.pop();
        travels++;
        return null;
    }

    /** Fewest-portal route from the current dream, by BFS over open edges; null if unreachable. */
    public int[] route(String targetId) {
        int target = graph.indexOf(targetId);
        if (target < 0) {
            return null;
        }
        lastRoute = graph.shortestPath(current, target);
        lastRouteTarget = target;
        return lastRoute;
    }

    public int[] lastRoute() {
        return lastRoute;
    }

    public int lastRouteTarget() {
        return lastRouteTarget;
    }

    /**
     * Call once per simulation step. If an event in the current dream has
     * torn open a rift, the sealed edge of the graph is unlocked for good.
     *
     * @return a message if a connection opened, else null
     */
    public String poll() {
        if (!worlds[current].consumeRiftSignal()) {
            return null;
        }
        int sky = graph.indexOf(Worlds.SKY);
        int cosmos = graph.indexOf(Worlds.VOID);
        if (!graph.unlock(sky, cosmos)) {
            return null;
        }
        for (int v = 0; v < worlds.length; v++) {
            syncGates(v);
        }
        lastUnlock = "a rift has opened: " + Worlds.title(Worlds.SKY) + " <-> " + Worlds.title(Worlds.VOID);
        return lastUnlock;
    }

    /** Opens the sealed connection directly (the "portal unlock" command and tests). */
    public boolean unlockRift() {
        boolean opened = graph.unlock(graph.indexOf(Worlds.SKY), graph.indexOf(Worlds.VOID));
        for (int v = 0; v < worlds.length; v++) {
            syncGates(v);
        }
        return opened;
    }

    public String lastUnlock() {
        return lastUnlock;
    }

    /** The gate of the current dream that leads to {@code targetId}, or null. */
    public Gate gateTo(String targetId) {
        for (Gate g : current().gates()) {
            if (g.target.equals(targetId)) {
                return g;
            }
        }
        return null;
    }
}
