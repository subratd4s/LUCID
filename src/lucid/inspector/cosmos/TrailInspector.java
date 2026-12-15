package lucid.inspector.cosmos;

import java.util.List;
import java.util.Locale;
import lucid.inspector.Concept;
import lucid.inspector.ConceptInspector;
import lucid.inspector.Overlay;
import lucid.rendering.Palette;
import lucid.structures.CircularBuffer;
import lucid.world.cosmos.Body;
import lucid.world.cosmos.CosmicVoid;

/**
 * Circular buffer. Ties one orbital trail on screen to the fixed-size buffer
 * that stores it: marks the oldest and newest stored positions, and prints
 * the real slots on either side of the write index, where the newest entry
 * sits next to the oldest one.
 */
public final class TrailInspector implements ConceptInspector {
    private final CosmicVoid world;

    public TrailInspector(CosmicVoid world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.RINGBUFFER;
    }

    /** The selected body if it has a trail, otherwise the first tracked body, otherwise null. */
    private Body owner() {
        Body selected = world.selected();
        if (selected.tracked()) {
            return selected;
        }
        return world.tracked.isEmpty() ? null : world.tracked.get(0);
    }

    private int col(double relX) {
        return (int) Math.floor(world.centreX + relX * world.kx);
    }

    private int row(double relY) {
        return (int) Math.floor(world.centreY + relY * world.ky);
    }

    private boolean onScreen(int x, int y) {
        return x >= 0 && y >= 0 && x < world.width && y < world.height;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        Body body = owner();
        if (body == null || body.trail.size() == 0) {
            return;
        }
        CircularBuffer trail = body.trail;
        int last = trail.size() - 1;
        // The label points at the tail of the trail: the oldest entry still on screen.
        int anchor = -1;
        for (int i = 0; i <= last && anchor < 0; i++) {
            if (onScreen(col(trail.x(i)), row(trail.y(i)))) {
                anchor = i;
            }
        }
        if (anchor < 0) {
            return;
        }
        int ax = col(trail.x(anchor));
        int ay = row(trail.y(anchor));
        o.label(Concept.RINGBUFFER, ax, ay, focused
            ? "CIRCULAR BUFFER  " + body.label() + " trail " + trail.size() + "/" + trail.capacity()
            + ", write index " + trail.writeIndex()
            : "CIRCULAR BUFFER");
        if (!focused) {
            return;
        }
        // Every stored position, in age order, then the two ends and the array's own seam.
        for (int i = 0; i <= last; i++) {
            o.mark(col(trail.x(i)), row(trail.y(i)), '·', Palette.UI_LINK);
        }
        int seam = -1; // logical index of the entry stored in array slot 0
        for (int i = 0; i <= last; i++) {
            if (trail.slotOf(i) == 0) {
                seam = i;
            }
        }
        if (seam > 0 && seam < last) {
            tag(o, col(trail.x(seam)), row(trail.y(seam)), "slot 0", Palette.UI_DIM);
        }
        tag(o, col(trail.x(0)), row(trail.y(0)), "oldest [" + trail.slotOf(0) + "]", Palette.UI_HILITE);
        tag(o, col(trail.x(last)), row(trail.y(last)), "newest [" + trail.slotOf(last) + "]", Palette.UI_ACCENT);
    }

    /** Marks a cell and writes a short note beside it, on whichever side has room. */
    private void tag(Overlay o, int x, int y, String text, int color) {
        if (!onScreen(x, y)) {
            return;
        }
        o.highlight(x, y, color);
        int tx = x + 2 + text.length() < world.width ? x + 2 : x - 1 - text.length();
        o.text(tx, y, text, color, Palette.UI_BG);
    }

    @Override
    public void describe(List<String> lines) {
        lines.add("#CIRCULAR BUFFER INSPECTOR");
        Body body = owner();
        if (body == null) {
            lines.add("~no tracked body is alive right now");
            return;
        }
        CircularBuffer trail = body.trail;
        int capacity = trail.capacity();
        lines.add("Trail of        " + body.label() + " (" + body.kind.label + ")");
        lines.add("Capacity        " + capacity + " positions, fixed");
        lines.add("Size            " + trail.size() + (trail.isFull() ? "  (full)" : ""));
        lines.add("Write index     " + trail.writeIndex());
        lines.add("Pushes          " + trail.pushes() + "   overwritten " + trail.overwritten());
        if (trail.size() > 0) {
            int last = trail.size() - 1;
            lines.add(String.format(Locale.ROOT, "Oldest [%2d]     (%6.1f, %6.1f)", trail.slotOf(0),
                trail.x(0), trail.y(0)));
            lines.add(String.format(Locale.ROOT, "Newest [%2d]     (%6.1f, %6.1f)", trail.slotOf(last),
                trail.x(last), trail.y(last)));
        }
        lines.add("#Array slots around the write index");
        int newestSlot = trail.size() == 0 ? -1 : trail.slotOf(trail.size() - 1);
        int oldestSlot = trail.size() == 0 ? -1 : trail.slotOf(0);
        for (int k = -2; k <= 2; k++) {
            int slot = ((trail.writeIndex() + k) % capacity + capacity) % capacity;
            String pointer = k == 0 ? "›" : " ";
            if (!trail.slotUsed(slot)) {
                lines.add(String.format(Locale.ROOT, "%s[%2d]  empty%s", pointer, slot, k == 0 ? "  next write" : ""));
                continue;
            }
            String note = "";
            if (slot == newestSlot) {
                note = " newest";
            } else if (slot == oldestSlot) {
                note = " oldest";
            }
            if (k == 0) {
                note += ", next write";
            }
            lines.add(String.format(Locale.ROOT, "%s[%2d] (%6.1f,%6.1f)%s", pointer, slot, trail.rawX(slot),
                trail.rawY(slot), note));
        }
        lines.add("~slot(i) = (write - size + i) mod " + capacity);
        lines.add("~push is O(1): no shifting, no garbage.");
        lines.add(String.format(Locale.ROOT, "~One entry per %d steps: %.1f s of orbit.", CosmicVoid.TRAIL_EVERY,
            capacity * CosmicVoid.TRAIL_EVERY / 30.0));
    }

    @Override
    public String next() {
        Body b = world.selectNextTracked();
        return b == null ? "there are no tracked bodies" : "trail of " + b.label() + " (" + b.kind.label + ")";
    }
}
