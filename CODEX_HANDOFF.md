# Handoff

For the next agent or developer. Written at the end of Phase 02. Read [AGENTS.md](AGENTS.md) for the rules first.

## Current status

Phases 01 and 02 are implemented, built and tested. LUCID has three dreams, a dream network, transitions, a three-level inspector and a presentation mode. The largest gap is that nobody has yet typed commands by hand into a running session; see "Not verified".

## Completed features

- **Engine.** Fixed 30 Hz timestep, eight-layer compositor, differential ANSI renderer, true-colour / 256 / no-colour / ASCII modes, command prompt, telemetry, headless mode, `--run` start-up scripts.
- **The Forgotten Sky.** As in Phase 01, plus falling rock crumbs, a vignette, and two gates on the portal ring.
- **The Silent Forest.** Recursive trees built from real branch nodes, a navigation grid, creatures that plan with BFS and explore with DFS, a river and ponds labelled by flood fill, fireflies with spatial-hash separation, seven scheduled events.
- **The Cosmic Void.** Leapfrog N-body gravity around a black hole, a quadtree rebuilt every step, Barnes-Hut with an adjustable opening angle, a direct mode, a measured benchmark, circular-buffer trails, lookup by id through a hash map, six scheduled events.
- **Dream network.** Adjacency-list graph with a sealed sky–void edge that a rift event opens, BFS routes, DFS order, a history stack, preserved world state.
- **Transitions.** Dissolve into the portal, title card, growth from the arrival portal. Skippable.
- **Inspector.** Annotation overview, per-concept detail, and laboratories that single-step the real algorithm.
- **Cheat sheet.** `show commands` pages through the DSA cheat sheet in the help panel (`engine/CheatSheet`).
- **Explanation boxes.** Every inspector label is numbered; typing the number opens a live box beside that element explaining what its structure is doing to it right now (`ConceptInspector.explain`).
- **Presentation.** A 23-stop walk, `show`, `demo`, `lab`, quality presets, the demonstration seed.
- **Documents.** The set in the README's documentation map, including `docs/presentation/`.

## Architecture in brief

```
Main ─ Engine ─┬─ Universe ─┬─ DreamGraph (adjacency lists, BFS, DFS)
               │            ├─ IntStack history
               │            └─ DreamWorld × 3 (lazy, preserved; only the current one updates)
               ├─ painter of the current dream ─► Compositor ─► FrameBuffer
               ├─ Inspector (concept inspectors + Lab) ─► overlay layer
               ├─ Transition / IntroSequence (real time)
               ├─ Presentation ─► CommandProcessor
               └─ TerminalRenderer ─► Terminal (the only writer)
```

Details: [ARCHITECTURE.md](ARCHITECTURE.md).

## Important files

| Area | Files |
|---|---|
| Loop, travel, stats | `src/lucid/engine/Engine.java` |
| Commands | `src/lucid/engine/CommandProcessor.java` |
| Presentation stops | `src/lucid/engine/Presentation.java` |
| Transition | `src/lucid/engine/Transition.java` |
| Registry of dreams | `src/lucid/world/Worlds.java` |
| Graph and stack | `src/lucid/universe/DreamGraph.java`, `Universe.java` |
| Sky | `src/lucid/world/ForgottenSky.java`, `ForgottenSkyPainter.java` |
| Forest | `src/lucid/world/forest/SilentForest.java`, `SilentForestPainter.java` |
| Void | `src/lucid/world/cosmos/CosmicVoid.java`, `GravitySim.java`, `CosmicVoidPainter.java` |
| Structures | `src/lucid/structures/` |
| Algorithms | `src/lucid/algorithms/` |
| Inspector core | `src/lucid/inspector/Inspector.java`, `ConceptInspector.java`, `Lab.java`, `Concept.java` |
| Tests | `tests/lucid/tests/LucidTests.java` (entry), `UniverseTests`, `ForestTests`, `VoidTests` |

## Build and run

```
build.bat
test.bat
run.bat
run.bat --world void --quality high
run.bat --skip-intro --run "presentation start"
java -jar lucid.jar --world forest --headless --frames 400 --snapshot --run "demo bfs; lab step 300"
```

From Git Bash: `cmd //c ".\\build.bat"`. In a non-interactive shell always pass `--duration <s>` or `--headless`.

## Test results

`test.bat`: **126 passed, 0 failed.**

| Suite | Tests | Covers |
|---|---|---|
| `LucidTests` | 36 | Phase 01: reproducibility, linked list, heap, scheduler, layers, renderer, scene tree, midpoint displacement, composition across 240 worlds, spatial hash, Boids, pause and step, commands, inspector, terminal restore, soak |
| `UniverseTests` | 31 | queue and stack, graph construction, BFS against brute force, DFS, the sealed edge, history stack, state preserved while away, rift unlock, rebuild, transition completes / skips / is deterministic, concepts per dream, overview size, laboratories and their controls, the presentation walk, quality presets, invalid commands, 6000-step runs, determinism |
| `ForestTests` | 28 | tree generation, recursion depth, node hierarchy, BFS correctness and unreachable goals, DFS, flood fill boundaries, creature state, firefly population, events, inspectors, labs leave the state hash unchanged |
| `VoidTests` | 31 | quadtree insertion and bounds, centre of mass, Barnes-Hut against direct summation, theta, integrator behaviour, circular-buffer wrap, body lifecycle, hash-map lookup, events, inspectors, benchmark, bounded population |

## Performance measurements

Development machine, Windows 11, JDK 21, seed 829104, one run each. Headless, 120x28 picture, 900 steps:

| Dream | Simulate ms/step | Paint ms/frame | Diff ms/frame | Characters/frame |
|---|---|---|---|---|
| Sky | 0.063 | 0.673 | 0.116 | 15 707 |
| Forest | 0.162 | 0.635 | 0.086 | 9 046 |
| Void | 0.584 | 0.495 | 0.155 | 27 066 |

Void at high quality (806 bodies): 1.251 ms per step. Real terminal at 120x30: 30.0 fps for every dream, including one transition and the void at high quality.

Gravity benchmark, one run, theta 0.6, milliseconds per force evaluation, direct / Barnes-Hut: 421 bodies 0.67 / 0.31; 500 bodies 0.95 / 0.69; 2000 bodies 15.72 / 3.06; 8000 bodies 250.34 / 16.50. These vary from run to run; type `benchmark` in the void for fresh figures.

## Not verified

- **Hand-typed input.** Agents cannot type into a running terminal program. Piped input and `--run` work.
- The presentation walk by hand in a terminal (it is tested headlessly; a scripted run of all 23 stops in a real terminal exited cleanly).
- Windows Terminal proper, legacy conhost, Linux, macOS.
- 256-colour, no-colour and ASCII modes of the two new dreams on a real screen.
- Transitions other than sky to forest, by eye.
- The new dreams at 80x22 after integration.

## Known technical limitations

- Terminal size is read once; no resize handling.
- `benchmark` blocks the loop for about half a second.
- The void's hole mass grows without a cap.
- The void sends about 800 KB per second at 120x28.
- The three-vertex graph makes its BFS and DFS short.
- `ParticleList` and `Boids` are not generic.
- The gravity is Newtonian with softening, not relativistic.

## Known visual limitations

- Forest: busy twig glyphs in the upper-left canopy at 120x28; blocky near-layer leaves; a few dark gaps in the largest tree; strong pulse glow at 80x22.
- Void: sparse outer disc; small hole at 80x22.
- Sky: islands bob in whole rows.
- No-colour mode is functional only.

## Remaining refinement opportunities

See "Suggested next work" in [ROADMAP.md](ROADMAP.md). The first is a hand rehearsal in Windows Terminal.

## Inspector usability improvements worth making

- A lighter tint for BFS-visited cells, or tint only the last N.
- Let `next` choose the forest matrix probe cell.
- Keep labels clear of the stats panel when both are open.
- The events panel reaches 25 lines in the forest; trim it for 80x22.
- `Inspector.next()`'s fallback text and one help line still say "bird"; dreams answer with their own wording, but the fallback is stale.
- The forest's tree label reads "RECURSIVE TREE" while the concept is named "TREE".

## Animation polish areas

- Sub-cell bobbing for sky islands.
- Softer leaf edges with shade blocks in the forest.
- Scale the void's hole and disc below 100 columns.
- A second transition style (for example for `dream back`) using the same engine.

## Features that must not be broken

- Same seed, size, quality and step count give the same state hash.
- A dream on the stack is not updated and resumes unchanged.
- A laboratory leaves the dream's state hash unchanged.
- Every exit path restores the terminal.
- Every frame is a single `Terminal.write`.
- An inspector shows only real, current data; a concept a dream does not use is refused with the name of the dream that has it.
- The presentation stops run real commands.
- Bare Enter: steps a paused lab, else steps a paused simulation, else advances the presentation.

## Architectural decisions to preserve

- One package per dream, behind `DreamWorld` and `InspectorProvider`.
- Per-dream event enums implementing `EventKind`; every event, typed or scheduled, goes through the priority queue.
- `Rng.fork(label)` streams; never share a stream between subsystems.
- Hand-written structures stay hand-written. Where `java.util` is used on purpose (the void's `ArrayList` and `HashMap`), the documents say so.
- Clock reads only in `engine` and `GravityBenchmark`.
- The transition and the intro work on frames, not on world state.
- Portals are graph edges (`Gate`), and the sealed edge is opened by an event, not by a command in normal use.
