package lucid.inspector.forest;

import java.util.ArrayList;
import java.util.List;
import lucid.inspector.ConceptInspector;
import lucid.inspector.EventQueueInspector;
import lucid.inspector.InspectorProvider;
import lucid.inspector.ParticleListInspector;
import lucid.rendering.FrameBuffer;
import lucid.structures.NavGrid;
import lucid.util.Telemetry;
import lucid.world.DreamWorld;
import lucid.world.forest.SilentForest;

/**
 * Builds the inspectors of The Silent Forest. The first six are shown by a
 * plain "inspect"; recursion, the spatial hash and the grid matrix are
 * secondary and appear when asked for by name.
 */
public final class ForestInspectors implements InspectorProvider {

    public ForestInspectors() {
    }

    @Override
    public List<ConceptInspector> create(DreamWorld world, FrameBuffer frame, Telemetry telemetry) {
        List<ConceptInspector> list = new ArrayList<>();
        if (!(world instanceof SilentForest)) {
            return list;
        }
        SilentForest forest = (SilentForest) world;
        list.add(new TreeInspector(forest));
        list.add(new BfsInspector(forest));
        list.add(new DfsInspector(forest));
        list.add(new FloodFillInspector(forest));
        list.add(new ParticleListInspector(forest));
        list.add(new EventQueueInspector(forest));
        list.add(new TreeRecursionInspector(forest));
        list.add(new FireflyHashInspector(forest));
        list.add(new NavGridInspector(forest));
        return list;
    }

    /** "[row][col]" for a grid cell index: the way the 2D arrays are indexed. */
    static String cellName(NavGrid grid, int cell) {
        return cell < 0 ? "-" : "[" + grid.rowOf(cell) + "][" + grid.colOf(cell) + "]";
    }

    /** Screen row of a grid row. */
    static int screenY(SilentForest world, int row) {
        return world.floorTop + row;
    }
}
