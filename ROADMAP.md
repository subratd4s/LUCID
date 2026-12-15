# Roadmap

## Phase 01 — Engine foundation and The Forgotten Sky (complete)

| Milestone | Outcome |
|---|---|
| 1 Foundation | JDK verified (Temurin 21, compiling with `--release 17`), project layout, `build.bat`, `run.bat`, `test.bat`, documentation set. |
| 2 Rendering | Layers, compositor, front and back buffers, differential ANSI renderer, true-colour, 256-colour, no-colour and ASCII modes, prompt and status area, terminal restore. |
| 3 The Forgotten Sky | Sky, moon, stars, clouds, three mountain ranges, floating islands with ruins, portal, reflective lake. |
| 4 Living environment | Linked-list particles, Boids with spatial hashing, heap-scheduled events, wind, fog and moonlight. |
| 5 Educational functionality | Inspector with seven concepts, arrow labels with collision avoidance, panels with live data, pause, step, speed, telemetry, DSA documentation. |
| 6 Verification | 36 tests passing, headless mode, real terminal run, limitations documented. |

### What was verified in Phase 01

- Clean compile with `-Xlint:all`.
- `test.bat`: 36 of 36 tests pass. They cover seed reproducibility, the linked list, particle expiry and the population cap, heap order and stability, the scheduler, layer bounds, composition, renderer clipping and diffing, the ASCII fallback, scene tree traversal, generated trees, midpoint displacement, composition rules across 240 generated worlds (40 seeds at 6 viewport sizes), the spatial hash against brute force, the Boids vectors, flock stability, pause and step, the fixed timestep, invalid commands and options, seed commands, both inspector modes, terminal restore, the headless run, and a four-minute soak.
- Headless: `java -jar lucid.jar --headless --frames 450 --snapshot`.
- Real terminal (the terminal panel of the development environment, a ConPTY host, 120x30): intro, world, inspector overlays and panels, commands supplied on standard input, exit by command and by `--duration`, terminal restored each time, 30.0 fps average measured.
- Colour output was checked by rendering frame buffers to colour images during development (a throwaway tool outside the project).

### What was not verified in Phase 01 (all still open)

- Typing commands by hand while the animation runs. Only piped input was exercised.
- The appearance in Windows Terminal itself with its default font, and in the legacy console host.
- Linux and macOS terminals.
- The 256-colour and no-colour modes on a real screen.
- Runs longer than four simulated minutes on a real terminal (the soak test is headless).

## Phase 02 — The dream universe (complete)

| Milestone | Outcome |
|---|---|
| 1 Audit and stabilisation | Phase 01 built and tested again (36 of 36), findings in [PHASE_02_AUDIT.md](PHASE_02_AUDIT.md), engine generalised to several dreams. |
| 2 The Silent Forest | Recursive trees, navigation grid, creatures using BFS and DFS, flood-filled river and ponds, fireflies with spatial hashing, seven events. |
| 3 The Cosmic Void | Leapfrog gravity, quadtree, Barnes-Hut with a direct mode and a measured benchmark, circular-buffer trails, six events. |
| 4 Dream network | Adjacency-list graph with a sealed edge, BFS routes, DFS order, history stack, preserved world state, transitions. |
| 5 Unified inspector | Annotation, detail and laboratory levels; labs for the priority queue, recursion (sky and forest), BFS, DFS, flood fill, the dream graph and the quadtree. |
| 6 Presentation system | `presentation` walk, `show`, `demo`, `lab`, quality presets, `--run`, `docs/presentation/`. |
| 7 Verification | 115 tests, headless runs of every dream and preset, real terminal runs, colour snapshots. |

### What was verified in Phase 02

- Clean compile with `-Xlint:all`.
- `test.bat`: 115 of 115 (36 engine and sky, 25 universe, 26 forest, 28 void).
- Headless runs of each dream at 120x30 for 900 steps at balanced quality and 600 steps at low and high.
- Extended headless runs in the tests (6000 steps per dream) with bounded populations.
- Real terminal, 120x30: sky with travel to the forest, forest with the overview, void, void at high quality with the quadtree inspector. Each ran 8 to 9 seconds at 30.0 fps and returned to the shell prompt.
- Looked at in colour (frame buffers rendered to HTML by a throwaway tool outside the project): each dream at 120x28 and 160x45; the overview of each dream; the graph, stack, events, BFS, DFS, recursion, flood fill, quadtree and circular-buffer inspectors; the BFS, DFS, recursion, flood fill, quadtree and event laboratories mid-run; five frames of a sky-to-forest transition.

### What was not verified in Phase 02

- Commands typed by hand. Still only piped input and `--run`.
- The presentation walk in a real terminal. It is tested stop by stop headlessly.
- Windows Terminal proper, legacy conhost, Linux, macOS.
- 256-colour, no-colour and ASCII modes for the two new dreams on a real screen.
- The forest and void at 80x22 were looked at by the agents that built them, not reviewed again after integration.
- Transitions other than sky to forest were not looked at; all are exercised by tests.
- Real-terminal runs longer than 9 seconds for the new dreams.

## Known limitations

Engine:

- The terminal size is read once at start; resizing is not handled.
- The aspect ratio is a constant 2:1.
- The no-colour mode is functional rather than attractive.
- The void sends about 800 KB per second at 120x28. A slow remote terminal may not keep up; lower `--fps` or use `quality low`.
- `benchmark` in the void blocks the loop for about half a second while it measures.
- `structures.ParticleList` and `algorithms.Boids` are typed to `Particle` and `Bird` rather than generic.

Sky: islands bob in whole-row steps.

Forest:

- The upper-left canopy is busy with twig glyphs at 120x28, near-layer leaf masses are blocky, and the largest tree has a few dark gaps.
- The pulse glow is strong at 80x22.
- The BFS overlay tints most of the floor when a search visited most of it. That is what BFS did, but it is heavy.
- The matrix inspector's probe cell wanders by itself; it cannot be chosen.

Void:

- Newtonian gravity with softening. No relativity; the ring and the brighter side are drawing rules.
- The outer disc is sparse and the hole is small at 80x22.
- The hole's mass grows without a cap as it absorbs bodies.
- Labels can sit behind the stats panel when both are open.

Network: three dreams, so graph BFS and DFS are short. The forest grid shows the same algorithms at scale.

## Suggested next work

Ordered by value for the classroom demonstration.

1. **Rehearse by hand in Windows Terminal.** Run `run.bat`, type `presentation start`, press Enter through all stops, then type commands freely with typos and backspace. Fix `Engine.present` or `Terminal` if the prompt misbehaves. This is the largest unverified area.
2. **Forest canopy pass** at 120x28: thin the twig glyphs in the upper left, soften near-layer leaf edges with shade blocks.
3. **Void at small sizes:** scale the hole and disc with the viewport below 100 columns.
4. **Cap the hole's mass** or bleed it slowly, so a long session keeps the same look.
5. **Inspector polish:** a lighter BFS tint; choose the matrix probe with `next`; keep labels clear of the stats panel.
6. **Resize handling.**
7. **A renderer test** that replays the ANSI output into a virtual screen and compares it with the frame buffer.
8. **Sub-cell island bobbing** in the sky.
