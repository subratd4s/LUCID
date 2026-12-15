package lucid.world;

import lucid.entities.Bird;
import lucid.entities.Flock;
import lucid.entities.MountainRange;
import lucid.entities.Portal;
import lucid.entities.Star;
import lucid.math.MathUtil;
import lucid.particles.Particle;
import lucid.physics.WaterSurface;
import lucid.rendering.Color;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Glyphs;
import lucid.rendering.Layer;
import lucid.rendering.Palette;
import lucid.rendering.Sprite;
import lucid.structures.ParticleList;

/**
 * Turns the state of The Forgotten Sky into layers. Reads the world, writes
 * layers, changes nothing in the simulation - so the same world state always
 * paints the same frame, and a paused world holds perfectly still.
 *
 * Order matters once: the lake reflects the finished scene above it, so the
 * scene layers are flattened first, sampled by the water, and only then are
 * the lake and the foreground particles composited on top.
 */
public final class ForgottenSkyPainter {

    public void render(ForgottenSky w, Compositor c, FrameBuffer target) {
        c.clear(Compositor.SKY, Compositor.PARTICLES);
        paintSky(w, c.layer(Compositor.SKY));
        paintMountains(w, c.layer(Compositor.MOUNTAINS));
        paintFog(w, c.layer(Compositor.FOG));
        paintArchitecture(w, c.layer(Compositor.ARCHITECTURE));
        paintBirds(w, c.layer(Compositor.ENTITIES));
        paintParticles(w, c);

        c.compose(target, Compositor.SKY, Compositor.ENTITIES);
        w.water.sample(target, w.time());
        paintWater(w, c.layer(Compositor.FOREGROUND));
        c.compose(target, Compositor.FOREGROUND, Compositor.PARTICLES);
        vignette(w, target);
    }

    /**
     * Colour grading: the corners fall away into darkness so the eye rests on
     * the moon and the temple. The falloff is a fixed function of position.
     */
    private void vignette(ForgottenSky w, FrameBuffer target) {
        double cx = (w.width - 1) / 2.0;
        double cy = (w.height - 1) / 2.0;
        for (int y = 0; y < w.height; y++) {
            double ny = (y - cy) / cy;
            for (int x = 0; x < w.width; x++) {
                double nx = (x - cx) / cx;
                double r2 = nx * nx * 0.55 + ny * ny * 0.45;
                double k = 1 - 0.38 * MathUtil.smoothstep(0.35, 1.0, r2);
                if (k < 0.999) {
                    target.fg[y][x] = Color.scale(target.fg[y][x], k);
                    target.bg[y][x] = Color.scale(target.bg[y][x], k);
                }
            }
        }
    }

    // --------------------------------------------------------------------- sky

    private void paintSky(ForgottenSky w, Layer sky) {
        double light = w.atmosphere.moonlight;
        double time = w.time();
        for (int y = 0; y < w.horizon; y++) {
            for (int x = 0; x < w.width; x++) {
                int bg = Color.lerp(w.skyGradient[y][x], Palette.MOON_GLOW,
                    Math.min(0.85, w.moonGlow[y][x] * light));
                float cov = w.moonCoverage[y][x];
                char shade = cov > 0 ? Glyphs.shade(cov) : 0;
                if (shade != 0) {
                    // Faint darker patches ("seas") from noise give the disc some surface.
                    double mare = w.noise.fbm2(x * 0.22 + 7, y * 0.45 + 3, 2);
                    int face = Color.lerp(Palette.MOON, Palette.MOON_SHADE, MathUtil.smoothstep(0.45, 0.7, mare));
                    sky.put(x, y, shade, Color.scale(face, Math.min(1.0, 0.82 + 0.18 * light)), bg);
                } else {
                    sky.put(x, y, ' ', 0, bg);
                }
            }
        }

        for (Star s : w.stars) {
            int x = (int) s.x;
            if (x < 0 || x >= w.width || w.moonCoverage[s.y][x] > 0.02f) {
                continue;
            }
            // Stars lose a little contrast inside the moon's glow.
            double b = s.brightnessAt(time) * (1 - 0.6 * Math.min(1, w.moonGlow[s.y][x] * 2));
            sky.put(x, s.y, s.glyph, Color.scale(s.color, MathUtil.clamp(b, 0, 1)));
        }

        // Clouds: a slowly scrolling noise field, drawn as a translucent wash.
        for (int y = 0; y < w.horizon; y++) {
            double v = (double) y / w.horizon;
            double band = MathUtil.smoothstep(0.02, 0.2, v) * (1 - MathUtil.smoothstep(0.6, 0.95, v));
            if (band <= 0) {
                continue;
            }
            for (int x = 0; x < w.width; x++) {
                double n = w.noise.fbm2(x * 0.034 + w.cloudOffset * 8, y * 0.15 + 30, 3);
                double a = MathUtil.smoothstep(0.54, 0.8, n) * 0.5 * band;
                if (a > 0.01) {
                    sky.tint(x, y, Palette.CLOUD, a);
                }
            }
        }
    }

    // --------------------------------------------------------------- mountains

    private void paintMountains(ForgottenSky w, Layer layer) {
        int moonSide = w.moon.centerX > w.width / 2.0 ? 1 : -1;
        double light = w.atmosphere.moonlight;
        for (int i = 0; i < w.ranges.length; i++) {
            MountainRange range = w.ranges[i];
            for (int x = 0; x < w.width; x++) {
                double h = range.heightAt(x);
                double top = w.horizon - h; // fractional row of the silhouette edge
                int firstFull = (int) Math.ceil(top);
                int eighths = (int) Math.round((firstFull - top) * 8);
                if (eighths >= 8) {
                    firstFull--;
                    eighths = 0;
                }
                // Slopes that face the moon catch a little rim light.
                boolean facing = range.heightAt(x + moonSide) < h - 0.08;
                double rim = (facing && i < 2) ? 0.22 * light : 0;
                for (int y = Math.max(0, firstFull); y < w.horizon; y++) {
                    double k = (y - top) / Math.max(1.0, h);
                    int color = Color.lerp(range.color, Palette.HAZE, range.haze * k * k);
                    if (y == firstFull && rim > 0) {
                        color = Color.lerp(color, Palette.HAZE, rim);
                    }
                    layer.put(x, y, Glyphs.FULL, color, color);
                }
                if (eighths > 0 && firstFull - 1 >= 0) {
                    int edge = Color.lerp(range.color, Palette.HAZE, rim * 1.4);
                    layer.put(x, firstFull - 1, Glyphs.lowerBlock(eighths), edge);
                }
            }
        }
    }

    // --------------------------------------------------------------------- fog

    private void paintFog(ForgottenSky w, Layer layer) {
        double fog = w.atmosphere.fog;
        double time = w.time();
        int bandRows = (int) Math.max(3, w.height * (0.1 + 0.16 * fog));
        for (int y = Math.max(0, w.horizon - bandRows); y < w.horizon; y++) {
            double fromHorizon = (double) (w.horizon - 1 - y) / bandRows;
            double envelope = (1 - fromHorizon) * (1 - fromHorizon);
            for (int x = 0; x < w.width; x++) {
                double n = w.noise.fbm2(x * 0.055 + w.fogOffset * 6, y * 0.4 + time * 0.015, 3);
                double a = fog * envelope * (0.3 + 0.9 * n) * 0.8;
                if (a > 0.015) {
                    layer.tint(x, y, Palette.FOG, Math.min(0.72, a));
                }
            }
        }
    }

    // ------------------------------------------------------------ architecture

    private void paintArchitecture(ForgottenSky w, Layer layer) {
        double light = 0.82 + 0.18 * w.atmosphere.moonlight;
        double time = w.time();
        w.sceneRoot.traverse((node, wx, wy, depth) -> {
            Sprite s = node.sprite;
            if (s == null) {
                return;
            }
            boolean lamp = node.kind.equals("light");
            // Each lamp flickers on its own rhythm, derived from where it stands.
            double flicker = lamp
                ? 0.72 + 0.28 * Math.sin(time * 2.3 + wx * 1.7) * Math.sin(time * 1.1 + wy * 0.9)
                : light;
            for (int i = 0; i < s.count; i++) {
                int fg = Color.scale(s.fg[i], flicker);
                if (s.bg[i] == Layer.NONE) {
                    layer.put(wx + s.dx[i], wy + s.dy[i], s.ch[i], fg);
                } else {
                    layer.put(wx + s.dx[i], wy + s.dy[i], s.ch[i], fg, Color.scale(s.bg[i], light));
                }
            }
        });
        paintPortal(w, layer);
    }

    private void paintPortal(ForgottenSky w, Layer layer) {
        Portal portal = w.portal;
        double e = portal.energy;
        double time = w.time();
        int ox = portal.node.worldX;
        int oy = portal.node.worldY;
        for (int row = -3; row <= -2; row++) {
            for (int col = 1; col <= 5; col++) {
                double dx = col - 3;
                double dy = (row + 2.5) * 2;
                double angle = Math.atan2(dy, dx);
                double dist = Math.sqrt(dx * dx + dy * dy);
                double swirl = 0.5 + 0.5 * Math.sin(angle * 2 + time * 2.0 - dist * 1.4);
                int color = Color.lerp(Palette.PORTAL_VIOLET, Palette.PORTAL_CYAN, swirl);
                color = Color.lerp(color, Palette.PORTAL_CORE, Math.max(0, e - 0.5) * Math.max(0, 1 - dist / 2.2));
                double strength = MathUtil.clamp(e * (0.55 + 0.45 * swirl), 0, 1);
                char g = Glyphs.shade(0.14 + 0.86 * strength);
                layer.put(ox + col, oy + row, g == 0 ? ' ' : g, color, 0x06040F);
            }
        }
        // A halo that spills over the island and the air around the ring.
        if (e > 0.2) {
            double cx = portal.centerX();
            double cy = portal.centerY();
            for (int y = (int) cy - 4; y <= (int) cy + 4; y++) {
                for (int x = (int) cx - 10; x <= (int) cx + 10; x++) {
                    double dx = (x + 0.5 - cx) / ForgottenSky.ASPECT;
                    double dy = y + 0.5 - cy;
                    double a = (e - 0.2) * 0.42 * Math.exp(-(dx * dx + dy * dy) / 7.0);
                    if (a > 0.02 && y < w.horizon) {
                        layer.tint(x, y, Palette.PORTAL_VIOLET, a);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------- birds

    private void paintBirds(ForgottenSky w, Layer layer) {
        for (Bird b : w.flock.birds) {
            int row = Flock.row(b);
            if (row >= w.horizon) {
                continue;
            }
            double beat = Math.sin(b.flap);
            char g = beat > 0.35 ? 'v' : (beat < -0.35 ? '^' : '-');
            layer.put(Flock.column(b), row, g, Palette.BIRD);
        }
    }

    // --------------------------------------------------------------- particles

    /** Walks the particle linked list once and routes each particle to the layer it belongs on. */
    private void paintParticles(ForgottenSky w, Compositor c) {
        Layer sky = c.layer(Compositor.SKY);
        Layer fog = c.layer(Compositor.FOG);
        Layer front = c.layer(Compositor.PARTICLES);
        for (ParticleList.Node n = w.particles.list.head(); n != null; n = n.next) {
            Particle p = n.particle;
            int x = (int) Math.floor(p.x);
            int y = (int) Math.floor(p.y);
            double b = p.brightness;
            switch (p.type) {
                case METEOR:
                    if (y < w.horizon) {
                        sky.put(x, y, p.glyph, p.color);
                    }
                    break;
                case METEOR_TRAIL:
                    if (y < w.horizon && b > 0.05) {
                        sky.put(x, y, p.glyph, Color.lerp(Palette.SKY_LOWER, p.color, b));
                    }
                    break;
                case FOG:
                    paintFogPatch(w, fog, p);
                    break;
                case EMBER:
                    if (b > 0.1 && y < w.horizon) {
                        front.put(x, y, p.glyph, Color.scale(p.color, b * 0.8));
                    }
                    break;
                case FIREFLY:
                    if (b > 0.1) {
                        front.put(x, y, b > 0.7 ? Glyphs.BULLET : Glyphs.DOT, Color.scale(p.color, 0.35 + 0.65 * b));
                    }
                    break;
                default:
                    if (b > 0.1) {
                        front.put(x, y, p.glyph, Color.scale(p.color, b));
                    }
                    break;
            }
        }
    }

    private void paintFogPatch(ForgottenSky w, Layer fog, Particle p) {
        double rx = p.size;
        double ry = Math.max(1.0, p.size * 0.2);
        double strength = 0.42 * p.brightness * (0.35 + 0.65 * w.atmosphere.fog);
        for (int y = (int) (p.y - ry); y <= (int) (p.y + ry); y++) {
            if (y >= w.horizon) {
                break;
            }
            for (int x = (int) (p.x - rx); x <= (int) (p.x + rx); x++) {
                double dx = (x + 0.5 - p.x) / rx;
                double dy = (y + 0.5 - p.y) / ry;
                double d = dx * dx + dy * dy;
                if (d < 1) {
                    fog.tint(x, y, Palette.FOG, strength * (1 - d) * (1 - d));
                }
            }
        }
    }

    // ------------------------------------------------------------------- water

    private void paintWater(ForgottenSky w, Layer layer) {
        WaterSurface water = w.water;
        double time = w.time();
        double light = w.atmosphere.moonlight;
        double fog = w.atmosphere.fog;
        double moonX = w.moon.centerX;
        for (int r = 0; r < water.rows; r++) {
            int y = w.horizon + r;
            if (y >= w.height) {
                break;
            }
            double depth = (r + 0.5) / water.rows;
            for (int x = 0; x < w.width; x++) {
                double wave = water.wave[r][x];
                // Water absorbs light: the reflection sinks toward deep blue-black.
                int color = Color.lerp(water.reflection[r][x], Palette.WATER_DEEP, 0.36 + 0.3 * depth);
                color = Color.scale(color, 0.9 + 0.16 * wave);
                // A line of mist where the lake meets the far shore.
                if (r < 2) {
                    color = Color.lerp(color, Palette.FOG, (r == 0 ? 0.3 : 0.12) * (0.3 + 0.7 * fog));
                }

                char glyph = ' ';
                int fg = 0;

                // The moon's glitter path: a cone of sparkle widening toward the viewer.
                double spread = 2.0 + r * 1.7;
                double offset = (x + water.displacement(r, x, time) * 0.6 - moonX) / spread;
                double path = Math.exp(-offset * offset) * light;
                if (path > 0.06) {
                    color = Color.lerp(color, Palette.MOON_GLOW, path * 0.3 * (0.6 + 0.4 * wave));
                    // Smooth noise drifting with time: sparkles slide and fade, they never flash.
                    double sparkle = w.noise.value2(x * 0.8 + time * 0.9, r * 1.9 - time * 0.55);
                    double threshold = 1.0 - Math.min(1.0, path) * 0.46;
                    if (sparkle > threshold) {
                        glyph = sparkle > threshold + 0.12 ? '━' : '─';
                        fg = Color.lerp(color, Palette.WATER_GLINT, Math.min(1, path * 1.3));
                    }
                }
                // Elsewhere, short ripple marks ride the crests of the wave bands.
                if (glyph == ' ' && wave > 0.9 && ((r * 7 + (int) (time * 0.2)) % 3 != 0)) {
                    glyph = '─';
                    fg = Color.lerp(color, Palette.WATER_RIPPLE, 0.3 + 0.25 * depth);
                }
                layer.put(x, y, glyph, fg, color);
            }
        }
    }
}
