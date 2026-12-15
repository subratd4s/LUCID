# CLAUDE.md

Guidance for Claude Code sessions in this repository. The shared rules are in [AGENTS.md](AGENTS.md); read it first. This file adds only what is specific to working here with Claude Code.

## Project in one paragraph

LUCID is a core-Java terminal engine that renders three living procedural dream worlds and annotates them with the data structures and algorithms that drive them. It is a university DSA project that will be presented live and defended in a viva. Phase 01 (engine plus Dream I, The Forgotten Sky) and Phase 02 (Dream II The Silent Forest, Dream III The Cosmic Void, the dream graph and stack, transitions, the algorithm laboratory, presentation mode) are complete. Current state and open work: [CODEX_HANDOFF.md](CODEX_HANDOFF.md).

## Commands

The shell is Windows. From the project root:

```
build.bat      compile everything, package lucid.jar
test.bat       run the 114 tests
run.bat        launch (interactive; needs a real terminal)
```

From Git Bash, call the scripts through `cmd`:

```
cmd //c ".\\build.bat" && cmd //c ".\\test.bat"
java -jar lucid.jar --world forest --headless --frames 450 --snapshot --size 120x40
java -jar lucid.jar --world void --headless --frames 200 --snapshot --run "show quadtree"
```

`run.bat` without `--duration` runs until `exit` is typed. In a non-interactive shell always pass `--duration <seconds>` or use `--headless`, or the command will not return.

## Hard rules

- Core Java only, `--release 17`, `-encoding UTF-8`.
- No `Math.random()`, `java.util.Random` or clock reads in simulation or painter code.
- Only `Terminal` writes to the terminal.
- Keep the hand-written structures hand-written: `ParticleList`, `BinaryMinHeap`, `SceneNode`, `SpatialHash`, `IntQueue`, `IntStack`, `NavGrid`, `BranchNode`, `QuadTree`, `CircularBuffer`, `DreamGraph`.
- A laboratory runs on its own algorithm instance and must not change the dream's state hash.
- No placeholder worlds, stub inspectors or invented statistics.
- Update the matching document when behaviour changes.

## Workflow that works here

1. Read the relevant document from the table in AGENTS.md before editing.
2. Make the change.
3. `build.bat` must finish with no warnings; `test.bat` must pass.
4. Look at the result: `--headless --snapshot` for layout, and for colour a throwaway snapshot-to-HTML class outside the project (described in AGENTS.md).
5. For anything touching the loop, prompt or terminal state, run `run.bat --skip-intro --duration 10` in a real terminal and confirm the terminal is restored.

## Source of truth

| Question | Document |
|---|---|
| What must never change? | [REQUIREMENTS.md](REQUIREMENTS.md) |
| How should it look? | [DESIGN.md](DESIGN.md) |
| How should it move? | [MOTION.md](MOTION.md) |
| Where does code belong? | [ARCHITECTURE.md](ARCHITECTURE.md) |
| How does drawing work? | [RENDERING.md](RENDERING.md) |
| What does each structure do? | [DSA.md](DSA.md), [docs/dsa/](docs/dsa/) |
| How does the inspector work? | [INSPECTOR.md](INSPECTOR.md) |
| What do I say in the viva? | [docs/presentation/](docs/presentation/) |
| What is the state right now? | [CODEX_HANDOFF.md](CODEX_HANDOFF.md) |
| What is next, what is unverified? | [ROADMAP.md](ROADMAP.md) |

## Notes from Phase 01

- The far mountains are deliberately paler than the near ones, the reverse of the wording in the original brief. The reason and the two-line way to flip it are in DESIGN.md under "Atmospheric depth". Ask the owner before changing it.
- The terminal reading tool available to agents replays only recent output, so a long-running LUCID session looks as if static cells have vanished. That is the tool, not the renderer. Judge rendering from the first frames or from a snapshot.
- Hand-typed input at the prompt has not been verified by an agent (agents cannot type into a running terminal program). It is the first item in the roadmap's handoff list.
- All tuning numbers for the look of the sky are in `Palette`, `ForgottenSkyPainter`, `SkyGenerator` and `WaterSurface`; for the forest in `ForestPalette`, `SilentForestPainter` and `SilentForest`; for the void in `VoidPalette`, `CosmicVoidPainter` and `CosmicVoid`. All motion numbers are listed in MOTION.md; keep that table in step.

## Notes from Phase 02

- `--run "a; b"` executes commands at start-up. Use it with `--headless --snapshot` to look at any inspector or laboratory state without typing.
- Building the forest and the void in parallel worked because each lives in its own package (`world.forest`, `world.cosmos`, `inspector.forest`, `inspector.cosmos`) behind `DreamWorld` and `InspectorProvider`. Keep new dreams that way.
- The sky's simulation state hash for a seed differs from Phase 01 because it now spawns falling crumbs. Its static generation is unchanged.
- The void's `benchmark` command blocks the loop for about half a second while it measures. That is expected.
