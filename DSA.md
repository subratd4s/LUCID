# LUCID - Data Structures and Algorithms Index

LUCID is a terminal engine written in core Java (JDK 17+, no third-party libraries). It renders a procedural world, "Dream I - The Forgotten Sky", with ANSI escape codes. Seven data structures and algorithms run inside it. Each one is doing real work in the scene, and each one can be shown live with the DSA Inspector.

This file is the index. Every concept has its own file in `docs/dsa/` with code excerpts, complexity, a classroom demonstration and viva questions. The inspector itself is described in `INSPECTOR.md`.

Phase 01 is complete: the project compiles, 36 tests pass (`test.bat`), and it runs at a measured average of 30 fps at 120x28 in a real terminal on the development machine. The `stats` command shows live measured values.

## The seven implemented concepts

| Concept | What you see on screen | Java class | Key method | Time complexity | Space complexity | Inspector command | Detail file |
|---|---|---|---|---|---|---|---|
| 2D arrays / matrices | The whole picture; the lake mirroring the sky | `Layer`, `FrameBuffer`, `Compositor`, `TerminalRenderer`, `WaterSurface` | `Compositor.compose`, `WaterSurface.sample` | O(1) per cell access; O(W x H) per pass over the screen | O(W x H) | `inspect matrix` | `docs/dsa/01-matrix.md` |
| Linked list | Stardust, dust, fireflies, meteors and trails, fog patches, portal sparks | `ParticleList` (used by `ParticleSystem`) | `ParticleList.removeAfter`, `ParticleSystem.update` | O(1) insert at tail; O(1) remove during traversal; O(n) traversal | O(n) nodes, recycled through a free list | `inspect particles` | `docs/dsa/02-linked-list.md` |
| Scene tree (n-ary tree) | Floating islands with temples, columns, chains and lanterns that bob as one piece | `SceneNode` (built by `IslandGenerator`) | `SceneNode.traverse` | O(n) traversal; O(1) to move a subtree | O(n) nodes; O(height) call stack | `inspect tree` | `docs/dsa/03-scene-tree.md` |
| Recursion | The mountain silhouettes | `MidpointDisplacement` (used by `TerrainGenerator`) | `MidpointDisplacement.subdivide` | O(n): T(n) = 2T(n/2) + O(1) | O(n) heights; O(log n) call stack | `inspect recursion` | `docs/dsa/04-recursion.md` |
| Boids flocking | Birds that flock, turn together and avoid islands | `Boids`, `Flock`, `Bird`, `Vec2` | `Boids.separation`, `Boids.alignment`, `Boids.cohesion`, `Flock.update` | O(k) per rule for k neighbours; O(n x k) per step with the hash, O(n²) worst case | O(n) | `inspect boids` (then `next`) | `docs/dsa/05-boids.md` |
| Spatial hashing | Nothing directly; it is how each bird finds its neighbours | `SpatialHash` (used by `Flock`) | `SpatialHash.insert`, `SpatialHash.query` | O(1) insert; O(n) rebuild; O(k) expected query, O(n) worst case | O(buckets + n), four `int` arrays | `inspect spatial` (then `next`) | `docs/dsa/06-spatial-hash.md` |
| Priority queue | Meteor showers, fog shifts, wind changes, portal pulses and moonlight changes that happen by themselves | `BinaryMinHeap`, `EventScheduler`, `WorldEvent` | `BinaryMinHeap.push`, `BinaryMinHeap.pop`, `EventScheduler.pollDue` | O(1) peek; O(log n) push and pop | O(n), one array | `inspect events` (and `event meteor\|fog\|wind\|portal\|light`) | `docs/dsa/07-priority-queue.md` |

All source paths:

| Concept | Files |
|---|---|
| Matrices | `src/lucid/rendering/Layer.java`, `FrameBuffer.java`, `Compositor.java`, `TerminalRenderer.java`, `src/lucid/physics/WaterSurface.java`, `src/lucid/world/ForgottenSkyPainter.java` |
| Linked list | `src/lucid/structures/ParticleList.java`, `src/lucid/particles/ParticleSystem.java` |
| Scene tree | `src/lucid/structures/SceneNode.java`, `src/lucid/generation/IslandGenerator.java`, `src/lucid/world/ForgottenSky.java` |
| Recursion | `src/lucid/algorithms/MidpointDisplacement.java`, `src/lucid/generation/TerrainGenerator.java`, `src/lucid/entities/MountainRange.java` |
| Boids | `src/lucid/algorithms/Boids.java`, `src/lucid/entities/Flock.java`, `src/lucid/entities/Bird.java`, `src/lucid/math/Vec2.java` |
| Spatial hash | `src/lucid/structures/SpatialHash.java`, `src/lucid/entities/Flock.java` |
| Priority queue | `src/lucid/structures/BinaryMinHeap.java`, `src/lucid/events/EventScheduler.java`, `WorldEvent.java`, `EventType.java` |
| Inspectors | `src/lucid/inspector/` (one class per concept) |
| Tests | `tests/lucid/tests/LucidTests.java` |

## How the concepts work together in one frame

The engine loop in `src/lucid/engine/Engine.java` does three things per frame: simulate, paint, present. The simulation runs in fixed steps of 1/30 s (`Simulation.DT`), so a frame may run zero, one or a few steps.

### One simulation step: `ForgottenSky.update(dt)`

1. **Priority queue.** `events.pollDue(time)` peeks at the root of the heap. If the earliest event is due it is popped and executed, and a recurring event pushes its successor. Usually nothing is due and this costs one comparison.
2. **Scene tree.** Each island's `y` is set from a sine wave. `refreshScenePositions()` then traverses the tree from `sceneRoot`, which recomputes the world position of every node on every island.
3. **Spatial hash.** `Flock.update` clears the hash and inserts every bird: grid cell, then bucket, then head of the chain.
4. **Boids.** For each bird, `hash.query` returns the candidates from the overlapped cells. An exact distance test keeps the true neighbours. `Boids.separation`, `alignment` and `cohesion` produce three steering vectors, which are weighted into an acceleration. A second loop integrates velocity and position for all birds.
5. **Linked list.** `emit` appends new particles at the tail (`ParticleList.addLast`). `ParticleSystem.update` then walks the list once with a `prev` pointer, moves each particle, and unlinks the expired ones with `removeAfter(prev)`. Unlinked nodes go onto the free list.

Recursion does not appear in the step. `MidpointDisplacement` ran once per mountain range when the world was generated; its output is the `heights[]` array in each `MountainRange`.

### One rendered frame: `Engine.renderFrame()` and `Engine.present()`

1. **Layer matrices.** `ForgottenSkyPainter.render` clears the scene layers and paints into them: sky, mountains (reading the recursion's `heights[]`), fog, architecture (a pre-order traversal of the scene tree that draws each node's sprite at its world position), birds (from the flock), and particles (one walk of the linked list).
2. **Compositor.** `compose(target, SKY, ENTITIES)` flattens the layers above the lake into the frame buffer, cell by cell, back to front.
3. **Water reflection matrix.** `water.sample(target, time)` fills `reflection[r][c]` by looking up the mirrored, wave-shifted cell of the frame buffer. `paintWater` draws the lake from it. `compose(target, FOREGROUND, PARTICLES)` adds the lake and foreground particles.
4. **Inspector.** If any concept is active, the inspector draws labels, highlights and panels on the UI layer, and `compose(frame, UI, UI)` puts that layer on top. In Immersive Mode the UI layer stays empty.
5. **Diff renderer.** `TerminalRenderer.render` compares the frame buffer with its front buffer (what the terminal already shows) and emits ANSI only for cells that changed. The whole frame is sent in one write.

```
events heap ──> world state ──> flock: spatial hash ──> boids ──> particle list
                    │
                    v
   scene tree traversal + heights[] + flock + particle list
                    │  paint
                    v
            8 layer matrices ──compose──> frame buffer ──sample──> reflection[][]
                                              │   ^                     │
                                              │   └──── paintWater <────┘
                                              v
                                   front/back diff ──> terminal
```

## Not yet implemented

The following belong to later phases. They are **not** in the code and **not** in the inspector. `Concept.java` lists only the seven concepts above.

| Planned item | Status in Phase 01 |
|---|---|
| Graph (adjacency list of dream worlds) | Not implemented. There is one world, `ForgottenSky`. The portal stores a target name as a plain string (`Portal.targetWorld`) and nothing travels through it. |
| Stack (dream travel history) | Not implemented. There is no travel between worlds, so there is no history. |
| BFS / DFS over a graph | Not implemented, because there is no graph. |
| Flood fill | Not implemented. |
| Quadtree | Not implemented. Neighbour search uses the uniform-grid `SpatialHash`. |
| Circular buffer | Not implemented. |
| HashMap-based systems | Not implemented. No class in `src/` uses `java.util.HashMap`. The spatial hash is a hand-written table on `int` arrays. |

Three points an examiner may raise, stated plainly so they are not over-claimed:

- **Depth-first traversal exists, but only on the scene tree.** `SceneNode.traverse` is a pre-order DFS and `SceneNode.findKind` is a DFS search. These are tree operations. Graph BFS and DFS are not present.
- **LIFO behaviour exists, but not as a presented "stack" concept.** The free list inside `ParticleList` is used as a stack, `ParticleSystem` pools dead particles in a `java.util.ArrayDeque` used as a stack, and recursion uses the call stack. None of these is the planned travel-history stack, and there is no stack inspector.
- **Some `java.util` collections are used for support code.** `SceneNode.children` is an `ArrayList`, the inspector uses `EnumSet` and `EnumMap`, and the recent-event log is an `ArrayDeque`. The seven structures in the table above (`ParticleList`, `SceneNode`'s tree logic, `SpatialHash`, `BinaryMinHeap`, the matrices) are hand-written.
