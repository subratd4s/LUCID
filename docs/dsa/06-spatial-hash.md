# Spatial Hashing

> Presentation notes for this concept: [docs/presentation/12_BOIDS.md](../presentation/12_BOIDS.md). These notes were written for Phase 01 and describe The Forgotten Sky: type `world sky` first. `show <concept>` shows one concept alone; `inspect <concept>` adds it to what is already shown. `demo` with no argument still restores seed 829104; `demo <concept>` opens a laboratory where one exists. The same `SpatialHash` class also separates the fireflies in The Silent Forest (`show spatial` there). For the contrast with the `java.util.HashMap` used in the void, see [docs/presentation/08_HASHMAP.md](../presentation/08_HASHMAP.md). Note that the command words `hash` and `map` mean the hash map; this concept is `spatial`.

## What you see in the terminal

In Immersive Mode, nothing directly. The spatial hash is the structure that lets every bird find its neighbours without comparing itself to every other bird. Its effect is that the flock runs cheaply.

With `inspect spatial` the grid becomes visible. `┼` marks the corners of the grid cells across the sky. A digit next to a corner is the number of birds in that cell. A shaded block shows the cells searched for the followed bird. The label reads `SPATIAL HASH  cell (cx,cy) → bucket b`. The panel compares the work done in the last step with brute force.

## Where it lives in the code

| Class | File | Relevant members |
|---|---|---|
| `SpatialHash` | `src/lucid/structures/SpatialHash.java` | arrays `bucketHead`, `next`, `itemCellX`, `itemCellY`; `clear`, `cellOf`, `bucketIndex`, `insert`, `query`, `countInCell`, `occupiedBuckets`, `longestChain`, `resetStats`, counters `queries`, `candidates` |
| `Flock` | `src/lucid/entities/Flock.java` | `hash` (built as `new SpatialHash(params.perception, count)`); `update` phases 1 and 2; `lastQueries`, `lastCandidates`, `lastNeighbourLinks` |
| `SpatialHashInspector` | `src/lucid/inspector/SpatialHashInspector.java` | `annotate`, `describe`, `next` |

## Presentation-ready code

`src/lucid/structures/SpatialHash.java`, methods `bucketIndex` and `insert`.

```java
public int bucketIndex(int cx, int cy) {
    int h = (cx * 73856093) ^ (cy * 19349663);
    h ^= h >>> 15;
    return h & mask;
}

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

`src/lucid/structures/SpatialHash.java`, method `query`.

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

## How it works

Space is cut into square cells of side `cellSize`. Three steps take a position to a bucket:

```
position (x, y)
   |  cellOf: floor(v / cellSize)
   v
grid cell (cx, cy)
   |  bucketIndex: (cx * 73856093) ^ (cy * 19349663), mixed, then & mask
   v
bucket b  ->  bucketHead[b] = id  ->  next[id] = id'  ->  next[id'] = -1
```

The table uses separate chaining, but there are no node objects. Items are identified by an integer id (the bird's index). Four `int` arrays hold everything:

- `bucketHead[b]` is the id of the first item in bucket `b`, or `-1` if the bucket is empty.
- `next[id]` is the id of the next item in the same bucket, or `-1` at the end of the chain.
- `itemCellX[id]` and `itemCellY[id]` remember which grid cell the item was inserted into.

`insert` puts the item at the head of its bucket's chain. Two assignments do it: the item's `next` takes the old head, and the head becomes the item.

`query` works out which cells the circle `(x, y, radius)` overlaps, from `cellOf(x - radius)` to `cellOf(x + radius)` on each axis. For each of those cells it walks the chain of the cell's bucket.

Two different cells can hash to the same bucket. That is a collision. So each chained item is checked against the wanted cell (`itemCellX[id] == cx && itemCellY[id] == cy`) before it is accepted. Without that check a bird from a far-away cell could be returned.

The ids returned are **candidates**, not neighbours. A cell is square and the perception area is a circle, so `Flock.update` still applies the exact test `dx * dx + dy * dy <= perception2` to each candidate.

In `Flock`, the cell size equals the perception radius (9.0). A circle of radius 9 therefore overlaps 2 or 3 cells on each axis: at most a 3 x 3 block. The number of buckets is the smallest power of two that is at least twice the capacity, with a minimum of 16. A power of two lets `& mask` replace the modulo operation.

The hash is rebuilt from scratch on every simulation step: `clear()` (one `Arrays.fill` on `bucketHead`), then one `insert` per bird. Birds move every step, so this is simpler and cheaper than tracking which birds changed cell.

## Complexity

n = items, B = buckets, k = items in the cells overlapped by one query.

| Operation | Time | Space | Why |
|---|---|---|---|
| `cellOf`, `bucketIndex` | O(1) | O(1) | One division and floor; two multiplications, XOR, shift and mask. |
| `insert` | O(1) | O(1) | Insertion at the head of the chain; no search. |
| `clear` | O(B) | O(1) | One `Arrays.fill` over `bucketHead`. The `next` array does not need clearing. |
| Rebuild (clear + n inserts) | O(B + n) = O(n) | O(1) | B is at most about 4n by construction. |
| `query` | O(cells overlapped + chain lengths) = O(k) expected | O(1) | Only the overlapped cells are visited. With a good hash the chains contain little besides the items of those cells. |
| `query`, worst case | O(n) | O(1) | If all items are in the overlapped cells, or all collide into the same buckets, every item is walked. |
| All neighbours for all items | O(n x k) expected, O(n²) worst | O(1) extra | One query per item. |
| `countInCell` | O(chain length) | O(1) | Walks one bucket. |
| `occupiedBuckets`, `longestChain` | O(B + n) | O(1) | Scan every bucket; used only by the inspector panel. |
| Storage | - | O(B + n) | Four `int` arrays allocated once in the constructor; no per-item objects. |

At a width of 120 the code creates 30 birds and 64 buckets. Brute force would be 30 x 29 = 870 ordered pair tests per step. The panel shows the actual `Candidates tested` beside that figure.

## Why this structure here

- Boids asks "who is within radius r of me?" for every bird on every step. Without an index that is all pairs: O(n²) per step.
- A plain 2D array of cells would also work for a bounded sky, but each cell needs a growable list, and birds briefly leave the nominal area near the edges. Hashing the cell coordinates handles any coordinate, including negative ones, with a fixed-size table.
- A `java.util.HashMap` from cell to `List` of birds would allocate boxed keys and list objects, and it would have to be emptied and refilled 30 times per second. The array version allocates nothing after construction.
- A quadtree adapts to uneven density, but the birds have one fixed query radius. A uniform grid with cell size equal to that radius is the simpler match. LUCID does have a quadtree (`src/lucid/structures/QuadTree.java`), but it serves gravity in The Cosmic Void, not neighbour search for the birds.
- Rebuilding each step costs O(n) with a very small constant. Incrementally moving birds between cells would need removal from the middle of a chain, which this layout does not support cheaply.

## Live classroom demonstration

1. Type `demo`, then `inspect spatial`.
2. Point at the `┼` marks: they are the corners of the hash cells. Each cell is 9 world units square, which is 9 columns wide and 4.5 rows tall on screen because a terminal cell is twice as tall as it is wide.
3. Point at the digits beside some corners. Each is the number of birds stored in that cell right now. Empty cells show no digit.
4. Point at the shaded block. These are the cells searched for the followed bird: every cell its perception circle overlaps. Birds outside the block are never looked at for this bird.
5. Read the label: `cell (cx,cy) → bucket b`. That is the full path from position to bucket for the followed bird.
6. Read the panel section `Last simulation step`: `Queries` (one per bird), `Candidates tested`, `True neighbours`, `Brute force` and `Work avoided`. All five are from the step that just ran.
7. Type `pause`, then `step` a few times. The digits and the statistics change step by step as birds cross cell borders.
8. Type `next` several times. The shaded block jumps to the cells around another bird. A bird in a crowded group has more candidates than a bird on its own.
9. Type `stats`. The telemetry panel shows `Hash queries ... / step` and `candidates ... / query`. Type `stats` again to hide it, then `resume` and `inspect off`.

## Likely viva questions

1. **What is the key and what is the value in this hash table?**
   The key is the grid cell `(cx, cy)` containing an item. The value is the chain of item ids in that cell, starting at `bucketHead[b]` and linked through `next[]`.

2. **How do you handle collisions?**
   Separate chaining. Items whose cells hash to the same bucket share one chain. `query` and `countInCell` compare each item's stored cell with the wanted cell, so items from a colliding cell are skipped.

3. **Why are there no node objects in the chains?**
   Items are identified by an integer id, so `next[id]` can act as the link. Four `int` arrays replace all per-item objects, which means no allocation during a step.

4. **Why is the cell size equal to the perception radius?**
   Then a query circle overlaps at most 3 x 3 cells. Smaller cells would mean more cells per query; larger cells would mean more irrelevant birds per cell.

5. **Why does `Flock` still do a distance test after the query?**
   The query returns everything in the overlapped cells, which form a square block. The perception area is a circle inside it. The exact test removes the candidates in the corners, and the bird itself.

6. **Why rebuild the whole table every step instead of updating it?**
   Every bird moves every step. Clearing is one `Arrays.fill` and each insert is O(1), so a full rebuild is O(n). Updating in place would need deletion from the middle of a chain.

7. **Why is the bucket count a power of two?**
   So the bucket index can be computed with `h & mask` instead of a modulo. The constructor doubles from 16 until the count is at least twice the capacity, which keeps the load factor at or below one half.

8. **What is the worst case?**
   If all birds are in the same few cells, every query returns all of them and the total is O(n²) again. The hash helps when items are spread out, which the separation rule encourages.

## Tested by

In `tests/lucid/tests/LucidTests.java`:

- `spatialHashNeighbours` ("spatial hash finds every true neighbour") - 200 random points: no true neighbour is missed, no candidate is returned twice, total candidates are fewer than n²/3, the query counter is correct, and a cleared hash returns nothing
- `flockStability` ("flock stays finite and inside the sky") - checks one hash query per bird per step in the running world
- `inspectorConcepts` ("every concept annotates and reports real data") - covers `inspect spatial`
