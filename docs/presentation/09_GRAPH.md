# 09 - Graph

## 1. Concept name

Undirected graph stored as adjacency lists, with BFS for the shortest route and DFS for a visiting order.

## 2. Academic definition

A graph is a set of vertices and a set of edges, each edge joining two vertices. In an undirected graph an edge can be followed in both directions. An adjacency-list representation stores, for every vertex, a list of its neighbours. It uses O(V + E) space, and listing the neighbours of a vertex costs O(degree).

Breadth-first search from a vertex finds, in an unweighted graph, a path with the fewest edges to every reachable vertex. Depth-first search visits every reachable vertex once, in an order that follows one branch as far as it goes before backtracking.

## 3. Why LUCID uses it

The three dreams are connected by portals. Which dream leads to which is a graph: each dream is a vertex, each portal connection is an edge. The graph answers three questions:

- Can I step from this dream to that one? (Is there an edge, and is it open?)
- What is the shortest way to a dream that is not next door? (BFS.)
- Which dreams can I reach at all from here? (DFS.)

One edge starts **locked**. It is part of the graph but cannot be travelled until an event in the void opens it.

## 4. Which dream demonstrates it

Every dream. `DreamGraphInspector` is added to the inspector list of all three dreams by `Engine.installInspectors`. Command word `graph` (alias `network`; `dream map` and `dream graph` also show it). It is in every dream's `inspect` overview and has a laboratory.

**The dream graph is small: 3 vertices and 3 edges.** A BFS on it finishes in two or three dequeues. It shows the representation (adjacency lists, a locked edge) clearly, but not the behaviour of BFS on a large graph. For that, use the forest: its navigation grid is a graph with one vertex per floor cell, and `demo bfs` runs the same algorithm over hundreds of cells. See [04_QUEUE_BFS.md](04_QUEUE_BFS.md). The inspector panel says the same.

## 5. Which visual object it controls

The portals. Each portal on screen is one entry in the current dream's adjacency list. A sealed portal is a locked edge. The graph also decides the route the `world <name>` command travels.

```
vertex 0 (sky)    -> [forest] -> [void, locked]
vertex 1 (forest) -> [sky]    -> [void]
vertex 2 (void)   -> [forest] -> [sky, locked]
```

## 6. Exact source file

- `src/lucid/universe/DreamGraph.java` (includes the nested classes `Edge` and `GraphSearch`)
- `src/lucid/universe/Universe.java` (builds the graph; `enter`, `route`, `poll`, `unlockRift`)
- Frontier and stack: `src/lucid/structures/IntQueue.java`, `src/lucid/structures/IntStack.java`
- Commands: `src/lucid/engine/CommandProcessor.java` (`world`, `portal`, `dream`), `src/lucid/engine/Engine.java` (`travelTo`, `enterPortal`)
- Inspector: `src/lucid/inspector/DreamGraphInspector.java`

## 7. Exact class and method

- `DreamGraph.addVertex(String id)`, `DreamGraph.addEdge(int a, int b, boolean locked)`
- `DreamGraph.edge(int a, int b)`, `DreamGraph.traversable(int a, int b)`, `DreamGraph.unlock(int a, int b)`
- `DreamGraph.shortestPath(int from, int to)`, which runs `DreamGraph.GraphSearch.step()` to the end
- `DreamGraph.depthFirstOrder(int from)`
- `Universe.route(String targetId)`

## 8. Java code from the implementation

`DreamGraph.Edge`, `DreamGraph.addEdge` and `DreamGraph.append`. The vertex checks at the top of `addEdge` are elided.

```java
public static final class Edge {
    public final int to;
    public boolean locked;
    public Edge next;
    // ... constructor
}

public void addEdge(int a, int b, boolean locked) {
    // ... both vertices must exist; no self-loop, no duplicate edge
    append(a, new Edge(b, locked));
    append(b, new Edge(a, locked));
    edgeCount++;
}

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
```

`DreamGraph.GraphSearch.step`, complete. This is the BFS.

```java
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
```

`DreamGraph.depthFirstOrder`, the main loop. The set-up (`seen`, `order`, `count`, the stack, `stack.push(from)`) and the copy into the result array are elided.

```java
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
```

How `Universe` builds the graph (from its constructor).

```java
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
```

## 9. Explanation of the code

**Representation.** `heads[v]` is the first `Edge` of vertex `v`'s adjacency list; each `Edge` has a `next` reference. The lists are hand-written singly linked lists. An undirected edge is stored twice, once in each end's list, and both entries carry the `locked` flag. `append` walks to the tail so that neighbours are listed in the order they were connected.

**BFS.** `GraphSearch` marks the start as visited and enqueues it. Each `step` dequeues one vertex and walks its adjacency list. A neighbour is skipped if its edge is locked or it has already been visited. Otherwise it is marked, its parent and distance are recorded, and it is enqueued. `finished()` is `found || frontier.isEmpty()`. `path()` follows `parent` back from the goal. `shortestPath` constructs a `GraphSearch` and calls `step` until it returns false; the laboratory calls the same `step` one at a time.

One detail differs from the grid BFS: here `found` is set when the goal is **discovered** (enqueued), not when it is dequeued. Both are correct for BFS, because a vertex's parent and distance are final at the moment it is first discovered.

**DFS.** `depthFirstOrder` uses an explicit `IntStack`. It pops a vertex, skips it if already seen, records it, and pushes its open, unseen neighbours in reverse so the first-listed neighbour is explored first.

**Locked edge.** `unlock(a, b)` clears the flag on both list entries. `Universe.poll` calls it when the current dream reports a rift (`DreamWorld.consumeRiftSignal`); the void's `rift` event sets that signal. `Universe.unlockRift` does the same for the `portal unlock` command. `syncGates` then copies the flag onto the gates the dreams draw.

**Travel.** `Engine.enterPortal` moves along one edge. `Engine.travelTo` (the `world` command) asks `Universe.route` for the BFS path and calls `Universe.enter` for each hop.

## 10. Time complexity

V = vertices, E = edges.

| Operation | Time |
|---|---|
| `addVertex` | O(V): it checks for a duplicate id with a linear scan |
| `indexOf(String id)` | O(V) string comparisons |
| `addEdge` | O(degree): duplicate check and a walk to the tail of both lists |
| `edge(a, b)`, `connected`, `traversable`, `degree` | O(degree of a) |
| `unlock` | O(degree) |
| `shortestPath` (BFS) | O(V + E) |
| `depthFirstOrder` (DFS) | O(V + E) |

With V = 3 and E = 3 every one of these is a handful of operations. The asymptotic figures describe the code, not a measured benefit.

## 11. Space complexity

O(V + E): two arrays of length V (`ids`, `heads`) and two `Edge` objects per undirected edge. A `GraphSearch` allocates four arrays of length V and a queue. `depthFirstOrder` allocates two arrays of length V, a stack, and a small array per visited vertex.

## 12. Important limitations

- **Three vertices.** The graph is too small to show why BFS matters. The forest grid is the large example.
- **Unweighted.** Every portal counts as one hop. There are no edge weights, so there is no Dijkstra.
- **Undirected only.** `addEdge` always adds both directions.
- **No removal.** Vertices and edges can be added, and an edge can be unlocked, but nothing can be deleted or re-locked.
- **Vertex lookup by name is a linear scan.** `indexOf` compares strings one by one. Fine for three dreams; a larger graph would want a map from id to index.
- **`GraphSearch` allocates per search.** Each `shortestPath` call creates new arrays. `DreamGraphInspector.farthest` calls `shortestPath` once per vertex to pick the laboratory's target.
- **The graph's shape is fixed in code.** `Universe` adds the three vertices and three edges in its constructor. It is not read from data and not generated from the seed.
- Before the rift opens, the BFS route from the sky to the void has 2 portals (through the forest). After it opens, the direct edge gives a route of 1 portal.

## 13. Terminal commands to show it

```
world sky
show graph
portal list
dream route void
demo graph
lab pause
lab reset
lab step
lab step
lab off
dream explore
portal enter void
portal unlock
dream route void
portal enter void
dream back
inspect off
```

- `show graph` prints `Vertices 3   edges 3   (adjacency lists)` and one line per vertex with its neighbours: `●` here, `○` visited, `·` unknown, a neighbour in parentheses is sealed.
- `portal list` lists this dream's portals, for example `portals: moon gate -> forest   rift -> void (sealed)` in the sky (the names come from each dream's `Gate` objects).
- `dream route void` replies `BFS route: sky -> forest -> void  (2 portals)` and the panel shows it under `Last route`.
- `demo graph` steps a BFS from the current dream to the dream that is the most portals away. After `lab reset`, each `lab step` is one dequeue. The panel shows `Expanded`, `Queue` and `Route`; the status line shows the queue, for example `queue [forest]`.
- `dream explore` replies `DFS order from here: sky -> forest -> void`.
- The first `portal enter void` is refused: `the way to The Cosmic Void is sealed`. `portal unlock` replies `the sealed connection between sky and void has been opened`. Now `dream route void` gives 1 portal and `portal enter void` works.
- In normal running the edge opens by itself when the void's recurring `rift` event has run. In the void, `event rift` schedules one immediately.

`world void` from the sky travels the whole BFS route in one command and replies with `(route of 2 portals, by BFS)` while the direct edge is sealed.

## 14. A short classroom explanation

"The three dreams form a graph. Each dream is a vertex and each portal is an edge. I store it as adjacency lists: for every dream, a linked list of the dreams it connects to. This panel is that structure printed out. One edge, sky to void, exists but is locked, shown in parentheses. When I ask for the route to the void, a breadth-first search walks these lists, skips the locked edge, and finds sky, forest, void: two portals. This graph has only three vertices, so the search is over in two steps. To see BFS do real work, I go to the forest, where the floor is a graph with a vertex for every cell."

## 15. Likely viva questions and answers

1. **Why adjacency lists and not an adjacency matrix?**
   Lists use O(V + E) space and list a vertex's neighbours in O(degree), which is what BFS and DFS need. A matrix uses O(V²) and answers "is there an edge?" in O(1). For three vertices either would do. Lists were chosen because they scale to sparse graphs and show the linked structure.

2. **How is an undirected edge stored?**
   As two `Edge` objects, one in each endpoint's list. `addEdge` appends both. `unlock` has to clear the flag on both.

3. **What is a locked edge, in graph terms?**
   An edge with a boolean attribute. It is present in the adjacency lists, so the inspector shows it, but BFS and DFS skip it (`if (e.locked ...) continue`) and `Universe.enter` refuses it. Unlocking changes the attribute, not the structure.

4. **Why does BFS give the route with the fewest portals?**
   It expands vertices in order of distance from the start, because the frontier is a FIFO queue. The first time a vertex is discovered, it is discovered from a vertex one step nearer, so its recorded distance is minimal.

5. **Is a three-vertex graph a real demonstration of BFS?**
   Not of its performance. It demonstrates the representation and the locked edge. The test `graphBfsBruteForce` checks the same code against brute force on a larger graph, and the forest's `GridBfs` shows BFS over a grid of cells live.

6. **Where is DFS used on this graph?**
   `depthFirstOrder`, reached by the `dream explore` command and checked by the test `graphDepthFirst`. It lists every reachable dream once. Travel uses BFS, not DFS, because DFS does not give shortest routes.

7. **What is the cost of `addEdge`?**
   O(degree), not O(1). It checks for a duplicate with `edge(a, b)` and `append` walks to the tail of each list. Keeping a tail reference per vertex would make the append O(1). At this size it does not matter.

8. **Is the graph class hand-written?**
   Yes. `DreamGraph`, its `Edge` lists and `GraphSearch` use only arrays and the project's own `IntQueue` and `IntStack`. `java.util.Arrays.fill` is used once to initialise the parent array.
