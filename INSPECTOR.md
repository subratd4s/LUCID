# LUCID - The DSA Inspector

The inspector is LUCID's teaching layer. It draws arrow labels, highlights and text panels over the running scene, and everything it shows is read from the live data structures at the moment of drawing.

Source: `src/lucid/inspector/`. Commands: `src/lucid/engine/CommandProcessor.java`. The index of concepts is in `DSA.md`; each concept has a detail file in `docs/dsa/`.

## Two modes

| Mode | When | What is drawn |
|---|---|---|
| Immersive Mode | No concept is active, and the help and telemetry panels are hidden (`Inspector.isImmersive()`). | Only the dream. `Inspector.render` returns immediately and the UI layer stays empty. |
| DSA Inspector Mode | At least one concept is active (or `stats` / `help` is showing). | Labels, highlights and panels on the UI layer, which is composited on top of the scene. |

There is no separate renderer for the inspector. The scene is painted exactly as in Immersive Mode. The inspector then draws on layer 8 (`Compositor.UI`), and `Engine.renderFrame` composites that one layer over the finished frame. Turning the inspector off removes every annotation, because the UI layer is cleared at the start of each frame.

A concept can be **active** (it gets a short arrow label) or **focused** (it also gets its detailed overlay and its side panel). At most one concept is focused.

## Commands

Type a command and press Enter. This list follows `CommandProcessor.HELP`; the aliases are from `CommandProcessor.execute`.

| Command | Aliases | Effect |
|---|---|---|
| `inspect` | `i`, `inspect all`, `inspect on` | Overview: every concept becomes active and gets a short label. Nothing is focused, so no concept panel is shown. |
| `inspect <concept>` | `i <concept>` | Concept is one of `matrix`, `particles`, `tree`, `recursion`, `boids`, `spatial`, `events`. Makes it active and focused: detailed overlay plus panel. Typing the same command again while it is focused hides it. |
| `inspect off` | `inspect none` | Back to Immersive Mode. |
| `next` | `n` | Follow the next bird. Works when `boids` or `spatial` is focused. Otherwise it replies `nothing to advance - focus boids or spatial first`. |
| `stats` | `telemetry` | Toggle the telemetry panel (top left). All values are measured. |
| `pause` | `p` | Freeze the simulation. The picture stays on screen. |
| `resume` | `r`, `play` | Continue. |
| `step [n]` | `s [n]` | Advance n simulation steps (1 to 600, default 1) and stay paused. Pressing Enter alone while paused also steps once. |
| `speed <0.05-8>` | - | Slow motion or fast forward. `speed` with no number prints the current speed. |
| `event <name>` | - | Schedule `meteor`, `fog`, `wind`, `portal` or `light` now. It runs on the next step. |
| `weather fog` / `weather clear` | - | Change the fog target. |
| `seed <n>` | - | Rebuild the dream from seed n. `seed` alone prints the current seed. |
| `regenerate` | `regen` | A new seed derived from the current one. |
| `demo` | - | Restore the demonstration seed 829104. |
| `help` | `?` | Toggle the command panel. Any input closes it. |
| `exit` | `quit`, `q` | Leave LUCID. |

Notes on behaviour:

- `inspect <concept>` adds to what is already active. After `inspect`, typing `inspect boids` focuses boids and the other six keep their short labels. For a clean view of one concept, type `inspect off` first.
- Rebuilding the world (`seed`, `regenerate`, `demo`) keeps the current inspector selection. New inspectors are created for the new world.
- One simulation step is 1/30 s of simulated time (`Simulation.DT`), whatever the speed setting.
- Unknown commands and bad numbers never throw. They return a one-line message in the status row.

## How annotation works

Three classes cooperate.

| Class | Role |
|---|---|
| `ConceptInspector` (interface) | One implementation per concept. `annotate(Overlay, focused)` registers a label and draws highlights. `describe(List<String>)` appends the panel text. `next()` optionally advances to another item. |
| `Overlay` | The drawing surface handed to `annotate`. It wraps the UI layer and collects label requests. |
| `Inspector` | Holds the active set and the focus, calls the inspectors, draws the panels, and lays out the labels. |

### What an inspector can draw (`Overlay`)

| Method | Effect |
|---|---|
| `label(concept, x, y, text)` | Requests an arrow label pointing at cell (x, y). It is only recorded here; `Inspector` positions it later. |
| `highlight(x, y, bgColor)` | Changes a cell's background and leaves the scene's character visible. |
| `mark(x, y, ch, color)` | Draws a character over the scene and keeps the scene's background. |
| `text(x, y, s, fg, bg)` | Draws opaque text. |
| `link(x0, y0, x1, y1, ch, color)` | Dotted connector between two cells, drawn with `Bresenham.line`. Every second cell is drawn and the two end cells are left untouched. |

### One inspector frame (`Inspector.render`)

1. **Annotate.** For every active concept, `annotate(overlay, focused)` is called. Highlights are drawn on the UI layer straight away. The label is only registered. The first label registered by the focused concept is remembered as the focus label.
2. **Panels.** The telemetry panel (if on) is drawn at the top left. The focused concept's `describe` fills the panel lines and the panel is drawn. The help panel (if on) is drawn in the centre. Each panel's rectangle is added to the `occupied` list.
3. **Labels.** The focus label is placed first so it gets the best position. Then the others are placed.

### Label placement (`Inspector.place`)

A label is drawn as `[TEXT]`, with a vertical stem `│` and an arrowhead next to the anchor cell.

```
   [LINKED LIST]          label, centred on the anchor column (clamped to the screen)
         │                stem: 1 to 4 cells
         ▼                arrowhead, directly above the anchor
         *                anchor cell (the thing being explained)
```

- Eight candidate positions are tried in order: above with stem 1, below with stem 1, above with stem 2, below with stem 2, and so on up to stem 4. When the label is below, the arrowhead is `▲`.
- A candidate is rejected if it would leave the screen or if its rectangle intersects any rectangle in `occupied` (panels and labels already placed this frame).
- The first candidate that fits is drawn, and its rectangle is added to `occupied`.
- **Jitter avoidance.** The candidate that was used for this concept on the previous frame is stored in `lastPlacement` and is tried before all others. A label that follows a moving bird therefore stays on the same side until that side stops fitting.
- If the anchor is off screen, or none of the candidates fit, the label is not drawn in that frame.

### Panel side selection

The concept panel should not cover the thing it describes. `Inspector.render` looks at the focus label's column:

- anchor right of 56% of the width: the panel goes on the left;
- anchor left of 44% of the width: the panel goes on the right;
- in between: the panel stays where it was (this stops it flipping back and forth).

If the telemetry panel is showing, it occupies the top left, so the concept panel is always on the right.

Panels are at most 46 columns wide (telemetry 34, help 60). A line that does not fit is cut and ends with `…`. A panel is never taller than the screen.

## What each concept shows

Taken from the inspector classes. "Overlay" is drawn only when the concept is focused. The short label (the concept name alone, for example `[SCENE TREE]`) is drawn whenever the concept is active.

| Command | Inspector class | Label anchor | Focused label text | Overlay (focused) | Panel contents |
|---|---|---|---|---|---|
| `inspect matrix` | `MatrixInspector` | One water cell in the middle water row, in a column that wanders slowly around the moon's reflection | `2D MATRIX  reflection[r][c]` | The water cell and the scene cell it mirrors are highlighted and bracketed `[ ]`, joined by a dotted link | Frame buffer size and cell count; matrices per cell; layer count; redrawn cells last frame; `reflection` dimensions; the probed element as `reflection[r][c] = scene[sy][sx]`, with mirror row, wave shift, scene colour and lake colour |
| `inspect particles` | `ParticleListInspector` | The first on-screen node that is not a fog patch | `LINKED LIST  <id> <type>` | The first six on-screen nodes numbered 1 to 6 and joined by dotted links in list order | The chain from `head` through the first six nodes to `null` (tail), each with id, type and position; active nodes out of 640; insertions; removals; free-list nodes; count per particle type |
| `inspect tree` | `SceneTreeInspector` | Top centre of the temple island's bounding box | `SCENE TREE  visiting: <node>` | The visited node and its whole subtree are shaded. The cursor advances in pre-order with simulation time | The temple island's tree, indented by depth, with child counts and a `▸` on the visited node (as many lines as the screen height allows, at least 6); nodes and height of the subtree; nodes and islands in the whole world; visited node's depth, local position and world position |
| `inspect recursion` | `RecursionInspector` | Highest peak of the far mountain range | `RECURSION  depth d = 2^d segments` | The far ridge as it was at depth d (dots) and the sample points that exist at that depth (rings). Depth advances every 1.6 s of simulation time and wraps | Pseudocode of `subdivide`; depth shown; segments; offset at this depth; roughness; samples; recursive calls; deepest call |
| `inspect boids` | `BoidsInspector` | The followed bird | `BOIDS ALGORITHM  bird #k, n neighbours` | Followed bird highlighted; dotted link to each neighbour, neighbours highlighted; an arrow glyph three units ahead along the velocity | Bird id of total; position; velocity and speed; neighbour count and perception radius; separation, alignment and cohesion vectors with their weights; acceleration; speed limits; max force |
| `inspect spatial` | `SpatialHashInspector` | Top-left corner of the followed bird's grid cell | `SPATIAL HASH  cell (cx,cy) → bucket b` | `┼` at every grid corner over the sky; bird count beside each occupied cell; shaded block over the cells searched for the followed bird | Cell size; bucket count; items; buckets in use; longest chain; last step's queries, candidates tested, true neighbours, brute-force pair count and work avoided; the key and bucket formulas |
| `inspect events` | `EventQueueInspector` | Where the next event will happen (depends on its type) | `PRIORITY QUEUE  next: <event> in <t>s` | None beyond the label | Simulation time; pending events; executed so far; up to six events in execution order (sorted copy); up to six heap array slots with time, type and parent index; up to three recently executed events |

The telemetry panel (`stats`) is built in `Engine.buildStats`: FPS against the target, frame time split into simulate / paint+compose / diff+output, bytes sent per frame, cells redrawn, simulation steps and time, particle count, entity count, queued events, hash queries per step, candidates per query, and the seed. The values come from `System.nanoTime()` and from counters in the engine.

## Panel line markup

`describe` appends plain strings. The first character of a line may select a colour; it is removed before drawing (`Inspector.drawPanel`).

| First character | Meaning | Drawn in |
|---|---|---|
| `#` | Heading | accent colour (`Palette.UI_ACCENT`) |
| `~` | Secondary text (notes, hints) | dim colour (`Palette.UI_DIM`) |
| anything else | Normal line | `Palette.UI_TEXT` |

An empty string gives a blank line. `SceneTreeInspector` also uses `#` to draw the currently visited tree line in the accent colour.

## The rule: only live values

An inspector may display only what it reads from the running engine objects at the moment of drawing. The interface comment in `ConceptInspector.java` states it: positions, counts and values are all read from the running simulation.

In practice:

- Each inspector holds a reference to the world (`ForgottenSky`) and reads the real objects: `world.particles.list`, `world.flock`, `world.flock.hash`, `world.events`, `world.sceneRoot`, `world.ranges[0]`, `world.water`.
- Counters shown in panels are counters kept by the structures themselves, for example `ParticleList.insertions()`, `SpatialHash.longestChain()`, `EventScheduler.executed()`, `MountainRange.recursiveCalls`.
- The tree inspector rebuilds its visiting order by calling `SceneNode.traverse` each frame. The recursion inspector reads earlier depths from the finished height array through `MidpointDisplacement.approximate`. The event inspector gets the execution order from `BinaryMinHeap.sortedSnapshot`, which pops a copy.
- Fixed explanatory text (the complexity notes and the `subdivide` pseudocode in the recursion panel) is commentary, not data.

The test `inspectorConcepts` checks this for three panels: the linked-list panel must contain the live `list.size()`, the boids panel the live followed bird id, and the events panel the live `events.size()`.

## Adding an inspector for a new concept

1. **Add a `Concept` constant** in `src/lucid/inspector/Concept.java` with a command word and an on-screen label, for example `GRAPH("graph", "DREAM GRAPH")` (a hypothetical name; no graph exists yet). `inspect graph` then resolves automatically through `Concept.fromCommand`.
2. **Implement `ConceptInspector`** in a new class in `src/lucid/inspector/`:
   - `concept()` returns the new constant.
   - `annotate(Overlay o, boolean focused)` calls `o.label(...)` once with the anchor cell, using the short label when not focused. When focused, it draws highlights, marks and links.
   - `describe(List<String> lines)` appends the panel lines. Start with a `#... INSPECTOR` heading. Read every number from the live structure.
   - Override `next()` only if the concept has several items to step through.
3. **Register it** in `InspectorFactory.forWorld` for the world that uses the structure: `list.add(new GraphInspector(sky));`.
4. **Update the help text.** The concept names in `CommandProcessor.HELP` are written out by hand.
5. **Run `test.bat`.** `inspectorConcepts` loops over `Concept.values()`, so it will exercise the new concept without changes. It requires that `inspect <command>` is accepted, that the label text is on screen, that a panel containing `INSPECTOR` is on screen, and that more than 40 UI cells are drawn.

The world classes do not import the inspector package. The factory is the only place that connects a world to its inspectors.

## Suggested 10-minute presentation script

Preparation: a terminal about 120 columns wide, started with `run.bat`. Press Enter to skip the intro. Type `demo` so the seed is 829104. The order below goes from the screen itself, to how the world was built, to what moves in it.

| Time | Type | Say and point at |
|---|---|---|
| 0:00 | (nothing) | Immersive Mode. "This is a Java program printing text. No libraries, no graphics API. Everything you see is a data structure doing work." Let it run for 20 seconds. |
| 0:30 | `inspect` | Up to seven labels appear (one per concept, where there is room), each pointing at the part of the scene its structure produces. Name them once. "These are the seven concepts. I will open each one." |
| 1:00 | `inspect off`, `inspect matrix` | Matrices. The bracketed water cell, the dotted link, the bracketed sky cell. Read `reflection[r][c] = scene[sy][sx]` from the panel. "The lake is a 2D array that indexes into another 2D array." |
| 1:45 | `pause`, `step`, `step`, `resume` | The water freezes and advances one frame per step. `Redrawn cells` in the panel is the diff between two matrices. |
| 2:15 | `inspect off`, `inspect recursion` | Recursion. The dotted ridge starts as a straight line and doubles its segments at each depth. Read `Recursive calls` and `Deepest call`. "T(n) = 2T(n/2) + O(1). Linear work, logarithmic depth." |
| 3:15 | `seed 12345`, then `demo` | A different seed gives different mountains from the same four lines of code. `demo` brings the original back. |
| 3:45 | `inspect off`, `inspect tree` | Scene tree. The shaded subtree follows the `▸` in the panel, parent before children. Read `Local position` and `World position`. "Children store positions relative to the parent." |
| 4:30 | `speed 8`, wait, `speed 1` | The islands bob. A whole island with its columns and lanterns moves together. "One assignment on the island node." |
| 5:00 | `inspect off`, `inspect particles` | Linked list. Badges 1 to 6 on screen match the chain in the panel. Read `Insertions`, `Removals`, `Free-list nodes`. |
| 5:45 | `inspect off`, `inspect events` | Priority queue. Two lists of the same events: sorted order and heap array. "Slot 0 is always the next event. The rest of the array is not sorted." |
| 6:15 | `pause`, `event meteor`, `event fog`, `step`, `resume` | The manual events appear at the root with `in 0.0s`, in the order typed. One step executes both. Meteors cross the sky: each trail segment is a linked-list insertion and, 0.45 s later, a removal. |
| 7:15 | `inspect off`, `inspect boids` | Boids. The followed bird, its neighbour links and its velocity arrow. Read the three steering vectors. "Three local rules. No leader, no path." |
| 8:00 | `speed 0.25`, `next`, `next`, `speed 1` | Slow motion. Follow other birds. Separation becomes non-zero only when a neighbour is very close. |
| 8:30 | `inspect off`, `inspect spatial` | Spatial hash. Grid corners, birds per cell, the shaded search block. Read `Candidates tested` against `Brute force` and `Work avoided`. "Each bird looks at a few cells, not at the whole flock." |
| 9:15 | `stats` | Telemetry. "These are measured, not estimated": FPS, frame time by stage, cells redrawn, bytes sent. |
| 9:40 | `stats`, `inspect off` | Back to Immersive Mode. "Same program, same data structures. The inspector only made them visible." Take questions. |

If something goes wrong during the talk: `help` shows the command list, `demo` restores the known world, `inspect off` clears the screen, and `resume` followed by `speed 1` restores normal playback.
