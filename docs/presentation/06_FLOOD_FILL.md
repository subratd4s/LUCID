# 06 - Flood Fill

## 1. Concept name

Flood fill (connected-region labelling on a grid).

## 2. Academic definition

Flood fill starts at a seed cell and spreads to every cell that can be reached from it through neighbouring cells that satisfy a condition (here: "is in the mask"). The set it finds is one connected region. Repeating it from every cell that no earlier fill reached labels all connected regions of the grid (connected-component labelling). With a queue as the frontier it is a breadth-first search; LUCID uses 4-neighbour connectivity.

## 3. Why LUCID uses it

The forest has water: a river and some ponds. The renderer needs to know which water cells belong together, how large each body is, and whether it runs across the whole floor (a river, drawn flowing) or is enclosed (a pond, drawn still and glowing).

**Flood fill does not decide where the water is.** Terrain rules do that first: `SilentForest.generateTerrain` and `placeFords` mark cells as `WATER` or `FORD`, and `NavGrid.set` records them in the `water[][]` matrix. Flood fill is then given that matrix as a read-only mask. What it adds is connectivity: "these cells are one body, those are another".

## 4. Which dream demonstrates it

The Silent Forest. Command word `floodfill` (aliases `flood`, `fill`). It is in the forest's `inspect` overview and has a laboratory.

## 5. Which visual object it controls

How each body of water is drawn. A region whose bounding box reaches from the first floor row to the last is classified as a river; any other region is a pond. The region id of every water cell is stored in `NavGrid.waterRegion[row][col]`.

## 6. Exact source file

- `src/lucid/algorithms/FloodFill.java`
- Frontier: `src/lucid/structures/IntQueue.java`
- Caller: `src/lucid/world/forest/SilentForest.java` (constructor, step 5; nested class `WaterBody`)
- Inspector: `src/lucid/inspector/forest/FloodFillInspector.java`

## 7. Exact class and method

- `FloodFill.begin(int seedCol, int seedRow)`
- `FloodFill.step()`
- `FloodFill.fill(int seedCol, int seedRow)`
- `FloodFill.labelAll()`

## 8. Java code from the implementation

`FloodFill.begin` and `FloodFill.claim`, complete.

```java
public Region begin(int seedCol, int seedRow) {
    if (seedRow < 0 || seedCol < 0 || seedRow >= rows || seedCol >= cols
        || !mask[seedRow][seedCol] || label[seedRow][seedCol] != -1) {
        return null;
    }
    frontier.clear();
    current = new Region(regions.size(), seedCol, seedRow);
    regions.add(current);
    claim(seedCol, seedRow);
    return current;
}

/** Labels a cell and puts it on the frontier. */
private void claim(int col, int row) {
    label[row][col] = current.id;
    frontier.enqueue(row * cols + col);
}
```

`FloodFill.step` and `FloodFill.tryClaim`. The lines that update the region's bounding box, centroid sums and counters are elided.

```java
public boolean step() {
    if (current == null || frontier.isEmpty()) {
        return false;
    }
    int cell = frontier.dequeue();
    int col = cell % cols;
    int row = cell / cols;
    order[row][col] = current.size;
    current.size++;
    // ... bounding box, centroid sums, counters
    tryClaim(col, row - 1);
    tryClaim(col + 1, row);
    tryClaim(col, row + 1);
    tryClaim(col - 1, row);
    return true;
}

private void tryClaim(int col, int row) {
    if (row >= 0 && col >= 0 && row < rows && col < cols && mask[row][col] && label[row][col] == -1) {
        claim(col, row);
    }
}
```

`FloodFill.labelAll`, complete, followed by the lines in the `SilentForest` constructor that use it.

```java
public int labelAll() {
    for (int r = 0; r < rows; r++) {
        for (int c = 0; c < cols; c++) {
            if (mask[r][c] && label[r][c] == -1) {
                fill(c, r);
            }
        }
    }
    return regions.size();
}
```

```java
// --- 5. Flood fill finds the connected bodies of water and measures them ---
waterFill = new FloodFill(grid.water);
waterFill.labelAll();
for (int r = 0; r < floorRows; r++) {
    System.arraycopy(waterFill.label[r], 0, grid.waterRegion[r], 0, w);
}
for (FloodFill.Region region : waterFill.regions()) {
    waters.add(new WaterBody(region, region.minRow == 0 && region.maxRow == floorRows - 1));
}
```

## 9. Explanation of the code

`begin` checks that the seed is inside the grid, inside the mask and not yet labelled. It creates a new `Region` whose id is its position in the `regions` list and claims the seed.

`claim` writes the region id into `label[row][col]` and enqueues the cell. The label is written at the moment the cell is enqueued, so a cell can never be enqueued twice.

`step` takes one cell from the queue, records its position in the fill order (`order[row][col]`), counts it into the region, and tries to claim its four neighbours. `tryClaim` accepts a neighbour only if it is in bounds, in the mask and unlabelled.

`labelAll` scans the grid row by row and starts a fill at each masked cell that no earlier fill reached. `fill` is `begin` followed by `run`, which loops over `step`.

The forest then copies the labels into `grid.waterRegion` and wraps each region in a `WaterBody`. The second constructor argument is the river test: the region's bounding box touches row 0 and the last floor row.

## 10. Time complexity

| Operation | Time |
|---|---|
| `begin`, `claim`, `tryClaim` | O(1) |
| `step` | O(1): one dequeue and four neighbour checks |
| `fill` | O(cells in the region) |
| `labelAll` | O(rows x cols): every cell is scanned once and every masked cell is processed once |
| `clear` | O(rows x cols) |

## 11. Space complexity

O(rows x cols) for the `label` and `order` matrices, plus the queue and one `Region` object per region. The mask is not copied; the fill reads the caller's array.

## 12. Important limitations

- **It finds regions; it does not create them.** Where water is comes from the terrain rules. Flood fill would label any boolean mask the same way.
- **4-neighbour connectivity.** Two water cells that touch only at a corner are in different regions.
- **The river test is a bounding-box test.** A region is a river when its `minRow` is 0 and its `maxRow` is the last floor row. Because a region is connected, that means the water does link the back edge to the front edge. The test says nothing about left and right edges.
- **Fords count as water for the fill.** `NavGrid.set` sets `water` for both `WATER` and `FORD`, so a ford does not split a river into two regions. A ford is walkable; ordinary water is not.
- **It runs once, when the forest is generated.** `waterFill.labelAll()` is called in the `SilentForest` constructor and not again during the dream.
- **What `show floodfill` shows when the laboratory is off is a replay.** It reveals the cells in the order recorded in `waterFill.order` at generation time, on a loop. The laboratory runs a new `FloodFill` over the same mask from the same seed.
- If a forest has no water, `demo floodfill` has no laboratory and the panel says `this forest has no water`.

## 13. Terminal commands to show it

```
world forest
show floodfill
next
next
demo floodfill
lab pause
lab reset
lab step
lab step 20
lab speed 5
lab run
lab off
inspect off
```

- `show floodfill` selects the largest body of water. The label reads `FLOOD FILL  river: n connected cells`. `S` marks the seed cell. The panel prints `Region i of k`, `Seed cell S`, `Size`, the row and column range, and either `Touches back and front edge: RIVER` or `Enclosed basin: POND`.
- `next` selects the next region and replies `region i of k: pond, n cells`.
- `demo floodfill` fills the selected region again in the laboratory. Each `lab step` processes one cell. The status line reads `flood fill: filled [row][col], n cells so far, m waiting`. The cells still in the queue are shaded differently from the cells already filled.
- At the end: `flood fill: queue empty - region of n connected cells`.

For reference, one headless run on the development machine (`java -jar lucid.jar --world forest --headless --frames 600 --size 120x30`) reported `Water regions 3 (1 river)` and `Flood filled 118 cells`.

## 14. A short classroom explanation

"The terrain rules have already decided which cells are water. What nobody has told the program yet is which of those cells belong together. Flood fill answers that. Start at one water cell, label it, put it in a queue. Take a cell out, look at its four neighbours, and label and enqueue any that are water and not yet labelled. When the queue is empty you have one connected body. This one touches both the back and the front of the floor, so the forest draws it as a flowing river. The others are enclosed, so they are ponds."

## 15. Likely viva questions and answers

1. **Does flood fill generate the water?**
   No. Water cells are chosen by terrain rules before the fill runs. Flood fill only groups the existing water cells into connected regions and measures them.

2. **Is flood fill a different algorithm from BFS?**
   This implementation is BFS on the masked grid, started at a seed, without a goal. The difference is the purpose: BFS in [04_QUEUE_BFS.md](04_QUEUE_BFS.md) records parents to recover a path; flood fill records a region label.

3. **Would a stack work instead of a queue?**
   Yes. The set of cells found would be the same; only the order would change. The forest uses DFS with a stack for the walkable regions and a queue here, so both are shown.

4. **Why label a cell when it is enqueued?**
   So it cannot be enqueued a second time by another neighbour. Each cell enters the queue once, which bounds the work by the size of the region.

5. **What is the cost of labelling the whole grid?**
   O(rows x cols). The scan in `labelAll` touches every cell once, and each masked cell is dequeued exactly once across all fills.

6. **How do you tell a river from a pond?**
   `region.minRow == 0 && region.maxRow == floorRows - 1`. The region spans the floor from back to front. Because the region is connected, the water really does cross the floor.

7. **What would change with 8-neighbour connectivity?**
   Cells touching diagonally would join the same region, so some separate ponds could merge. `tryClaim` would be called for eight neighbours instead of four. LUCID uses four, the same neighbourhood as `NavGrid.neighbour`.

8. **How is it tested?**
   `floodHandMade` checks sizes and bounds on a hand-made mask. `waterRegions` checks on generated forests that every water cell is labelled, that regions are disjoint, and that they are classified. Both are in `tests/lucid/tests/ForestTests.java`.
