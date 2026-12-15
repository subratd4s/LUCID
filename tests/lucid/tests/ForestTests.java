package lucid.tests;

import static lucid.tests.TestHarness.check;
import static lucid.tests.TestHarness.equal;

import java.util.ArrayList;
import java.util.List;
import lucid.algorithms.FloodFill;
import lucid.algorithms.GridBfs;
import lucid.algorithms.GridDfs;
import lucid.algorithms.RecursiveTree;
import lucid.engine.Engine;
import lucid.events.WorldEvent;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Lab;
import lucid.inspector.Overlay;
import lucid.inspector.forest.ForestInspectors;
import lucid.particles.Particle;
import lucid.particles.ParticleType;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Layer;
import lucid.structures.BranchNode;
import lucid.structures.NavGrid;
import lucid.structures.ParticleList;
import lucid.util.Rng;
import lucid.util.Telemetry;
import lucid.world.Gate;
import lucid.world.Quality;
import lucid.world.forest.Creature;
import lucid.world.forest.ForestEvent;
import lucid.world.forest.ForestTree;
import lucid.world.forest.SilentForest;

/**
 * Tests for Dream II, The Silent Forest: its algorithms on small hand-made
 * grids, and the generated world itself. Deterministic and headless.
 */
public final class ForestTests {
    private static final double DT = 1.0 / 30;

    private ForestTests() {
    }

    public static void main(String[] args) {
        TestHarness t = new TestHarness();
        register(t);
        System.exit(t.finish());
    }

    public static void register(TestHarness t) {
        t.section("Silent Forest - algorithms");
        t.test("bfs finds shortest paths on a hand-made grid", ForestTests::bfsHandMade);
        t.test("bfs reports an unreachable goal", ForestTests::bfsUnreachable);
        t.test("bfs can be stepped one dequeue at a time", ForestTests::bfsStepping);
        t.test("dfs visits exactly the connected component, each cell once", ForestTests::dfsComponent);
        t.test("dfs stack is always a connected trail", ForestTests::dfsTrail);
        t.test("flood fill measures hand-made regions", ForestTests::floodHandMade);
        t.test("recursive tree: nodes equal calls, parents and depths are consistent", ForestTests::treeStructure);
        t.test("recursive tree: same seed same tree, sway moves twigs but not the trunk", ForestTests::treeSway);

        t.section("Silent Forest - world");
        t.test("forest generation and simulation are deterministic", ForestTests::deterministic);
        t.test("different seeds give different forests", ForestTests::seedsDiffer);
        t.test("every water cell is labelled; regions are disjoint and classified", ForestTests::waterRegions);
        t.test("portals and mushrooms are reachable; both banks are connected", ForestTests::reachability);
        t.test("bfs on the real grid matches brute-force distances", ForestTests::bfsRealGrid);
        t.test("creatures never stand on blocked cells (2000 steps)", ForestTests::creaturesStayOnFloor);
        t.test("creatures explore, seek, feed and rest", ForestTests::creatureBehaviour);
        t.test("forest events run autonomously and in time order", ForestTests::eventsRun);
        t.test("manual events and weather have visible consequences", ForestTests::manualEvents);
        t.test("populations stay bounded and coordinates finite (6000 steps)", ForestTests::bounded);
        t.test("fireflies keep apart and scale with quality", ForestTests::fireflies);
        t.test("the forest paints at 80x22, 120x28 and 200x60", ForestTests::paints);
        t.test("painting is a pure function of the state", ForestTests::paintIsPure);
        t.test("gates lead to the sky and the void and can be awakened", ForestTests::gates);
        t.test("forest composition holds across seeds and sizes", ForestTests::composition);

        t.section("Silent Forest - inspectors");
        t.test("every forest inspector annotates and describes", ForestTests::inspectorsDraw);
        t.test("every forest lab finishes in a bounded number of steps", ForestTests::labsFinish);
        t.test("labs and inspectors do not change the dream", ForestTests::labsArePure);
        t.test("every forest explanation box is live, readable and pure", ForestTests::explanations);
        t.test("explanations follow 'next' and the labs", ForestTests::explanationsFollow);
    }

    // ---------------------------------------------------------------- helpers

    /** Builds a grid from rows of text: '#' blocked, '~' water, anything else ground. */
    private static NavGrid gridOf(String... rows) {
        NavGrid g = new NavGrid(rows[0].length(), rows.length);
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) {
                char ch = rows[r].charAt(c);
                if (ch == '#') {
                    g.set(c, r, NavGrid.ROCK);
                } else if (ch == '~') {
                    g.set(c, r, NavGrid.WATER);
                }
            }
        }
        return g;
    }

    /**
     * Distances from {@code start} by brute force: repeatedly relax every
     * edge until nothing changes (Bellman-Ford on a unit-weight graph). Slow,
     * and nothing like BFS, which is the point.
     */
    private static int[] bruteDistances(NavGrid g, int start) {
        int n = g.cellCount();
        int[] dist = new int[n];
        java.util.Arrays.fill(dist, Integer.MAX_VALUE);
        dist[start] = 0;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int cell = 0; cell < n; cell++) {
                if (dist[cell] == Integer.MAX_VALUE) {
                    continue;
                }
                for (int dir = 0; dir < NavGrid.DIRECTIONS; dir++) {
                    int next = g.neighbour(cell, dir);
                    if (next >= 0 && dist[cell] + 1 < dist[next]) {
                        dist[next] = dist[cell] + 1;
                        changed = true;
                    }
                }
            }
        }
        return dist;
    }

    private static void checkPath(NavGrid g, GridBfs bfs, int start, int goal, int expectedSteps) {
        int[] path = new int[g.cellCount()];
        int n = bfs.path(path);
        equal(expectedSteps + 1, n, "cells on the path");
        equal(start, path[0], "path starts at the start");
        equal(goal, path[n - 1], "path ends at the goal");
        for (int i = 0; i < n; i++) {
            check(g.walkable(path[i]) || i == 0, "path cell " + i + " is walkable");
            if (i > 0) {
                int d = Math.abs(g.colOf(path[i]) - g.colOf(path[i - 1]))
                    + Math.abs(g.rowOf(path[i]) - g.rowOf(path[i - 1]));
                equal(1, d, "consecutive path cells are neighbours");
            }
        }
    }

    private static SilentForest forest(long seed) {
        return new SilentForest(seed, 120, 28, Quality.BALANCED);
    }

    private static void run(SilentForest w, int steps) {
        for (int i = 0; i < steps; i++) {
            w.update(DT);
        }
    }

    // ------------------------------------------------------------- algorithms

    private static void bfsHandMade() {
        NavGrid g = gridOf(
            "..........",
            ".########.",
            ".#......#.",
            ".#.####.#.",
            ".#.#..#...",
            ".#.#.##.#.",
            "...#....#.");
        GridBfs bfs = new GridBfs(g);
        for (int start = 0; start < g.cellCount(); start += 7) {
            if (!g.walkable(start)) {
                continue;
            }
            int[] brute = bruteDistances(g, start);
            for (int goal = 0; goal < g.cellCount(); goal++) {
                if (!g.walkable(goal) || brute[goal] == Integer.MAX_VALUE) {
                    continue;
                }
                bfs.start(start, goal);
                check(bfs.run(), "goal " + goal + " reachable from " + start);
                equal(brute[goal], bfs.pathSteps(), "bfs distance " + start + " -> " + goal);
                checkPath(g, bfs, start, goal, brute[goal]);
            }
        }
        // Exploring everything (no goal) leaves every distance equal to brute force.
        bfs.start(0, -1);
        check(!bfs.run(), "a search with no goal finds none");
        int[] brute = bruteDistances(g, 0);
        for (int cell = 0; cell < g.cellCount(); cell++) {
            equal(brute[cell] == Integer.MAX_VALUE ? -1 : brute[cell], bfs.distance(cell), "distance of cell " + cell);
        }
    }

    private static void bfsUnreachable() {
        NavGrid g = gridOf(
            "....#....",
            "....#....",
            "....#....");
        GridBfs bfs = new GridBfs(g);
        bfs.start(0, g.index(8, 2));
        check(!bfs.run(), "the wall separates start and goal");
        check(bfs.finished() && !bfs.found(), "search finished without finding");
        equal(-1, bfs.pathSteps(), "no path length");
        equal(0, bfs.path(new int[g.cellCount()]), "no path cells");
        equal(12, bfs.visitedCount(), "visited exactly the 12 cells left of the wall");
        check(bfs.frontier().isEmpty(), "queue is empty when the search gives up");
    }

    private static void bfsStepping() {
        NavGrid g = gridOf(
            ".....",
            ".....",
            ".....");
        GridBfs stepped = new GridBfs(g);
        GridBfs whole = new GridBfs(g);
        int goal = g.index(4, 2);
        stepped.start(0, goal);
        whole.start(0, goal);
        whole.run();
        int steps = 0;
        int lastDistance = 0;
        while (stepped.step()) {
            steps++;
            // Cells leave the queue in non-decreasing distance: the defining property of BFS.
            int d = stepped.distance(stepped.current());
            check(d >= lastDistance, "dequeue order is by distance");
            lastDistance = d;
            check(steps <= g.cellCount(), "bounded");
        }
        equal(whole.expandedCount(), stepped.expandedCount(), "stepping and running do the same work");
        equal(6, stepped.pathSteps(), "manhattan distance on an open grid");
        equal(steps, stepped.expandedCount(), "one dequeue per step");
    }

    private static void dfsComponent() {
        NavGrid g = gridOf(
            "...#.....",
            ".#.#.###.",
            ".#...#...",
            "####.#.##",
            "..#..#...");
        GridDfs dfs = new GridDfs(g);
        dfs.start(0);
        int visited = dfs.run();
        GridBfs bfs = new GridBfs(g);
        bfs.start(0, -1);
        bfs.run();
        equal(bfs.visitedCount(), visited, "dfs and bfs agree on the component size");
        boolean[] seen = new boolean[g.cellCount()];
        for (int i = 0; i < visited; i++) {
            int cell = dfs.visitedCell(i);
            check(!seen[cell], "cell " + cell + " visited once");
            seen[cell] = true;
            check(bfs.visited(cell), "dfs stays inside the component");
            equal(i, dfs.order(cell), "order index");
        }
        equal((long) visited - 1, dfs.advances(), "one push per cell after the start");
        equal((long) visited, dfs.backtracks(), "one pop per cell");
        check(!dfs.visited(g.index(0, 4)), "the enclosed pocket is a different component");
        // Labelling all components: restart from every unvisited walkable cell.
        int components = 1;
        for (int cell = 0; cell < g.cellCount(); cell++) {
            if (g.walkable(cell) && !dfs.visited(cell)) {
                dfs.restart(cell);
                dfs.run();
                components++;
            }
        }
        equal(g.walkableCount(), dfs.visitedCount(), "every walkable cell belongs to some component");
        check(components >= 2, "more than one component");
    }

    private static void dfsTrail() {
        NavGrid g = gridOf(
            "......",
            ".##...",
            "......",
            "...#..");
        GridDfs dfs = new GridDfs(g);
        dfs.start(g.index(2, 2));
        int guard = 0;
        while (dfs.step() != GridDfs.DONE) {
            for (int i = 1; i < dfs.stack().size(); i++) {
                int a = dfs.stack().get(i - 1);
                int b = dfs.stack().get(i);
                equal(1, Math.abs(g.colOf(a) - g.colOf(b)) + Math.abs(g.rowOf(a) - g.rowOf(b)),
                    "neighbouring stack entries are neighbouring cells");
            }
            check(++guard <= g.cellCount() * 2, "at most one push and one pop per cell");
        }
        check(dfs.finished(), "finished");
        equal(g.walkableCount(), dfs.visitedCount(), "open grid: everything visited");
    }

    private static void floodHandMade() {
        boolean[][] mask = new boolean[5][8];
        String[] rows = {
            "~~...~..",
            "~....~..",
            "..~~.~..",
            "..~~.~..",
            ".....~.~"};
        for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 8; c++) {
                mask[r][c] = rows[r].charAt(c) == '~';
            }
        }
        FloodFill fill = new FloodFill(mask);
        equal(4, fill.labelAll(), "four separate regions (diagonals do not connect)");
        equal(3, fill.region(0).size, "corner pool");
        equal(5, fill.region(1).size, "the column");
        equal(4, fill.region(2).size, "the square");
        equal(1, fill.region(3).size, "the single cell");
        equal(0, fill.region(1).minRow, "column touches the top");
        equal(4, fill.region(1).maxRow, "column touches the bottom");
        equal(13L, fill.processed(), "every masked cell processed exactly once");
        for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 8; c++) {
                check(mask[r][c] == (fill.label[r][c] >= 0), "labelled iff masked at " + r + "," + c);
            }
        }
        // Stepping: one cell per step, seed first.
        FloodFill stepped = new FloodFill(mask);
        stepped.begin(2, 2);
        int steps = 0;
        while (stepped.step()) {
            steps++;
        }
        equal(4, steps, "four steps for a four-cell region");
        equal(0, stepped.order[2][2], "the seed is filled first");
        check(stepped.begin(3, 3) == null, "an already labelled cell cannot seed a new region");
        check(stepped.begin(0, 4) == null, "a cell outside the mask cannot be a seed");
    }

    private static void treeStructure() {
        RecursiveTree.Shape[] shapes = {RecursiveTree.Shape.oak(), RecursiveTree.Shape.pine(),
            RecursiveTree.Shape.birch(), RecursiveTree.Shape.snag(), RecursiveTree.Shape.ancient()};
        for (RecursiveTree.Shape shape : shapes) {
            for (long seed = 1; seed <= 6; seed++) {
                RecursiveTree tree = RecursiveTree.grow(shape, new Rng(seed * 977));
                equal(tree.recursiveCalls, tree.nodeCount(), shape.name + ": one node per recursive call");
                equal(tree.nodeCount(), tree.root.count(), shape.name + ": every node hangs under the root");
                check(tree.maxDepth <= shape.maxDepth, shape.name + ": depth bound");
                equal(tree.maxDepth, tree.root.deepest(), shape.name + ": recorded depth matches the structure");
                check(tree.nodes.get(0) == tree.root && tree.root.parent == null, "node 0 is the root");
                int childLinks = 0;
                for (int i = 0; i < tree.nodeCount(); i++) {
                    BranchNode n = tree.nodes.get(i);
                    equal(i, n.index, "creation index");
                    if (i > 0) {
                        check(n.parent != null, "every non-root node has a parent");
                        check(n.parent.children.contains(n), "the parent lists the child");
                        equal(n.parent.depth + 1, n.depth, "a child is one level deeper");
                        check(n.parent.index < n.index, "parents are created before children (pre-order)");
                    }
                    for (BranchNode child : n.children) {
                        check(child.parent == n, "child points back to its parent");
                        childLinks++;
                    }
                    check(n.length > 0 && n.thickness > 0, "positive size");
                }
                equal(tree.nodeCount() - 1, childLinks, "a tree of n nodes has n - 1 links");
                int[] per = tree.nodesPerDepth();
                equal(1, per[0], "exactly one root");
                if (shape.leafDensity > 0) {
                    check(tree.leafNodes > 0, shape.name + " carries leaves");
                } else {
                    equal(0, tree.leafNodes, "a snag is bare");
                }
            }
        }
    }

    private static void treeSway() {
        RecursiveTree a = RecursiveTree.grow(RecursiveTree.Shape.oak(), new Rng(42));
        RecursiveTree b = RecursiveTree.grow(RecursiveTree.Shape.oak(), new Rng(42));
        RecursiveTree c = RecursiveTree.grow(RecursiveTree.Shape.oak(), new Rng(43));
        equal(a.nodeCount(), b.nodeCount(), "same seed, same node count");
        a.pose(10, 40, 0, 0);
        b.pose(10, 40, 0, 0);
        c.pose(10, 40, 0, 0);
        boolean differs = a.nodeCount() != c.nodeCount();
        for (int i = 0; i < a.nodeCount(); i++) {
            check(a.nodes.get(i).x1 == b.nodes.get(i).x1 && a.nodes.get(i).y1 == b.nodes.get(i).y1,
                "same seed, same geometry");
            if (i < c.nodeCount() && a.nodes.get(i).x1 != c.nodes.get(i).x1) {
                differs = true;
            }
        }
        check(differs, "a different seed grows a different tree");
        BranchNode tip = a.nodes.get(a.nodeCount() - 1);
        double restX = tip.x1;
        double trunkX = a.root.x1;
        a.pose(10, 40, 7.5, 2.0);
        check(a.root.x1 == trunkX, "the trunk does not sway");
        check(tip.depth < 2 || tip.x1 != restX, "a deep twig moves with the wind");
        check(Math.abs(tip.x1 - restX) < 4, "sway is gentle");
        // Children always start where their parent ends: positions come from the hierarchy.
        for (BranchNode n : a.nodes) {
            if (n.parent != null) {
                check(n.x0 == n.parent.x1 && n.y0 == n.parent.y1, "child starts at parent's end");
            }
        }
    }

    // ------------------------------------------------------------------ world

    private static void deterministic() {
        SilentForest a = forest(2024);
        SilentForest b = forest(2024);
        equal(a.generationHash(), b.generationHash(), "generation hash");
        equal(a.stateHash(), b.stateHash(), "initial state hash");
        run(a, 300);
        run(b, 300);
        equal(a.stateHash(), b.stateHash(), "state hash after 300 steps");
        run(a, 900);
        run(b, 900);
        equal(a.stateHash(), b.stateHash(), "state hash after 1200 steps");
        equal(a.treeRecursiveCalls(), a.branchNodeCount(), "every branch node came from one recursive call");
    }

    private static void seedsDiffer() {
        SilentForest a = forest(1);
        SilentForest b = forest(2);
        check(a.generationHash() != b.generationHash(), "different seeds, different forests");
        run(a, 300);
        run(b, 300);
        check(a.stateHash() != b.stateHash(), "different seeds, different states");
        SilentForest c = forest(1);
        run(c, 299);
        check(a.stateHash() != c.stateHash(), "a different step count gives a different state");
    }

    private static void waterRegions() {
        for (long seed = 3; seed < 15; seed++) {
            SilentForest w = new SilentForest(seed, seed % 2 == 0 ? 120 : 90, seed % 3 == 0 ? 40 : 28,
                Quality.BALANCED);
            NavGrid g = w.grid;
            int[] counted = new int[w.waters.size()];
            for (int r = 0; r < g.rows; r++) {
                for (int c = 0; c < g.cols; c++) {
                    int id = g.waterRegion[r][c];
                    check(g.water[r][c] == (id >= 0), "seed " + seed + ": exactly the water cells are labelled");
                    if (id >= 0) {
                        counted[id]++;
                        // Disjoint and connected: a neighbouring water cell always has the same label.
                        for (int dir = 0; dir < NavGrid.DIRECTIONS; dir++) {
                            int nc = c + NavGrid.DCOL[dir];
                            int nr = r + NavGrid.DROW[dir];
                            if (g.inBounds(nc, nr) && g.water[nr][nc]) {
                                equal(id, g.waterRegion[nr][nc], "touching water cells share a region");
                            }
                        }
                    }
                }
            }
            int rivers = 0;
            long total = 0;
            for (int i = 0; i < counted.length; i++) {
                equal(w.waters.get(i).region.size, counted[i], "measured region size");
                total += counted[i];
                if (w.waters.get(i).river) {
                    rivers++;
                    equal(0, w.waters.get(i).region.minRow, "a river reaches the back edge");
                    equal(g.rows - 1, w.waters.get(i).region.maxRow, "a river reaches the front edge");
                }
            }
            equal(1, rivers, "seed " + seed + ": exactly one river");
            check(w.waters.size() >= 2, "seed " + seed + ": at least one pond besides the river");
            equal(total, w.waterFill.processed(), "flood fill processed every water cell exactly once");
            equal((long) g.waterCount(), total, "all water is accounted for");
            check(!w.fords.isEmpty(), "the river can be crossed");
        }
    }

    private static void reachability() {
        for (long seed = 20; seed < 36; seed++) {
            int width = seed % 3 == 0 ? 80 : (seed % 3 == 1 ? 120 : 160);
            int height = seed % 3 == 0 ? 22 : (seed % 3 == 1 ? 28 : 45);
            SilentForest w = new SilentForest(seed, width, height, Quality.BALANCED);
            NavGrid g = w.grid;
            String tag = "seed " + seed + " " + width + "x" + height + ": ";
            check(w.mainRegion >= 0 && w.mainCells.length > g.cellCount() / 3, tag + "a large main region");
            GridBfs bfs = new GridBfs(g);
            bfs.start(w.creatures[0].cell, -1);
            bfs.run();
            for (SilentForest.GateSite gate : w.gateSites) {
                check(gate.approachCell >= 0, tag + gate.gate.name + " has an approach cell");
                check(bfs.visited(gate.approachCell), tag + gate.gate.name + " is reachable");
            }
            int reachable = 0;
            for (SilentForest.MushroomCluster cluster : w.clusters) {
                if (bfs.visited(g.index(cluster.col, cluster.row))) {
                    reachable++;
                }
            }
            check(reachable >= 2, tag + "at least two mushroom rings reachable, found " + reachable);
            equal(w.clusters.size(), reachable, tag + "all mushroom rings reachable");
            for (SilentForest.Poi poi : w.pois) {
                check(bfs.visited(poi.cell), tag + "every point of interest is reachable");
            }
            // Both banks of the river belong to the main region (the fords connect them).
            boolean left = false;
            boolean right = false;
            for (int cell : w.mainCells) {
                int r = g.rowOf(cell);
                if (g.colOf(cell) < w.riverCentre[r] - w.riverHalf[r] - 2) {
                    left = true;
                } else if (g.colOf(cell) > w.riverCentre[r] + w.riverHalf[r] + 2) {
                    right = true;
                }
            }
            check(left && right, tag + "both banks are in the main region");
            // The region labels written by DFS agree with what BFS can reach.
            for (int cell = 0; cell < g.cellCount(); cell++) {
                boolean main = g.region[g.rowOf(cell)][g.colOf(cell)] == w.mainRegion;
                check(main == bfs.visited(cell), tag + "dfs region label matches bfs reachability");
            }
            for (Creature c : w.creatures) {
                check(w.inMainRegion(g.colOf(c.cell), g.rowOf(c.cell)), tag + "creatures start in the main region");
            }
        }
    }

    private static void bfsRealGrid() {
        SilentForest w = forest(77);
        NavGrid g = w.grid;
        int start = w.creatures[0].cell;
        int[] brute = bruteDistances(g, start);
        GridBfs bfs = new GridBfs(g);
        int tested = 0;
        for (SilentForest.Poi poi : w.pois) {
            bfs.start(start, poi.cell);
            check(bfs.run(), "point of interest reachable");
            equal(brute[poi.cell], bfs.pathSteps(), "bfs path length equals the true shortest distance");
            checkPath(g, bfs, start, poi.cell, brute[poi.cell]);
            tested++;
        }
        check(tested >= 4, "several destinations tested");
        // A goal in deep water is reported as unreachable.
        int waterCell = -1;
        for (int cell = 0; cell < g.cellCount() && waterCell < 0; cell++) {
            if (g.terrain[g.rowOf(cell)][g.colOf(cell)] == NavGrid.WATER) {
                waterCell = cell;
            }
        }
        check(waterCell >= 0, "there is deep water");
        bfs.start(start, waterCell);
        check(!bfs.run(), "deep water cannot be reached");
        equal(w.mainCells.length, bfs.visitedCount(), "a failed search visits exactly the main region");
        // A path across the river must use a ford.
        Creature c = w.creatures[0];
        boolean left = g.colOf(c.cell) < w.riverCentre[g.rowOf(c.cell)];
        for (int cell : w.mainCells) {
            boolean cellLeft = g.colOf(cell) < w.riverCentre[g.rowOf(cell)];
            if (cellLeft != left && g.terrain[g.rowOf(cell)][g.colOf(cell)] == NavGrid.GROUND
                && Math.abs(g.colOf(cell) - w.riverCentre[g.rowOf(cell)]) > w.riverHalf[g.rowOf(cell)] + 4) {
                bfs.start(c.cell, cell);
                check(bfs.run(), "the other bank is reachable");
                int[] path = new int[g.cellCount()];
                int n = bfs.path(path);
                boolean ford = false;
                for (int i = 0; i < n; i++) {
                    check(g.terrain[g.rowOf(path[i])][g.colOf(path[i])] != NavGrid.WATER, "no path cell is deep water");
                    ford |= g.terrain[g.rowOf(path[i])][g.colOf(path[i])] == NavGrid.FORD;
                }
                check(ford, "crossing the river goes over a ford");
                break;
            }
        }
    }

    private static void creaturesStayOnFloor() {
        for (long seed = 5; seed <= 7; seed++) {
            SilentForest w = new SilentForest(seed, seed == 6 ? 80 : 120, seed == 6 ? 22 : 28, Quality.HIGH);
            NavGrid g = w.grid;
            w.triggerEvent("migrate");
            for (int step = 0; step < 2000; step++) {
                w.update(DT);
                if (step == 700) {
                    w.triggerEvent("pulse");
                }
                for (Creature c : w.creatures) {
                    check(g.walkable(c.cell), "creature " + c.id + " stands on a walkable cell at step " + step);
                    check(c.nextCell < 0 || g.walkable(c.nextCell), "creature walks onto a walkable cell");
                    check(g.walkable(c.col(), c.row()), "creature's drawn cell is walkable at step " + step);
                    if (c.nextCell >= 0) {
                        int d = Math.abs(g.colOf(c.cell) - g.colOf(c.nextCell))
                            + Math.abs(g.rowOf(c.cell) - g.rowOf(c.nextCell));
                        equal(1, d, "creatures move one grid step at a time");
                    }
                    check(c.energy >= 0 && c.energy <= 1, "energy in range");
                }
            }
        }
    }

    private static void creatureBehaviour() {
        SilentForest w = forest(11);
        boolean[] seen = new boolean[Creature.State.values().length];
        long moved = 0;
        int[] lastCell = new int[w.creatures.length];
        for (int step = 0; step < 9000; step++) {
            w.update(DT);
            for (int i = 0; i < w.creatures.length; i++) {
                Creature c = w.creatures[i];
                seen[c.state.ordinal()] = true;
                if (c.cell != lastCell[i]) {
                    moved++;
                    lastCell[i] = c.cell;
                }
            }
        }
        for (Creature.State s : Creature.State.values()) {
            check(seen[s.ordinal()], "some creature was " + s.word + " within five minutes");
        }
        check(moved > 500, "creatures actually walk, cells entered: " + moved);
        check(w.pathSearches() > 20, "creatures ran breadth-first searches: " + w.pathSearches());
        int visited = 0;
        for (Creature c : w.creatures) {
            visited += c.dfs.visitedCount() + c.explorationRounds * 10;
            check(c.dfs.stack().size() <= w.lattice.walkableCount(), "dfs stack never exceeds the lattice");
        }
        check(visited > w.creatures.length * 3, "creatures explored waypoints by depth-first search");
    }

    private static void eventsRun() {
        SilentForest w = forest(31);
        equal(ForestEvent.values().length, w.scheduledEventCount(), "one of each event is scheduled at the start");
        List<WorldEvent> upcoming = w.events().upcoming();
        for (int i = 1; i < upcoming.size(); i++) {
            check(upcoming.get(i - 1).time <= upcoming.get(i).time, "pending events are ordered by time");
        }
        for (WorldEvent e : upcoming) {
            int[] at = w.eventAnchor(e);
            check(at[0] >= 0 && at[0] < w.width && at[1] >= 0 && at[1] < w.height, "anchor on screen for " + e.type);
        }
        run(w, 60 * 30);
        check(w.events().executed() >= ForestEvent.values().length, "every first event ran within a minute");
        equal(ForestEvent.values().length, w.scheduledEventCount(), "each recurring event scheduled its successor");
        double last = -1;
        int logged = 0;
        List<String> log = new ArrayList<>();
        for (String entry : w.recentEvents()) {
            log.add(entry);
        }
        for (int i = log.size() - 1; i >= 0; i--) {
            double at = Double.parseDouble(log.get(i).substring(0, log.get(i).indexOf('s')));
            check(at >= last, "events were executed in time order");
            last = at;
            logged++;
        }
        check(logged >= 3, "the event log is kept");
        check(w.events().peek().time > w.time(), "nothing overdue is left in the queue");
    }

    private static void manualEvents() {
        SilentForest w = forest(8);
        run(w, 30);
        equal(ForestEvent.values().length, w.eventNames().size(), "event names");
        for (String name : w.eventNames()) {
            check(w.triggerEvent(name), "event '" + name + "' is accepted");
        }
        check(!w.triggerEvent("earthquake"), "unknown events are refused");
        int before = w.particles.count(ParticleType.FREE);
        run(w, 2);
        check(w.pulseActive(), "the pulse is spreading");
        check(w.atmosphere.fogTarget > 0.8 || w.atmosphere.fogTarget < 0.2, "fog target changed");
        boolean gateActive = false;
        for (SilentForest.GateSite g : w.gateSites) {
            gateActive |= g.activeUntil > w.time();
        }
        check(gateActive, "a gate is stirring");
        run(w, 90);
        check(w.particles.count(ParticleType.FREE) > before + 8, "fireflies emerged");
        boolean seeking = false;
        for (Creature c : w.creatures) {
            seeking |= c.state == Creature.State.SEEK;
        }
        check(seeking, "creatures answered the pulse or the migration");
        double radius = w.pulseRadius();
        SilentForest.MushroomCluster origin = w.clusters.get(w.pulseOrigin);
        check(radius > 0 && w.pulseAt(origin.col + radius, origin.row) > 0.3, "the wave front carries light");
        check(w.setWeather("fog") && w.atmosphere.fogTarget > 0.9, "weather fog");
        check(w.setWeather("clear") && w.atmosphere.fogTarget < 0.1, "weather clear");
        check(!w.setWeather("snow"), "unknown weather is refused");
        check(w.command(new String[] {"creature", "next"}) != null, "creature next is understood");
        equal(1, w.selectedCreature, "the next creature is selected");
        check(w.command(new String[] {"sing"}) == null, "unknown commands are left to the engine");
        check(!w.helpLines().isEmpty(), "help lines");
        List<String> stats = new ArrayList<>();
        w.describeStats(stats);
        check(stats.size() >= 6, "stats lines");
        for (String line : stats) {
            check(line.length() <= 32, "stats line fits the panel: " + line);
        }
    }

    private static void bounded() {
        SilentForest w = new SilentForest(404, 120, 28, Quality.HIGH);
        int capacity = w.particles.capacity();
        for (int step = 0; step < 6000; step++) {
            w.update(DT);
            if (step % 500 == 250) {
                w.triggerEvent("fireflies");
                w.triggerEvent("portal");
                w.triggerEvent("wind");
            }
            if (step % 97 != 0) {
                continue;
            }
            check(w.particles.size() <= capacity, "particle population bounded");
            check(w.scheduledEventCount() <= 40, "event queue bounded");
            for (ParticleList.Node n = w.particles.list.head(); n != null; n = n.next) {
                Particle p = n.particle;
                check(!Double.isNaN(p.x) && !Double.isNaN(p.y) && !Double.isNaN(p.vx) && !Double.isNaN(p.vy),
                    "particle coordinates are numbers");
                check(p.x > -13 && p.x < w.width + 13 && p.y > -7 && p.y < w.height + 5, "particle in range");
                check(p.brightness >= 0 && p.brightness <= 1.0001, "brightness in range");
            }
            for (Creature c : w.creatures) {
                check(c.x >= 0 && c.x <= w.width - 1 && c.y >= 0 && c.y <= w.floorRows - 1, "creature on the floor");
            }
            for (ForestTree t : w.standing) {
                for (BranchNode n : t.tree.nodes) {
                    check(!Double.isNaN(n.x1) && !Double.isNaN(n.y1), "branch positions are numbers");
                    check(Math.abs(n.x1 - t.baseX) < w.width && Math.abs(n.y1 - t.baseY) < w.height * 4.0,
                        "branches stay near their tree");
                }
            }
            for (Gate g : w.gates()) {
                check(g.energy >= 0 && g.energy <= 1.0001, "gate energy in range");
            }
            check(w.atmosphere.fog >= 0 && w.atmosphere.fog <= 1, "fog in range");
        }
        int flies = w.particles.count(ParticleType.FREE);
        check(flies > w.fireflyTarget * 0.6 && flies <= capacity, "firefly population regenerates: " + flies);
        check(w.particles.list.removals() > 200, "fireflies die naturally and are unlinked");
        check(w.particles.rejected() < 500, "spawns are rarely refused");
    }

    private static void fireflies() {
        SilentForest low = new SilentForest(9, 120, 28, Quality.LOW);
        SilentForest mid = new SilentForest(9, 120, 28, Quality.BALANCED);
        SilentForest high = new SilentForest(9, 120, 28, Quality.HIGH);
        equal(90, low.fireflyTarget, "low target");
        equal(180, mid.fireflyTarget, "balanced target");
        equal(320, high.fireflyTarget, "high target");
        check(low.creatures.length >= 3 && high.creatures.length <= 7 && low.creatures.length <= high.creatures.length,
            "creature count follows quality");
        run(mid, 600);
        equal(mid.flyCount, mid.fireflyHash.itemCount(), "every firefly is in the spatial hash");
        check(mid.lastQueries == mid.flyCount && mid.lastCandidates > 0, "one hash query per firefly");
        long brute = (long) mid.flyCount * (mid.flyCount - 1);
        check(mid.lastCandidates < brute / 4, "the hash tests far fewer pairs than brute force");
        // Separation works: few pairs of fireflies sit almost on top of each other.
        int tight = 0;
        for (int i = 0; i < mid.flyCount; i++) {
            for (int j = i + 1; j < mid.flyCount; j++) {
                double dx = mid.flyX[i] - mid.flyX[j];
                double dy = mid.flyY[i] - mid.flyY[j];
                if (dx * dx + dy * dy < 0.5 * 0.5) {
                    tight++;
                }
            }
        }
        check(tight <= mid.flyCount / 12, "fireflies do not clump: " + tight + " tight pairs of " + mid.flyCount);
        // Individual rhythms: at any moment some are bright and some are dark.
        int bright = 0;
        int dark = 0;
        for (ParticleList.Node n = mid.particles.list.head(); n != null; n = n.next) {
            if (n.particle.type == ParticleType.FREE) {
                if (n.particle.brightness > 0.5) {
                    bright++;
                } else if (n.particle.brightness < 0.2) {
                    dark++;
                }
            }
        }
        check(bright > 5 && dark > 5, "fireflies pulse out of step: " + bright + " bright, " + dark + " dark");
    }

    private static void paints() {
        int[][] sizes = {{80, 22}, {120, 28}, {200, 60}, {40, 14}, {97, 31}};
        for (int[] size : sizes) {
            for (Quality q : Quality.values()) {
                SilentForest w = new SilentForest(600 + size[0], size[0], size[1], q);
                Compositor c = new Compositor(size[0], size[1]);
                FrameBuffer frame = new FrameBuffer(size[0], size[1]);
                w.render(c, frame);
                run(w, 40);
                w.triggerEvent("pulse");
                w.triggerEvent("portal");
                run(w, 40);
                w.render(c, frame);
                int lit = 0;
                for (int y = 0; y < size[1]; y++) {
                    for (int x = 0; x < size[0]; x++) {
                        check(frame.glyph[y][x] != 0, "every cell has a glyph");
                        if (frame.bg[y][x] != 0) {
                            lit++;
                        }
                    }
                }
                check(lit > size[0] * size[1] / 2, size[0] + "x" + size[1] + ": the picture is not empty");
                check(w.creatures.length >= 3 && w.creatures.length <= 7, "3 to 7 creatures");
            }
        }
    }

    private static void paintIsPure() {
        SilentForest a = forest(55);
        SilentForest b = forest(55);
        run(a, 200);
        run(b, 200);
        Compositor ca = new Compositor(120, 28);
        Compositor cb = new Compositor(120, 28);
        FrameBuffer fa = new FrameBuffer(120, 28);
        FrameBuffer fb = new FrameBuffer(120, 28);
        long before = a.stateHash();
        a.render(ca, fa);
        a.render(ca, fa); // painting twice changes nothing
        b.render(cb, fb);
        equal(before, a.stateHash(), "rendering does not change the state");
        for (int y = 0; y < 28; y++) {
            for (int x = 0; x < 120; x++) {
                check(fa.glyph[y][x] == fb.glyph[y][x] && fa.fg[y][x] == fb.fg[y][x] && fa.bg[y][x] == fb.bg[y][x],
                    "same state paints the same frame at " + x + "," + y);
            }
        }
        // Something on screen changes over time: the forest is alive.
        run(a, 30);
        a.render(ca, fa);
        int changed = 0;
        for (int y = 0; y < 28; y++) {
            for (int x = 0; x < 120; x++) {
                if (fa.glyph[y][x] != fb.glyph[y][x] || fa.bg[y][x] != fb.bg[y][x] || fa.fg[y][x] != fb.fg[y][x]) {
                    changed++;
                }
            }
        }
        check(changed > 40, "the picture moves: " + changed + " cells changed in a second");
    }

    private static void gates() {
        SilentForest w = forest(3);
        equal("silent-forest", w.id(), "id");
        equal("The Silent Forest", w.title(), "title");
        equal(2, w.gates().size(), "two gates");
        boolean sky = false;
        boolean cosmos = false;
        for (Gate g : w.gates()) {
            sky |= g.target.equals("forgotten-sky") && g.name.equals("moon gate");
            cosmos |= g.target.equals("cosmic-void") && g.name.equals("hollow gate");
            check(g.x >= 0 && g.x < w.width && g.y >= 0 && g.y < w.height, "gate on screen");
        }
        check(sky && cosmos, "a moon gate to the sky and a hollow gate to the void");
        run(w, 60);
        double idle = w.moonGate.gate.energy;
        w.awakenGate("forgotten-sky");
        run(w, 90);
        check(w.moonGate.gate.energy > idle + 0.4, "the awakened gate flares");
        check(w.hollowGate.gate.energy < 0.4, "the other gate stays asleep");
        run(w, 30 * 14);
        check(w.moonGate.gate.energy < 0.45, "the flare fades after about eight seconds");
        equal(w.creatures.length + w.treeCount(), w.entityCount(), "entity count");
        check(w.tagline().length() > 10, "tagline");
    }

    private static void composition() {
        int worlds = 0;
        int[][] sizes = {{80, 22}, {100, 30}, {120, 28}, {160, 45}, {200, 60}};
        for (int[] size : sizes) {
            for (long seed = 100; seed < 124; seed++) {
                SilentForest w = new SilentForest(seed, size[0], size[1], Quality.BALANCED);
                String tag = "seed " + seed + " " + size[0] + "x" + size[1] + ": ";
                NavGrid g = w.grid;
                worlds++;
                equal(size[1] - w.floorTop, w.floorRows, "the floor fills the lower part");
                check(w.hero != null && w.standing.contains(w.hero), tag + "a hero tree stands");
                double offCentre = Math.abs(w.hero.baseX - size[0] / 2.0) / size[0];
                check(offCentre > 0.12 && offCentre < 0.3, tag + "the hero is off-centre");
                check(w.hero.tree.nodeCount() >= 40, tag + "the hero is a substantial tree");
                for (ForestTree t : w.standing) {
                    check(t.tree.nodeCount() <= w.hero.tree.nodeCount() * 2, tag + "no tree dwarfs the hero");
                    for (int c = t.footLeft; c <= t.footRight; c++) {
                        equal(NavGrid.TREE, g.terrain[t.gridRow][c], tag + "trunk cells are blocked");
                    }
                }
                check(w.standing.size() >= 3, tag + "several standing trees: " + w.standing.size());
                check(w.farTrees.size() >= 8 && !w.nearTrees.isEmpty(), tag + "three depth layers");
                check(w.clusters.size() >= 3, tag + "mushroom rings: " + w.clusters.size());
                check(w.fords.size() >= 1, tag + "a ford");
                check(w.mainCells.length > g.cellCount() * 0.45, tag + "most of the floor is walkable and connected");
                for (SilentForest.GateSite gate : w.gateSites) {
                    check(gate.approachCell >= 0, tag + "gate approach");
                    check(gate.col > 2 && gate.col < size[0] - 3, tag + "gate inside the picture");
                }
                check(Math.abs(w.moonGate.col - w.hollowGate.col) > size[0] / 2, tag + "gates on opposite sides");
                for (Creature c : w.creatures) {
                    check(g.walkable(c.cell), tag + "creature starts on the floor");
                }
            }
        }
        equal(120, worlds, "worlds generated");
    }

    // -------------------------------------------------------------- inspectors

    private static List<ConceptInspector> inspectors(SilentForest w, FrameBuffer frame) {
        return new ForestInspectors().create(w, frame, new Telemetry());
    }

    private static void inspectorsDraw() {
        int[][] sizes = {{80, 22}, {120, 28}, {200, 60}};
        for (int[] size : sizes) {
            SilentForest w = new SilentForest(71, size[0], size[1], Quality.BALANCED);
            FrameBuffer frame = new FrameBuffer(size[0], size[1]);
            List<ConceptInspector> list = inspectors(w, frame);
            equal(9, list.size(), "nine concepts in the forest");
            int overview = 0;
            for (ConceptInspector i : list) {
                if (i.overview()) {
                    overview++;
                }
            }
            check(overview <= 6, "at most six labels in the overview, found " + overview);
            for (int round = 0; round < 4; round++) {
                run(w, round == 0 ? 0 : 400);
                for (ConceptInspector i : list) {
                    Layer ui = new Layer("ui", size[0], size[1]);
                    Overlay overlay = new Overlay(ui);
                    i.annotate(overlay, false);
                    i.annotate(overlay, true);
                    List<String> lines = new ArrayList<>();
                    i.describe(lines);
                    check(lines.size() >= 5, i.concept() + " describes itself");
                    boolean own = i.getClass().getName().startsWith("lucid.inspector.forest.");
                    check(!own || lines.size() <= 20, i.concept() + " panel is short: " + lines.size() + " lines");
                    check(lines.get(0).startsWith("#"), i.concept() + " panel starts with a heading");
                    for (String line : lines) {
                        String shown = line.startsWith("#") || line.startsWith("~") ? line.substring(1) : line;
                        check(shown.length() <= 42, i.concept() + " line fits the panel: '" + line + "'");
                    }
                    i.next();
                    i.annotate(overlay, true);
                    i.describe(lines);
                }
            }
        }
    }

    private static void labsFinish() {
        SilentForest w = forest(13);
        run(w, 500);
        FrameBuffer frame = new FrameBuffer(120, 28);
        int labs = 0;
        for (ConceptInspector i : inspectors(w, frame)) {
            Lab lab = i.lab();
            if (lab == null) {
                continue;
            }
            labs++;
            i.labMode(true);
            lab.reset();
            equal(0L, lab.operations(), i.concept() + " lab starts at zero operations");
            int bound = w.grid.cellCount() * 4 + 2000;
            int steps = 0;
            Layer ui = new Layer("ui", 120, 28);
            Overlay overlay = new Overlay(ui);
            List<String> lines = new ArrayList<>();
            while (lab.step()) {
                steps++;
                check(steps <= bound, i.concept() + " lab is bounded");
                if (steps % 50 == 1) {
                    i.annotate(overlay, true);
                    lines.clear();
                    i.describe(lines);
                    check(lab.status() != null && !lab.status().isEmpty(), "status text");
                }
            }
            check(lab.finished(), i.concept() + " lab reports that it finished");
            check(lab.operations() > 0, i.concept() + " lab counted its operations");
            check(!lab.step(), "a finished lab does nothing more");
            i.annotate(overlay, true);
            i.describe(lines);
            long done = lab.operations();
            lab.reset();
            check(!lab.finished() || done <= 1, i.concept() + " lab can be restarted");
            check(lab.step(), i.concept() + " lab steps again after reset");
            i.labMode(false);
            i.annotate(overlay, true);
        }
        check(labs >= 4, "bfs, dfs, flood fill and recursion have laboratories, found " + labs);
    }

    private static void labsArePure() {
        SilentForest a = forest(88);
        SilentForest b = forest(88);
        run(a, 400);
        run(b, 400);
        FrameBuffer frame = new FrameBuffer(120, 28);
        Layer ui = new Layer("ui", 120, 28);
        Overlay overlay = new Overlay(ui);
        long generation = a.generationHash();
        for (ConceptInspector i : inspectors(a, frame)) {
            i.annotate(overlay, true);
            i.describe(new ArrayList<>());
            Lab lab = i.lab();
            if (lab != null) {
                i.labMode(true);
                for (int s = 0; s < 300; s++) {
                    lab.step();
                }
                i.annotate(overlay, true);
                i.labMode(false);
            }
        }
        equal(generation, a.generationHash(), "labs leave the terrain and its labels untouched");
        equal(b.stateHash(), a.stateHash(), "inspecting does not change the state");
        run(a, 200);
        run(b, 200);
        equal(b.stateHash(), a.stateHash(), "an inspected dream evolves exactly like an untouched one");
    }

    // ------------------------------------------------------------ explanations

    private static final String[] FOREST_CONCEPTS = {"tree", "recursion", "bfs", "dfs", "floodfill", "spatial",
        "matrix"};

    /** Renders a frame and returns a copy of the explanation box's lines, after checking they are well formed. */
    private static List<String> explanation(Engine e, String tag) {
        e.renderFrame();
        check(e.inspector().explanationAvailable(), tag + ": explanation available");
        List<String> lines = new ArrayList<>(e.inspector().explanation());
        check(lines.size() >= 4, tag + ": at least 4 lines, got " + lines.size());
        check(lines.get(0).startsWith("#"), tag + ": starts with a heading: " + lines.get(0));
        int wrapped = 0;
        for (String line : lines) {
            check(line != null, tag + ": no null line");
            check(!line.trim().isEmpty() && !line.equals("#") && !line.equals("~"), tag + ": no empty line");
            check(!line.contains("NaN") && !line.contains("null") && !line.contains("Infinity"),
                tag + ": no NaN or null: " + line);
            wrapped += wrappedLines(line, 42);
        }
        check(wrapped <= 16, tag + ": short enough for the box, about " + wrapped + " wrapped lines");
        return lines;
    }

    /** How many lines a greedy word wrap at {@code width} makes of one line (its '#' or '~' does not count). */
    private static int wrappedLines(String line, int width) {
        String body = line.startsWith("#") || line.startsWith("~") ? line.substring(1) : line;
        int lines = 1;
        int used = 0;
        for (String word : body.trim().split(" +")) {
            int need = used == 0 ? word.length() : used + 1 + word.length();
            if (need > width && used > 0) {
                lines++;
                used = word.length();
            } else {
                used = need;
            }
        }
        return lines;
    }

    private static void explanations() {
        int[][] sizes = {{120, 30}, {80, 24}, {160, 45}};
        for (int[] size : sizes) {
            for (String concept : FOREST_CONCEPTS) {
                Engine e = Engine.headless(829104, size[0], size[1], "forest");
                Engine twin = Engine.headless(829104, size[0], size[1], "forest");
                e.command("inspect");
                twin.command("inspect");
                e.command("explain " + concept);
                String tag = concept + " at " + size[0] + "x" + size[1];
                for (int round = 0; round < 6; round++) {
                    for (int k = 0; k < (round == 0 ? 30 : 240); k++) {
                        e.tick(DT);
                        twin.tick(DT);
                    }
                    long before = e.simulation().world().stateHash();
                    explanation(e, tag + " round " + round);
                    equal(before, e.simulation().world().stateHash(), tag + ": explaining does not change the dream");
                    equal(twin.simulation().world().stateHash(), e.simulation().world().stateHash(),
                        tag + ": an explained dream evolves like an unexplained one");
                }
            }
        }
    }

    private static void explanationsFollow() {
        Engine e = Engine.headless(829104, 120, 30, "forest");
        e.command("inspect");
        for (int k = 0; k < 300; k++) {
            e.tick(DT);
        }
        SilentForest w = (SilentForest) e.simulation().world();
        // BFS: the box names the creature the label follows, and moves on with 'next'.
        e.command("explain bfs");
        List<String> first = explanation(e, "bfs");
        check(first.get(0).contains("creature #" + w.selected().id), "bfs names the followed creature: " + first.get(0));
        e.command("next");
        List<String> second = explanation(e, "bfs after next");
        check(second.get(0).contains("creature #" + w.selected().id), "bfs follows next: " + second.get(0));
        check(!first.equals(second), "bfs explanation changed with next");
        // Every other concept with a 'next' changes its element and so its text.
        String[] withNext = {"tree", "recursion", "dfs", "floodfill", "spatial"};
        for (String concept : withNext) {
            e.command("explain " + concept);
            List<String> before = explanation(e, concept);
            e.command("next");
            List<String> after = explanation(e, concept + " after next");
            check(!before.equals(after), concept + " explanation changed with next");
        }
        // A moving creature's explanation changes from frame to frame.
        e.command("explain bfs");
        List<String> now = explanation(e, "bfs now");
        for (int k = 0; k < 45; k++) {
            e.tick(DT);
        }
        check(!now.equals(explanation(e, "bfs later")), "bfs explanation is live");
        // With a laboratory open the box still explains, and still leaves the dream alone.
        String[] labs = {"bfs", "dfs", "recursion", "floodfill"};
        for (String concept : labs) {
            e.command("demo " + concept);
            e.command("lab step 25");
            e.command("explain " + concept);
            long before = w.stateHash();
            explanation(e, concept + " with its lab");
            equal(before, w.stateHash(), concept + ": explaining with a lab open does not change the dream");
            e.command("lab off");
        }
    }
}
