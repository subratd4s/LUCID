package lucid.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lucid.inspector.Concept;
import lucid.inspector.Inspector;
import lucid.universe.DreamGraph;
import lucid.universe.Universe;
import lucid.world.DreamWorld;
import lucid.world.Gate;
import lucid.world.Quality;
import lucid.world.Worlds;

/**
 * Turns a typed line into an action on the engine and returns a one-line
 * reply for the status area. Invalid input never throws: every problem comes
 * back as a readable message.
 */
public final class CommandProcessor {
    private final Engine engine;
    /** Page of the cheat sheet on screen, or -1 when the help panel shows something else. */
    private int sheetPage = -1;

    public CommandProcessor(Engine engine) {
        this.engine = engine;
    }

    public static final List<String> HELP = Arrays.asList(
        "#LUCID - commands (type, then press Enter)",
        "",
        "#Time",
        "pause / resume        freeze or continue the dream",
        "step [n]              advance n frames (Enter repeats)",
        "speed <0.05-8>        slow motion or fast forward",
        "",
        "#Dreams",
        "world <name>          sky | forest | void (BFS route)",
        "portal list / enter   this dream's portals; step through",
        "dream back            pop the history stack",
        "dream route <world>   show the BFS route",
        "",
        "#Inspector",
        "inspect [all|off]     annotate this dream's concepts",
        "inspect <concept>     detail (help concepts lists them)",
        "demo <concept>        step-by-step laboratory",
        "<number>              explain that label's element, live",
        "explain <n|concept>   the same; 'explain off' closes",
        "next                  select the next bird/creature/body",
        "stats                 measured telemetry",
        "",
        "#More:  help concepts | help lab | help world | help show",
        "show commands         DSA cheat sheet, page by page",
        "exit                  leave LUCID");

    private static final List<String> HELP_LAB = Arrays.asList(
        "#Algorithm laboratory",
        "",
        "demo <concept>        open the lab and let it run",
        "lab step [n]          perform n operations (Enter repeats)",
        "lab run / lab pause   continue or hold",
        "lab reset             start the algorithm again",
        "lab speed <n>         operations per second (0.5-2000)",
        "lab off               close the lab",
        "",
        "~The lab steps the dream's real algorithm (or replays its",
        "~recorded calls) on its own copy, so the dream is not disturbed.",
        "",
        "#Labs",
        "sky     recursion  events  graph",
        "forest  recursion  bfs  dfs  floodfill  events  graph",
        "void    quadtree  events  graph");

    private static final List<String> HELP_SHOW = Arrays.asList(
        "#Presentation and set-up",
        "",
        "presentation start    the classroom walk (seed 829104)",
        "presentation next     next stop (or just Enter)",
        "presentation back     previous stop",
        "presentation list     all stops",
        "presentation stop     leave the walk",
        "show <concept>        show only that concept",
        "",
        "seed <n>              rebuild every dream from seed n",
        "regenerate            a new seed",
        "reset                 rebuild from the current seed",
        "demo                  restore the demonstration seed",
        "quality low|balanced|high   workload preset",
        "transitions on|off    cinematic travel between dreams",
        "weather fog|clear     event <name>");

    public String execute(String rawLine) {
        String line = rawLine == null ? "" : rawLine.trim();
        Simulation sim = engine.simulation();
        Inspector inspector = engine.inspector();

        if (!inspector.helpVisible()) {
            sheetPage = -1;
        }
        if (inspector.helpVisible()) {
            inspector.setHelp(false, HELP); // any input dismisses the help panel
            if (sheetPage >= 0 && line.isEmpty()) {
                return cheatSheet(inspector, sheetPage + 1); // Enter turns the cheat sheet's page
            }
            sheetPage = -1;
            if (line.isEmpty() || line.equalsIgnoreCase("help")) {
                return "";
            }
        }
        if (line.isEmpty()) {
            return enter(sim, inspector);
        }

        String[] words = line.toLowerCase().split("\\s+");
        String arg = words.length > 1 ? words[1] : null;
        String arg2 = words.length > 2 ? words[2] : null;
        try {
            switch (words[0]) {
                case "help":
                case "?":
                    return help(inspector, arg);
                case "pause":
                case "p":
                    sim.setPaused(true);
                    return "paused - 'step' (or just Enter) advances one frame, 'resume' continues";
                case "resume":
                case "r":
                case "play":
                    sim.setPaused(false);
                    return "resumed";
                case "step":
                case "s":
                    return step(sim, arg);
                case "speed":
                    return speed(sim, arg);
                case "inspect":
                case "i":
                    return inspect(inspector, arg);
                case "show":
                    if ("commands".equals(arg) || "cheatsheet".equals(arg)) {
                        return cheatSheet(inspector, 0);
                    }
                    return show(inspector, arg);
                case "commands":
                case "cheatsheet":
                    return cheatSheet(inspector, pageArg(arg));
                case "demo":
                    if (arg == null) {
                        engine.presentation().stop();
                        engine.regenerate(Config.DEMO_SEED);
                        return "demonstration seed " + Config.DEMO_SEED + " restored";
                    }
                    return demo(inspector, arg);
                case "lab":
                    return lab(inspector, arg, arg2);
                case "next":
                case "n":
                    return inspector.next();
                case "explain":
                case "why":
                    return explain(inspector, arg);
                case "stats":
                case "telemetry":
                    return inspector.toggleStats() ? "telemetry shown" : "telemetry hidden";
                case "world":
                case "w":
                    return world(arg);
                case "portal":
                    return portal(arg, arg2);
                case "dream":
                    return dream(arg, arg2);
                case "back":
                    return engine.dreamBack();
                case "presentation":
                case "present":
                    return presentation(inspector, arg);
                case "quality":
                    return quality(arg);
                case "transitions":
                case "transition":
                    return transitions(arg);
                case "weather":
                    if (arg == null) {
                        return "usage: weather fog | weather clear";
                    }
                    return sim.world().setWeather(arg) ? "weather: " + arg : "unknown weather '" + arg
                        + "' - try fog or clear";
                case "event":
                    if (arg == null) {
                        return "usage: event " + String.join(" | ", sim.world().eventNames());
                    }
                    return sim.world().triggerEvent(arg) ? "event scheduled: " + arg
                        : "unknown event '" + arg + "' - try " + String.join(", ", sim.world().eventNames());
                case "seed":
                    if (arg == null) {
                        return "seed " + sim.world().seed();
                    }
                    engine.regenerate(Long.parseLong(arg));
                    return "universe rebuilt from seed " + arg;
                case "regenerate":
                case "regen":
                    long next = engine.nextSeed();
                    engine.regenerate(next);
                    return "new universe - seed " + next;
                case "reset":
                    engine.regenerate(sim.world().seed());
                    return "universe rebuilt from seed " + sim.world().seed() + " - history cleared";
                case "exit":
                case "quit":
                case "q":
                    engine.requestExit();
                    return "goodbye";
                default:
                    if (words.length == 1 && words[0].matches("\\d{1,3}")) {
                        // A bare label number: open (or close) the live explanation of that element.
                        return inspector.explainNumber(Integer.parseInt(words[0]));
                    }
                    String own = sim.world().command(words);
                    return own != null ? own : "unknown command '" + words[0] + "' - type help";
            }
        } catch (NumberFormatException e) {
            return "'" + (arg2 != null ? arg2 : arg) + "' is not a number";
        }
    }

    private String explain(Inspector inspector, String arg) {
        if (arg == null) {
            return "usage: explain <label number | concept> - or just type the number on a label; 'explain off' closes";
        }
        if (arg.equals("off")) {
            return inspector.explainOff();
        }
        if (arg.matches("\\d{1,3}")) {
            return inspector.explainNumber(Integer.parseInt(arg));
        }
        Concept c = Concept.fromCommand(arg);
        if (c == null) {
            return "unknown concept '" + arg + "' - type help concepts";
        }
        return inspector.explain(c);
    }

    /** What a bare Enter does depends on what is on stage. */
    private String enter(Simulation sim, Inspector inspector) {
        // In a presentation a finished lab has done its job: Enter moves on to the next stop.
        if (engine.presentation().active() && inspector.labFinished()) {
            inspector.labOff();
            return engine.presentation().next();
        }
        if (inspector.labActive() && !inspector.labRunning()) {
            return inspector.labStep(1);
        }
        if (sim.isPaused()) {
            sim.step();
            return "step " + sim.world().steps();
        }
        if (engine.presentation().active()) {
            return engine.presentation().next();
        }
        return "";
    }

    private static int pageArg(String arg) {
        return arg == null ? 0 : Integer.parseInt(arg) - 1;
    }

    /** Opens page {@code index} (0-based) of the DSA cheat sheet, or closes it after the last page. */
    private String cheatSheet(Inspector inspector, int index) {
        int pages = CheatSheet.pages();
        if (index >= pages && sheetPage >= 0) {
            sheetPage = -1;
            return "cheat sheet closed";
        }
        if (index < 0 || index >= pages) {
            return "the cheat sheet has pages 1 to " + pages;
        }
        sheetPage = index;
        inspector.setHelp(true, CheatSheet.page(index));
        return "DSA cheat sheet, page " + (index + 1) + " of " + pages
            + (index < pages - 1 ? " - Enter for the next page" : " - Enter closes");
    }

    private String help(Inspector inspector, String topic) {
        List<String> lines = HELP;
        if ("commands".equals(topic) || "cheatsheet".equals(topic)) {
            return cheatSheet(inspector, 0);
        }
        if (topic != null) {
            switch (topic) {
                case "lab":
                case "demo":
                    lines = HELP_LAB;
                    break;
                case "show":
                case "presentation":
                case "setup":
                    lines = HELP_SHOW;
                    break;
                case "concepts":
                case "inspect":
                    lines = conceptHelp(inspector);
                    break;
                case "world":
                case "dream":
                    lines = worldHelp();
                    break;
                default:
                    break;
            }
        }
        inspector.setHelp(true, lines);
        return "press Enter to close help";
    }

    private List<String> conceptHelp(Inspector inspector) {
        List<String> lines = new ArrayList<>();
        lines.add("#Concepts in " + engine.simulation().world().title());
        lines.add("");
        for (Concept c : inspector.available()) {
            lines.add(String.format("inspect %-15s %s", c.command, c.label.toLowerCase()));
        }
        lines.add("");
        lines.add("#Elsewhere");
        for (Concept c : Concept.values()) {
            if (!inspector.available().contains(c)) {
                lines.add(String.format("~%-15s %s", c.command, c.home));
            }
        }
        return lines;
    }

    private List<String> worldHelp() {
        DreamWorld world = engine.simulation().world();
        List<String> lines = new ArrayList<>();
        lines.add("#" + world.title());
        lines.add("~" + world.tagline());
        lines.add("");
        lines.add("event <name>          " + String.join(" ", world.eventNames()));
        lines.add("weather fog|clear");
        lines.addAll(world.helpLines());
        lines.add("");
        lines.add("#Portals");
        for (Gate g : world.gates()) {
            lines.add(String.format("%-21s %s%s", g.name, Worlds.title(g.target), g.locked ? "  (sealed)" : ""));
        }
        return lines;
    }

    private String step(Simulation sim, String arg) {
        int n = arg == null ? 1 : Integer.parseInt(arg);
        if (n < 1 || n > 600) {
            return "step expects a count between 1 and 600";
        }
        boolean wasPaused = sim.isPaused();
        sim.setPaused(true);
        for (int i = 0; i < n; i++) {
            sim.step();
        }
        return (wasPaused ? "" : "paused, ") + "step " + sim.world().steps();
    }

    private String speed(Simulation sim, String arg) {
        if (arg == null) {
            return "speed " + sim.speed() + "x";
        }
        double s = Double.parseDouble(arg);
        if (!(s >= 0.05 && s <= 8)) {
            return "speed must be between 0.05 and 8";
        }
        sim.setSpeed(s);
        return "speed " + s + "x";
    }

    private String unknownConcept(Inspector inspector, String arg) {
        StringBuilder names = new StringBuilder();
        for (Concept k : inspector.available()) {
            names.append(k.command).append(' ');
        }
        return "unknown concept '" + arg + "' - here: " + names.toString().trim();
    }

    private String inspect(Inspector inspector, String arg) {
        if (arg == null || arg.equals("all") || arg.equals("on")) {
            return inspector.showAll();
        }
        if (arg.equals("off") || arg.equals("none")) {
            return inspector.off();
        }
        Concept c = Concept.fromCommand(arg);
        return c == null ? unknownConcept(inspector, arg) : inspector.toggle(c);
    }

    private String show(Inspector inspector, String arg) {
        if (arg == null) {
            return "usage: show <concept>";
        }
        Concept c = Concept.fromCommand(arg);
        return c == null ? unknownConcept(inspector, arg) : inspector.only(c);
    }

    private String demo(Inspector inspector, String arg) {
        Concept c = Concept.fromCommand(arg);
        return c == null ? unknownConcept(inspector, arg) : inspector.demo(c);
    }

    private String lab(Inspector inspector, String arg, String arg2) {
        if (arg == null) {
            return "usage: lab step [n] | run | pause | reset | speed <n> | off";
        }
        switch (arg) {
            case "step":
            case "s":
                int n = arg2 == null ? 1 : Integer.parseInt(arg2);
                if (n < 1 || n > 100000) {
                    return "lab step expects a count between 1 and 100000";
                }
                return inspector.labStep(n);
            case "run":
            case "resume":
                return inspector.labRun();
            case "pause":
                return inspector.labPause();
            case "reset":
                return inspector.labReset();
            case "speed":
                if (arg2 == null) {
                    return "lab speed " + inspector.labRate() + " operations per second";
                }
                return inspector.labSpeed(Double.parseDouble(arg2));
            case "off":
            case "stop":
                return inspector.labOff();
            default:
                return "usage: lab step [n] | run | pause | reset | speed <n> | off";
        }
    }

    private String world(String arg) {
        if (arg == null) {
            return "you are in " + engine.simulation().world().title() + " - world sky | forest | void";
        }
        String id = Worlds.resolve(arg);
        if (id == null) {
            return "unknown dream '" + arg + "' - try sky, forest or void";
        }
        return engine.travelTo(id);
    }

    private String portal(String arg, String arg2) {
        Universe universe = engine.universe();
        List<Gate> gates = universe.current().gates();
        if (arg == null || arg.equals("list")) {
            StringBuilder sb = new StringBuilder("portals: ");
            for (int i = 0; i < gates.size(); i++) {
                Gate g = gates.get(i);
                sb.append(i == 0 ? "" : "   ").append(g.name).append(" -> ").append(Worlds.shortName(g.target))
                    .append(g.locked ? " (sealed)" : "");
            }
            return sb.toString();
        }
        if (arg.equals("unlock")) {
            return universe.unlockRift() ? "the sealed connection between sky and void has been opened"
                : "there is nothing left to unlock";
        }
        if (!arg.equals("enter")) {
            return "usage: portal list | portal enter [sky|forest|void]";
        }
        String target;
        if (arg2 != null) {
            target = Worlds.resolve(arg2);
            if (target == null) {
                return "unknown dream '" + arg2 + "' - try sky, forest or void";
            }
        } else {
            // With no name: the open portal that does not simply lead back the way we came.
            String cameFrom = universe.history.isEmpty() ? null : universe.graph.id(universe.history.peek());
            target = null;
            String fallback = null;
            for (Gate g : gates) {
                if (g.locked) {
                    continue;
                }
                if (fallback == null) {
                    fallback = g.target;
                }
                if (target == null && !g.target.equals(cameFrom)) {
                    target = g.target;
                }
            }
            if (target == null) {
                target = fallback;
            }
            if (target == null) {
                return "no open portal here";
            }
        }
        return engine.enterPortal(target);
    }

    private String dream(String arg, String arg2) {
        Universe universe = engine.universe();
        if (arg == null) {
            return "usage: dream back | dream route <world> | dream map | dream history";
        }
        switch (arg) {
            case "back":
                return engine.dreamBack();
            case "route":
                if (arg2 == null) {
                    return "usage: dream route sky | forest | void";
                }
                String id = Worlds.resolve(arg2);
                if (id == null) {
                    return "unknown dream '" + arg2 + "' - try sky, forest or void";
                }
                int[] route = universe.route(id);
                if (route == null) {
                    return "BFS found no open route to " + Worlds.title(id);
                }
                StringBuilder sb = new StringBuilder("BFS route: ");
                for (int i = 0; i < route.length; i++) {
                    sb.append(i == 0 ? "" : " -> ").append(Worlds.shortName(universe.graph.id(route[i])));
                }
                return sb.append("  (").append(route.length - 1).append(" portal")
                    .append(route.length == 2 ? "" : "s").append(")").toString();
            case "explore":
                int[] order = universe.graph.depthFirstOrder(universe.currentIndex());
                StringBuilder dfs = new StringBuilder("DFS order from here: ");
                for (int i = 0; i < order.length; i++) {
                    dfs.append(i == 0 ? "" : " -> ").append(Worlds.shortName(universe.graph.id(order[i])));
                }
                return dfs.toString();
            case "map":
            case "graph":
                return engine.inspector().only(Concept.GRAPH);
            case "history":
            case "stack":
                return engine.inspector().only(Concept.STACK);
            case "list":
                StringBuilder all = new StringBuilder("dreams: ");
                DreamGraph g = universe.graph;
                for (int v = 0; v < g.vertexCount(); v++) {
                    all.append(v == 0 ? "" : "   ").append(Worlds.shortName(g.id(v)))
                        .append(v == universe.currentIndex() ? " (here)" : universe.discovered(v) ? " (visited)" : "");
                }
                return all.toString();
            default:
                return "usage: dream back | dream route <world> | dream map | dream history";
        }
    }

    private String presentation(Inspector inspector, String arg) {
        Presentation p = engine.presentation();
        if (arg == null) {
            return p.active() ? p.caption() : "usage: presentation start | next | back | list | stop";
        }
        switch (arg) {
            case "start":
                return p.start();
            case "next":
            case "n":
                return p.next();
            case "back":
            case "prev":
            case "previous":
                return p.previous();
            case "stop":
            case "end":
                return p.stop();
            case "list":
                List<String> lines = new ArrayList<>();
                lines.add("#Presentation - " + p.size() + " stops (seed " + Config.DEMO_SEED + ")");
                for (int i = 0; i < p.size(); i++) {
                    String caption = p.stops().get(i).caption;
                    lines.add((i == p.index() ? "#" : "") + String.format("%2d  %s", i + 1,
                        caption.length() > 52 ? caption.substring(0, 52) : caption));
                }
                inspector.setHelp(true, lines);
                return "press Enter to close";
            default:
                return "usage: presentation start | next | back | list | stop";
        }
    }

    private String quality(String arg) {
        if (arg == null) {
            return "quality " + engine.quality().command + " - quality low | balanced | high";
        }
        Quality q = Quality.fromCommand(arg);
        if (q == null) {
            return "unknown quality '" + arg + "' - try low, balanced or high";
        }
        engine.setQuality(q);
        return "quality " + q.command + " - universe rebuilt from the same seed";
    }

    private String transitions(String arg) {
        if (arg == null) {
            return "transitions " + (engine.transitionsEnabled() ? "on" : "off");
        }
        if (arg.equals("on") || arg.equals("off")) {
            engine.setTransitionsEnabled(arg.equals("on"));
            return "transitions " + arg;
        }
        return "usage: transitions on | off";
    }
}
