package lucid.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import lucid.entities.Bird;
import lucid.entities.Flock;
import lucid.entities.Moon;
import lucid.entities.MountainRange;
import lucid.entities.Portal;
import lucid.entities.Star;
import lucid.events.EventScheduler;
import lucid.events.EventType;
import lucid.events.WorldEvent;
import lucid.generation.IslandGenerator;
import lucid.generation.SkyGenerator;
import lucid.generation.TerrainGenerator;
import lucid.math.MathUtil;
import lucid.math.Noise;
import lucid.particles.Particle;
import lucid.particles.ParticleSystem;
import lucid.particles.ParticleType;
import lucid.physics.Atmosphere;
import lucid.physics.WaterSurface;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Glyphs;
import lucid.rendering.Palette;
import lucid.structures.ParticleList;
import lucid.structures.SceneNode;
import lucid.util.Rng;

/**
 * Dream I - The Forgotten Sky.
 *
 * This class is the simulation: it generates the world from a seed and
 * advances it in fixed steps. It never draws; {@link ForgottenSkyPainter}
 * turns this state into layers.
 *
 * Generation is deterministic. Each subsystem draws from its own random
 * stream forked from the seed, and the subsystems are always built in the
 * same order, so one seed always produces the same dream.
 */
public final class ForgottenSky implements DreamWorld {
    public static final String ID = "forgotten-sky";
    public static final double ASPECT = Flock.ASPECT;

    private final long seed;
    public final int width;
    public final int height;
    /** First water row; everything above it is sky. */
    public final int horizon;
    public final Noise noise;

    // Sky
    public final Moon moon;
    private final int[] moonBox;
    public final float[][] moonCoverage;
    public final float[][] moonGlow;
    public final int[][] skyGradient;
    public final List<Star> stars;

    // Land
    public final MountainRange[] ranges;
    public final SceneNode sceneRoot = new SceneNode("forgotten-sky", "world");
    public final List<SceneNode> islands = new ArrayList<>();
    public final SceneNode heroIsland;
    private final int[] islandBaseY;
    private final double[] islandPhase;
    private final double[] islandPeriod;
    public final Portal portal;
    private final Gate forestGate = new Gate("silent-forest", "moon gate", false);
    /** The sealed way to the void shares the same stone ring; the universe unlocks it. */
    private final Gate riftGate = new Gate("cosmic-void", "rift", true);
    private final List<Gate> gates = new ArrayList<>();

    // Life and weather
    public final WaterSurface water;
    public final Flock flock;
    public final ParticleSystem particles;
    private final Quality quality;
    public final EventScheduler events = new EventScheduler();
    public final Atmosphere atmosphere = new Atmosphere();
    private final Rng particleRng;
    private final Rng eventRng;
    private final Deque<String> eventLog = new ArrayDeque<>();

    private double time;
    private long steps;
    public double cloudOffset;
    public double fogOffset;
    private int meteorsPending;
    private double meteorTimer;
    private int meteorDirection = 1;

    private final ForgottenSkyPainter painter = new ForgottenSkyPainter();

    public ForgottenSky(long seed, int width, int height) {
        this(seed, width, height, Quality.BALANCED);
    }

    public ForgottenSky(long seed, int width, int height, Quality quality) {
        this.seed = seed;
        this.quality = quality;
        this.particles = new ParticleSystem(quality.scaled(ParticleSystem.MAX_PARTICLES, 200));
        this.width = Math.max(40, width);
        this.height = Math.max(16, height);
        this.horizon = (int) Math.round(this.height * 0.70);
        this.noise = new Noise(seed * 0x2545F4914F6CDD1DL + 99);
        Rng root = new Rng(seed);
        int w = this.width;
        int h = this.height;

        // --- 1. Composition: decide where the big shapes go before making them ---
        Rng layout = root.fork("layout");
        boolean moonLeft = layout.chance(0.5);
        double moonRadius = Math.max(2.2, h * 0.085);
        double moonX = w * (moonLeft ? layout.range(0.18, 0.27) : layout.range(0.73, 0.82));
        double moonY = Math.max(moonRadius + 1, h * layout.range(0.15, 0.21));
        double shadow = layout.chance(0.35) ? 0 : layout.range(0.42, 0.85) * (layout.chance(0.5) ? 1 : -1);
        moon = new Moon(moonX, moonY, moonRadius, shadow);
        moonCoverage = SkyGenerator.moonCoverage(moon, w, horizon, ASPECT);
        moonGlow = SkyGenerator.moonGlow(moon, w, horizon, ASPECT);
        skyGradient = SkyGenerator.skyGradient(noise, w, horizon);

        // --- 2. Stars ---
        stars = SkyGenerator.stars(root.fork("stars"), noise, w, horizon, moonCoverage);

        // --- 3. Mountains: three ranges, far to near ---
        Rng terrain = root.fork("terrain");
        ranges = new MountainRange[] {
            TerrainGenerator.range("far", terrain, w, h * 0.06, h * 0.25, 0.58, Palette.MOUNTAIN_FAR, 0.5),
            TerrainGenerator.range("mid", terrain, w, h * 0.03, h * 0.17, 0.52, Palette.MOUNTAIN_MID, 0.4),
            TerrainGenerator.range("near", terrain, w, 0.5, h * 0.085, 0.47, Palette.MOUNTAIN_NEAR, 0.15),
        };

        // --- 4. Floating islands, placed by rule and checked for spacing ---
        Rng isles = root.fork("islands");
        List<int[]> taken = new ArrayList<>();
        // The moon's exact bounding box: islands may come close, but never cover it.
        moonBox = new int[] {(int) (moonX - moonRadius * ASPECT) - 1, (int) (moonY - moonRadius),
            (int) (moonX + moonRadius * ASPECT) + 1, (int) (moonY + moonRadius)};

        IslandGenerator.Spec hero = new IslandGenerator.Spec();
        hero.name = "temple-island";
        hero.width = MathUtil.clamp((int) (w * 0.25), 18, 38);
        hero.columnHeight = MathUtil.clamp(h / 7, 3, 5);
        hero.columns = MathUtil.clamp((hero.width - 6) / 3, 3, 8);
        hero.moonDir = moonLeft ? -1 : 1;
        hero.wall = hero.width >= 30;
        int heroSurface = Math.max(hero.columnHeight + 6, (int) (h * layout.range(0.37, 0.42)));
        hero.clearance = horizon - 2 - heroSurface;
        hero.maxDepth = Math.min(hero.width * 0.24, hero.clearance - 1);
        int heroCentre = (int) (w * (moonLeft ? layout.range(0.60, 0.67) : layout.range(0.33, 0.40)));
        heroIsland = placeIsland(IslandGenerator.build(hero, isles, noise), heroCentre, heroSurface, taken, true);

        IslandGenerator.Spec gate = new IslandGenerator.Spec();
        gate.name = "portal-island";
        gate.width = MathUtil.clamp((int) (w * 0.14), 13, 22);
        gate.portal = true;
        gate.wall = gate.width >= 17;
        gate.moonDir = 0;
        int gateSurface = (int) (h * layout.range(0.49, 0.54));
        gate.clearance = horizon - 2 - gateSurface;
        gate.maxDepth = Math.max(1.5, Math.min(gate.width * 0.22, gate.clearance - 1));
        int gateCentre = (int) (w * (moonLeft ? layout.range(0.22, 0.32) : layout.range(0.68, 0.78)));
        SceneNode gateIsland = placeIsland(IslandGenerator.build(gate, isles, noise), gateCentre, gateSurface,
            taken, true);

        IslandGenerator.Spec ruin = new IslandGenerator.Spec();
        ruin.name = "ruin-island";
        ruin.width = MathUtil.clamp((int) (w * 0.10), 9, 15);
        ruin.arch = true;
        ruin.moonDir = moonLeft ? -1 : 1;
        ruin.maxDepth = ruin.width * 0.26;
        placeIsland(IslandGenerator.build(ruin, isles, noise),
            (int) (w * (moonLeft ? layout.range(0.86, 0.92) : layout.range(0.08, 0.14))),
            (int) (h * layout.range(0.22, 0.30)), taken, false);

        if (w >= 90) {
            IslandGenerator.Spec shard = new IslandGenerator.Spec();
            shard.name = "shard-island";
            shard.width = MathUtil.clamp((int) (w * 0.075), 7, 11);
            shard.wall = true;
            shard.moonDir = moonLeft ? -1 : 1;
            shard.maxDepth = shard.width * 0.3;
            placeIsland(IslandGenerator.build(shard, isles, noise),
                (int) (w * (moonLeft ? layout.range(0.41, 0.47) : layout.range(0.53, 0.59))),
                (int) (h * layout.range(0.20, 0.27)), taken, false);
        }

        islandBaseY = new int[islands.size()];
        islandPhase = new double[islands.size()];
        islandPeriod = new double[islands.size()];
        for (int i = 0; i < islands.size(); i++) {
            islandBaseY[i] = islands.get(i).y;
            islandPhase[i] = isles.range(0, Math.PI * 2);
            islandPeriod[i] = isles.range(34, 58);
        }
        portal = new Portal(gateIsland.findKind("portal"), "silent-forest");
        refreshScenePositions();
        gates.add(forestGate);
        gates.add(riftGate);
        syncGate();

        // --- 5. Water ---
        water = new WaterSurface(w, horizon, h - horizon);

        // --- 6. Birds ---
        double[][] obstacles = new double[islands.size()][];
        for (int i = 0; i < islands.size(); i++) {
            int[] b = islands.get(i).bounds();
            obstacles[i] = new double[] {b[0], b[1] * ASPECT, b[2] + 1, (b[3] + 1) * ASPECT};
        }
        int birdCount = MathUtil.clamp(w / 4, 14, 42);
        flock = new Flock(birdCount, 0, 1 * ASPECT, w, (horizon - 2) * ASPECT, obstacles,
            root.fork("flock"), noise);

        // --- 7. Particles: start with a settled population, not an empty sky ---
        particleRng = root.fork("particles");
        for (int i = 0; i < stardustTarget() * 2 / 3; i++) {
            spawnStardust(particleRng.range(0.1, 0.8));
        }
        for (int i = 0; i < dustTarget() / 2; i++) {
            spawnDust(particleRng.range(0.1, 0.8), true);
        }
        for (int i = 0; i < fireflyTarget() / 2; i++) {
            spawnFirefly(particleRng.range(0.1, 0.6));
        }
        for (int i = 0; i < fogTarget(); i++) {
            spawnFog(particleRng.range(0.1, 0.7), true);
        }

        // --- 8. The first events; each one schedules its own successor when it runs ---
        eventRng = root.fork("events");
        events.schedule(EventType.WIND_CHANGE, eventRng.range(6, 10), -eventRng.range(0.8, 2.4), true);
        events.schedule(EventType.METEOR_SHOWER, eventRng.range(11, 16), eventRng.rangeInt(4, 8), true);
        events.schedule(EventType.FOG_SHIFT, eventRng.range(17, 23), eventRng.range(0.65, 0.95), true);
        events.schedule(EventType.PORTAL_PULSE, eventRng.range(25, 31), eventRng.range(14, 20), true);
        events.schedule(EventType.LIGHT_TRANSITION, eventRng.range(33, 41), eventRng.range(0.72, 0.88), true);
    }

    /**
     * Positions an island so its bounding box clears everything already
     * placed (with a margin), nudging it through a fixed list of offsets if
     * the first position collides. Optional islands that cannot be placed
     * are dropped rather than allowed to overlap.
     */
    private SceneNode placeIsland(SceneNode island, int centreX, int surfaceY, List<int[]> taken,
                                  boolean required) {
        int[] local = island.bounds();
        int islandWidth = local[2] - local[0] + 1;
        int[][] offsets = placementOffsets();
        for (int[] offset : offsets) {
            int x = MathUtil.clamp(centreX - islandWidth / 2 + offset[0], 1, Math.max(1, width - islandWidth - 1));
            int y = surfaceY + offset[1];
            int top = y + local[1];
            int bottom = y + local[3];
            if (top < 1 || bottom > horizon - 2) {
                continue;
            }
            int[] box = {x - 3, top - 1, x + islandWidth + 2, bottom + 1};
            boolean clash = x <= moonBox[2] && x + islandWidth - 1 >= moonBox[0]
                && top <= moonBox[3] && bottom >= moonBox[1];
            for (int[] t : taken) {
                if (box[0] <= t[2] && box[2] >= t[0] && box[1] <= t[3] && box[3] >= t[1]) {
                    clash = true;
                    break;
                }
            }
            if (!clash) {
                island.x = x;
                island.y = y;
                taken.add(box);
                sceneRoot.add(island);
                islands.add(island);
                return island;
            }
        }
        if (required) {
            island.x = MathUtil.clamp(centreX - islandWidth / 2, 1, Math.max(1, width - islandWidth - 1));
            island.y = MathUtil.clamp(surfaceY, 1 - local[1], Math.max(1 - local[1], horizon - 2 - local[3]));
            sceneRoot.add(island);
            islands.add(island);
        }
        return island;
    }

    /**
     * Candidate nudges (dx, dy) for island placement, nearest first: a fixed,
     * deterministic list ordered by how far it moves the island from where
     * the composition wanted it.
     */
    private static int[][] placementOffsets() {
        List<int[]> list = new ArrayList<>();
        for (int dx = -36; dx <= 36; dx += 4) {
            for (int dy = -4; dy <= 5; dy++) {
                list.add(new int[] {dx, dy});
            }
        }
        list.sort((p, q) -> {
            int costP = Math.abs(p[0]) * 2 + Math.abs(p[1]) * 5;
            int costQ = Math.abs(q[0]) * 2 + Math.abs(q[1]) * 5;
            if (costP != costQ) {
                return Integer.compare(costP, costQ);
            }
            return p[0] != q[0] ? Integer.compare(p[0], q[0]) : Integer.compare(p[1], q[1]);
        });
        return list.toArray(new int[0][]);
    }

    private void refreshScenePositions() {
        sceneRoot.traverse((node, wx, wy, depth) -> { });
    }

    // ------------------------------------------------------------------ update

    @Override
    public void update(double dt) {
        time += dt;
        steps++;
        atmosphere.update(dt);

        // Run every event that has come due. O(1) to check, O(log n) to remove.
        WorldEvent due;
        while ((due = events.pollDue(time)) != null) {
            execute(due);
        }

        for (Star s : stars) {
            s.x += s.drift * dt;
            if (s.x >= width) {
                s.x -= width;
            }
        }
        cloudOffset += atmosphere.wind * dt * 0.012;
        fogOffset += atmosphere.wind * dt * 0.03;

        // Islands bob: one assignment on the island node moves its whole subtree.
        for (int i = 0; i < islands.size(); i++) {
            double wave = Math.sin(time * Math.PI * 2 / islandPeriod[i] + islandPhase[i]);
            islands.get(i).y = islandBaseY[i] + (int) Math.round(wave * 0.62);
        }
        refreshScenePositions();
        portal.update(dt, time);
        syncGate();

        flock.update(dt, time, atmosphere.wind);
        emit(dt);
        particles.update(dt, time, atmosphere.wind, width, height, horizon);
    }

    private void syncGate() {
        forestGate.x = portal.centerX();
        forestGate.y = portal.centerY();
        forestGate.energy = portal.energy;
        riftGate.x = forestGate.x;
        riftGate.y = forestGate.y;
        riftGate.energy = portal.energy;
    }

    private void execute(WorldEvent e) {
        EventType type = (EventType) e.type;
        switch (type) {
            case METEOR_SHOWER:
                meteorsPending += (int) e.magnitude;
                meteorDirection = eventRng.chance(0.5) ? 1 : -1;
                meteorTimer = 0;
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(40, 80), eventRng.rangeInt(4, 9), true);
                }
                break;
            case FOG_SHIFT:
                atmosphere.fogTarget = e.magnitude;
                if (e.recurring) {
                    double next = e.magnitude > 0.5 ? eventRng.range(0.08, 0.3) : eventRng.range(0.6, 0.95);
                    events.schedule(type, time + eventRng.range(28, 55), next, true);
                }
                break;
            case WIND_CHANGE:
                atmosphere.windTarget = e.magnitude;
                if (e.recurring) {
                    double next = (eventRng.chance(0.5) ? 1 : -1) * eventRng.range(0.4, 2.8);
                    events.schedule(type, time + eventRng.range(22, 45), next, true);
                }
                break;
            case PORTAL_PULSE:
                portal.activate(time, e.magnitude);
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(55, 95), eventRng.range(14, 22), true);
                }
                break;
            case LIGHT_TRANSITION:
                atmosphere.moonlightTarget = e.magnitude;
                if (e.recurring) {
                    double next = e.magnitude > 1 ? eventRng.range(0.72, 0.9) : eventRng.range(1.05, 1.22);
                    events.schedule(type, time + eventRng.range(40, 75), next, true);
                }
                break;
            default:
                break;
        }
        eventLog.addFirst(String.format("%.1fs %s", time, type.description));
        while (eventLog.size() > 4) {
            eventLog.removeLast();
        }
    }

    // --------------------------------------------------------------- particles

    private int stardustTarget() {
        return quality.scaled(Math.max(8, width / 6), 6);
    }

    private int dustTarget() {
        return quality.scaled(Math.max(6, width / 9), 4);
    }

    private int fireflyTarget() {
        return 5 + islands.size() * 3;
    }

    private int fogTarget() {
        return (int) (3 + atmosphere.fog * 12);
    }

    /** Keeps each ambient population near its target; spawn chance is per second. */
    private void emit(double dt) {
        if (particles.count(ParticleType.STARDUST) < stardustTarget() && particleRng.chance(dt * 3.5)) {
            spawnStardust(0);
        }
        if (particles.count(ParticleType.DUST) < dustTarget() && particleRng.chance(dt * 2.5)) {
            spawnDust(0, false);
        }
        if (particles.count(ParticleType.FIREFLY) < fireflyTarget() && particleRng.chance(dt * 2.0)) {
            spawnFirefly(0);
        }
        if (particles.count(ParticleType.FOG) < fogTarget() && particleRng.chance(dt * 1.5)) {
            spawnFog(0, false);
        }
        // Crumbs of rock fall from under the islands now and then: it is what tells the eye they float.
        if (particles.count(ParticleType.EMBER) < islands.size() * 3 && particleRng.chance(dt * 1.6)) {
            SceneNode island = islands.get(particleRng.nextInt(islands.size()));
            int[] b = island.bounds();
            double span = Math.max(1, (b[2] - b[0]) * 0.5);
            particles.spawn(ParticleType.EMBER,
                (b[0] + b[2]) / 2.0 + particleRng.range(-span * 0.5, span * 0.5), b[3] + 0.5,
                atmosphere.wind * 0.15, particleRng.range(1.1, 2.0), particleRng.range(1.6, 2.8),
                particleRng.chance(0.3) ? Glyphs.DOT : '.', Palette.LIP, particleRng.nextDouble());
        }
        if (portal.energy > 0.25 && particleRng.chance(dt * portal.energy * 14)) {
            double angle = particleRng.range(0, Math.PI * 2);
            int color = particleRng.chance(0.5) ? Palette.PORTAL_VIOLET : Palette.PORTAL_CYAN;
            particles.spawn(ParticleType.PORTAL_SPARK,
                portal.centerX() + Math.cos(angle) * 1.5, portal.centerY() + Math.sin(angle) * 0.8,
                Math.cos(angle) * 2.6, Math.sin(angle) * 1.1, particleRng.range(1.5, 3.2),
                particleRng.chance(0.3) ? Glyphs.SPARK : Glyphs.DOT, color, particleRng.nextDouble());
        }
        if (meteorsPending > 0) {
            meteorTimer -= dt;
            if (meteorTimer <= 0) {
                spawnMeteor();
                meteorsPending--;
                meteorTimer = eventRng.range(0.25, 1.1);
            }
        }
    }

    private static final char[] STARDUST_GLYPHS = {'·', '·', '.', '+', '✦'};
    private static final int[] STARDUST_COLORS = {Palette.STAR_SILVER, Palette.STAR_LAVENDER, Palette.STAR_BLUE};

    private void spawnStardust(double ageFraction) {
        Particle p = particles.spawn(ParticleType.STARDUST,
            particleRng.range(0, width), particleRng.range(0, horizon * 0.85),
            particleRng.range(-0.25, 0.25), particleRng.range(0.2, 0.65),
            particleRng.range(7, 14), particleRng.pick(STARDUST_GLYPHS),
            particleRng.pick(STARDUST_COLORS), particleRng.nextDouble());
        age(p, ageFraction);
    }

    private void spawnDust(double ageFraction, boolean anywhere) {
        double x = anywhere ? particleRng.range(0, width)
            : (atmosphere.wind >= 0 ? particleRng.range(-4, width * 0.6) : particleRng.range(width * 0.4, width + 4));
        Particle p = particles.spawn(ParticleType.DUST,
            x, particleRng.range(horizon * 0.55, height - 1),
            particleRng.range(-0.3, 0.3), particleRng.range(-0.06, 0.06),
            particleRng.range(9, 16), '.', Palette.DUST, particleRng.nextDouble());
        age(p, ageFraction);
    }

    private void spawnFirefly(double ageFraction) {
        SceneNode home = islands.get(particleRng.nextInt(islands.size()));
        int[] b = home.bounds();
        Particle p = particles.spawn(ParticleType.FIREFLY,
            particleRng.range(b[0], b[2] + 1), home.worldY - particleRng.range(0.5, 4.5),
            particleRng.range(-0.5, 0.5), particleRng.range(-0.2, 0.2),
            particleRng.range(9, 18), Glyphs.DOT, Palette.WARM, particleRng.nextDouble());
        age(p, ageFraction);
    }

    private void spawnFog(double ageFraction, boolean anywhere) {
        double x = anywhere ? particleRng.range(0, width)
            : (atmosphere.wind >= 0 ? particleRng.range(-10, width * 0.5) : particleRng.range(width * 0.5, width + 10));
        Particle p = particles.spawn(ParticleType.FOG,
            x, horizon - particleRng.range(0.5, Math.max(1.5, height * 0.16)),
            particleRng.range(-0.2, 0.2), 0, particleRng.range(18, 36), ' ', Palette.FOG,
            particleRng.nextDouble());
        if (p != null) {
            p.size = particleRng.range(6, 13);
        }
        age(p, ageFraction);
    }

    private void spawnMeteor() {
        double x = meteorDirection > 0 ? eventRng.range(0, width * 0.7) : eventRng.range(width * 0.3, width);
        particles.spawn(ParticleType.METEOR, x, eventRng.range(0, horizon * 0.3),
            meteorDirection * eventRng.range(30, 46), eventRng.range(8, 14), 3.0,
            Glyphs.SPARK, Palette.METEOR, eventRng.nextDouble());
    }

    private static void age(Particle p, double fraction) {
        if (p != null) {
            p.age = p.life * fraction;
        }
    }

    // ----------------------------------------------------------- DreamWorld API

    @Override
    public void render(Compositor compositor, FrameBuffer target) {
        painter.render(this, compositor, target);
    }

    @Override
    public boolean triggerEvent(String name) {
        EventType type = EventType.fromCommand(name);
        if (type == null) {
            return false;
        }
        double magnitude;
        switch (type) {
            case METEOR_SHOWER:
                magnitude = 7;
                break;
            case FOG_SHIFT:
                magnitude = atmosphere.fogTarget > 0.5 ? 0.1 : 0.9;
                break;
            case WIND_CHANGE:
                magnitude = atmosphere.windTarget >= 0 ? -2.2 : 2.2;
                break;
            case PORTAL_PULSE:
                magnitude = 16;
                break;
            default:
                magnitude = atmosphere.moonlightTarget > 1 ? 0.75 : 1.2;
                break;
        }
        // Even manual events go through the priority queue: due "now", run on the next step.
        events.schedule(type, time, magnitude, false);
        return true;
    }

    @Override
    public List<String> eventNames() {
        List<String> names = new ArrayList<>();
        for (EventType t : EventType.values()) {
            names.add(t.command);
        }
        return names;
    }

    @Override
    public boolean setWeather(String name) {
        if ("fog".equalsIgnoreCase(name)) {
            atmosphere.fogTarget = 0.95;
            return true;
        }
        if ("clear".equalsIgnoreCase(name)) {
            atmosphere.fogTarget = 0.05;
            return true;
        }
        return false;
    }

    @Override
    public List<Gate> gates() {
        return gates;
    }

    @Override
    public void awakenGate(String target) {
        if (forestGate.target.equals(target) || riftGate.target.equals(target)) {
            portal.activate(time, 8);
        }
    }

    @Override
    public String tagline() {
        return "ruins adrift above a moonlit lake";
    }

    @Override
    public ParticleSystem particles() {
        return particles;
    }

    @Override
    public EventScheduler events() {
        return events;
    }

    @Override
    public int[] eventAnchor(WorldEvent next) {
        switch ((EventType) next.type) {
            case METEOR_SHOWER:
                return new int[] {width / 2, 3};
            case FOG_SHIFT:
                return new int[] {(int) (width * 0.3), horizon - 2};
            case WIND_CHANGE:
                return new int[] {(int) (width * 0.68), (int) (horizon * 0.35)};
            case PORTAL_PULSE:
                return new int[] {(int) portal.centerX(), (int) portal.centerY() - 2};
            default:
                return new int[] {(int) moon.centerX, (int) (moon.centerY + moon.radius) + 1};
        }
    }

    @Override
    public void describeStats(List<String> lines) {
        lines.add("Birds          " + flock.size());
        lines.add("Scene nodes    " + sceneRoot.count());
        lines.add("Hash queries   " + flock.lastQueries + " / step");
        lines.add(String.format("  candidates   %.1f / query",
            flock.lastQueries == 0 ? 0.0 : (double) flock.lastCandidates / flock.lastQueries));
    }

    /** Most recent executed events, newest first. */
    @Override
    public Iterable<String> recentEvents() {
        return eventLog;
    }

    public int meteorsPending() {
        return meteorsPending;
    }

    @Override
    public long stateHash() {
        long h = seed ^ 0x6A09E667F3BCC909L;
        h = mix(h, steps);
        h = mix(h, Double.doubleToLongBits(time));
        for (Bird b : flock.birds) {
            h = mix(h, Double.doubleToLongBits(b.position.x));
            h = mix(h, Double.doubleToLongBits(b.position.y));
            h = mix(h, Double.doubleToLongBits(b.velocity.x));
        }
        for (ParticleList.Node n = particles.list.head(); n != null; n = n.next) {
            h = mix(h, n.particle.id);
            h = mix(h, Double.doubleToLongBits(n.particle.x));
            h = mix(h, Double.doubleToLongBits(n.particle.y));
        }
        h = mix(h, Double.doubleToLongBits(atmosphere.wind));
        h = mix(h, Double.doubleToLongBits(atmosphere.fog));
        h = mix(h, Double.doubleToLongBits(atmosphere.moonlight));
        h = mix(h, Double.doubleToLongBits(portal.energy));
        h = mix(h, events.size());
        if (events.peek() != null) {
            h = mix(h, Double.doubleToLongBits(events.peek().time));
        }
        for (SceneNode island : islands) {
            h = mix(h, island.x * 31L + island.y);
        }
        h = mix(h, stars.size());
        h = mix(h, particleRng.state());
        h = mix(h, eventRng.state());
        return h;
    }

    /** Fingerprint of the generated (static) world only: layout, terrain, stars, architecture. */
    public long generationHash() {
        long h = seed;
        h = mix(h, Double.doubleToLongBits(moon.centerX));
        h = mix(h, Double.doubleToLongBits(moon.shadowOffset));
        for (MountainRange r : ranges) {
            for (double v : r.heights) {
                h = mix(h, Double.doubleToLongBits(v));
            }
        }
        for (Star s : stars) {
            h = mix(h, s.y * 1000L + (long) s.x);
        }
        h = mix(h, sceneRoot.count());
        for (SceneNode island : islands) {
            h = mix(h, island.x * 31L + island.y);
            h = mix(h, island.count());
        }
        return h;
    }

    private static long mix(long h, long v) {
        h ^= v + 0x9E3779B97F4A7C15L + (h << 6) + (h >>> 2);
        return h * 0xBF58476D1CE4E5B9L;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "The Forgotten Sky";
    }

    @Override
    public long seed() {
        return seed;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public double time() {
        return time;
    }

    @Override
    public long steps() {
        return steps;
    }

    @Override
    public int particleCount() {
        return particles.size();
    }

    /** Birds plus every node of the scene tree. */
    @Override
    public int entityCount() {
        return flock.size() + sceneRoot.count();
    }

    @Override
    public int scheduledEventCount() {
        return events.size();
    }
}
