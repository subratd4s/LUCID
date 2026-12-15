# Dream Worlds

LUCID has three dreams. Each is a class that implements `DreamWorld` (a simulation) with its own painter, its own palette class, its own event enum and its own inspectors. All three are implemented.

| | Dream I | Dream II | Dream III |
|---|---|---|---|
| Name | The Forgotten Sky | The Silent Forest | The Cosmic Void |
| Id | `forgotten-sky` | `silent-forest` | `cosmic-void` |
| Command word | `sky` | `forest` | `void` |
| Class | `world.ForgottenSky` | `world.forest.SilentForest` | `world.cosmos.CosmicVoid` |
| Painter | `ForgottenSkyPainter` | `SilentForestPainter` | `CosmicVoidPainter` |
| Palette | `rendering.Palette` | `forest.ForestPalette` | `cosmos.VoidPalette` |
| Events | `events.EventType` | `forest.ForestEvent` | `cosmos.VoidEvent` |

## Dream I — The Forgotten Sky

A moonlit sky over a lake, with temple ruins on floating islands. Peaceful and still.

| Element | Driven by |
|---|---|
| The whole picture; the lake's reflection | 2D matrices (`Layer`, `FrameBuffer`, `WaterSurface.reflection`) |
| Stardust, dust, fireflies, fog, meteors, falling crumbs | `ParticleList` (linked list) in `ParticleSystem` |
| Islands, temple, columns, chains, lamps | `SceneNode` (n-ary tree, pre-order traversal) |
| Three mountain ranges | `MidpointDisplacement` (recursion) |
| The flock | `Boids` with `SpatialHash` neighbour search |
| Meteor showers, fog, wind, portal, moonlight | `EventScheduler` over `BinaryMinHeap` |

Generation order: layout, stars, mountains, islands, water, birds, particles, first events. Each step uses its own random stream.

Events: `meteor`, `fog`, `wind`, `portal`, `light`.

Portals: the stone ring on the portal island is two gates. `moon gate` leads to the forest. `rift` leads to the void and is sealed until the rift opens.

Changed in Phase 02: crumbs of rock fall from under the islands, and the frame has a vignette. Static generation for a seed is unchanged.

## Dream II — The Silent Forest

An old forest at night that glows when nobody is looking. Deep blacks, muted emerald, bioluminescent cyan, a little amber.

The view is oblique. The upper part of the screen shows the forest from the side: a dark backdrop, then layers of tree silhouettes with fog between them. The lower part is the forest floor, and the floor is the navigation grid: one grid cell per screen cell. Trees stand on the floor, far ones small and near ones large. Floor objects are drawn sorted by row so that nearer things cover farther ones.

| Element | Driven by |
|---|---|
| Every tree | `RecursiveTree.grow` (one `BranchNode` per recursive call); `BranchNode.pose` sways small branches |
| The floor: walkable, blocked, water | `NavGrid` (2D arrays) |
| A creature walking to a mushroom, a pond or a portal | `GridBfs` (queue: `IntQueue`) |
| A creature exploring | `GridDfs` (stack: `IntStack`) over a coarse waypoint lattice |
| Which floor cells are connected | `GridDfs` at generation (`SilentForest.labelRegions`) |
| River and ponds: which water cells belong together | `FloodFill` (queue) |
| Fireflies | `ParticleList`; separation uses `SpatialHash` |
| Emergences, fog, wind, pulses, migration, light, gates | `EventScheduler` |

Terrain rules decide which cells are water. Flood fill then labels the connected regions. A region that touches both the back and the front row is the river and is drawn flowing; any other region is a pond and is drawn still.

Creatures have a position, a speed, a destination, a state, an energy level and an awareness radius. Trunks, rocks and water are blocked cells, and fords keep both banks connected.

Events: `fireflies`, `fog`, `wind`, `pulse`, `migrate`, `light`, `portal`.

Portals: `moon gate` to the sky, `hollow gate` to the void.

Own commands: `creature next`, `creature <n>`.

## Dream III — The Cosmic Void

A black hole and everything falling around it. Black, indigo, violet, silver, a little amber.

The orbital plane is seen at an angle, so orbits appear as ellipses and the disc as a bright band crossing in front of the black disc of the hole. Bodies behind the hole are hidden by it. The camera follows the hole.

| Element | Driven by |
|---|---|
| Every orbiting body | `Gravity` and `GravitySim.step` (leapfrog: kick, drift, kick) |
| Affordable forces | `QuadTree` rebuilt each step, walked by `BarnesHut` |
| Fading orbital trails | `CircularBuffer` (capacity 96, one entry every 2 steps) |
| Finding a body by id | `java.util.HashMap` (`GravitySim.byId`) |
| The sequential update | `java.util.ArrayList` (`GravitySim.bodies`) |
| Disc brightness | a density matrix in `CosmicVoidPainter` |
| Dust motes, meteor sparks | `ParticleList` |
| Meteors, dust, gravity shift, arrivals, rift, light | `EventScheduler` |

This is Newtonian gravity with a softening length. The black hole is a very massive ordinary body. It is not general relativity, and the bright ring and the brighter approaching side are drawing rules, not physics. Dust motes are particles steered around the hole; they are not part of the N-body calculation.

Bodies that reach the hole are absorbed, bodies that leave the boundary are removed, heavy bodies can merge, and the population is refilled, so it stays bounded.

Events: `meteor`, `dust`, `gravity`, `arrival`, `rift`, `light`.

Portals: `hollow gate` to the forest; `rift` to the sky, sealed until the first rift event.

Own commands: `gravity bh|direct`, `theta <0.2-1.5>`, `benchmark`, `body <id>`, `body next`.

## The dream network

`universe.Universe` owns three things.

- **Graph.** `DreamGraph` stores one adjacency list per dream. Edges: sky–forest (open), forest–void (open), sky–void (sealed).
- **Stack.** `Universe.history` is an `IntStack` of the dreams left behind.
- **Worlds.** Each dream is built the first time it is entered and then kept.

Rules:

- `portal enter` pushes the current dream and moves along one open edge.
- `dream back` pops.
- `world <name>` finds the fewest-portal route with BFS and follows it, pushing every dream it passes through.
- Only the current dream is simulated. A dream on the stack is not updated, so it resumes exactly as it was left.
- When a rift event runs in the void, `Universe.poll` unlocks the sealed edge. After that the sky and the void are one portal apart.
- `seed`, `regenerate`, `reset`, `demo` and `quality` rebuild the whole universe and clear the stack.

The graph has three vertices, so its BFS is short. The forest's navigation grid shows the same algorithm on more than a thousand cells.

## Transitions

Travel plays a `Transition`, about 3.8 seconds long. The dream being left ripples and dissolves into motes that fall into its portal. The screen goes dark and the name of the next dream appears. The next dream then grows outward from its own portal. Everything is computed from the two frames. Enter skips it; `transitions off` or `--skip-transitions` disables it.

## Rules for every dream

1. Same seed, same size, same quality, same number of steps: same state and same picture.
2. The simulation never reads the clock and never touches the terminal.
3. The dream moves when nobody types anything.
4. Populations are bounded.
5. Every event goes through the priority queue, including ones typed by hand.
6. An inspector shows only what the running code actually holds.
