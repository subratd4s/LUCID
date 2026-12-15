# 12 - Boids and the Spatial Hash

## 1. Concept name

The Boids flocking algorithm, and the spatial hash (uniform-grid hash table) that finds each bird's neighbours.

## 2. Academic definition

Boids (Craig Reynolds, 1987) is an agent-based model of flocking. Each agent looks only at the agents near it and applies three steering rules:

1. **Separation**: steer away from neighbours that are too close.
2. **Alignment**: steer toward the average velocity of the neighbours.
3. **Cohesion**: steer toward the average position of the neighbours.

No agent leads, and no global shape is stored. The flock is an emergent result of the local rules.

A spatial hash divides space into square cells of a fixed size. The integer coordinates of a point's cell are hashed to a bucket of a hash table, and each bucket holds the items whose cells hash there. A "who is within radius r of this point?" query then inspects only the cells the query circle overlaps, not every item.

## 3. Why LUCID uses it

The birds of the Forgotten Sky should look alive without a scripted flight path. Boids gives that with three short functions.

The costly part of Boids is finding the neighbours. Comparing every bird with every other bird is n(n - 1) distance tests per step. The spatial hash reduces that to the birds in the nine cells around each bird.

The same `SpatialHash` class is used a second time in the Silent Forest, with different items and a different rule: each firefly asks for the fireflies within `SEPARATION` = 2.6 units and moves away from them, so the swarm does not clump.

`SpatialHash` is hand-written, including its hash function and collision handling. It is the project's own hash table, in contrast to the `java.util.HashMap` in the void ([08_HASHMAP.md](08_HASHMAP.md)).

## 4. Which dream demonstrates it

| Dream | Command | Inspector class | Label | In overview | Laboratory |
|---|---|---|---|---|---|
| Sky | `show boids` | `BoidsInspector` | `BOIDS ALGORITHM` | yes | no |
| Sky | `show spatial` | `SpatialHashInspector` | `SPATIAL HASH` | no (ask by name) | no |
| Forest | `show spatial` | `FireflyHashInspector` | `SPATIAL HASH` | no (ask by name) | no |

`boids` is offered only by the sky. In the forest or the void, `show boids` replies that the concept is not used by this dream and names the sky. Note that `show hash` and `show map` open the hash map inspector, not this one; the word for this one is `spatial`.

## 5. Which visual object it controls

- Sky: the position and heading of every bird. The number of birds is `clamp(width / 4, 14, 42)`: 30 at a width of 120 columns.
- Forest: the spacing between fireflies.

## 6. Exact source file

- `src/lucid/algorithms/Boids.java`
- `src/lucid/entities/Flock.java`, `src/lucid/entities/Bird.java`
- `src/lucid/structures/SpatialHash.java`
- Forest use: `src/lucid/world/forest/SilentForest.java` (field `fireflyHash`, constants `SEPARATION`, `HASH_CELL`)
- Inspectors: `src/lucid/inspector/BoidsInspector.java`, `src/lucid/inspector/SpatialHashInspector.java`, `src/lucid/inspector/forest/FireflyHashInspector.java`

## 7. Exact class and method

- `Boids.separation(Bird self, Bird[] birds, int[] neighbours, int count, double radius, Params p, Vec2 out)`
- `Boids.alignment(Bird self, Bird[] birds, int[] neighbours, int count, Params p, Vec2 out)`
- `Boids.cohesion(Bird self, Bird[] birds, int[] neighbours, int count, Params p, Vec2 out)`
- `Boids.steerToward(Bird self, Vec2 desired, Params p)` (private)
- `Flock.update(double dt, double time, double wind)`
- `SpatialHash.bucketIndex(int cx, int cy)`, `SpatialHash.insert(int id, double x, double y)`, `SpatialHash.query(double x, double y, double radius, int[] out)`

## 8. Java code from the implementation

`Boids.cohesion` and `Boids.steerToward`, complete.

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

`Flock.update`, step 2: the neighbour search and the three rules for one bird. The statistics lines and the copy of the selected bird's neighbours are elided.

```java
for (Bird b : birds) {
    int found = hash.query(b.position.x, b.position.y, params.perception, candidates);
    int n = 0;
    for (int k = 0; k < found; k++) {
        int j = candidates[k];
        if (j == b.id) {
            continue;
        }
        double dx = birds[j].position.x - b.position.x;
        double dy = birds[j].position.y - b.position.y;
        if (dx * dx + dy * dy <= perception2) {
            neighbours[n++] = j;
        }
    }
    // ...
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

`SpatialHash.bucketIndex` and `SpatialHash.insert`, complete.

```java
public int bucketIndex(int cx, int cy) {
    int h = (cx * 73856093) ^ (cy * 19349663);
    h ^= h >>> 15;
    return h & mask;
}

/** Inserts item {@code id} at the head of its cell's chain. O(1). */
public void insert(int id, double x, double y) {
    int cx = cellOf(x);
    int cy = cellOf(y);
    int b = bucketIndex(cx, cy);
    itemCellX[id] = cx;
    itemCellY[id] = cy;
    next[id] = bucketHead[b];
    bucketHead[b] = id;
    itemCount++;
}
```

`SpatialHash.query`, complete.

```java
public int query(double x, double y, double radius, int[] out) {
    int minX = cellOf(x - radius);
    int maxX = cellOf(x + radius);
    int minY = cellOf(y - radius);
    int maxY = cellOf(y + radius);
    int n = 0;
    for (int cy = minY; cy <= maxY; cy++) {
        for (int cx = minX; cx <= maxX; cx++) {
            for (int id = bucketHead[bucketIndex(cx, cy)]; id != -1; id = next[id]) {
                if (itemCellX[id] == cx && itemCellY[id] == cy && n < out.length) {
                    out[n++] = id;
                }
            }
        }
    }
    queries++;
    candidates += n;
    return n;
}
```

## 9. Explanation of the code

**A rule.** `cohesion` averages the neighbours' positions and subtracts the bird's own position: a vector pointing at the local centre. `steerToward` turns any desired direction into a bounded force: set its length to the maximum speed, subtract the current velocity, and limit the result to `maxForce`. `alignment` does the same with the average velocity. `separation` sums vectors pointing away from each neighbour closer than `separationRadius`, weighted by 1 / distance.

**One step of the flock.** `Flock.update` has three passes.

1. Clear the hash and insert every bird: O(n).
2. For each bird, query the hash for candidates, keep those really within `perception`, compute the three rule vectors, and add them with their weights (separation 1.7, alignment 1.0, cohesion 0.85). `addEnvironment` then adds forces that are not part of Boids: stay inside the sky, avoid islands, a slow flow field, wind.
3. Integrate: add acceleration to velocity, clamp the speed between `minSpeed` and `maxSpeed`, move.

Pass 3 is separate from pass 2 so that every bird reacts to the same snapshot. The result does not depend on the order of the birds.

**The hash table.** `bucketHead[b]` is the first item id in bucket `b`, or -1. `next[id]` is the next item in the same bucket. The chains are threaded through `int` arrays; there are no node objects. The number of buckets is a power of two (at least twice the capacity), so `h & mask` replaces a modulo.

**Insert.** Compute the cell, hash it, and put the item at the head of the bucket's chain. The item's cell coordinates are stored beside it.

**Query.** Work out the range of cells the circle's bounding square overlaps. For each cell, walk its bucket's chain. Two different cells can hash to the same bucket, so each chained item is accepted only if its stored cell equals the cell being asked for. The result is a list of candidates; the caller still applies the exact distance test.

In the sky the cell size equals the perception radius (9.0), so a query always covers 3 x 3 cells.

## 10. Time complexity

n = birds (or fireflies), k = items in the cells a query overlaps.

| Operation | Time |
|---|---|
| `SpatialHash.clear` | O(buckets): one `Arrays.fill` |
| `SpatialHash.insert` | O(1) |
| Rebuild per step | O(n + buckets) |
| `SpatialHash.query` | O(cells overlapped + length of their chains); about O(k) when collisions are few |
| Each Boids rule | O(neighbours of that bird) |
| `Flock.update` | O(n x k) |
| Brute-force neighbour search, for comparison | O(n²) |

**Worst case.** If every bird is in the same few cells, k = n and the step is O(n²) again. The hash helps only when the items are spread over many cells.

What one run on the development machine showed (`java -jar lucid.jar --world sky --headless --frames 600 --size 120x30`): `Hash queries 30 / step` and `candidates 12.1 / query`, with 30 birds. Brute force would test 29 others per bird. So at this flock size, in that run, the hash avoided a little over half of the distance tests. The saving is real but modest, because 30 birds in loose groups often share cells.

## 11. Space complexity

`SpatialHash`: O(capacity + buckets) `int`s: three arrays of the capacity and one of the bucket count, allocated once. For 30 birds the table has 64 buckets. `Flock`: three scratch `int` arrays of n and the `Bird` objects. Each `Bird` keeps its last three rule vectors so the inspector can show them. Nothing is allocated per step.

## 12. Important limitations

- **Boids is a heuristic model, not physics and not an optimisation.** The weights and radii in `Boids.Params` are tuning values chosen by eye.
- **The birds do more than the three rules.** `Flock.addEnvironment` adds boundary, obstacle, flow-field and wind forces. Without them the flock would leave the screen.
- **The flock is small.** With 14 to 42 birds, brute force would also be fast enough. The hash is there to show the technique and its counted saving, not because the frame rate needs it at this size.
- **The hash is rebuilt every step.** There is no incremental update when a bird changes cell.
- **Fixed capacity and fixed table size.** `SpatialHash` never resizes. Item ids must be below the capacity given to the constructor.
- **Collisions cost time, not correctness.** Items from another cell in the same bucket are skipped by the cell comparison, but the chain still has to be walked.
- **The query returns candidates in a square of cells**, not a circle. The caller must do the distance test.
- **A too-small output array truncates silently**: `query` stops writing when `out` is full. The callers size their arrays to the item count, so this does not happen in LUCID.
- **Neither inspector has a laboratory.** `demo boids` replies `boids has no step-by-step laboratory; showing its inspector`. Use `pause` and `step` to advance the flock one step at a time.
- A quadtree would be an alternative neighbour structure. LUCID has one, but it is used for gravity in the void, not for the birds.

## 13. Terminal commands to show it

Sky, the rules:

```
world sky
show boids
next
pause
step
step
resume
```

`show boids` follows one bird. Its neighbours are highlighted and linked to it, and an arrow shows its heading. The label reads `BOIDS ALGORITHM  bird #<id>, <n> neighbours`. The panel shows position, velocity, `Neighbours n within radius 9.0`, and the three steering vectors with their weights, then the resulting acceleration. `next` replies `following bird #<id>`. With `pause` and `step` the vectors can be read one step at a time.

Sky, the hash:

```
show spatial
next
inspect off
```

The label reads `SPATIAL HASH  cell (cx,cy) → bucket b`. The shaded block is the cells searched for the followed bird; the digits are birds per cell. The panel shows `Cell size 9.0 units (= perception)`, `Hash table 64 buckets` (for 30 birds), `Buckets in use`, `Longest chain`, and for the last step `Queries`, `Candidates tested`, `True neighbours`, `Brute force n × (n-1)` and `Work avoided`.

Forest, the same class with fireflies:

```
world forest
show spatial
next
inspect off
```

The panel shows `Cell size 4 x 4 units = 4 columns x 2 rows`, the number of fireflies, and `Too close (pushed)`: the pairs that the separation rule moved apart in the last step. `next` replies `following firefly i of n`. `event fireflies` schedules a firefly emergence through the event queue.

## 14. A short classroom explanation

"Nobody steers these birds. Each one looks at the birds within nine units and follows three rules: do not crowd them, fly the way they fly, stay near their centre. The panel shows the three vectors for this one bird, and they add up to its acceleration. The flock shape comes out of that; it is not stored anywhere. To find the neighbours I do not compare every bird with every other bird. Space is cut into cells, each bird is hashed into a bucket by its cell, and a bird only looks in the nine cells around it. The panel counts the distance tests actually made against the n times n minus one that brute force would need."

## 15. Likely viva questions and answers

1. **What are the three rules?**
   Separation, alignment and cohesion. Each produces a steering vector from the neighbours only. `Flock.update` adds them with weights 1.7, 1.0 and 0.85.

2. **What does "emergent" mean here?**
   The flock's shape and direction are not variables in the program. Only single birds are updated, each from its own neighbours. Groups forming, splitting and turning together is a result, not an instruction.

3. **Why two passes, one for acceleration and one for movement?**
   So every bird reads the same snapshot of positions and velocities. If birds moved while others were still computing, the result would depend on array order.

4. **How does your hash function work?**
   `(cx * 73856093) ^ (cy * 19349663)`, then `h ^= h >>> 15`, then `& mask`. The two large primes spread the two coordinates over the bits; the shift mixes high bits into the low ones; the mask keeps the low bits because the table size is a power of two.

5. **How are collisions handled?**
   Separate chaining. Items in one bucket are linked through the `next` array. Each item stores its cell coordinates, and `query` accepts an item only if they match the cell being asked for. So two cells sharing a bucket are never confused.

6. **Is the spatial hash faster than brute force in your program?**
   It does fewer distance tests: in one run, about 12 candidates per query against 29 for brute force with 30 birds. I have not measured a wall-clock difference, and at this size there may be none worth having. The benefit grows with the number of items and with how spread out they are. The forest uses the same class for a larger set: 173 fireflies in one run.

7. **Why rebuild the table every step?**
   Clearing is one `Arrays.fill` over the buckets and each insert is O(1), so a rebuild is O(n + buckets). Tracking which birds changed cell would need removal from a singly linked chain and is not cheaper at this size.

8. **Why choose the cell size equal to the perception radius?**
   Then a query circle can only touch the bird's own cell and its eight neighbours: 3 x 3 cells. Smaller cells would mean more cells per query; larger cells would mean more birds per cell. The forest makes a different choice: cell 4.0 with query radius 2.6.
