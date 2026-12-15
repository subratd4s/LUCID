package lucid.entities;

/**
 * One star. Each has its own brightness, twinkle rhythm and drift speed, so
 * no two stars pulse together. Depth 0 is the farthest (dimmest, slowest).
 */
public final class Star {
    public double x;
    public final int y;
    public final int depth;
    public final char glyph;
    public final int color;
    public final float brightness;
    public final float twinkleRate;
    public final float phase;
    /** Horizontal drift in cells per second. */
    public final float drift;

    public Star(double x, int y, int depth, char glyph, int color, float brightness,
                float twinkleRate, float phase, float drift) {
        this.x = x;
        this.y = y;
        this.depth = depth;
        this.glyph = glyph;
        this.color = color;
        this.brightness = brightness;
        this.twinkleRate = twinkleRate;
        this.phase = phase;
        this.drift = drift;
    }

    /** Brightness 0..1 at a given simulation time: two slow sine waves, never a flash. */
    public double brightnessAt(double time) {
        double slow = Math.sin(time * twinkleRate + phase);
        double slower = Math.sin(time * twinkleRate * 0.37 + phase * 2.3);
        return brightness * (0.74 + 0.18 * slow + 0.08 * slower);
    }
}
