# Architecture

How the engine is divided, who depends on whom, and what happens in one frame.

## Packages

All source is under `src/lucid/`.

| Package | Responsibility | Key classes |
|---|---|---|
| `lucid` | Entry point: options, terminal capability detection, hand-over to the engine. | `Main` |
| `engine` | Application lifecycle, the frame loop, the fixed-timestep clock, commands, the intro, travel transitions, the presentation walk. | `Engine`, `Simulation`, `CommandProcessor`, `Config`, `IntroSequence`, `Transition`, `Presentation` |
| `world` | The dream world contract, the registry of dreams, and Dream I. | `DreamWorld`, `Worlds`, `Gate`, `Quality`, `ForgottenSky`, `ForgottenSkyPainter` |
| `world.forest` | Dream II: simulation, painter, palette, events. | `SilentForest`, `SilentForestPainter`, `ForestTree`, `Creature`, `ForestEvent`, `ForestPalette` |
| `world.cosmos` | Dream III: simulation, physics, painter, palette, events. | `CosmicVoid`, `GravitySim`, `Body`, `CosmicVoidPainter`, `GravityBenchmark`, `VoidEvent`, `VoidPalette` |
| `universe` | The dream network. | `Universe`, `DreamGraph` |
| `generation` | Procedural generators. Pure functions of a random stream. | `SkyGenerator`, `TerrainGenerator`, `IslandGenerator` |
| `entities` | State of the things in the world. | `Star`, `Moon`, `MountainRange`, `Bird`, `Flock`, `Portal` |
| `particles` | The particle model and its simulation. | `Particle`, `ParticleType`, `ParticleSystem` |
| `physics` | Continuous environmental models. | `Atmosphere`, `WaterSurface` |
| `events` | Scheduled events. Each dream has its own enum implementing `EventKind`. | `EventScheduler`, `WorldEvent`, `EventKind`, `EventType` |
| `structures` | Hand-written data structures. | `ParticleList`, `BinaryMinHeap`, `SceneNode`, `SpatialHash`, `IntQueue`, `IntStack`, `NavGrid`, `BranchNode`, `QuadTree`, `CircularBuffer` |
| `algorithms` | Hand-written algorithms. | `MidpointDisplacement`, `Boids`, `Bresenham`, `RecursiveTree`, `GridBfs`, `GridDfs`, `FloodFill`, `Gravity`, `BarnesHut` |
| `rendering` | The character canvas: layers, composition, diff rendering, colour, glyphs. | `Layer`, `Compositor`, `FrameBuffer`, `TerminalRenderer`, `Palette`, `Glyphs`, `Color`, `Sprite` |
| `terminal` | The only code that writes to the real terminal. | `Terminal` |
| `input` | The command input thread and queue. | `InputReader` |
| `inspector` | The inspector, its laboratory, and the inspectors shared by all dreams. | `Inspector`, `Overlay`, `ConceptInspector`, `Lab`, `InspectorProvider`, `InspectorFactory`, `DreamGraphInspector`, `DreamStackInspector` |
| `inspector.forest`, `inspector.cosmos` | Each dream's own inspectors. | `ForestInspectors`, `VoidInspectors` and one class per concept |
| `math` | Vectors, noise, interpolation. | `Vec2`, `Noise`, `MathUtil` |
| `util` | Seeded random numbers, telemetry. | `Rng`, `Telemetry` |

Tests are in `tests/lucid/tests/` and use no framework: `LucidTests` (engine and sky, and the entry point), `UniverseTests`, `ForestTests`, `VoidTests`.

## Dependency rules

```
Main ──► engine ──► world ──► generation, entities, particles, physics, events
            │          │              │
            │          └──────────────┴──► structures, algorithms, math, util
            ├──► inspector ──► world (reads only), rendering
            ├──► rendering
            ├──► terminal
            └──► input
```

1. **Simulation never touches the terminal.** `world`, `entities`, `particles`, `physics`, `events`, `structures`, `algorithms`, `generation` do not import `terminal` or `input`, never print, and never read the system clock.
2. **Painting never changes the simulation.** `ForgottenSkyPainter` and the inspectors only read world state. The one deliberate exception: `BoidsInspector.next()` changes which bird is followed.
3. **`rendering` knows nothing about worlds.** It is a general character canvas.
4. **`terminal.Terminal` is the only writer.** `TerminalRenderer` produces a string; `Terminal.write` sends it.
5. **Worlds do not know the inspector.** `InspectorFactory` maps a world to its inspectors.

Known compromise: `structures.ParticleList` stores `particles.Particle` directly and `algorithms.Boids` takes `entities.Bird`, so those packages depend on the model classes. They are typed for readability in a viva rather than made generic. `BinaryMinHeap<T>` is generic because Dream III will reuse it.

## The frame loop

`Engine.loop()` runs once per rendered frame:

```
handleInput()       drain the command queue (filled by the input thread)
update(realDt)      Simulation.advance: 0..5 fixed steps of 1/30 s
renderFrame()       world paints layers 1-7 and flattens them
                    inspector paints layer 8; it is flattened on top
present()           diff against the screen, build one string, one write
sleep               until the next frame is due
```

Every phase is timed with `System.nanoTime()` and recorded in `Telemetry`.

### Fixed timestep

`Simulation` owns the clock. Real elapsed time, multiplied by the speed setting, is added to an accumulator. Each whole `DT` (1/30 second) in the accumulator buys exactly one `world.update(DT)`. At most five steps run per frame; a larger backlog is dropped.

Consequences:

- The simulation result depends only on the seed and the number of steps, never on frame rate. This is what makes runs reproducible and testable.
- `pause` is "advance zero steps". `step` is "advance one step". `speed 0.25` is "accumulate a quarter as fast".
- Painting is a pure function of world state, so a paused world is perfectly still, including the water.

### One world step

`ForgottenSky.update(dt)`:

1. Advance time; ease wind, fog and moonlight toward their targets (`Atmosphere`).
2. Pop and execute every event that is due (`EventScheduler` over `BinaryMinHeap`).
3. Drift stars and cloud and fog offsets.
4. Bob the islands by changing each island node's local `y`, then traverse the scene tree to refresh world positions.
5. Update the portal.
6. `Flock.update`: rebuild the spatial hash, compute Boids steering for every bird, then integrate.
7. Emit ambient particles and pending meteors.
8. `ParticleSystem.update`: traverse the linked list, move each particle, unlink the dead.

### One painted frame

`ForgottenSkyPainter.render`:

1. Clear layers 1 to 7.
2. Paint sky, mountains, fog, architecture, birds; route each particle to its layer.
3. Flatten layers 1 to 5 into the frame buffer.
4. `WaterSurface.sample` fills the reflection matrix from that flattened scene.
5. Paint the lake into layer 6.
6. Flatten layers 6 and 7 on top.

Then `Engine.renderFrame` applies the fade, lets the `Inspector` draw layer 8, and flattens it.

## Threads

Two threads:

- **Main thread**: everything above.
- **Input thread** (`lucid-input`, daemon): blocks in `readLine()` and appends lines to a `ConcurrentLinkedQueue`. It touches no other state.

The only shared object is that queue. A shutdown hook calls `Terminal.leave()`, which is synchronized and idempotent.

## Determinism

- `Rng` is SplitMix64. `Math.random()` and `java.util.Random` are not used anywhere.
- The world seed is forked into independent named streams: `layout`, `stars`, `terrain`, `islands`, `flock`, `particles`, `events`. Changing how one subsystem uses randomness does not disturb the others.
- Subsystems are generated in a fixed order.
- `ForgottenSky.generationHash()` fingerprints the static world; `stateHash()` fingerprints the whole simulation. Tests compare them across runs.

Reproducibility holds for the same seed, the same viewport size and the same engine version. The world is generated for the viewport it is given, so a different terminal size is a different composition.

## The universe

`Engine` owns one `Universe`. The universe owns the graph, the history stack and the dreams.

```
Engine ── Universe ── DreamGraph        adjacency lists, lockable edges, BFS, DFS
              │   ├── IntStack history  dreams left behind
              │   └── DreamWorld[3]     built on first entry, then kept
              └ current() ──► the only dream that is updated and painted
```

- **Lazy and preserved.** `Worlds.create` builds a dream the first time it is entered. The object is kept, so going back resumes the same state. Nothing updates a dream that is not current.
- **Travel.** `Engine.enterPortal`, `travelTo` and `dreamBack` change the current dream through `Universe.enter`, `route` and `back`, then install that dream's painter and inspectors and start a `Transition`.
- **The sealed edge.** `DreamWorld.consumeRiftSignal()` returns true once when a dream's rift opens. `Universe.poll()` runs after each batch of steps and unlocks the sky–void edge.
- **Rebuilding.** `Engine.rebuild(seed, worldId)` makes a new universe. `seed`, `regenerate`, `reset`, `demo` and `quality` all use it.
- **Seeds.** Each dream is built from the universe seed. A dream forks its own random streams by label, so dreams do not affect each other.

### Transitions

`Transition` takes a copy of the frame being left and, each frame, the live frame of the destination, and writes the mix into the back buffer. It reads no world state. It is driven by real time, like the intro, so it plays while the simulation is paused. While it plays, the destination dream is simulated normally.

### Laboratories

A concept inspector may return a `Lab` (`reset`, `step`, `finished`, `operations`, `status`). `Inspector` drives it from real time at a chosen rate, or one step per command. A lab holds its own instance of the algorithm, so stepping it does not change the dream. Tests check the state hash before and after.

### Presentation

`Presentation` is a list of stops. Each stop is a title, a line to say, and the commands to run. `presentation next` runs the next stop's commands through `CommandProcessor`, exactly as if they were typed. There is no second code path.

## Extension points

### Adding a dream world

1. Put it in its own package under `world`. Implement `DreamWorld` with a constructor `(long seed, int width, int height, Quality quality)`, a painter, a palette class and an event enum that implements `EventKind`.
2. Give it gates: `gates()` returns one `Gate` per portal with the target dream's id.
3. Register it in `Worlds` (id, title, short name, accent colour, `create`) and add its edges in `Universe`.
4. Put its inspectors in their own package behind an `InspectorProvider` and call it from `InspectorFactory.forWorld`. Add `Concept` constants for new structures.
5. Add a test class with `register(TestHarness)` and call it from `LucidTests.main`.
6. The loop, renderer, pause and step, telemetry and transitions need no change.

### Adding a particle type, an event or an inspector

- Particle: add a constant to `ParticleType`, a case in `ParticleSystem.move` if it needs its own motion (`FREE` leaves motion to the world), a spawn method in the world, and a case in the painter.
- Event: add a constant to the dream's event enum and a case in the dream's event handler (`ForgottenSky.execute`, `SilentForest.runEvent`, `CosmicVoid.execute`).
- Inspector: see [INSPECTOR.md](INSPECTOR.md).
