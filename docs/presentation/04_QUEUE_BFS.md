# 04 - Queue and Breadth-First Search

## 1. Concept name

Queue (FIFO) and breadth-first search (BFS) on a grid.

## 2. Academic definition

A queue is a first-in, first-out collection: `enqueue` adds at the back, `dequeue` removes from the front.

Breadth-first search explores a graph from a start vertex in order of distance. It keeps the discovered but not yet expanded vertices (the frontier) in a queue. Because vertices leave the queue in the order they were found, every vertex at distance d is expanded before any vertex at distance d + 1. In an unweighted graph the first path found to a vertex is therefore a shortest path.

## 3. Why LUCID uses it

Creatures in the forest walk to things they notice: a mushroom ring, a pond, a gate. They need a route around trees, rocks and water, and the route should be the shortest. The forest floor is an unweighted grid graph, which is exactly the case where BFS gives shortest paths.

The same queue class is also the frontier of flood fill ([06_FLOOD_FILL.md](06_FLOOD_FILL.md)) and of the BFS over the dream graph ([09_GRAPH.md](09_GRAPH.md)).

## 4. Which dream demonstrates it

The Silent Forest. Command word `bfs` (alias `queue`). It is in the forest's `inspect` overview and has a laboratory.

The dream graph has only three vertices, so its BFS finishes in two or three steps. The forest grid is where BFS is shown at scale: the navigation grid has one vertex per floor cell.

## 5. Which visual object it controls

The path each creature walks when it is seeking something. With the inspector on, the explored cells are shaded, the cells still in the queue are shaded in a second colour, and the shortest path is drawn with `•` from `S` (start) to `G` (goal).

## 6. Exact source file

- `src/lucid/structures/IntQueue.java`
- `src/lucid/algorithms/GridBfs.java`
- Callers: `src/lucid/world/forest/SilentForest.java` (`route`, `buildLattice`, `nextWaypoint`), `src/lucid/world/forest/Creature.java` (field `bfs`)
- Inspector: `src/lucid/inspector/forest/BfsInspector.java`

## 7. Exact class and method

- `IntQueue.enqueue(int value)`, `IntQueue.dequeue()`
- `GridBfs.start(int startCell, int goalCell)`, `GridBfs.step()`, `GridBfs.run()`, `GridBfs.path(int[] out)`
- `SilentForest.route(Creature c, GridBfs bfs, int goal)` (private)

## 8. Java code from the implementation

`IntQueue.enqueue` and `IntQueue.dequeue`, complete.

```java
public void enqueue(int value) {
    if (size == items.length) {
        grow();
    }
    items[(head + size) % items.length] = value;
    size++;
    enqueued++;
}

/** Removes and returns the oldest value. */
public int dequeue() {
    if (size == 0) {
        throw new IllegalStateException("queue is empty");
    }
    int value = items[head];
    head = (head + 1) % items.length;
    size--;
    return value;
}
```

`GridBfs.step`. The first guard (`if (finished) return false;`) is elided.

```java
public boolean step() {
    // ...
    if (frontier.isEmpty()) {
        finished = true; // everything reachable has been seen and the goal was not among it
        return false;
    }
    int cell = frontier.dequeue();
    current = cell;
    expanded++;
    if (cell == goal) {
        found = true;
        finished = true;
        return true;
    }
    for (int dir = 0; dir < NavGrid.DIRECTIONS; dir++) {
        int next = grid.neighbour(cell, dir);
        if (next >= 0 && mark[next] != epoch) {
            visit(next, cell, distance[cell] + 1);
        }
    }
    if (frontier.isEmpty()) {
        finished = true;
    }
    return true;
}
```

`GridBfs.visit` and `GridBfs.path`, complete.

```java
private void visit(int cell, int from, int dist) {
    mark[cell] = epoch;
    parent[cell] = from;
    distance[cell] = dist;
    visitedCount++;
    frontier.enqueue(cell);
}

public int path(int[] out) {
    if (!found) {
        return 0;
    }
    int n = 0;
    for (int cell = goal; cell != -1 && n < out.length; cell = parent[cell]) {
        out[n++] = cell;
    }
    for (int i = 0, j = n - 1; i < j; i++, j--) {
        int t = out[i];
        out[i] = out[j];
        out[j] = t;
    }
    return n;
}
```

## 9. Explanation of the code

**The queue.** `IntQueue` is a circular array. `head` is the index of the oldest value and `size` is the number stored. `enqueue` writes at `(head + size) % length`. `dequeue` reads at `head` and advances it with wrap-around. Nothing is shifted. When the array is full, `grow` copies the values into an array twice as large, in queue order.

**One BFS step.** `step` takes the oldest cell from the queue. If it is the goal, the search is finished. Otherwise it asks `NavGrid.neighbour` for each of the four directions and calls `visit` for every neighbour not yet marked.

**Marking on discovery.** `visit` marks the cell, records its parent and distance, and enqueues it. A cell is marked when it is discovered, not when it is expanded, so it can never enter the queue twice.

**The epoch trick.** `mark[cell] == epoch` means "visited in the current search". `start` increments `epoch`, which clears every mark in O(1) instead of refilling the array.

**The path.** `path` follows `parent` from the goal back to the start and then reverses the result in place.

**How the dream uses it.** `SilentForest.route` calls `bfs.start(c.cell, goal)`, `bfs.run()` and `bfs.path(c.path)`. `run` is a loop over `step`. The laboratory calls the same `step` one at a time on its own `GridBfs` instance.

## 10. Time complexity

V = walkable cells, E = edges between them (at most 4 per cell).

| Operation | Time |
|---|---|
| `IntQueue.enqueue` | O(1) amortised; O(n) on the rare call that grows the array |
| `IntQueue.dequeue`, `peek`, `get(i)` | O(1) |
| `GridBfs.start` | O(1) (the epoch trick) |
| `GridBfs.step` | O(1): one dequeue and four neighbour checks |
| `GridBfs.run` | O(V + E) = O(cells): each cell enters the queue at most once |
| `GridBfs.path` | O(path length) |
| `GridBfs.onPath(cell)` | O(path length); used by drawing code only |

## 11. Space complexity

O(cells) per `GridBfs` instance: three `int` arrays (`mark`, `parent`, `distance`) sized to the whole grid, plus the queue. Each creature owns one `GridBfs` and one `path` array of the same size; the forest keeps one more (`hopBfs`); the inspector keeps one for the laboratory.

## 12. Important limitations

- **Unweighted only.** Every step costs 1. BFS would not give shortest paths if cells had different costs; that needs Dijkstra's algorithm, which LUCID does not implement.
- **Shortest in grid steps, not in distance on screen.** A terminal row is about twice as tall as a column is wide, but a step up counts the same as a step sideways.
- **No heuristic.** BFS spreads in every direction until the goal leaves the queue. It usually visits a large part of the floor for one path. A* is not implemented.
- **Four neighbours.** There are no diagonal moves.
- **The path is one of possibly several shortest paths.** Which one depends on the fixed neighbour order: up, right, down, left.
- **Memory is per instance.** Every `GridBfs` allocates arrays for the whole grid, even for a short search.
- **The laboratory search is not the creature's own search.** It runs from the followed creature's cell to whichever gate approach cell is farther away by column, so that the demonstration is long. The creature's real most recent search is what `show bfs` shows when the laboratory is off.

## 13. Terminal commands to show it

```
world forest
show bfs
next
demo bfs
lab pause
lab step
lab step 50
lab speed 200
lab run
lab reset
lab off
inspect off
```

- `show bfs` shows the followed creature's most recent real search. If it has not searched yet, the label says so; type `next` to follow another creature (`creature next` and `creature 2` also select one).
- `demo bfs` starts a fresh search in the laboratory and lets it run at 30 operations per second. The frontier spreads outward in rings.
- `lab pause` then `lab step` (or a bare Enter) performs exactly one dequeue. The status line reads `bfs: dequeued [row][col], queue holds n, visited m`.
- When the goal is dequeued the status reads `bfs: goal dequeued - shortest path k steps, m cells visited` and the path is drawn.

The panel shows `Start`, `Goal`, `Visited`, `Dequeued`, `In the queue` and `Shortest path`, plus the first three cells at the front of the queue.

For reference, one headless run on the development machine (`java -jar lucid.jar --world forest --headless --frames 600 --size 120x30`) reported `BFS searches 24` and `last visited 1009 cells` after 600 steps.

## 14. A short classroom explanation

"This creature wants to reach that gate. The forest floor is a grid, and each free cell is a vertex. BFS puts the start cell in a queue, then repeatedly takes the oldest cell out and puts its unvisited neighbours in. Because a queue is first-in first-out, the search spreads in rings: everything one step away, then two, then three. So the first time the goal comes out of the queue, the chain of parents behind it is a shortest path. The pale area is what has been visited; the bright edge is what is in the queue right now."

## 15. Likely viva questions and answers

1. **Why does BFS find a shortest path?**
   The queue releases cells in order of discovery, and cells are discovered in order of distance from the start. When the goal is reached, no shorter route can exist, because every cell at a smaller distance has already been expanded. This holds only because every edge has the same cost.

2. **Why a queue and not a stack?**
   A stack would expand the newest cell first and dive along one direction. That is depth-first search. It still reaches the goal if one exists, but its path is not shortest. See [05_STACK_DFS.md](05_STACK_DFS.md).

3. **How is your queue implemented?**
   A circular `int` array with a `head` index and a `size`. `enqueue` and `dequeue` are O(1) with modulo arithmetic. The array doubles when full. It is hand-written; `java.util` is not used.

4. **Why mark a cell when it is enqueued, not when it is dequeued?**
   Otherwise the same cell could be enqueued by several neighbours before it is expanded. Marking on discovery guarantees each cell enters the queue at most once, which is what gives O(V + E).

5. **How do you clear the visited marks between searches?**
   `start` increments an epoch counter. A cell counts as visited only if `mark[cell] == epoch`. No array is refilled.

6. **Where is the graph stored?**
   Nowhere as edges. `NavGrid.neighbour(cell, dir)` computes the neighbour in a direction and returns -1 if it is outside, blocked or behind a closed edge. The grid matrices are the graph.

7. **Is this the best pathfinding algorithm?**
   No. It is the simplest one that is correct for an unweighted grid. A* with a distance heuristic would visit fewer cells. Dijkstra would be needed for weighted terrain. Neither is implemented.

8. **How do you know the result is right?**
   The tests `bfsHandMade`, `bfsUnreachable`, `bfsStepping` and `bfsRealGrid` in `tests/lucid/tests/ForestTests.java` check hand-made grids, an unreachable goal, single stepping, and agreement with brute-force distances on the generated forest.
