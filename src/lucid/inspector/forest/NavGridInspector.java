package lucid.inspector.forest;

import java.util.List;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Overlay;
import lucid.math.MathUtil;
import lucid.rendering.Palette;
import lucid.structures.NavGrid;
import lucid.world.forest.Creature;
import lucid.world.forest.SilentForest;

/**
 * 2D arrays. Shows the forest floor as what it is in memory - a matrix - by
 * writing the terrain code of each cell in a window around a slowly
 * wandering probe cell, and printing every array's value at the probe.
 */
public final class NavGridInspector implements ConceptInspector {
    private static final char[] CODES = {'.', 'T', 'o', '~', '=', 'G'};
    private final SilentForest world;

    public NavGridInspector(SilentForest world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.MATRIX;
    }

    @Override
    public boolean overview() {
        return false;
    }

    private int probeCol() {
        double c = world.width * (0.5 + 0.3 * Math.sin(world.time() * 0.11));
        return MathUtil.clamp((int) c, 6, world.width - 7);
    }

    private int probeRow() {
        double r = world.floorRows * (0.5 + 0.38 * Math.sin(world.time() * 0.17 + 1));
        return MathUtil.clamp((int) r, 0, world.floorRows - 1);
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        NavGrid g = world.grid;
        int col = probeCol();
        int row = probeRow();
        int y = ForestInspectors.screenY(world, row);
        o.label(Concept.MATRIX, col, y, focused
            ? "2D MATRIX  grid[" + row + "][" + col + "] = " + NavGrid.terrainName(g.terrain[row][col])
            : "2D MATRIX");
        if (!focused) {
            return;
        }
        // A window of the matrix, written as its terrain codes.
        for (int r = row - 2; r <= row + 2; r++) {
            for (int c = col - 6; c <= col + 6; c++) {
                if (!g.inBounds(c, r)) {
                    continue;
                }
                boolean probe = r == row && c == col;
                int fg = probe ? Palette.UI_BG : (g.blocked[r][c] ? Palette.UI_DIM : Palette.UI_TEXT);
                if (g.water[r][c] && !probe) {
                    fg = Palette.UI_HILITE;
                }
                o.text(c, ForestInspectors.screenY(world, r), String.valueOf(CODES[g.terrain[r][c]]), fg,
                    probe ? Palette.UI_ACCENT : Palette.UI_BG);
            }
        }
    }

    @Override
    public boolean explain(List<String> lines) {
        NavGrid g = world.grid;
        int col = probeCol();
        int row = probeRow();
        int cell = g.index(col, row);
        byte type = g.terrain[row][col];
        lines.add("#2D MATRIX  ->  cell grid[" + row + "][" + col + "]");
        lines.add("The floor is " + g.rows + " x " + g.cols + " arrays, one entry per screen cell. Its id, " + row
            + " x " + g.cols + " + " + col + " = " + cell + ", is what BFS queues and DFS stacks store.");
        String what;
        switch (type) {
            case NavGrid.TREE:
            case NavGrid.ROCK:
                what = "so blocked[r][c] is true: BFS never enqueues it and creatures walk around it.";
                break;
            case NavGrid.WATER:
                int id = g.waterRegion[row][col];
                what = "not walkable; flood fill gave it waterRegion " + id + " (the "
                    + (id >= 0 && id < world.waters.size() ? world.waters.get(id).kind() : "water") + ").";
                break;
            case NavGrid.FORD:
                what = "water you can cross: walkable, and creatures slow to 60% on it.";
                break;
            case NavGrid.GATE:
                what = "part of a portal, so blocked: creatures stop on the open cell in front.";
                break;
            default:
                what = g.blocked[row][col] ? "but blocked[r][c] is true, so creatures cannot stand here."
                    : "so creatures may stand here; region[r][c] = " + g.region[row][col]
                        + (g.region[row][col] == world.mainRegion ? ", the main region DFS labelled." : ".");
                break;
        }
        lines.add("terrain[" + row + "][" + col + "] = " + NavGrid.terrainName(type) + " ('" + CODES[type] + "'), "
            + what);
        StringBuilder open = new StringBuilder();
        String[] names = {"up", "right", "down", "left"};
        int count = 0;
        for (int dir = 0; dir < NavGrid.DIRECTIONS; dir++) {
            if (g.neighbour(cell, dir) >= 0) {
                open.append(count++ == 0 ? "" : ", ").append(names[dir]);
            }
        }
        lines.add("Open neighbours for a search: " + (count == 0 ? "none." : count == 4 ? "all four." : open + "."));
        for (Creature c : world.creatures) {
            if (c.cell == cell || c.nextCell == cell) {
                lines.add("Creature " + c.id + (c.cell == cell && !c.moving() ? " stands on this cell now."
                    : " is crossing this cell now."));
                break;
            }
        }
        lines.add("~Nothing in the matrix moves; the probe glides over it on slow sine waves. Each lookup is O(1).");
        return true;
    }

    @Override
    public void describe(List<String> lines) {
        NavGrid g = world.grid;
        int col = probeCol();
        int row = probeRow();
        int cell = g.index(col, row);
        lines.add("#2D MATRIX INSPECTOR");
        lines.add("Navigation grid   " + g.rows + " rows x " + g.cols + " cols");
        lines.add("                  = " + g.cellCount() + " cells");
        lines.add("Walkable " + g.walkableCount() + "   water " + g.waterCount());
        lines.add("");
        lines.add("#Probe: grid[" + row + "][" + col + "]");
        lines.add("terrain[r][c]      " + NavGrid.terrainName(g.terrain[row][col]));
        lines.add("blocked[r][c]      " + g.blocked[row][col]);
        lines.add("water[r][c]        " + g.water[row][col]);
        lines.add("region[r][c]       " + g.region[row][col] + (g.region[row][col] == world.mainRegion
            ? "  (main)" : ""));
        lines.add("waterRegion[r][c]  " + g.waterRegion[row][col]);
        lines.add("cell id            " + row + " x " + g.cols + " + " + col + " = " + cell);
        StringBuilder sb = new StringBuilder("open neighbours    ");
        String[] names = {"up ", "right ", "down ", "left "};
        for (int dir = 0; dir < NavGrid.DIRECTIONS; dir++) {
            if (g.neighbour(cell, dir) >= 0) {
                sb.append(names[dir]);
            }
        }
        lines.add(sb.toString().trim());
        lines.add("");
        lines.add("~. ground  T tree  o rock  ~ water");
        lines.add("~= ford    G gate");
        lines.add("~One screen cell is one matrix cell;");
        lines.add("~any lookup is O(1).");
    }
}
