package lucid.rendering;

/**
 * Owns the eight scene layers and flattens them, back to front, into a frame
 * buffer (the painter's algorithm, per cell).
 *
 *   8 UI            DSA annotations and interface
 *   7 PARTICLES     foreground particles
 *   6 FOREGROUND    foreground environment (the lake)
 *   5 ENTITIES      living entities (birds)
 *   4 ARCHITECTURE  floating islands and ruins
 *   3 FOG           atmospheric fog
 *   2 MOUNTAINS     distant mountains
 *   1 SKY           sky and celestial bodies
 */
public final class Compositor {
    public static final int SKY = 0;
    public static final int MOUNTAINS = 1;
    public static final int FOG = 2;
    public static final int ARCHITECTURE = 3;
    public static final int ENTITIES = 4;
    public static final int FOREGROUND = 5;
    public static final int PARTICLES = 6;
    public static final int UI = 7;
    public static final int LAYER_COUNT = 8;

    private static final String[] NAMES = {
        "sky", "mountains", "fog", "architecture", "entities", "foreground", "particles", "ui"
    };

    public final int width;
    public final int height;
    private final Layer[] layers = new Layer[LAYER_COUNT];

    /**
     * When colour is unavailable, tints cannot be seen; this turns strong
     * tints over empty cells into light shade glyphs instead.
     */
    public boolean tintAsGlyphs;

    public Compositor(int width, int height) {
        this.width = width;
        this.height = height;
        for (int i = 0; i < LAYER_COUNT; i++) {
            layers[i] = new Layer(NAMES[i], width, height);
        }
    }

    public Layer layer(int index) {
        return layers[index];
    }

    /** Clears layers {@code from..to} inclusive. */
    public void clear(int from, int to) {
        for (int i = from; i <= to; i++) {
            layers[i].clear();
        }
    }

    /**
     * Flattens layers {@code from..to} (inclusive) onto {@code target}.
     * Starting at layer 0 begins from black; starting higher continues on top
     * of what the target already holds, which lets the world composite the
     * scene, sample it for water reflections, then composite the rest.
     */
    public void compose(FrameBuffer target, int from, int to) {
        for (int y = 0; y < height; y++) {
            char[] tg = target.glyph[y];
            int[] tf = target.fg[y];
            int[] tb = target.bg[y];
            for (int x = 0; x < width; x++) {
                char g;
                int f;
                int b;
                if (from == 0) {
                    g = ' ';
                    f = 0;
                    b = 0;
                } else {
                    g = tg[x];
                    f = tf[x];
                    b = tb[x];
                }
                for (int i = from; i <= to; i++) {
                    Layer layer = layers[i];
                    int lb = layer.bg[y][x];
                    if (lb != Layer.NONE) {
                        b = lb;
                    }
                    char lg = layer.glyph[y][x];
                    if (lg != 0) {
                        g = lg;
                        f = layer.fg[y][x];
                    }
                    float a = layer.tintAlpha[y][x];
                    if (a > 0f) {
                        int tc = layer.tintColor[y][x];
                        b = Color.lerp(b, tc, a);
                        f = Color.lerp(f, tc, a * 0.85f);
                        if (tintAsGlyphs && g == ' ' && a > 0.28f) {
                            g = a > 0.55f ? Glyphs.MEDIUM : Glyphs.LIGHT;
                            f = tc;
                        }
                    }
                }
                tg[x] = g;
                tf[x] = f;
                tb[x] = b;
            }
        }
    }

    /** Multiplies every colour in the frame by {@code factor} (fades and ambient light). */
    public static void applyBrightness(FrameBuffer target, double factor) {
        if (factor >= 0.999 && factor <= 1.001) {
            return;
        }
        for (int y = 0; y < target.height; y++) {
            int[] tf = target.fg[y];
            int[] tb = target.bg[y];
            for (int x = 0; x < target.width; x++) {
                tf[x] = Color.scale(tf[x], factor);
                tb[x] = Color.scale(tb[x], factor);
            }
        }
    }
}
