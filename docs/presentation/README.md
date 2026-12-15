# LUCID - Presentation Notes

One file per concept. Each file has the definition, the exact source location, Java code copied from the implementation, complexity, limitations, the commands that show it live, a 30-second explanation and viva questions.

The index of all concepts is in [DSA.md](../../DSA.md). The inspector and every command are described in [INSPECTOR.md](../../INSPECTOR.md). The older Phase 01 notes in [docs/dsa/](../dsa/) go deeper into the seven sky concepts.

## Index

"Command" is what to type once you are in the dream. `world sky`, `world forest` or `world void` takes you there. `show <concept>` shows only that concept. `demo <concept>` opens its laboratory, where one exists.

| # | Concept | Dream | Command | Main source file | Notes |
|---|---|---|---|---|---|
| 01 | 2D arrays / matrices | all three | `show matrix` | `src/lucid/rendering/Compositor.java`, `src/lucid/physics/WaterSurface.java`, `src/lucid/structures/NavGrid.java` | [01_MATRIX.md](01_MATRIX.md) |
| 02 | Linked list | all three | `show particles` | `src/lucid/structures/ParticleList.java` | [02_LINKED_LIST.md](02_LINKED_LIST.md) |
| 03 | Trees and recursion | sky, forest | `show tree`, `show recursion`, `demo recursion` | `src/lucid/algorithms/MidpointDisplacement.java`, `src/lucid/structures/SceneNode.java`, `src/lucid/algorithms/RecursiveTree.java`, `src/lucid/structures/BranchNode.java` | [03_TREE_RECURSION.md](03_TREE_RECURSION.md) |
| 04 | Queue and breadth-first search | forest | `show bfs`, `demo bfs` | `src/lucid/structures/IntQueue.java`, `src/lucid/algorithms/GridBfs.java` | [04_QUEUE_BFS.md](04_QUEUE_BFS.md) |
| 05 | Stack and depth-first search | forest (DFS), all three (history stack) | `show dfs`, `demo dfs`, `show stack` | `src/lucid/structures/IntStack.java`, `src/lucid/algorithms/GridDfs.java`, `src/lucid/universe/Universe.java` | [05_STACK_DFS.md](05_STACK_DFS.md) |
| 06 | Flood fill | forest | `show floodfill`, `demo floodfill` | `src/lucid/algorithms/FloodFill.java` | [06_FLOOD_FILL.md](06_FLOOD_FILL.md) |
| 07 | Priority queue (binary min-heap) | all three | `show events`, `demo events` | `src/lucid/structures/BinaryMinHeap.java`, `src/lucid/events/EventScheduler.java` | [07_PRIORITY_QUEUE.md](07_PRIORITY_QUEUE.md) |
| 08 | Hash map | void | `show hashmap` | `src/lucid/world/cosmos/GravitySim.java` (uses `java.util.HashMap`) | [08_HASHMAP.md](08_HASHMAP.md) |
| 09 | Graph | all three | `show graph`, `demo graph`, `dream route void` | `src/lucid/universe/DreamGraph.java` | [09_GRAPH.md](09_GRAPH.md) |
| 10 | Quadtree and Barnes-Hut | void | `show quadtree`, `demo quadtree`, `benchmark` | `src/lucid/structures/QuadTree.java`, `src/lucid/algorithms/BarnesHut.java` | [10_QUADTREE.md](10_QUADTREE.md) |
| 11 | Circular buffer | void | `show circularbuffer` | `src/lucid/structures/CircularBuffer.java` | [11_CIRCULAR_BUFFER.md](11_CIRCULAR_BUFFER.md) |
| 12 | Boids and the spatial hash | sky (forest uses the hash for fireflies) | `show boids`, `show spatial` | `src/lucid/algorithms/Boids.java`, `src/lucid/entities/Flock.java`, `src/lucid/structures/SpatialHash.java` | [12_BOIDS.md](12_BOIDS.md) |

## Commands used in every file

| Command | Effect |
|---|---|
| `world sky` / `world forest` / `world void` | Travel to a dream along the BFS route. Every dream left on the way is pushed on the history stack. |
| `show <concept>` | Show exactly one concept, focused (label, overlay and panel). |
| `inspect <concept>` | Same, but added to whatever is already shown. Typing it again hides it. |
| `inspect` | Overview: one short label for each main concept of the current dream. |
| `inspect off` | Back to the clean dream. |
| `demo <concept>` | Open the concept's laboratory and let it run. |
| `lab pause`, `lab step [n]`, `lab run`, `lab reset`, `lab speed <n>`, `lab off` | Control the laboratory. |
| `next` | Select the next bird, creature, tree, water region, firefly or body, depending on the focused concept. |
| `pause`, `step [n]`, `resume`, `speed <0.05-8>` | Control the dream's own clock. |

A concept typed in a dream that does not use it is refused with a message, for example `quadtree is not used by this dream - see The Cosmic Void`.

## The built-in walk: `presentation start`

`presentation start` rebuilds the universe from the demonstration seed 829104, starts in The Forgotten Sky, and runs the first stop. Each stop is a caption on the status line plus a few ordinary commands, run as if typed. The list below is taken from `src/lucid/engine/Presentation.java`. There are 23 stops.

| Stop | Caption | Commands run |
|---|---|---|
| 1 | LUCID - three dreams, one engine. Nothing here is prerecorded. | `inspect off` |
| 2 | The Forgotten Sky: which structure drives which thing | `inspect all` |
| 3 | 2D matrix: the screen and the lake's reflection | `show matrix` |
| 4 | Linked list: every mote of light is a node | `show particles` |
| 5 | Tree: an island owns its temple, the temple its columns | `show tree` |
| 6 | Recursion: midpoint displacement builds the mountains | `demo recursion` |
| 7 | Boids and the spatial hash: a flock with no leader | `show boids` |
| 8 | Priority queue: a meteor shower is scheduled | `show events`, `event meteor` |
| 9 | Graph: the dreams are vertices, the portals edges | `show graph`, `dream route void` |
| 10 | Through the portal - the sky is pushed on a stack | `inspect off`, `portal enter forest` |
| 11 | The Silent Forest: its own structures | `inspect all` |
| 12 | Recursion again: every tree is a real tree of branch nodes | `demo recursion` |
| 13 | Queue and BFS: a creature finds the shortest path | `demo bfs` |
| 14 | Stack and DFS: exploring, not shortest paths | `demo dfs` |
| 15 | Flood fill: which water cells belong together | `demo floodfill` |
| 16 | Onward - the forest joins the sky on the stack | `show stack`, `portal enter void` |
| 17 | The Cosmic Void: gravity, and what makes it affordable | `inspect all` |
| 18 | Quadtree: space divided until each cell holds one body | `demo quadtree` |
| 19 | Barnes-Hut against direct summation, measured now | `show quadtree`, `benchmark` |
| 20 | Circular buffer: an orbit remembers its last positions | `show circularbuffer` |
| 21 | Hash map: finding one body among hundreds by id | `show hashmap` |
| 22 | Back: pop the stack - the forest is exactly as we left it | `show stack`, `dream back` |
| 23 | And again - the stack is empty, the dream goes on | `dream back`, `inspect off` |

Controls:

| Command | Effect |
|---|---|
| `presentation start` | Begin at stop 1 (alias `present start`). |
| `presentation next` | Next stop (alias `presentation n`). |
| `presentation back` | Previous stop (aliases `prev`, `previous`). The stop's commands are run again. |
| `presentation list` | Show all stops in a panel; the current one is highlighted. |
| `presentation stop` | Leave the walk (alias `end`). The dream keeps running. |
| `presentation` | Repeat the current caption. |

Three things to know before using the walk live:

- **Enter does not always advance.** A bare Enter is handled in `CommandProcessor.enter` in this order: if a laboratory is open and not running, Enter performs one lab step; else if the dream is paused, Enter steps one frame; else if the walk is active, Enter goes to the next stop. Stops 6, 12, 13, 14, 15 and 18 open a laboratory. While that laboratory is still running, Enter advances the walk. Once it has finished or you have paused it, Enter steps the laboratory instead. Type `presentation next` (or `lab off`, then Enter) to move on.
- **You can type anything between stops.** The walk only remembers its index. Typing `demo` with no argument or `seed`, `regenerate`, `reset` rebuilds the universe; `demo` with no argument also ends the walk.
- **Going back does not undo travel.** `presentation back` re-runs the previous stop's commands in whatever dream you are in. If that stop expects another dream, its commands may be refused.

Stops 10, 16, 22 and 23 travel between dreams. The transition is shown without annotations. `transitions off` makes travel instant.
