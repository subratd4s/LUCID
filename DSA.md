# LUCID - Data Structures and Algorithms Index

LUCID is a terminal engine written in core Java (JDK 17+, no third-party libraries). It renders three procedural dreams with ANSI escape codes:

- **The Forgotten Sky** (`world sky`)
- **The Silent Forest** (`world forest`)
- **The Cosmic Void** (`world void`)

The dreams are joined by portals. The connections form a graph, and the way back is a stack. Every data structure and algorithm listed here does real work in the scene, and each one can be shown live with the DSA Inspector.

This file is the index.

- **One-page cheat sheet of every structure and command:** [DSA_CHEATSHEET.md](DSA_CHEATSHEET.md).
- **Presentation notes, one file per concept:** [docs/presentation/](docs/presentation/README.md). Each has the definition, the exact class and method, Java code copied from the implementation, complexity, limitations, the commands to type, a 30-second explanation and viva questions.
- **Longer notes on the seven sky concepts:** [docs/dsa/](docs/dsa/).
- **The inspector and every command:** [INSPECTOR.md](INSPECTOR.md).

The test runner executes 124 tests: 36 in `LucidTests`, 29 in `UniverseTests`, 28 in `ForestTests` and 31 in `VoidTests` (`test.bat`). The `stats` command shows live measured values for the running dream.

## Implemented concepts

"Inspector command" is the word to type after `show` (one concept, focused) or `inspect` (add or remove it). A concept is available only in a dream that uses it; elsewhere the command is refused with a message naming the dream to visit. "Lab" means `demo <word>` opens a step-by-step laboratory.

### The Forgotten Sky

| Concept | Structure / algorithm | Class | Inspector command | Lab | Hand-written or `java.util` | Notes |
|---|---|---|---|---|---|---|
| 2D arrays / matrices | Layer matrices, frame buffer, reflection matrix | `Layer`, `FrameBuffer`, `Compositor`, `TerminalRenderer`, `WaterSurface` | `matrix` | no | Hand-written (plain Java arrays) | [01](docs/presentation/01_MATRIX.md) |
| Linked list | Singly linked list with a free list | `ParticleList` (used by `ParticleSystem`) | `particles` | no | Hand-written | [02](docs/presentation/02_LINKED_LIST.md) |
| Tree | n-ary scene tree, pre-order traversal | `SceneNode` (built by `IslandGenerator`) | `tree` | no | Hand-written; child lists are `ArrayList` | [03](docs/presentation/03_TREE_RECURSION.md) |
| Recursion | Midpoint displacement | `MidpointDisplacement` (used by `TerrainGenerator`) | `recursion` | yes | Hand-written | [03](docs/presentation/03_TREE_RECURSION.md) |
| Boids | Separation, alignment, cohesion | `Boids`, `Flock`, `Bird` | `boids` | no | Hand-written | [12](docs/presentation/12_BOIDS.md) |
| Spatial hash | Uniform-grid hash table with chaining | `SpatialHash` (used by `Flock`) | `spatial` | no | Hand-written | [12](docs/presentation/12_BOIDS.md) |
| Priority queue | Binary min-heap in an array | `BinaryMinHeap`, `EventScheduler`, `WorldEvent` | `events` | yes | Hand-written | [07](docs/presentation/07_PRIORITY_QUEUE.md) |

### The Silent Forest

| Concept | Structure / algorithm | Class | Inspector command | Lab | Hand-written or `java.util` | Notes |
|---|---|---|---|---|---|---|
| Tree | n-ary tree of branches | `BranchNode`, `RecursiveTree`, `ForestTree` | `tree` | no | Hand-written; child lists are `ArrayList` | [03](docs/presentation/03_TREE_RECURSION.md) |
| Recursion | Recursive tree growth and recursive posing | `RecursiveTree.grow`, `BranchNode.pose` | `recursion` | yes | Hand-written | [03](docs/presentation/03_TREE_RECURSION.md) |
| Queue + BFS | Circular-array queue; breadth-first search on a grid | `IntQueue`, `GridBfs` | `bfs` | yes | Hand-written | [04](docs/presentation/04_QUEUE_BFS.md) |
| Stack + DFS | Array stack; iterative depth-first search on a grid | `IntStack`, `GridDfs` | `dfs` | yes | Hand-written | [05](docs/presentation/05_STACK_DFS.md) |
| Flood fill | Queue-based connected-region labelling | `FloodFill` | `floodfill` | yes | Hand-written | [06](docs/presentation/06_FLOOD_FILL.md) |
| 2D arrays / matrices | Navigation grid: parallel matrices for terrain, walkability, water, regions | `NavGrid` | `matrix` | no | Hand-written (plain Java arrays) | [01](docs/presentation/01_MATRIX.md) |
| Spatial hash | The same class, used for firefly separation | `SpatialHash` (field `SilentForest.fireflyHash`) | `spatial` | no | Hand-written | [12](docs/presentation/12_BOIDS.md) |
| Linked list | The same particle list (fireflies, embers and others) | `ParticleList` | `particles` | no | Hand-written | [02](docs/presentation/02_LINKED_LIST.md) |
| Priority queue | The same heap, with `ForestEvent` kinds | `BinaryMinHeap`, `EventScheduler` | `events` | yes | Hand-written | [07](docs/presentation/07_PRIORITY_QUEUE.md) |

### The Cosmic Void

| Concept | Structure / algorithm | Class | Inspector command | Lab | Hand-written or `java.util` | Notes |
|---|---|---|---|---|---|---|
| Quadtree | Point quadtree with mass aggregates; Barnes-Hut force approximation | `QuadTree`, `BarnesHut` (direct method: `Gravity`) | `quadtree` | yes (tree build) | Hand-written | [10](docs/presentation/10_QUADTREE.md) |
| Benchmark | Direct summation against Barnes-Hut, timed | `GravityBenchmark` | `benchmark` (a command, shown in the `quadtree` panel) | - | Hand-written | [10](docs/presentation/10_QUADTREE.md) |
| Circular buffer | Fixed-capacity ring of positions | `CircularBuffer` | `circularbuffer` | no | Hand-written | [11](docs/presentation/11_CIRCULAR_BUFFER.md) |
| Hash map | Map from body id to body | `GravitySim.byId` | `hashmap` | no | **`java.util.HashMap`** | [08](docs/presentation/08_HASHMAP.md) |
| 2D arrays / matrices | Density matrix of the disc | `CosmicVoidPainter` (field `density`) | `matrix` | no | Hand-written (plain Java arrays) | [01](docs/presentation/01_MATRIX.md) |
| Linked list | The same particle list | `ParticleList` | `particles` | no | Hand-written | [02](docs/presentation/02_LINKED_LIST.md) |
| Priority queue | The same heap, with `VoidEvent` kinds | `BinaryMinHeap`, `EventScheduler` | `events` | yes | Hand-written | [07](docs/presentation/07_PRIORITY_QUEUE.md) |

### The dream network (available in every dream)

| Concept | Structure / algorithm | Class | Inspector command | Lab | Hand-written or `java.util` | Notes |
|---|---|---|---|---|---|---|
| Graph | Undirected graph as adjacency lists, with a lockable edge | `DreamGraph`, `DreamGraph.Edge` | `graph` | yes | Hand-written | [09](docs/presentation/09_GRAPH.md) |
| BFS on the graph | Shortest route in portals | `DreamGraph.GraphSearch`, `DreamGraph.shortestPath`, `Universe.route` | `graph`; `dream route <world>` | yes | Hand-written | [09](docs/presentation/09_GRAPH.md) |
| DFS on the graph | Order of reachable dreams | `DreamGraph.depthFirstOrder` | `dream explore` (a command) | no | Hand-written | [09](docs/presentation/09_GRAPH.md) |
| Stack | Dream history: push on entering a portal, pop on `dream back` | `IntStack` (field `Universe.history`) | `stack` | no | Hand-written | [05](docs/presentation/05_STACK_DFS.md) |

The graph has 3 vertices and 3 edges, so its searches are very short. The forest's navigation grid is where BFS and DFS are shown at scale.

### Command words and their aliases

From `Concept.fromCommand` in `src/lucid/inspector/Concept.java`.

| Word | Aliases | Concept label |
|---|---|---|
| `matrix` | | 2D MATRIX |
| `particles` | `list`, `linkedlist` | LINKED LIST |
| `tree` | | TREE |
| `recursion` | | RECURSION |
| `boids` | | BOIDS ALGORITHM |
| `spatial` | | SPATIAL HASH |
| `events` | `heap`, `pq` | PRIORITY QUEUE |
| `bfs` | `queue` | QUEUE + BFS |
| `dfs` | | STACK + DFS |
| `floodfill` | `flood`, `fill` | FLOOD FILL |
| `quadtree` | | QUADTREE |
| `circularbuffer` | `ring`, `buffer`, `trail`, `circular` | CIRCULAR BUFFER |
| `hashmap` | `map`, `hash` | HASH MAP |
| `graph` | `network` | DREAM GRAPH |
| `stack` | `history` | DREAM STACK |

Three words that are easy to get wrong:

- `hash` and `map` mean the **hash map** in the void, not the spatial hash. The spatial hash is `spatial`.
- `queue` means **BFS**, not the priority queue. The priority queue is `events`, `heap` or `pq`.
- `stack` means the **dream history stack**. The grid search is `dfs`.

## What is and is not hand-written

### Written by hand in this project

| Class | What it is | Built on |
|---|---|---|
| `ParticleList` | Singly linked list with head, tail and a free list of recycled nodes | Its own `Node` objects |
| `BinaryMinHeap` | Binary min-heap | One array (`Arrays.copyOf` to grow) |
| `SceneNode` | n-ary tree node: parent link, relative position, recursive traversal | Children in an `ArrayList` |
| `BranchNode` | n-ary tree node for forest trees: parent link, recursive posing | Children in an `ArrayList` |
| `SpatialHash` | Hash table from grid cell to item ids; own hash function, separate chaining | `int` arrays (`Arrays.fill` to clear) |
| `IntQueue` | FIFO queue as a circular array that doubles when full | One `int` array |
| `IntStack` | LIFO stack as a growable array | One `int` array |
| `CircularBuffer` | Fixed-capacity ring buffer of positions | Two `double` arrays |
| `NavGrid` | Grid graph stored as parallel matrices; neighbours computed, not stored | 2D arrays |
| `QuadTree` | Point quadtree with pooled nodes and per-node mass aggregates | Its own `Node` objects, pooled in an array (`Arrays.copyOf` to grow); `int` and `double` arrays |
| `DreamGraph` | Adjacency-list graph with lockable edges; BFS (`GraphSearch`) and DFS | Arrays and its own linked `Edge` objects |
| `Layer`, `FrameBuffer` | The screen matrices | Arrays |

All the algorithms are hand-written: `MidpointDisplacement`, `RecursiveTree`, `Boids`, `GridBfs`, `GridDfs`, `FloodFill`, `BarnesHut`, `Gravity`, `Bresenham`, the heap's sift operations, and the diff in `TerminalRenderer`.

### Taken from `java.util`

| Class | Where | What for |
|---|---|---|
| `HashMap<Integer, Body>` | `GravitySim.byId` | **The hash map concept in the void.** Finds a body by its id. This is the only `HashMap` in `src/`. LUCID does not implement its hashing or collision handling. |
| `ArrayList` | `SceneNode.children`, `BranchNode.children`, `GravitySim.bodies`, `RecursiveTree.nodes`, the region list in `FloodFill`, lists of trees and tracked bodies | Ordinary growable lists. No concept is presented on top of them. |
| `ArrayDeque` | `ParticleSystem` (pool of spare `Particle` objects), each dream's log of recent events | Support code. |
| `ConcurrentLinkedQueue` | `InputReader` | Passing typed lines from the input thread to the engine loop. |
| `EnumSet`, `EnumMap` | `Inspector` | Which concepts are active; where each label was last placed. |
| `Arrays` | `fill` and `copyOf` in several classes; `sort` once, in `GravityBenchmark` | Clearing and growing arrays; sorting the benchmark's error list to take the median. |
| `List.sort` | `SilentForest`, `ForgottenSky` | Ordering small lists during generation (for example the standing trees by row). |

### Points an examiner may raise

- **"Did you write a hash table?"** Yes: `SpatialHash`. The id map in the void is `java.util.HashMap`, and the documents say so wherever it appears.
- **"Is the tree really yours if the children are in an `ArrayList`?"** The tree logic is: parent links, relative coordinates, recursion and traversal. The list of children is a library list. A hand-written first-child / next-sibling layout would remove the dependency; it has not been done.
- **"Is the linked list really a linked list?"** Yes. `ParticleList` has its own nodes and `next` references and does not use `java.util.LinkedList`. The `Particle` payload objects are pooled in an `ArrayDeque` in `ParticleSystem`; that pool is not the list.
- **"Where is the stack?"** `IntStack`, in three places: `GridDfs`, `DreamGraph.depthFirstOrder` and `Universe.history`. The free list inside `ParticleList` also behaves as a stack, but it is not presented as one.
- **"Where is the queue?"** `IntQueue`, in three places: `GridBfs`, `FloodFill` and `DreamGraph.GraphSearch`.
- **"Is there a sorting or shortest-path algorithm for weighted graphs?"** No. There is no Dijkstra, no A* and no hand-written sort. BFS is used because the grid and the dream graph are unweighted.

## Source paths

| Concept | Files |
|---|---|
| Matrices | `src/lucid/rendering/Layer.java`, `FrameBuffer.java`, `Compositor.java`, `TerminalRenderer.java`; `src/lucid/physics/WaterSurface.java`; `src/lucid/structures/NavGrid.java`; `src/lucid/world/cosmos/CosmicVoidPainter.java` |
| Linked list | `src/lucid/structures/ParticleList.java`, `src/lucid/particles/ParticleSystem.java` |
| Scene tree | `src/lucid/structures/SceneNode.java`, `src/lucid/generation/IslandGenerator.java` |
| Recursion (sky) | `src/lucid/algorithms/MidpointDisplacement.java`, `src/lucid/generation/TerrainGenerator.java`, `src/lucid/entities/MountainRange.java` |
| Recursive trees (forest) | `src/lucid/algorithms/RecursiveTree.java`, `src/lucid/structures/BranchNode.java`, `src/lucid/world/forest/ForestTree.java` |
| Boids | `src/lucid/algorithms/Boids.java`, `src/lucid/entities/Flock.java`, `src/lucid/entities/Bird.java` |
| Spatial hash | `src/lucid/structures/SpatialHash.java` |
| Priority queue | `src/lucid/structures/BinaryMinHeap.java`; `src/lucid/events/EventScheduler.java`, `WorldEvent.java`, `EventKind.java`, `EventType.java`; `src/lucid/world/forest/ForestEvent.java`; `src/lucid/world/cosmos/VoidEvent.java` |
| Queue, BFS | `src/lucid/structures/IntQueue.java`, `src/lucid/algorithms/GridBfs.java` |
| Stack, DFS | `src/lucid/structures/IntStack.java`, `src/lucid/algorithms/GridDfs.java` |
| Flood fill | `src/lucid/algorithms/FloodFill.java` |
| Quadtree, Barnes-Hut | `src/lucid/structures/QuadTree.java`, `src/lucid/algorithms/BarnesHut.java`, `src/lucid/algorithms/Gravity.java`, `src/lucid/world/cosmos/GravitySim.java`, `src/lucid/world/cosmos/GravityBenchmark.java` |
| Circular buffer | `src/lucid/structures/CircularBuffer.java` |
| Hash map | `src/lucid/world/cosmos/GravitySim.java` |
| Graph, history stack | `src/lucid/universe/DreamGraph.java`, `src/lucid/universe/Universe.java` |
| Dreams | `src/lucid/world/ForgottenSky.java`, `src/lucid/world/forest/SilentForest.java`, `src/lucid/world/cosmos/CosmicVoid.java` |
| Inspectors | `src/lucid/inspector/` (shared and sky), `src/lucid/inspector/forest/`, `src/lucid/inspector/cosmos/` |
| Tests | `tests/lucid/tests/LucidTests.java`, `UniverseTests.java`, `ForestTests.java`, `VoidTests.java` |

## How the concepts work together

The engine loop in `src/lucid/engine/Engine.java` does three things per frame: simulate, paint, present. The simulation runs in fixed steps of 1/30 s (`Simulation.DT`), so a frame may run zero, one or a few steps. Only the current dream is simulated. A dream on the history stack keeps its state and is not advanced.

### Between dreams: `Universe`

1. **Graph.** `Universe` builds a `DreamGraph` with one vertex per dream and three edges: sky-forest and forest-void open, sky-void locked.
2. **BFS.** `world <name>` and `dream route <name>` ask `Universe.route` for the path with the fewest portals. Locked edges are skipped.
3. **Stack.** `Universe.enter` pushes the dream being left onto `history` and switches. `Universe.back` pops.
4. **Unlocking.** The void's `rift` event raises a signal. `Universe.poll` reads it and unlocks the sky-void edge.

### One simulation step in the sky: `ForgottenSky.update(dt)`

1. **Priority queue.** `events.pollDue(time)` peeks at the root of the heap. If the earliest event is due it is popped and executed, and a recurring event pushes its successor. Usually nothing is due and this costs one comparison.
2. **Scene tree.** Each island's `y` is set from a sine wave. `refreshScenePositions()` then traverses the tree from `sceneRoot`, which recomputes the world position of every node on every island.
3. **Spatial hash.** `Flock.update` clears the hash and inserts every bird: grid cell, then bucket, then head of the chain.
4. **Boids.** For each bird, `hash.query` returns the candidates from the overlapped cells. An exact distance test keeps the true neighbours. `Boids.separation`, `alignment` and `cohesion` produce three steering vectors, which are weighted into an acceleration. A second loop integrates velocity and position for all birds.
5. **Linked list.** `emit` appends new particles at the tail (`ParticleList.addLast`). `ParticleSystem.update` then walks the list once with a `prev` pointer, moves each particle, and unlinks the expired ones with `removeAfter(prev)`. Unlinked nodes go onto the free list.

Recursion does not appear in the step. `MidpointDisplacement` ran once per mountain range when the world was generated; its output is the `heights[]` array in each `MountainRange`.

### The forest

When the forest is generated (the `SilentForest` constructor):

1. Terrain rules fill the `NavGrid` matrices and decide where water is.
2. `RecursiveTree.grow` builds every tree as a tree of `BranchNode`s.
3. `FloodFill.labelAll` groups the water cells into connected regions; each is classified as a river or a pond.
4. `GridDfs` labels the connected walkable regions. The creatures live in the largest one.
5. A coarse lattice of waypoints is built; `GridBfs` checks that neighbouring waypoints can really be walked between.

While the forest runs:

- The **priority queue** releases forest events, as in the sky.
- A creature that wants to reach something calls `SilentForest.route`, which runs **BFS** (`GridBfs`) on the navigation grid and stores the shortest path.
- A creature that is exploring advances its own **DFS** (`GridDfs` on the waypoint lattice) by one push or pop per waypoint.
- The firefly positions are put in the **spatial hash** every step, and each firefly moves away from neighbours closer than `SEPARATION`.
- `BranchNode.pose` recomputes branch positions **recursively** so the trees sway.
- Fireflies and other motes are nodes of the **linked list**.

### The void

On every step of `CosmicVoid.update`:

- The **priority queue** releases void events.
- `GravitySim.computeForces` rebuilds the **quadtree** from the current positions and then computes accelerations with **Barnes-Hut** (default) or with direct summation (`gravity direct`).
- Bodies that were captured, merged or lost are removed from both the list and the **hash map** by `GravitySim.removeDead`.
- Every second step, each tracked body pushes its position into its **circular buffer**.
- Cluster stars look up their core by id through the **hash map**.

### One rendered frame: `Engine.renderFrame()` and `Engine.present()`

The sky is described here; the other dreams follow the same pattern with their own painters.

1. **Layer matrices.** `ForgottenSkyPainter.render` clears the scene layers and paints into them: sky, mountains (reading the recursion's `heights[]`), fog, architecture (a pre-order traversal of the scene tree that draws each node's sprite at its world position), birds (from the flock), and particles (one walk of the linked list).
2. **Compositor.** `compose(target, SKY, ENTITIES)` flattens the layers above the lake into the frame buffer, cell by cell, back to front.
3. **Water reflection matrix.** `water.sample(target, time)` fills `reflection[r][c]` by looking up the mirrored, wave-shifted cell of the frame buffer. `paintWater` draws the lake from it. `compose(target, FOREGROUND, PARTICLES)` adds the lake and foreground particles.
4. **Inspector.** If any concept is active, the inspector draws labels, highlights and panels on the UI layer, and `compose(frame, UI, UI)` puts that layer on top. With the inspector off the UI layer stays empty.
5. **Diff renderer.** `TerminalRenderer.render` compares the frame buffer with its front buffer (what the terminal already shows) and emits ANSI only for cells that changed. The whole frame is sent in one write.

```
            DreamGraph (BFS route) ──> Universe ──> history stack
                                          │ current dream
                                          v
events heap ──> world state ──> spatial hash / quadtree / BFS / DFS ──> particle list
                    │
                    v  paint
            8 layer matrices ──compose──> frame buffer ──> front/back diff ──> terminal
```

## Not implemented

Stated so that nothing is over-claimed.

| Item | Status |
|---|---|
| Dijkstra, A*, weighted graphs | Not implemented. Every edge in the grid and in the dream graph costs 1. |
| Hand-written sort | Not implemented. The few sorts use `Arrays.sort` or `List.sort`. |
| Hand-written hash map | Not implemented as a key-value map. `SpatialHash` is a hand-written hash table for grid cells; the id map is `java.util.HashMap`. |
| Balanced search trees, tries, union-find | Not implemented. |
| Octree / 3D gravity | Not implemented. The void is two-dimensional. |
| Incremental quadtree update | Not implemented. The tree is rebuilt every step. |
| A laboratory for every concept | No. Laboratories exist for recursion, events, graph (all dreams that offer them), bfs, dfs, floodfill (forest) and quadtree (void). The other concepts have an inspector only. |
