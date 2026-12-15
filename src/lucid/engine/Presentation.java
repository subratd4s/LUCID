package lucid.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Presentation mode: a fixed, repeatable walk through the three dreams for a
 * classroom demonstration. Each stop is nothing more than a caption and a few
 * ordinary commands, run as if they had been typed - so everything the
 * audience sees is the live simulation, and the presenter can type any other
 * command between stops.
 *
 * "presentation start" rebuilds the universe from the demonstration seed, so
 * the walk always begins from the same state.
 */
public final class Presentation {

    /** One stop of the walk. */
    public static final class Stop {
        public final String caption;
        public final String[] commands;

        Stop(String caption, String... commands) {
            this.caption = caption;
            this.commands = commands;
        }
    }

    private final Engine engine;
    private final List<Stop> stops = new ArrayList<>();
    private int index = -1;
    private final List<String> replies = new ArrayList<>();

    public Presentation(Engine engine) {
        this.engine = engine;
        stops.add(new Stop("LUCID - three dreams, one engine. Nothing here is prerecorded.", "inspect off"));
        stops.add(new Stop("The Forgotten Sky: which structure drives which thing", "inspect all"));
        stops.add(new Stop("2D matrix: the screen and the lake's reflection", "show matrix"));
        stops.add(new Stop("Linked list: every mote of light is a node", "show particles"));
        stops.add(new Stop("Tree: an island owns its temple, the temple its columns", "show tree"));
        stops.add(new Stop("Recursion: midpoint displacement builds the mountains", "demo recursion"));
        stops.add(new Stop("Boids and the spatial hash: a flock with no leader", "show boids"));
        stops.add(new Stop("Priority queue: a meteor shower is scheduled", "show events", "event meteor"));
        stops.add(new Stop("Graph: the dreams are vertices, the portals edges", "show graph", "dream route void"));
        stops.add(new Stop("Through the portal - the sky is pushed on a stack", "inspect off", "portal enter forest"));
        stops.add(new Stop("The Silent Forest: its own structures", "inspect all"));
        stops.add(new Stop("Recursion again: every tree is a real tree of branch nodes", "demo recursion"));
        stops.add(new Stop("Queue and BFS: a creature finds the shortest path", "demo bfs"));
        stops.add(new Stop("Stack and DFS: exploring, not shortest paths", "demo dfs"));
        stops.add(new Stop("Flood fill: which water cells belong together", "demo floodfill"));
        stops.add(new Stop("Onward - the forest joins the sky on the stack", "show stack", "portal enter void"));
        stops.add(new Stop("The Cosmic Void: gravity, and what makes it affordable", "inspect all"));
        stops.add(new Stop("Quadtree: space divided until each cell holds one body", "demo quadtree"));
        stops.add(new Stop("Barnes-Hut against direct summation, measured now", "show quadtree", "benchmark"));
        stops.add(new Stop("Circular buffer: an orbit remembers its last positions", "show circularbuffer"));
        stops.add(new Stop("Hash map: finding one body among hundreds by id", "show hashmap"));
        stops.add(new Stop("Back: pop the stack - the forest is exactly as we left it", "show stack", "dream back"));
        stops.add(new Stop("And again - the stack is empty, the dream goes on", "dream back", "inspect off"));
    }

    /** What each command of the current stop answered (for tests and troubleshooting). */
    public List<String> replies() {
        return replies;
    }

    public boolean active() {
        return index >= 0;
    }

    public int size() {
        return stops.size();
    }

    public int index() {
        return index;
    }

    public List<Stop> stops() {
        return stops;
    }

    /** The status-line text for the current stop. */
    public String caption() {
        if (!active()) {
            return "";
        }
        return "[" + (index + 1) + "/" + stops.size() + "] " + stops.get(index).caption
            + (index + 1 < stops.size() ? "   (Enter: next)" : "   (end - 'presentation stop')");
    }

    public String start() {
        engine.simulation().setPaused(false);
        engine.simulation().setSpeed(1.0);
        engine.rebuild(Config.DEMO_SEED, lucid.world.Worlds.SKY);
        index = 0;
        run();
        return caption();
    }

    public String next() {
        if (!active()) {
            return "no presentation is running - 'presentation start'";
        }
        if (index + 1 >= stops.size()) {
            return caption();
        }
        index++;
        run();
        return caption();
    }

    public String previous() {
        if (!active()) {
            return "no presentation is running - 'presentation start'";
        }
        if (index > 0) {
            index--;
            run();
        }
        return caption();
    }

    public String stop() {
        if (!active()) {
            return "no presentation is running";
        }
        index = -1;
        return "presentation ended - the dream continues";
    }

    private void run() {
        replies.clear();
        for (String line : stops.get(index).commands) {
            replies.add(line + " => " + engine.commands().execute(line));
        }
    }
}
