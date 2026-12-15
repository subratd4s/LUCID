# 05 - Stack and Depth-First Search

## 1. Concept name

Stack (LIFO), depth-first search (DFS), and the dream history stack.

## 2. Academic definition

A stack is a last-in, first-out collection: `push` adds on top, `pop` removes the top, `peek` reads it.

Depth-first search explores a graph by going as far as possible along one path before backtracking. It can be written recursively (using the call stack) or iteratively with an explicit stack. It visits every vertex reachable from the start exactly once.

**DFS is not a shortest-path method.** The route it takes to a vertex depends on the order in which neighbours are tried and is usually much longer than the shortest route.

## 3. Why LUCID uses it

One hand-written stack class, `IntStack`, does three jobs:

1. **Labelling regions.** When the forest is generated, `GridDfs` is run from every unlabelled walkable cell. Everything one run reaches gets the same region id. The largest region is where the creatures live, so every destination picked from it is reachable.
2. **Exploring.** A creature in the `EXPLORE` state follows a DFS over a coarse lattice of waypoints. It goes forward to an unvisited waypoint when it can and walks back along its own stack at a dead end. This makes it cover the forest instead of wandering at random.
3. **The way back between dreams.** `Universe.history` is a stack of the dreams left behind. Entering a portal pushes the current dream. `dream back` pops.

`DreamGraph.depthFirstOrder` also uses `IntStack` to list the reachable dreams in DFS order (`dream explore`).

## 4. Which dream demonstrates it

| What | Dream | Command | Concept label | In overview | Laboratory |
|---|---|---|---|---|---|
| Grid DFS | The Silent Forest | `show dfs`, `demo dfs` | `STACK + DFS` | yes | yes |
| Dream history stack | every dream | `show stack` (aliases `show history`, `dream history`, `dream stack`) | `DREAM STACK` | no (ask by name) | no |

Note the two command words. `dfs` is the grid search. `stack` is the dream history.

## 5. Which visual object it controls

- The route of an exploring creature: the waypoints it has visited (rings), the stack of waypoints leading back to its start (highlighted, joined by dotted links, `◆` on top).
- Which parts of the forest floor count as one walkable region (`NavGrid.region`).
- Which dream you return to when you type `dream back`.

## 6. Exact source file

- `src/lucid/structures/IntStack.java`
- `src/lucid/algorithms/GridDfs.java`
- `src/lucid/universe/Universe.java` (fields `history`; methods `enter`, `back`)
- Callers: `src/lucid/world/forest/SilentForest.java` (`labelRegions`, `nextWaypoint`), `src/lucid/universe/DreamGraph.java` (`depthFirstOrder`)
- Inspectors: `src/lucid/inspector/forest/DfsInspector.java`, `src/lucid/inspector/DreamStackInspector.java`

## 7. Exact class and method

- `IntStack.push(int value)`, `IntStack.pop()`, `IntStack.peek()`
- `GridDfs.start(int cell)`, `GridDfs.restart(int cell)`, `GridDfs.step()`, `GridDfs.run()`
- `Universe.enter(String targetId)`, `Universe.back()`

## 8. Java code from the implementation

`IntStack.push` and `IntStack.pop`, complete.

```java
public void push(int value) {
    if (size == items.length) {
        int[] bigger = new int[items.length * 2];
        System.arraycopy(items, 0, bigger, 0, size);
        items = bigger;
    }
    items[size++] = value;
    pushes++;
    deepest = Math.max(deepest, size);
}

public int pop() {
    if (size == 0) {
        throw new IllegalStateException("stack is empty");
    }
    return items[--size];
}
```

`GridDfs.step`, complete.

```java
public int step() {
    if (stack.isEmpty()) {
        return DONE;
    }
    int top = stack.peek();
    while (nextDir[top] < NavGrid.DIRECTIONS) {
        int dir = nextDir[top]++;
        edgeChecks++;
        int next = grid.neighbour(top, dir);
        if (next >= 0 && !visited[next]) {
            visit(next);
            advances++;
            return ADVANCE;
        }
    }
    stack.pop(); // dead end: every neighbour is visited or blocked
    backtracks++;
    return BACKTRACK;
}
```

`Universe.enter` and `Universe.back`. The first three checks of `enter` (unknown dream, already there, no edge) are elided.

```java
public String enter(String targetId) {
    int target = graph.indexOf(targetId);
    // ...
    DreamGraph.Edge e = graph.edge(current, target);
    // ...
    if (e.locked) {
        return "the way to " + Worlds.title(targetId) + " is sealed";
    }
    history.push(current);
    current = target;
    world(current);
    travels++;
    return null;
}

public String back() {
    if (history.isEmpty()) {
        return "the history stack is empty - this is where the dreaming began";
    }
    current = history.pop();
    travels++;
    return null;
}
```

## 9. Explanation of the code

**The stack.** `IntStack` is an `int` array and a `size`. `push` writes at `items[size]` and increments; `pop` decrements and reads. The array doubles when full. `deepest` remembers the largest size ever reached, for the inspector.

**One DFS step.** The stack always holds the trail from the start to the cell being explored. `step` looks at the cell on top. `nextDir[top]` remembers which of its four directions has been tried, so no edge is examined twice. If an unvisited neighbour is found, `visit` marks it and pushes it: the search advances. If all four directions are used up, the cell is popped: the search backtracks. Each call does exactly one push or one pop.

**Region labelling.** `SilentForest.labelRegions` scans the grid. For each walkable cell that is still unvisited it calls `dfs.start` (first time) or `dfs.restart` (later, keeping earlier marks), then `dfs.run()`. The cells visited by that run get the next region id.

**Exploring.** Each creature owns `dfs = new GridDfs(lattice)`, where `lattice` is a small `NavGrid` of waypoints. `SilentForest.nextWaypoint` calls `dfs.step()` once and sends the creature to the waypoint now on top of the stack. The actual walk between two waypoints is planned by BFS (`route(c, hopBfs, goal)`).

**Dream history.** `Universe.enter` pushes the index of the dream being left and switches to the target. `Universe.back` pops. A dream on the stack is not simulated; it keeps its state and resumes when it is popped. The `world <name>` command travels along a BFS route and calls `enter` for every hop, so each dream passed through is pushed.

## 10. Time complexity

V = cells (or waypoints, or dreams), E = edges.

| Operation | Time |
|---|---|
| `IntStack.push` | O(1) amortised; O(n) on the call that grows the array |
| `IntStack.pop`, `peek`, `get(i)` | O(1) |
| `GridDfs.step` | O(1) amortised: at most four neighbour checks per cell over the whole traversal |
| `GridDfs.run` | O(V + E): each cell is pushed once and popped once; each edge is examined once |
| `GridDfs.start` | O(V): it refills the `visited`, `nextDir` and `order` arrays |
| `SilentForest.labelRegions` | O(rows x cols) in total |
| `Universe.enter` | O(degree) for the edge lookup, plus building the dream the first time it is entered |
| `Universe.back` | O(1) |

## 11. Space complexity

`GridDfs`: O(V) for `visited`, `nextDir`, `order`, `visitedCells` and the stack. In the worst case the stack holds every cell (a long corridor). `Universe.history`: one `int` per dream left behind.

## 12. Important limitations

- **DFS does not give shortest paths.** Its trail wanders. In LUCID it is used for coverage (visit everything once) and connectivity (which cells belong together). Paths come from BFS.
- **The order is arbitrary but fixed.** Neighbours are tried up, right, down, left. A different order gives a different trail.
- **The stack can get deep.** On an open floor the trail can be hundreds of cells long before the first backtrack. An explicit `IntStack` handles that; a recursive version would risk a stack overflow on a large grid.
- **`GridDfs.start` is O(V)**, unlike `GridBfs.start`, which uses an epoch counter.
- **The laboratory and the creature search different graphs.** The creature's DFS runs on the waypoint lattice. `demo dfs` runs a fresh `GridDfs` on the full navigation grid from the creature's cell, so that the pushes and pops are visible cell by cell.
- **The history stack has no limit and no "forward".** Every `portal enter` or `world` hop pushes. Travelling back and forth through portals without `dream back` makes it grow. `seed`, `regenerate`, `reset` and `demo` rebuild the universe and clear it.
- **`back` does not consult the graph.** It returns to the popped dream whatever the state of the edges.

## 13. Terminal commands to show it

Grid DFS:

```
world forest
show dfs
next
demo dfs
lab pause
lab step
lab step 200
lab run
lab off
inspect off
```

- `show dfs` shows the followed creature's exploration of the waypoint lattice: `○` visited waypoints, `·` unvisited ones, the stack highlighted with `◆` on top. The panel lists `Visited`, `Stack depth`, `Advances`, `Backtracks` and the top three stack entries.
- `demo dfs` runs DFS over the whole floor. The status line reads `dfs: pushed [row][col], stack depth n, visited m` or `dfs: dead end, popped back to [row][col], ...`. The panel shows `Pushes`, `Pops` and `Edges examined`.
- When it finishes: `dfs: stack empty - visited all n connected cells, each once`.

Dream history stack:

```
world sky
show stack
portal enter forest
show stack
portal enter void
show stack
dream back
show stack
dream back
dream back
```

`portal enter forest` replies `entering The Silent Forest  -  pushed The Forgotten Sky (history stack: 1)`. The panel draws the stack as a box with `← top` on the newest entry and prints `Stack size`, `deepest` and `Pushes so far`. `dream back` replies `popped <dream> - it resumes where you left it (history stack: n)`. The last `dream back` on an empty stack replies `the history stack is empty - this is where the dreaming began`.

`dream explore` prints the DFS order of the dream graph from the current dream, for example `DFS order from here: sky -> forest -> void`.

## 14. A short classroom explanation

"A stack is last-in, first-out. Depth-first search uses one to remember the trail back. Each step looks at the cell on top: if it has an unvisited neighbour, push it and go deeper; if not, pop and go back. Watch the trail grow long and thin, then retreat. It visits every connected cell exactly once, which is why the forest uses it to label regions and to make creatures explore. It does not find shortest paths: compare this wandering trail with the rings BFS made. The same stack class remembers which dreams I came through: entering a portal pushes, `dream back` pops."

## 15. Likely viva questions and answers

1. **Does DFS find the shortest path?**
   No. It follows one branch as deep as it goes. The trail to a cell can be far longer than the shortest route. LUCID uses BFS for paths and DFS for coverage and connectivity.

2. **Then why use DFS at all?**
   To visit every cell of a connected region exactly once. That is all region labelling needs, and it is what makes a creature explore the whole forest and come back along its own trail. A queue-based search would also label regions; DFS was chosen so the stack concept has a real job.

3. **Why an explicit stack and not recursion?**
   The trail can be as long as the number of cells. Recursion that deep could overflow the Java call stack. An `IntStack` on the heap has no such limit, and it lets the search be advanced one push or pop at a time for the laboratory.

4. **What is `nextDir` for?**
   It stores, per cell, the next direction to try. When the search returns to a cell after backtracking it continues from where it stopped. Each edge is examined once, which gives O(V + E).

5. **How does the dream history work?**
   `Universe.enter` pushes the index of the current dream and switches. `Universe.back` pops. Only the current dream is simulated, so a dream on the stack stays exactly as it was. The test `stateRestoration` checks that.

6. **What does `world void` do to the stack when you are in the sky?**
   The sky-void edge starts sealed, so the BFS route is sky, forest, void. `Engine.travelTo` calls `enter` for each hop: the sky and then the forest are pushed. Two `dream back` commands return to the sky.

7. **Is the stack from `java.util`?**
   No. `IntStack` is a hand-written growable `int` array. It is the same class in all three uses.

8. **What is the worst case for the DFS stack?**
   A region shaped like one long corridor: the stack holds every cell before the first pop, so O(V) space.
