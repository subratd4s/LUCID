package lucid.universe;

import lucid.structures.IntQueue;
import lucid.structures.IntStack;

/**
 * The dream network: an undirected graph stored as adjacency lists, written
 * by hand. Each dream is a vertex; each portal connection is an edge. An edge
 * can be locked - it is part of the graph, but cannot be travelled until a
 * portal event opens it.
 *
 *   vertex 0 (sky)    -> [forest] -> [void, locked]
 *   vertex 1 (forest) -> [sky] -> [void]
 *   vertex 2 (void)   -> [forest] -> [sky, locked]
 *
 * Space is O(V + E). Listing a vertex's neighbours costs O(degree).
 */
public final class DreamGraph {

    /** One entry in a vertex's adjacency list. */
    public static final class Edge {
        public final int to;
        public boolean locked;
        public Edge next;

        Edge(int to, boolean locked) {
            this.to = to;
            this.locked = locked;
        }
    }

    private String[] ids = new String[4];
    private Edge[] heads = new Edge[4];
    private int vertexCount;
    private int edgeCount;

    /** Adds a vertex and returns its index. */
    public int addVertex(String id) {
        if (indexOf(id) >= 0) {
            throw new IllegalArgumentException("duplicate vertex: " + id);
        }
        if (vertexCount == ids.length) {
            String[] moreIds = new String[vertexCount * 2];
            Edge[] moreHeads = new Edge[vertexCount * 2];
            System.arraycopy(ids, 0, moreIds, 0, vertexCount);
            System.arraycopy(heads, 0, moreHeads, 0, vertexCount);
            ids = moreIds;
            heads = moreHeads;
        }
        ids[vertexCount] = id;
        return vertexCount++;
    }

    /** Adds an undirected edge: one list entry at each end. */
    public void addEdge(int a, int b, boolean locked) {
        checkVertex(a);
        checkVertex(b);
        if (a == b || edge(a, b) != null) {
            throw new IllegalArgumentException("edge already present or a self-loop");
        }
        append(a, new Edge(b, locked));
        append(b, new Edge(a, locked));
        edgeCount++;
    }

    /** Appends at the tail so neighbours are listed in the order they were connected. */
    private void append(int v, Edge e) {
        if (heads[v] == null) {
            heads[v] = e;
            return;
        }
        Edge last = heads[v];
        while (last.next != null) {
            last = last.next;
        }
        last.next = e;
    }

    private void checkVertex(int v) {
        if (v < 0 || v >= vertexCount) {
            throw new IndexOutOfBoundsException("no vertex " + v);
        }
    }

    public int vertexCount() {
        return vertexCount;
    }

    public int edgeCount() {
        return edgeCount;
    }

    public String id(int v) {
        checkVertex(v);
        return ids[v];
    }

    /** Index of the vertex with this id, or -1. */
    public int indexOf(String id) {
        for (int i = 0; i < vertexCount; i++) {
            if (ids[i].equals(id)) {
                return i;
            }
        }
        return -1;
    }

    /** First entry of a vertex's adjacency list; follow {@code next} to walk it. */
    public Edge edges(int v) {
        checkVertex(v);
        return heads[v];
    }

    /** The list entry a -> b, or null if the two are not connected. */
    public Edge edge(int a, int b) {
        for (Edge e = heads[a]; e != null; e = e.next) {
            if (e.to == b) {
                return e;
            }
        }
        return null;
    }

    public boolean connected(int a, int b) {
        return edge(a, b) != null;
    }

    public boolean traversable(int a, int b) {
        Edge e = edge(a, b);
        return e != null && !e.locked;
    }

    /**
     * Opens a locked edge in both directions.
     *
     * @return true if the edge existed and was locked
     */
    public boolean unlock(int a, int b) {
        Edge ab = edge(a, b);
        Edge ba = edge(b, a);
        if (ab == null || ba == null || !ab.locked) {
            return false;
        }
        ab.locked = false;
        ba.locked = false;
        return true;
    }

    public int degree(int v) {
        int d = 0;
        for (Edge e = heads[v]; e != null; e = e.next) {
            d++;
        }
        return d;
    }

    /**
     * Breadth-first search over open edges. Because BFS explores in rings of
     * equal distance, the first time it reaches {@code to} it has found a
     * route with the fewest portals.
     *
     * @return the vertices from {@code from} to {@code to} inclusive, or null if unreachable
     */
    public int[] shortestPath(int from, int to) {
        GraphSearch search = new GraphSearch(this, from, to);
        while (search.step()) {
            // run to completion
        }
        return search.path();
    }

    /**
     * Depth-first exploration over open edges, using an explicit stack.
     *
     * @return every reachable vertex, in the order DFS first visits it
     */
    public int[] depthFirstOrder(int from) {
        checkVertex(from);
        boolean[] seen = new boolean[vertexCount];
        int[] order = new int[vertexCount];
        int count = 0;
        IntStack stack = new IntStack(vertexCount);
        stack.push(from);
        while (!stack.isEmpty()) {
            int v = stack.pop();
            if (seen[v]) {
                continue;
            }
            seen[v] = true;
            order[count++] = v;
            // Push neighbours in reverse so the first-listed neighbour is explored first.
            int[] around = new int[degree(v)];
            int n = 0;
            for (Edge e = heads[v]; e != null; e = e.next) {
                if (!e.locked && !seen[e.to]) {
                    around[n++] = e.to;
                }
            }
            for (int i = n - 1; i >= 0; i--) {
                stack.push(around[i]);
            }
        }
        int[] result = new int[count];
        System.arraycopy(order, 0, result, 0, count);
        return result;
    }

    /**
     * A breadth-first search that can be advanced one dequeue at a time, so
     * the inspector can show its queue. {@link #shortestPath} runs the very
     * same object to completion.
     */
    public static final class GraphSearch {
        private final DreamGraph graph;
        public final int from;
        public final int to;
        public final IntQueue frontier;
        public final boolean[] visited;
        public final int[] parent;
        public final int[] distance;
        /** Vertices in the order they were taken off the queue. */
        public final int[] expanded;
        public int expandedCount;
        private boolean found;
        private long operations;

        public GraphSearch(DreamGraph graph, int from, int to) {
            graph.checkVertex(from);
            graph.checkVertex(to);
            this.graph = graph;
            this.from = from;
            this.to = to;
            int n = graph.vertexCount;
            frontier = new IntQueue(n);
            visited = new boolean[n];
            parent = new int[n];
            distance = new int[n];
            expanded = new int[n];
            java.util.Arrays.fill(parent, -1);
            visited[from] = true;
            frontier.enqueue(from);
            found = from == to;
        }

        /** Takes one vertex off the queue and enqueues its unvisited open neighbours. */
        public boolean step() {
            if (finished()) {
                return false;
            }
            int v = frontier.dequeue();
            expanded[expandedCount++] = v;
            operations++;
            for (Edge e = graph.heads[v]; e != null; e = e.next) {
                operations++;
                if (e.locked || visited[e.to]) {
                    continue;
                }
                visited[e.to] = true;
                parent[e.to] = v;
                distance[e.to] = distance[v] + 1;
                frontier.enqueue(e.to);
                if (e.to == to) {
                    found = true;
                }
            }
            return true;
        }

        public boolean finished() {
            return found || frontier.isEmpty();
        }

        public boolean found() {
            return found;
        }

        public long operations() {
            return operations;
        }

        /** Walks the parent links back from the goal. Null until (unless) the goal is found. */
        public int[] path() {
            if (!found) {
                return null;
            }
            int length = distance[to] + 1;
            int[] path = new int[length];
            int v = to;
            for (int i = length - 1; i >= 0; i--) {
                path[i] = v;
                v = parent[v];
            }
            return path;
        }
    }
}
