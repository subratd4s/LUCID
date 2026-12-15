package lucid.inspector;

import java.util.List;
import lucid.rendering.Palette;
import lucid.universe.DreamGraph;
import lucid.universe.Universe;
import lucid.world.Gate;
import lucid.world.Worlds;

/**
 * Graph. Shows the dream network as it is actually stored: one adjacency
 * list per dream, open and sealed edges, where the dreamer is and has been,
 * and a breadth-first search for the route to another dream.
 */
public final class DreamGraphInspector implements ConceptInspector {
    private final Universe universe;
    private DreamGraph.GraphSearch search;
    private final Lab lab = new Lab() {
        @Override
        public void reset() {
            search = new DreamGraph.GraphSearch(universe.graph, universe.currentIndex(), farthest());
        }

        @Override
        public boolean step() {
            if (search == null) {
                reset();
            }
            return search.step();
        }

        @Override
        public boolean finished() {
            return search != null && search.finished();
        }

        @Override
        public long operations() {
            return search == null ? 0 : search.operations();
        }

        @Override
        public String status() {
            if (search == null) {
                return "not started";
            }
            StringBuilder sb = new StringBuilder("queue [");
            for (int i = 0; i < search.frontier.size(); i++) {
                sb.append(i == 0 ? "" : " ").append(shortName(search.frontier.get(i)));
            }
            sb.append("]");
            if (search.found()) {
                sb.append("  found ").append(shortName(search.to));
            }
            return sb.toString();
        }
    };

    public DreamGraphInspector(Universe universe) {
        this.universe = universe;
    }

    @Override
    public Concept concept() {
        return Concept.GRAPH;
    }

    private String shortName(int v) {
        return Worlds.shortName(universe.graph.id(v));
    }

    /** The dream that is the most portals away: the natural target for a demonstration search. */
    private int farthest() {
        DreamGraph g = universe.graph;
        int best = universe.currentIndex();
        int bestLength = 0;
        for (int v = 0; v < g.vertexCount(); v++) {
            int[] path = g.shortestPath(universe.currentIndex(), v);
            if (path != null && path.length > bestLength) {
                bestLength = path.length;
                best = v;
            }
        }
        return best;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        List<Gate> gates = universe.current().gates();
        if (gates.isEmpty()) {
            return;
        }
        Gate first = gates.get(0);
        for (Gate g : gates) {
            if (!g.locked) {
                first = g;
                break;
            }
        }
        o.label(Concept.GRAPH, (int) Math.round(first.x), (int) Math.round(first.y) - 1,
            focused ? "DREAM GRAPH  edge to " + Worlds.title(first.target) : "DREAM GRAPH");
        if (!focused) {
            return;
        }
        // Every other portal of this dream is an edge too: name where it leads.
        for (Gate g : gates) {
            if (g == first || (Math.abs(g.x - first.x) < 2 && Math.abs(g.y - first.y) < 2)) {
                continue;
            }
            String text = (g.locked ? "sealed: " : "edge: ") + Worlds.shortName(g.target);
            int x = (int) Math.round(g.x) - text.length() / 2;
            o.text(x, (int) Math.round(g.y) + 3, text, g.locked ? Palette.UI_DIM : Palette.UI_HILITE, Palette.UI_BG);
        }
    }

    @Override
    public void describe(List<String> lines) {
        DreamGraph g = universe.graph;
        lines.add("#DREAM GRAPH INSPECTOR");
        lines.add("Vertices " + g.vertexCount() + "   edges " + g.edgeCount() + "   (adjacency lists)");
        lines.add("");
        for (int v = 0; v < g.vertexCount(); v++) {
            String mark = v == universe.currentIndex() ? "●" : (universe.discovered(v) ? "○" : "·");
            StringBuilder sb = new StringBuilder();
            sb.append(mark).append(' ').append(String.format("%-7s", shortName(v))).append("→");
            for (DreamGraph.Edge e = g.edges(v); e != null; e = e.next) {
                sb.append(' ').append(e.locked ? "(" + shortName(e.to) + ")" : shortName(e.to));
            }
            lines.add((v == universe.currentIndex() ? "#" : "") + sb);
        }
        lines.add("~● here  ○ visited  · unknown  (x) sealed");
        lines.add("");
        if (search != null) {
            lines.add("#BFS from " + shortName(search.from) + " to " + shortName(search.to));
            StringBuilder order = new StringBuilder("Expanded      ");
            for (int i = 0; i < search.expandedCount; i++) {
                order.append(shortName(search.expanded[i])).append(' ');
            }
            lines.add(order.toString().trim());
            StringBuilder frontier = new StringBuilder("Queue         ");
            for (int i = 0; i < search.frontier.size(); i++) {
                frontier.append(shortName(search.frontier.get(i))).append(' ');
            }
            lines.add(frontier.toString().trim());
            lines.add("Route         " + routeText(search.path()));
        } else if (universe.lastRoute() != null) {
            lines.add("#Last route (BFS, fewest portals)");
            lines.add(routeText(universe.lastRoute()));
        } else {
            lines.add("~'dream route void' runs a BFS;");
            lines.add("~'demo graph' steps through it.");
        }
        lines.add("~BFS O(V + E). The forest's grid shows");
        lines.add("~the same search on thousands of cells.");
    }

    @Override
    public boolean explain(List<String> lines) {
        List<Gate> gates = universe.current().gates();
        if (gates.isEmpty()) {
            return false;
        }
        Gate gate = gates.get(0);
        for (Gate g : gates) {
            if (!g.locked) {
                gate = g;
                break;
            }
        }
        DreamGraph g = universe.graph;
        int here = universe.currentIndex();
        StringBuilder adj = new StringBuilder();
        for (DreamGraph.Edge e = g.edges(here); e != null; e = e.next) {
            adj.append(adj.length() == 0 ? "" : ", ").append(shortName(e.to)).append(e.locked ? " (sealed)" : "");
        }
        lines.add("#DREAM GRAPH  ->  the " + gate.name + " (an edge)");
        lines.add("Each dream is a vertex and each portal an edge. This portal is the edge "
            + shortName(here) + " - " + Worlds.shortName(gate.target) + ".");
        lines.add("This dream's adjacency list: " + adj + ". " + g.vertexCount() + " vertices, " + g.edgeCount()
            + " edges in all.");
        int far = farthest();
        lines.add("BFS from here to the farthest dream: " + routeText(g.shortestPath(here, far)) + ".");
        lines.add("Entering this portal walks the edge: the current dream is pushed on the history stack and "
            + Worlds.title(gate.target) + " becomes the current vertex.");
        lines.add("~A sealed edge exists in the list but BFS may not cross it until a rift event opens it.");
        return true;
    }

    private String routeText(int[] path) {
        if (path == null) {
            return "none (not reached)";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < path.length; i++) {
            sb.append(i == 0 ? "" : " → ").append(shortName(path[i]));
        }
        return sb + "  (" + (path.length - 1) + " portal" + (path.length == 2 ? "" : "s") + ")";
    }

    @Override
    public Lab lab() {
        return lab;
    }

    @Override
    public void labMode(boolean on) {
        if (!on) {
            search = null;
        }
    }
}
