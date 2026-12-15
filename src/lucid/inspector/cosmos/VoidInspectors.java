package lucid.inspector.cosmos;

import java.util.ArrayList;
import java.util.List;
import lucid.inspector.ConceptInspector;
import lucid.inspector.EventQueueInspector;
import lucid.inspector.InspectorProvider;
import lucid.inspector.ParticleListInspector;
import lucid.rendering.FrameBuffer;
import lucid.util.Telemetry;
import lucid.world.DreamWorld;
import lucid.world.cosmos.CosmicVoid;

/** Builds the inspectors of The Cosmic Void: one for each structure the void genuinely uses. */
public final class VoidInspectors implements InspectorProvider {

    public VoidInspectors() {
    }

    @Override
    public List<ConceptInspector> create(DreamWorld world, FrameBuffer frame, Telemetry telemetry) {
        List<ConceptInspector> list = new ArrayList<>();
        if (!(world instanceof CosmicVoid)) {
            return list;
        }
        CosmicVoid cosmos = (CosmicVoid) world;
        list.add(new QuadTreeInspector(cosmos));
        list.add(new TrailInspector(cosmos));
        list.add(new BodyMapInspector(cosmos));
        list.add(new ParticleListInspector(cosmos));
        list.add(new DensityMatrixInspector(cosmos, frame, telemetry));
        list.add(new EventQueueInspector(cosmos));
        return list;
    }
}
