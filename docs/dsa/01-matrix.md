# 2D Arrays / Matrices

> Presentation notes for this concept, covering all three dreams: [docs/presentation/01_MATRIX.md](../presentation/01_MATRIX.md). These notes were written for Phase 01 and describe The Forgotten Sky: type `world sky` first. `show <concept>` shows one concept alone; `inspect <concept>` adds it to what is already shown. `demo` with no argument still restores seed 829104; `demo <concept>` opens a laboratory where one exists. The forest and the void have their own matrix inspectors (the navigation grid and the disc's density matrix); they are described in the presentation file.

## What you see in the terminal

Everything. The picture on screen is a set of 2D arrays indexed `[row][column]`, one element per terminal cell.

- The scene is painted on eight transparent layers. Each layer is a group of matrices.
- The layers are flattened into one frame buffer, which is three matrices: `glyph`, `fg`, `bg`.
- The lake at the bottom is a matrix called `reflection`. Each water cell holds the colour of a scene cell above the horizon, mirrored and shifted sideways by a wave function.
- The terminal only receives the cells that differ from the previous frame. That comparison is a walk over two matrices.

With `inspect matrix` one water cell is bracketed `[ ]`, a dotted line joins it to the scene cell it mirrors, and that source cell is bracketed too. The label reads `2D MATRIX  reflection[r][c]`.

## Where it lives in the code

| Class | File | Relevant members |
|---|---|---|
| `Layer` | `src/lucid/rendering/Layer.java` | `glyph[][]`, `fg[][]`, `bg[][]`, `tintAlpha[][]`, `tintColor[][]`; `put`, `setBg`, `text`, `tint`, `inBounds`, `clear` |
| `FrameBuffer` | `src/lucid/rendering/FrameBuffer.java` | `glyph[][]`, `fg[][]`, `bg[][]`; `set`, `visualColor`, `rowText` |
| `Compositor` | `src/lucid/rendering/Compositor.java` | `compose(target, from, to)`, `clear(from, to)`, `LAYER_COUNT = 8` |
| `TerminalRenderer` | `src/lucid/rendering/TerminalRenderer.java` | `frontGlyph[][]`, `frontFg[][]`, `frontBg[][]`; `render(back, out)`, `invalidate`, `lastChangedCells` |
| `WaterSurface` | `src/lucid/physics/WaterSurface.java` | `reflection[][]`, `wave[][]`; `sample`, `sourceRow`, `sourceCol`, `displacement`, `waveHeight` |
| `ForgottenSkyPainter` | `src/lucid/world/ForgottenSkyPainter.java` | `render` (the order of the passes), `paintWater` |
| `MatrixInspector` | `src/lucid/inspector/MatrixInspector.java` | `annotate`, `describe` |

`ForgottenSky` also precomputes three matrices at generation time: `moonCoverage`, `moonGlow` and `skyGradient`.

## Presentation-ready code

`src/lucid/rendering/Compositor.java`, method `compose`. Two parts are elided and marked with `// ...`: the starting values of `g`, `f`, `b`, and the translucent tint blend.

```java
public void compose(FrameBuffer target, int from, int to) {
    for (int y = 0; y < height; y++) {
        char[] tg = target.glyph[y];
        int[] tf = target.fg[y];
        int[] tb = target.bg[y];
        for (int x = 0; x < width; x++) {
            char g;
            int f;
            int b;
            // ...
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
                // ...
            }
            tg[x] = g;
            tf[x] = f;
            tb[x] = b;
        }
    }
}
```

`src/lucid/physics/WaterSurface.java`, method `sample`.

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

## How it works

One frame passes through the matrices in this order (`ForgottenSkyPainter.render`, then `Engine.renderFrame`):

```
paint sky, mountains, fog, architecture, birds, particles   -> Layer matrices
compose(target, SKY, ENTITIES)                              -> FrameBuffer (scene above the lake)
water.sample(target, time)                                  -> reflection[][] and wave[][]
paintWater                                                  -> FOREGROUND layer
compose(target, FOREGROUND, PARTICLES)                      -> FrameBuffer (complete scene)
inspector.render + compose(frame, UI, UI)                   -> FrameBuffer (with annotations)
TerminalRenderer.render(frame, out)                         -> ANSI text for changed cells only
```

Transparency is encoded in the cell values. In a `Layer`, glyph `0` means "no character here", `bg == Layer.NONE` (`-1`) means "no background here", and `tintAlpha == 0` means "no tint". `compose` visits every cell once and, for that cell, walks the layers from back to front. A higher layer overwrites only the parts it actually defines. This is the painter's algorithm applied per cell.

The water has to be painted after the scene, because it reads the scene. That is why `compose` takes a layer range. The first call flattens layers `SKY..ENTITIES`. `WaterSurface.sample` then fills `reflection[r][c]` from the frame buffer. The second call continues on top of the same target with `FOREGROUND..PARTICLES`.

For water cell `[r][c]`:

- `sourceRow` flips the row about the horizon and compresses it (`horizon - 1 - (int) (r * stretch + ripple + 0.5)`), so the whole sky fits into the lake.
- `sourceCol` adds a sideways shift made of three sine waves (`displacement`). The shift grows toward the bottom of the screen.
- Both results are clamped to the valid index range, so a lookup can never leave the matrix.

`TerminalRenderer` keeps a front buffer of what the terminal already shows. For each cell of the new frame it compares glyph, foreground and background. If all three match, the cell is skipped. Otherwise it stores the new values and appends a cursor move and the character to one `StringBuilder`.

## Complexity

W = columns, H = rows, L = layers composited, R = water rows.

| Operation | Time | Space | Why |
|---|---|---|---|
| Read or write one cell (`Layer.put`, `FrameBuffer.set`) | O(1) | O(1) | Direct index `[y][x]` after one bounds check. |
| `Layer.clear` | O(W x H) | O(1) | One `Arrays.fill` per row for three of the matrices. |
| `Compositor.compose` | O(W x H x L) | O(1) extra | Every cell is visited once and each visit loops over the layers in the range. L is at most 8, so this is O(W x H). |
| `WaterSurface.sample` | O(R x W) | O(1) extra | One pass over the water cells; each cell is a constant number of sine evaluations and one lookup. |
| `ForgottenSkyPainter.paintWater` | O(R x W) | O(1) extra | One pass over the same cells. |
| `TerminalRenderer.render` | O(W x H) compare, output proportional to changed cells | O(1) extra | Every cell is compared; only changed cells produce text. |
| Storage | - | O(W x H) | 8 layers of 5 matrices, a frame buffer of 3, a front buffer of 3, and 2 water matrices of R x W. All allocated once. |

## Why this structure here

- A terminal is a fixed grid. A 2D array maps onto it one to one, so "the cell at row y, column x" costs a single index operation.
- A list of drawable objects per cell, or a map from coordinates to cells, would add allocation and lookups to an operation the engine performs for every cell of every layer on every frame.
- All matrices are allocated once in the constructors. A frame allocates no new arrays, so there is no per-frame garbage from the renderer.
- Keeping the layers as separate matrices lets the lake sample a finished picture of the sky without re-running any drawing code.
- The front buffer costs three more matrices, but it means the terminal receives only the changed cells instead of the whole screen each frame.

## Live classroom demonstration

1. Start with `run.bat`. Press Enter to skip the intro. Type `demo` to make sure the demonstration seed 829104 is loaded.
2. Type `inspect matrix`. Point at the bracketed cell in the lake and follow the dotted line up to the bracketed cell in the sky. The panel line `reflection[r][c] = scene[sy][sx]` states the same link in index form.
3. Read out `mirror row` and `wave shift` in the panel. The mirror row is the vertical flip. The wave shift is how many columns the ripple pushed the lookup sideways.
4. Let it run for a few seconds. The probed column drifts slowly around the moon's reflection, and `wave shift` changes as the ripple moves.
5. Type `pause`. The water stops, because the reflection is a pure function of position and simulation time. Watch `Redrawn cells` in the panel fall to a very small number: nothing in the scene changes, so almost nothing is sent.
6. Type `step` a few times (or press Enter alone). Each step advances the ripple by one frame. `Redrawn cells` rises again for that frame.
7. Type `stats`. The telemetry panel shows `Cells redrawn` and `Bytes sent` for the last frame. These are measured values.
8. Type `resume`, then `stats` and `inspect off` to return to the clean scene.

## Likely viva questions

1. **Why is the screen a 2D array and not a list of objects?**
   The terminal is a fixed grid, so `glyph[y][x]` is an O(1) access with no search. Every pass in the renderer (clear, compose, sample, diff) is a simple nested loop over rows and columns.

2. **How do you represent transparency in an array of `char` and `int`?**
   With sentinel values. In `Layer`, glyph `0` means no character and `bg == Layer.NONE` (`-1`) means no background. `Compositor.compose` only overwrites the running value when the layer's cell is not a sentinel.

3. **Why does `compose` take `from` and `to` instead of always flattening all layers?**
   The lake must read the finished scene above it. `ForgottenSkyPainter.render` composes `SKY..ENTITIES`, calls `water.sample`, paints the water, then composes `FOREGROUND..PARTICLES` on top of the same target.

4. **How is the reflection computed?**
   `WaterSurface.sample` fills `reflection[r][c]` with `scene.visualColor(sourceCol(r, c, time), sourceRow(r, c, time))`. `sourceRow` mirrors about the horizon and `sourceCol` adds a sine-wave shift.

5. **What stops an out-of-range index?**
   `Layer.put`, `Layer.setBg`, `Layer.tint` and `FrameBuffer.set` all check `inBounds` first, and `sourceRow` / `sourceCol` clamp their results. Drawing code can therefore run off the edge of the screen without its own clipping.

6. **What is the cost of one frame in terms of the screen size?**
   O(W x H). Each stage is a constant number of passes over the cells, and the layer count is a fixed 8.

7. **What is the front buffer for?**
   `TerminalRenderer` remembers what is already on screen in `frontGlyph`, `frontFg`, `frontBg`. A cell whose three values are unchanged is skipped, so an unchanged frame sends nothing at all.

8. **Why is the array indexed `[y][x]` and not `[x][y]`?**
   Each row is one Java array. The loops read a row reference once (`target.glyph[y]`) and then scan it left to right, which matches the order in which the terminal is written.

## Tested by

In `tests/lucid/tests/LucidTests.java`:

- `layerBounds` ("layer writes are bounds-checked")
- `compositorLayering` ("compositor layering and transparency")
- `rendererClipping` ("renderer never addresses a cell off screen")
- `rendererDiff` ("renderer sends only changed cells")
- `asciiFallback` ("ASCII fallback emits only ASCII")
- `sameSeedSameFrame` ("same seed paints the same frame") - covers the whole paint, sample and compose path, including the water
- `inspectorConcepts` ("every concept annotates and reports real data") - covers `inspect matrix`

There is no test that targets `WaterSurface` on its own. It is covered indirectly by `sameSeedSameFrame`.
