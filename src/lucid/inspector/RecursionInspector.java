package lucid.inspector;

import java.util.List;
import lucid.entities.MountainRange;
import lucid.rendering.Glyphs;
import lucid.rendering.Palette;
import lucid.world.ForgottenSky;

/**
 * Recursion. Replays midpoint displacement over the far mountain range: the
 * overlay steps through recursion depths, drawing the ridge as it existed at
 * each depth - a straight line first, then 2, 4, 8... segments.
 */
public final class RecursionInspector implements ConceptInspector {
    private final ForgottenSky world;
    private boolean labOn;
    private int labDepth;
    /** Stepping the lab adds one level of recursion at a time. */
    private final Lab lab = new Lab() {
        @Override
        public void reset() {
            labDepth = 0;
        }

        @Override
        public boolean step() {
            if (finished()) {
                return false;
            }
            labDepth++;
            return true;
        }

        @Override
        public boolean finished() {
            return labDepth >= maxShown();
        }

        @Override
        public long operations() {
            return (1L << labDepth) - 1; // midpoints placed by all the calls down to this depth
        }

        @Override
        public String status() {
            return "depth " + labDepth + ": " + (1 << labDepth) + " segments, " + operations() + " midpoints";
        }
    };

    public RecursionInspector(ForgottenSky world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.RECURSION;
    }

    private MountainRange range() {
        return world.ranges[0];
    }

    private int maxShown() {
        return Math.min(range().maxDepth - 1, 6);
    }

    private int depth() {
        if (labOn) {
            return Math.min(labDepth, maxShown());
        }
        return (int) (world.time() / 1.6) % (maxShown() + 1);
    }

    @Override
    public Lab lab() {
        return lab;
    }

    @Override
    public void labMode(boolean on) {
        labOn = on;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        MountainRange range = range();
        int peak = range.peakColumn(world.width);
        int peakRow = (int) Math.floor(world.horizon - range.heightAt(peak));
        int d = depth();
        o.label(Concept.RECURSION, peak, Math.max(1, peakRow),
            focused ? "RECURSION  depth " + d + " = " + (1 << d) + " segments" : "RECURSION");
        if (!focused) {
            return;
        }
        int step = Math.max(1, range.segments() >> d);
        for (int x = 0; x < world.width; x++) {
            int y = (int) Math.floor(world.horizon - range.heightAtDepth(d, x));
            if (y >= 0 && y < world.horizon) {
                o.mark(x, y, Glyphs.DOT, Palette.UI_ACCENT);
            }
        }
        // The sample points that exist at this depth (each one was a midpoint once).
        for (int x = 0; x < world.width; x += step) {
            int y = (int) Math.floor(world.horizon - range.heightAt(x));
            if (y >= 0 && y < world.horizon) {
                o.mark(x, y, Glyphs.RING, Palette.UI_HILITE);
            }
        }
    }

    @Override
    public void describe(List<String> lines) {
        MountainRange range = range();
        int d = depth();
        lines.add("#RECURSION INSPECTOR");
        lines.add("Midpoint displacement, range '" + range.name + "'");
        lines.add("");
        lines.add("subdivide(lo, hi, disp):");
        lines.add("  mid = (lo + hi) / 2");
        lines.add("  h[mid] = avg(h[lo], h[hi]) ± disp");
        lines.add("  subdivide(lo, mid, disp × r)");
        lines.add("  subdivide(mid, hi, disp × r)");
        lines.add("");
        lines.add("Showing depth    " + d + " of " + (range.maxDepth - 1));
        lines.add("Segments         2^" + d + " = " + (1 << d));
        lines.add(String.format("Offset at depth  ± %.2f rows", range.displacement * Math.pow(range.roughness, d)));
        lines.add(String.format("Roughness r      %.2f", range.roughness));
        lines.add("Samples          " + (range.segments() + 1));
        lines.add("Recursive calls  " + range.recursiveCalls);
        lines.add("Deepest call     " + range.maxDepth + "  (log2 " + range.segments() + ")");
        lines.add("~T(n) = 2T(n/2) + O(1) = O(n)");
        lines.add("~○ sample points   · ridge at this depth");
    }
}
