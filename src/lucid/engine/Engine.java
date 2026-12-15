package lucid.engine;

import java.util.ArrayList;
import java.util.List;
import lucid.inspector.ConceptInspector;
import lucid.inspector.DreamGraphInspector;
import lucid.inspector.DreamStackInspector;
import java.util.concurrent.locks.LockSupport;
import lucid.input.InputReader;
import lucid.inspector.Inspector;
import lucid.inspector.InspectorFactory;
import lucid.rendering.ColorMode;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.TerminalRenderer;
import lucid.terminal.Terminal;
import lucid.util.Telemetry;
import lucid.universe.Universe;
import lucid.world.DreamWorld;
import lucid.world.Gate;
import lucid.world.Quality;
import lucid.world.Worlds;

/**
 * The application lifecycle and main loop.
 *
 *   each frame:  commands -> simulate (fixed steps) -> paint layers
 *                -> composite -> diff against the screen -> one write
 *
 * The engine also owns the {@link Universe}: which dream is on stage, the
 * portal travel between dreams and the {@link Transition} that plays while
 * travelling.
 *
 * The engine can run with a real {@link Terminal}, or with none at all
 * (headless), which is how the tests and the --headless report drive exactly
 * the same simulation and painting code without any console.
 */
public final class Engine {
    private final Config config;
    private final Terminal terminal;
    private final InputReader input;
    private final int width;
    private final int height;

    private Universe universe;
    private Quality quality;
    private final Simulation simulation;
    private final Compositor compositor;
    private final FrameBuffer frame;
    private final TerminalRenderer renderer;
    private final Inspector inspector = new Inspector();
    private final Telemetry telemetry = new Telemetry();
    private final CommandProcessor commands;
    private final Presentation presentation;
    private IntroSequence intro;
    private Transition transition;
    private boolean transitionsEnabled;

    private volatile boolean running = true;
    private double worldFade = 1.0;
    private String message = "";
    private double messageAge;
    private String statusShown = null;
    private boolean promptDirty = true;
    private final StringBuilder out = new StringBuilder(1 << 16);
    private final List<String> statsLines = new ArrayList<>();

    /**
     * @param terminal the terminal to draw on, or null to run headless
     * @param input    the command source, or null for none
     */
    public Engine(Config config, Terminal terminal, InputReader input, int width, int height,
                  ColorMode colorMode, boolean unicode) {
        this.config = config;
        this.terminal = terminal;
        this.input = input;
        this.width = width;
        this.height = height;
        this.compositor = new Compositor(width, height);
        this.compositor.tintAsGlyphs = colorMode == ColorMode.NONE;
        this.frame = new FrameBuffer(width, height);
        this.renderer = new TerminalRenderer(width, height, colorMode, unicode, 0);
        this.quality = config.quality;
        this.transitionsEnabled = !config.skipTransitions;
        this.universe = new Universe(config.seed, width, height, quality, config.world);
        this.simulation = new Simulation(universe.current());
        this.commands = new CommandProcessor(this);
        this.presentation = new Presentation(this);
        installInspectors();
        if (!config.skipIntro && !config.headless) {
            intro = new IntroSequence(width, height, config.seed);
            worldFade = 0;
        }
        if (config.script != null) {
            for (String line : config.script.split(";")) {
                if (!line.trim().isEmpty()) {
                    command(line.trim());
                }
            }
        }
    }

    /** Headless engine with default settings; used by tests. */
    public static Engine headless(long seed, int width, int height) {
        Config c = new Config();
        c.seed = seed;
        c.headless = true;
        c.skipIntro = true;
        c.skipTransitions = true;
        return new Engine(c, null, null, width, height, ColorMode.TRUECOLOR, true);
    }

    /** Headless engine starting in a given dream ("sky", "forest" or "void"). */
    public static Engine headless(long seed, int width, int height, String world) {
        Config c = new Config();
        c.seed = seed;
        c.headless = true;
        c.skipIntro = true;
        c.skipTransitions = true;
        c.world = Worlds.resolve(world);
        return new Engine(c, null, null, width, height, ColorMode.TRUECOLOR, true);
    }

    /** The current dream's inspectors, plus the two that belong to the universe itself. */
    private void installInspectors() {
        List<ConceptInspector> list = InspectorFactory.forWorld(simulation.world(), frame, telemetry);
        list.add(new DreamGraphInspector(universe));
        list.add(new DreamStackInspector(universe));
        inspector.setInspectors(list);
    }

    // ------------------------------------------------------------ interactive

    /**
     * Runs until "exit", end of --duration, or Ctrl+C. Always restores the terminal.
     *
     * @return a one-line summary of the session with the measured average frame rate
     */
    public String run() {
        Thread restore = new Thread(terminal::leave, "lucid-restore");
        Runtime.getRuntime().addShutdownHook(restore);
        terminal.enter();
        long started = System.nanoTime();
        try {
            loop();
        } finally {
            terminal.leave();
            try {
                Runtime.getRuntime().removeShutdownHook(restore);
            } catch (IllegalStateException e) {
                // Already shutting down; the hook will run (leave() is idempotent).
            }
        }
        double seconds = (System.nanoTime() - started) / 1e9;
        DreamWorld world = simulation.world();
        return String.format("LUCID  %s  seed %d  %dx%d  %.0fs  %d frames  %.1f fps average  %.1f KB/s",
            world.title(), world.seed(), width, height, seconds, telemetry.framesRendered,
            telemetry.framesRendered / Math.max(0.001, seconds), terminal.bytesWritten() / 1024.0 / Math.max(0.001, seconds));
    }

    private void loop() {
        final long frameNanos = 1_000_000_000L / config.fps;
        long started = System.nanoTime();
        long last = started;
        long next = started;
        while (running) {
            long frameStart = System.nanoTime();
            double realDt = Math.min(0.25, (frameStart - last) / 1e9);
            last = frameStart;

            handleInput();
            long t0 = System.nanoTime();
            telemetry.simStepsLastFrame = update(realDt);
            long t1 = System.nanoTime();
            renderFrame();
            long t2 = System.nanoTime();
            present(realDt);
            long t3 = System.nanoTime();
            telemetry.frame(t3, t3 - frameStart, t1 - t0, t2 - t1, t3 - t2);

            if (config.duration > 0 && (t3 - started) / 1e9 >= config.duration) {
                running = false;
            }

            // Sleep until the next frame is due; if we are late, do not try to catch up.
            next += frameNanos;
            long now = System.nanoTime();
            if (next <= now) {
                next = now;
            } else {
                while ((now = System.nanoTime()) < next) {
                    LockSupport.parkNanos(next - now);
                }
            }
        }
    }

    private void handleInput() {
        if (input == null) {
            return;
        }
        String line;
        while ((line = input.poll()) != null) {
            promptDirty = true;
            if (intro != null) {
                intro.skip();
                if (line.trim().isEmpty()) {
                    continue;
                }
            }
            if (transition != null) {
                transition.skip(); // Enter during a passage skips to the arrival
                if (line.trim().isEmpty()) {
                    continue;
                }
            }
            setMessage(commands.execute(line));
        }
    }

    /** Advances whatever is currently on stage. Returns the number of world steps run. */
    private int update(double realDt) {
        if (intro != null) {
            intro.update(realDt);
            if (intro.finished()) {
                intro = null;
                worldFade = 0;
                renderer.invalidate();
            }
            return 0;
        }
        if (worldFade < 1) {
            worldFade = Math.min(1, worldFade + realDt / 2.5);
        }
        inspector.update(realDt);
        if (transition != null) {
            transition.update(realDt);
            boolean revealing = transition.revealing();
            if (transition.finished()) {
                transition = null;
            }
            if (!revealing) {
                return 0; // the dream being left is frozen; the next one has not appeared yet
            }
        }
        int steps = simulation.advance(realDt);
        afterSteps(steps);
        return steps;
    }

    /** Lets the universe react to what the steps just run may have caused. */
    private void afterSteps(int steps) {
        if (steps > 0) {
            String news = universe.poll();
            if (news != null) {
                setMessage(news);
            }
        }
    }

    /**
     * One frame without a terminal: advance by {@code realDt} seconds and
     * paint. Tests use this to drive transitions and laboratories exactly as
     * the interactive loop does.
     */
    public void tick(double realDt) {
        update(realDt);
        renderFrame();
    }

    /** Paints the current state into the frame buffer. Touches no terminal. */
    public void renderFrame() {
        compositor.clear(Compositor.UI, Compositor.UI);
        if (intro != null) {
            intro.render(frame);
            return;
        }
        simulation.world().render(compositor, frame);
        Compositor.applyBrightness(frame, worldFade * worldFade);
        if (transition != null) {
            transition.apply(frame);
            return; // the passage is shown clean, with no annotations over it
        }
        if (inspector.statsVisible()) {
            inspector.setStatsLines(buildStats());
        }
        inspector.render(compositor.layer(Compositor.UI));
        compositor.compose(frame, Compositor.UI, Compositor.UI);
    }

    /** Sends the frame, the prompt and the status line to the terminal in one write. */
    private void present(double realDt) {
        out.setLength(0);
        out.append(Terminal.SYNC_BEGIN);
        if (promptDirty) {
            // Re-home the cursor on the prompt row; the terminal echoes typing from here.
            out.append(Terminal.RESET)
                .append(Terminal.moveTo(terminal.statusRow(), 1)).append(Terminal.CLEAR_LINE)
                .append(Terminal.moveTo(terminal.promptRow(), 1)).append(Terminal.CLEAR_LINE)
                .append("\u001b[38;5;141m").append(config.ascii ? "> " : "› ").append("\u001b[38;5;189m");
            promptDirty = false;
            statusShown = null;
        }
        out.append(Terminal.SAVE_CURSOR).append(Terminal.HIDE_CURSOR);
        renderer.render(frame, out);

        messageAge += realDt;
        String status = buildStatus();
        if (!status.equals(statusShown)) {
            out.append(Terminal.RESET).append(Terminal.moveTo(terminal.statusRow(), 1))
                .append("\u001b[38;5;60m").append(status).append("\u001b[K");
            statusShown = status;
        }
        out.append(Terminal.RESTORE_CURSOR).append(Terminal.SHOW_CURSOR).append(Terminal.SYNC_END);
        telemetry.bytesLastFrame = terminal.write(out);
        telemetry.changedCells = renderer.lastChangedCells();
        telemetry.totalCells = renderer.cellCount();
    }

    private String buildStatus() {
        StringBuilder sb = new StringBuilder();
        if (!message.isEmpty() && messageAge < 9) {
            sb.append(message);
        } else if (intro != null || transition != null) {
            sb.append("press Enter to skip");
        } else if (presentation.active()) {
            sb.append(presentation.caption());
        } else if (simulation.isPaused()) {
            sb.append("paused");
        } else if (inspector.isImmersive()) {
            sb.append(simulation.world().title()).append("  -  type help");
        }
        if (simulation.isPaused() && sb.indexOf("paused") < 0) {
            sb.append("  [paused]");
        }
        if (simulation.speed() != 1.0) {
            sb.append("  [").append(simulation.speed()).append("x]");
        }
        String s = sb.toString();
        int max = Math.max(1, width - 2);
        return s.length() > max ? s.substring(0, max) : s;
    }

    private List<String> buildStats() {
        DreamWorld world = simulation.world();
        statsLines.clear();
        statsLines.add("#TELEMETRY (measured)");
        statsLines.add("Dream          " + Worlds.shortName(world.id()));
        statsLines.add("Quality        " + quality.command);
        statsLines.add(String.format("FPS            %.1f / %d", telemetry.fps, config.fps));
        statsLines.add(String.format("Frame time     %.2f ms", telemetry.frameMs));
        statsLines.add(String.format("  simulate     %.2f ms", telemetry.simMs));
        statsLines.add(String.format("  paint+comp   %.2f ms", telemetry.composeMs));
        statsLines.add(String.format("  diff+output  %.2f ms", telemetry.outputMs));
        statsLines.add("Bytes sent     " + telemetry.bytesLastFrame + " / frame");
        statsLines.add("Cells redrawn  " + telemetry.changedCells + " / " + telemetry.totalCells);
        statsLines.add("Sim steps      " + world.steps() + String.format("  (t=%.1fs)", world.time()));
        statsLines.add("Particles      " + world.particleCount());
        statsLines.add("Entities       " + world.entityCount());
        statsLines.add("Events queued  " + world.scheduledEventCount());
        world.describeStats(statsLines);
        Runtime rt = Runtime.getRuntime();
        statsLines.add(String.format("Heap in use    %.1f MB", (rt.totalMemory() - rt.freeMemory()) / 1048576.0));
        statsLines.add("~seed " + world.seed());
        return statsLines;
    }

    // --------------------------------------------------------------- headless

    /**
     * Runs {@code steps} fixed steps without a terminal, painting and diffing
     * every frame so the full pipeline is exercised, and returns a report of
     * measured figures.
     */
    public String runHeadless(int steps, boolean snapshot) {
        StringBuilder sink = new StringBuilder(1 << 16);
        long simNanos = 0;
        long paintNanos = 0;
        long diffNanos = 0;
        long bytes = 0;
        for (int i = 0; i < steps; i++) {
            long t0 = System.nanoTime();
            simulation.step();
            afterSteps(1);
            long t1 = System.nanoTime();
            renderFrame();
            long t2 = System.nanoTime();
            sink.setLength(0);
            renderer.render(frame, sink);
            long t3 = System.nanoTime();
            simNanos += t1 - t0;
            paintNanos += t2 - t1;
            diffNanos += t3 - t2;
            bytes += sink.length();
        }
        if (steps == 0) {
            renderFrame();
        }
        DreamWorld world = simulation.world();
        StringBuilder r = new StringBuilder();
        r.append("LUCID headless report\n");
        r.append("world          ").append(world.title()).append(" (").append(world.id()).append(")\n");
        r.append("seed           ").append(world.seed()).append("   quality ").append(quality.command).append('\n');
        r.append("viewport       ").append(width).append(" x ").append(height).append('\n');
        r.append("steps          ").append(world.steps()).append(String.format("  (t=%.2fs)%n", world.time()));
        r.append(String.format("state hash     %016x%n", world.stateHash()));
        r.append("particles      ").append(world.particleCount()).append('\n');
        r.append("entities       ").append(world.entityCount()).append('\n');
        r.append("events queued  ").append(world.scheduledEventCount()).append('\n');
        List<String> own = new ArrayList<>();
        world.describeStats(own);
        for (String line : own) {
            r.append(line).append('\n');
        }
        if (steps > 0) {
            r.append(String.format("simulate       %.3f ms/step%n", simNanos / 1e6 / steps));
            r.append(String.format("paint+compose  %.3f ms/frame%n", paintNanos / 1e6 / steps));
            r.append(String.format("diff+encode    %.3f ms/frame%n", diffNanos / 1e6 / steps));
            r.append(String.format("ansi output    %d chars/frame average%n", bytes / steps));
        }
        if (snapshot) {
            r.append('\n');
            for (int y = 0; y < frame.height; y++) {
                r.append(frame.rowText(y, !config.ascii)).append('\n');
            }
        }
        return r.toString();
    }

    // ------------------------------------------------- used by CommandProcessor

    public Simulation simulation() {
        return simulation;
    }

    public Inspector inspector() {
        return inspector;
    }

    public FrameBuffer frame() {
        return frame;
    }

    public Telemetry telemetry() {
        return telemetry;
    }

    public boolean isRunning() {
        return running;
    }

    public void requestExit() {
        running = false;
    }

    public Universe universe() {
        return universe;
    }

    public CommandProcessor commands() {
        return commands;
    }

    public Presentation presentation() {
        return presentation;
    }

    public Quality quality() {
        return quality;
    }

    public boolean inTransition() {
        return transition != null;
    }

    public boolean transitionsEnabled() {
        return transitionsEnabled;
    }

    public void setTransitionsEnabled(boolean enabled) {
        transitionsEnabled = enabled;
    }

    /**
     * Rebuilds the whole universe from {@code seed}, staying in the same kind
     * of dream. Every dream is regenerated and the history stack is cleared.
     */
    public void regenerate(long seed) {
        rebuild(seed, universe.currentId());
    }

    /** Rebuilds the universe from a seed, starting in the given dream. */
    public void rebuild(long seed, String worldId) {
        universe = new Universe(seed, width, height, quality, worldId);
        transition = null;
        simulation.setWorld(universe.current());
        installInspectors();
        worldFade = 0.35; // a soft dip so the change reads as a transition
    }

    /** Changes the workload preset; the universe is rebuilt from the same seed. */
    public void setQuality(Quality q) {
        quality = q;
        rebuild(universe.seed, universe.currentId());
    }

    // ------------------------------------------------------------------ travel

    /**
     * Travels to any dream along the fewest-portal route found by BFS on the
     * dream graph. Every dream passed through is pushed on the history stack.
     *
     * @return a one-line reply for the status area
     */
    public String travelTo(String targetId) {
        if (targetId.equals(universe.currentId())) {
            return "you are already in " + Worlds.title(targetId);
        }
        int[] route = universe.route(targetId);
        if (route == null) {
            return "no open route to " + Worlds.title(targetId);
        }
        DreamWorld leaving = universe.current();
        String firstHop = universe.graph.id(route[1]);
        Departure departure = depart(leaving, firstHop);
        for (int i = 1; i < route.length; i++) {
            String problem = universe.enter(universe.graph.id(route[i]));
            if (problem != null) {
                return problem;
            }
        }
        arrive(leaving, departure, universe.graph.id(route[route.length - 2]));
        return "entering " + Worlds.title(targetId) + (route.length > 2 ? "  (route of " + (route.length - 1)
            + " portals, by BFS)" : "") + "  -  history stack: " + universe.history.size();
    }

    /** Steps through one portal of the current dream. */
    public String enterPortal(String targetId) {
        DreamWorld leaving = universe.current();
        String leavingId = leaving.id();
        Departure departure = depart(leaving, targetId);
        String problem = universe.enter(targetId);
        if (problem != null) {
            return problem;
        }
        arrive(leaving, departure, leavingId);
        return "entering " + Worlds.title(targetId) + "  -  pushed " + Worlds.title(leavingId)
            + " (history stack: " + universe.history.size() + ")";
    }

    /** Pops the history stack and returns to that dream exactly as it was left. */
    public String dreamBack() {
        DreamWorld leaving = universe.current();
        String leavingId = leaving.id();
        if (universe.history.isEmpty()) {
            return universe.back();
        }
        String targetId = universe.graph.id(universe.history.peek());
        Departure departure = depart(leaving, targetId);
        String problem = universe.back();
        if (problem != null) {
            return problem;
        }
        arrive(leaving, departure, leavingId);
        return "popped " + Worlds.title(targetId) + " - it resumes where you left it (history stack: "
            + universe.history.size() + ")";
    }

    /** What must be remembered about the dream being left before the universe moves on. */
    private static final class Departure {
        FrameBuffer picture;
        double x;
        double y;
    }

    private Departure depart(DreamWorld leaving, String towards) {
        Departure d = new Departure();
        d.x = width / 2.0;
        d.y = height / 2.0;
        for (Gate g : leaving.gates()) {
            if (g.target.equals(towards)) {
                d.x = g.x;
                d.y = g.y;
            }
        }
        if (transitionsEnabled) {
            leaving.awakenGate(towards);
            compositor.clear(Compositor.UI, Compositor.UI);
            leaving.render(compositor, frame);
            d.picture = new FrameBuffer(width, height);
            for (int y = 0; y < height; y++) {
                System.arraycopy(frame.glyph[y], 0, d.picture.glyph[y], 0, width);
                System.arraycopy(frame.fg[y], 0, d.picture.fg[y], 0, width);
                System.arraycopy(frame.bg[y], 0, d.picture.bg[y], 0, width);
            }
        }
        return d;
    }

    private void arrive(DreamWorld leaving, Departure departure, String cameFrom) {
        DreamWorld next = universe.current();
        next.awakenGate(cameFrom);
        double ax = width / 2.0;
        double ay = height / 2.0;
        for (Gate g : next.gates()) {
            if (g.target.equals(cameFrom)) {
                ax = g.x;
                ay = g.y;
            }
        }
        simulation.setWorld(next);
        installInspectors();
        if (departure.picture != null) {
            transition = new Transition(departure.picture, departure.x, departure.y, ax, ay, next.title(),
                next.tagline(), Worlds.accent(next.id()), universe.seed + universe.travels());
            worldFade = 1;
        } else {
            transition = null;
            worldFade = 0.35;
        }
    }

    /** A new seed derived from the current one, so "regenerate" is itself reproducible. */
    public long nextSeed() {
        long s = simulation.world().seed() * 6364136223846793005L + 1442695040888963407L;
        return Math.floorMod(s >>> 20, 900000L) + 100000L;
    }

    /** Executes a command exactly as if it had been typed. */
    public String command(String line) {
        String reply = commands.execute(line);
        setMessage(reply);
        return reply;
    }

    private void setMessage(String text) {
        message = text == null ? "" : text;
        messageAge = 0;
    }
}
