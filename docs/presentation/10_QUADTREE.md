# 10 - Quadtree and Barnes-Hut

## 1. Concept name

Quadtree (spatial partition tree), the Barnes-Hut approximation that uses it, and the benchmark that measures it against direct summation.

## 2. Academic definition

A quadtree is a tree in which every internal node has up to four children, one for each quadrant of the square region the node covers. A point quadtree for n points subdivides a square until each leaf holds at most one point.

The Barnes-Hut algorithm (Barnes and Hut, 1986) approximates the gravitational force on each of n bodies. Each tree node stores the total mass and centre of mass of the bodies inside it. For a given body, a node whose square is small compared with its distance (size / distance < theta) is treated as one point mass; otherwise the node is opened and its children are considered. Direct summation costs n(n - 1) interactions. For bodies that are reasonably spread out and a fixed theta, Barnes-Hut typically costs on the order of n log n.

## 3. Why LUCID uses it

The Cosmic Void simulates a few hundred bodies under Newtonian gravity (with a softening length). Every body pulls on every other body. Summing all pairs on every step is O(n²). The quadtree lets the simulation replace most far-away bodies by a few aggregate masses.

LUCID keeps both methods. `gravity direct` and `gravity bh` switch between them at run time, and `benchmark` times both on the same bodies. So the claim "the tree does less work" is counted and measured, not asserted.

## 4. Which dream demonstrates it

The Cosmic Void. Command word `quadtree`. It is in the void's `inspect` overview and has a laboratory.

## 5. Which visual object it controls

The motion of every body in the void: the disc around the black hole, the wanderers, the star clusters. With the inspector on, the dividing lines of the live tree are drawn over the scene. For the selected body, the squares it used as a single mass are shaded and the bodies it summed one by one are marked in amber.

## 6. Exact source file

- `src/lucid/structures/QuadTree.java`
- `src/lucid/algorithms/BarnesHut.java`
- `src/lucid/algorithms/Gravity.java` (direct summation)
- `src/lucid/world/cosmos/GravitySim.java` (chooses the method, rebuilds the tree every step)
- `src/lucid/world/cosmos/GravityBenchmark.java`
- Inspector: `src/lucid/inspector/cosmos/QuadTreeInspector.java`

## 7. Exact class and method

- `QuadTree.build(double[] x, double[] y, double[] mass, int n)`, `QuadTree.insert(int i)`, private `QuadTree.addMass(Node node, int i)`
- `BarnesHut.accelerations(QuadTree, double[] x, double[] y, double[] mass, int n, double g, double softening2, double[] ax, double[] ay)`, private recursive `BarnesHut.walk(QuadTree.Node node)`
- `Gravity.direct(double[] x, double[] y, double[] mass, int n, double g, double eps2, double[] ax, double[] ay)`
- `GravitySim.computeForces()`
- `GravityBenchmark.run(double[][] current, double theta, double g, double softening, long seed, long atStep)`

## 8. Java code from the implementation

`QuadTree.insert`, first half of the loop: walking down through internal nodes and settling in an empty leaf. The check for a body outside the root square is elided.

```java
public boolean insert(int i) {
    double x = xs[i];
    double y = ys[i];
    // ... a body outside the root square is recorded in the "outside" list; return false
    inserted++;
    Node node = root;
    while (true) {
        descents++;
        if (node.internal) {
            // Passing through: this node's aggregate now includes the new body.
            addMass(node, i);
            int q = quadrantOf(node, x, y);
            Node child = node.child(q);
            if (child == null) {
                child = newChild(node, q);
            }
            node = child;
            continue;
        }
        if (node.count == 0) {
            // An empty leaf: the body settles here.
            node.body = i;
            nextInLeaf[i] = -1;
            addMass(node, i);
            return true;
        }
```

`QuadTree.insert`, second half of the loop: splitting an occupied leaf. The maximum-depth case (chain the body into the leaf) is elided.

```java
        // ... if (node.depth >= maxDepth): share the leaf by chaining the bodies; return true
        // An occupied leaf: split it. Its body moves down into the matching
        // quadrant, the node becomes internal (keeping its mass totals), and
        // the loop continues to place the new body below it.
        int resident = node.body;
        node.body = -1;
        node.internal = true;
        subdivisions++;
        Node child = newChild(node, quadrantOf(node, xs[resident], ys[resident]));
        child.body = resident;
        nextInLeaf[resident] = -1;
        addMass(child, resident);
    }
}
```

`QuadTree.addMass`, complete.

```java
private void addMass(Node node, int i) {
    double m = ms[i];
    double total = node.mass + m;
    if (total > 0) {
        node.comX = (node.comX * node.mass + xs[i] * m) / total;
        node.comY = (node.comY * node.mass + ys[i] * m) / total;
    } else {
        node.comX = xs[i];
        node.comY = ys[i];
    }
    node.mass = total;
    node.count++;
}
```

`BarnesHut.walk`. Elided: the exact pair forces inside a leaf, the lines that record the trace for the inspector, and three of the four recursive calls.

```java
private void walk(QuadTree.Node node) {
    nodeVisits++;
    if (node.count == 0) {
        return; // an empty leaf pulls on nobody
    }
    if (node.isLeaf()) {
        // ... exact pair force with each body in this leaf, except the body itself
        return;
    }
    double dx = node.comX - selfX;
    double dy = node.comY - selfY;
    double d2 = dx * dx + dy * dy;
    double size = node.half * 2;
    // size / distance < theta, written without the square root or the division.
    if (size * size < theta2 * d2 && !node.contains(selfX, selfY)) {
        pull(node.comX, node.comY, node.mass);
        interactions++;
        return;
    }
    if (node.nw != null) {
        walk(node.nw);
    }
    // ... the same for ne, sw and se
}
```

`GravityBenchmark.measure`, the timing loop.

```java
for (int r = 0; r < repeats; r++) {
    long t0 = System.nanoTime();
    row.directInteractions = Gravity.direct(x, y, m, n, g, eps2, dax, day);
    long t1 = System.nanoTime();
    tree.build(x, y, m, n);
    long t2 = System.nanoTime();
    row.treeInteractions = bh.accelerations(tree, x, y, m, n, g, eps2, tax, tay);
    long t3 = System.nanoTime();
    row.directMs = Math.min(row.directMs, (t1 - t0) / 1e6);
    row.buildMs = Math.min(row.buildMs, (t2 - t1) / 1e6);
    row.treeForceMs = Math.min(row.treeForceMs, (t3 - t2) / 1e6);
}
```

## 9. Explanation of the code

**Storage.** The tree does not hold body objects. It works on three parallel arrays (`xs`, `ys`, `ms`) owned by the caller and refers to a body by its index. Nodes come from a pool that is reused on every rebuild, so rebuilding each step creates no garbage once the pool has grown.

**Insert.** Start at the root and loop. If the node is internal, add the body's mass to it, pick the quadrant (`quadrantOf`: a point on a dividing line goes east or south), create the child if it does not exist yet, and go down. If the node is an empty leaf, the body settles there. If the leaf is occupied, split it: the resident body moves into its quadrant as a new child, the node becomes internal and keeps its mass totals, and the loop runs again on the same node, which is now internal. If two bodies are so close that the depth limit (`DEFAULT_MAX_DEPTH = 20`) is reached, they share the leaf through the `nextInLeaf` chain instead of splitting forever.

**Aggregates.** `addMass` folds one body into a node's count, total mass and centre of mass with a running weighted average. Every node on the path from the root to the body's leaf is updated during the insert, so the aggregates are complete as soon as the tree is built. No second pass is needed.

**Walk.** For one body, `walk` starts at the root. An empty node contributes nothing. A leaf contributes exact pair forces. For an internal node the opening test is `size * size < theta2 * d2`, which is `size / distance < theta` without a square root or division. If it passes, the whole node counts as one interaction with its centre of mass. If not, the children are walked. One safeguard is added to the textbook rule: a node whose square contains the body itself is always opened, because its aggregate would include that body.

**Per step.** `GravitySim.computeForces` copies positions and masses into scratch arrays, calls `tree.build`, and then calls either `barnesHut.accelerations` or `Gravity.direct`. The tree is rebuilt in both modes, because the inspector draws it; only Barnes-Hut reads it for forces.

**Benchmark.** `GravityBenchmark.run` first runs 30 warm-up rounds on a 400-body disc so the JIT has compiled both kernels. It then measures a copy of the dream's current bodies and three synthetic discs of 500, 2000 and 8000 bodies. For each it keeps the fastest of several repeats and reports direct time, tree build plus tree force time, interaction counts and the median relative error of the Barnes-Hut accelerations. It works on copies with its own tree and its own random stream, so it does not change the dream. It is the one place in the void that reads the system clock.

## 10. Time complexity

n = bodies, D = depth of the tree (at most `maxDepth` = 20).

| Operation | Typical | Worst case |
|---|---|---|
| `QuadTree.insert` | O(log n) for well spread bodies | O(D) |
| `QuadTree.build` | O(n log n) | O(n x D) when many bodies are very close together |
| `BarnesHut.walk` for one body | about O(log n) nodes at a fixed theta | O(n): every node opened (small theta, or a body inside a dense cluster) |
| `BarnesHut.accelerations` | about O(n log n) | O(n²) |
| `Gravity.direct` | O(n²), exactly n(n - 1) interactions | the same |

**"O(n log n)" is a typical figure, not a guarantee.** It assumes bodies that are reasonably spread out and a fixed theta. With theta = 0 no node is ever accepted and the result is the direct sum (the test `barnesHutExactAtZeroTheta` checks that). For small n the cost of building and walking the tree can outweigh the saving.

What one run on the development machine showed:

- `java -jar lucid.jar --world void --headless --frames 600 --size 120x30` reported, at step 600: 426 bodies, a quadtree of 772 nodes with depth 11, `Interactions 31130 / step` against `all pairs 181050`. That is about 17% of the direct count. These counts are deterministic for a given seed and size.
- `java -jar lucid.jar --world void --headless --frames 60 --size 120x30 --run "benchmark"` printed `Bench n=421    0.68 / 0.76 ms` (direct / tree build plus force). In that run, at 421 bodies, the tree did far fewer interactions and was still not faster in wall-clock time. Timings at this size are fractions of a millisecond and vary from run to run.
- The rows for 500, 2000 and 8000 bodies are not printed by the headless report. They appear in the `inspect quadtree` panel after typing `benchmark`, under `Measured ms: direct / tree`. That is where the gap between O(n²) and the tree becomes visible, and it is the figure to show live.

## 11. Space complexity

Typically O(n) nodes (772 nodes for 426 bodies in the run above). In the worst case two very close bodies force a chain of single-child splits down to the depth limit, so the bound is O(n x D). Each node holds its square, four child references, a body index, a count, a mass and a centre of mass. `nextInLeaf` is one `int` per body. The pool keeps its largest size between rebuilds.

## 12. Important limitations

- **It is an approximation.** Larger theta is faster and less accurate. The benchmark reports the median relative error. The `theta` command accepts 0.2 to 1.5; the default is 0.6.
- **Not always faster.** See section 10. At a few hundred bodies the two methods take similar time on the development machine.
- **Rebuilt from scratch every step.** Bodies move, so the tree is not updated in place. The rebuild is part of the cost; `Row.treeMs()` adds build and force time together.
- **Two dimensions only.** The void is a plane. An octree would be needed for 3D.
- **Depth limit.** Subdivision stops at depth 20. Bodies that still share a square are chained in one leaf and summed exactly.
- **Recursion in the walk.** `walk` is recursive; its depth is bounded by the tree depth, so at most 21 frames.
- **Softened Newtonian gravity.** The black hole is a very massive body. Nothing here is general relativity.
- **The laboratory shows building, not the force walk.** `demo quadtree` inserts a frozen copy of the bodies one per step into a private tree. The Barnes-Hut walk is shown by the inspector's shading for the selected body, not stepped.
- **The trace is for one body.** `BarnesHut.setTraceBody` records how one body was treated during the normal evaluation. If the method is `direct`, there is no trace and the panel says so.

## 13. Terminal commands to show it

```
world void
show quadtree
next
theta 0.3
theta 1.2
theta 0.6
gravity direct
gravity bh
benchmark
demo quadtree
lab pause
lab reset
lab step
lab step 50
lab run
lab off
inspect off
```

- `show quadtree`: the label reads `QUADTREE  B<id>: k interactions, not n-1`. The panel shows `Nodes`, `depth`, `Bodies`, `Method` and theta, then for the selected body `Used as one mass`, `Opened`, `Single bodies` and `Interactions k of n-1 direct`, then for the whole step `Interactions` against `All pairs n(n-1)`.
- `next` selects the next tracked body (`body <id>` selects any body).
- `theta 0.3` replies `theta: 0.30 - k interactions per step (barnes-hut)`. Lower theta opens more squares; higher theta accepts more. Watch the interaction count change.
- `gravity direct` replies `gravity: direct - k interactions per step for n bodies`, where k is n(n - 1). `gravity bh` switches back.
- `benchmark` runs the measurement and replies with `n=... direct / tree ms` for each set. With `show quadtree` open, the panel now lists all four rows with their error.
- `demo quadtree`: after `lab reset`, each `lab step` inserts one body. The status line reads `B<id>: v node visits, s subdivisions`. The panel shows `Inserted`, `Nodes`, `depth`, `Node visits` and `Subdivisions`.

## 14. A short classroom explanation

"Every body here pulls on every other body. With about four hundred bodies that is over a hundred and seventy thousand interactions per step if I sum them all. The quadtree cuts space into squares until each square holds one body, and every square remembers the total mass inside it and where its centre of mass is. For this highlighted body, a far-away square full of bodies is treated as one heavy point: the shaded squares. Only the nearby bodies, in amber, are summed one by one. The panel shows the count: a few dozen interactions instead of four hundred. It is an approximation, controlled by theta, and it is not free: the tree has to be rebuilt every step. `benchmark` measures both methods now, on this machine."

## 15. Likely viva questions and answers

1. **What does each node of your quadtree store?**
   The centre and half-size of its square, its depth, four child references (null where no body has landed), a body index if it is a leaf, and the count, total mass and centre of mass of everything below it.

2. **How does insertion work when a leaf is already occupied?**
   The leaf is split. Its resident body moves into the matching quadrant as a new child, the node becomes internal, and the loop continues from that node to place the new body. If both land in the same quadrant, the split repeats one level down.

3. **What happens when two bodies are at the same position?**
   Splitting would never separate them. Subdivision stops at `maxDepth` (20) and the bodies share the leaf through the `nextInLeaf` chain. The force walk sums a shared leaf's bodies exactly. The test `quadTreeEdgeCases` covers it.

4. **Is Barnes-Hut O(n log n)?**
   Typically, for well spread bodies and a fixed theta. It is not guaranteed. With theta near 0 every node is opened and the cost is O(n²). Dense clusters also raise the cost. And the tree must be built first. The code counts interactions and node visits so the claim can be checked instead of assumed.

5. **Is it faster than direct summation in your program?**
   It does much less work: about 31 thousand interactions per step instead of 181 thousand in one run with 426 bodies. In wall-clock time, at that size, one benchmark run on the development machine gave 0.68 ms direct against 0.76 ms for the tree, so not faster there. The advantage shows at larger n; the benchmark's 2000-body and 8000-body rows in the inspector panel show it.

6. **What is theta and what does changing it do?**
   The opening angle. A node is accepted as one mass if its size divided by its distance is below theta. Smaller theta opens more nodes: more accurate, more work. `theta 0.3` and `theta 1.2` show both directions live. The benchmark reports the resulting median error.

7. **Why rebuild the tree every step instead of updating it?**
   Every body moves every step. Building is one insertion per body into pooled nodes. Updating in place would need deletion and re-insertion with aggregate repair along two paths, which is more code for no clear gain at this size.

8. **Why is a node that contains the body always opened?**
   Its aggregate mass includes the body itself, so using it as a point mass would make the body pull on itself. The textbook test alone can accept such a node when theta is large. The extra condition `!node.contains(selfX, selfY)` prevents that.
