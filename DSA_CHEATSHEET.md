# LUCID — DSA Cheat Sheet

Every data structure and algorithm in LUCID: which dream it is in, what it does on screen, where the code is, and what to type to show it.

Type commands at the `›` prompt and press **Enter**. Inside LUCID, `show commands` shows this cheat sheet page by page (Enter turns the page, any other command closes it; `commands 3` jumps to page 3). Full detail for each concept is in [docs/presentation/](docs/presentation/README.md).

---

## 1. At a glance

| # | Data structure / algorithm | Sky | Forest | Void | Show it with |
|---|---|:-:|:-:|:-:|---|
| 1 | 2D matrix | ✔ | ✔ | ✔ | `show matrix` |
| 2 | Linked list | ✔ | ✔ | ✔ | `show particles` |
| 3 | Tree (n-ary) | ✔ | ✔ | | `show tree` |
| 4 | Recursion | ✔ | ✔ | | `demo recursion` |
| 5 | Queue + BFS | | ✔ | | `demo bfs` |
| 6 | Stack + DFS | | ✔ | | `demo dfs` |
| 7 | Flood fill | | ✔ | | `demo floodfill` |
| 8 | Priority queue (binary min-heap) | ✔ | ✔ | ✔ | `demo events` |
| 9 | Spatial hash | ✔ | ✔ | | `show spatial` |
| 10 | Boids (flocking) | ✔ | | | `show boids` |
| 11 | Quadtree + Barnes-Hut | | | ✔ | `demo quadtree`, `benchmark` |
| 12 | Circular buffer | | | ✔ | `show circularbuffer` |
| 13 | Hash map | | | ✔ | `show hashmap` |
| 14 | Graph + BFS route + DFS order | ✔ | ✔ | ✔ | `show graph`, `dream route void` |
| 15 | Stack (dream history) | ✔ | ✔ | ✔ | `show stack` |

If you ask for a concept the current dream does not use, LUCID says which dream has it. For example, `show bfs` in the sky answers that BFS lives in The Silent Forest.

---

## 2. What is used where

### Dream I — The Forgotten Sky  (`world sky`)

| DSA | What it does on screen | Code |
|---|---|---|
| 2D matrix | The whole picture is grids of cells; the lake is a mirrored copy of the sky matrix | `rendering/Layer`, `FrameBuffer`, `physics/WaterSurface` |
| Linked list | Every mote of stardust, dust, firefly, fog, meteor and falling crumb is a node | `structures/ParticleList`, `particles/ParticleSystem` |
| Tree | Island → temple → columns, chains, lamps; drawn by pre-order traversal | `structures/SceneNode`, `generation/IslandGenerator` |
| Recursion | Midpoint displacement builds the three mountain ranges | `algorithms/MidpointDisplacement` |
| Boids | The flock of birds: separation, alignment, cohesion | `algorithms/Boids`, `entities/Flock` |
| Spatial hash | Each bird finds its neighbours without checking every bird | `structures/SpatialHash` |
| Priority queue | Meteor showers, fog, wind, portal and moonlight happen in time order | `structures/BinaryMinHeap`, `events/EventScheduler` |

### Dream II — The Silent Forest  (`world forest`)

| DSA | What it does on screen | Code |
|---|---|---|
| Tree | Every tree is real `BranchNode` objects: trunk → limbs → twigs | `structures/BranchNode`, `world/forest/ForestTree` |
| Recursion | `grow()` calls itself once per branch; `pose()` sways branches in the wind | `algorithms/RecursiveTree` |
| 2D matrix | The forest floor is a navigation grid: walkable, blocked, water | `structures/NavGrid` |
| Queue + BFS | A creature finds the shortest path to a mushroom, pond or portal | `algorithms/GridBfs`, `structures/IntQueue` |
| Stack + DFS | Creatures explore; generation finds which floor areas connect | `algorithms/GridDfs`, `structures/IntStack` |
| Flood fill | Labels connected water: the river (touches both edges) vs ponds | `algorithms/FloodFill` |
| Spatial hash | Hundreds of fireflies keep apart from each other | `structures/SpatialHash` |
| Linked list | The fireflies themselves | `structures/ParticleList` |
| Priority queue | Firefly emergence, fog, wind, glow pulse, migration, light, gate | `structures/BinaryMinHeap` |

### Dream III — The Cosmic Void  (`world void`)

| DSA | What it does on screen | Code |
|---|---|---|
| Quadtree | Space is split into squares until each holds one body; rebuilt every step | `structures/QuadTree` |
| Barnes-Hut | Distant groups of bodies count as one mass, so gravity is affordable | `algorithms/BarnesHut` (all-pairs: `algorithms/Gravity`) |
| Circular buffer | Each orbit's fading trail: the last 96 positions, oldest overwritten | `structures/CircularBuffer` |
| Hash map | Find one body among hundreds by its id number (`body 2`) | `java.util.HashMap` in `world/cosmos/GravitySim` |
| Array list | All bodies, updated in sequence each step | `java.util.ArrayList` in `world/cosmos/GravitySim` |
| 2D matrix | Density of bodies per cell sets the disc's brightness | `world/cosmos/CosmicVoidPainter` |
| Linked list | Dust motes and meteor sparks | `structures/ParticleList` |
| Priority queue | Meteors, dust, gravity shift, arrivals, rift, light | `structures/BinaryMinHeap` |

### The dream network  (every dream)

| DSA | What it does | Code |
|---|---|---|
| Graph (adjacency list) | Dreams are vertices, portals are edges. Sky–forest and forest–void are open; sky–void is sealed until a rift opens it | `universe/DreamGraph` |
| BFS | `world void` from the sky finds the route with the fewest portals | `DreamGraph.GraphSearch`, `shortestPath` |
| DFS | `dream explore` lists every dream reachable from here | `DreamGraph.depthFirstOrder` |
| Stack | Entering a portal pushes the dream you leave; `dream back` pops it, and that dream resumes exactly as it was | `universe/Universe.history` (`IntStack`) |

Everything above is written by hand except `HashMap` and `ArrayList` in the void, which are Java's library classes and are used on purpose.

---

## 3. Commands

### Inspector: show the DSA

| Type | What happens |
|---|---|
| `inspect` | Label this dream's main structures on screen |
| `inspect <concept>` | Add or remove one concept's detail panel |
| `show <concept>` | Show only that one concept |
| `inspect off` | Back to the clean scene |
| a label's **number**, e.g. `3` | A box opens beside that element explaining, live, what the structure is doing to it and why it moves. Type the number again to close. |
| `explain bfs` / `explain off` | The same by name / close the box |
| `next` | Pick the next bird / tree / creature / water region / body (after `show <concept>` or `explain`) |
| `stats` | Live measured numbers: fps, timings, counts |

Concept words: `matrix` `particles` `tree` `recursion` `boids` `spatial` `events` `bfs` `dfs` `floodfill` `quadtree` `circularbuffer` `hashmap` `graph` `stack`

Short forms: `list` = particles, `heap` or `pq` = events, `flood` = floodfill, `ring` / `buffer` / `trail` = circularbuffer, `network` = graph, `history` = stack.
Watch out: `queue` opens **BFS**, `hash` / `map` open the **hash map** (the spatial hash is `spatial`), and `stack` is the **dream history** (grid DFS is `dfs`).

### Laboratory: run an algorithm step by step

| Type | What happens |
|---|---|
| `demo <concept>` | Open the lab for that algorithm (it starts running) |
| `lab pause` / `lab run` | Hold / continue |
| `lab step` or just **Enter** | One operation (Enter works when the lab is paused) |
| `lab step 50` | Fifty operations |
| `lab speed 5` | Five operations per second (0.5 to 2000) |
| `lab reset` | Start the algorithm again |
| `lab off` | Close the lab |

Labs available:

| Dream | `demo …` |
|---|---|
| Sky | `recursion`, `events`, `graph` |
| Forest | `bfs`, `dfs`, `floodfill`, `recursion`, `events`, `graph` |
| Void | `quadtree`, `events`, `graph` |

A lab works on its own copy, so the dream itself is not changed. The two recursion labs replay the steps the recursion took.

### Travel between dreams

| Type | What happens |
|---|---|
| `world sky` / `world forest` / `world void` | Travel there along the BFS route |
| `portal list` | This dream's portals and where they go |
| `portal enter` / `portal enter void` | Step through a portal |
| `dream back` | Pop the history stack |
| `dream route void` | Show the BFS route without travelling |
| `dream explore` | DFS order from here |
| `dream map` | Show the graph inspector |
| `dream history` | Show the stack inspector |
| **Enter** during a transition | Skip it |
| `transitions off` | Travel instantly |

### Events (go through the priority queue)

| Dream | `event …` |
|---|---|
| Sky | `meteor`, `fog`, `wind`, `portal`, `light` |
| Forest | `fireflies`, `fog`, `wind`, `pulse`, `migrate`, `light`, `portal` |
| Void | `meteor`, `dust`, `gravity`, `arrival`, `rift`, `light` |

Also `weather fog` and `weather clear`. In the void, `event rift` opens the sealed sky–void portal.

### Dream-specific

| Dream | Type | What happens |
|---|---|---|
| Forest | `creature next` / `creature 2` | Select a creature to follow |
| Void | `gravity direct` / `gravity bh` | All-pairs gravity vs Barnes-Hut |
| Void | `theta 0.3` … `theta 1.2` | Barnes-Hut accuracy vs speed (0.2–1.5) |
| Void | `benchmark` | Time both methods now (about half a second) |
| Void | `body 2` / `body next` | Find a body by its id number through the hash map |

### Time and set-up

| Type | What happens |
|---|---|
| `pause` / `resume` | Freeze / continue the dream |
| `step` / `step 10` | Advance frames while paused (Enter repeats) |
| `speed 0.25` … `speed 4` | Slow motion / fast forward |
| `quality low` / `balanced` / `high` | Fewer or more particles and bodies |
| `seed 42` / `regenerate` / `reset` | Rebuild the universe |
| `demo` (no word) | Back to the demonstration seed 829104 |
| `help`, `help concepts`, `help lab`, `help world` | Help panels |
| `show commands` (or `commands`, `cheatsheet`) | This cheat sheet inside LUCID, 6 pages; Enter turns the page |
| `exit` | Quit |

### Presentation mode

| Type | What happens |
|---|---|
| `presentation start` | Begin the 23-stop guided walk through all three dreams |
| **Enter** | Next stop (if a lab finished, Enter closes it and moves on) |
| `presentation back` / `list` / `stop` | Previous stop / list stops / end |

---

## 4. Ready-made demo sequences

**Sky (about 2 minutes)**
```
inspect
show particles
show tree
demo recursion
show boids
show events
event meteor
show graph
dream route void
```

**Forest**
```
world forest
inspect
show tree
demo bfs
lab off
demo dfs
lab off
demo floodfill
next
lab off
show stack
```

**Void**
```
world void
inspect
demo quadtree
lab off
show quadtree
benchmark
gravity direct
gravity bh
show circularbuffer
show hashmap
body next
dream back
```

---

## 5. Starting LUCID

From the project folder in Windows Terminal or PowerShell:

```
.\build.bat
.\run.bat
.\run.bat --world forest
.\run.bat --world void --quality high
.\run.bat --skip-intro --run "presentation start"
.\run.bat --size 120x30
```

Maximise the window first. LUCID reads the size once at start.
