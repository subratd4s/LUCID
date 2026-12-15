# Boids Flocking

> Presentation notes for this concept: [docs/presentation/12_BOIDS.md](../presentation/12_BOIDS.md). These notes were written for Phase 01 and describe The Forgotten Sky: type `world sky` first. `show <concept>` shows one concept alone; `inspect <concept>` adds it to what is already shown. `demo` with no argument still restores seed 829104; `demo <concept>` opens a laboratory where one exists. Boids is offered only by the sky.

## What you see in the terminal

A flock of birds (`v`, `^`, `-` as the wings beat) crossing the sky. They gather into groups, turn together, split around the floating islands and re-form. No bird is a leader and no path is scripted.

With `inspect boids` one bird is followed. Its cell is highlighted, a dotted link runs to each of its real neighbours, and an arrow glyph is drawn three units ahead along its velocity. The label reads `BOIDS ALGORITHM  bird #k, n neighbours`. The panel prints the three steering vectors computed for that bird in the last simulation step. `next` follows the next bird.

## Where it lives in the code

| Class | File | Relevant members |
|---|---|---|
| `Boids` | `src/lucid/algorithms/Boids.java` | static `separation`, `alignment`, `cohesion`; private `steerToward`; nested `Params` |
| `Flock` | `src/lucid/entities/Flock.java` | `birds`, `params`, `hash`; `update(dt, time, wind)`; private `addEnvironment`; `select`, `selectedBird`, `selectedNeighbours`; static `column`, `row`; `ASPECT = 2.0` |
| `Bird` | `src/lucid/entities/Bird.java` | `position`, `velocity`, `acceleration`, `separation`, `alignment`, `cohesion`, `neighbourCount`, `flap` |
| `Vec2` | `src/lucid/math/Vec2.java` | `set`, `add`, `addScaled`, `sub`, `scale`, `length`, `lengthSq`, `normalize`, `limit`, `setMagnitude` |
| `BoidsInspector` | `src/lucid/inspector/BoidsInspector.java` | `annotate`, `describe`, `next` |

`Boids.Params` defaults: `perception = 9.0`, `separationRadius = 3.4`, `maxSpeed = 7.0`, `minSpeed = 3.2`, `maxForce = 9.0`, `separationWeight = 1.7`, `alignmentWeight = 1.0`, `cohesionWeight = 0.85`.

## Presentation-ready code

`src/lucid/algorithms/Boids.java`, methods `cohesion` and `steerToward`.

```java
public static void cohesion(Bird self, Bird[] birds, int[] neighbours, int count,
                            Params p, Vec2 out) {
    out.set(0, 0);
    if (count == 0) {
        return;
    }
    for (int i = 0; i < count; i++) {
        out.add(birds[neighbours[i]].position);
    }
    out.scale(1.0 / count);
    out.sub(self.position);
    steerToward(self, out, p);
}

private static void steerToward(Bird self, Vec2 desired, Params p) {
    if (desired.lengthSq() < 1e-12) {
        desired.set(0, 0);
        return;
    }
    desired.setMagnitude(p.maxSpeed);
    desired.sub(self.velocity);
    desired.limit(p.maxForce);
}
```

`src/lucid/entities/Flock.java`, method `update` (the part that applies the three rules to one bird `b`; neighbour search, statistics and integration are elided).

```java
for (Bird b : birds) {
    int found = hash.query(b.position.x, b.position.y, params.perception, candidates);
    int n = 0;
    // ... exact distance test fills neighbours[0..n)

    Boids.separation(b, birds, neighbours, n, params.separationRadius, params, b.separation);
    Boids.alignment(b, birds, neighbours, n, params, b.alignment);
    Boids.cohesion(b, birds, neighbours, n, params, b.cohesion);

    b.acceleration.set(0, 0);
    b.acceleration.addScaled(b.separation, params.separationWeight);
    b.acceleration.addScaled(b.alignment, params.alignmentWeight);
    b.acceleration.addScaled(b.cohesion, params.cohesionWeight);
    addEnvironment(b, time, wind);
}
```

## How it works

Boids is Craig Reynolds' 1987 model. Each bird looks only at the birds within its perception radius and applies three rules.

| Rule | Method | Desired direction |
|---|---|---|
| 1 Separation | `Boids.separation` | Away from neighbours closer than `separationRadius`. Each contributes `(dx / d², dy / d²)`, so the nearest push hardest. |
| 2 Alignment | `Boids.alignment` | The average velocity of the neighbours. |
| 3 Cohesion | `Boids.cohesion` | From this bird toward the average position of the neighbours. |

```
   separation            alignment             cohesion
    o   o                 ->  ->                 o     o
      \ |                   ->                     \  /
   <--- v                 v ->                  v --> x   (centre of neighbours)
   steer away         match their heading      steer toward the centre
```

Each rule produces a desired direction. `steerToward` turns it into a bounded force: scale the desired vector to `maxSpeed`, subtract the bird's current velocity, and limit the result to `maxForce`. This is "steering = desired velocity - current velocity".

`Flock.update` runs three phases per simulation step:

1. **Rebuild the spatial hash** from the current positions (see `06-spatial-hash.md`).
2. **Compute**. For every bird: query the hash for candidates, keep those within `perception` by an exact distance test, run the three rules, and sum them with their weights into `acceleration`. Then `addEnvironment` adds forces that are not part of Boids: a turn-back force near the edges of the sky, a push away from island bounding boxes, a slowly changing noise flow field, and wind.
3. **Integrate**. For every bird: add `acceleration * dt` to velocity, damp vertical velocity slightly, clamp speed to `[minSpeed, maxSpeed]`, add `velocity * dt` to position, and advance the wing-beat phase.

Phases 2 and 3 are separate loops on purpose. All accelerations are computed from the same snapshot of positions before any bird moves, so the result does not depend on the order of the birds in the array.

Units: a terminal cell is about twice as tall as it is wide. Birds are simulated in square world units and the screen row is `position.y / ASPECT`, with `ASPECT = 2.0`. Otherwise distances would reach twice as far vertically and the flock would look squashed.

The three unweighted steering vectors are stored on each `Bird`. That is what the inspector prints.

## Complexity

n = birds, k = neighbours of one bird, c = candidates returned by the hash for one bird.

| Operation | Time | Space | Why |
|---|---|---|---|
| `separation`, `alignment`, `cohesion` | O(k) each | O(1) | One loop over the neighbour index array; results go into a caller-supplied `Vec2`. |
| `steerToward` | O(1) | O(1) | A fixed number of vector operations. |
| Neighbour search for one bird | O(c) | O(1) | One hash query, then one distance test per candidate. |
| `Flock.update` (whole flock) | O(n) rebuild + O(n x c) compute + O(n) integrate | O(1) extra | Each bird is handled once per phase. With birds spread out, c is much smaller than n. |
| Worst case for `Flock.update` | O(n²) | O(1) extra | If every bird is inside every other bird's perception radius, each has n - 1 true neighbours and no structure can avoid looking at them. |
| `addEnvironment` | O(number of islands) | O(1) | One bounding-box test per obstacle. |
| Storage | - | O(n) | The `Bird` objects and three `int[count]` work arrays, all allocated in the constructor. A step allocates nothing. |

The bird count is `MathUtil.clamp(width / 4, 14, 42)`, so 30 birds at a width of 120.

## Why this structure here

- Flocking is an emergent result. Three short local rules replace any scripted path, and the flock reacts to islands, wind and world size without special cases.
- A scripted flight path would repeat, would ignore the islands of a new seed, and would have nothing to show in an inspector.
- A leader-follower model needs a leader and a way to pick one. In Boids every bird runs the same code.
- The rules need "who is near me?" for every bird on every step. Answering that by comparing all pairs is O(n²). The engine pairs Boids with a spatial hash so that only nearby cells are examined.
- All vectors are mutable `Vec2` objects reused in place. Creating a new vector per operation would allocate hundreds of short-lived objects per step.

## Live classroom demonstration

1. Type `demo`, then `inspect boids`.
2. Point at the highlighted bird, the dotted links to its neighbours and the arrow ahead of it. The neighbour count in the label equals the number of links.
3. Read the panel: `Position`, `Velocity`, `Neighbours ... within radius 9.0`, then the three steering vectors with their weights (`×1.70`, `×1.00`, `×0.85`) and the resulting `Acceleration`.
4. Type `speed 0.25`. Watch the bird join or leave a group. When it has 0 neighbours, alignment and cohesion read `(+0.00, +0.00)`. When a bird comes very close, separation becomes non-zero and points away from it.
5. Type `pause`, then `step` several times (or press Enter alone). Each step recomputes the vectors. Point out that the velocity changes by a small amount per step, in the direction of the acceleration.
6. Type `next` a few times. The reply is `following bird #k`. The panel switches immediately. The neighbour links for the new bird appear after the next `step`, because they are recorded during the simulation step.
7. Type `resume` and `speed 1`. Type `event wind`. Within a few seconds the wind target flips and the flock's drift changes; wind is one of the environment forces added after the three rules.
8. Type `inspect spatial` to show the grid that finds the neighbours (see `06-spatial-hash.md`), then `inspect off`.

## Likely viva questions

1. **What are the three rules?**
   Separation steers away from neighbours closer than `separationRadius`. Alignment steers toward the neighbours' average velocity. Cohesion steers toward the neighbours' average position. They are `Boids.separation`, `Boids.alignment` and `Boids.cohesion`.

2. **How is a rule's output turned into movement?**
   `steerToward` sets the desired vector to `maxSpeed`, subtracts the current velocity and limits the result to `maxForce`. `Flock.update` sums the three forces with their weights into `acceleration`, then integrates velocity and position.

3. **Why are there two loops over the birds, compute and integrate?**
   So every bird reacts to the same snapshot of the flock. If positions were updated inside the first loop, later birds would see some neighbours already moved and the result would depend on array order.

4. **What does a bird know about the flock?**
   Only the birds within `perception` (9.0 world units) of its own position. There is no global state, no leader and no target point.

5. **What is the time complexity of one step?**
   Building the hash is O(n) and integration is O(n). The compute phase is O(n x c), where c is the number of candidates per query. Brute force would be O(n²); the worst case is still O(n²) if all birds crowd together.

6. **Why is separation weighted by 1/d?**
   The code adds `(dx / d², dy / d²)`, which is the unit direction away from the neighbour scaled by 1/d. A very close neighbour pushes much harder than one at the edge of the radius.

7. **Why do birds not fly off the screen or through islands?**
   `Flock.addEnvironment` adds a turn-back acceleration inside a margin at each edge of the flight volume, and a push away from the centre of any island bounding box the bird enters. These are separate from the three Boids rules.

8. **Is the flock deterministic?**
   Yes. Initial positions come from a seeded `Rng`, the flow field from seeded `Noise`, and the simulation uses a fixed timestep of 1/30 s. The same seed and number of steps give the same state.

## Tested by

In `tests/lucid/tests/LucidTests.java`:

- `boidsVectors` ("separation, alignment and cohesion vectors") - direction of each rule for a two-bird setup, the force limit, zero output beyond the separation radius and with no neighbours, and the `Vec2` helpers
- `flockStability` ("flock stays finite and inside the sky") - 1800 steps: positions are numbers and stay in range, speeds stay within `minSpeed` and `maxSpeed`, birds find neighbours, one hash query per bird per step
- `sameSeedSameSimulation` ("same seed and steps give the same simulation state") - the state hash includes bird positions and velocities
- `inspectorConcepts` ("every concept annotates and reports real data") - checks the panel shows the live followed bird and that `next` selects another bird
