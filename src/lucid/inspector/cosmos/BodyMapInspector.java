package lucid.inspector.cosmos;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Overlay;
import lucid.rendering.Palette;
import lucid.world.cosmos.Body;
import lucid.world.cosmos.BodyKind;
import lucid.world.cosmos.CosmicVoid;
import lucid.world.cosmos.GravitySim;

/**
 * Hash map. Shows the id -> body map at work: the selected id, what the
 * lookup returns, and (for a star cluster) the links between the stars and
 * the core each of them finds through the map.
 */
public final class BodyMapInspector implements ConceptInspector {
    private static final int ENTRIES_SHOWN = 4;
    private final CosmicVoid world;

    public BodyMapInspector(CosmicVoid world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.HASHMAP;
    }

    private int col(Body b) {
        return (int) Math.floor(world.screenX(b));
    }

    private int row(Body b) {
        return (int) Math.floor(world.screenY(b));
    }

    private boolean onScreen(int x, int y) {
        return x >= 0 && y >= 0 && x < world.width && y < world.height;
    }

    /** The id being looked up, and the body the map returns for it (a real lookup, made now). */
    private Body lookup() {
        return world.sim.byId.get(world.selectedId());
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        Body body = lookup();
        if (body == null) {
            return;
        }
        int x = col(body);
        int y = row(body);
        if (!onScreen(x, y)) {
            // The selected body is out of view: point at the hole, which is always in the map.
            body = world.hole;
            x = col(body);
            y = row(body);
        }
        o.label(Concept.HASHMAP, x, y, focused
            ? "HASH MAP  byId.get(" + body.id + ") → " + body.kind.label
            : "HASH MAP");
        if (!focused) {
            return;
        }
        o.highlight(x, y, Palette.UI_ACCENT);
        o.mark(x - 1, y, '[', Palette.UI_ACCENT);
        o.mark(x + 1, y, ']', Palette.UI_ACCENT);

        // Cluster stars hold only their core's id. Draw the lookups: star -> byId.get(coreId) -> core.
        int coreId = body.kind == BodyKind.CORE ? body.id : body.coreId;
        Body core = coreId < 0 ? null : world.sim.byId.get(coreId);
        if (core == null) {
            return;
        }
        int cx = col(core);
        int cy = row(core);
        for (Body b : world.sim.bodies) {
            if (b.coreId == core.id) {
                int bx = col(b);
                int by = row(b);
                if (onScreen(bx, by) && onScreen(cx, cy)) {
                    o.link(bx, by, cx, cy, '·', Palette.UI_LINK);
                    o.highlight(bx, by, Palette.UI_BORDER);
                }
            }
        }
    }

    @Override
    public void describe(List<String> lines) {
        Map<Integer, Body> map = world.sim.byId;
        int id = world.selectedId();
        Body body = lookup();
        lines.add("#HASH MAP INSPECTOR");
        lines.add("HashMap<Integer, Body> byId");
        lines.add("Entries         " + map.size() + "   (list holds " + world.sim.bodies.size() + ")");
        lines.add("Lookups so far  " + world.sim.mapLookups);
        lines.add("#byId.get(" + id + ")");
        if (body == null) {
            lines.add("~null: that body no longer exists");
        } else {
            lines.add("kind            " + body.kind.label);
            lines.add(String.format(Locale.ROOT, "mass            %.2f", body.mass));
            lines.add(String.format(Locale.ROOT, "position        (%.1f, %.1f)", body.x - world.hole.x,
                body.y - world.hole.y));
            lines.add(String.format(Locale.ROOT, "velocity        (%.1f, %.1f)", body.vx, body.vy));
            lines.add("list index      " + body.index + "  (ids never change)");
            if (body.coreId >= 0) {
                Body core = map.get(body.coreId);
                lines.add("core            byId.get(" + body.coreId + ") → " + (core == null ? "null" : core.kind.label));
            }
        }
        lines.add("#First entries in the map's own order");
        int shown = 0;
        for (Map.Entry<Integer, Body> e : map.entrySet()) {
            if (shown++ >= ENTRIES_SHOWN) {
                break;
            }
            Body b = e.getValue();
            lines.add(String.format(Locale.ROOT, "%5d → %-13s m %.2f", e.getKey(), b.kind.label, b.mass));
        }
        lines.add("~get / put / remove: O(1) expected.");
        lines.add("~Used when only an id is known: the");
        lines.add("~selected body, a star finding its core.");
    }

    @Override
    public boolean explain(List<String> lines) {
        Map<Integer, Body> map = world.sim.byId;
        Body selected = lookup();
        if (selected == null) {
            return false;
        }
        // Same choice as annotate(): the selected body, or the hole when the selected body is out of view.
        Body body = selected;
        boolean fallback = !onScreen(col(body), row(body));
        if (fallback) {
            body = world.hole;
        }
        lines.add("#HASH MAP  ->  byId.get(" + body.id + ") = " + body.label() + " (" + body.kind.label + ")");
        if (fallback) {
            lines.add("The selected " + selected.label() + " is out of view, so the label shows the hole, which "
                + "is always in the map.");
        }
        lines.add(String.format(Locale.ROOT, "byId, a HashMap<Integer, Body> of %d entries, hashes the key %d "
            + "(an Integer hashes to itself) to one bucket and checks only the keys there: no scan of the list.",
            map.size(), body.id));
        lines.add(String.format(Locale.ROOT, "It returns %s's live object: list index %d, mass %.2f, speed "
            + "%.1f.", body.label(), body.index, body.mass, body.speed()));
        if (body.kind == BodyKind.CORE) {
            int members = 0;
            for (Body b : world.sim.bodies) {
                if (b.coreId == body.id) {
                    members++;
                }
            }
            lines.add(String.format(Locale.ROOT, "%d star%s hold only the id %d (dotted) and look it up every "
                + "%d steps; one found over %.0f units away is stripped.", members, members == 1 ? "" : "s",
                body.id, CosmicVoid.MEMBERSHIP_EVERY, CosmicVoid.STRIP_RADIUS));
        } else if (body.coreId >= 0) {
            Body core = map.get(body.coreId);
            lines.add(core == null
                ? "It holds only its core's id " + body.coreId + ", and that lookup now finds nothing: it will be "
                    + "released into the disc."
                : String.format(Locale.ROOT, "It holds only its core's id %d; every %d steps get(%d) finds the "
                    + "core, now %.1f away. Past %.0f it is stripped.", body.coreId, CosmicVoid.MEMBERSHIP_EVERY,
                    body.coreId, Math.hypot(body.x - core.x, body.y - core.y), CosmicVoid.STRIP_RADIUS));
        } else if (body.id == world.sim.traceId && world.sim.method == GravitySim.Method.BARNES_HUT) {
            lines.add("Each force evaluation looks " + body.id + " up to record its Barnes-Hut trace.");
        }
        lines.add("Why an id: list indices shift when captured bodies are removed; the id never does. "
            + (body == world.hole ? "The hole itself is never removed."
                : "If " + body.label() + " dies, remove(" + body.id + ") deletes it and get finds nothing."));
        lines.add(String.format(Locale.ROOT, "~%d lookups so far. The map moves nothing.", world.sim.mapLookups));
        return true;
    }

    @Override
    public String next() {
        Body b = world.selectNextTracked();
        return b == null ? "there are no tracked bodies" : "looking up id " + b.id + " (" + b.kind.label + ")";
    }
}
