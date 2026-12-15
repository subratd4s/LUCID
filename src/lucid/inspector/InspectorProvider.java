package lucid.inspector;

import java.util.List;
import lucid.rendering.FrameBuffer;
import lucid.util.Telemetry;
import lucid.world.DreamWorld;

/** Builds the inspectors for one kind of dream. Each dream has exactly one provider. */
public interface InspectorProvider {
    List<ConceptInspector> create(DreamWorld world, FrameBuffer frame, Telemetry telemetry);
}
