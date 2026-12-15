package lucid.tests;

import static lucid.tests.TestHarness.check;
import static lucid.tests.TestHarness.equal;
import static lucid.tests.TestHarness.near;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lucid.algorithms.Boids;
import lucid.algorithms.MidpointDisplacement;
import lucid.engine.Config;
import lucid.engine.Engine;
import lucid.engine.Simulation;
import lucid.entities.Bird;
import lucid.events.EventScheduler;
import lucid.events.EventType;
import lucid.events.WorldEvent;
import lucid.inspector.Concept;
import lucid.math.Vec2;
import lucid.particles.Particle;
import lucid.particles.ParticleSystem;
import lucid.particles.ParticleType;
import lucid.rendering.ColorMode;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Layer;
import lucid.rendering.TerminalRenderer;
import lucid.structures.BinaryMinHeap;
import lucid.structures.ParticleList;
import lucid.structures.SceneNode;
import lucid.structures.SpatialHash;
import lucid.terminal.Terminal;
import lucid.util.Rng;
import lucid.world.ForgottenSky;

/**
 * Deterministic tests for LUCID. Everything runs headless: no terminal is
 * needed, and no test depends on timing.
 *
 *   java -cp out/classes;out/test-classes lucid.tests.LucidTests
 */
public final class LucidTests {
    private LucidTests() {
    }

    public static void main(String[] args) {
        TestHarness t = new TestHarness();
        System.out.println("LUCID test suite");

        t.section("Seeds and reproducibility");
        t.test("same seed generates the same world", LucidTests::sameSeedSameWorld);
        t.test("same seed and steps give the same simulation state", LucidTests::sameSeedSameSimulation);
        t.test("same seed paints the same frame", LucidTests::sameSeedSameFrame);
        t.test("different seeds give different worlds", LucidTests::differentSeedsDiffer);
        t.test("random streams are independent and repeatable", LucidTests::rngStreams);

        t.section("Linked list (particles)");
        t.test("insertion keeps order and links", LucidTests::listInsertion);
        t.test("removal at head, middle and tail", LucidTests::listRemoval);
        t.test("removeIf and node recycling", LucidTests::listRemoveIfAndRecycling);
        t.test("particles expire and are unlinked", LucidTests::particleExpiration);
        t.test("particle population is bounded", LucidTests::particleCap);

        t.section("Priority queue (events)");
        t.test("heap pops in time order", LucidTests::heapOrder);
        t.test("equal times run in scheduling order", LucidTests::heapStableTies);
        t.test("only due events are released", LucidTests::schedulerDue);
        t.test("the world's events run autonomously", LucidTests::worldEventsRun);

        t.section("Matrices and rendering");
        t.test("layer writes are bounds-checked", LucidTests::layerBounds);
        t.test("compositor layering and transparency", LucidTests::compositorLayering);
        t.test("renderer never addresses a cell off screen", LucidTests::rendererClipping);
        t.test("renderer sends only changed cells", LucidTests::rendererDiff);
        t.test("ASCII fallback emits only ASCII", LucidTests::asciiFallback);

        t.section("Scene tree and recursion");
        t.test("pre-order traversal and world positions", LucidTests::sceneTreeTraversal);
        t.test("generated islands form a valid tree", LucidTests::generatedSceneTree);
        t.test("midpoint displacement is recursive and deterministic", LucidTests::midpointDisplacement);
        t.test("composition rules hold across seeds and sizes", LucidTests::compositionRules);

        t.section("Boids and spatial hashing");
        t.test("spatial hash finds every true neighbour", LucidTests::spatialHashNeighbours);
        t.test("separation, alignment and cohesion vectors", LucidTests::boidsVectors);
        t.test("flock stays finite and inside the sky", LucidTests::flockStability);

        t.section("Presentation controls");
        t.test("pause, resume and single stepping", LucidTests::pauseAndStep);
        t.test("fixed timestep and speed scaling", LucidTests::fixedTimestep);
        t.test("invalid commands are handled gracefully", LucidTests::invalidCommands);
        t.test("invalid options are rejected with a message", LucidTests::invalidOptions);
        t.test("seed, regenerate and demo commands", LucidTests::seedCommands);

        t.section("Inspector");
        t.test("immersive mode draws no interface", LucidTests::immersiveIsClean);
        t.test("every concept annotates and reports real data", LucidTests::inspectorConcepts);

        t.section("Lifecycle");
        t.test("terminal is restored on exit", LucidTests::terminalRestore);
        t.test("headless run completes and reports", LucidTests::headlessRun);
        t.test("long run stays bounded", LucidTests::soak);

        UniverseTests.register(t);
        ForestTests.register(t);
        VoidTests.register(t);

        System.exit(t.finish());
    }

    // ------------------------------------------------------------- seeds

    private static void sameSeedSameWorld() {
        ForgottenSky a = new ForgottenSky(829104, 120, 38);
        ForgottenSky b = new ForgottenSky(829104, 120, 38);
        equal(a.generationHash(), b.generationHash(), "generation hash");
        equal(a.stars.size(), b.stars.size(), "star count");
        equal(a.sceneRoot.count(), b.sceneRoot.count(), "scene nodes");
    }

    private static void sameSeedSameSimulation() {
        ForgottenSky a = new ForgottenSky(42, 100, 30);
        ForgottenSky b = new ForgottenSky(42, 100, 30);
        for (int i = 0; i < 600; i++) {
            a.update(Simulation.DT);
            b.update(Simulation.DT);
        }
        equal(a.stateHash(), b.stateHash(), "state hash after 600 steps");
        equal(a.particleCount(), b.particleCount(), "particle count");
    }

    private static void sameSeedSameFrame() {
        Engine a = Engine.headless(7, 90, 28);
        Engine b = Engine.headless(7, 90, 28);
        for (int i = 0; i < 120; i++) {
            a.simulation().step();
            b.simulation().step();
        }
        a.renderFrame();
        b.renderFrame();
        for (int y = 0; y < 28; y++) {
            equal(a.frame().rowText(y, true), b.frame().rowText(y, true), "row " + y);
            for (int x = 0; x < 90; x++) {
                equal(a.frame().bg[y][x], b.frame().bg[y][x], "bg " + x + "," + y);
            }
        }
    }

    private static void differentSeedsDiffer() {
        Set<Long> hashes = new HashSet<>();
        for (long seed = 1; seed <= 12; seed++) {
            hashes.add(new ForgottenSky(seed, 120, 38).generationHash());
        }
        equal(12, hashes.size(), "distinct worlds from 12 seeds");
    }

    private static void rngStreams() {
        Rng a = new Rng(5);
        Rng b = new Rng(5);
        for (int i = 0; i < 100; i++) {
            equal(a.nextLong(), b.nextLong(), "same seed, same sequence");
        }
        Rng root = new Rng(99);
        long before = root.state();
        Rng fork1 = root.fork("stars");
        Rng fork2 = root.fork("terrain");
        equal(before, root.state(), "fork does not consume the parent");
        check(fork1.nextLong() != fork2.nextLong(), "different labels give different streams");
        for (int i = 0; i < 1000; i++) {
            double d = a.nextDouble();
            check(d >= 0 && d < 1, "nextDouble in [0,1)");
            int n = a.rangeInt(3, 7);
            check(n >= 3 && n <= 7, "rangeInt inclusive bounds");
        }
    }

    // -------------------------------------------------------- linked list

    private static Particle particle(int id) {
        Particle p = new Particle();
        p.id = id;
        p.type = ParticleType.STARDUST;
        p.life = 1;
        return p;
    }

    private static String ids(ParticleList list) {
        StringBuilder sb = new StringBuilder();
        for (ParticleList.Node n = list.head(); n != null; n = n.next) {
            sb.append(n.particle.id).append(' ');
        }
        return sb.toString().trim();
    }

    private static void listInsertion() {
        ParticleList list = new ParticleList();
        check(list.isEmpty() && list.head() == null && list.tail() == null, "new list is empty");
        list.addLast(particle(1));
        list.addLast(particle(2));
        list.addLast(particle(3));
        list.addFirst(particle(0));
        equal("0 1 2 3", ids(list), "order");
        equal(4, list.size(), "size");
        equal(0, list.head().particle.id, "head");
        equal(3, list.tail().particle.id, "tail");
        check(list.tail().next == null, "tail.next is null");
        equal(4, list.insertions(), "insertion counter");
    }

    private static void listRemoval() {
        ParticleList list = new ParticleList();
        for (int i = 1; i <= 5; i++) {
            list.addLast(particle(i));
        }
        equal(1, list.removeFirst().id, "removed head");
        equal("2 3 4 5", ids(list), "after head removal");
        equal(3, list.removeAfter(list.head()).id, "removed middle");
        equal("2 4 5", ids(list), "after middle removal");
        ParticleList.Node beforeTail = list.head().next; // 4
        equal(5, list.removeAfter(beforeTail).id, "removed tail");
        equal(4, list.tail().particle.id, "tail pointer moved back");
        check(list.tail().next == null, "new tail ends the list");
        check(list.removeAfter(list.tail()) == null, "removing after the tail removes nothing");
        list.removeFirst();
        list.removeFirst();
        check(list.isEmpty() && list.head() == null && list.tail() == null, "emptied list has no head or tail");
        check(list.removeFirst() == null, "removing from an empty list is safe");
        equal(5, list.removals(), "removal counter");
        list.addLast(particle(9));
        equal("9", ids(list), "list is usable after being emptied");
    }

    private static void listRemoveIfAndRecycling() {
        ParticleList list = new ParticleList();
        for (int i = 1; i <= 10; i++) {
            list.addLast(particle(i));
        }
        int removed = list.removeIf(p -> p.id % 2 == 0);
        equal(5, removed, "removed count");
        equal("1 3 5 7 9", ids(list), "odd ids remain in order");
        equal(9, list.tail().particle.id, "tail after removeIf");
        equal(5, list.freeNodes(), "removed nodes wait on the free list");
        list.addLast(particle(11));
        equal(4, list.freeNodes(), "insertion reuses a free node");
        list.removeIf(p -> true);
        check(list.isEmpty() && list.tail() == null, "removeIf can empty the list");
    }

    private static void particleExpiration() {
        ParticleSystem ps = new ParticleSystem();
        ps.spawn(ParticleType.STARDUST, 10, 5, 0, 0, 0.5, '.', 0xFFFFFF, 0);
        ps.spawn(ParticleType.STARDUST, 12, 5, 0, 0, 5.0, '.', 0xFFFFFF, 0);
        ps.spawn(ParticleType.DUST, -500, 5, 0, 0, 5.0, '.', 0xFFFFFF, 0); // far off screen
        equal(3, ps.size(), "spawned");
        ps.update(0.1, 0.1, 0, 80, 24, 17);
        equal(2, ps.size(), "off-screen particle removed");
        for (int i = 0; i < 5; i++) {
            ps.update(0.1, 0.2 + i * 0.1, 0, 80, 24, 17);
        }
        equal(1, ps.size(), "short-lived particle expired");
        equal(1, ps.count(ParticleType.STARDUST), "per-type count");
        equal(0, ps.count(ParticleType.DUST), "per-type count for removed type");
        equal(2, ps.list.removals(), "list removals");
        equal(2, ps.pooled(), "expired particles are pooled");
    }

    private static void particleCap() {
        ParticleSystem ps = new ParticleSystem();
        for (int i = 0; i < ParticleSystem.MAX_PARTICLES + 50; i++) {
            ps.spawn(ParticleType.STARDUST, 1, 1, 0, 0, 10, '.', 0, 0);
        }
        equal(ParticleSystem.MAX_PARTICLES, ps.size(), "population capped");
        equal(50, ps.rejected(), "rejected spawns counted");
    }

    // ----------------------------------------------------- priority queue

    private static void heapOrder() {
        BinaryMinHeap<Integer> heap = new BinaryMinHeap<>();
        Rng rng = new Rng(3);
        for (int i = 0; i < 500; i++) {
            heap.push(rng.nextInt(10000));
            check(heap.isValidHeap(), "heap property after push");
        }
        List<Integer> sorted = heap.sortedSnapshot();
        equal(500, heap.size(), "snapshot leaves the heap untouched");
        int last = Integer.MIN_VALUE;
        for (int i = 0; i < 500; i++) {
            int v = heap.pop();
            check(v >= last, "pop order is non-decreasing");
            equal(sorted.get(i).intValue(), v, "snapshot matches pop order");
            check(heap.isValidHeap(), "heap property after pop");
            last = v;
        }
        check(heap.isEmpty() && heap.pop() == null && heap.peek() == null, "empty heap is safe");
    }

    private static void heapStableTies() {
        EventScheduler s = new EventScheduler();
        s.schedule(EventType.FOG_SHIFT, 5, 0, false);
        s.schedule(EventType.METEOR_SHOWER, 5, 0, false);
        s.schedule(EventType.WIND_CHANGE, 5, 0, false);
        s.schedule(EventType.PORTAL_PULSE, 1, 0, false);
        equal(EventType.PORTAL_PULSE, s.pollDue(10).type, "earliest first");
        equal(EventType.FOG_SHIFT, s.pollDue(10).type, "tie 1");
        equal(EventType.METEOR_SHOWER, s.pollDue(10).type, "tie 2");
        equal(EventType.WIND_CHANGE, s.pollDue(10).type, "tie 3");
    }

    private static void schedulerDue() {
        EventScheduler s = new EventScheduler();
        s.schedule(EventType.METEOR_SHOWER, 10, 5, false);
        s.schedule(EventType.FOG_SHIFT, 3, 1, false);
        check(s.pollDue(2.9) == null, "nothing due yet");
        WorldEvent e = s.pollDue(3.0);
        check(e != null && e.type == EventType.FOG_SHIFT, "event released exactly when due");
        check(s.pollDue(9.99) == null, "later event still waits");
        equal(1, s.size(), "one pending");
        equal(1, s.executed(), "one executed");
        equal(10.0, s.upcoming().get(0).time, "upcoming list");
    }

    private static void worldEventsRun() {
        ForgottenSky w = new ForgottenSky(829104, 120, 38);
        equal(5, w.events.size(), "five recurring events scheduled at start");
        double windBefore = w.atmosphere.windTarget;
        for (int i = 0; i < 30 * 45; i++) {
            w.update(Simulation.DT);
        }
        check(w.events.executed() >= 5, "all first events ran within 45 s, ran " + w.events.executed());
        equal(5, w.events.size(), "each recurring event rescheduled itself");
        check(w.atmosphere.windTarget != windBefore, "wind event changed the wind");
        check(w.events.peek().time > w.time(), "next event lies in the future");
        check(w.events.heap().isValidHeap(), "event heap is valid");
        check(w.triggerEvent("meteor"), "manual trigger accepted");
        check(!w.triggerEvent("earthquake"), "unknown event rejected");
        w.update(Simulation.DT);
        check(w.meteorsPending() > 0 || w.particles.count(ParticleType.METEOR) > 0, "manual meteor shower started");
    }

    // ------------------------------------------------ matrices, rendering

    private static void layerBounds() {
        Layer layer = new Layer("test", 10, 5);
        layer.put(-1, 0, 'x', 1);
        layer.put(10, 0, 'x', 1);
        layer.put(0, -1, 'x', 1, 2);
        layer.put(0, 5, 'x', 1, 2);
        layer.setBg(99, 99, 3);
        layer.tint(-5, 2, 3, 0.5);
        layer.text(7, 2, "hello", 1); // runs off the right edge
        check(layer.inBounds(0, 0) && layer.inBounds(9, 4), "corners are inside");
        check(!layer.inBounds(10, 4) && !layer.inBounds(9, 5) && !layer.inBounds(-1, 0), "outside is outside");
        equal('h', layer.glyph[2][7], "text start");
        equal('l', layer.glyph[2][9], "text clipped at the edge");
        equal(0, layer.glyph[0][0], "untouched cell stays transparent");
        FrameBuffer f = new FrameBuffer(4, 3);
        f.set(4, 0, 'x', 1, 1);
        f.set(0, 3, 'x', 1, 1);
        f.set(3, 2, 'q', 5, 6);
        equal('q', f.glyph[2][3], "frame buffer write");
    }

    private static void compositorLayering() {
        Compositor c = new Compositor(4, 2);
        FrameBuffer f = new FrameBuffer(4, 2);
        c.layer(Compositor.SKY).put(0, 0, 's', 0x111111, 0x000020);
        c.layer(Compositor.SKY).put(1, 0, 's', 0x111111, 0x000020);
        c.layer(Compositor.MOUNTAINS).put(1, 0, 'm', 0x222222);          // glyph only
        c.layer(Compositor.ARCHITECTURE).setBg(0, 0, 0x300000);          // background only
        c.layer(Compositor.UI).put(1, 0, 'u', 0x444444, 0x050505);
        c.compose(f, Compositor.SKY, Compositor.PARTICLES);
        equal('s', f.glyph[0][0], "lower glyph shows through a background-only layer");
        equal(0x300000, f.bg[0][0], "upper background wins");
        equal('m', f.glyph[0][1], "upper glyph wins");
        equal(0x000020, f.bg[0][1], "glyph-only layer keeps the lower background");
        equal(' ', f.glyph[1][3], "empty cell is blank");
        c.compose(f, Compositor.UI, Compositor.UI);
        equal('u', f.glyph[0][1], "UI composited on top afterwards");
        equal('s', f.glyph[0][0], "continuing composition keeps earlier result");
        c.layer(Compositor.FOG).tint(0, 0, 0xFFFFFF, 1.0);
        c.compose(f, Compositor.SKY, Compositor.PARTICLES);
        equal(0x300000, f.bg[0][0], "tint is applied in layer order (fog is below architecture)");
    }

    private static void rendererClipping() {
        int w = 20;
        int h = 6;
        Engine e = Engine.headless(1, 60, 20);
        e.renderFrame();
        // A renderer smaller than the frame must clip, never address beyond its own size.
        TerminalRenderer r = new TerminalRenderer(w, h, ColorMode.TRUECOLOR, true, 0);
        StringBuilder out = new StringBuilder();
        r.render(e.frame(), out);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\u001b\\[(\\d+);(\\d+)H").matcher(out);
        int moves = 0;
        while (m.find()) {
            int row = Integer.parseInt(m.group(1));
            int col = Integer.parseInt(m.group(2));
            check(row >= 1 && row <= h && col >= 1 && col <= w, "cursor move inside viewport: " + row + ";" + col);
            moves++;
        }
        check(moves >= h, "each row was addressed");
        equal(w * h, r.lastChangedCells(), "first frame paints every cell once");
        check(out.indexOf("\n") < 0, "no newline is ever sent (newlines would scroll the screen)");
        check(out.indexOf("\u001b[2J") < 0, "no full-screen clear in a frame");
    }

    private static void rendererDiff() {
        FrameBuffer f = new FrameBuffer(30, 10);
        TerminalRenderer r = new TerminalRenderer(30, 10, ColorMode.TRUECOLOR, true, 0);
        StringBuilder out = new StringBuilder();
        r.render(f, out);
        equal(300, r.lastChangedCells(), "first frame is a full paint");
        out.setLength(0);
        r.render(f, out);
        equal(0, r.lastChangedCells(), "identical frame changes nothing");
        equal(0, out.length(), "identical frame sends nothing");
        f.set(7, 3, 'X', 0xFF0000, 0x000000);
        r.render(f, out);
        equal(1, r.lastChangedCells(), "one changed cell");
        check(out.toString().startsWith("\u001b[4;8H"), "cursor jumps straight to the changed cell");
        check(out.toString().endsWith("X"), "the changed character is sent");
        r.invalidate();
        out.setLength(0);
        r.render(f, out);
        equal(300, r.lastChangedCells(), "invalidate forces a full repaint");
    }

    private static void asciiFallback() {
        Engine e = Engine.headless(829104, 100, 30);
        e.command("inspect");
        for (int i = 0; i < 400; i++) {
            e.simulation().step();
        }
        e.renderFrame();
        for (ColorMode mode : ColorMode.values()) {
            TerminalRenderer r = new TerminalRenderer(100, 30, mode, false, 0);
            StringBuilder out = new StringBuilder();
            r.render(e.frame(), out);
            for (int i = 0; i < out.length(); i++) {
                check(out.charAt(i) < 128, "non-ASCII character U+" + Integer.toHexString(out.charAt(i))
                    + " in ASCII mode");
            }
            if (mode == ColorMode.NONE) {
                check(out.indexOf("\u001b[38") < 0 && out.indexOf("\u001b[48") < 0, "no colour codes in mono mode");
            }
        }
    }

    // ------------------------------------------------ scene tree, recursion

    private static void sceneTreeTraversal() {
        SceneNode root = new SceneNode("root", "world");
        root.x = 10;
        root.y = 20;
        SceneNode a = root.add(new SceneNode("a", "island", 1, 2, null));
        SceneNode a1 = a.add(new SceneNode("a1", "column", 3, 4, null));
        a.add(new SceneNode("a2", "column", 5, 6, null));
        root.add(new SceneNode("b", "island", 100, 0, null));

        List<String> order = new ArrayList<>();
        List<Integer> depths = new ArrayList<>();
        root.traverse((node, wx, wy, depth) -> {
            order.add(node.name);
            depths.add(depth);
        });
        equal("[root, a, a1, a2, b]", order.toString(), "pre-order");
        equal("[0, 1, 2, 2, 1]", depths.toString(), "depths");
        equal(14, a1.worldX, "world x = 10 + 1 + 3");
        equal(26, a1.worldY, "world y = 20 + 2 + 4");
        equal(5, root.count(), "node count");
        equal(2, root.height(), "tree height");
        equal(2, a1.depth(), "node depth");
        check(a1.parent == a && a.parent == root, "parent links");
        check(root.findKind("column") == a1, "depth-first search finds the first column");
        check(root.findKind("dragon") == null, "search for a missing kind returns null");

        a.y += 3; // move the parent: the whole subtree follows
        root.traverse((node, wx, wy, depth) -> { });
        equal(29, a1.worldY, "child moved with its parent");
    }

    private static void generatedSceneTree() {
        ForgottenSky w = new ForgottenSky(829104, 120, 38);
        check(w.islands.size() >= 2, "at least the temple and portal islands exist");
        check(w.heroIsland.findKind("temple") != null, "hero island carries a temple");
        check(w.heroIsland.findKind("column") != null, "temple has columns");
        check(w.portal.node != null && w.portal.node.kind.equals("portal"), "portal node found in the tree");
        Set<SceneNode> seen = new HashSet<>();
        w.sceneRoot.traverse((node, wx, wy, depth) -> {
            check(seen.add(node), "node visited once: " + node.name);
            check(node == w.sceneRoot || node.parent != null, "every non-root node has a parent");
        });
        equal(w.sceneRoot.count(), seen.size(), "count() matches traversal");
        for (int i = 0; i < w.islands.size(); i++) {
            int[] a = w.islands.get(i).bounds();
            check(a[0] >= 0 && a[2] < w.width && a[1] >= 0 && a[3] < w.horizon, "island inside the sky");
            for (int j = i + 1; j < w.islands.size(); j++) {
                int[] b = w.islands.get(j).bounds();
                boolean overlap = a[0] <= b[2] && a[2] >= b[0] && a[1] <= b[3] && a[3] >= b[1];
                check(!overlap, "islands " + i + " and " + j + " do not overlap");
            }
        }
    }

    private static void midpointDisplacement() {
        MidpointDisplacement md = new MidpointDisplacement();
        double[] a = md.generate(64, 1.0, 2.0, 1.0, 0.5, new Rng(11));
        double[] b = new MidpointDisplacement().generate(64, 1.0, 2.0, 1.0, 0.5, new Rng(11));
        equal(65, a.length, "segments + 1 samples");
        near(1.0, a[0], 0, "left end kept");
        near(2.0, a[64], 0, "right end kept");
        for (int i = 0; i < a.length; i++) {
            near(a[i], b[i], 0, "deterministic sample " + i);
        }
        equal(6, md.maxDepth(), "recursion depth = log2(64)");
        equal(127, md.calls(), "calls = 2n - 1");
        // Depth 0 is the straight line between the ends; full depth is the finished curve.
        near(1.5, MidpointDisplacement.approximate(a, 0, 32), 1e-9, "depth 0 midpoint");
        near(a[32], MidpointDisplacement.approximate(a, 1, 32), 1e-9, "depth 1 passes through the first midpoint");
        for (int i = 0; i <= 64; i++) {
            near(a[i], MidpointDisplacement.approximate(a, 6, i), 1e-9, "full depth equals the result");
        }
        // The first midpoint may move by at most the displacement.
        check(Math.abs(a[32] - 1.5) <= 1.0, "first displacement within range");
        boolean threw = false;
        try {
            md.generate(100, 0, 0, 1, 0.5, new Rng(1));
        } catch (IllegalArgumentException e) {
            threw = true;
        }
        check(threw, "non power-of-two segment count rejected");
    }

    private static void compositionRules() {
        int[][] sizes = {{80, 22}, {100, 28}, {120, 28}, {120, 38}, {160, 45}, {200, 58}};
        for (int[] size : sizes) {
            for (long seed = 1; seed <= 40; seed++) {
                ForgottenSky w = new ForgottenSky(seed, size[0], size[1]);
                String where = "seed " + seed + " at " + size[0] + "x" + size[1] + ": ";
                check(w.islands.size() >= 2, where + "temple and portal islands exist");
                double mr = w.moon.radius;
                int[] moonBox = {(int) (w.moon.centerX - mr * ForgottenSky.ASPECT), (int) (w.moon.centerY - mr),
                    (int) (w.moon.centerX + mr * ForgottenSky.ASPECT), (int) (w.moon.centerY + mr)};
                check(moonBox[0] >= 0 && moonBox[2] < w.width && moonBox[1] >= 0, where + "moon fully in the sky");
                for (int i = 0; i < w.islands.size(); i++) {
                    int[] a = w.islands.get(i).bounds();
                    check(a[0] >= 0 && a[2] < w.width && a[1] >= 0 && a[3] < w.horizon,
                        where + "island " + w.islands.get(i).name + " inside the sky");
                    check(!(a[0] <= moonBox[2] && a[2] >= moonBox[0] && a[1] <= moonBox[3] && a[3] >= moonBox[1]),
                        where + "island " + w.islands.get(i).name + " does not cover the moon");
                    for (int j = i + 1; j < w.islands.size(); j++) {
                        int[] b = w.islands.get(j).bounds();
                        check(!(a[0] <= b[2] && a[2] >= b[0] && a[1] <= b[3] && a[3] >= b[1]),
                            where + "islands do not overlap");
                    }
                }
                for (lucid.entities.MountainRange r : w.ranges) {
                    for (int x = 0; x < w.width; x++) {
                        check(r.heightAt(x) > 0 && r.heightAt(x) < w.horizon, where + "mountain height sane");
                    }
                }
            }
        }
    }

    // ------------------------------------------------- boids, spatial hash

    private static void spatialHashNeighbours() {
        int n = 200;
        double radius = 9;
        Rng rng = new Rng(77);
        double[] xs = new double[n];
        double[] ys = new double[n];
        SpatialHash hash = new SpatialHash(radius, n);
        for (int i = 0; i < n; i++) {
            xs[i] = rng.range(-40, 160);
            ys[i] = rng.range(-20, 80);
            hash.insert(i, xs[i], ys[i]);
        }
        equal(n, hash.itemCount(), "items inserted");
        int[] out = new int[n];
        long candidates = 0;
        for (int i = 0; i < n; i++) {
            int found = hash.query(xs[i], ys[i], radius, out);
            candidates += found;
            Set<Integer> got = new HashSet<>();
            for (int k = 0; k < found; k++) {
                check(got.add(out[k]), "no duplicate candidates");
            }
            for (int j = 0; j < n; j++) {
                double d = Vec2.distance(xs[i], ys[i], xs[j], ys[j]);
                if (d <= radius) {
                    check(got.contains(j), "true neighbour " + j + " of " + i + " was missed");
                }
            }
        }
        check(candidates < (long) n * n / 3, "hash examined far fewer pairs than brute force: " + candidates);
        equal(n, hash.queries(), "query counter");
        hash.clear();
        equal(0, hash.query(0, 0, radius, out), "cleared hash returns nothing");
    }

    private static void boidsVectors() {
        Boids.Params p = new Boids.Params();
        Bird self = new Bird(0);
        Bird other = new Bird(1);
        Bird[] birds = {self, other};
        int[] neighbours = {1};
        Vec2 out = new Vec2();

        self.position.set(10, 10);
        self.velocity.set(0, 0);
        other.position.set(12, 10); // close, to the right
        other.velocity.set(0, 5);   // flying "down"

        Boids.separation(self, birds, neighbours, 1, p.separationRadius, p, out);
        check(out.x < 0 && Math.abs(out.y) < 1e-9, "separation pushes away from the neighbour (left): " + out);

        Boids.alignment(self, birds, neighbours, 1, p, out);
        check(out.y > 0 && Math.abs(out.x) < 1e-9, "alignment steers toward the neighbour's heading: " + out);

        Boids.cohesion(self, birds, neighbours, 1, p, out);
        check(out.x > 0 && Math.abs(out.y) < 1e-9, "cohesion steers toward the neighbour's position: " + out);
        check(out.length() <= p.maxForce + 1e-9, "steering force is limited");

        other.position.set(10 + p.separationRadius + 1, 10); // near, but outside the separation radius
        Boids.separation(self, birds, neighbours, 1, p.separationRadius, p, out);
        near(0, out.length(), 1e-12, "no separation beyond the separation radius");

        Boids.alignment(self, birds, neighbours, 0, p, out);
        near(0, out.length(), 0, "no neighbours, no alignment");
        Boids.cohesion(self, birds, neighbours, 0, p, out);
        near(0, out.length(), 0, "no neighbours, no cohesion");

        Vec2 v = new Vec2(3, 4);
        near(5, v.length(), 1e-12, "vector length");
        near(1, v.normalize().length(), 1e-12, "normalise");
        near(2, new Vec2(30, 40).limit(2).length(), 1e-12, "limit");
        near(0, new Vec2().normalize().length(), 0, "normalising zero is safe");
    }

    private static void flockStability() {
        ForgottenSky w = new ForgottenSky(5, 120, 38);
        for (int i = 0; i < 1800; i++) {
            w.update(Simulation.DT);
        }
        double maxY = w.horizon * ForgottenSky.ASPECT;
        long links = 0;
        for (Bird b : w.flock.birds) {
            check(!Double.isNaN(b.position.x) && !Double.isNaN(b.position.y), "position is a number");
            check(b.position.x > -15 && b.position.x < w.width + 15, "bird within horizontal range: " + b.position);
            check(b.position.y > -10 && b.position.y < maxY + 4, "bird within vertical range: " + b.position);
            double speed = b.velocity.length();
            check(speed >= w.flock.params.minSpeed - 1e-6 && speed <= w.flock.params.maxSpeed + 1e-6,
                "speed within limits: " + speed);
            links += b.neighbourCount;
        }
        check(links > 0, "birds have found neighbours (they flock)");
        equal(w.flock.size(), w.flock.lastQueries, "one hash query per bird per step");
    }

    // ------------------------------------------------ presentation controls

    private static void pauseAndStep() {
        Engine e = Engine.headless(1, 80, 24);
        Simulation sim = e.simulation();
        e.command("pause");
        check(sim.isPaused(), "paused");
        long before = sim.world().steps();
        long hash = sim.world().stateHash();
        equal(0, sim.advance(5.0), "a paused simulation ignores elapsed time");
        equal(before, sim.world().steps(), "no steps while paused");
        equal(hash, sim.world().stateHash(), "state frozen while paused");
        e.command("step");
        equal(before + 1, sim.world().steps(), "step advances exactly one frame");
        e.command("");
        equal(before + 2, sim.world().steps(), "Enter alone steps while paused");
        e.command("step 10");
        equal(before + 12, sim.world().steps(), "step n");
        check(sim.isPaused(), "still paused after stepping");
        e.command("resume");
        check(!sim.isPaused(), "resumed");
        check(sim.advance(Simulation.DT * 2.5) == 2, "running again");
        e.command("");
        check(!sim.isPaused(), "Enter alone does nothing while running");
    }

    private static void fixedTimestep() {
        Engine e = Engine.headless(1, 80, 24);
        Simulation sim = e.simulation();
        equal(0, sim.advance(Simulation.DT * 0.6), "less than one step of time: no step");
        equal(1, sim.advance(Simulation.DT * 0.6), "accumulated time buys one step");
        near(Simulation.DT, sim.world().time(), 1e-12, "world time advances in whole steps");
        e.command("speed 0.25");
        near(0.25, sim.speed(), 0, "speed set");
        int steps = 0;
        for (int i = 0; i < 40; i++) {
            steps += sim.advance(Simulation.DT);
        }
        check(steps == 10 || steps == 9, "quarter speed runs a quarter of the steps: " + steps);
        e.command("speed 1");
        equal(Simulation.MAX_STEPS_PER_FRAME, sim.advance(10.0), "catch-up is capped after a stall");
        equal(0, sim.advance(Simulation.DT * 0.5), "backlog was dropped, not replayed");
    }

    private static void invalidCommands() {
        Engine e = Engine.headless(1, 80, 24);
        String[] bad = {
            "fly", "inspect dragons", "speed", "speed fast", "speed -3", "speed 1000", "seed abc", "step x",
            "step 0", "step 99999", "weather", "weather lava", "event", "event earthquake", "   ", "\t",
            "inspect  boids  extra words", "SEED", "!!!", "next", "speed NaN"
        };
        for (String line : bad) {
            String reply = e.command(line);
            check(reply != null, "a reply is always produced for '" + line + "'");
        }
        check(e.command("fly").contains("unknown command"), "unknown command is named");
        check(e.command("speed fast").contains("not a number"), "bad number is explained");
        check(e.command("inspect dragons").contains("unknown concept"), "unknown concept is explained");
        near(1.0, e.simulation().speed(), 0, "invalid speeds changed nothing");
        check(e.isRunning(), "engine still running after bad input");
        e.simulation().step();
        e.renderFrame();
        check(e.command("PAUSE").startsWith("paused"), "commands are case-insensitive");
    }

    private static void invalidOptions() {
        String[][] bad = {
            {"--seed"}, {"--seed", "x"}, {"--size", "80"}, {"--size", "10x10"}, {"--fps", "500"},
            {"--color", "sepia"}, {"--wibble"}, {"--frames", "-1"}, {"--duration", "soon"}
        };
        for (String[] args : bad) {
            boolean threw = false;
            try {
                Config.parse(args);
            } catch (IllegalArgumentException ex) {
                threw = ex.getMessage() != null && !ex.getMessage().isEmpty();
            }
            check(threw, "rejected with a message: " + String.join(" ", args));
        }
        Config c = Config.parse(new String[] {"--seed", "5", "--size", "100x32", "--ascii", "--color", "256",
            "--skip-intro"});
        equal(5, c.seed, "seed parsed");
        equal(100, c.cols, "cols parsed");
        equal(32, c.rows, "rows parsed");
        check(c.ascii && c.skipIntro && c.colorMode == ColorMode.ANSI256, "flags parsed");
        equal(Config.DEMO_SEED, Config.parse(new String[0]).seed, "default seed is the demo seed");
    }

    private static void seedCommands() {
        Engine e = Engine.headless(829104, 100, 30);
        long demoHash = ((ForgottenSky) e.simulation().world()).generationHash();
        e.command("seed 12345");
        equal(12345, e.simulation().world().seed(), "seed command");
        check(((ForgottenSky) e.simulation().world()).generationHash() != demoHash, "a different world was built");
        e.command("regenerate");
        long regenerated = e.simulation().world().seed();
        check(regenerated != 12345, "regenerate picks a new seed");
        e.command("inspect boids");
        e.command("demo");
        equal(Config.DEMO_SEED, e.simulation().world().seed(), "demo seed restored");
        equal(demoHash, ((ForgottenSky) e.simulation().world()).generationHash(), "demo world identical to the original");
        check(e.inspector().isActive(Concept.BOIDS), "inspector selection survives regeneration");
        e.simulation().step();
        e.renderFrame();
        equal(0, e.simulation().world().steps() - 1, "new world starts from step zero");
    }

    // ------------------------------------------------------------ inspector

    private static int uiCells(Engine e) {
        e.renderFrame();
        Compositor c = compositorOf(e);
        Layer ui = c.layer(Compositor.UI);
        int n = 0;
        for (int y = 0; y < ui.height; y++) {
            for (int x = 0; x < ui.width; x++) {
                if (ui.glyph[y][x] != 0 || ui.bg[y][x] != Layer.NONE) {
                    n++;
                }
            }
        }
        return n;
    }

    /** The compositor is private to the engine; tests reach it reflectively rather than widening the API. */
    private static Compositor compositorOf(Engine e) {
        try {
            java.lang.reflect.Field f = Engine.class.getDeclaredField("compositor");
            f.setAccessible(true);
            return (Compositor) f.get(e);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static void immersiveIsClean() {
        Engine e = Engine.headless(829104, 120, 38);
        for (int i = 0; i < 60; i++) {
            e.simulation().step();
        }
        equal(0, uiCells(e), "immersive mode leaves the UI layer empty");
        e.command("inspect");
        check(uiCells(e) > 0, "inspector draws on the UI layer");
        check(e.inspector().labelsDrawn() >= 6, "most concept labels found room: " + e.inspector().labelsDrawn());
        e.command("inspect off");
        equal(0, uiCells(e), "annotations disappear completely");
    }

    private static void inspectorConcepts() {
        Engine e = Engine.headless(829104, 120, 38);
        for (int i = 0; i < 90; i++) {
            e.simulation().step();
        }
        ForgottenSky w = (ForgottenSky) e.simulation().world();
        check(e.command("inspect bfs").contains("The Silent Forest"), "a concept from another dream says where it lives");
        for (Concept c : e.inspector().available()) {
            e.command("inspect off");
            String reply = e.command("inspect " + c.command);
            check(reply.startsWith("inspector:"), "inspect " + c.command + " accepted: " + reply);
            check(e.inspector().focus() == c, c + " is focused");
            int cells = uiCells(e);
            check(cells > 40, c + " draws a panel and overlay (" + cells + " cells)");
            String text = frameText(e);
            check(text.contains(c.label), c + " label '" + c.label + "' is on screen");
            check(text.contains("INSPECTOR"), c + " panel is on screen");
            e.command("inspect " + c.command);
            check(!e.inspector().isActive(c), c + " toggles off independently");
        }
        // The panels show live values, not constants.
        e.command("inspect particles");
        check(frameText(e).contains("Active nodes    " + w.particles.list.size()), "linked list size is live");
        e.command("inspect off");
        e.command("inspect boids");
        check(frameText(e).contains("Bird #" + w.flock.selectedBird().id), "followed bird is live");
        e.command("next");
        equal(1, w.flock.selectedIndex(), "'next' follows another bird");
        e.command("inspect off");
        e.command("inspect events");
        check(frameText(e).contains("Pending events   " + w.events.size()), "event count is live");
        e.command("stats");
        check(frameText(e).contains("TELEMETRY"), "telemetry panel");
        e.command("help");
        check(frameText(e).contains("LUCID - commands"), "help panel");
    }

    private static String frameText(Engine e) {
        e.renderFrame();
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < e.frame().height; y++) {
            sb.append(e.frame().rowText(y, true)).append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ lifecycle

    private static void terminalRestore() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Terminal term = new Terminal(bytes, 80, 24);
        equal(22, term.viewportRows(), "two rows are reserved for prompt and status");
        term.enter();
        check(term.isEntered(), "entered");
        String entered = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        check(entered.contains("\u001b[?1049h"), "alternate screen entered");
        check(entered.contains("\u001b[23;24r"), "scroll region limited to the bottom two rows");
        bytes.reset();
        term.leave();
        String left = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        check(left.contains("\u001b[0m"), "colours reset");
        check(left.contains("\u001b[?25h"), "cursor shown again");
        check(left.contains("\u001b[r"), "scroll region reset");
        check(left.endsWith("\u001b[?1049l"), "main screen restored last");
        bytes.reset();
        term.leave();
        equal(0, bytes.size(), "leaving twice sends nothing more");

        bytes.reset();
        int n = term.write("a·█");
        equal(6, n, "UTF-8 encoding: 1 + 2 + 3 bytes");
        equal("a·█", new String(bytes.toByteArray(), StandardCharsets.UTF_8), "round trip");

        Engine e = Engine.headless(1, 80, 22);
        check(e.isRunning(), "running");
        equal("goodbye", e.command("exit"), "exit acknowledged");
        check(!e.isRunning(), "exit stops the loop");
    }

    private static void headlessRun() {
        Engine e = Engine.headless(829104, 120, 28);
        String report = e.runHeadless(90, true);
        check(report.contains("state hash"), "report includes the state hash");
        check(report.contains("steps          90"), "report includes the step count");
        equal(90, e.simulation().world().steps(), "steps simulated");
        check(report.split("\n").length > 28, "snapshot rows printed");
        Engine again = Engine.headless(829104, 120, 28);
        again.runHeadless(90, false);
        equal(e.simulation().world().stateHash(), again.simulation().world().stateHash(), "headless runs repeat exactly");
    }

    private static void soak() {
        Engine e = Engine.headless(31337, 140, 40);
        ForgottenSky w = (ForgottenSky) e.simulation().world();
        e.command("inspect");
        int maxParticles = 0;
        for (int i = 0; i < 30 * 240; i++) { // four simulated minutes
            e.simulation().step();
            maxParticles = Math.max(maxParticles, w.particleCount());
            if (i % 30 == 0) {
                e.renderFrame();
            }
            if (i % 900 == 0) {
                e.command("event meteor");
                e.command("event portal");
            }
        }
        check(maxParticles <= ParticleSystem.MAX_PARTICLES, "particles never exceeded the cap: " + maxParticles);
        check(w.particleCount() > 10, "the world is still alive: " + w.particleCount() + " particles");
        equal(w.particles.list.insertions() - w.particles.list.removals(), w.particles.list.size(),
            "insertions - removals = live nodes");
        check(w.events.size() >= 5 && w.events.size() < 20, "event queue stays small: " + w.events.size());
        check(w.events.executed() > 15, "events kept happening: " + w.events.executed());
        check(w.particles.list.freeNodes() + w.particles.list.size() < 2 * ParticleSystem.MAX_PARTICLES,
            "node pool is bounded");
    }
}
