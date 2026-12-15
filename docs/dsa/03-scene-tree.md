# Scene Tree (n-ary tree)

> Presentation notes for this concept: [docs/presentation/03_TREE_RECURSION.md](../presentation/03_TREE_RECURSION.md). These notes were written for Phase 01 and describe The Forgotten Sky: type `world sky` first. `show <concept>` shows one concept alone; `inspect <concept>` adds it to what is already shown. `demo` with no argument still restores seed 829104; `demo <concept>` opens a laboratory where one exists. The Silent Forest has a second tree structure, `BranchNode`, built by `RecursiveTree`; in the forest `show tree` opens that one. It is described in the presentation file.

## What you see in the terminal

The floating islands and everything built on them: rock, temple, columns, pediment, arches, walls, the portal ring, and chains ending in lanterns.

Each island bobs slowly up and down. When it moves, every column, lamp and chain on it moves with it. Nothing on the island is moved individually.

With `inspect tree` a cursor walks the temple island's hierarchy in pre-order, one node at a time. The visited node and its whole subtree are shaded. The label reads `SCENE TREE  visiting: <node name>`. The panel prints the indented tree with a `▸` marker on the visited node.

## Where it lives in the code

| Class | File | Relevant members |
|---|---|---|
| `SceneNode` | `src/lucid/structures/SceneNode.java` | fields `name`, `kind`, `x`, `y`, `sprite`, `parent`, `children`, `worldX`, `worldY`; `add`, `traverse(Visitor)`, `count`, `height`, `depth`, `findKind`, `bounds`; interface `Visitor` |
| `IslandGenerator` | `src/lucid/generation/IslandGenerator.java` | `build(Spec, Rng, Noise)` and the private builders `temple`, `arch`, `wall`, `portalRing` |
| `ForgottenSky` | `src/lucid/world/ForgottenSky.java` | `sceneRoot`, `islands`, `heroIsland`; `placeIsland`, `refreshScenePositions`, the bobbing loop in `update` |
| `ForgottenSkyPainter` | `src/lucid/world/ForgottenSkyPainter.java` | `paintArchitecture` (draws by traversing `sceneRoot`) |
| `SceneTreeInspector` | `src/lucid/inspector/SceneTreeInspector.java` | `cursor`, `highlightSubtree`, `annotate`, `describe` |

## Presentation-ready code

`src/lucid/structures/SceneNode.java`, methods `traverse` (public entry point and private recursive worker).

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

`src/lucid/world/ForgottenSky.java`, method `update` (the bobbing; the rest of the method is not shown).

```java
// Islands bob: one assignment on the island node moves its whole subtree.
for (int i = 0; i < islands.size(); i++) {
    double wave = Math.sin(time * Math.PI * 2 / islandPeriod[i] + islandPhase[i]);
    islands.get(i).y = islandBaseY[i] + (int) Math.round(wave * 0.62);
}
refreshScenePositions();
```

## How it works

A `SceneNode` has one parent and any number of children (an n-ary tree). The root is `sceneRoot`, named `forgotten-sky`. Its children are the islands. `IslandGenerator.build` produces this shape (parts marked optional depend on the island's `Spec`):

```
forgotten-sky                 (root, kind "world")
└── temple-island             (kind "island")
    ├── rock
    ├── temple                (optional)
    │   ├── stylobate
    │   ├── column[0..n]
    │   ├── entablature       (only if any beam survives)
    │   ├── pediment          (added together with the entablature)
    │   └── lamp              (kind "light")
    ├── portal / arch / wall  (optional)
    └── chain[i]
        └── lantern           (kind "light")
```

The key idea is that a node stores its position **relative to its parent** in `x` and `y`. The absolute position is not stored permanently. It is computed during traversal:

```
worldX = parentX + x
worldY = parentY + y
```

`traverse` is a recursive pre-order depth-first walk. It computes the node's world position, calls the visitor, then recurses into each child and passes its own world position down as the child's parent position. One walk therefore turns every local coordinate into a world coordinate.

Bobbing uses this directly. `ForgottenSky.update` changes only `islands.get(i).y`. The next traversal (`refreshScenePositions`) adds the new value into every descendant.

Other recursive methods on the node:

- `count()` returns 1 plus the counts of the children.
- `height()` returns 0 for a leaf, otherwise 1 plus the largest child height.
- `findKind(wanted)` is a depth-first search that returns the first node of a given kind, or `null`. `ForgottenSky` uses it to find the portal node: `gateIsland.findKind("portal")`.
- `bounds()` traverses the subtree and returns its world-space bounding box `{minX, minY, maxX, maxY}`. Island placement and the flock's obstacle list use it.
- `depth()` is the one iterative method: it follows `parent` links up to the root.

Drawing is also a traversal. `ForgottenSkyPainter.paintArchitecture` calls `w.sceneRoot.traverse(...)` and draws each node's sprite at `(wx + dx, wy + dy)`.

## Complexity

n = nodes in the subtree, h = its height, c = cells in the sprites.

| Operation | Time | Space | Why |
|---|---|---|---|
| `add(child)` | O(1) amortised | O(1) | Sets the parent link and appends to the `children` list. |
| `traverse` | O(n) | O(h) call stack | Every node is visited exactly once; the recursion is as deep as the tree is high. |
| `count`, `height` | O(n) | O(h) call stack | Each recurses into every child once. |
| `findKind` | O(n) worst case | O(h) call stack | Depth-first search that stops at the first match. |
| `depth` | O(depth of the node) | O(1) | Walks parent links up to the root. |
| `bounds` | O(n) | O(h) call stack | One traversal of the subtree reading each sprite's precomputed min and max. |
| Move a whole island | O(1) to assign, O(n) at the next traversal | O(1) | Only the island's `y` changes; children are recomputed by the traversal that runs anyway. |
| `paintArchitecture` | O(n + c) | O(h) call stack | One traversal, drawing each sprite cell once. |
| Storage | - | O(n) | One node per object, each with one parent reference and one child list. |

## Why this structure here

- The scene really is hierarchical: a lantern hangs from a chain, which hangs from an island. A tree stores that relationship directly.
- With a flat list of absolute positions, bobbing an island would mean finding and updating every piece that belongs to it on every step, and remembering which pieces those are.
- With relative positions, bobbing is one assignment per island. The painter has to traverse the tree to draw it anyway, so the world positions come at no extra pass.
- Generation is simpler too. `IslandGenerator` builds each island around its own origin `(0, 0)`. `ForgottenSky.placeIsland` then positions the finished island by setting two fields on its root.
- The children are kept in a `java.util.ArrayList`. The tree logic (parent links, recursion, traversal) is hand-written in `SceneNode`.

## Live classroom demonstration

1. Type `demo`, then `inspect tree`.
2. Point at the shaded region on the temple island. Read the label: `SCENE TREE  visiting: ...`. The cursor advances about once per second of simulation time.
3. Watch the order in the panel. The marker `▸` moves top to bottom through the indented list. That is pre-order: a parent first, then its children left to right.
4. Wait until the cursor is on `temple`. The whole temple is shaded, because a node's highlight includes its subtree. When the cursor moves to `column[0]`, only that column is shaded.
5. Type `pause` while a column is visited. Read `Local position` and `World position` in the panel. Explain that world = island position + temple position + column position.
6. Type `step 27` a few times. Each call moves the cursor on by about one node (the cursor index is simulation time x 1.1).
7. Type `resume`, then `speed 8`. The islands bob with a period of 34 to 58 seconds, so fast-forward makes it visible. Watch a whole island, with its columns and lanterns, shift by one row together. `World position` changes while `Local position` does not.
8. Type `speed 1`. Type `seed 7` to build a different world: the tree in the panel is rebuilt from the new islands. Type `demo` to return, then `inspect off`.

## Likely viva questions

1. **What kind of tree is this?**
   A general n-ary tree. Each `SceneNode` has one `parent` and a list of `children` of any length. It is not a binary tree and not a search tree; there is no ordering by key.

2. **What traversal do you use and why?**
   Recursive pre-order depth-first traversal. A child's world position depends on its parent's, so the parent must be processed before its children.

3. **How does one assignment move a whole island?**
   Children store positions relative to their parent. `ForgottenSky.update` changes only the island's `y`, and the next call to `traverse` adds that value into every descendant through the `parentX`, `parentY` arguments.

4. **What is the complexity of the traversal?**
   O(n) time, because each node is visited once, and O(h) extra space for the recursion stack, where h is the height of the tree.

5. **Could the recursion overflow the stack?**
   Not in this world. The generated trees are shallow: root, island, structure, part. The stack depth equals the tree height, which the inspector shows as `height`.

6. **Where do you search the tree?**
   `findKind` is a depth-first search by node kind. `ForgottenSky` calls `gateIsland.findKind("portal")` to locate the portal node after generation.

7. **Why does `bounds()` say "call after a traversal"?**
   It starts from `worldX - x` and `worldY - y`, which is the parent's world position. That is only correct if `worldX` and `worldY` are current.

8. **Is this the same thing as recursion in the mountains?**
   Both are recursive, but the shape differs. Tree traversal recurses over a stored structure with a variable number of children. Midpoint displacement recurses over index ranges of an array and always splits in two.

## Tested by

In `tests/lucid/tests/LucidTests.java`:

- `sceneTreeTraversal` ("pre-order traversal and world positions") - order, depths, world coordinates, `count`, `height`, `depth`, `findKind`, and "child moved with its parent"
- `generatedSceneTree` ("generated islands form a valid tree") - every node visited once, parent links, `count()` matches the traversal, islands inside the sky and not overlapping
- `compositionRules` ("composition rules hold across seeds and sizes") - uses `bounds()` across several seeds and sizes
- `sameSeedSameWorld` ("same seed generates the same world") - the generation hash includes `sceneRoot.count()` and each island's `count()`
- `inspectorConcepts` ("every concept annotates and reports real data") - covers `inspect tree`
