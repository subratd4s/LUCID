# 03 - Trees and Recursion

## 1. Concept name

Recursion, and the n-ary tree. This file covers three pieces of code:

- `MidpointDisplacement` - recursion over an array (the sky's mountains).
- `SceneNode` - an n-ary tree walked recursively (the sky's floating islands).
- `RecursiveTree` and `BranchNode` - a recursive function that builds an n-ary tree (the forest's trees).

## 2. Academic definition

A recursive function solves a problem by calling itself on smaller instances, until a base case is reached that needs no further call.

A tree is a connected structure of nodes with no cycles. One node is the root. Every other node has exactly one parent. A node with no children is a leaf. In an n-ary tree a node may have any number of children. A pre-order traversal visits a node before its children.

## 3. Why LUCID uses it

- A mountain ridge is self-similar: it is two smaller ridges joined at a displaced midpoint. Recursion states that directly.
- A floating island is a hierarchy: island, temple, columns. Storing each child's position relative to its parent lets one assignment move a whole island.
- A tree in the forest is a hierarchy by nature. One recursive function grows every species; a branch bending in the wind carries its whole subtree.

## 4. Which dream demonstrates it

| Dream | Command | Inspector class | Label | In overview | Laboratory |
|---|---|---|---|---|---|
| Sky | `show recursion` | `RecursionInspector` | `RECURSION` | yes | yes: one recursion depth per step |
| Sky | `show tree` | `SceneTreeInspector` | `SCENE TREE` | yes | no |
| Forest | `show tree` | `TreeInspector` | `RECURSIVE TREE` | yes | no |
| Forest | `show recursion` | `TreeRecursionInspector` | `RECURSION` | no (ask by name) | yes: one recorded call per step |

The Cosmic Void offers neither `tree` nor `recursion`. Its quadtree is a tree too; see [10_QUADTREE.md](10_QUADTREE.md).

## 5. Which visual object it controls

- Sky: the three mountain silhouettes (far, mid, near).
- Sky: the floating islands with their rock, temple, columns, chains and lanterns.
- Forest: every tree. Trunk, branches, twigs and leaf clusters are all `BranchNode`s.

## 6. Exact source file

- `src/lucid/algorithms/MidpointDisplacement.java` (called from `src/lucid/generation/TerrainGenerator.java`)
- `src/lucid/structures/SceneNode.java` (built by `src/lucid/generation/IslandGenerator.java`)
- `src/lucid/algorithms/RecursiveTree.java`
- `src/lucid/structures/BranchNode.java`
- Inspectors: `src/lucid/inspector/RecursionInspector.java`, `src/lucid/inspector/SceneTreeInspector.java`, `src/lucid/inspector/forest/TreeInspector.java`, `src/lucid/inspector/forest/TreeRecursionInspector.java`

## 7. Exact class and method

- `MidpointDisplacement.subdivide(double[] h, int lo, int hi, double displacement, double roughness, Rng rng, int depth)` (private; entry point `generate`)
- `SceneNode.traverse(Visitor visitor)` and its private recursive overload
- `RecursiveTree.grow(BranchNode parent, double angle, double length, double thickness, int depth)` (private; entry point the static `RecursiveTree.grow(Shape, Rng)`)
- `BranchNode.pose(double startX, double startY, double parentAngle, double time, double wind, int stiffDepth)`

## 8. Java code from the implementation

`MidpointDisplacement.subdivide`, complete.

```java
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

`SceneNode.traverse`, complete.

```java
public void traverse(Visitor visitor) {
    traverse(visitor, 0, 0, 0);
}

private void traverse(Visitor visitor, int parentX, int parentY, int depth) {
    worldX = parentX + x;
    worldY = parentY + y;
    visitor.visit(this, worldX, worldY, depth);
    for (int i = 0; i < children.size(); i++) {
        children.get(i).traverse(visitor, worldX, worldY, depth + 1);
    }
}
```

`RecursiveTree.grow`, the recursive step. Three parts are left out: the line that records `maxDepth`, the rule that gives outer twigs a few extra leaves (it sits between the base case and `int children`), and the "leader" layout used by pines. The loop shown is the `else` branch of `if (shape.leader)`.

```java
private BranchNode grow(BranchNode parent, double angle, double length, double thickness, int depth) {
    recursiveCalls++;
    double parentAngle = parent == null ? 0 : absoluteAngle(parent);
    BranchNode node = new BranchNode(parent, angle - parentAngle, length, thickness, depth, nodes.size(),
        rng.range(0, Math.PI * 2));
    nodes.add(node);
    // Base case: deep enough, too short to matter, or the seed ends this branch early.
    boolean stop = depth >= shape.maxDepth || length * shape.lengthRatio < MIN_LENGTH
        || thickness < shape.minThickness
        || (depth >= shape.minDepth && rng.chance(shape.stopChance));
    if (stop) {
        giveLeaves(node, shape.leafDensity);
        return node;
    }
    int children = rng.rangeInt(shape.minChildren, shape.maxChildren);
    // ... if (shape.leader): one child continues the line, the others are side boughs
    for (int i = 0; i < children; i++) {
        double fan = children == 1 ? 0 : ((double) i / (children - 1) - 0.5) * 2;
        double a = angle + fan * shape.spread + rng.range(-shape.angleJitter, shape.angleJitter);
        a -= a * shape.upward; // pull toward vertical
        grow(node, a, length * shape.lengthRatio * rng.range(0.78, 1.14),
            thickness * shape.thicknessRatio * rng.range(0.9, 1.08), depth + 1);
    }
    return node;
}
```

`BranchNode.pose`, complete.

```java
public void pose(double startX, double startY, double parentAngle, double time, double wind, int stiffDepth) {
    double sway = 0;
    if (depth >= stiffDepth) {
        // Deeper (thinner) branches bend more; a steady lean with the wind plus a slow oscillation.
        double flex = 0.009 * (depth - stiffDepth + 1);
        double strength = 0.35 + Math.abs(wind) * 0.55;
        sway = flex * (wind * 0.35 + strength * Math.sin(time * (0.9 + 0.13 * depth) + phase));
    }
    worldAngle = parentAngle + restAngle + sway;
    x0 = startX;
    y0 = startY;
    x1 = startX + Math.sin(worldAngle) * length;
    y1 = startY - Math.cos(worldAngle) * length;
    for (int i = 0; i < children.size(); i++) {
        children.get(i).pose(x1, y1, worldAngle, time, wind, stiffDepth);
    }
}
```

## 9. Explanation of the code

**Midpoint displacement.** The array `h` starts with only its two ends set. `subdivide` finds the middle index, sets it to the average of the ends plus a random offset, and calls itself on the left half and the right half with the offset multiplied by `roughness` (below 1). The base case is `hi - lo < 2`: no index is left between the ends. Large shapes are decided near the root of the recursion, fine detail near the leaves. `TerrainGenerator.range` calls `generate` once per range when the sky is built; it does not run per frame.

**Scene tree traversal.** A `SceneNode` stores `x` and `y` relative to its parent. `traverse` computes the node's world position from the parent's, calls the visitor, and recurses into each child, passing its own world position down. This is a pre-order depth-first traversal. `ForgottenSky.update` changes only an island's `y`; the next traversal moves everything on the island.

**Growing a forest tree.** Every call of `grow` creates exactly one `BranchNode` and adds it to `nodes`. So the number of nodes equals the number of calls, and `nodes` is the pre-order of the finished tree. The base case has three triggers (depth, length, thickness) plus a seeded early stop. Otherwise the call picks a number of children from the species' `Shape` and recurses for each one with a shorter length and smaller thickness.

**Posing a forest tree.** `pose` is a second recursion, run to place the branches for the current moment. A branch stores its angle relative to its parent (`restAngle`). Its end point is derived from where its parent ends. Branches at depth 2 and deeper get a small sway; because children inherit `worldAngle`, a bending branch carries its whole subtree. `RecursiveTree.pose` starts it with `root.pose(baseX, baseY, 0, time, wind, 2)`.

## 10. Time complexity

| Operation | Time | Why |
|---|---|---|
| `MidpointDisplacement.generate` for n segments | O(n) | T(n) = 2T(n/2) + O(1). Exactly 2n - 1 calls. |
| `SceneNode.traverse`, `count`, `height`, `findKind` | O(n) for n nodes | Each node is visited once. |
| `SceneNode.depth` | O(depth of the node) | Follows parent links upward. |
| `RecursiveTree.grow` for a tree of n nodes | O(n x d), d = depth of the tree | One call per node, but each call runs `absoluteAngle`, which walks the parent chain. The species presets set `Shape.maxDepth` to 6 at most, so this is O(n) in practice. |
| `BranchNode.pose`, `count`, `deepest` | O(n) | One visit per node. |

## 11. Space complexity

| Structure | Space |
|---|---|
| Mountain heights | O(n) array; call stack O(log n). At screen width 120 the code uses 128 segments: 255 calls, deepest call 7. |
| Scene tree | O(n) nodes; call stack O(height). |
| Forest tree | O(n) nodes plus the `nodes` list; call stack at most `shape.maxDepth + 1` frames. |

## 12. Important limitations

- `MidpointDisplacement.generate` requires a power-of-two segment count and throws `IllegalArgumentException` otherwise. `TerrainGenerator` rounds the width up with `MathUtil.nextPowerOfTwo`.
- All three recursions rely on bounded depth. None is written to survive an arbitrarily deep input.
- `SceneNode.children` and `BranchNode.children` are `java.util.ArrayList`s. The tree logic (parent links, recursion, traversal) is hand-written; the child list is not.
- Neither tree is a search tree. There is no ordering by key and no balancing. `SceneNode.findKind` is a linear depth-first search.
- **The sky's recursion laboratory does not re-run `subdivide`.** Each step shows one more depth level, read back from the finished `heights[]` array through `MidpointDisplacement.approximate`. This is valid because a midpoint is never changed after it is set, but it is a replay.
- **The forest's recursion laboratory replays the recorded calls** (the `nodes` list, which is in call order). It does not grow a new tree.
- `SceneNode.bounds()` is only correct after a traversal has refreshed the world positions.

## 13. Terminal commands to show it

Sky, the mountains:

```
world sky
show recursion
demo recursion
lab pause
lab reset
lab step
lab step
lab step
lab off
```

`show recursion` cycles through the depths by itself (one depth every 1.6 s of simulation time). `demo recursion` hands the depth to the laboratory. After `lab reset`, each `lab step` (or a bare Enter) adds one level: the label reads `RECURSION  depth d = 2^d segments`, the dotted line is the ridge at that depth, and the rings are the samples that exist at that depth.

Sky, the islands:

```
show tree
speed 8
speed 1
inspect off
```

A cursor walks the temple island in pre-order. The visited node and its subtree are shaded. The panel prints the indented tree, `Local position` and `World position`. At `speed 8` the islands visibly bob as one piece.

Forest:

```
world forest
show tree
next
demo recursion
lab pause
lab reset
lab step 10
lab run
lab off
inspect off
```

`show tree` draws the parent-to-child links of one tree, lists the nodes at each depth, and walks a probe from a branch tip to the root by `.parent`. `next` selects another tree. `demo recursion` replays `grow` call by call; the shaded cells are the ancestors of the newest node, which is the call stack at that moment. The panel shows `Recursive calls`, `Nodes created` and `Call stack now`.

## 14. A short classroom explanation

"These mountains are four lines of recursion. Take a straight line, push its midpoint up or down by a random amount, and do the same to each half with a smaller amount. Watch the dotted line: one segment, two, four, eight. That is T(n) = 2T(n/2) + O(1), so linear work and logarithmic depth. In the forest the same idea builds a data structure: every call of `grow` creates one branch node and then calls itself for each child. The number of nodes equals the number of calls. The highlighted chain is the call stack right now."

## 15. Likely viva questions and answers

1. **What is the base case of each recursion?**
   `subdivide`: `hi - lo < 2`, no sample left between the ends. `traverse`: a node with no children makes no further call. `grow`: the depth limit, a branch too short or too thin, or a seeded early stop.

2. **What is the recurrence for midpoint displacement?**
   T(n) = 2T(n/2) + O(1), which is O(n). There are exactly 2n - 1 calls and the depth is log2 n. The test `midpointDisplacement` checks 127 calls and depth 6 for 64 segments.

3. **How does one assignment move a whole island?**
   Children store positions relative to their parent. `ForgottenSky.update` changes the island node's `y`. The next `traverse` adds that value into every descendant through the `parentX`, `parentY` arguments.

4. **Why does the number of `BranchNode`s equal the number of calls?**
   `grow` constructs one node at the top of every call and nothing else creates nodes. The test `treeStructure` checks it.

5. **Why is `grow` not strictly O(n)?**
   Each call computes the parent's absolute angle with `absoluteAngle`, which follows parent links to the root. That is O(depth) per call, so O(n x depth) in total. The presets cap the depth at 6, so the extra factor is a small constant. Passing the parent's absolute angle as a parameter would remove it.

6. **Could the recursion overflow the stack?**
   Not with these inputs. The mountain recursion is 7 frames deep at 128 segments. The forest's depth is capped by `Shape.maxDepth`. The scene tree is root, island, structure, part. A very deep tree would need an explicit stack, as `GridDfs` uses.

7. **Does the laboratory run the real recursion?**
   Not live. The sky laboratory reads earlier depths out of the finished height array. The forest laboratory replays the nodes in the order the calls created them. Both show real data from the real run, but neither calls the recursive function again.

8. **What is the difference between the three?**
   `subdivide` recurses over index ranges of an array and always splits in two. `traverse` recurses over a stored tree with any number of children. `grow` recurses to build such a tree.
