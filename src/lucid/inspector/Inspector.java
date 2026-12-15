package lucid.inspector;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import lucid.rendering.Layer;
import lucid.rendering.Palette;

/**
 * DSA Inspector Mode. Decides which concepts are shown, lays out their arrow
 * labels so they do not collide, and draws the side panels.
 *
 * Immersive Mode is simply "no concept active": {@link #render} then draws
 * nothing at all and the UI layer stays empty.
 *
 * Three levels of inspection:
 *
 *   1. inspect            every main concept of this dream gets an arrow label
 *   2. inspect boids      focuses one concept: detailed overlay + panel
 *   3. demo bfs           the algorithm laboratory: the concept's algorithm is
 *                         run one operation at a time (lab step / run / pause /
 *                         reset / speed)
 *
 *   inspect off           back to Immersive Mode
 */
public final class Inspector {
    private List<ConceptInspector> inspectors = new ArrayList<>();
    private final EnumSet<Concept> active = EnumSet.noneOf(Concept.class);
    private Concept focus;
    private boolean panelOnLeft;

    // Explanation box: the concept whose labelled element is being explained, live.
    private Concept explained;
    private final List<String> explainLines = new ArrayList<>();
    private boolean explainOk;

    private boolean helpVisible;
    private List<String> helpLines = new ArrayList<>();
    private boolean statsVisible;
    private List<String> statsLines = new ArrayList<>();

    private final Map<Concept, Integer> lastPlacement = new EnumMap<>(Concept.class);
    private final List<int[]> occupied = new ArrayList<>();
    private final List<String> panelLines = new ArrayList<>();
    private int labelsDrawn;

    // Algorithm laboratory
    private Concept labConcept;
    private boolean labRunning;
    private double labRate = 30;
    private double labAccumulator;

    /** Installs the inspectors of a (new) world, keeping the user's current selection. */
    public void setInspectors(List<ConceptInspector> list) {
        labOff();
        this.inspectors = list;
        // Concepts the new dream does not have are dropped from the selection.
        active.removeIf(c -> find(c) == null);
        if (focus != null && find(focus) == null) {
            focus = null;
        }
        if (explained != null && find(explained) == null) {
            explained = null;
        }
        lastPlacement.clear();
    }

    /** The concepts the current dream offers, in display order. */
    public List<Concept> available() {
        List<Concept> list = new ArrayList<>();
        for (ConceptInspector i : inspectors) {
            list.add(i.concept());
        }
        return list;
    }

    public boolean isImmersive() {
        return active.isEmpty() && !helpVisible && !statsVisible;
    }

    public boolean isActive(Concept c) {
        return active.contains(c);
    }

    public Concept focus() {
        return focus;
    }

    public EnumSet<Concept> active() {
        return active;
    }

    public int labelsDrawn() {
        return labelsDrawn;
    }

    public String showAll() {
        labOff();
        active.clear();
        for (ConceptInspector i : inspectors) {
            if (i.overview()) {
                active.add(i.concept());
            }
        }
        focus = null;
        return "inspector: this dream's concepts - 'inspect <name>' for detail, 'inspect off' to hide";
    }

    public String off() {
        labOff();
        active.clear();
        focus = null;
        explained = null;
        return "immersive mode";
    }

    /** Toggles one concept. Turning it on also focuses it. */
    public String toggle(Concept c) {
        if (find(c) == null) {
            return c.command + " is not used by this dream - see " + c.home;
        }
        if (active.contains(c) && focus == c) {
            labOff();
            active.remove(c);
            focus = null;
            return "inspector: " + c.label.toLowerCase() + " hidden";
        }
        if (labConcept != c) {
            labOff();
        }
        active.add(c);
        focus = c;
        return "inspector: " + c.label.toLowerCase();
    }

    /** Shows exactly one concept, focused, hiding the others. */
    public String only(Concept c) {
        if (find(c) == null) {
            return c.command + " is not used by this dream - see " + c.home;
        }
        if (labConcept != c) {
            labOff();
        }
        active.clear();
        active.add(c);
        focus = c;
        return "inspector: " + c.label.toLowerCase();
    }

    // ---------------------------------------------------- algorithm laboratory

    /** Opens the laboratory for a concept: focuses it, restarts its algorithm and lets it run. */
    public String demo(Concept c) {
        ConceptInspector i = find(c);
        if (i == null) {
            return c.command + " is not used by this dream - see " + c.home;
        }
        Lab lab = i.lab();
        if (lab == null) {
            only(c);
            return c.command + " has no step-by-step laboratory; showing its inspector";
        }
        only(c);
        labConcept = c;
        i.labMode(true);
        lab.reset();
        labRunning = true;
        labAccumulator = 0;
        return "laboratory: " + c.label.toLowerCase() + " - lab pause | step | run | reset | speed <n> | off";
    }

    private Lab activeLab() {
        ConceptInspector i = labConcept == null ? null : find(labConcept);
        return i == null ? null : i.lab();
    }

    public boolean labActive() {
        return activeLab() != null;
    }

    public Concept labConcept() {
        return labConcept;
    }

    public boolean labRunning() {
        return labRunning;
    }

    /** True when a lab is open and its algorithm has run to the end. */
    public boolean labFinished() {
        Lab lab = activeLab();
        return lab != null && lab.finished();
    }

    public double labRate() {
        return labRate;
    }

    public String labStep(int n) {
        Lab lab = activeLab();
        if (lab == null) {
            return "no laboratory is open - try 'demo bfs' or 'demo recursion'";
        }
        labRunning = false;
        int done = 0;
        while (done < n && lab.step()) {
            done++;
        }
        return "lab: " + lab.status();
    }

    public String labRun() {
        Lab lab = activeLab();
        if (lab == null) {
            return "no laboratory is open - try 'demo bfs' or 'demo recursion'";
        }
        if (lab.finished()) {
            lab.reset();
        }
        labRunning = true;
        return "lab running at " + labRate + " operations per second";
    }

    public String labPause() {
        if (activeLab() == null) {
            return "no laboratory is open";
        }
        labRunning = false;
        return "lab paused - 'lab step' (or just Enter) performs one operation";
    }

    public String labReset() {
        Lab lab = activeLab();
        if (lab == null) {
            return "no laboratory is open";
        }
        lab.reset();
        labRunning = false;
        return "lab reset - 'lab step' or 'lab run'";
    }

    public String labSpeed(double perSecond) {
        if (!(perSecond >= 0.5 && perSecond <= 2000)) {
            return "lab speed must be between 0.5 and 2000 operations per second";
        }
        labRate = perSecond;
        return "lab speed " + perSecond + " operations per second";
    }

    public String labOff() {
        if (labConcept != null) {
            ConceptInspector i = find(labConcept);
            if (i != null) {
                i.labMode(false);
            }
        }
        boolean was = labConcept != null;
        labConcept = null;
        labRunning = false;
        return was ? "laboratory closed" : "no laboratory is open";
    }

    /** Advances a running laboratory in real time, independently of the dream's own clock. */
    public void update(double realSeconds) {
        Lab lab = activeLab();
        if (lab == null || !labRunning) {
            return;
        }
        labAccumulator += realSeconds * labRate;
        int budget = 4000;
        while (labAccumulator >= 1 && budget-- > 0) {
            labAccumulator -= 1;
            if (!lab.step()) {
                labRunning = false;
                labAccumulator = 0;
                break;
            }
        }
    }

    // ------------------------------------------------------------- explanations

    /** The number shown on a concept's label in this dream (1-based), or 0 if the dream does not have it. */
    public int numberOf(Concept c) {
        for (int i = 0; i < inspectors.size(); i++) {
            if (inspectors.get(i).concept() == c) {
                return i + 1;
            }
        }
        return 0;
    }

    public Concept explained() {
        return explained;
    }

    /** True if the last drawn explanation came from live data (false: the element could not be explained). */
    public boolean explanationAvailable() {
        return explainOk;
    }

    /** The lines of the explanation box as last drawn (before wrapping). */
    public List<String> explanation() {
        return explainLines;
    }

    /** Opens (or, if it is already open, closes) the live explanation of label number n. */
    public String explainNumber(int n) {
        if (n < 1 || n > inspectors.size()) {
            return inspectors.isEmpty() ? "this dream has no labels"
                : "no label " + n + " here - this dream's labels are 1 to " + inspectors.size()
                    + " ('inspect' shows them)";
        }
        Concept c = inspectors.get(n - 1).concept();
        if (c == explained) {
            return explainOff();
        }
        return explain(c);
    }

    /** Opens the live explanation box for the element a concept's label points at. */
    public String explain(Concept c) {
        if (find(c) == null) {
            return c.command + " is not used by this dream - see " + c.home;
        }
        active.add(c);
        explained = c;
        return "explaining " + numberOf(c) + " " + c.label.toLowerCase()
            + " live - 'next' picks another element, type " + numberOf(c) + " again to close";
    }

    public String explainOff() {
        boolean was = explained != null;
        explained = null;
        return was ? "explanation closed" : "no explanation is open";
    }

    /** Forwards "next" to the focused concept (for example: follow the next bird). */
    public String next() {
        Concept target = focus != null ? focus : explained;
        ConceptInspector i = target == null ? null : find(target);
        String message = i == null ? null : i.next();
        return message != null ? message : "nothing to select here - focus a concept with 'inspect <name>' first";
    }

    public void setHelp(boolean visible, List<String> lines) {
        helpVisible = visible;
        helpLines = lines;
    }

    public boolean helpVisible() {
        return helpVisible;
    }

    public boolean toggleStats() {
        statsVisible = !statsVisible;
        return statsVisible;
    }

    public boolean statsVisible() {
        return statsVisible;
    }

    public void setStatsLines(List<String> lines) {
        statsLines = lines;
    }

    private ConceptInspector find(Concept c) {
        for (ConceptInspector i : inspectors) {
            if (i.concept() == c) {
                return i;
            }
        }
        return null;
    }

    /** Draws everything the inspector currently shows onto the (already cleared) UI layer. */
    public void render(Layer ui) {
        labelsDrawn = 0;
        if (isImmersive()) {
            return;
        }
        Overlay overlay = new Overlay(ui);
        occupied.clear();
        if (explained != null && !active.contains(explained)) {
            explained = null; // its concept was hidden, so there is no label to explain
        }

        // 1. Each active concept draws its highlights and requests a label.
        Overlay.Label focusLabel = null;
        for (ConceptInspector i : inspectors) {
            if (!active.contains(i.concept())) {
                continue;
            }
            int before = overlay.labels.size();
            // An explained concept is drawn in full detail too: its box refers to those highlights.
            i.annotate(overlay, i.concept() == focus || i.concept() == explained);
            if (i.concept() == focus && overlay.labels.size() > before) {
                focusLabel = overlay.labels.get(before);
            }
        }

        // 2. Panels are drawn over the highlights and reserve their space.
        if (statsVisible) {
            occupied.add(drawPanel(ui, 1, 1, statsLines, 34));
        }
        ConceptInspector focused = focus == null ? null : find(focus);
        if (focused != null) {
            panelLines.clear();
            focused.describe(panelLines);
            Lab lab = focus == labConcept ? focused.lab() : null;
            if (lab != null) {
                panelLines.add("");
                panelLines.add("#LABORATORY  " + (lab.finished() ? "finished" : labRunning
                    ? "running " + trim(labRate) + "/s" : "paused"));
                panelLines.add("Operations     " + lab.operations());
                panelLines.add(lab.status());
            }
            int w = panelWidth(panelLines, 46);
            // Keep the panel on the opposite side from the thing it describes.
            if (focusLabel != null) {
                if (focusLabel.x > ui.width * 0.56) {
                    panelOnLeft = true;
                } else if (focusLabel.x < ui.width * 0.44) {
                    panelOnLeft = false;
                }
            }
            boolean left = panelOnLeft && !statsVisible;
            occupied.add(drawPanel(ui, left ? 1 : ui.width - w - 1, 1, panelLines, 46));
        }
        if (helpVisible) {
            int w = panelWidth(helpLines, 60);
            int h = Math.min(ui.height - 2, helpLines.size() + 2);
            occupied.add(drawPanel(ui, Math.max(0, (ui.width - w) / 2), Math.max(0, (ui.height - h) / 2),
                helpLines, 60));
        }

        // 3. Labels: the explained one first, then the focused one, so they get the best positions.
        Overlay.Label explainLabel = null;
        if (explained != null) {
            for (Overlay.Label label : overlay.labels) {
                if (label.concept == explained) {
                    explainLabel = label;
                    break;
                }
            }
        }
        if (explainLabel != null) {
            place(ui, explainLabel);
        }
        // The explanation box comes next, so the remaining labels are placed around it instead of under it.
        if (explained != null) {
            drawExplanation(ui, explainLabel);
        }
        if (focusLabel != null && focusLabel != explainLabel) {
            place(ui, focusLabel);
        }
        for (Overlay.Label label : overlay.labels) {
            if (label != focusLabel && label != explainLabel) {
                place(ui, label);
            }
        }
    }

    private static final int EXPLAIN_WIDTH = 50;

    /** Draws the live explanation of the explained concept's element next to that element. */
    private void drawExplanation(Layer ui, Overlay.Label anchor) {
        ConceptInspector i = find(explained);
        explainLines.clear();
        explainOk = i != null && i.explain(explainLines);
        if (!explainOk) {
            explainLines.clear();
            explainLines.add("#" + numberOf(explained) + " " + explained.label);
            explainLines.add("Nothing to explain at this moment: the element this label points at is not on screen.");
            explainLines.add("~Wait a moment or type 'next'.");
        }
        List<String> wrapped = wrap(explainLines, EXPLAIN_WIDTH - 4);
        int w = Math.min(ui.width, panelWidth(wrapped, EXPLAIN_WIDTH));
        int h = Math.min(ui.height, wrapped.size() + 2);
        int ax = anchor == null ? ui.width / 2 : anchor.x;
        int ay = anchor == null ? ui.height / 2 : anchor.y;

        // Try beside the element (right, then left), then below and above; keep the first free spot.
        int[][] spots = {
            {ax + 4, ay - h / 2}, {ax - 4 - w, ay - h / 2},
            {ax - w / 2, ay + 3}, {ax - w / 2, ay - 3 - h},
            {ax + 4, 1}, {ax - 4 - w, 1}, {ax + 4, ui.height - h}, {ax - 4 - w, ui.height - h}
        };
        int[] chosen = null;
        for (int[] s : spots) {
            int x = Math.max(0, Math.min(ui.width - w, s[0]));
            int y = Math.max(0, Math.min(ui.height - h, s[1]));
            int[] rect = {x, y, x + w - 1, y + h - 1};
            boolean coversElement = ax >= rect[0] - 1 && ax <= rect[2] + 1 && ay >= rect[1] - 1 && ay <= rect[3] + 1;
            if (!coversElement && !collides(rect)) {
                chosen = rect;
                break;
            }
        }
        if (chosen == null) {
            // Everything is crowded: take the side with more room and draw over the other overlays.
            int x = ax < ui.width / 2 ? ui.width - w : 0;
            int y = Math.max(0, Math.min(ui.height - h, ay - h / 2));
            chosen = new int[] {x, y, x + w - 1, y + h - 1};
        }

        if (anchor != null) {
            // A dotted leader from the element to the box, and a bright bracket around the element.
            int ex = ax < chosen[0] ? chosen[0] : (ax > chosen[2] ? chosen[2] : ax);
            int ey = ay < chosen[1] ? chosen[1] : (ay > chosen[3] ? chosen[3] : ay);
            new Overlay(ui).link(ax, ay, ex, ey, '·', Palette.UI_HILITE);
            ui.put(ax - 1, ay, '[', Palette.UI_HILITE);
            ui.put(ax + 1, ay, ']', Palette.UI_HILITE);
        }
        int[] rect = drawPanel(ui, chosen[0], chosen[1], wrapped, EXPLAIN_WIDTH, Palette.UI_HILITE);
        occupied.add(rect);
    }

    /** Word-wraps lines to the given width, keeping each line's '#' or '~' style on its continuation lines. */
    static List<String> wrap(List<String> lines, int width) {
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            String prefix = line.startsWith("#") || line.startsWith("~") ? line.substring(0, 1) : "";
            String body = line.substring(prefix.length());
            if (body.length() <= width) {
                out.add(line);
                continue;
            }
            String indent = "";
            int lead = 0;
            while (lead < body.length() && body.charAt(lead) == ' ') {
                lead++;
            }
            indent = body.substring(0, lead);
            while (body.length() > width) {
                int cut = body.lastIndexOf(' ', width);
                if (cut <= indent.length()) {
                    cut = width;
                }
                out.add(prefix + body.substring(0, cut));
                body = indent + body.substring(cut).trim();
                if (prefix.isEmpty() && (body.startsWith("#") || body.startsWith("~"))) {
                    body = " " + body; // a continuation must not be read as a heading or a note
                }
            }
            out.add(prefix + body);
        }
        return out;
    }

    /**
     * Finds a free spot for "[TEXT]" above or below its anchor, with a stem of
     * 1 to 4 cells, and draws it. The spot used last frame is tried first so
     * labels following moving things do not jitter between positions.
     */
    private void place(Layer ui, Overlay.Label label) {
        if (!ui.inBounds(label.x, label.y)) {
            return;
        }
        int number = numberOf(label.concept);
        String text = "[" + (number > 0 ? number + " " : "") + label.text + "]";
        int len = text.length();
        Integer previous = lastPlacement.get(label.concept);
        for (int attempt = -1; attempt < 8; attempt++) {
            int k = attempt < 0 ? (previous == null ? 0 : previous) : attempt;
            boolean above = k % 2 == 0;
            int stem = 1 + k / 2;
            int arrowY = above ? label.y - 1 : label.y + 1;
            int labelY = above ? label.y - stem - 2 : label.y + stem + 2;
            int labelX = Math.max(0, Math.min(ui.width - len, label.x - len / 2));
            if (labelY < 0 || labelY >= ui.height || arrowY < 0 || arrowY >= ui.height) {
                continue;
            }
            int[] rect = {labelX - 1, Math.min(labelY, arrowY), labelX + len, Math.max(labelY, arrowY)};
            if (collides(rect)) {
                continue;
            }
            ui.text(labelX, labelY, text, Palette.UI_ACCENT, Palette.UI_BG);
            int from = above ? labelY + 1 : arrowY + 1;
            int to = above ? arrowY - 1 : labelY - 1;
            for (int y = from; y <= to; y++) {
                ui.put(label.x, y, '│', Palette.UI_LINK);
            }
            ui.put(label.x, arrowY, above ? '▼' : '▲', Palette.UI_LINK);
            occupied.add(rect);
            lastPlacement.put(label.concept, k);
            labelsDrawn++;
            return;
        }
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private boolean collides(int[] r) {
        for (int[] o : occupied) {
            if (r[0] <= o[2] && r[2] >= o[0] && r[1] <= o[3] && r[3] >= o[1]) {
                return true;
            }
        }
        return false;
    }

    private static int panelWidth(List<String> lines, int max) {
        int w = 20;
        for (String s : lines) {
            w = Math.max(w, s.length() + 4);
        }
        return Math.min(max, w);
    }

    /** Draws a bordered, opaque text panel and returns the rectangle it covers. */
    private static int[] drawPanel(Layer ui, int x, int y, List<String> lines, int maxWidth) {
        return drawPanel(ui, x, y, lines, maxWidth, Palette.UI_BORDER);
    }

    private static int[] drawPanel(Layer ui, int x, int y, List<String> lines, int maxWidth, int border) {
        int w = Math.min(panelWidth(lines, maxWidth), ui.width);
        int rows = Math.min(lines.size(), Math.max(1, ui.height - y - 2));
        int h = rows + 2;
        x = Math.max(0, Math.min(ui.width - w, x));
        int bg = Palette.UI_BG;
        for (int i = 0; i < w; i++) {
            ui.put(x + i, y, i == 0 ? '╭' : (i == w - 1 ? '╮' : '─'), border, bg);
            ui.put(x + i, y + h - 1, i == 0 ? '╰' : (i == w - 1 ? '╯' : '─'), border, bg);
        }
        for (int r = 0; r < rows; r++) {
            String line = lines.get(r);
            int color = Palette.UI_TEXT;
            if (line.startsWith("#")) {
                color = Palette.UI_ACCENT;
                line = line.substring(1);
            } else if (line.startsWith("~")) {
                color = Palette.UI_DIM;
                line = line.substring(1);
            }
            if (line.length() > w - 4) {
                line = line.substring(0, w - 5) + "…";
            }
            ui.put(x, y + 1 + r, '│', border, bg);
            ui.put(x + 1, y + 1 + r, ' ', 0, bg);
            for (int i = 0; i < w - 3; i++) {
                ui.put(x + 2 + i, y + 1 + r, i < line.length() ? line.charAt(i) : ' ', color, bg);
            }
            ui.put(x + w - 1, y + 1 + r, '│', border, bg);
        }
        return new int[] {x, y, x + w - 1, y + h - 1};
    }
}
