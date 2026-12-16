# LUCID

**Where Algorithms Dream.**

LUCID is a real-time procedural dream universe that runs inside an ordinary terminal. It is written in 100% core Java with no third-party libraries. Three living worlds are connected by portals, and everything on screen is generated and animated by a data structure or algorithm that you can inspect, and step through, while it runs.

Official title: *LUCID — A Real-Time Procedural Dream World Engine with Interactive Data Structure and Algorithm Visualization Using Core Java.*

**Status: Phase 02 complete.** All three dreams, the dream network, transitions, the three-level inspector and presentation mode are implemented. What has and has not been verified is listed at the end of this file and in [ROADMAP.md](ROADMAP.md).

## Quick start (Windows)

Requirements: a JDK 17 or newer on `PATH`, and an ANSI terminal. Windows Terminal is recommended.

```
build.bat
run.bat
```

`build.bat` compiles the engine and tests and packages `lucid.jar`. `run.bat` switches the console to UTF-8, starts LUCID, and restores the code page afterwards.

Other ways to start:

```
run.bat --world forest
run.bat --skip-intro --size 140x42 --quality high
run.bat --ascii --color none
run.bat --skip-intro --run "presentation start"
java -jar lucid.jar --world void --headless --frames 600 --snapshot
test.bat
```

On Linux or macOS the same jar runs with `java -jar lucid.jar`; build it with the two `javac` commands and the `jar` command from `build.bat`.

## The three dreams

| Dream | What you see | What drives it |
|---|---|---|
| **The Forgotten Sky** | A moon, mountain ranges, temple ruins on floating islands, a lake, a flock of birds | 2D matrices, a linked list, a scene tree, recursion (midpoint displacement), Boids, a spatial hash, a priority queue |
| **The Silent Forest** | An old bioluminescent forest: recursive trees, a river and ponds, glowing mushrooms, wandering creatures, hundreds of fireflies | Recursive tree generation, a navigation grid, a queue and BFS, a stack and DFS, flood fill, a spatial hash, the linked list and priority queue again |
| **The Cosmic Void** | A black hole and its accretion disc, infalling clusters, bodies with fading orbital trails, meteors | Newtonian gravity (leapfrog), a quadtree with Barnes-Hut, circular buffers, a hash map, the linked list and priority queue again |

The dreams form a graph. At the start it is a chain, with one sealed edge:

```
THE FORGOTTEN SKY ── THE SILENT FOREST ── THE COSMIC VOID
        └ ─ ─ ─ ─ ─ ─ ─ sealed ─ ─ ─ ─ ─ ─ ─ ┘
```

A rift event in the void opens the sealed edge. Travelling pushes the dream you leave on a stack; `dream back` pops it, and that dream resumes exactly where it stopped.

## Options

| Option | Meaning |
|---|---|
| `--seed <n>` | Universe seed. Default `829104`, the demonstration seed. |
| `--world <name>` | Dream to start in: `sky`, `forest` or `void`. Default `sky`. |
| `--quality <q>` | `low`, `balanced` or `high`. Scales populations, not the look. |
| `--size <WxH>` | Terminal size in cells. Default: detected, falling back to 120x30. |
| `--fps <n>` | Target frame rate, 5 to 60. Default 30. |
| `--ascii` | ASCII characters only. |
| `--color <mode>` | `truecolor`, `256` or `none`. Default: detected. |
| `--skip-intro` | Start directly in the dream. |
| `--skip-transitions` | Travel between dreams instantly. |
| `--run "a; b; c"` | Commands to run at start-up, as if typed. |
| `--duration <s>` | Exit after `s` seconds. |
| `--headless` | Simulate without a terminal and print a measured report. |
| `--frames <n>` | Steps for `--headless`. Default 300. |
| `--snapshot` | With `--headless`: also print the final frame as text. |

## Commands

Type a command at the `›` prompt and press Enter. `help` shows this list inside LUCID; `help concepts`, `help lab`, `help world` and `help show` show the rest, and `show commands` pages through the DSA cheat sheet (Enter turns the page).

| Group | Command | Effect |
|---|---|---|
| Time | `pause`, `resume` | Freeze or continue the dream. |
| | `step [n]` | Advance `n` frames. Enter alone repeats when paused. |
| | `speed <0.05-8>` | Slow motion or fast forward. |
| Dreams | `world sky\|forest\|void` | Travel there along the BFS route. |
| | `portal list`, `portal enter [name]` | This dream's portals; step through one. |
| | `dream back` | Pop the history stack. |
| | `dream route <world>` | Show the BFS route. Also `dream explore`, `dream map`, `dream history`. |
| Inspector | `inspect`, `inspect off` | Annotate this dream's main concepts; back to immersive. |
| | `inspect <concept>` | Toggle one concept's detail. |
| | `show <concept>` | Show only that concept. |
| | `demo <concept>` | Open its algorithm laboratory. |
| | `lab step [n]`, `lab run`, `lab pause`, `lab reset`, `lab speed <n>`, `lab off` | Drive the laboratory. Enter alone steps a paused lab. |
| | `<number>` or `explain <concept>` | A live box beside that label's element: what the structure is doing to it right now. Type the number again to close. |
| | `next` | Select the next bird, tree, creature, region or body. |
| | `stats` | Measured telemetry. |
| Show | `presentation start`, `next`, `back`, `list`, `stop` | The classroom walk. Enter alone goes to the next stop. |
| Set-up | `seed <n>`, `regenerate`, `reset`, `demo` | Rebuild the universe. `demo` restores seed 829104. |
| | `quality low\|balanced\|high` | Workload preset. |
| | `transitions on\|off` | Cinematic travel. |
| | `event <name>`, `weather fog\|clear` | Trigger an event through the priority queue. |
| Void only | `gravity bh\|direct`, `theta <0.2-1.5>`, `benchmark`, `body <id>\|next` | Force method, accuracy, measured comparison, lookup by id. |
| Forest only | `creature next`, `creature <n>` | Select a creature. |
| | `exit` | Leave LUCID. |

Concepts: `matrix`, `particles`, `tree`, `recursion`, `boids`, `spatial`, `events`, `bfs`, `dfs`, `floodfill`, `quadtree`, `circularbuffer`, `hashmap`, `graph`, `stack`. A dream offers only the concepts it uses; asking for another tells you which dream has it.

## Documentation map

| Document | Contents |
|---|---|
| [REQUIREMENTS.md](REQUIREMENTS.md) | Constraints that must never be broken |
| [DESIGN.md](DESIGN.md) | Visual language and the three palettes |
| [MOTION.md](MOTION.md) | How things move, and every timing number |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Packages, the loop, the universe |
| [RENDERING.md](RENDERING.md) | Layers, compositing, diff output |
| [DREAM_WORLDS.md](DREAM_WORLDS.md) | The three dreams and the network |
| [DSA.md](DSA.md) | Every structure and algorithm, and where it lives |
| [DSA_CHEATSHEET.md](DSA_CHEATSHEET.md) | One page: each DSA, where it is used, and what to type |
| [INSPECTOR.md](INSPECTOR.md) | The three inspection levels and the laboratory |
| [docs/presentation/](docs/presentation/) | One file per concept for slides and the viva |
| [docs/dsa/](docs/dsa/) | The Phase 01 per-concept notes |
| [PHASE_02_AUDIT.md](PHASE_02_AUDIT.md) | The audit of Phase 01 made before Phase 02 |
| [CODEX_HANDOFF.md](CODEX_HANDOFF.md) | Status, measurements and open work for the next agent |
| [ROADMAP.md](ROADMAP.md) | What is done, what is unverified, what is next |
| [AGENTS.md](AGENTS.md), [CLAUDE.md](CLAUDE.md) | Rules for AI coding agents |

## Verified and not verified

Verified by running it:

- `build.bat` compiles with `-Xlint:all` and no warnings.
- `test.bat`: 126 tests pass (36 engine and sky, 31 universe, 28 forest, 31 void).
- Headless runs of each dream at 120x30 for 900 steps, at all three quality presets.
- A real terminal (the Claude desktop app's terminal panel, 120x30): each dream and one transition held 30.0 fps and the terminal was restored on exit.
- Colour snapshots of all three dreams, every inspector, the laboratories and a transition were looked at.

Not verified:

- Commands typed by hand while the scene animates. Agents can only pipe input or use `--run`.
- Windows Terminal proper, legacy conhost, Linux and macOS.
- The 256-colour and no-colour modes on a real screen.
- The full presentation walk in a real terminal. It is tested headlessly, stop by stop.
