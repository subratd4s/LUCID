# 01 - 2D Arrays / Matrices

## 1. Concept name

Two-dimensional array (matrix).

## 2. Academic definition

A two-dimensional array stores elements in rows and columns. An element is addressed by two indices, `a[row][col]`, and is reached in constant time. In Java a 2D array is an array of row arrays.

## 3. Why LUCID uses it

A terminal is a fixed grid of character cells. A matrix maps onto it one to one. LUCID uses matrices in four places:

- **The picture.** Each of the 8 layers is a group of matrices (`glyph`, `fg`, `bg`, `tintAlpha`, `tintColor`). The frame buffer is three matrices (`glyph`, `fg`, `bg`).
- **The lake.** `WaterSurface.reflection[r][c]` holds, for each water cell, the colour of the scene cell it mirrors.
- **The forest floor.** `NavGrid` is five parallel matrices (`terrain`, `blocked`, `water`, `region`, `waterRegion`). The searches in [04_QUEUE_BFS.md](04_QUEUE_BFS.md), [05_STACK_DFS.md](05_STACK_DFS.md) and [06_FLOOD_FILL.md](06_FLOOD_FILL.md) all run on it.
- **The accretion disc.** `CosmicVoidPainter.density` is a `float[height][width]` matrix. Each body adds its brightness to one cell and the glyph is chosen from the total.

## 4. Which dream demonstrates it

All three. Each dream has its own matrix inspector, all under the command word `matrix`:

| Dream | Inspector class | What it probes | In the `inspect` overview |
|---|---|---|---|
| The Forgotten Sky | `MatrixInspector` | one cell of `reflection[][]` and the scene cell it reads | yes |
| The Silent Forest | `NavGridInspector` | one cell of the navigation grid and every array's value there | no (ask by name) |
| The Cosmic Void | `DensityMatrixInspector` | one cell of the disc's `density[][]` | no (ask by name) |

## 5. Which visual object it controls

- Sky: the whole screen, and the lake that mirrors the sky.
- Forest: where trees, rocks, water, fords and gates stand on the floor.
- Void: the glowing disc around the black hole.

## 6. Exact source file

- `src/lucid/rendering/Compositor.java`
- `src/lucid/rendering/Layer.java`, `src/lucid/rendering/FrameBuffer.java`
- `src/lucid/physics/WaterSurface.java`
- `src/lucid/structures/NavGrid.java`
- `src/lucid/world/cosmos/CosmicVoidPainter.java` (field `density`)
- Inspectors: `src/lucid/inspector/MatrixInspector.java`, `src/lucid/inspector/forest/NavGridInspector.java`, `src/lucid/inspector/cosmos/DensityMatrixInspector.java`

## 7. Exact class and method

- `Compositor.compose(FrameBuffer target, int from, int to)`
- `WaterSurface.sample(FrameBuffer scene, double time)`
- `NavGrid.set(int col, int row, byte type)` and `NavGrid.neighbour(int cell, int dir)`

## 8. Java code from the implementation

`Compositor.compose`. Two parts are elided: the starting values of `g`, `f`, `b`, and the translucent tint blend.

```java
public void compose(FrameBuffer target, int from, int to) {
    for (int y = 0; y < height; y++) {
        char[] tg = target.glyph[y];
        int[] tf = target.fg[y];
        int[] tb = target.bg[y];
        for (int x = 0; x < width; x++) {
            // ... g, f, b start blank (from == 0) or as the target's current cell
            for (int i = from; i <= to; i++) {
                Layer layer = layers[i];
                int lb = layer.bg[y][x];
                if (lb != Layer.NONE) {
                    b = lb;
                }
                char lg = layer.glyph[y][x];
                if (lg != 0) {
                    g = lg;
                    f = layer.fg[y][x];
                }
                // ... translucent tint blend
            }
            tg[x] = g;
            tf[x] = f;
            tb[x] = b;
        }
    }
}
```

`WaterSurface.sample`, complete.

```java
public void sample(FrameBuffer scene, double time) {
    for (int r = 0; r < rows; r++) {
        int[] row = reflection[r];
        float[] waveRow = wave[r];
        for (int c = 0; c < width; c++) {
            row[c] = scene.visualColor(sourceCol(r, c, time), sourceRow(r, c, time));
            waveRow[c] = (float) waveHeight(r, c, time);
        }
    }
}
```

`NavGrid.neighbour`, complete. This is the forest's matrix used as a graph.

```java
public int neighbour(int cell, int dir) {
    int col = cell % cols + DCOL[dir];
    int row = cell / cols + DROW[dir];
    if (col < 0 || row < 0 || col >= cols || row >= rows || blocked[row][col]) {
        return -1;
    }
    if (closed != null && closed[dir][cell]) {
        return -1;
    }
    return row * cols + col;
}
```

## 9. Explanation of the code

`compose` visits every screen cell once. For that cell it walks the layers from back to front. A layer overwrites the running background only if its own `bg` is not `Layer.NONE`, and the running glyph only if its own `glyph` is not `0`. Those two sentinel values are how transparency is stored in plain arrays. The result is written into the frame buffer's three matrices.

`sample` fills the reflection matrix. For water cell `[r][c]` it computes a source column and a source row in the scene (mirrored about the horizon and shifted sideways by a wave function) and copies that cell's colour. The lake is a matrix whose elements are looked up in another matrix.

`neighbour` turns a matrix into a graph. A cell is named by one integer, `row * cols + col`. The method converts back to `(col, row)`, moves one step in direction `dir` (up, right, down, left), and returns `-1` if the step leaves the grid, lands on a blocked cell or crosses a closed edge. No edge list is stored.

## 10. Time complexity

W = columns, H = rows, L = layers in the range (at most 8).

| Operation | Time |
|---|---|
| Read or write one cell | O(1) |
| `Compositor.compose` | O(W x H x L), which is O(W x H) because L is at most 8 |
| `WaterSurface.sample` | O(water rows x W) |
| `NavGrid.set`, `NavGrid.neighbour`, `NavGrid.walkable` | O(1) |
| `NavGrid.walkableCount`, `NavGrid.waterCount` | O(rows x cols); they scan the matrix |

## 11. Space complexity

O(W x H) for each matrix. The renderer holds 8 layers of 5 matrices and a frame buffer of 3. `NavGrid` holds 5 matrices of `rows x cols`, plus a `closed[4][cells]` array that is only allocated the first time an edge is closed.

## 12. Important limitations

- The size of every matrix is fixed when it is created. A different screen size means new arrays.
- Memory is proportional to the whole grid, even where cells are empty.
- `compose` and `sample` do a full pass every frame, whether or not anything changed. Only the last stage (`TerminalRenderer`) skips unchanged cells.
- The navigation grid knows four neighbours only. Diagonal moves do not exist.
- Each inspector probes one cell of one matrix. It does not show the whole array.
- There is no laboratory for this concept. `demo matrix` replies `matrix has no step-by-step laboratory; showing its inspector`.

## 13. Terminal commands to show it

Sky:

```
world sky
show matrix
pause
step
step
resume
inspect off
```

The label reads `2D MATRIX  reflection[r][c]`. One water cell and the scene cell it mirrors are bracketed and joined by a dotted link. The panel line `reflection[r][c] = scene[sy][sx]` states the same link as indices.

Forest:

```
world forest
show matrix
inspect off
```

The label reads `2D MATRIX  grid[row][col] = <terrain>`. The panel prints `terrain`, `blocked`, `water`, `region` and `waterRegion` at the probe cell, and the cell id as `row x cols + col`.

Void:

```
world void
show matrix
inspect off
```

The panel prints `density[r][c]`, the blurred `glow[r][c]`, the brightness and the glyph chosen from it.

## 14. A short classroom explanation

"A terminal is a grid, so the picture is a matrix. Every layer of the scene is a set of 2D arrays, and the compositor flattens them cell by cell. The lake is my favourite example: it is a matrix where each element is an index into another matrix. This bracketed water cell is `reflection[r][c]`, and the dotted line shows the sky cell it reads. In the forest the same idea becomes a map: `grid[row][col]` tells a creature whether it can walk there. Access is O(1); a full pass is rows times columns."

## 15. Likely viva questions and answers

1. **Why a 2D array and not a list of objects?**
   The terminal is a fixed grid. `glyph[y][x]` is an O(1) access with no search. Every renderer pass is a nested loop over rows and columns.

2. **How do you store transparency in arrays of `char` and `int`?**
   With sentinel values. In a `Layer`, glyph `0` means no character and `bg == Layer.NONE` means no background. `compose` only overwrites when the layer's value is not a sentinel.

3. **Why does `compose` take a layer range?**
   The lake must read the finished scene above it. The sky painter composes the layers below the lake, calls `water.sample`, paints the water, and then composes the remaining layers on top.

4. **Why is the array indexed `[row][col]` and not `[col][row]`?**
   Each row is one Java array. The loops take a row reference once (`target.glyph[y]`) and scan it left to right, which is also the order in which a terminal is written.

5. **How can a matrix be a graph?**
   Each cell of `NavGrid` is a vertex. Its edges are the four orthogonal neighbours that are not blocked. `NavGrid.neighbour` computes them on demand, so the graph costs O(rows x cols) memory and no edge list.

6. **What does one frame cost?**
   O(W x H). Each stage is a constant number of passes over the cells and the layer count is fixed at 8.

7. **What is the weakness of this design?**
   It always pays for the whole grid. A mostly empty scene costs the same to compose as a full one. For a terminal of a few thousand cells that is acceptable; for a very large sparse world it would not be.

8. **Is anything here from a library?**
   The matrices are plain Java arrays. `java.util.Arrays.fill` is used to clear rows. No collection class is involved.
