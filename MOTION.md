# Motion

The rules that govern movement and timing. The aim is a world that seems to breathe: always moving, never busy.

## Principles

1. **Everything is a function of simulation time.** No animation reads the wall clock. Pausing freezes every element; stepping advances every element by exactly 1/30 second.
2. **Nothing snaps.** State changes ease toward a target. Brightness fades in and out. The only instant events are a meteor appearing and a bird's wing glyph changing.
3. **Nothing moves in unison.** Every star, particle, lamp and island has its own phase and rate, drawn from the seed.
4. **Slow is the default.** Most motion is far below one cell per second. Fast motion (meteors, birds) is rare and brief, which is why it is noticed.
5. **Motion has a cause.** Wind moves clouds, fog, dust and nudges birds. Moonlight strength changes the halo, the glitter on the lake and the stone. An event changes a target; the world drifts there.

## Timing

| Quantity | Value | Where |
|---|---|---|
| Simulation step | 1/30 s, fixed | `Simulation.DT` |
| Target frame rate | 30 fps, `--fps` 5 to 60 | `Config.fps` |
| Maximum catch-up | 5 steps per frame | `Simulation.MAX_STEPS_PER_FRAME` |
| Speed range | 0.05x to 8x | `CommandProcessor.speed` |

## Easing

`MathUtil.approach(current, target, rate, dt)` closes a fixed fraction of the remaining gap per second, independent of frame rate.

| Value | Rate | Feels like |
|---|---|---|
| Wind | 0.25 | Turns over about ten seconds. |
| Fog density | 0.18 | Rolls in or clears over about fifteen seconds. |
| Moonlight | 0.15 | A slow change of mood. |
| Portal energy | 0.7 | Wakes in a few seconds, sleeps as slowly. |

`MathUtil.envelope(u, in, out)` gives particles a fade-in, hold and fade-out over their normalised lifetime, so nothing pops into or out of existence.

## Element by element

### Stars

- Three depth layers. Brightness is `base × (0.74 + 0.18·sin(t·rate + phase) + 0.08·sin(t·rate·0.37 + phase·2.3))`: two incommensurate sine waves, so the twinkle never visibly repeats and never reaches zero.
- Rate is 0.5 to 2.2 radians per second per star.
- The glyph never changes; only the colour's brightness does.
- Horizontal drift is 0.015, 0.035 and 0.06 cells per second for far, middle and near layers, wrapping at the edge. That is one cell every 17 to 67 seconds: parallax you sense rather than see.

### Clouds and fog

- Clouds are a noise field scrolled by `cloudOffset`, which advances with the wind. They are drawn as a wash that dims the stars behind them.
- The fog band is a second noise field near the horizon, scrolled faster than the clouds. Its height and opacity follow fog density.
- Fog particles are soft elliptical patches drifting at 0.8 × wind, living 18 to 36 seconds.

### Islands

- Each island bobs by `round(0.62 · sin(2πt / period + phase))` rows with a period of 34 to 58 seconds. The result is 0 for most of the cycle and ±1 briefly at the extremes.
- Only the island node's `y` changes. Rock, temple, columns, chains and lanterns follow because their positions are relative to it in the scene tree.
- Lamps and lanterns flicker with the product of two sines whose phases depend on the lamp's position.

### Water

Three layers of motion, all in `WaterSurface`:

- **Sideways displacement** of the reflection: three sine waves with different wavelengths and speeds, growing stronger toward the viewer.
- **Vertical ripple** of the mirrored row: half a row at most.
- **Wave height**: long horizontal bands sliding slowly, modulating brightness by about ±16 percent and placing short ripple marks on crests.

On top of that the moon's glitter path sparkles where a slowly drifting noise field exceeds a threshold that depends on distance from the path's centre line. Sparkles slide and fade; they do not flash.

### Birds

- Boids steering with speed kept between 3.2 and 7.0 units per second and steering force limited to 9.0.
- Vertical velocity is damped (`× (1 − 0.5·dt)`) so flight is mostly level.
- Soft walls: within 18 units of a side or 5 units of top or bottom, a turning force grows linearly. Birds curve away from edges instead of bouncing.
- Islands push birds outward when they come within 3 units.
- A slow flow field from noise gives the flock a wandering purpose.
- Wing beat: the glyph cycles `v`, `-`, `^` from `sin(flap)`; the flap rate rises with speed.

### Particles

| Type | Motion | Lifetime |
|---|---|---|
| Stardust | Sinks at 0.2 to 0.65 rows/s with a gentle sideways sway; twinkles. | 7 to 14 s |
| Dust | Carried at 0.55 × wind over the lake; faint vertical wobble. | 9 to 16 s |
| Firefly | Heading steered by two slow sines, damped; blinks with `max(0, sin)²`. | 9 to 18 s |
| Fog | Drifts at 0.8 × wind. | 18 to 36 s |
| Meteor | 30 to 46 cells/s across, 8 to 14 rows/s down; burns out above the horizon. | up to 3 s |
| Meteor trail | Stationary; fades linearly. | 0.45 s |
| Portal spark | Velocity rotated each step, so it spirals outward and upward. | 1.5 to 3.2 s |

Ambient populations are held near a target count by a per-second spawn chance, so they refill gradually rather than in bursts.

### Events

Each recurring event schedules its successor when it runs.

| Event | First occurrence | Then every | Effect |
|---|---|---|---|
| Wind change | 6 to 10 s | 22 to 45 s | New wind target, either direction, 0.4 to 2.8 cells/s. |
| Meteor shower | 11 to 16 s | 40 to 80 s | 4 to 9 meteors, 0.25 to 1.1 s apart, all in one direction. |
| Fog shift | 17 to 23 s | 28 to 55 s | Alternates between thick and thin fog. |
| Portal awakening | 25 to 31 s | 55 to 95 s | Portal glows for 14 to 22 s, then sleeps. |
| Moonlight transition | 33 to 41 s | 40 to 75 s | Alternates between dimmer and brighter moonlight. |

The first minute is front-loaded on purpose: a live demonstration shows every event type quickly.

### Opening

Driven by real time, about 8.4 seconds: stars appear individually over the first 4.5 s; the five letters of the wordmark fade in 0.32 s apart from 2.0 s; a hairline grows from 3.8 s; the tagline fades in from 4.6 s; everything fades out over the last 1.6 s. The dream then fades in over 2.5 s with a squared curve, so it lingers in darkness first.

### Travel between dreams

Driven by real time, 3.8 seconds (`Transition.DURATION`). Enter skips it.

| Part | Share of the duration | What happens |
|---|---|---|
| Dissolve | 0 to 42% | The dream being left ripples; cells break into motes that fall into its portal, nearest first. |
| Darkness | 42 to 60% | Black. The next dream's name and tagline, letter-spaced, in its accent colour. |
| Reveal | 60 to 100% | The next dream grows outward from its arrival portal with a ragged edge. The title fades. |

## The Silent Forest

- **Trees.** Trunks and the thickest limbs do not move. Branches past a stiffness depth sway with the wind, each with its own phase, faster the deeper they are. `BranchNode.pose` recomputes positions from the root each frame.
- **Fireflies.** Each wanders with its own phase, is pulled gently to an attractor, and is pushed away from neighbours closer than 2.6 cells (`SilentForest.SEPARATION`), found through a spatial hash with 4-cell buckets. They blink.
- **Creatures.** They walk cell to cell along a path, pause, and choose a new goal. They do not turn instantly: position is interpolated between cells.
- **River.** Glints move downstream. Ponds are still and glow.
- **Pulse.** A ring of light spreads from a mushroom cluster at 13 cells per second, 3.2 cells wide.

| Event | First occurrence | Then every |
|---|---|---|
| Wind change | 5 to 8 s | 22 to 44 s |
| Firefly emergence | 9 to 13 s | 34 to 60 s |
| Bioluminescent pulse | 15 to 20 s | 38 to 64 s |
| Fog shift | 22 to 27 s | 30 to 55 s |
| Creature migration | 30 to 36 s | 70 to 110 s |
| Gate stirring | 39 to 45 s | 40 to 70 s |
| Light change | 48 to 55 s | 50 to 85 s |

## The Cosmic Void

- **Bodies.** Leapfrog integration at the fixed step. Inner bodies orbit visibly faster than outer ones, because that is what gravity does.
- **Trails.** One position every 2 steps into a 96-slot circular buffer: 6.4 seconds of orbit, fading from the newest entry to the oldest.
- **Disc.** Brightness comes from the density of bodies per cell, blurred. It shimmers because the bodies move.
- **Camera.** Follows the hole, so the hole stays put while everything else moves.
- **Meteors and dust.** Particles, not bodies. Dust is steered around the hole.

| Event | First occurrence | Then every |
|---|---|---|
| Gravity shift | 8 to 12 s | 30 to 55 s |
| Meteor shower | 14 to 20 s | 38 to 70 s |
| Dust surge | 23 to 29 s | 50 to 85 s |
| A body arrives | 31 to 38 s | 45 to 80 s |
| Nebula light transition | 41 to 49 s | 45 to 80 s |
| Rift formation | 53 to 64 s | 70 to 110 s |

## The laboratory

A laboratory runs at 30 steps per second by default (`lab speed <n>` changes it). It is driven by real time, so it runs while the dream is paused.

## Rules for new motion

- Derive it from `world.time()` or integrate it in `update(dt)`. Never use `System.nanoTime()` in world or painter code.
- Give every instance its own phase from the seed.
- Prefer changing a target and easing over setting a value.
- If it would draw the eye, make it rare.
