package lucid.tests;

import static lucid.tests.TestHarness.check;
import static lucid.tests.TestHarness.equal;
import static lucid.tests.TestHarness.near;

import java.util.ArrayList;
import java.util.List;
import lucid.algorithms.BarnesHut;
import lucid.algorithms.Gravity;
import lucid.engine.Engine;
import lucid.events.WorldEvent;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Lab;
import lucid.inspector.Overlay;
import lucid.inspector.cosmos.VoidInspectors;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.structures.CircularBuffer;
import lucid.structures.QuadTree;
import lucid.util.Rng;
import lucid.util.Telemetry;
import lucid.world.Gate;
import lucid.world.Quality;
import lucid.world.cosmos.Body;
import lucid.world.cosmos.BodyKind;
import lucid.world.cosmos.CosmicVoid;
import lucid.world.cosmos.GravityBenchmark;
import lucid.world.cosmos.GravitySim;

/** Tests for Dream III, The Cosmic Void: its structures, its gravity and the dream built on them. */
public final class VoidTests {
    private static final double DT = 1.0 / 30.0;

    private VoidTests() {
    }

    public static void main(String[] args) {
        TestHarness t = new TestHarness();
        register(t);
        System.exit(t.finish());
    }

    public static void register(TestHarness t) {
        t.section("The Cosmic Void - structures");
        t.test("circular buffer overwrites the oldest entry and keeps age order", VoidTests::circularBufferWraps);
        t.test("circular buffer before it is full", VoidTests::circularBufferPartial);
        t.test("quadtree: four bodies in four quadrants make four leaves", VoidTests::quadTreeFourQuadrants);
        t.test("quadtree: root mass and centre of mass equal the direct sums", VoidTests::quadTreeAggregates);
        t.test("quadtree: every node's aggregate matches its children", VoidTests::quadTreeNodeConsistency);
        t.test("quadtree edge cases: empty, one body, coincident, boundary, outside", VoidTests::quadTreeEdgeCases);
        t.test("quadtree pool is reused across rebuilds", VoidTests::quadTreeReuse);

        t.section("The Cosmic Void - gravity");
        t.test("barnes-hut with theta 0 equals the direct sum", VoidTests::barnesHutExactAtZeroTheta);
        t.test("barnes-hut accuracy at theta 0.5", VoidTests::barnesHutAccuracy);
        t.test("barnes-hut does fewer interactions than n(n-1) on a 2000-body disc", VoidTests::barnesHutWork);
        t.test("barnes-hut accounts for bodies outside the tree's root", VoidTests::barnesHutOutsideBodies);
        t.test("softening keeps forces finite at zero distance", VoidTests::softeningBoundsForce);
        t.test("leapfrog keeps a circular two-body orbit and its energy", VoidTests::twoBodyOrbitIsStable);
        t.test("removing bodies keeps list and hash map in step", VoidTests::simRemovalKeepsMapConsistent);

        t.section("The Cosmic Void - the dream");
        t.test("same seed gives the same void, different seeds differ", VoidTests::deterministic);
        t.test("the painted frame is a pure function of the state", VoidTests::paintingIsDeterministic);
        t.test("id map and body list stay consistent through captures and arrivals", VoidTests::mapMatchesList);
        t.test("events run by themselves, in time order", VoidTests::eventsRunInOrder);
        t.test("every named event can be triggered and anchored", VoidTests::eventsTriggerAndAnchor);
        t.test("the rift signals exactly once", VoidTests::riftSignalsOnce);
        t.test("commands: gravity, theta, body", VoidTests::commands);
        t.test("direct and barnes-hut dreams stay close over a short run", VoidTests::methodsAgree);
        t.test("benchmark reports measurements and leaves the state alone", VoidTests::benchmarkIsSideEffectFree);
        t.test("population stays bounded and finite over 20000 steps", VoidTests::longRunIsBounded);
        t.test("paints at 80x22, 120x28 and 200x60", VoidTests::paintsAtAllSizes);
        t.test("every inspector annotates and describes", VoidTests::inspectorsWork);
        t.test("the quadtree laboratory builds the tree without touching the dream", VoidTests::quadTreeLab);
        t.test("quality presets scale the population", VoidTests::qualityScales);

        t.section("The Cosmic Void - explanation boxes");
        t.test("every void concept explains its labelled element, live", VoidTests::explanationsAreLive);
        t.test("the quadtree explanation reports the real Barnes-Hut work", VoidTests::quadTreeExplanationMatches);
        t.test("explanations follow 'next' and the gravity method", VoidTests::explanationsFollowSelection);
    }

    // ------------------------------------------------------------- structures

    private static void circularBufferWraps() {
        CircularBuffer b = new CircularBuffer(5);
        for (int i = 0; i < 12; i++) {
            b.push(i, -i);
        }
        equal(5, b.size(), "size is capped at the capacity");
        equal(5, b.capacity(), "capacity");
        equal(12 % 5, b.writeIndex(), "write index wrapped");
        equal(7, b.overwritten(), "overwritten count");
        for (int i = 0; i < 5; i++) {
            near(7 + i, b.x(i), 0, "entry " + i + " oldest to newest");
            near(-(7 + i), b.y(i), 0, "y of entry " + i);
        }
        equal(b.writeIndex(), b.slotOf(0), "when full, the oldest entry sits at the write index");
        near(10, b.rawX(0), 0, "slot 0 was overwritten by push number 10");
        boolean threw = false;
        try {
            b.x(5);
        } catch (IndexOutOfBoundsException e) {
            threw = true;
        }
        check(threw, "reading past the newest entry is rejected");
    }

    private static void circularBufferPartial() {
        CircularBuffer b = new CircularBuffer(8);
        equal(0, b.size(), "starts empty");
        b.push(1, 2);
        b.push(3, 4);
        b.push(5, 6);
        equal(3, b.size(), "size");
        equal(3, b.writeIndex(), "write index");
        equal(0, b.slotOf(0), "oldest is slot 0 before wrapping");
        near(1, b.x(0), 0, "oldest");
        near(5, b.x(2), 0, "newest");
        check(b.slotUsed(2) && !b.slotUsed(3), "slots beyond the size are unused");
        check(!b.isFull(), "not full");
        b.clear();
        equal(0, b.size(), "cleared");
    }

    private static void quadTreeFourQuadrants() {
        double[] x = {-1, 1, -1, 1};
        double[] y = {-1, -1, 1, 1};
        double[] m = {1, 2, 3, 4};
        QuadTree tree = new QuadTree();
        tree.reset(0, 0, 2, x, y, m);
        for (int i = 0; i < 4; i++) {
            check(tree.insert(i), "body " + i + " is inside the root");
        }
        QuadTree.Node root = tree.root();
        check(root.internal, "the root was subdivided");
        equal(5, tree.nodeCount(), "root plus four leaves");
        equal(1, tree.depth(), "depth");
        equal(1, tree.subdivisions(), "one subdivision");
        check(root.nw != null && root.ne != null && root.sw != null && root.se != null, "four children");
        equal(0, root.nw.body, "north-west leaf holds body 0");
        equal(1, root.ne.body, "north-east leaf holds body 1");
        equal(2, root.sw.body, "south-west leaf holds body 2");
        equal(3, root.se.body, "south-east leaf holds body 3");
        for (int q = 0; q < 4; q++) {
            check(root.child(q).isLeaf() && root.child(q).count == 1, "child " + q + " is a one-body leaf");
        }
        equal(4, root.count, "root counts every body");
        near(10, root.mass, 1e-12, "root mass");
        near((-1 + 2 - 3 + 4) / 10.0, root.comX, 1e-12, "root centre of mass x");
        near((-1 - 2 + 3 + 4) / 10.0, root.comY, 1e-12, "root centre of mass y");
    }

    private static double[][] randomSet(int n, long seed) {
        Rng rng = new Rng(seed);
        double[][] set = new double[3][n];
        for (int i = 0; i < n; i++) {
            set[0][i] = rng.range(-100, 100);
            set[1][i] = rng.range(-100, 100);
            set[2][i] = rng.range(0.1, 5);
        }
        return set;
    }

    private static void quadTreeAggregates() {
        double[][] s = randomSet(500, 42);
        QuadTree tree = new QuadTree();
        tree.build(s[0], s[1], s[2], 500);
        double mass = 0;
        double mx = 0;
        double my = 0;
        for (int i = 0; i < 500; i++) {
            mass += s[2][i];
            mx += s[2][i] * s[0][i];
            my += s[2][i] * s[1][i];
        }
        equal(500, tree.root().count, "root body count");
        equal(500, tree.bodyCount(), "bodies inserted");
        equal(0, tree.outsideCount(), "build() sizes the root to hold everything");
        near(mass, tree.root().mass, 1e-9, "total mass");
        near(mx / mass, tree.root().comX, 1e-9, "centre of mass x");
        near(my / mass, tree.root().comY, 1e-9, "centre of mass y");
    }

    private static void quadTreeNodeConsistency() {
        double[][] s = randomSet(800, 7);
        QuadTree tree = new QuadTree();
        tree.build(s[0], s[1], s[2], 800);
        int leaves = 0;
        int leafBodies = 0;
        for (int k = 0; k < tree.nodeCount(); k++) {
            QuadTree.Node node = tree.node(k);
            if (node.isLeaf()) {
                leaves++;
                int chain = 0;
                for (int j = node.body; j >= 0; j = tree.nextInLeaf(j)) {
                    chain++;
                    check(node.contains(s[0][j], s[1][j]), "a leaf's body lies inside the leaf's square");
                }
                equal(node.count, chain, "leaf count matches its chain");
                leafBodies += chain;
                continue;
            }
            equal(-1, node.body, "an internal node holds no body directly");
            int count = 0;
            double mass = 0;
            double mx = 0;
            for (int q = 0; q < 4; q++) {
                QuadTree.Node c = node.child(q);
                if (c != null) {
                    count += c.count;
                    mass += c.mass;
                    mx += c.mass * c.comX;
                    near(node.half / 2, c.half, 1e-12, "a child is half its parent's size");
                    equal(node.depth + 1, c.depth, "child depth");
                }
            }
            equal(node.count, count, "node count is the sum of its children");
            near(node.mass, mass, 1e-9, "node mass is the sum of its children");
            near(node.comX, mx / mass, 1e-9, "node centre of mass is the weighted mean of its children");
        }
        equal(800, leafBodies, "every body is in exactly one leaf");
        check(leaves > 0 && tree.depth() >= 4, "800 scattered bodies make a tree several levels deep");
    }

    private static void quadTreeEdgeCases() {
        // Empty tree.
        QuadTree tree = new QuadTree();
        tree.build(new double[0], new double[0], new double[0], 0);
        equal(1, tree.nodeCount(), "an empty tree is a single empty root");
        equal(0, tree.root().count, "empty root");
        check(tree.root().isLeaf(), "empty root is a leaf");

        // One body.
        tree.build(new double[] {3}, new double[] {4}, new double[] {2}, 1);
        equal(1, tree.nodeCount(), "one body needs no subdivision");
        equal(0, tree.root().body, "the root leaf holds the body");
        near(3, tree.root().comX, 1e-12, "centre of mass of one body is the body");

        // Coincident bodies must not subdivide forever: they end up chained in one deepest leaf.
        double[] x = {5, 5, 5, -5};
        double[] y = {5, 5, 5, -5};
        double[] m = {1, 1, 1, 1};
        QuadTree small = new QuadTree(6);
        small.reset(0, 0, 10, x, y, m);
        for (int i = 0; i < 4; i++) {
            check(small.insert(i), "inserted " + i);
        }
        equal(6, small.depth(), "subdivision stopped at the maximum depth");
        equal(2, small.sharedLeafBodies(), "two bodies had to share a leaf");
        equal(4, small.root().count, "all four are counted");
        near(4, small.root().mass, 1e-12, "all four are weighed");
        QuadTree.Node leaf = small.root();
        while (leaf.internal) {
            leaf = leaf.child(QuadTree.quadrantOf(leaf, 5, 5));
        }
        equal(3, leaf.count, "the deepest leaf holds the three coincident bodies");
        int chain = 0;
        for (int j = leaf.body; j >= 0; j = small.nextInLeaf(j)) {
            chain++;
        }
        equal(3, chain, "its chain lists all three");

        // Bodies exactly on the dividing lines and on the outer edge.
        double[] bx = {0, 0, 10, -10, 0, 10};
        double[] by = {0, -10, 0, 0, 10, 10};
        double[] bm = {1, 1, 1, 1, 1, 1};
        QuadTree edge = new QuadTree();
        edge.reset(0, 0, 10, bx, by, bm);
        for (int i = 0; i < 6; i++) {
            check(edge.insert(i), "boundary body " + i + " is accepted (edges are inside)");
        }
        equal(6, edge.root().count, "all boundary bodies counted");
        equal(QuadTree.SE, QuadTree.quadrantOf(edge.root(), 0, 0), "the centre point goes south-east");
        equal(QuadTree.NE, QuadTree.quadrantOf(edge.root(), 0, -10), "a point on the vertical line goes east");

        // Bodies outside the root are refused but remembered.
        double[] ox = {1, 50, -2};
        double[] oy = {1, 0, 77};
        double[] om = {1, 1, 1};
        QuadTree outside = new QuadTree();
        outside.reset(0, 0, 10, ox, oy, om);
        check(outside.insert(0), "inside");
        check(!outside.insert(1), "outside is refused");
        check(!outside.insert(2), "outside is refused");
        equal(1, outside.root().count, "only the inside body is in the tree");
        equal(2, outside.outsideCount(), "two bodies recorded as outside");
        equal(1, outside.outside(0), "first outside body");
        equal(2, outside.outside(1), "second outside body");
    }

    private static void quadTreeReuse() {
        double[][] s = randomSet(300, 5);
        QuadTree tree = new QuadTree();
        tree.build(s[0], s[1], s[2], 300);
        int nodes = tree.nodeCount();
        QuadTree.Node root = tree.root();
        tree.build(s[0], s[1], s[2], 300);
        equal(nodes, tree.nodeCount(), "the same bodies give the same tree");
        check(root == tree.root(), "the root node object was reused from the pool");
        tree.build(s[0], s[1], s[2], 10);
        equal(10, tree.root().count, "a smaller rebuild forgets the old bodies");
    }

    // ---------------------------------------------------------------- gravity

    private static void barnesHutExactAtZeroTheta() {
        double[][] s = randomSet(200, 11);
        int n = 200;
        double[] dx = new double[n];
        double[] dy = new double[n];
        double[] bx = new double[n];
        double[] by = new double[n];
        long direct = Gravity.direct(s[0], s[1], s[2], n, 1.0, 0.25, dx, dy);
        QuadTree tree = new QuadTree();
        tree.build(s[0], s[1], s[2], n);
        BarnesHut bh = new BarnesHut();
        bh.theta = 0;
        long tree0 = bh.accelerations(tree, s[0], s[1], s[2], n, 1.0, 0.25, bx, by);
        equal(direct, tree0, "with theta 0 every pair is evaluated");
        for (int i = 0; i < n; i++) {
            double scale = Math.abs(dx[i]) + Math.abs(dy[i]) + 1e-12;
            check(Math.abs(bx[i] - dx[i]) / scale < 1e-9 && Math.abs(by[i] - dy[i]) / scale < 1e-9,
                "body " + i + " matches the direct sum");
        }
    }

    private static void barnesHutAccuracy() {
        double[][] s = GravityBenchmark.syntheticDisc(400, new Rng(99));
        int n = 400;
        double eps2 = CosmicVoid.SOFTENING * CosmicVoid.SOFTENING;
        double[] dx = new double[n];
        double[] dy = new double[n];
        double[] bx = new double[n];
        double[] by = new double[n];
        Gravity.direct(s[0], s[1], s[2], n, 1.0, eps2, dx, dy);
        QuadTree tree = new QuadTree();
        tree.build(s[0], s[1], s[2], n);
        BarnesHut bh = new BarnesHut();
        bh.theta = 0.5;
        bh.accelerations(tree, s[0], s[1], s[2], n, 1.0, eps2, bx, by);
        double median = GravityBenchmark.medianRelativeError(dx, dy, bx, by, n);
        check(median < 0.03, "median relative force error " + median + " is below 3%");

        // A scattered set with no dominant mass is the harder case for the approximation.
        double[][] r = randomSet(400, 314);
        Gravity.direct(r[0], r[1], r[2], n, 1.0, eps2, dx, dy);
        tree.build(r[0], r[1], r[2], n);
        bh.accelerations(tree, r[0], r[1], r[2], n, 1.0, eps2, bx, by);
        double scattered = GravityBenchmark.medianRelativeError(dx, dy, bx, by, n);
        check(scattered < 0.03, "median error on a scattered set " + scattered + " is below 3%");

        bh.theta = 1.2;
        bh.accelerations(tree, r[0], r[1], r[2], n, 1.0, eps2, bx, by);
        double loose = GravityBenchmark.medianRelativeError(dx, dy, bx, by, n);
        check(loose > scattered, "a larger theta is less accurate (" + loose + " vs " + scattered + ")");
    }

    private static void barnesHutWork() {
        int n = 2000;
        double[][] s = GravityBenchmark.syntheticDisc(n, new Rng(2024));
        double[] bx = new double[n];
        double[] by = new double[n];
        QuadTree tree = new QuadTree();
        tree.build(s[0], s[1], s[2], n);
        BarnesHut bh = new BarnesHut();
        bh.theta = 0.6;
        long interactions = bh.accelerations(tree, s[0], s[1], s[2], n, 1.0, 2.25, bx, by);
        long pairs = (long) n * (n - 1);
        check(interactions > 0, "interactions were counted");
        check(interactions < pairs / 4, interactions + " interactions is well below n(n-1) = " + pairs);
        check(bh.nodeVisits >= interactions / 4, "node visits were counted (" + bh.nodeVisits + ")");
        bh.theta = 1.0;
        long loose = bh.accelerations(tree, s[0], s[1], s[2], n, 1.0, 2.25, bx, by);
        check(loose < interactions, "a larger theta needs fewer interactions");
    }

    private static void barnesHutOutsideBodies() {
        double[] x = {0, 3, -4, 60};
        double[] y = {0, 1, 2, -5};
        double[] m = {5, 1, 2, 9};
        int n = 4;
        double[] dx = new double[n];
        double[] dy = new double[n];
        double[] bx = new double[n];
        double[] by = new double[n];
        Gravity.direct(x, y, m, n, 1.0, 0.01, dx, dy);
        QuadTree tree = new QuadTree();
        tree.reset(0, 0, 10, x, y, m); // body 3 is far outside this root
        for (int i = 0; i < n; i++) {
            tree.insert(i);
        }
        equal(1, tree.outsideCount(), "one body outside");
        BarnesHut bh = new BarnesHut();
        bh.theta = 0;
        bh.accelerations(tree, x, y, m, n, 1.0, 0.01, bx, by);
        for (int i = 0; i < n; i++) {
            near(dx[i], bx[i], 1e-9, "x acceleration of body " + i + " includes the outside body");
            near(dy[i], by[i], 1e-9, "y acceleration of body " + i);
        }
    }

    private static void softeningBoundsForce() {
        double eps = CosmicVoid.SOFTENING;
        double eps2 = eps * eps;
        // Two bodies in exactly the same place: the softened force is zero, not infinite.
        double[] x = {1, 1};
        double[] y = {2, 2};
        double[] m = {1000, 1000};
        double[] ax = new double[2];
        double[] ay = new double[2];
        Gravity.direct(x, y, m, 2, 1.0, eps2, ax, ay);
        check(ax[0] == 0 && ay[0] == 0 && ax[1] == 0 && ay[1] == 0, "zero distance gives zero, finite force");

        // At any separation the pull of a mass M is at most 2 G M / (3 sqrt(3) eps^2).
        double bound = 2 * 1000 / (3 * Math.sqrt(3) * eps2) * 1.000001;
        for (double d = 1e-9; d < 100; d *= 3) {
            x[1] = 1 + d;
            Gravity.direct(x, y, m, 2, 1.0, eps2, ax, ay);
            check(!Double.isNaN(ax[0]) && !Double.isInfinite(ax[0]), "finite at distance " + d);
            check(Math.abs(ax[0]) <= bound, "bounded at distance " + d + ": " + ax[0]);
        }

        // The same through the tree (coincident bodies share a leaf).
        x[1] = 1;
        QuadTree tree = new QuadTree();
        tree.build(x, y, m, 2);
        BarnesHut bh = new BarnesHut();
        bh.accelerations(tree, x, y, m, 2, 1.0, eps2, ax, ay);
        check(ax[0] == 0 && ay[1] == 0, "barnes-hut is finite for coincident bodies too");
    }

    private static void twoBodyOrbitIsStable() {
        for (GravitySim.Method method : GravitySim.Method.values()) {
            GravitySim sim = new GravitySim(0.0); // no softening: the textbook two-body problem
            sim.method = method;
            double bigM = 1000;
            double r = 10;
            double v = Gravity.circularSpeed(1.0, bigM, r, 0); // sqrt(G M / r) = 10
            near(10, v, 1e-12, "circular speed");
            Body star = sim.add(BodyKind.HOLE, 0, 0, 0, 0, bigM, 1, 0);
            Body planet = sim.add(BodyKind.DISC, r, 0, 0, v, 1e-6, 0.1, 0);
            double e0 = sim.totalEnergy();
            double period = 2 * Math.PI * r / v;
            int steps = (int) Math.round(40 * period / DT); // forty orbits
            double minR = r;
            double maxR = r;
            double maxDrift = 0;
            for (int i = 0; i < steps; i++) {
                sim.step(DT);
                double d = Math.hypot(planet.x - star.x, planet.y - star.y);
                minR = Math.min(minR, d);
                maxR = Math.max(maxR, d);
                if (i % 50 == 0) {
                    maxDrift = Math.max(maxDrift, Math.abs((sim.totalEnergy() - e0) / e0));
                }
            }
            check(minR > r * 0.995 && maxR < r * 1.005,
                method + ": radius stayed within 0.5% over 40 orbits (" + minR + " .. " + maxR + ")");
            check(maxDrift < 1e-3, method + ": relative energy error stayed below 0.1% (" + maxDrift + ")");
            equal((long) steps + 1, sim.forceEvaluations, method + ": one force evaluation per step");
        }
    }

    private static void simRemovalKeepsMapConsistent() {
        GravitySim sim = new GravitySim(1.0);
        List<Body> made = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            made.add(sim.add(BodyKind.DISC, i, -i, 0, 0, 1, 0.1, 0));
        }
        made.get(0).dead = true;
        made.get(7).dead = true;
        made.get(19).dead = true;
        equal(3, sim.removeDead(), "three removed");
        equal(17, sim.size(), "list shrank");
        equal(17, sim.byId.size(), "map shrank");
        check(sim.find(made.get(7).id) == null, "a removed id is no longer found");
        check(sim.find(made.get(8).id) == made.get(8), "a surviving id is still found");
        for (int i = 0; i < sim.size(); i++) {
            equal(i, sim.bodies.get(i).index, "index field matches the list position");
            if (i > 0) {
                check(sim.bodies.get(i).id > sim.bodies.get(i - 1).id, "survivors keep their order");
            }
        }
        Body added = sim.add(BodyKind.DISC, 0, 0, 0, 0, 1, 0.1, 0);
        equal(21, added.id, "ids are never reused");
        sim.step(DT);
        equal(18, sim.tree.root().count, "the tree was rebuilt for the new population");
    }

    // -------------------------------------------------------------- the dream

    private static CosmicVoid world(long seed) {
        return new CosmicVoid(seed, 120, 28, Quality.BALANCED);
    }

    private static void run(CosmicVoid w, int steps) {
        for (int i = 0; i < steps; i++) {
            w.update(DT);
        }
    }

    private static void deterministic() {
        CosmicVoid a = world(829104);
        CosmicVoid b = world(829104);
        CosmicVoid c = world(829105);
        equal(a.stateHash(), b.stateHash(), "same seed, same generated state");
        check(a.stateHash() != c.stateHash(), "different seeds generate different voids");
        run(a, 300);
        run(b, 300);
        run(c, 300);
        equal(a.stateHash(), b.stateHash(), "same seed, same state after 300 steps");
        check(a.stateHash() != c.stateHash(), "different seeds stay different");
        equal("cosmic-void", a.id(), "id");
        equal("The Cosmic Void", a.title(), "title");
        equal(a.sim.size(), a.entityCount(), "entity count is the body count");
    }

    private static String frameText(CosmicVoid w) {
        Compositor c = new Compositor(w.width, w.height);
        FrameBuffer f = new FrameBuffer(w.width, w.height);
        w.render(c, f);
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < f.height; y++) {
            sb.append(f.rowText(y, true)).append('\n');
            for (int x = 0; x < f.width; x++) {
                sb.append(Integer.toHexString(f.fg[y][x])).append(Integer.toHexString(f.bg[y][x]));
            }
        }
        return sb.toString();
    }

    private static void paintingIsDeterministic() {
        CosmicVoid a = world(77);
        CosmicVoid b = world(77);
        run(a, 240);
        run(b, 240);
        long before = a.stateHash();
        String first = frameText(a);
        equal(first, frameText(b), "two worlds in the same state paint the same frame");
        equal(first, frameText(a), "painting twice without stepping gives the same frame (pause holds still)");
        equal(before, a.stateHash(), "painting does not change the simulation");
        run(a, 1);
        check(!first.equals(frameText(a)), "one more step changes the picture");
    }

    private static void assertMapMatchesList(CosmicVoid w, String when) {
        GravitySim sim = w.sim;
        equal(sim.bodies.size(), sim.byId.size(), when + ": map and list have the same size");
        for (int i = 0; i < sim.bodies.size(); i++) {
            Body b = sim.bodies.get(i);
            check(sim.byId.get(b.id) == b, when + ": listed body " + b.id + " is found by id");
            check(!b.dead, when + ": no dead body is left in the list");
        }
        for (Integer id : sim.byId.keySet()) {
            Body b = sim.byId.get(id);
            check(b.id == id && sim.bodies.get(b.index) == b, when + ": mapped body " + id + " is in the list");
        }
        check(sim.bodies.get(0) == w.hole, when + ": the hole is still body 0");
        for (Body b : w.tracked) {
            check(sim.byId.get(b.id) == b && b.trail != null, when + ": tracked body is alive and has a trail");
        }
        check(sim.byId.get(w.selectedId()) != null, when + ": the selected id resolves");
    }

    private static void mapMatchesList() {
        CosmicVoid w = world(4242);
        assertMapMatchesList(w, "at start");
        w.triggerEvent("meteor");
        w.triggerEvent("arrival");
        long removedBefore = w.captured + w.escaped + w.meteorsPassed + w.merged;
        for (int round = 0; round < 12; round++) {
            run(w, 400);
            if (round % 3 == 0) {
                w.triggerEvent("arrival");
                w.triggerEvent("meteor");
                w.triggerEvent("gravity");
            }
            assertMapMatchesList(w, "after round " + round);
            equal(w.sim.size(), w.sim.tree.root().count + w.sim.tree.outsideCount(),
                "the tree holds the current population");
        }
        check(w.spawned > 0, "bodies were spawned");
        check(w.captured + w.escaped + w.meteorsPassed + w.merged > removedBefore,
            "bodies were removed along the way (captured " + w.captured + ", escaped " + w.escaped
                + ", meteors " + w.meteorsPassed + ")");
    }

    private static void eventsRunInOrder() {
        CosmicVoid w = world(1001);
        equal(6, w.scheduledEventCount(), "six event chains are scheduled at generation");
        double lastTime = -1;
        long executedBefore = w.events.executed();
        for (int i = 0; i < 3600; i++) {
            WorldEvent next = w.events.peek();
            double due = next.time;
            long before = w.events.executed();
            w.update(DT);
            if (w.events.executed() > before) {
                check(due <= w.time(), "an event ran only once it was due");
                check(due >= lastTime, "events ran in time order");
                lastTime = due;
            }
        }
        check(w.events.executed() - executedBefore >= 8, "events ran without being asked: "
            + w.events.executed());
        equal(6, w.scheduledEventCount(), "each recurring event scheduled its successor");
        List<WorldEvent> upcoming = w.events.upcoming();
        for (int i = 1; i < upcoming.size(); i++) {
            check(upcoming.get(i - 1).time <= upcoming.get(i).time, "the queue yields events in time order");
        }
        check(w.events.heap().isValidHeap(), "heap property holds");
        check(w.recentEvents().iterator().hasNext(), "executed events are logged");
    }

    private static void eventsTriggerAndAnchor() {
        CosmicVoid w = world(55);
        check(w.eventNames().size() == 6, "six event kinds");
        for (String name : w.eventNames()) {
            check(w.triggerEvent(name), "event '" + name + "' is accepted");
        }
        check(!w.triggerEvent("nonsense"), "unknown events are rejected");
        for (WorldEvent e : w.events.upcoming()) {
            int[] at = w.eventAnchor(e);
            check(at[0] >= 0 && at[0] < w.width && at[1] >= 0 && at[1] < w.height,
                "anchor of " + e.type.command() + " is on screen");
        }
        int bodies = w.sim.size();
        int dust = w.particleCount();
        double g = w.gravityTarget();
        run(w, 90);
        check(w.gravityTarget() != g, "gravity shift changed the target multiplier");
        check(Math.abs(w.gravityScale() - 1.0) > 1e-3, "G is easing toward it");
        check(w.sim.size() > bodies, "arrival and meteors added bodies");
        check(w.particleCount() > dust, "the dust surge and sparks added particles");
        check(w.setWeather("fog") && w.setWeather("clear") && !w.setWeather("rain"), "weather presets");
        w.setWeather("fog");
        run(w, 300);
        check(w.dustLevel() > 2.0, "fog means dense dust (" + w.dustLevel() + ")");
    }

    private static void riftSignalsOnce() {
        CosmicVoid w = world(9);
        equal(2, w.gates().size(), "two gates");
        Gate hollow = w.gates().get(0);
        Gate rift = w.gates().get(1);
        equal("silent-forest", hollow.target, "hollow gate target");
        equal("hollow gate", hollow.name, "hollow gate name");
        equal("forgotten-sky", rift.target, "rift target");
        check(rift.locked && !hollow.locked, "the rift starts locked");
        check(!w.consumeRiftSignal(), "no signal before the rift event");
        w.triggerEvent("rift");
        run(w, 2);
        check(w.consumeRiftSignal(), "the first rift event raises the signal");
        check(!w.consumeRiftSignal(), "the signal is consumed");
        rift.locked = false;
        w.triggerEvent("rift");
        run(w, 60);
        check(!w.consumeRiftSignal(), "later rift events do not signal again");
        check(rift.energy > 0.6, "the rift flares when the event runs");
        double before = hollow.energy;
        w.awakenGate("silent-forest");
        run(w, 60);
        check(hollow.energy > before && hollow.energy > 0.8, "awakenGate makes the hollow gate flare");
        run(w, 400);
        check(hollow.energy < 0.6, "and it settles again afterwards");
        for (Gate g : w.gates()) {
            check(g.x >= 0 && g.x < w.width && g.y >= 0 && g.y < w.height, "gate on screen");
        }
    }

    private static void commands() {
        CosmicVoid w = world(31);
        run(w, 30);
        check(w.command(new String[] {"unknown"}) == null, "unknown commands return null");
        check(w.helpLines().size() >= 4, "help lines");

        long n = w.sim.size();
        check(w.command(new String[] {"gravity", "direct"}).contains("direct"), "gravity direct");
        equal(GravitySim.Method.DIRECT, w.sim.method, "method switched");
        run(w, 5);
        equal((long) w.sim.size() * (w.sim.size() - 1), w.sim.lastInteractions, "direct does n(n-1) interactions");
        check(w.command(new String[] {"gravity", "bh"}).contains("barnes-hut"), "gravity bh");
        run(w, 5);
        check(w.sim.lastInteractions < n * (n - 1) / 2, "barnes-hut does far fewer");

        long at06 = w.sim.lastInteractions;
        check(w.command(new String[] {"theta", "1.2"}).contains("1.20"), "theta accepted");
        near(1.2, w.sim.barnesHut.theta, 1e-12, "theta set");
        check(w.sim.lastInteractions < at06, "a larger theta means fewer interactions");
        w.command(new String[] {"theta", "9"});
        w.command(new String[] {"theta", "0.01"});
        w.command(new String[] {"theta", "abc"});
        near(1.2, w.sim.barnesHut.theta, 1e-12, "out-of-range and malformed theta are rejected");
        w.command(new String[] {"theta", "0.6"});

        Body some = w.sim.bodies.get(w.sim.size() / 2);
        String reply = w.command(new String[] {"body", String.valueOf(some.id)});
        check(reply.contains("body " + some.id), "body <id> reports the body: " + reply);
        equal(some.id, w.selectedId(), "body <id> selects it");
        check(w.selected() == some, "selected() resolves through the map");
        check(w.command(new String[] {"body", "999999"}).contains("no body"), "a missing id is reported");
        equal(some.id, w.selectedId(), "a failed lookup keeps the selection");
        w.command(new String[] {"body", "next"});
        check(w.selected().tracked(), "body next selects a tracked body");
        List<String> stats = new ArrayList<>();
        w.describeStats(stats);
        check(stats.size() >= 8, "stats lines");
        for (String s : stats) {
            check(s.length() <= 30, "stats line fits the panel: '" + s + "'");
        }
    }

    private static void methodsAgree() {
        CosmicVoid a = world(606);
        CosmicVoid b = world(606);
        b.command(new String[] {"gravity", "direct"});
        run(a, 60);
        run(b, 60);
        equal(a.sim.size(), b.sim.size(), "same population after two seconds");
        double worst = 0;
        for (int i = 0; i < a.sim.size(); i++) {
            Body p = a.sim.bodies.get(i);
            Body q = b.sim.bodies.get(i);
            equal(p.id, q.id, "same bodies");
            worst = Math.max(worst, Math.hypot(p.x - q.x, p.y - q.y));
        }
        check(worst < 0.5, "positions differ by less than half a unit after 60 steps (" + worst + ")");
    }

    private static void benchmarkIsSideEffectFree() {
        CosmicVoid w = world(12);
        run(w, 40);
        long hash = w.stateHash();
        String reply = w.command(new String[] {"benchmark"});
        check(reply != null && reply.contains("ms"), "benchmark replies with timings: " + reply);
        equal(hash, w.stateHash(), "benchmark does not change the state hash");
        GravityBenchmark.Result result = w.lastBenchmark();
        check(result != null, "the result is kept for the inspector");
        equal(1 + GravityBenchmark.SYNTHETIC_SIZES.length, result.rows.size(), "current population plus synthetic sets");
        equal(w.sim.size(), result.rows.get(0).n, "first row is the current population");
        for (GravityBenchmark.Row row : result.rows) {
            equal((long) row.n * (row.n - 1), row.directInteractions, "direct interactions for n=" + row.n);
            check(row.treeInteractions > 0 && row.treeInteractions < row.directInteractions,
                "barnes-hut interactions counted for n=" + row.n);
            check(row.directMs > 0 && row.treeForceMs > 0 && row.buildMs >= 0, "times were measured for n=" + row.n);
            check(row.medianError >= 0 && row.medianError < 0.05, "error measured for n=" + row.n);
            check(row.nodes > row.n / 2, "tree size recorded");
        }
        // Stepping on after a benchmark gives the same future as never having run it.
        CosmicVoid twin = world(12);
        run(twin, 40);
        run(w, 50);
        run(twin, 50);
        equal(twin.stateHash(), w.stateHash(), "the dream continues exactly as if no benchmark had run");
    }

    private static void longRunIsBounded() {
        CosmicVoid w = world(829104);
        int target = w.targetPopulation();
        int maxBodies = 0;
        int minBodies = Integer.MAX_VALUE;
        for (int i = 1; i <= 20000; i++) {
            w.update(DT);
            if (i % 250 == 0) {
                int n = w.sim.size();
                maxBodies = Math.max(maxBodies, n);
                minBodies = Math.min(minBodies, n);
                for (Body b : w.sim.bodies) {
                    boolean finite = !Double.isNaN(b.x + b.y + b.vx + b.vy + b.ax + b.ay + b.mass)
                        && !Double.isInfinite(b.x + b.y + b.vx + b.vy + b.ax + b.ay + b.mass);
                    check(finite, "body " + b.id + " has finite state at step " + i);
                    double d = Math.hypot(b.x - w.hole.x, b.y - w.hole.y);
                    check(d <= CosmicVoid.BOUNDARY + 1, "body " + b.id + " is inside the boundary at step " + i);
                }
                check(w.particleCount() <= w.particles.capacity(), "particles stay within their cap");
                check(w.tracked.size() <= 12, "tracked bodies stay few (" + w.tracked.size() + ")");
            }
        }
        check(minBodies >= target * 0.9, "the disc never empties: minimum " + minBodies + " of " + target);
        check(maxBodies <= target + 120, "the population never explodes: maximum " + maxBodies + " of " + target);
        check(w.hole.mass >= CosmicVoid.HOLE_MASS && w.hole.mass < CosmicVoid.HOLE_MASS * 1.5,
            "the hole's mass stays reasonable: " + w.hole.mass);
        check(w.gravityScale() > 0.8 && w.gravityScale() < 1.25, "G stays within its range");
        assertMapMatchesList(w, "after 20000 steps");
    }

    private static final int[][] SIZES = {{80, 22}, {120, 28}, {200, 60}};

    private static void paintsAtAllSizes() {
        for (int[] size : SIZES) {
            for (Quality q : Quality.values()) {
                CosmicVoid w = new CosmicVoid(5150, size[0], size[1], q);
                Compositor c = new Compositor(size[0], size[1]);
                FrameBuffer f = new FrameBuffer(size[0], size[1]);
                w.render(c, f);
                for (String name : w.eventNames()) {
                    w.triggerEvent(name);
                }
                w.gates().get(1).locked = false;
                w.awakenGate("forgotten-sky");
                w.awakenGate("silent-forest");
                for (int i = 0; i < 150; i++) {
                    w.update(DT);
                    if (i % 10 == 0) {
                        w.render(c, f);
                    }
                }
                w.render(c, f);
                int lit = 0;
                int cx = size[0] / 2;
                int cy = size[1] / 2;
                for (int y = 0; y < f.height; y++) {
                    for (int x = 0; x < f.width; x++) {
                        if (f.glyph[y][x] != ' ') {
                            lit++;
                        }
                    }
                }
                check(lit > size[0] * size[1] / 40, size[0] + "x" + size[1] + ": the frame is not empty (" + lit + ")");
                check(f.glyph[cy - 1][cx] == ' ' && f.bg[cy - 1][cx] == 0,
                    size[0] + "x" + size[1] + ": the centre of the hole is black");
            }
        }
        // Tiny and odd sizes must not throw either.
        for (int[] size : new int[][] {{40, 16}, {81, 23}, {97, 31}}) {
            CosmicVoid w = new CosmicVoid(3, size[0], size[1], Quality.LOW);
            Compositor c = new Compositor(w.width, w.height);
            FrameBuffer f = new FrameBuffer(w.width, w.height);
            run(w, 30);
            w.render(c, f);
        }
    }

    private static void inspectorsWork() {
        for (int[] size : SIZES) {
            CosmicVoid w = new CosmicVoid(2718, size[0], size[1], Quality.BALANCED);
            Compositor c = new Compositor(size[0], size[1]);
            FrameBuffer f = new FrameBuffer(size[0], size[1]);
            List<ConceptInspector> inspectors = new VoidInspectors().create(w, f, new Telemetry());
            equal(6, inspectors.size(), "six inspectors");
            boolean[] seen = new boolean[Concept.values().length];
            int overview = 0;
            for (ConceptInspector i : inspectors) {
                seen[i.concept().ordinal()] = true;
                if (i.overview()) {
                    overview++;
                }
            }
            check(seen[Concept.QUADTREE.ordinal()] && seen[Concept.RINGBUFFER.ordinal()]
                && seen[Concept.HASHMAP.ordinal()] && seen[Concept.MATRIX.ordinal()]
                && seen[Concept.PARTICLES.ordinal()] && seen[Concept.EVENTS.ordinal()], "all six concepts present");
            check(overview <= 5, "at most five labels in the overview");
            w.triggerEvent("arrival");
            for (int round = 0; round < 6; round++) {
                run(w, 50);
                if (round == 3) {
                    w.command(new String[] {"gravity", "direct"});
                }
                if (round == 4) {
                    w.command(new String[] {"gravity", "bh"});
                    w.command(new String[] {"benchmark"});
                }
                w.render(c, f);
                long hash = w.stateHash();
                for (ConceptInspector i : inspectors) {
                    for (int pass = 0; pass < 2; pass++) {
                        c.layer(Compositor.UI).clear();
                        Overlay overlay = new Overlay(c.layer(Compositor.UI));
                        i.annotate(overlay, pass == 1);
                        List<String> lines = new ArrayList<>();
                        i.describe(lines);
                        check(!lines.isEmpty() && lines.get(0).startsWith("#"), i.concept() + " panel has a heading");
                        if (i.concept() != Concept.PARTICLES && i.concept() != Concept.EVENTS) {
                            check(lines.size() <= 20, i.concept() + " panel is short enough: " + lines.size());
                            for (String line : lines) {
                                String text = line.startsWith("#") || line.startsWith("~") ? line.substring(1) : line;
                                check(text.length() <= 42, i.concept() + " line fits the panel: '" + text + "'");
                            }
                        }
                    }
                    i.next();
                }
                equal(hash, w.stateHash(), "inspecting does not change the simulation state");
            }
        }
    }

    private static void quadTreeLab() {
        CosmicVoid w = world(1234);
        run(w, 60);
        Compositor c = new Compositor(w.width, w.height);
        FrameBuffer f = new FrameBuffer(w.width, w.height);
        w.render(c, f);
        ConceptInspector quad = null;
        for (ConceptInspector i : new VoidInspectors().create(w, f, new Telemetry())) {
            if (i.concept() == Concept.QUADTREE) {
                quad = i;
            }
        }
        check(quad != null, "quadtree inspector exists");
        Lab lab = quad.lab();
        check(lab != null, "it has a laboratory");
        long hash = w.stateHash();
        int liveNodes = w.sim.tree.nodeCount();
        quad.labMode(true);
        lab.reset();
        check(!lab.finished(), "the lab starts unfinished");
        equal(0, lab.operations(), "no operations yet");
        int steps = 0;
        List<String> lines = new ArrayList<>();
        while (lab.step()) {
            steps++;
            if (steps % 40 == 0) {
                c.layer(Compositor.UI).clear();
                quad.annotate(new Overlay(c.layer(Compositor.UI)), true);
                lines.clear();
                quad.describe(lines);
                check(lab.status() != null && !lab.status().isEmpty(), "status text");
            }
        }
        equal(w.sim.size(), steps, "one step per body");
        check(lab.finished(), "the lab finishes");
        check(!lab.step(), "stepping a finished lab does nothing");
        check(lab.operations() > steps, "operations were counted: " + lab.operations());
        quad.annotate(new Overlay(c.layer(Compositor.UI)), true);
        quad.describe(lines);
        equal(hash, w.stateHash(), "the lab did not change the dream");
        equal(liveNodes, w.sim.tree.nodeCount(), "the live tree was not touched");
        lab.reset();
        equal(0, lab.operations(), "reset starts again");
        quad.labMode(false);
    }

    private static void qualityScales() {
        CosmicVoid low = new CosmicVoid(1, 120, 28, Quality.LOW);
        CosmicVoid mid = new CosmicVoid(1, 120, 28, Quality.BALANCED);
        CosmicVoid high = new CosmicVoid(1, 120, 28, Quality.HIGH);
        equal(220, low.targetPopulation(), "low");
        equal(420, mid.targetPopulation(), "balanced");
        equal(800, high.targetPopulation(), "high");
        check(low.sim.size() < mid.sim.size() && mid.sim.size() < high.sim.size(), "body counts follow");
        check(low.particles.capacity() < high.particles.capacity(), "particle capacity follows");
        equal(mid.targetPopulation() + 1, mid.sim.size(), "the void starts at its target population, plus the hole");
    }

    // ------------------------------------------------------ explanation boxes

    private static final String[] EXPLAINED = {"quadtree", "circularbuffer", "hashmap", "matrix"};

    private static CosmicVoid voidOf(Engine e) {
        return (CosmicVoid) e.simulation().world();
    }

    private static void ticks(Engine e, int n) {
        for (int i = 0; i < n; i++) {
            e.tick(DT);
        }
    }

    /** Renders a frame (which fills the explanation) and checks the box is live and well formed. */
    private static List<String> explained(Engine e, String what) {
        e.renderFrame();
        List<String> lines = new ArrayList<>(e.inspector().explanation());
        check(e.inspector().explanationAvailable(), what + " can be explained");
        check(lines.size() >= 4, what + " has at least four lines: " + lines.size());
        check(lines.get(0).startsWith("#"), what + " starts with a heading");
        for (String line : lines) {
            check(!line.contains("NaN") && !line.contains("null") && !line.contains("Infinity"),
                what + " has no NaN, null or Infinity: '" + line + "'");
        }
        return lines;
    }

    private static void explanationsAreLive() {
        for (String concept : EXPLAINED) {
            Engine e = Engine.headless(829104, 120, 28, "void");
            e.command("inspect");
            e.command("explain " + concept);
            ticks(e, 90);
            explained(e, concept);
            String before = String.join("|", e.inspector().explanation());
            long hash = voidOf(e).stateHash();
            for (int i = 0; i < 3; i++) {
                e.renderFrame();
            }
            equal(hash, voidOf(e).stateHash(), concept + ": explaining does not change the state hash");
            boolean changed = false;
            for (int round = 0; round < 6 && !changed; round++) {
                ticks(e, 45);
                changed = !before.equals(String.join("|", explained(e, concept)));
            }
            check(changed, concept + ": the explanation changes as the dream runs");
        }
    }

    /** The first "N interactions, not M" in the explanation, as {N, M}. */
    private static long[] interactions(List<String> lines) {
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("(\\d+) interactions, not (\\d+)");
        for (String line : lines) {
            java.util.regex.Matcher m = p.matcher(line);
            if (m.find()) {
                return new long[] {Long.parseLong(m.group(1)), Long.parseLong(m.group(2))};
            }
        }
        return null;
    }

    private static void quadTreeExplanationMatches() {
        Engine e = Engine.headless(829104, 120, 28, "void");
        e.command("inspect");
        e.command("explain quadtree");
        for (int round = 0; round < 3; round++) {
            ticks(e, 60);
            List<String> lines = explained(e, "quadtree");
            CosmicVoid w = voidOf(e);
            Body selected = w.selected();
            check(lines.get(0).contains(selected.label()), "the heading names the selected body " + selected.label());
            long[] said = interactions(lines);
            check(said != null, "the explanation states the interaction count");

            // Recompute the selected body's Barnes-Hut evaluation independently on a copy of the bodies.
            double[][] set = w.sim.snapshot();
            int n = set[0].length;
            QuadTree tree = new QuadTree();
            tree.build(set[0], set[1], set[2], n);
            BarnesHut bh = new BarnesHut();
            bh.theta = w.sim.barnesHut.theta;
            bh.setTraceBody(selected.index);
            bh.accelerations(tree, set[0], set[1], set[2], n, w.sim.g, w.sim.softening * w.sim.softening,
                new double[n], new double[n]);
            equal(bh.traceInteractions(), said[0], "interactions for " + selected.label());
            equal(n - 1, said[1], "compared with the direct count");
        }
    }

    private static void explanationsFollowSelection() {
        Engine e = Engine.headless(829104, 120, 28, "void");
        e.command("inspect");
        e.command("explain quadtree");
        ticks(e, 30);
        CosmicVoid w = voidOf(e);
        String first = explained(e, "quadtree").get(0);
        String was = w.selected().label();
        e.command("next");
        String now = w.selected().label();
        check(!was.equals(now), "next selects another body");
        String second = explained(e, "quadtree after next").get(0);
        check(!first.equals(second) && second.contains(now), "the heading follows next: " + second);

        e.command("gravity direct");
        ticks(e, 3);
        List<String> direct = explained(e, "quadtree in direct mode");
        check(String.join(" ", direct).contains("not used for forces"), "direct mode says the tree is not used");
        equal(null, interactions(direct), "no Barnes-Hut interaction count in direct mode");
        e.command("gravity bh");
        ticks(e, 3);
        check(interactions(explained(e, "quadtree back in barnes-hut")) != null, "barnes-hut count is back");

        // The circular buffer and the hash map follow the same selection.
        e.command("explain circularbuffer");
        String trail = explained(e, "circular buffer").get(0);
        check(trail.contains(w.selected().label()), "the trail explained is the selected body's: " + trail);
        e.command("next");
        String trail2 = explained(e, "circular buffer after next").get(0);
        check(trail2.contains(w.selected().label()) && !trail2.equals(trail), "the trail follows next: " + trail2);
        e.command("explain hashmap");
        String map = explained(e, "hash map").get(0);
        check(map.contains("byId.get(" + w.selected().id + ")") || map.contains("byId.get(" + w.hole.id + ")"),
            "the hash map explains the selected body's lookup (or the hole's): " + map);
    }
}
