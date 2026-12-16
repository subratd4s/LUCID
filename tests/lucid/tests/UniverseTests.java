package lucid.tests;

import java.util.List;

import static lucid.tests.TestHarness.check;
import static lucid.tests.TestHarness.equal;

import lucid.engine.Config;
import lucid.engine.CheatSheet;
import lucid.engine.Engine;
import lucid.engine.Presentation;
import lucid.engine.Transition;
import lucid.inspector.Concept;
import lucid.rendering.ColorMode;
import lucid.rendering.FrameBuffer;
import lucid.structures.IntQueue;
import lucid.structures.IntStack;
import lucid.universe.DreamGraph;
import lucid.universe.Universe;
import lucid.world.DreamWorld;
import lucid.world.Gate;
import lucid.world.Quality;
import lucid.world.Worlds;

/**
 * Tests for everything that spans the dreams: the queue and stack, the dream
 * graph, travel and history, world-state preservation, transitions, the
 * algorithm laboratory, presentation mode and the quality presets.
 */
public final class UniverseTests {
    private UniverseTests() {
    }

    public static void main(String[] args) {
        TestHarness t = new TestHarness();
        register(t);
        System.exit(t.finish());
    }

    public static void register(TestHarness t) {
        t.section("Queue and stack");
        t.test("queue is first-in first-out across wraparound and growth", UniverseTests::queueOrder);
        t.test("stack is last-in first-out", UniverseTests::stackOrder);

        t.section("Dream graph");
        t.test("adjacency lists are built symmetric", UniverseTests::graphConstruction);
        t.test("BFS finds the fewest-portal route", UniverseTests::graphShortestPath);
        t.test("BFS agrees with brute force on a larger graph", UniverseTests::graphBfsBruteForce);
        t.test("DFS visits every reachable vertex once", UniverseTests::graphDepthFirst);
        t.test("a sealed edge blocks travel until it is unlocked", UniverseTests::graphLockedEdge);

        t.section("Travel and history");
        t.test("entering pushes and going back pops", UniverseTests::historyStack);
        t.test("a dream left behind is paused and restored exactly", UniverseTests::stateRestoration);
        t.test("world command follows the BFS route", UniverseTests::worldCommand);
        t.test("a rift event in the void unlocks the sealed edge", UniverseTests::riftUnlock);
        t.test("rebuilding the universe clears history and is reproducible", UniverseTests::rebuild);

        t.section("Transitions");
        t.test("a transition runs to completion and reveals the next dream", UniverseTests::transitionCompletes);
        t.test("a transition can be skipped or switched off", UniverseTests::transitionSkip);
        t.test("transition frames are deterministic", UniverseTests::transitionDeterministic);

        t.section("Inspector across dreams");
        t.test("each dream offers only its own concepts", UniverseTests::conceptsPerWorld);
        t.test("overview stays readable in every dream", UniverseTests::overviewCounts);
        t.test("laboratories step, finish and leave the dream untouched", UniverseTests::laboratories);
        t.test("lab pause, run, reset and speed", UniverseTests::labControls);

        t.section("Presentation and presets");
        t.test("presentation walks every stop without an error", UniverseTests::presentationWalk);
        t.test("in a presentation, Enter moves on once a lab has finished", UniverseTests::presentationEnterAfterLab);
        t.test("inspector labels carry their explanation numbers", UniverseTests::labelsAreNumbered);
        t.test("explain commands open, toggle and refuse correctly", UniverseTests::explainCommands);
        t.test("every concept of every dream explains its element live", UniverseTests::everyConceptExplains);
        t.test("an explanation follows 'next' to the new element", UniverseTests::explanationFollowsNext);
        t.test("show commands pages through the DSA cheat sheet", UniverseTests::cheatSheetPages);
        t.test("cheat sheet pages fit the panel and line up", UniverseTests::cheatSheetFits);
        t.test("quality presets change the workload, not the dream", UniverseTests::qualityPresets);
        t.test("new commands reject bad input with a message", UniverseTests::invalidCommands);

        t.section("Extended runs");
        t.test("each dream stays bounded and finite for 6000 steps", UniverseTests::extendedRuns);
        t.test("each dream is deterministic through the engine", UniverseTests::engineDeterminism);
    }

    // ------------------------------------------------------- queue and stack

    private static void queueOrder() {
        IntQueue q = new IntQueue(4);
        int next = 0;
        int expected = 0;
        // Interleave so the head wraps around the array several times while it grows.
        for (int round = 0; round < 50; round++) {
            for (int i = 0; i < 5; i++) {
                q.enqueue(next++);
            }
            for (int i = 0; i < 3; i++) {
                equal(expected++, q.dequeue(), "dequeue order");
            }
        }
        equal(100, q.size(), "size");
        equal(expected, q.peek(), "peek is the oldest");
        equal(expected + 7, q.get(7), "indexed access counts from the front");
        while (!q.isEmpty()) {
            equal(expected++, q.dequeue(), "drain order");
        }
        equal(250, q.enqueued(), "enqueue counter");
        boolean threw = false;
        try {
            q.dequeue();
        } catch (IllegalStateException e) {
            threw = true;
        }
        check(threw, "dequeue on an empty queue is refused");
    }

    private static void stackOrder() {
        IntStack s = new IntStack(2);
        for (int i = 0; i < 40; i++) {
            s.push(i);
        }
        equal(39, s.peek(), "peek is the newest");
        equal(0, s.get(0), "bottom");
        for (int i = 39; i >= 20; i--) {
            equal(i, s.pop(), "pop order");
        }
        equal(20, s.size(), "size");
        equal(40, s.deepest(), "deepest");
        s.clear();
        check(s.isEmpty(), "clear");
        boolean threw = false;
        try {
            s.pop();
        } catch (IllegalStateException e) {
            threw = true;
        }
        check(threw, "pop on an empty stack is refused");
    }

    // ------------------------------------------------------------------ graph

    private static void graphConstruction() {
        Universe u = new Universe(829104, 100, 30, Quality.LOW, Worlds.SKY);
        DreamGraph g = u.graph;
        equal(3, g.vertexCount(), "three dreams");
        equal(3, g.edgeCount(), "three connections (one sealed)");
        for (int a = 0; a < g.vertexCount(); a++) {
            for (DreamGraph.Edge e = g.edges(a); e != null; e = e.next) {
                DreamGraph.Edge back = g.edge(e.to, a);
                check(back != null, "edge " + a + "-" + e.to + " is stored at both ends");
                check(back.locked == e.locked, "both ends agree on the lock");
            }
            equal(2, g.degree(a), "degree of " + g.id(a));
        }
        int sky = g.indexOf(Worlds.SKY);
        int forest = g.indexOf(Worlds.FOREST);
        int cosmos = g.indexOf(Worlds.VOID);
        check(g.traversable(sky, forest) && g.traversable(forest, cosmos), "the chain is open");
        check(g.connected(sky, cosmos) && !g.traversable(sky, cosmos), "sky-void exists but is sealed");
        equal(-1, g.indexOf("nowhere"), "unknown id");
    }

    private static void graphShortestPath() {
        Universe u = new Universe(1, 100, 30, Quality.LOW, Worlds.SKY);
        DreamGraph g = u.graph;
        int sky = g.indexOf(Worlds.SKY);
        int forest = g.indexOf(Worlds.FOREST);
        int cosmos = g.indexOf(Worlds.VOID);
        int[] path = g.shortestPath(sky, cosmos);
        equal(3, path.length, "sky to void takes two portals while the rift is sealed");
        equal(forest, path[1], "through the forest");
        equal(1, g.shortestPath(sky, sky).length, "a dream is zero portals from itself");
        check(g.unlock(sky, cosmos), "unlock");
        equal(2, g.shortestPath(sky, cosmos).length, "one portal once the rift is open");

        DreamGraph lonely = new DreamGraph();
        int a = lonely.addVertex("a");
        int b = lonely.addVertex("b");
        check(lonely.shortestPath(a, b) == null, "no route between unconnected vertices");
    }

    private static void graphBfsBruteForce() {
        // A fixed 9-vertex graph with a cycle, a branch and a sealed shortcut.
        DreamGraph g = new DreamGraph();
        for (int i = 0; i < 9; i++) {
            g.addVertex("v" + i);
        }
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {5, 0}, {2, 6}, {6, 7}, {7, 8}, {3, 8}};
        for (int[] e : edges) {
            g.addEdge(e[0], e[1], false);
        }
        g.addEdge(0, 8, true); // sealed: must be ignored
        int n = g.vertexCount();
        int inf = 1000;
        int[][] dist = new int[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                dist[i][j] = i == j ? 0 : inf;
            }
        }
        for (int[] e : edges) {
            dist[e[0]][e[1]] = 1;
            dist[e[1]][e[0]] = 1;
        }
        for (int k = 0; k < n; k++) {
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    dist[i][j] = Math.min(dist[i][j], dist[i][k] + dist[k][j]);
                }
            }
        }
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int[] path = g.shortestPath(i, j);
                equal(dist[i][j], path.length - 1, "distance " + i + "->" + j);
                for (int k = 1; k < path.length; k++) {
                    check(g.traversable(path[k - 1], path[k]), "route uses only open edges");
                }
            }
        }
    }

    private static void graphDepthFirst() {
        DreamGraph g = new DreamGraph();
        for (int i = 0; i < 7; i++) {
            g.addVertex("v" + i);
        }
        g.addEdge(0, 1, false);
        g.addEdge(0, 2, false);
        g.addEdge(1, 3, false);
        g.addEdge(1, 4, false);
        g.addEdge(2, 5, false);
        // vertex 6 is unreachable
        int[] order = g.depthFirstOrder(0);
        equal(6, order.length, "reachable vertices");
        int[] expected = {0, 1, 3, 4, 2, 5};
        for (int i = 0; i < expected.length; i++) {
            equal(expected[i], order[i], "DFS goes deep before wide, position " + i);
        }
    }

    private static void graphLockedEdge() {
        Universe u = new Universe(7, 100, 30, Quality.LOW, Worlds.SKY);
        String refusal = u.enter(Worlds.VOID);
        check(refusal != null && refusal.contains("sealed"), "sealed way is refused: " + refusal);
        equal(0, u.history.size(), "a refused journey pushes nothing");
        Gate rift = u.gateTo(Worlds.VOID);
        check(rift != null && rift.locked, "the sky's rift gate is locked");
        check(u.unlockRift(), "unlock");
        check(!u.gateTo(Worlds.VOID).locked, "the gate object follows the graph");
        check(u.enter(Worlds.VOID) == null, "now the way is open");
        equal(Worlds.VOID, u.currentId(), "arrived");
    }

    // ------------------------------------------------------------- travelling

    private static void historyStack() {
        Universe u = new Universe(829104, 100, 30, Quality.LOW, Worlds.SKY);
        check(u.back() != null, "going back from the first dream is refused");
        check(u.enter(Worlds.FOREST) == null, "sky -> forest");
        check(u.enter(Worlds.VOID) == null, "forest -> void");
        equal(2, u.history.size(), "two dreams left behind");
        equal(u.graph.indexOf(Worlds.FOREST), u.history.peek(), "the forest is on top");
        equal(u.graph.indexOf(Worlds.SKY), u.history.get(0), "the sky is at the bottom");
        check(u.discovered(u.graph.indexOf(Worlds.VOID)), "void discovered");
        check(u.back() == null, "pop");
        equal(Worlds.FOREST, u.currentId(), "back in the forest");
        check(u.back() == null, "pop");
        equal(Worlds.SKY, u.currentId(), "back in the sky");
        check(u.history.isEmpty(), "stack empty again");
        check(u.enter(Worlds.SKY) != null, "entering the current dream is refused");
        check(u.enter("nowhere") != null, "unknown dream is refused");
    }

    private static void stateRestoration() {
        Engine e = Engine.headless(829104, 120, 30);
        for (int i = 0; i < 200; i++) {
            e.simulation().step();
        }
        DreamWorld sky = e.simulation().world();
        long skyHash = sky.stateHash();
        long skySteps = sky.steps();
        e.command("portal enter forest");
        equal(Worlds.FOREST, e.simulation().world().id(), "in the forest");
        for (int i = 0; i < 300; i++) {
            e.simulation().step();
        }
        equal(skySteps, sky.steps(), "the sky did not advance while away");
        equal(skyHash, sky.stateHash(), "the sky's state is untouched while away");
        DreamWorld forest = e.simulation().world();
        e.command("portal enter void");
        // From here the forest is on the stack: record it, run the void, and compare.
        long forestHash = forest.stateHash();
        long forestSteps = forest.steps();
        for (int i = 0; i < 50; i++) {
            e.simulation().step();
        }
        equal(forestHash, forest.stateHash(), "a dream on the stack does not change");
        e.command("dream back");
        check(e.simulation().world() == forest, "the very same forest object is restored");
        equal(forestSteps, forest.steps(), "at the step it was left on");
        e.command("dream back");
        check(e.simulation().world() == sky, "the very same sky object is restored");
        equal(skySteps, sky.steps(), "at the step it was left on");
        e.simulation().step();
        equal(skySteps + 1, sky.steps(), "and it runs again");
    }

    private static void worldCommand() {
        Engine e = Engine.headless(3, 100, 30);
        String route = e.command("dream route void");
        check(route.contains("sky -> forest -> void"), "route reply: " + route);
        String reply = e.command("world void");
        check(reply.contains("The Cosmic Void"), reply);
        equal(Worlds.VOID, e.simulation().world().id(), "arrived in the void");
        equal(2, e.universe().history.size(), "both dreams passed through were pushed");
        check(e.command("world void").contains("already"), "travelling to the current dream is a no-op");
        check(e.command("portal list").contains("forest"), "portal list names the way back");
        e.command("back");
        equal(Worlds.FOREST, e.simulation().world().id(), "back pops one dream");
        // With no name, "portal enter" takes the portal that does not lead back.
        e.command("portal enter");
        equal(Worlds.VOID, e.simulation().world().id(), "default portal leads onward");
        check(e.command("dream explore").contains("void"), "DFS order is reported");
    }

    private static void riftUnlock() {
        Engine e = Engine.headless(829104, 120, 30, "void");
        Universe u = e.universe();
        int sky = u.graph.indexOf(Worlds.SKY);
        int cosmos = u.graph.indexOf(Worlds.VOID);
        check(!u.graph.traversable(sky, cosmos), "sealed at first");
        check(e.command("portal enter sky").contains("sealed"), "cannot enter a sealed portal");
        // Find the void's rift/portal event and run it through the priority queue.
        String name = null;
        for (String n : e.simulation().world().eventNames()) {
            if (n.contains("rift") || n.contains("portal")) {
                name = n;
            }
        }
        check(name != null, "the void has a portal event: " + e.simulation().world().eventNames());
        e.command("event " + name);
        for (int i = 0; i < 90 && !u.graph.traversable(sky, cosmos); i++) {
            e.tick(1.0 / 30);
        }
        check(u.graph.traversable(sky, cosmos), "the event opened the edge");
        check(!u.gateTo(Worlds.SKY).locked, "the void's rift gate is open");
        equal(2, u.route(Worlds.SKY).length, "the sky is now one portal away");
        check(e.command("portal enter sky").contains("Forgotten Sky"), "and can be entered");
    }

    private static void rebuild() {
        Engine a = Engine.headless(55, 100, 30);
        a.command("world void");
        a.command("reset");
        equal(0, a.universe().history.size(), "history cleared");
        equal(Worlds.VOID, a.simulation().world().id(), "stays in the same kind of dream");
        Engine b = Engine.headless(55, 100, 30, "void");
        for (int i = 0; i < 120; i++) {
            a.simulation().step();
            b.simulation().step();
        }
        equal(b.simulation().world().stateHash(), a.simulation().world().stateHash(), "same seed, same void");
    }

    // ------------------------------------------------------------ transitions

    private static Engine cinematic(long seed) {
        Config c = new Config();
        c.seed = seed;
        c.headless = true;
        c.skipIntro = true;
        return new Engine(c, null, null, 100, 30, ColorMode.TRUECOLOR, true);
    }

    private static int litCells(FrameBuffer f) {
        int lit = 0;
        for (int y = 0; y < f.height; y++) {
            for (int x = 0; x < f.width; x++) {
                if (f.bg[y][x] != 0 || (f.glyph[y][x] != ' ' && f.fg[y][x] != 0)) {
                    lit++;
                }
            }
        }
        return lit;
    }

    private static void transitionCompletes() {
        Engine e = cinematic(829104);
        for (int i = 0; i < 30; i++) {
            e.tick(1.0 / 30);
        }
        DreamWorld sky = e.simulation().world();
        long skySteps = sky.steps();
        e.command("portal enter forest");
        check(e.inTransition(), "a transition started");
        DreamWorld forest = e.simulation().world();
        long forestStepsAtStart = forest.steps();
        e.tick(1.0 / 30);
        int early = litCells(e.frame());
        check(early > 0, "the leaving dream is still on screen at the start");
        // Half way: darkness, and neither dream is being simulated.
        int frames = 1;
        while (e.inTransition() && frames < (int) (Transition.DURATION * 30 * 0.5)) {
            e.tick(1.0 / 30);
            frames++;
        }
        check(litCells(e.frame()) < early / 3, "the screen has gone almost dark in the middle");
        equal(forestStepsAtStart, forest.steps(), "the next dream waits until it is revealed");
        while (e.inTransition() && frames < 600) {
            e.tick(1.0 / 30);
            frames++;
        }
        check(!e.inTransition(), "the transition ended after " + frames + " frames");
        check(frames <= (int) (Transition.DURATION * 30) + 3, "and took its documented duration");
        equal(skySteps, sky.steps(), "the dream that was left stayed frozen");
        check(forest.steps() > forestStepsAtStart, "the next dream started moving during the reveal");
        e.tick(1.0 / 30);
        check(litCells(e.frame()) > e.frame().width * e.frame().height / 4, "the forest fills the screen");
    }

    private static void transitionSkip() {
        Engine e = cinematic(829104);
        e.command("portal enter forest");
        check(e.inTransition(), "in transition");
        e.command("transitions off");
        e.command("portal enter void");
        check(!e.inTransition(), "no transition when they are switched off");
        equal(Worlds.VOID, e.simulation().world().id(), "arrived");

        FrameBuffer blank = new FrameBuffer(40, 16);
        Transition t = new Transition(blank, 5, 5, 30, 8, "The Silent Forest", "tagline", 0x5FE0C8, 1);
        check(!t.finished(), "a new passage has not finished");
        t.skip();
        check(t.finished(), "skip ends the passage");
    }

    private static void transitionDeterministic() {
        long[] sums = new long[2];
        for (int run = 0; run < 2; run++) {
            Engine e = cinematic(4242);
            e.command("portal enter forest");
            for (int i = 0; i < 70; i++) {
                e.tick(1.0 / 30);
            }
            long h = 17;
            FrameBuffer f = e.frame();
            for (int y = 0; y < f.height; y++) {
                for (int x = 0; x < f.width; x++) {
                    h = h * 31 + f.glyph[y][x];
                    h = h * 31 + f.fg[y][x];
                    h = h * 31 + f.bg[y][x];
                }
            }
            sums[run] = h;
        }
        equal(sums[0], sums[1], "same seed and same frame count give the same transition picture");
    }

    // -------------------------------------------------------------- inspector

    /** Cells that differ between the frame with the inspector on and with it off. */
    private static int inspectorCells(Engine e) {
        e.renderFrame();
        FrameBuffer f = e.frame();
        char[][] with = new char[f.height][];
        int[][] withBg = new int[f.height][];
        for (int y = 0; y < f.height; y++) {
            with[y] = f.glyph[y].clone();
            withBg[y] = f.bg[y].clone();
        }
        java.util.EnumSet<Concept> active = java.util.EnumSet.copyOf(e.inspector().active().isEmpty()
            ? java.util.EnumSet.noneOf(Concept.class) : e.inspector().active());
        Concept focus = e.inspector().focus();
        e.inspector().off();
        e.renderFrame();
        int n = 0;
        for (int y = 0; y < f.height; y++) {
            for (int x = 0; x < f.width; x++) {
                if (with[y][x] != f.glyph[y][x] || withBg[y][x] != f.bg[y][x]) {
                    n++;
                }
            }
        }
        for (Concept c : active) {
            if (c != focus) {
                e.inspector().toggle(c);
            }
        }
        if (focus != null) {
            e.inspector().toggle(focus);
        }
        return n;
    }

    private static void conceptsPerWorld() {
        String[] worlds = {"sky", "forest", "void"};
        Concept[][] must = {
            {Concept.MATRIX, Concept.PARTICLES, Concept.TREE, Concept.RECURSION, Concept.BOIDS, Concept.SPATIAL,
                Concept.EVENTS, Concept.GRAPH, Concept.STACK},
            {Concept.MATRIX, Concept.PARTICLES, Concept.TREE, Concept.RECURSION, Concept.BFS, Concept.DFS,
                Concept.FLOODFILL, Concept.SPATIAL, Concept.EVENTS, Concept.GRAPH, Concept.STACK},
            {Concept.MATRIX, Concept.PARTICLES, Concept.QUADTREE, Concept.RINGBUFFER, Concept.HASHMAP,
                Concept.EVENTS, Concept.GRAPH, Concept.STACK},
        };
        for (int w = 0; w < worlds.length; w++) {
            Engine e = Engine.headless(829104, 120, 30, worlds[w]);
            for (int i = 0; i < 120; i++) {
                e.simulation().step();
            }
            for (Concept c : must[w]) {
                check(e.inspector().available().contains(c), worlds[w] + " offers " + c);
            }
            for (Concept c : Concept.values()) {
                e.command("inspect off");
                String reply = e.command("inspect " + c.command);
                if (e.inspector().available().contains(c)) {
                    check(reply.startsWith("inspector:"), worlds[w] + ": inspect " + c.command + " -> " + reply);
                    check(inspectorCells(e) > 40, worlds[w] + ": " + c + " draws a panel");
                    e.command("next"); // must never throw, whatever is focused
                    e.simulation().step();
                    e.renderFrame();
                } else {
                    check(reply.contains("not used by this dream"), worlds[w] + ": " + c + " is refused: " + reply);
                    check(e.inspector().isImmersive(), "nothing is shown for a concept the dream does not have");
                }
            }
        }
    }

    private static void overviewCounts() {
        for (String w : new String[] {"sky", "forest", "void"}) {
            Engine e = Engine.headless(829104, 120, 28, w);
            for (int i = 0; i < 150; i++) {
                e.simulation().step();
            }
            e.command("inspect");
            e.renderFrame();
            int labels = e.inspector().labelsDrawn();
            check(labels >= 3 && labels <= 7, w + " overview shows a readable number of labels: " + labels);
            check(e.inspector().active().size() <= 7, w + " overview is limited to the main concepts");
        }
    }

    private static void laboratories() {
        String[][] labs = {
            {"sky", "recursion"}, {"sky", "events"}, {"sky", "graph"},
            {"forest", "recursion"}, {"forest", "bfs"}, {"forest", "dfs"}, {"forest", "floodfill"},
            {"forest", "events"}, {"void", "quadtree"}, {"void", "events"},
        };
        for (String[] lab : labs) {
            Engine e = Engine.headless(829104, 120, 30, lab[0]);
            for (int i = 0; i < 200; i++) {
                e.simulation().step();
            }
            e.command("pause");
            long before = e.simulation().world().stateHash();
            String reply = e.command("demo " + lab[1]);
            String what = lab[0] + " " + lab[1];
            check(reply.startsWith("laboratory:"), what + " opens a lab: " + reply);
            check(e.inspector().labActive(), what + " lab is active");
            e.command("lab pause");
            e.command("lab reset");
            String first = e.command("lab step");
            check(first.startsWith("lab:"), what + " steps: " + first);
            e.renderFrame();
            String afterOne = e.command("");
            check(afterOne.startsWith("lab:"), what + ": Enter steps a paused lab");
            e.command("lab step 100000");
            e.renderFrame();
            e.command("lab reset");
            e.command("lab step 3");
            e.command("lab run");
            for (int i = 0; i < 20; i++) {
                e.tick(1.0 / 30);
            }
            equal(before, e.simulation().world().stateHash(), what + " lab left the paused dream untouched");
            e.command("lab off");
            check(!e.inspector().labActive(), what + " lab closes");
        }
    }

    private static void labControls() {
        Engine e = Engine.headless(829104, 120, 30);
        check(e.command("lab step").contains("no laboratory"), "lab commands need an open lab");
        check(e.command("demo boids").contains("no step-by-step"), "a concept without a lab says so");
        e.command("demo recursion");
        check(e.inspector().labRunning(), "demo starts running");
        e.command("lab speed 600");
        for (int i = 0; i < 30; i++) {
            e.tick(1.0 / 30);
        }
        check(!e.inspector().labRunning(), "a finished lab stops by itself");
        check(e.command("lab speed 0").contains("between"), "speed is range-checked");
        check(e.command("lab speed fast").contains("not a number"), "speed must be a number");
        e.command("lab reset");
        check(e.command("lab step").contains("depth 1"), "reset starts again from the beginning");
        e.command("inspect off");
        check(!e.inspector().labActive(), "inspect off closes the lab");
    }

    // ------------------------------------------------- presentation, presets

    private static String screen(Engine e) {
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < e.frame().height; y++) {
            sb.append(e.frame().rowText(y, true)).append('\n');
        }
        return sb.toString();
    }

    private static void cheatSheetPages() {
        Engine e = Engine.headless(829104, 120, 30, "forest");
        long hash = e.simulation().world().stateHash();
        check(e.command("show commands").contains("page 1 of " + CheatSheet.pages()), "show commands opens page 1");
        e.renderFrame();
        check(screen(e).contains("where each structure lives"), "page 1 on screen");
        for (int i = 1; i < CheatSheet.pages(); i++) {
            check(e.command("").contains("page " + (i + 1)), "Enter turns to page " + (i + 1));
            e.renderFrame();
            check(e.inspector().helpVisible(), "page " + (i + 1) + " visible");
        }
        check(screen(e).contains("presentation start"), "last page on screen");
        equal("cheat sheet closed", e.command(""), "Enter on the last page closes");
        check(!e.inspector().helpVisible(), "closed");
        check(e.command("").isEmpty() || !e.inspector().helpVisible(), "a later Enter does not reopen it");

        check(e.command("commands 3").contains("page 3"), "commands <n> jumps to a page");
        check(e.command("inspect").startsWith("inspector"), "another command closes it and still runs");
        check(!e.inspector().helpVisible(), "closed by another command");
        check(e.command("help commands").contains("page 1"), "help commands");
        check(e.command("cheatsheet").contains("page 1"), "cheatsheet");
        check(e.command("commands 99").contains("pages 1 to"), "out of range page");
        check(e.command("commands two").length() > 0, "a bad page number gets a message");
        equal(hash, e.simulation().world().stateHash(), "the cheat sheet does not touch the dream");
    }

    private static void cheatSheetFits() {
        for (int p = 0; p < CheatSheet.pages(); p++) {
            List<String> lines = CheatSheet.page(p);
            check(lines.size() <= 20, "page " + (p + 1) + " fits a 24-row terminal: " + lines.size());
            for (String l : lines) {
                String text = l.startsWith("#") || l.startsWith("~") ? l.substring(1) : l;
                check(text.length() <= 56, "page " + (p + 1) + " line fits the panel: " + l);
            }
        }
        // The overview's marks sit under the S, F and V columns.
        List<String> first = CheatSheet.page(0);
        String head = first.get(1).substring(1);
        int[] cols = { head.indexOf('S'), head.indexOf('F'), head.indexOf('V') };
        for (int i = 2; i < first.size() - 2; i++) {
            String row = first.get(i);
            for (int c = 0; c < row.length(); c++) {
                if (row.charAt(c) == '*') {
                    check(c == cols[0] || c == cols[1] || c == cols[2], "mark in a column: " + row);
                }
            }
        }
    }

    private static void labelsAreNumbered() {
        Engine e = Engine.headless(829104, 120, 30, "sky");
        e.command("inspect");
        e.renderFrame();
        String text = screen(e);
        int found = 0;
        for (Concept c : e.inspector().available()) {
            int n = e.inspector().numberOf(c);
            check(n >= 1 && n <= e.inspector().available().size(), "number of " + c + ": " + n);
            if (text.contains("[" + n + " ")) {
                found++;
            }
        }
        check(found >= 5, "numbered labels on screen: " + found);
    }

    private static void explainCommands() {
        Engine e = Engine.headless(829104, 120, 30, "sky");
        int n = e.inspector().available().size();
        check(e.command("explain").startsWith("usage"), "explain needs an argument");
        check(e.command(String.valueOf(n + 1)).contains("1 to " + n), "an out-of-range number is refused");
        check(e.command("explain bfs").contains("The Silent Forest"), "a concept of another dream names its dream");
        check(e.command("explain nonsense").startsWith("unknown concept"), "an unknown concept is refused");
        int boids = e.inspector().numberOf(Concept.BOIDS);
        String reply = e.command(String.valueOf(boids));
        check(reply.startsWith("explaining " + boids), "a bare number opens the explanation: " + reply);
        equal(Concept.BOIDS, e.inspector().explained(), "boids is explained");
        check(e.inspector().isActive(Concept.BOIDS), "and its label is shown");
        e.renderFrame();
        check(e.inspector().explanationAvailable(), "the box has live content");
        check(screen(e).contains("BOIDS  ->  bird #"), "the box is drawn on screen");
        check(e.command(String.valueOf(boids)).contains("closed"), "the same number again closes it");
        equal(null, e.inspector().explained(), "nothing explained after closing");
        e.command("explain boids");
        check(e.command("explain off").contains("closed"), "explain off closes");
        e.command("explain boids");
        e.command("inspect off");
        equal(null, e.inspector().explained(), "inspect off also closes the explanation");
    }

    private static void everyConceptExplains() {
        for (String world : new String[] {"sky", "forest", "void"}) {
            Engine e = Engine.headless(829104, 120, 30, world);
            for (int i = 0; i < 240; i++) {
                e.tick(1.0 / 30);
            }
            e.command("inspect");
            for (Concept c : e.inspector().available()) {
                e.command("explain " + c.command);
                long before = e.simulation().world().stateHash();
                e.renderFrame();
                equal(before, e.simulation().world().stateHash(), world + " " + c + ": explaining changes nothing");
                check(e.inspector().explanationAvailable(), world + " " + c + " has a live explanation");
                java.util.List<String> lines = e.inspector().explanation();
                check(lines.size() >= 3, world + " " + c + " explanation has substance: " + lines);
                check(lines.get(0).startsWith("#"), world + " " + c + " starts with a heading");
                for (String line : lines) {
                    check(!line.contains("NaN") && !line.contains("null"), world + " " + c + ": " + line);
                }
            }
        }
    }

    private static void explanationFollowsNext() {
        Engine e = Engine.headless(829104, 120, 30, "sky");
        e.command("explain boids");
        e.renderFrame();
        String first = e.inspector().explanation().get(0);
        e.command("next");
        e.renderFrame();
        String second = e.inspector().explanation().get(0);
        check(!first.equals(second), "next moved the explanation to another bird: " + first + " / " + second);
    }

    private static void presentationEnterAfterLab() {
        Engine e = Engine.headless(5, 120, 30, "sky");
        e.command("presentation start");
        Presentation p = e.presentation();
        int labStop = -1;
        while (p.index() + 1 < p.size()) {
            e.command("");
            if (e.inspector().labActive()) {
                labStop = p.index();
                break;
            }
        }
        check(labStop >= 0, "the walk opens a lab");
        e.command("lab step 100000");
        check(e.inspector().labFinished(), "the lab ran to the end");
        e.command("");
        equal(labStop + 1, p.index(), "Enter alone moved to the next stop");
        check(!e.inspector().labActive(), "and closed the finished lab");
    }

    private static void presentationWalk() {
        Engine e = Engine.headless(5, 120, 30, "forest");
        check(e.command("presentation next").contains("no presentation"), "next needs a running presentation");
        String first = e.command("presentation start");
        check(first.startsWith("[1/"), "caption of the first stop: " + first);
        equal(Config.DEMO_SEED, e.simulation().world().seed(), "the walk uses the demonstration seed");
        equal(Worlds.SKY, e.simulation().world().id(), "and starts in the sky");
        Presentation p = e.presentation();
        boolean sawForest = false;
        boolean sawVoid = false;
        for (int stop = 0; stop < p.size(); stop++) {
            for (String reply : p.replies()) {
                check(!reply.contains("unknown") && !reply.contains("usage:") && !reply.contains("not used by")
                    && !reply.contains("sealed") && !reply.contains("no open") && !reply.contains("no step-by-step"),
                    "stop " + (stop + 1) + " command failed: " + reply);
            }
            for (int i = 0; i < 45; i++) {
                e.tick(1.0 / 30);
            }
            sawForest |= e.simulation().world().id().equals(Worlds.FOREST);
            sawVoid |= e.simulation().world().id().equals(Worlds.VOID);
            if (stop + 1 < p.size()) {
                e.command("lab pause");
                e.command("lab off");
                e.command(""); // Enter advances
                equal(stop + 1, p.index(), "Enter moves to the next stop");
            }
        }
        check(sawForest && sawVoid, "the walk visits all three dreams");
        equal(Worlds.SKY, e.simulation().world().id(), "and ends back in the sky");
        check(e.universe().history.isEmpty(), "with an empty history stack");
        check(e.command("presentation stop").contains("ended"), "stop");
        check(!p.active(), "inactive");
    }

    private static void qualityPresets() {
        for (String w : new String[] {"sky", "forest", "void"}) {
            Engine low = Engine.headless(829104, 120, 30, w);
            low.command("quality low");
            Engine high = Engine.headless(829104, 120, 30, w);
            high.command("quality high");
            for (int i = 0; i < 300; i++) {
                low.simulation().step();
                high.simulation().step();
            }
            DreamWorld a = low.simulation().world();
            DreamWorld b = high.simulation().world();
            equal(a.id(), b.id(), "same dream");
            int loadLow = a.particleCount() + a.entityCount();
            int loadHigh = b.particleCount() + b.entityCount();
            check(loadHigh > loadLow, w + ": high simulates more than low (" + loadLow + " vs " + loadHigh + ")");
            check(b.particles().capacity() > a.particles().capacity(), w + ": particle capacity scales");
        }
        Engine e = Engine.headless(1, 100, 30);
        check(e.command("quality ultra").contains("unknown quality"), "bad preset is refused");
        check(e.command("quality").contains("balanced"), "current preset is reported");
    }

    private static void invalidCommands() {
        Engine e = Engine.headless(1, 100, 30);
        String[][] cases = {
            {"world mars", "unknown dream"}, {"portal enter mars", "unknown dream"}, {"portal jump", "usage"},
            {"dream", "usage"}, {"dream route", "usage"}, {"dream route mars", "unknown dream"},
            {"dream back", "empty"}, {"demo nothing", "unknown concept"}, {"show", "usage"},
            {"lab", "usage"}, {"lab dance", "usage"}, {"transitions maybe", "usage"},
            {"presentation dance", "usage"}, {"inspect quadtree", "Cosmic Void"},
            {"theta 0.5", "unknown command"}, {"benchmark", "unknown command"},
        };
        for (String[] c : cases) {
            String reply = e.command(c[0]);
            check(reply.contains(c[1]), "'" + c[0] + "' -> " + reply);
        }
        e.command("demo recursion");
        check(e.command("lab step x").contains("not a number"), "lab step needs a number");
        e.command("inspect off");
        for (String topic : new String[] {"", " lab", " show", " concepts", " world", " nonsense"}) {
            check(e.command("help" + topic).contains("Enter"), "help" + topic);
            e.renderFrame();
            e.command("");
        }
    }

    // ------------------------------------------------------------ long runs

    private static void extendedRuns() {
        for (String w : new String[] {"sky", "forest", "void"}) {
            Engine e = Engine.headless(829104, 120, 30, w);
            DreamWorld world = e.simulation().world();
            int maxParticles = 0;
            int maxEntities = 0;
            int firstEntities = world.entityCount();
            for (int i = 0; i < 6000; i++) {
                e.simulation().step();
                maxParticles = Math.max(maxParticles, world.particleCount());
                maxEntities = Math.max(maxEntities, world.entityCount());
                if (i % 500 == 0) {
                    e.renderFrame();
                }
            }
            check(maxParticles <= world.particles().capacity(), w + ": particles within capacity");
            check(maxEntities <= Math.max(50, firstEntities * 3), w + ": entities bounded (" + firstEntities
                + " at start, " + maxEntities + " at most)");
            check(world.entityCount() > 0, w + ": the dream has not emptied");
            check(world.events().executed() > 5, w + ": events kept running (" + world.events().executed() + ")");
            check(world.scheduledEventCount() > 0 && world.scheduledEventCount() < 64, w + ": event queue bounded");
            for (Gate g : world.gates()) {
                check(g.x >= 0 && g.x < world.width() && g.y >= 0 && g.y < world.height(),
                    w + ": gate " + g.name + " is on screen");
                check(!Double.isNaN(g.energy), w + ": gate energy is a number");
            }
        }
    }

    private static void engineDeterminism() {
        for (String w : new String[] {"sky", "forest", "void"}) {
            Engine a = Engine.headless(777, 110, 32, w);
            Engine b = Engine.headless(777, 110, 32, w);
            Engine c = Engine.headless(778, 110, 32, w);
            for (int i = 0; i < 400; i++) {
                a.simulation().step();
                b.simulation().step();
                c.simulation().step();
            }
            equal(a.simulation().world().stateHash(), b.simulation().world().stateHash(), w + ": same seed, same state");
            check(a.simulation().world().stateHash() != c.simulation().world().stateHash(), w + ": seeds differ");
            a.renderFrame();
            b.renderFrame();
            for (int y = 0; y < a.frame().height; y++) {
                equal(a.frame().rowText(y, true), b.frame().rowText(y, true), w + ": same picture, row " + y);
            }
        }
    }
}
