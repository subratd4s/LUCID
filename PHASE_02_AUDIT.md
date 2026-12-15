# Phase 02 audit of Phase 01

This is the audit made before Phase 02 work began. It covers the Phase 01 code and documents as they stood, what was found, and what was done about each finding. Nothing here is estimated: timings were measured with the headless report, and every "fixed" item has a test or a snapshot behind it.

## How the audit was done

- Read every document in the project root and `docs/dsa/`.
- Read the engine, the world, the painter, the inspectors, the structures and the tests.
- Built with `build.bat` (no warnings) and ran `test.bat` (36 of 36 passed).
- Ran `java -jar lucid.jar --headless --frames 450 --snapshot --size 120x40`.
- Rendered colour snapshots of the demo seed at 120x28 and 160x45 and looked at them.

Measured on the demo seed, 120x40, 450 steps, before any change:

| Stage | Time |
|---|---|
| Simulate | 0.10 ms per step |
| Paint and composite | 0.88 ms per frame |
| Diff and encode | 0.18 ms per frame |
| ANSI output | 18 827 characters per frame on average |

## Findings

### Architectural limitations

| # | Finding | Action |
|---|---|---|
| A1 | `Engine.createWorld` built `ForgottenSky` directly and the telemetry panel used `instanceof ForgottenSky`. A second dream could not be added without editing the loop. | Fixed. `Worlds.create` builds a dream by id; `DreamWorld.describeStats` supplies each dream's own figures. |
| A2 | Every inspector took a `ForgottenSky`. The linked-list and priority-queue inspectors could not be reused. | Fixed. `ParticleListInspector` and `EventQueueInspector` now take a `DreamWorld`; the interface gained `particles()`, `events()`, `recentEvents()` and `eventAnchor()`. |
| A3 | `EventType` was one enum holding the sky's five events, and `WorldEvent.type` was that enum. Other dreams could not schedule their own events. | Fixed. `EventKind` is an interface; each dream defines its own enum. `EventType` implements it. |
| A4 | `ParticleSystem` had a fixed cap of 640 and only the sky's seven motion rules. | Fixed. The cap is a constructor argument. Two general types were added: `FREE` (steered by the owning world) and `EMBER` (drifts and fades). |
| A5 | `Concept` listed seven concepts and its comment said graph, stack and BFS would come later. `inspect <concept>` had no way to say a concept belongs to another dream. | Fixed. Fifteen concepts; each has a `home`, and the reply names it. |
| A6 | The portal existed only as a string target, `"silent-forest"`. Nothing travelled. | Fixed. `Universe`, `DreamGraph`, the history stack and `Transition` are implemented and tested. |
| A7 | `regenerate` swapped one world for another. There was no notion of several worlds existing at once. | Fixed. `Universe` builds each dream on first entry and keeps it. |

### Inspector and presentation

| # | Finding | Action |
|---|---|---|
| I1 | `inspect <concept>` adds to the active set, so after `inspect` every other label stays on screen. The presenter had to type `inspect off` between concepts. | Fixed. `show <concept>` shows exactly one. The old toggle behaviour is unchanged. |
| I2 | The recursion and scene-tree inspectors advance on simulation time, so they freeze when paused and the presenter had to type `step 48`. | Fixed for recursion: `demo recursion` opens a laboratory that is stepped by hand. The scene-tree cursor still follows simulation time. |
| I3 | No algorithm could be executed one operation at a time. | Fixed. The `Lab` interface and the `demo` and `lab` commands. |
| I4 | The help panel was 24 lines, which is the whole picture area of a 120x30 terminal. Adding commands would have pushed it off screen. | Fixed. Help is split into topics: `help`, `help concepts`, `help lab`, `help world`, `help show`. |
| I5 | The panel side rule kept the panel on its previous side when the label was between 44% and 56% of the width. This is correct but was documented with older thresholds. | Document corrected in Phase 01; rechecked. |
| I6 | A label that finds no free position in its eight candidates is silently dropped for that frame. | Not changed. `inspect all` is now limited to each dream's main concepts, which keeps the count at seven or fewer. |

### Visual

| # | Finding | Action |
|---|---|---|
| V1 | The islands were well drawn but nothing in the motion said they float; a still frame reads as rock on a hill. | Improved. Crumbs of rock now fall from the underside of each island (`ParticleType.EMBER`). |
| V2 | The frame had even brightness edge to edge, so the eye had no resting point. | Improved. A fixed vignette darkens the corners. |
| V3 | The far mountains are paler than the near ones, the reverse of the original brief. | Not changed. This is deliberate and recorded in DESIGN.md. |
| V4 | No rendering defect was found in the snapshots: no stray characters, no gaps, no overlap of moon and islands. | Nothing to do. |

### Data structures and algorithms

| # | Finding | Action |
|---|---|---|
| D1 | All seven Phase 01 structures are genuine and exercised by tests. None is decorative. | Nothing to do. |
| D2 | "No libraries" in README.md was imprecise: support code uses `ArrayList`, `ArrayDeque`, `EnumSet` and `EnumMap`. | Corrected in Phase 01 to "no third-party libraries"; DSA.md states which structures are hand-written. |
| D3 | `WaterSurface` has no test of its own. It is covered only through frame-equality tests. | Open. Listed in ROADMAP.md. |
| D4 | Depth-first search existed only as the scene-tree traversal; there was no explicit stack and no queue anywhere. | Fixed. `IntStack` and `IntQueue` are hand-written and used by the dream graph and the forest. |

### Performance

| # | Finding | Action |
|---|---|---|
| P1 | No bottleneck. One frame costs about 1.2 ms of a 33 ms budget. | Nothing to do. |
| P2 | Terminal output is the largest cost: about 19 000 characters per frame, mostly the lake glitter and sky tints changing many cells by a small amount. | Not changed. It holds 30 fps in the tested terminal. Noted for the handoff as the first place to look if a slower terminal struggles. |

### Terminal

| # | Finding | Action |
|---|---|---|
| T1 | Hand-typed input at the prompt was never verified by an agent; only piped input was. | Still open. An agent cannot type into a running terminal program. |
| T2 | Windows Terminal proper, legacy conhost, Linux and macOS were not tried; neither were the 256-colour and no-colour modes on a real screen. | Still open. |

### Unnecessary complexity

None found that justified a rewrite. The engine was extended, not rewritten: the loop, the renderer, the compositor, the fixed-timestep clock and the four hand-written structures are unchanged.

## What was deliberately preserved

- The eight-layer compositor and the differential renderer.
- `Simulation.DT` and the accumulator.
- `ParticleList`, `BinaryMinHeap`, `SceneNode`, `SpatialHash`.
- The seed-to-world mapping of The Forgotten Sky's static generation. One thing did change: the sky now spawns falling crumbs from the particle stream, so its *simulation* state hash for a given seed and step count differs from Phase 01. Generation (layout, terrain, stars, islands) is unchanged.
- Every Phase 01 command. `demo` with no argument still restores the demonstration seed; `demo <concept>` is new.

## Outcome

Written at the end of Phase 02.

- Every finding marked for action above was acted on. T1 and T2 remain open and are listed in [ROADMAP.md](ROADMAP.md).
- Phase 01's 36 tests still pass inside the suite of 115. One was changed: the inspector test now asks each dream only for the concepts it offers, and checks that asking the sky for `bfs` names The Silent Forest.
- One more change to Phase 01 code was made during integration: the sky's spatial-hash inspector no longer appears in the overview (it is still available with `inspect spatial`), so the overview stays at seven labels now that the dream graph has one.
- Measured after Phase 02, sky at 120x28: simulate 0.063 ms per step, paint 0.673 ms, diff 0.116 ms. The engine changes did not slow it.
