package lucid.inspector;

import java.util.ArrayList;
import java.util.List;
import lucid.algorithms.Bresenham;
import lucid.rendering.Layer;

/**
 * The drawing surface inspectors use: the UI layer plus a list of requested
 * arrow labels. Labels are only requested here; the Inspector positions them
 * afterwards so that they never overlap each other.
 */
public final class Overlay {

    /** A request for "[TEXT]" with an arrow pointing at cell (x, y). */
    public static final class Label {
        public final Concept concept;
        public final int x;
        public final int y;
        public final String text;

        Label(Concept concept, int x, int y, String text) {
            this.concept = concept;
            this.x = x;
            this.y = y;
            this.text = text;
        }
    }

    public final Layer layer;
    final List<Label> labels = new ArrayList<>();

    public Overlay(Layer layer) {
        this.layer = layer;
    }

    void reset() {
        labels.clear();
    }

    public int width() {
        return layer.width;
    }

    public int height() {
        return layer.height;
    }

    public void label(Concept concept, int x, int y, String text) {
        labels.add(new Label(concept, x, y, text));
    }

    /** Draws a character over the scene, keeping the scene's background. */
    public void mark(int x, int y, char ch, int color) {
        layer.put(x, y, ch, color);
    }

    /** Changes a cell's background, leaving the scene's character visible. */
    public void highlight(int x, int y, int bgColor) {
        layer.setBg(x, y, bgColor);
    }

    public void text(int x, int y, String s, int fg, int bg) {
        layer.text(x, y, s, fg, bg);
    }

    /** Dotted connector between two cells; the end cells themselves are left untouched. */
    public void link(int x0, int y0, int x1, int y1, char ch, int color) {
        Bresenham.line(x0, y0, x1, y1, (x, y, step) -> {
            boolean end = (x == x0 && y == y0) || (x == x1 && y == y1);
            if (!end && step % 2 == 1) {
                layer.put(x, y, ch, color);
            }
        });
    }
}
