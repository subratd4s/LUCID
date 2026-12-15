package lucid.generation;

import java.util.ArrayList;
import java.util.List;
import lucid.entities.Moon;
import lucid.entities.Star;
import lucid.math.MathUtil;
import lucid.math.Noise;
import lucid.rendering.Color;
import lucid.rendering.Palette;
import lucid.util.Rng;

/**
 * Generates the night sky: three depth layers of stars, the moon's coverage
 * mask and glow, and the base sky gradient.
 *
 * Stars are not scattered uniformly at random (that gives clumps and holes).
 * The sky is divided into a grid and at most one star is placed, jittered,
 * inside each grid cell ("stratified sampling"); the chance of a cell holding
 * a star follows a smooth noise field, which forms a faint band of denser
 * stars across the sky.
 */
public final class SkyGenerator {
    private SkyGenerator() {
    }

    private static final int[] STAR_COLORS = {
        Palette.STAR_SILVER, Palette.STAR_SILVER, Palette.STAR_BLUE, Palette.STAR_LAVENDER, Palette.STAR_WARM
    };

    public static List<Star> stars(Rng rng, Noise noise, int width, int skyRows, float[][] moonCoverage) {
        List<Star> stars = new ArrayList<>();
        // depth, cell width, cell height, base probability
        addLayer(stars, rng, noise, width, skyRows, moonCoverage, 0, 5, 2, 0.60);
        addLayer(stars, rng, noise, width, skyRows, moonCoverage, 1, 9, 3, 0.55);
        addLayer(stars, rng, noise, width, skyRows, moonCoverage, 2, 20, 5, 0.50);
        return stars;
    }

    private static void addLayer(List<Star> stars, Rng rng, Noise noise, int width, int skyRows,
                                 float[][] moonCoverage, int depth, int cellW, int cellH, double chance) {
        for (int gy = 0; gy < skyRows; gy += cellH) {
            for (int gx = 0; gx < width; gx += cellW) {
                int x = gx + rng.nextInt(cellW);
                int y = gy + rng.nextInt(cellH);
                double roll = rng.nextDouble();
                float phase = (float) rng.range(0, Math.PI * 2);
                float rate = (float) rng.range(0.5, 2.2);
                double brightRoll = rng.nextDouble();
                int color = rng.pick(STAR_COLORS);
                if (x >= width || y >= skyRows) {
                    continue;
                }
                // Denser along a soft diagonal band, sparser toward the horizon.
                double band = noise.fbm2(x * 0.02 + y * 0.05, y * 0.11 - x * 0.006, 3);
                double altitude = 1.0 - (double) y / skyRows;
                double p = chance * (0.35 + 1.1 * MathUtil.smoothstep(0.38, 0.7, band))
                    * (0.25 + 0.75 * Math.sqrt(altitude));
                if (roll > p || moonCoverage[y][x] > 0.02f) {
                    continue;
                }
                char glyph;
                float brightness;
                float drift;
                if (depth == 0) {
                    glyph = brightRoll < 0.7 ? '.' : '·';
                    brightness = (float) (0.28 + 0.3 * brightRoll);
                    drift = 0.015f;
                } else if (depth == 1) {
                    glyph = brightRoll < 0.6 ? '·' : (brightRoll < 0.9 ? '+' : '*');
                    brightness = (float) (0.5 + 0.3 * brightRoll);
                    drift = 0.035f;
                } else {
                    glyph = brightRoll < 0.5 ? '*' : '✦';
                    brightness = (float) (0.8 + 0.2 * brightRoll);
                    drift = 0.06f;
                }
                // Stars low on the horizon are dimmed by the thicker air.
                brightness *= (float) (0.45 + 0.55 * Math.sqrt(altitude));
                stars.add(new Star(x, y, depth, glyph, color, brightness, rate, phase, drift));
            }
        }
    }

    /**
     * Fraction of each cell covered by the lit part of the moon, found by
     * testing a 4x4 grid of sample points inside the cell (supersampling).
     * The x distance is divided by the cell aspect ratio so the disc is round.
     */
    public static float[][] moonCoverage(Moon moon, int width, int skyRows, double aspect) {
        float[][] cov = new float[skyRows][width];
        int x0 = Math.max(0, (int) Math.floor(moon.centerX - moon.radius * aspect) - 1);
        int x1 = Math.min(width - 1, (int) Math.ceil(moon.centerX + moon.radius * aspect) + 1);
        int y0 = Math.max(0, (int) Math.floor(moon.centerY - moon.radius) - 1);
        int y1 = Math.min(skyRows - 1, (int) Math.ceil(moon.centerY + moon.radius) + 1);
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int hits = 0;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        double dx = (x + (sx + 0.5) / 4 - moon.centerX) / aspect;
                        double dy = y + (sy + 0.5) / 4 - moon.centerY;
                        if (moon.lit(dx, dy)) {
                            hits++;
                        }
                    }
                }
                cov[y][x] = hits / 16f;
            }
        }
        return cov;
    }

    /** Soft halo around the moon: two Gaussian falloffs, one tight and one wide. */
    public static float[][] moonGlow(Moon moon, int width, int skyRows, double aspect) {
        float[][] glow = new float[skyRows][width];
        double wide = moon.radius * 3.4;
        double tight = moon.radius * 1.5;
        for (int y = 0; y < skyRows; y++) {
            for (int x = 0; x < width; x++) {
                double dx = (x + 0.5 - moon.centerX) / aspect;
                double dy = y + 0.5 - moon.centerY;
                double d2 = dx * dx + dy * dy;
                glow[y][x] = (float) (0.34 * Math.exp(-d2 / (2 * wide * wide))
                    + 0.30 * Math.exp(-d2 / (2 * tight * tight)));
            }
        }
        return glow;
    }

    /** Vertical midnight gradient with a faint violet nebula mixed in by noise. */
    public static int[][] skyGradient(Noise noise, int width, int skyRows) {
        int[][] sky = new int[skyRows][width];
        for (int y = 0; y < skyRows; y++) {
            double v = skyRows <= 1 ? 0 : (double) y / (skyRows - 1);
            int base;
            if (v < 0.4) {
                base = Color.lerp(Palette.SKY_ZENITH, Palette.SKY_UPPER, v / 0.4);
            } else if (v < 0.82) {
                base = Color.lerp(Palette.SKY_UPPER, Palette.SKY_LOWER, (v - 0.4) / 0.42);
            } else {
                base = Color.lerp(Palette.SKY_LOWER, Palette.SKY_HORIZON, (v - 0.82) / 0.18);
            }
            for (int x = 0; x < width; x++) {
                double n = noise.fbm2(x * 0.028 + 40, y * 0.085 + 11, 3);
                double amount = MathUtil.smoothstep(0.5, 0.78, n) * 0.55 * (1 - v * 0.7);
                sky[y][x] = Color.lerp(base, Palette.NEBULA, amount);
            }
        }
        return sky;
    }
}
