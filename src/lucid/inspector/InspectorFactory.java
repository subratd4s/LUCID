package lucid.inspector;

import java.util.ArrayList;
import java.util.List;
import lucid.inspector.cosmos.VoidInspectors;
import lucid.inspector.forest.ForestInspectors;
import lucid.rendering.FrameBuffer;
import lucid.util.Telemetry;
import lucid.world.DreamWorld;
import lucid.world.ForgottenSky;

/**
 * Builds the inspectors that match a world. Worlds stay unaware of the
 * inspector package; each dream has one {@link InspectorProvider} that knows
 * which structures that dream actually uses.
 */
public final class InspectorFactory {
    private InspectorFactory() {
    }

    public static List<ConceptInspector> forWorld(DreamWorld world, FrameBuffer frame, Telemetry telemetry) {
        List<ConceptInspector> list = new ArrayList<>();
        if (world instanceof ForgottenSky) {
            ForgottenSky sky = (ForgottenSky) world;
            list.add(new RecursionInspector(sky));
            list.add(new SceneTreeInspector(sky));
            list.add(new BoidsInspector(sky));
            list.add(new SpatialHashInspector(sky));
            list.add(new ParticleListInspector(sky));
            list.add(new MatrixInspector(sky, frame, telemetry));
            list.add(new EventQueueInspector(sky));
        } else if (world.id().equals("silent-forest")) {
            list.addAll(new ForestInspectors().create(world, frame, telemetry));
        } else if (world.id().equals("cosmic-void")) {
            list.addAll(new VoidInspectors().create(world, frame, telemetry));
        }
        return list;
    }
}
