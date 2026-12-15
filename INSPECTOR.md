# LUCID - The DSA Inspector

The inspector is LUCID's teaching layer. It draws arrow labels, highlights and text panels over the running dream. Everything it shows is read from the live data structures at the moment of drawing.

- Source: `src/lucid/inspector/` (shared classes and the sky's inspectors), `src/lucid/inspector/forest/`, `src/lucid/inspector/cosmos/`.
- Commands: `src/lucid/engine/CommandProcessor.java`.
- Index of concepts: [DSA.md](DSA.md).
- Presentation notes, one file per concept: [docs/presentation/](docs/presentation/README.md).

## Three levels

| Level | How to reach it | What is drawn | Interface method |
|---|---|---|---|
| 1. Annotation | `inspect` | One short arrow label for each main concept of the current dream, for example `[QUEUE + BFS]`. No panel. | `ConceptInspector.annotate(overlay, false)` |
| 2. Detail | `show <concept>` or `inspect <concept>` | The concept is **focused**: a longer label with live values, a detailed overlay (links, shaded cells, markers) and a side panel. | `annotate(overlay, true)` and `describe(lines)` |
| Explanation | Type a label's number (or `explain <n\|concept>`) | A box beside the element the label points at, redrawn every frame: what the element is, what the structure or algorithm is doing to it right now, and why that makes it move, glow or stay still. | `ConceptInspector.explain(lines)` |
| 3. Laboratory | `demo <concept>` | The concept's algorithm is run one elementary operation at a time, under `lab` commands. The detail view follows the laboratory's state, and the panel gains a `LABORATORY` section. | `ConceptInspector.lab()` returning a `Lab` |

With no concept active and the help and telemetry panels hidden, `Inspector.isImmersive()` is true: `Inspector.render` returns at once and the UI layer stays empty. Only the dream is drawn.

There is no separate renderer for the inspector. The dream is painted exactly as it is without it. The inspector then draws on the UI layer (`Compositor.UI`, index 7, the last of the 8 layers), and `Engine.renderFrame` composites that one layer over the finished frame. The UI layer is cleared at the start of each frame, so turning the inspector off removes every annotation.

Every label carries a number, for example `[4 QUEUE + BFS]`. The number is the concept's position in this dream's inspector list (`Inspector.numberOf`), so it stays the same whether or not other concepts are shown.

A concept can be **active** (it gets a short label) or **focused** (label with values, overlay and panel). At most one concept is focused. At most one laboratory is open.

While a transition between dreams is playing, `Engine.renderFrame` returns before the inspector is drawn. The passage is shown without annotations.

## Commands

Type a command and press Enter. This section follows `CommandProcessor.execute`. Unknown commands and bad numbers never throw; they return a one-line message on the status row.

### Inspector

| Command | Aliases | Effect |
|---|---|---|
| `inspect` | `i`, `inspect all`, `inspect on` | Level 1. Every concept of this dream whose inspector has `overview()` true becomes active. Nothing is focused. Closes any laboratory. |
| `inspect <concept>` | `i <concept>` | Toggle. If the concept is not focused: make it active and focused, keeping the other active concepts. If it is already focused: hide it. |
| `show <concept>` | | Show exactly this concept, focused. All others are hidden. `show` with no word prints `usage: show <concept>`. |
| `inspect off` | `inspect none` | Hide everything and close any laboratory. Replies `immersive mode`. |
| `next` | `n` | Passed to the focused concept (or, if none is focused, the explained one): next bird, creature, tree, water region, firefly or body. If nothing is focused, or the focused concept has nothing to step through: `nothing to select here - focus a concept with 'inspect <name>' first`. |
| `<number>` | `explain <number>` | Open the live explanation box for the element that label number points at. Typing the same number again closes it. A number with no label gets `no label <n> here - this dream's labels are 1 to <N>`. |
| `explain <concept>` | `why <concept>` | The same, by concept word. Shows the concept's label if it was hidden. `explain off` closes the box. |
| `stats` | `telemetry` | Toggle the telemetry panel (top left). |
| `help [topic]` | `?` | Open a help panel. See "Help topics". |

A concept word that is unknown gets `unknown concept '<word>' - here: <the words this dream accepts>`. A concept that exists but is not used by the current dream gets `<word> is not used by this dream - see <dream>`.

### Laboratory

| Command | Aliases | Effect |
|---|---|---|
| `demo <concept>` | | Focus the concept (as `show` does), reset its laboratory and let it run. If the concept has no laboratory: `<word> has no step-by-step laboratory; showing its inspector`. |
| `lab step [n]` | `lab s [n]` | Pause the laboratory and perform n operations (1 to 100000, default 1). Replies `lab: <status>`. |
| `lab pause` | | Hold. |
| `lab run` | `lab resume` | Continue. If the algorithm had finished, it is reset first. |
| `lab reset` | | Start the algorithm again and stay paused. |
| `lab speed <n>` | | Operations per second, 0.5 to 2000. The default is 30. `lab speed` alone prints the current value. |
| `lab off` | `lab stop` | Close the laboratory. The concept stays focused. |
| (bare Enter) | | If a laboratory is open and not running: one `lab step`. |

**`demo` with no argument is a different command.** It ends the presentation walk and rebuilds the universe from the demonstration seed 829104.

### Time

| Command | Aliases | Effect |
|---|---|---|
| `pause` | `p` | Freeze the dream. The picture stays on screen. |
| `resume` | `r`, `play` | Continue. |
| `step [n]` | `s [n]` | Advance n simulation steps (1 to 600, default 1) and stay paused. |
| `speed <0.05-8>` | | Slow motion or fast forward. `speed` alone prints the current value. |
| (bare Enter) | | Checked in this order: during a presentation, a finished laboratory is closed and the walk goes to its next stop; else a laboratory that is open and not running takes one step; else a paused dream advances one step; else an active presentation goes to its next stop. |

One simulation step is 1/30 s of simulated time (`Simulation.DT`), whatever the speed setting. The laboratory has its own clock: it advances in real time even while the dream is paused.

### Dreams, portals, graph and stack

| Command | Aliases | Effect |
|---|---|---|
| `world <sky\|forest\|void>` | `w` | Travel to a dream along the BFS route through open portals. Each dream left on the way is pushed on the history stack. `world` alone says where you are. |
| `portal list` | `portal` | List this dream's portals and where they lead; sealed ones are marked. |
| `portal enter [name]` | | Step through one portal (one graph edge). Without a name: the first open portal that does not lead back where you came from. |
| `portal unlock` | | Open the sealed sky-void connection by hand. Not listed in the help panels. |
| `dream back` | `back` | Pop the history stack and return to that dream. |
| `dream route <world>` | | Run the BFS and print the route and its length in portals, without travelling. |
| `dream explore` | | Print the DFS order of the dreams reachable from here. Not listed in the help panels. |
| `dream map` | `dream graph` | Same as `show graph`. |
| `dream history` | `dream stack` | Same as `show stack`. |
| `dream list` | | List the dreams, marking the current one and the visited ones. Not listed in the help panels. |

### Dream-specific commands

Anything `CommandProcessor` does not recognise is offered to the current dream (`DreamWorld.command`).

| Dream | Command | Effect |
|---|---|---|
| Forest | `creature next`, `creature <n>` | Select the creature the BFS and DFS inspectors follow. |
| Void | `gravity bh` / `gravity direct` | Force method. Also accepted: `barnes-hut`, `barneshut`, `tree`; `brute`, `pairs`. |
| Void | `theta <0.2..1.5>` | Barnes-Hut opening angle. |
| Void | `benchmark` (`bench`) | Time direct summation against Barnes-Hut. The rows appear in the `quadtree` panel. |
| Void | `body <id>`, `body next` | Select a body through the id hash map. |

The sky has no commands of its own.

### Events, weather and set-up

| Command | Aliases | Effect |
|---|---|---|
| `event <name>` | | Schedule one of this dream's events now. It runs on the next step, through the priority queue. `event` alone lists the names. Sky: `meteor fog wind portal light`. Forest: `fireflies fog wind pulse migrate light portal`. Void: `meteor dust gravity arrival rift light`. |
| `weather fog` / `weather clear` | | Change the fog target. |
| `seed <n>` | | Rebuild every dream from seed n. `seed` alone prints the current seed. |
| `regenerate` | `regen` | A new seed derived from the current one. |
| `reset` | | Rebuild from the current seed. |
| `demo` | | Rebuild from seed 829104 and end the presentation walk. |
| `quality low\|balanced\|high` | | Workload preset. The universe is rebuilt from the same seed. |
| `transitions on\|off` | `transition` | Animated or instant travel between dreams. |
| `presentation start\|next\|back\|list\|stop` | `present`; `n`; `prev`, `previous`; `end` | The built-in walk. See [docs/presentation/README.md](docs/presentation/README.md). |
| `exit` | `quit`, `q` | Leave LUCID. |

Rebuilding (`seed`, `regenerate`, `reset`, `demo`, `quality`) clears the history stack, stays in the current dream, closes any laboratory, and keeps the inspector selection. Travelling to another dream also keeps the selection, except that concepts the new dream does not offer are dropped (`Inspector.setInspectors`).

### Help topics

| Command | Panel |
|---|---|
| `help` | The main command list (`CommandProcessor.HELP`). |
| `help concepts` (or `help inspect`) | The concepts this dream offers, and under "Elsewhere" the others with the dream that has them. Built from the installed inspectors at the moment of asking. |
| `help lab` (or `help demo`) | Laboratory commands and the list of laboratories per dream. |
| `help world` (or `help dream`) | This dream's title, its event names, its own commands and its portals. |
| `help show` (or `help presentation`, `help setup`) | Presentation and set-up commands. |

Any input closes the help panel. If that input is a command other than `help`, it is also executed.

## Which concepts each dream offers

"Overview" means the concept gets a label under plain `inspect`. The others must be asked for by name. The dream graph and dream stack inspectors are added to every dream by `Engine.installInspectors`.

### The Forgotten Sky

| Command word | Inspector class | Short label | Overview | Laboratory |
|---|---|---|---|---|
| `recursion` | `RecursionInspector` | `RECURSION` | yes | yes |
| `tree` | `SceneTreeInspector` | `SCENE TREE` | yes | no |
| `boids` | `BoidsInspector` | `BOIDS ALGORITHM` | yes | no |
| `spatial` | `SpatialHashInspector` | `SPATIAL HASH` | no | no |
| `particles` | `ParticleListInspector` | `LINKED LIST` | yes | no |
| `matrix` | `MatrixInspector` | `2D MATRIX` | yes | no |
| `events` | `EventQueueInspector` | `PRIORITY QUEUE` | yes | yes |
| `graph` | `DreamGraphInspector` | `DREAM GRAPH` | yes | yes |
| `stack` | `DreamStackInspector` | `DREAM STACK` | no | no |

### The Silent Forest

| Command word | Inspector class | Short label | Overview | Laboratory |
|---|---|---|---|---|
| `tree` | `forest.TreeInspector` | `RECURSIVE TREE` | yes | no |
| `bfs` | `forest.BfsInspector` | `QUEUE + BFS` | yes | yes |
| `dfs` | `forest.DfsInspector` | `STACK + DFS` | yes | yes |
| `floodfill` | `forest.FloodFillInspector` | `FLOOD FILL` | yes | yes |
| `particles` | `ParticleListInspector` | `LINKED LIST` | yes | no |
| `events` | `EventQueueInspector` | `PRIORITY QUEUE` | yes | yes |
| `recursion` | `forest.TreeRecursionInspector` | `RECURSION` | no | yes |
| `spatial` | `forest.FireflyHashInspector` | `SPATIAL HASH` | no | no |
| `matrix` | `forest.NavGridInspector` | `2D MATRIX` | no | no |
| `graph` | `DreamGraphInspector` | `DREAM GRAPH` | yes | yes |
| `stack` | `DreamStackInspector` | `DREAM STACK` | no | no |

### The Cosmic Void

| Command word | Inspector class | Short label | Overview | Laboratory |
|---|---|---|---|---|
| `quadtree` | `cosmos.QuadTreeInspector` | `QUADTREE` | yes | yes |
| `circularbuffer` | `cosmos.TrailInspector` | `CIRCULAR BUFFER` | yes | no |
| `hashmap` | `cosmos.BodyMapInspector` | `HASH MAP` | yes | no |
| `particles` | `ParticleListInspector` | `LINKED LIST` | yes | no |
| `matrix` | `cosmos.DensityMatrixInspector` | `2D MATRIX` | no | no |
| `events` | `EventQueueInspector` | `PRIORITY QUEUE` | yes | yes |
| `graph` | `DreamGraphInspector` | `DREAM GRAPH` | yes | yes |
| `stack` | `DreamStackInspector` | `DREAM STACK` | no | no |

So plain `inspect` requests 7 labels in the sky, 7 in the forest and 6 in the void. A label is drawn only if its anchor is on screen and a free position is found, so fewer may appear in a given frame.

Aliases for the command words are listed in [DSA.md](DSA.md). Three are easy to get wrong: `hash` and `map` mean `hashmap` (not `spatial`); `queue` means `bfs` (not `events`); `stack` means the dream history (not `dfs`).

## The laboratory

### The `Lab` interface

`src/lucid/inspector/Lab.java`:

| Method | Meaning |
|---|---|
| `reset()` | Start the algorithm again from the beginning, on the current state of the dream. |
| `step()` | Perform one elementary operation. Returns false if the algorithm had already finished. |
| `finished()` | True when there is nothing left to do. |
| `operations()` | Elementary operations since the last reset. |
| `status()` | One line saying where the algorithm is now. |

An inspector offers a laboratory by returning it from `ConceptInspector.lab()`. `labMode(boolean)` tells the inspector when its laboratory is opened or closed, so that `annotate` and `describe` can show the laboratory's state instead of the dream's.

### How `Inspector` drives it

- `demo(concept)` calls `only(concept)`, `labMode(true)`, `lab.reset()`, and sets the laboratory running.
- `Inspector.update(realSeconds)` is called once per frame by the engine. While the laboratory is running it performs `realSeconds * labRate` steps (fractions carry over), at most 4000 per frame. When `step()` returns false the laboratory stops running.
- `labStep(n)` pauses the laboratory and calls `step()` up to n times.
- When the focused concept is the laboratory's concept, the panel gets three extra lines: `LABORATORY  running 30/s` (or `paused`, or `finished`), `Operations <n>`, and the status line.
- The laboratory is closed by `lab off`, `inspect`, `inspect off`, by focusing a different concept, and whenever the inspectors are replaced (travel or rebuild).

### What each laboratory steps

| Dream | `demo` word | One step is | What it runs on |
|---|---|---|---|
| Sky | `recursion` | One more recursion depth of the mountain ridge | The finished `heights[]` array, read back through `MidpointDisplacement.approximate`. The recursive function is not called again. |
| Forest | `recursion` | One recorded call of `RecursiveTree.grow` | The selected tree's `nodes` list, which is in call order. A replay; no new tree is grown. |
| Forest | `bfs` | One dequeue of `GridBfs.step()` | The inspector's own `GridBfs` on the dream's navigation grid, from the followed creature to the farther gate. |
| Forest | `dfs` | One push or pop of `GridDfs.step()` | The inspector's own `GridDfs` on the full navigation grid, from the followed creature's cell. |
| Forest | `floodfill` | One cell of `FloodFill.step()` | A new `FloodFill` over the dream's water mask, from the selected region's seed. |
| Void | `quadtree` | One `QuadTree.insert` | A private `QuadTree` and a frozen copy of the body positions (`GravitySim.snapshot`). |
| all | `events` | One `BinaryMinHeap.pop()` | A private copy of the pending events. The dream's queue is untouched and nothing happens in the scene. |
| all | `graph` | One dequeue of `DreamGraph.GraphSearch.step()` | The real dream graph, from the current dream to the dream the most portals away. |

The `bfs`, `dfs`, `floodfill`, `quadtree`, `events` and `graph` laboratories step their own instance of the class the dream uses. The two `recursion` laboratories replay recorded results, as the table says. The comment in `Lab.java` and the `help lab` panel say exactly this.

Laboratories do not change the dream. The tests `laboratories` (UniverseTests), `labsArePure` (ForestTests) and `quadTreeLab` (VoidTests) check that stepping a laboratory leaves the dream unchanged.

## The dream graph and dream stack inspectors

Both take the `Universe`, not a dream, and both are installed in every dream.

**`DreamGraphInspector`** (`graph`):

- Label: anchored just above this dream's first open portal (the first portal of all if none is open). Focused text: `DREAM GRAPH  edge to <dream>`.
- Panel: `Vertices 3   edges 3   (adjacency lists)`, then one line per vertex showing its adjacency list in stored order. `●` marks the current dream, `○` a visited one, `·` one not yet visited. A neighbour in parentheses is reached by a sealed edge.
- After `dream route <world>` or `world <name>`, the panel shows the last BFS route under `Last route (BFS, fewest portals)`.
- Laboratory: a `GraphSearch` from the current dream to the farthest dream (found by running `shortestPath` to each vertex). The panel shows `Expanded`, `Queue` and `Route`. With three vertices it finishes in two or three steps. The panel points to the forest for BFS on a large graph.

**`DreamStackInspector`** (`stack`):

- Focused label: `DREAM STACK  top: <dream>` or `DREAM STACK  empty`.
- Panel: `Now dreaming`, `Stack size` with the deepest size reached, `Pushes so far`, and the stack drawn as a box with the newest entry first, marked `← top`. At most six entries are listed; the rest are summarised.
- It has no laboratory. The operations are the travel commands themselves: `portal enter` pushes, `dream back` pops.
- It is not part of the overview. `show stack`, `dream history` or `dream stack` opens it.

## How annotation works

| Class | Role |
|---|---|
| `ConceptInspector` (interface) | One implementation per concept per dream. `concept()`, `annotate(Overlay, focused)`, `describe(List<String>)`, and the optional `next()`, `overview()`, `lab()`, `labMode(boolean)`. |
| `Overlay` | The drawing surface handed to `annotate`. It wraps the UI layer and collects label requests. |
| `Inspector` | Holds the active set, the focus and the laboratory state; calls the inspectors; draws the panels; lays out the labels. |
| `InspectorFactory`, `InspectorProvider` | Build the list of inspectors for a dream. |

### What an inspector can draw (`Overlay`)

| Method | Effect |
|---|---|
| `label(concept, x, y, text)` | Requests an arrow label pointing at cell (x, y). It is only recorded here; `Inspector` positions it later. |
| `highlight(x, y, bgColor)` | Changes a cell's background and leaves the scene's character visible. |
| `mark(x, y, ch, color)` | Draws a character over the scene and keeps the scene's background. |
| `text(x, y, s, fg, bg)` | Draws opaque text. |
| `link(x0, y0, x1, y1, ch, color)` | Dotted connector between two cells. |

### One inspector frame (`Inspector.render`)

1. **Annotate.** For every active concept, in the order the inspectors were installed, `annotate(overlay, focused)` is called. Highlights are drawn on the UI layer straight away. Labels are only registered. The first label registered by the focused concept is remembered as the focus label.
2. **Panels.** The telemetry panel (if on) is drawn at the top left. The focused concept's `describe` fills the panel lines, the laboratory lines are appended if its laboratory is open, and the panel is drawn. The help panel (if on) is drawn in the centre. Each panel's rectangle is added to the `occupied` list.
3. **Labels.** The explained concept's label is placed first, then the focus label, so they get the best positions. Then the others are placed in order. Each label is drawn as `[<number> <text>]`.
4. **Explanation box.** Drawn right after the explained label and before the other labels, so they are placed around it. If a concept is explained, its `explain(lines)` is called and the lines are word-wrapped to the box (`Inspector.wrap`, 46 characters inside a 50-wide box). The box is placed beside the element: right of it, then left, below, above, then the top or bottom rows on either side, taking the first spot that neither covers the element nor overlaps a panel or label. A dotted leader joins the element to the box and the element is bracketed in cyan. If `explain` returns false the box says the element is not available at this moment.

### Writing an explanation

`explain(List<String> lines)` describes the one element the concept's label points at, the same element `annotate` labels, and it must follow `next`. Lines are sentences; the box wraps them. Start with a `#CONCEPT  ->  element` heading. Then say what the element is, what the structure is doing to it this step, and why that produces what is on screen. Read every number from the running objects. If the element does not move (a mountain, a water region), say so and say why. Keep it to about 15 wrapped lines so it fits beside the element at 120x28.

### Label placement (`Inspector.place`)

A label is drawn as `[TEXT]` with a vertical stem `│` and an arrowhead next to the anchor cell.

```
   [LINKED LIST]          label, centred on the anchor column (clamped to the screen)
         │                stem: 1 to 4 cells
         ▼                arrowhead, directly above the anchor
         *                anchor cell (the thing being explained)
```

- If the anchor cell is off screen, the label is not drawn.
- Eight candidates are numbered k = 0 to 7. Even k puts the label above the anchor, odd k below. The stem length is `1 + k / 2`. So the order is: above with stem 1, below with stem 1, above with stem 2, and so on up to stem 4. Below the anchor the arrowhead is `▲`.
- **Jitter avoidance.** The candidate used for this concept on the previous frame is stored in `lastPlacement` and is tried first, before the eight in order. A label following a moving bird or body stays on the same side until that side stops fitting.
- A candidate is rejected if the label row or the arrow row would be off screen, or if its rectangle (label, stem and arrow, with one column of margin on each side) intersects any rectangle in `occupied`: the panels and the labels already placed this frame.
- The first candidate that fits is drawn and its rectangle is added to `occupied`.
- If none fits, the label is not drawn in that frame. This is why the overview can show fewer labels than there are concepts.

`lastPlacement` is cleared when the inspectors are replaced.

### Panel side and size

The concept panel should not cover the thing it describes. `Inspector.render` looks at the focus label's anchor column:

- right of 56% of the width: the panel goes on the left;
- left of 44% of the width: the panel goes on the right;
- in between: the panel stays where it was, which stops it flipping back and forth.

If the telemetry panel is showing it occupies the top left, so the concept panel is always on the right.

The concept panel is at most 46 columns wide, the telemetry panel 34 and the help panel 60. A panel is as wide as its longest line plus 4, within that limit and never less than 20. A line that does not fit is cut and ends with `…`. A panel is never taller than the screen; lines that do not fit at the bottom are dropped.

### Panel line markup

`describe` appends plain strings. The first character of a line may select a colour; it is removed before drawing (`Inspector.drawPanel`).

| First character | Meaning | Drawn in |
|---|---|---|
| `#` | Heading | `Palette.UI_ACCENT` |
| `~` | Secondary text (notes, hints) | `Palette.UI_DIM` |
| anything else | Normal line | `Palette.UI_TEXT` |

An empty string gives a blank line. Some inspectors also use `#` to highlight the current item, for example the visited node in the scene tree and the top of the dream stack.

## The telemetry panel

`stats` toggles it. `Engine.buildStats` fills it each frame:

- `Dream`, `Quality`
- `FPS` against the target; `Frame time`, split into `simulate`, `paint+comp`, `diff+output`
- `Bytes sent` per frame; `Cells redrawn` out of the total
- `Sim steps` and simulated time; `Particles`; `Entities`; `Events queued`
- lines added by the current dream (`DreamWorld.describeStats`): for example birds and hash queries in the sky; trees, BFS searches and water regions in the forest; bodies, quadtree size, interactions per step and map lookups in the void
- `Heap in use`; the seed

The timings come from `System.nanoTime()` in the engine. The counts are counters kept by the structures themselves.

## The rule: only live values

An inspector may display only what it reads from the running objects at the moment of drawing. The interface comment in `ConceptInspector.java` states it.

In practice:

- The shared inspectors (`ParticleListInspector`, `EventQueueInspector`) take a `DreamWorld` and read `world.particles()` and `world.events()`, so one class serves all three dreams.
- The other inspectors hold their own dream (`ForgottenSky`, `SilentForest` or `CosmicVoid`) and read its real objects, for example `world.flock.hash`, `world.grid`, `world.waterFill`, `world.sim.tree`, `world.sim.byId`.
- Numbers in panels are counters kept by the structures: `ParticleList.insertions()`, `SpatialHash.longestChain()`, `EventScheduler.executed()`, `IntStack.deepest()`, `QuadTree.nodeCount()`, `CircularBuffer.overwritten()`.
- Fixed explanatory text (complexity notes, the `subdivide` pseudocode in the sky's recursion panel) is commentary, not data.
- Benchmark timings are shown only after `benchmark` has been typed. Until then the quadtree panel says so; it never shows a stored figure.

Tests: `inspectorConcepts` (LucidTests) for the sky, `inspectorsDraw` (ForestTests), `inspectorsWork` (VoidTests) and `conceptsPerWorld` (UniverseTests).

## Adding an inspector for a new concept

1. **Add a `Concept` constant** in `src/lucid/inspector/Concept.java`: the command word, the on-screen label and the "home" text used in the "not used by this dream" message. Add any aliases to the `switch` in `Concept.fromCommand`. `inspect`, `show` and `demo` then accept the word.
2. **Implement `ConceptInspector`** in the package of the dream that uses the structure (`lucid.inspector` for the sky and for shared inspectors, `lucid.inspector.forest`, `lucid.inspector.cosmos`):
   - `concept()` returns the constant.
   - `annotate(Overlay o, boolean focused)` calls `o.label(...)` once with the anchor cell: the short label when not focused, a label with live values when focused. When focused it also draws highlights, marks and links.
   - `describe(List<String> lines)` appends the panel lines. Start with a `#... INSPECTOR` heading. Read every number from the live structure.
   - `explain(List<String> lines)` explains the labelled element live (see "Writing an explanation"). The test `every concept of every dream explains its element live` requires it.
   - Override `next()` if there are several items to step through; return a message, or null if there is nothing to select.
   - Override `overview()` to return false if the concept should not appear under plain `inspect`.
3. **Optional: add a laboratory.** Implement `Lab` (often as a nested class), return it from `lab()`, and use `labMode(boolean)` to switch what `annotate` and `describe` show. Give the laboratory its own instance of the algorithm and its own copy of any data it changes, so that stepping it cannot alter the dream.
4. **Register it.**
   - Sky: add a line to the `ForgottenSky` branch of `InspectorFactory.forWorld`.
   - Forest: add it to the list in `ForestInspectors.create`.
   - Void: add it to the list in `VoidInspectors.create`.
   - A new dream: write an `InspectorProvider` for it and add a branch for its id in `InspectorFactory.forWorld`.
   - Something that belongs to the universe, not to one dream: add it in `Engine.installInspectors`, next to the graph and stack inspectors.

   The order of the list is the order of `help concepts` and the order in which labels are placed.
5. **Help text.** `help concepts` is generated from the installed inspectors and needs no change. The list of laboratories at the bottom of `CommandProcessor.HELP_LAB` is written by hand; update it if a laboratory was added.
6. **Documents.** Add the concept to the tables in [DSA.md](DSA.md) and in this file, and write its file in [docs/presentation/](docs/presentation/README.md).
7. **Run `build.bat` and `test.bat`.** `conceptsPerWorld` checks which concepts each dream offers, and the per-dream inspector tests check that every inspector draws a label and a panel. Extend them for the new concept.

The dream classes do not import the inspector package. `InspectorFactory` and the two provider classes are the only places that connect a dream to its inspectors. The sky's inspectors are created directly in `InspectorFactory.forWorld`; only the forest and the void have an `InspectorProvider` class.

## Presenting with the inspector

- The built-in walk is `presentation start`: 23 stops across the three dreams. The stops, the commands each one runs and the things to watch for are in [docs/presentation/README.md](docs/presentation/README.md).
- For a single concept, each file in [docs/presentation/](docs/presentation/README.md) has a "Terminal commands to show it" section with the exact commands.
- If something goes wrong during a talk: `help` shows the command list, `inspect off` clears the screen, `lab off` closes a laboratory, `resume` followed by `speed 1` restores normal playback, and `demo` rebuilds the known universe from seed 829104.
