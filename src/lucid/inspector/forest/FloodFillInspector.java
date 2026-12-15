package lucid.inspector.forest;

import java.util.List;
import java.util.Locale;
import lucid.algorithms.FloodFill;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Lab;
import lucid.inspector.Overlay;
import lucid.rendering.Palette;
import lucid.structures.IntQueue;
import lucid.world.forest.Creature;
import lucid.world.forest.ForestPalette;
import lucid.world.forest.SilentForest;

/**
 * Flood fill. Shows one body of water as the fill that discovered it: its
 * seed cell and the cells in the order the fill reached them. Left alone,
 * the overlay replays the order recorded when the dream was generated; in
 * the laboratory a fresh {@link FloodFill} runs from the same seed over the
 * same water mask, one cell per step, with its frontier visible.
 */
public final class FloodFillInspector implements ConceptInspector {
    private final SilentForest world;
    private int selected;
    private boolean labOn;
    private FloodFill labFill;

    private final Lab lab = new Lab() {
        @Override
        public void reset() {
            labFill = new FloodFill(world.grid.water);
            FloodFill.Region r = region();
            labFill.begin(r.seedCol, r.seedRow);
        }

        @Override
        public boolean step() {
            if (labFill == null) {
                reset();
            }
            return labFill.step();
        }

        @Override
        public boolean finished() {
            return labFill != null && labFill.finished();
        }

        @Override
        public long operations() {
            return labFill == null ? 0 : labFill.processed();
        }

        @Override
        public String status() {
            if (labFill == null || labFill.current() == null) {
                return "flood fill: not started";
            }
            if (labFill.finished()) {
                return "flood fill: queue empty - region of " + labFill.current().size + " connected cells";
            }
            return "flood fill: filled [" + labFill.lastRow() + "][" + labFill.lastCol() + "], "
                + labFill.current().size + " cells so far, " + labFill.frontier().size() + " waiting";
        }
    };

    public FloodFillInspector(SilentForest world) {
        this.world = world;
        // Start on the largest body of water (the river).
        for (int i = 0; i < world.waters.size(); i++) {
            if (world.waters.get(i).region.size > world.waters.get(selected).region.size) {
                selected = i;
            }
        }
    }

    @Override
    public Concept concept() {
        return Concept.FLOODFILL;
    }

    @Override
    public Lab lab() {
        return world.waters.isEmpty() ? null : lab;
    }

    @Override
    public void labMode(boolean on) {
        labOn = on && !world.waters.isEmpty();
        if (labOn) {
            lab.reset();
        }
    }

    private FloodFill.Region region() {
        return world.waters.get(selected).region;
    }

    /** Cells shown when the laboratory is off: the recorded fill order replayed on a loop. */
    private int revealed(FloodFill.Region r) {
        double rate = Math.max(8, r.size / 6.0);
        int cycle = r.size + (int) (rate * 3);
        return Math.min(r.size, (int) (world.time() * rate) % Math.max(1, cycle));
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        if (world.waters.isEmpty()) {
            return;
        }
        SilentForest.WaterBody body = world.waters.get(selected);
        FloodFill.Region r = body.region;
        int ax = Math.max(0, Math.min(world.width - 1, (int) r.centreCol()));
        int ay = ForestInspectors.screenY(world, (int) Math.round(r.centreRow()));
        if (!world.grid.water[(int) Math.round(r.centreRow())][ax]) {
            ax = r.seedCol;
            ay = ForestInspectors.screenY(world, r.seedRow);
        }
        o.label(Concept.FLOODFILL, ax, ay, focused
            ? "FLOOD FILL  " + body.kind() + ": " + r.size + " connected cells" : "FLOOD FILL");
        if (!focused) {
            return;
        }
        if (labOn && labFill != null) {
            for (int row = 0; row < labFill.rows; row++) {
                for (int col = 0; col < labFill.cols; col++) {
                    if (labFill.order[row][col] >= 0) {
                        o.highlight(col, ForestInspectors.screenY(world, row), ForestPalette.UI_REGION);
                    }
                }
            }
            IntQueue frontier = labFill.frontier();
            for (int i = 0; i < frontier.size(); i++) {
                int cell = frontier.get(i);
                o.highlight(cell % labFill.cols, ForestInspectors.screenY(world, cell / labFill.cols),
                    ForestPalette.UI_FRONTIER);
            }
        } else {
            FloodFill fill = world.waterFill;
            int shown = revealed(r);
            for (int row = r.minRow; row <= r.maxRow; row++) {
                for (int col = r.minCol; col <= r.maxCol; col++) {
                    if (fill.label[row][col] == r.id && fill.order[row][col] < shown) {
                        o.highlight(col, ForestInspectors.screenY(world, row),
                            fill.order[row][col] >= shown - 6 ? ForestPalette.UI_FRONTIER : ForestPalette.UI_REGION);
                    }
                }
            }
        }
        o.text(r.seedCol, ForestInspectors.screenY(world, r.seedRow), "S", Palette.UI_BG, Palette.UI_ACCENT);
    }

    @Override
    public void describe(List<String> lines) {
        lines.add("#FLOOD FILL INSPECTOR");
        if (world.waters.isEmpty()) {
            lines.add("~this forest has no water");
            return;
        }
        SilentForest.WaterBody body = world.waters.get(selected);
        FloodFill.Region r = body.region;
        lines.add("Region " + (selected + 1) + " of " + world.waters.size() + ": " + body.kind() + "   ('next')");
        lines.add("Seed cell S     grid[" + r.seedRow + "][" + r.seedCol + "]");
        lines.add("Size            " + r.size + " connected cells");
        lines.add("Rows " + r.minRow + ".." + r.maxRow + "   cols " + r.minCol + ".." + r.maxCol);
        lines.add(body.river ? "Touches back and front edge: RIVER" : "Enclosed basin: POND");
        lines.add(body.river ? "  so it is drawn flowing" : "  so it is drawn still, glowing");
        if (labOn && labFill != null && labFill.current() != null) {
            lines.add("Lab: filled     " + labFill.current().size + " of " + r.size);
            lines.add("Lab: frontier   " + labFill.frontier().size() + " cells in the queue");
        } else {
            lines.add("Replaying       " + revealed(r) + " of " + r.size + " (fill order)");
        }
        lines.add("");
        lines.add("#All regions found");
        StringBuilder sb = new StringBuilder();
        for (SilentForest.WaterBody w : world.waters) {
            sb.append(w.kind()).append(' ').append(w.region.size).append("  ");
        }
        lines.add(sb.toString().trim());
        lines.add("Cells processed " + world.waterFill.processed() + " = all water cells");
        lines.add("");
        lines.add("~Flood fill finds CONNECTED regions");
        lines.add("~(queue frontier, 4 neighbours). Which");
        lines.add("~cells are water was decided before,");
        lines.add("~by terrain rules: river bed + basins.");
    }

    @Override
    public boolean explain(List<String> lines) {
        if (world.waters.isEmpty()) {
            return false;
        }
        SilentForest.WaterBody body = world.waters.get(selected);
        FloodFill.Region r = body.region;
        lines.add("#FLOOD FILL  ->  the " + body.kind() + " (region " + (selected + 1) + " of " + world.waters.size()
            + ")");
        lines.add("At generation, flood fill queued seed S [" + r.seedRow + "][" + r.seedCol + "], then kept"
            + " dequeuing a cell and queuing its unlabelled water neighbours (4 directions).");
        lines.add("The queue emptied after " + r.size + " connected cells (rows " + r.minRow + "-" + r.maxRow
            + ", cols " + r.minCol + "-" + r.maxCol + "); each got label " + r.id + " in waterRegion.");
        if (body.river) {
            lines.add("It reaches the back and front edges, so it is a river. Its cells never move: each frame the"
                + " painter draws crests flowing toward you at about 1.4 rows/s.");
        } else {
            int heading = 0;
            for (Creature c : world.creatures) {
                if (c.state == Creature.State.SEEK && c.goalPoi >= 0 && c.goalPoi < world.pois.size()
                    && world.pois.get(c.goalPoi).kind == SilentForest.Poi.POND
                    && world.pois.get(c.goalPoi).index == selected) {
                    heading++;
                }
            }
            lines.add("It does not span back to front, so it is a pond: drawn still, with a glow and a ripple"
                + " ring. " + (heading == 0 ? "No creature is heading to its shore now." : heading
                    + (heading == 1 ? " creature is" : " creatures are") + " heading to its shore now."));
        }
        if (labOn && labFill != null && labFill.current() != null) {
            lines.add("~Lab: a fresh FloodFill from S has filled " + labFill.current().size + " of " + r.size
                + "; " + labFill.frontier().size() + " wait in its queue.");
        } else {
            lines.add(String.format(Locale.ROOT, "~The overlay replays the fill order: %d of %d cells, about %.0f"
                + " a second, looping.", revealed(r), r.size, Math.max(8, r.size / 6.0)));
        }
        return true;
    }

    @Override
    public String next() {
        if (world.waters.isEmpty()) {
            return null;
        }
        selected = (selected + 1) % world.waters.size();
        if (labOn) {
            lab.reset();
        }
        SilentForest.WaterBody body = world.waters.get(selected);
        return "region " + (selected + 1) + " of " + world.waters.size() + ": " + body.kind() + ", "
            + body.region.size + " cells";
    }
}
