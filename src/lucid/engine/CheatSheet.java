package lucid.engine;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The DSA cheat sheet, shown inside LUCID by {@code show commands} (also
 * {@code commands}, {@code cheatsheet}, {@code help commands}). It is the
 * terminal version of DSA_CHEATSHEET.md: which structure lives in which dream,
 * what it does to the picture, and what to type to see it.
 *
 * Each page fits the help panel (56 characters a line) and is short enough for
 * an 80 x 24 terminal. Enter turns the page; any other command closes it.
 */
public final class CheatSheet {

    private CheatSheet() {
    }

    private static final List<List<String>> PAGES = Collections.unmodifiableList(Arrays.asList(
        Arrays.asList(
            "#DSA cheat sheet - where each structure lives",
            "~                      S  F  V   S=sky F=forest V=void",
            "2D matrix             *  *  *   show matrix",
            "Linked list           *  *  *   show particles",
            "Tree                  *  *      show tree",
            "Recursion             *  *      demo recursion",
            "Queue + BFS              *      demo bfs",
            "Stack + DFS              *      demo dfs",
            "Flood fill               *      demo floodfill",
            "Priority queue (heap) *  *  *   demo events",
            "Spatial hash          *  *      show spatial",
            "Boids (flocking)      *         show boids",
            "Quadtree + Barnes-Hut       *   demo quadtree",
            "Circular buffer             *   show circularbuffer",
            "Hash map                    *   show hashmap",
            "Dream graph + BFS     *  *  *   show graph",
            "Stack (dream history) *  *  *   show stack"),
        Arrays.asList(
            "#The Forgotten Sky  (world sky)",
            "",
            "2D matrix       the picture is grids of cells; the lake",
            "                is the sky matrix mirrored, with waves",
            "Linked list     every mote of dust, fog and meteor is a",
            "                node; dead ones unlink in O(1)",
            "Tree            island > temple > columns: move the",
            "                island node and the whole temple follows",
            "Recursion       midpoint displacement builds mountains",
            "Boids           separation + alignment + cohesion steer",
            "                each bird; the flock shape emerges",
            "Spatial hash    a bird checks nearby buckets only,",
            "                not every bird",
            "Priority queue  meteor, fog, wind, portal and light",
            "                events come out soonest-first"),
        Arrays.asList(
            "#The Silent Forest  (world forest)",
            "",
            "Tree            every tree is real branch nodes",
            "Recursion       grow() builds them; pose() sways each",
            "                branch, deeper ones further",
            "2D matrix       the floor grid: walkable, blocked, water",
            "Queue + BFS     a creature's shortest path to a goal;",
            "                it walks the parent chain back",
            "Stack + DFS     deep-first exploration; finds which",
            "                floor areas connect",
            "Flood fill      labels connected water: river vs ponds",
            "Spatial hash    fireflies keep apart from each other",
            "Linked list     the fireflies themselves",
            "Priority queue  fireflies, fog, wind, migration ..."),
        Arrays.asList(
            "#The Cosmic Void  (world void)",
            "",
            "Quadtree        space split into squares until each",
            "                holds one body; rebuilt every step",
            "Barnes-Hut      a far group pulls as one mass: about",
            "                O(n log n) instead of O(n^2) pairs",
            "Circular buffer each trail is the last 96 positions;",
            "                the newest overwrites the oldest",
            "Hash map        'body 2' finds a body by id in O(1)",
            "2D matrix       body density per cell lights the disc",
            "Linked list     dust motes and meteor sparks",
            "",
            "#The dream network  (every dream)",
            "Graph           dreams = vertices, portals = edges",
            "BFS             'world void' takes the fewest portals",
            "Stack           'dream back' pops the dream you left"),
        Arrays.asList(
            "#Commands - inspector and laboratory",
            "",
            "inspect               number every structure on screen",
            "<number>              explain that label, live",
            "explain <concept>     the same by name; explain off",
            "show <concept>        only that concept",
            "next                  next bird / creature / body",
            "inspect off           back to the clean scene",
            "",
            "demo <concept>        run the algorithm step by step",
            "Enter / lab step 50   one / fifty operations",
            "lab pause | run | reset | speed 5 | off",
            "",
            "stats                 live fps, timings and counts"),
        Arrays.asList(
            "#Commands - dreams, events and time",
            "",
            "world sky|forest|void travel along the BFS route",
            "dream route void      show the route, do not travel",
            "dream back            pop the history stack",
            "portal list / enter   this dream's portals",
            "event meteor          an event through the heap",
            "benchmark             void: Barnes-Hut vs all pairs",
            "body 2 / body next    void: hash map lookup",
            "creature next         forest: follow another creature",
            "",
            "pause | resume | step | speed 0.25 ... 4",
            "seed 42 | demo        new world | demo seed",
            "presentation start    guided 23-stop walk",
            "help                  the full command list")));

    /** Number of pages. */
    public static int pages() {
        return PAGES.size();
    }

    /** Page {@code index} (0-based) with its footer line. */
    public static List<String> page(int index) {
        List<String> body = PAGES.get(index);
        String footer = index < PAGES.size() - 1
            ? "~page " + (index + 1) + " of " + PAGES.size() + "  -  Enter: next page, any command closes"
            : "~page " + PAGES.size() + " of " + PAGES.size() + "  -  Enter closes";
        java.util.ArrayList<String> lines = new java.util.ArrayList<>(body);
        lines.add("");
        lines.add(footer);
        return lines;
    }
}
