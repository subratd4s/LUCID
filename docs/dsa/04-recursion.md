# Recursion (Midpoint Displacement)

> Presentation notes for this concept: [docs/presentation/03_TREE_RECURSION.md](../presentation/03_TREE_RECURSION.md). These notes were written for Phase 01 and describe The Forgotten Sky: type `world sky` first. `show <concept>` shows one concept alone; `inspect <concept>` adds it to what is already shown. `demo` with no argument still restores seed 829104; `demo <concept>` opens a laboratory where one exists. `demo recursion` opens a laboratory that shows one more recursion depth per `lab step`. The Silent Forest has its own recursion (`RecursiveTree.grow`), described in the presentation file.

## What you see in the terminal

The three mountain silhouettes behind the lake: far, mid and near. Every ridge line is the output of one recursive function. No heights are stored in the source code.

With `inspect recursion` the far range is replayed depth by depth. A dotted line shows the ridge as it existed after `d` levels of recursion: a straight line at depth 0, then 2, 4, 8 ... segments. Ring marks `○` show the sample points that exist at that depth. The label reads `RECURSION  depth d = 2^d segments`. The depth advances by one every 1.6 seconds of simulation time and then wraps to 0.

## Where it lives in the code

| Class | File | Relevant members |
|---|---|---|
| `MidpointDisplacement` | `src/lucid/algorithms/MidpointDisplacement.java` | `generate`, private recursive `subdivide`, static `approximate`, counters `calls()` and `maxDepth()` |
| `TerrainGenerator` | `src/lucid/generation/TerrainGenerator.java` | `range(name, rng, width, base, amplitude, roughness, color, haze)` |
| `MountainRange` | `src/lucid/entities/MountainRange.java` | `heights[]`, `roughness`, `displacement`, `recursiveCalls`, `maxDepth`; `segments`, `heightAt`, `heightAtDepth`, `peakColumn` |
| `ForgottenSky` | `src/lucid/world/ForgottenSky.java` | `ranges` (built in the constructor: "far", "mid", "near") |
| `ForgottenSkyPainter` | `src/lucid/world/ForgottenSkyPainter.java` | `paintMountains` |
| `RecursionInspector` | `src/lucid/inspector/RecursionInspector.java` | `depth`, `annotate`, `describe` |

## Presentation-ready code

`src/lucid/algorithms/MidpointDisplacement.java`, methods `generate` and `subdivide`.

```java
public double[] generate(int segments, double left, double right, double displacement,
                         double roughness, Rng rng) {
    if (Integer.bitCount(segments) != 1) {
        throw new IllegalArgumentException("segments must be a power of two: " + segments);
    }
    double[] h = new double[segments + 1];
    h[0] = left;
    h[segments] = right;
    calls = 0;
    maxDepth = 0;
    subdivide(h, 0, segments, displacement, roughness, rng, 0);
    return h;
}

private void subdivide(double[] h, int lo, int hi, double displacement, double roughness,
                       Rng rng, int depth) {
    calls++;
    if (depth > maxDepth) {
        maxDepth = depth;
    }
    if (hi - lo < 2) {
        return; // base case: no sample left between the two ends
    }
    int mid = (lo + hi) >>> 1;
    h[mid] = (h[lo] + h[hi]) / 2 + rng.range(-displacement, displacement);
    subdivide(h, lo, mid, displacement * roughness, roughness, rng, depth + 1);
    subdivide(h, mid, hi, displacement * roughness, roughness, rng, depth + 1);
}
```

`src/lucid/algorithms/MidpointDisplacement.java`, method `approximate` (used by the inspector to read an earlier depth back out of the finished array).

```java
public static double approximate(double[] h, int depth, double x) {
    int segments = h.length - 1;
    int step = Math.max(1, segments >> depth);
    int lo = Math.min(segments - step, ((int) Math.floor(x)) / step * step);
    if (lo < 0) {
        lo = 0;
    }
    double t = Math.max(0, Math.min(1, (x - lo) / step));
    return h[lo] + (h[lo + step] - h[lo]) * t;
}
```

## How it works

Start with an array of `segments + 1` heights. Only the two ends are set.

1. Find the middle index `mid` of the range `[lo, hi]`.
2. Set `h[mid]` to the average of the two ends plus a random offset in `[-displacement, +displacement]`.
3. Recurse into the left half `[lo, mid]` and the right half `[mid, hi]`, with the offset multiplied by `roughness` (a value below 1).
4. Stop when there is no index left between `lo` and `hi` (`hi - lo < 2`).

```
depth 0   *-------------------------------*      2 samples, 1 segment
depth 1   *---------------*---------------*      midpoint displaced by ± d
depth 2   *-------*-------*-------*-------*      new midpoints displaced by ± d·r
depth 3   *---*---*---*---*---*---*---*---*      ± d·r²
```

Large features are decided near the root of the recursion with a large offset. Fine detail is added near the leaves with a small offset. That is why the result looks like a mountain and not like noise.

A midpoint is written exactly once and never changed afterwards. So the curve "as it was at depth d" is still inside the finished array: take every `segments >> d`-th sample and join them with straight lines. `approximate` does exactly that, and the inspector draws it. The replay is read from the real data, not from a second run.

How the engine uses it (`TerrainGenerator.range`):

- `segments` is the next power of two at or above the screen width (`MathUtil.nextPowerOfTwo`). For a width of 120 that is 128 segments and 129 samples.
- `generate` is called with an initial displacement of `1.0`. The result is then rescaled to the wanted height range with a multiply and an add. That is an affine map, so every "midpoint = average of its ends + offset" relation survives, and `approximate` still works on the rescaled array.
- The scale factor is stored as `MountainRange.displacement`. This is why the panel can show the offset in rows.
- The recursion runs once per range when the world is generated. It does not run per frame. Each frame, `paintMountains` only reads `heights[]`.

The three ranges use roughness 0.58 (far), 0.52 (mid) and 0.47 (near).

## Complexity

n = `segments`.

| Operation | Time | Space | Why |
|---|---|---|---|
| `generate` / `subdivide` | O(n) | O(n) for the array, O(log n) call stack | The recurrence is T(n) = 2T(n/2) + O(1). There are exactly 2n - 1 calls (the test checks 127 calls for 64 segments). The range halves at every level, so the depth is log2 n. |
| `approximate` | O(1) | O(1) | Integer arithmetic and one interpolation between two array elements. |
| `TerrainGenerator.range` | O(n) | O(n) | One call to `generate` plus two linear passes to find the min and max and rescale. |
| `MountainRange.heightAt` | O(1) | O(1) | A clamped array index. |
| `MountainRange.peakColumn` | O(width) | O(1) | A linear scan for the highest sample. |
| Inspector overlay per frame | O(width) | O(1) | One `approximate` call per screen column. |

For a width of 120 the code gives 128 segments, 255 recursive calls and a deepest call of 7. The panel shows these as `Recursive calls` and `Deepest call`, read from the `MountainRange` object.

## Why this structure here

- The problem is self-similar: a mountain range is two smaller mountain ranges joined at a displaced midpoint. A function that calls itself on each half states that directly in four lines.
- A hand-drawn or hard-coded height table would give the same mountain for every seed. Here every seed produces a different range, and the same seed always produces the same one, because the random offsets come from a seeded `Rng`.
- Independent random heights per column would look like static, with no large shapes. The shrinking offset is what produces peaks with detail on them.
- An iterative version is possible (loop over step sizes), but it visits the array level by level and is harder to relate to the picture. The recursive version costs only O(log n) stack, which is 7 frames deep at this size.
- Writing into one shared array, rather than returning and concatenating sub-arrays, means the recursion allocates nothing beyond the single result array.

## Live classroom demonstration

1. Type `demo`, then `inspect recursion`.
2. Point at the dotted line over the far mountains. Wait for the label to show `depth 0 = 1 segments`: the dotted line is straight, from the left end to the right end.
3. Watch it advance: depth 1 has one bend, depth 2 has three, and so on. The ring marks `○` are the samples that exist at that depth. Each one was a midpoint at some earlier depth.
4. Type `speed 0.25`. Each depth now stays on screen about four times longer, which gives time to talk. Read `Segments` and `Offset at depth` from the panel as they change: the segment count doubles and the offset shrinks by the roughness factor.
5. Type `pause` at a low depth, for example 2. Point out that the rings sit exactly on the final silhouette, while the dotted line between them does not. The finished ridge passes through every earlier sample.
6. Type `step 48` to advance one depth at a time (48 steps of 1/30 s are 1.6 s). Repeat until the dotted line matches the silhouette.
7. Read the fixed facts in the panel: `Samples`, `Recursive calls`, `Deepest call`. Relate them to 2n - 1 and log2 n.
8. Type `resume` and `speed 1`. Type `seed 12345`: a different mountain, built by the same function. Type `demo` to restore the original, then `inspect off`.

## Likely viva questions

1. **What is the base case?**
   `if (hi - lo < 2) return;`. When `lo` and `hi` are adjacent indices there is no sample between them, so there is nothing to displace.

2. **What is the recurrence and its solution?**
   T(n) = 2T(n/2) + O(1), which solves to O(n). Each call does constant work and the number of calls is 2n - 1.

3. **How deep does the recursion go?**
   log2 of the segment count, because the range halves on every call. `MidpointDisplacement` records this in `maxDepth`; the test expects 6 for 64 segments.

4. **Why must the segment count be a power of two?**
   So that every range splits into two equal halves down to single segments. `generate` rejects anything else with an `IllegalArgumentException`, and `TerrainGenerator` rounds the screen width up with `MathUtil.nextPowerOfTwo`.

5. **Why multiply the displacement by `roughness` at each level?**
   It makes the offsets smaller as the segments get shorter. Big shapes are set first and detail is added on top. A roughness nearer 1 gives a more jagged ridge.

6. **How does the inspector show intermediate depths without storing them?**
   A midpoint is never modified after it is set. `approximate` reads every `segments >> depth`-th sample from the finished array and interpolates linearly between them.

7. **Is the result random? How can a seed reproduce it?**
   The offsets come from `Rng`, a deterministic generator seeded from the world seed. The recursion always visits the ranges in the same order (left half before right half), so the same seed gives the same sequence of offsets and the same heights.

8. **Does this recursion run every frame?**
   No. It runs once per mountain range during world generation. Each frame only reads the stored `heights[]` array.

## Tested by

In `tests/lucid/tests/LucidTests.java`:

- `midpointDisplacement` ("midpoint displacement is recursive and deterministic") - sample count, kept end points, determinism, `maxDepth() == 6` and `calls() == 127` for 64 segments, `approximate` at depth 0, depth 1 and full depth, and rejection of a non power-of-two segment count
- `compositionRules` ("composition rules hold across seeds and sizes") - checks mountain heights are sane across seeds and sizes
- `sameSeedSameWorld` ("same seed generates the same world") - the generation hash includes every mountain height
- `differentSeedsDiffer` ("different seeds give different worlds")
- `inspectorConcepts` ("every concept annotates and reports real data") - covers `inspect recursion`
