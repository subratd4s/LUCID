package lucid.engine;

import lucid.math.MathUtil;
import lucid.rendering.Color;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Palette;
import lucid.util.Rng;

/**
 * The opening: darkness, a few stars, the wordmark, the tagline, fade out.
 * Entirely procedural and driven by elapsed time, so it can be skipped at
 * any moment.
 */
public final class IntroSequence {
    public static final double DURATION = 8.4;
    private static final String WORD = "LUCID";
    private static final String TAGLINE = "Where Algorithms Dream.";
    private static final int LETTER_SPACING = 4;

    private final int[] starX;
    private final int[] starY;
    private final double[] starBirth;
    private final double[] starPhase;
    private final char[] starGlyph;
    private double time;

    public IntroSequence(int width, int height, long seed) {
        Rng rng = new Rng(seed).fork("intro");
        int count = Math.max(24, width * height / 55);
        starX = new int[count];
        starY = new int[count];
        starBirth = new double[count];
        starPhase = new double[count];
        starGlyph = new char[count];
        for (int i = 0; i < count; i++) {
            starX[i] = rng.nextInt(width);
            starY[i] = rng.nextInt(height);
            starBirth[i] = rng.range(0.2, 4.5);
            starPhase[i] = rng.range(0, Math.PI * 2);
            starGlyph[i] = rng.chance(0.75) ? '.' : (rng.chance(0.7) ? '·' : '+');
        }
    }

    public void update(double realSeconds) {
        time += realSeconds;
    }

    public void skip() {
        time = DURATION;
    }

    public boolean finished() {
        return time >= DURATION;
    }

    public void render(FrameBuffer f) {
        f.clear(0x000000);
        double fadeOut = 1 - MathUtil.smoothstep(DURATION - 1.6, DURATION - 0.2, time);

        for (int i = 0; i < starX.length; i++) {
            double appear = MathUtil.smoothstep(starBirth[i], starBirth[i] + 1.8, time);
            double twinkle = 0.7 + 0.3 * Math.sin(time * 1.3 + starPhase[i]);
            double b = appear * twinkle * fadeOut * 0.55;
            if (b > 0.03) {
                f.set(starX[i], starY[i], starGlyph[i], Color.scale(Palette.STAR_SILVER, b), 0);
            }
        }

        int cx = f.width / 2;
        int cy = f.height / 2 - 2;

        // The wordmark: letters surface one after another, violet first, then silver.
        int wordWidth = (WORD.length() - 1) * LETTER_SPACING + 1;
        int x0 = cx - wordWidth / 2;
        for (int i = 0; i < WORD.length(); i++) {
            double a = MathUtil.smoothstep(2.0 + i * 0.32, 3.4 + i * 0.32, time) * fadeOut;
            if (a > 0.02) {
                int color = Color.scale(Color.lerp(Palette.PORTAL_VIOLET, Palette.MOON, a), a);
                clearCell(f, x0 + i * LETTER_SPACING, cy);
                f.set(x0 + i * LETTER_SPACING, cy, WORD.charAt(i), color, 0);
            }
        }

        // A hairline drawn outward from the centre.
        double line = MathUtil.smoothstep(3.8, 5.2, time);
        int half = (int) (line * (wordWidth / 2 + 3));
        int lineColor = Color.scale(Palette.UI_BORDER, fadeOut * line);
        for (int dx = -half; dx <= half && half > 0; dx++) {
            f.set(cx + dx, cy + 2, '─', lineColor, 0);
        }

        double tag = MathUtil.smoothstep(4.6, 6.0, time) * fadeOut;
        if (tag > 0.02) {
            int tx = cx - TAGLINE.length() / 2;
            for (int i = 0; i < TAGLINE.length(); i++) {
                f.set(tx + i, cy + 4, TAGLINE.charAt(i), Color.scale(Palette.UI_DIM, tag), 0);
            }
        }
    }

    private static void clearCell(FrameBuffer f, int x, int y) {
        f.set(x, y, ' ', 0, 0);
    }
}
