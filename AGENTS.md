# Instructions for AI coding agents

Shared instructions for Claude Code, Codex and any other agent working on LUCID. Read this file first, then the document for the area you are changing.

## What this project is

LUCID is a university data structures and algorithms project: a terminal engine in core Java that renders a living procedural dream world and can annotate it with the data structures that produce it. The owner will present it live and defend the code in a viva. Two things follow:

- The code must stay readable by an undergraduate. Prefer the obvious implementation.
- The on-screen claims must stay true. Anything labelled as a linked list, heap, tree, hash or recursion must be exactly that in the source.

Phases 01 and 02 are complete: the engine, three dreams, the dream network, transitions, the inspector with its laboratory, and presentation mode. Read [CODEX_HANDOFF.md](CODEX_HANDOFF.md) for the current state and [ROADMAP.md](ROADMAP.md) for open work.

## Non-negotiable rules

1. Core Java only. No dependencies, no build tools beyond `javac` and `jar`, no test framework.
2. Language level 17 (`--release 17`). No preview features.
3. No GUI toolkits, no other languages, no native code.
4. No `Math.random()`, `java.util.Random`, `System.currentTimeMillis()` or `System.nanoTime()` in world, entity, particle, physics, event, generation or painter code. Randomness comes from `lucid.util.Rng` forked from the seed; time comes from `update(dt)` and `world.time()`.
5. Only `lucid.terminal.Terminal` writes to the terminal. Simulation code never prints.
6. Do not replace the hand-written structures (`ParticleList`, `BinaryMinHeap`, `SceneNode`, `SpatialHash`, `IntQueue`, `IntStack`, `NavGrid`, `BranchNode`, `QuadTree`, `CircularBuffer`, `DreamGraph`) with `java.util` collections. They are the point of the project. The void's `ArrayList` and `HashMap` are deliberate and documented as library classes.
7. Do not add placeholder worlds, stub inspectors or fake statistics. Do not make the inspector mention a structure the running world does not use.
8. A laboratory must run on its own instance of the algorithm and leave the dream's state hash unchanged. `System.nanoTime()` is allowed only in `engine` and in `GravityBenchmark`.
9. Keep the documentation true. If you change behaviour, update the matching document in the same change.

Full list: [REQUIREMENTS.md](REQUIREMENTS.md).

## Build, run, test

Windows, from the project root:

```
build.bat          compile engine and tests, package lucid.jar
test.bat           run the test suite (114 tests, headless, under a minute)
run.bat            start LUCID (sets the console to UTF-8)
```

Useful while developing:

```
java -jar lucid.jar --world forest --headless --frames 450 --snapshot --size 120x40
java -jar lucid.jar --world void --headless --frames 200 --snapshot --run "demo quadtree; lab step 40"
java -jar lucid.jar --skip-intro --duration 10
```

The headless report prints a state hash, counts, measured timings and, with `--snapshot`, the final frame as text. It needs no terminal, so it works inside an agent's shell.

Manual equivalent of `build.bat` (any platform):

```
javac --release 17 -encoding UTF-8 -Xlint:all -d out/classes   <all files under src>
javac --release 17 -encoding UTF-8 -cp out/classes -d out/test-classes   <all files under tests>
jar --create --file lucid.jar --main-class lucid.Main -C out/classes .
java -cp out/classes:out/test-classes lucid.tests.LucidTests      (use ; instead of : on Windows)
```

Source files are UTF-8 and contain block and box-drawing characters. Always pass `-encoding UTF-8`.

Before you finish any change: build with no warnings, run the tests, and run the headless snapshot once to look at the frame.

## Where things are

| To change | Look in |
|---|---|
| Colours | `src/lucid/rendering/Palette.java` |
| Characters and ASCII fallbacks | `src/lucid/rendering/Glyphs.java` |
| How the scene is drawn | `src/lucid/world/ForgottenSkyPainter.java` |
| What the world contains and how it evolves | `src/lucid/world/ForgottenSky.java` |
| Island and ruin shapes | `src/lucid/generation/IslandGenerator.java` |
| Stars, moon, sky gradient | `src/lucid/generation/SkyGenerator.java` |
| Mountains | `src/lucid/generation/TerrainGenerator.java`, `src/lucid/algorithms/MidpointDisplacement.java` |
| Water motion | `src/lucid/physics/WaterSurface.java` |
| Bird behaviour | `src/lucid/algorithms/Boids.java`, `src/lucid/entities/Flock.java` |
| Particle behaviour | `src/lucid/particles/ParticleSystem.java` |
| Events and their timing | `ForgottenSky.execute`, `src/lucid/events/` |
| The forest: state, painter, colours | `src/lucid/world/forest/` |
| The void: state, physics, painter, colours | `src/lucid/world/cosmos/` |
| Which dreams exist and how they connect | `src/lucid/world/Worlds.java`, `src/lucid/universe/` |
| Travel animation | `src/lucid/engine/Transition.java` |
| The classroom walk | `src/lucid/engine/Presentation.java` |
| Population sizes per quality preset | `src/lucid/world/Quality.java` and each world's constructor |
| Commands | `src/lucid/engine/CommandProcessor.java`; a dream's own commands in its `command(String[])` |
| Frame loop, prompt, status line | `src/lucid/engine/Engine.java` |
| Inspector labels and panels | `src/lucid/inspector/` |
| ANSI output and terminal state | `src/lucid/rendering/TerminalRenderer.java`, `src/lucid/terminal/Terminal.java` |

Architecture and dependency rules: [ARCHITECTURE.md](ARCHITECTURE.md). Rendering pipeline: [RENDERING.md](RENDERING.md). Art direction: [DESIGN.md](DESIGN.md). Motion rules: [MOTION.md](MOTION.md).

## Conventions

- Four-space indentation, braces on every block, 120-column lines.
- Class comments explain the idea and why the structure was chosen; method comments say what and the complexity where it matters. Write for a student reading the code before a viva.
- Colours are `int` `0xRRGGBB`. Use `Palette`, `ForestPalette` or `VoidPalette` constants, never literals in painters.
- Layer writes go through `Layer.put`, `setBg`, `tint` and `text`, which clip. Do not index the layer arrays directly from painters.
- No per-frame allocation in simulation or painting. Reuse vectors and buffers; particles and nodes are pooled.
- A new glyph needs a case in `Glyphs.toAscii` and must be a single-width BMP character.
- A new command needs a line in the `CommandProcessor` help text (or the dream's `helpLines()`), an entry in the README command table and a test.
- Tests are deterministic and headless. Engine and sky tests are in `LucidTests`; `UniverseTests`, `ForestTests` and `VoidTests` each have a `register(TestHarness)` that `LucidTests.main` calls.

## Things that are easy to break

- **Reproducibility.** Adding a random draw to an existing `Rng` stream shifts everything after it in that stream. That is acceptable (worlds for a given seed change) but it must be deliberate; say so in your summary. Never share one stream between subsystems.
- **Pause.** If something keeps moving while paused, it is reading real time. Derive it from `world.time()`.
- **The diff renderer's front buffer.** Anything written to the terminal outside `TerminalRenderer` in the picture rows desynchronises it. Call `renderer.invalidate()` if you must.
- **The prompt.** `Engine.present` saves and restores the cursor around each frame so the terminal's own echo of typed text is undisturbed. Keep every frame a single `Terminal.write`.
- **Terminal restore.** Every exit path must reach `Terminal.leave()`.
- **World preservation.** Only the current dream may be updated. `UniverseTests` checks that a dream on the stack keeps its state hash.
- **Laboratories.** A lab that touches the dream's own structures breaks determinism. Tests check the hash before and after.
- **The presentation.** Its stops are commands in `Presentation.java`. Renaming a command or concept breaks a stop; the test `presentation walks every stop` catches it.
- **Composition.** The test `composition rules hold across seeds and sizes` generates 240 worlds. Run it after touching generation.

## Verifying visuals without a screen

An agent cannot see the terminal. Two approaches worked:

1. `--headless --snapshot` prints the frame as text. Solid shapes appear as `█`; shape and layout can be judged, colour cannot.
2. A small throwaway Java class (kept outside the project) that builds `Engine.headless(seed, w, h, worldId)`, runs commands and steps, calls `renderFrame()`, and writes `engine.frame()` as coloured HTML spans. View it in a browser. Do not add such a tool to the project: the product is terminal only.

## Reporting

State what you changed, what you ran, and what you could not verify. Do not describe a feature as complete unless you ran it.
