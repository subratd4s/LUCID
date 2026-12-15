package lucid.world.cosmos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import lucid.algorithms.Gravity;
import lucid.events.EventScheduler;
import lucid.events.WorldEvent;
import lucid.math.MathUtil;
import lucid.math.Noise;
import lucid.particles.Particle;
import lucid.particles.ParticleSystem;
import lucid.particles.ParticleType;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Glyphs;
import lucid.structures.CircularBuffer;
import lucid.structures.ParticleList;
import lucid.util.Rng;
import lucid.world.DreamWorld;
import lucid.world.Gate;
import lucid.world.Quality;

/**
 * Dream III - The Cosmic Void.
 *
 * A black hole, the accretion disc of several hundred bodies orbiting it, a
 * few larger wanderers that leave trails, and small star clusters that fall
 * in and are pulled apart. Every body attracts every other body; the forces
 * come from a quadtree and the Barnes-Hut approximation (or, on request, the
 * direct all-pairs sum), and the motion from a leapfrog integrator. See
 * {@link GravitySim}.
 *
 * This class is the dream around that physics: it generates the scene from a
 * seed, decides what happens to bodies that reach the hole or leave, keeps
 * the population topped up, runs the events, and steers the dust. It never
 * draws; {@link CosmicVoidPainter} turns this state into layers.
 *
 * Units. The simulation plane uses square "world units" with the disc about
 * 100 units in radius. The camera sits on the hole and looks at the orbital
 * plane obliquely, so on screen
 *
 *     column = centreX + (x - hole.x) * kx        kx = 2 * scale
 *     row    = centreY + (y - hole.y) * ky        ky = scale * TILT
 *
 * (a character is twice as tall as it is wide, hence the 2). Circular orbits
 * therefore appear as flat ellipses. Positive y is toward the viewer: a body
 * with y above the hole's is behind it and can be hidden by it.
 *
 * Honesty note: this is Newtonian gravity. The "black hole" is a very heavy
 * point mass that swallows what comes within its radius. There is no general
 * relativity here: no light bending, no time dilation, no real horizon.
 */
public final class CosmicVoid implements DreamWorld {
    public static final String ID = "cosmic-void";

    /** Vertical squash of the orbital plane as seen by the camera (sine of the viewing angle). */
    public static final double TILT = 0.38;
    public static final double HOLE_MASS = 6400;
    /** Bodies closer to the hole than this are captured. Also the radius the hole is drawn with. */
    public static final double HOLE_RADIUS = 10;
    public static final double DISC_INNER = 15;
    public static final double DISC_OUTER = 96;
    /** Bodies farther from the hole than this have escaped and are removed. */
    public static final double BOUNDARY = 240;
    /** Distance at which arrivals and meteors enter. */
    public static final double ENTRY_RADIUS = 170;
    public static final double SOFTENING = 1.5;
    /** A cluster star farther than this from its core no longer belongs to it. */
    public static final double STRIP_RADIUS = 16;
    /** A cluster star looks its core up in the id map once every this many steps. */
    public static final int MEMBERSHIP_EVERY = 8;
    public static final int TRAIL_CAPACITY = 96;
    /** A tracked body records its position every this many steps. */
    public static final int TRAIL_EVERY = 2;

    /** Empty rings in the disc {inner, outer}: generated and replenished bodies avoid these radii. */
    private static final double[][] GAPS = {{32.5, 36.5}, {55, 60}};
    /** Shape of the disc: radius = inner + (outer - inner) * u^PROFILE for uniform u, so more bodies lie inward. */
    private static final double PROFILE = 1.6;
    /** Number of equal-width rings the disc is divided into when deciding where to replace lost bodies. */
    private static final int RINGS = 9;

    private final long seed;
    public final int width;
    public final int height;
    private final Quality quality;
    public final Noise noise;

    // Camera
    public final double centreX;
    public final double centreY;
    /** Rows per world unit before the tilt is applied. */
    public final double scale;
    public final double kx;
    public final double ky;
    /** +1 or -1: the direction everything orbits in. */
    public final int spin;

    // Physics
    public final GravitySim sim = new GravitySim(SOFTENING);
    public final Body hole;
    /** The bodies that own a trail, in creation order. */
    public final List<Body> tracked = new ArrayList<>();
    private final List<Body> newlyDead = new ArrayList<>();
    private int selectedId;
    private final int targetPopulation;
    private final int wandererCap;
    private final int clusterStars;
    private double spawnBudget;
    private final int[] ringCount = new int[RINGS];
    private double gScale = 1.0;
    private double gTarget = 1.0;
    public long captured;
    public long escaped;
    public long merged;
    public long stripped;
    public long spawned;
    public long meteorsPassed;
    private GravityBenchmark.Result lastBenchmark;

    // Atmosphere
    public final ParticleSystem particles;
    public final EventScheduler events = new EventScheduler();
    private final Rng spawnRng;
    private final Rng particleRng;
    private final Rng eventRng;
    private final Deque<String> eventLog = new ArrayDeque<>();
    private int meteorsPending;
    private double meteorTimer;
    private int meteorSide = 1;
    private int arrivalSide = -1;
    private double dustLevel = 1.0;
    private double weatherDust = 1.0;
    private double surgeUntil = -1;
    private double nebulaWarmth = 0.25;
    private double nebulaWarmTarget = 0.25;
    /** Brightening of the hole's ring after it swallows something, 0..about 2. */
    private double flare;
    /** Simulation time at which the last gravity shift began, or negative. */
    private double rippleStart = -100;

    // Gates
    private final Gate hollowGate = new Gate("silent-forest", "hollow gate", false);
    private final Gate riftGate = new Gate("forgotten-sky", "rift", true);
    private final List<Gate> gates = new ArrayList<>();
    private double hollowFlareUntil = -1;
    private double riftFlareUntil = -1;
    private long riftRuns;
    private boolean riftSignal;

    private double time;
    private long steps;

    private final CosmicVoidPainter painter;

    public CosmicVoid(long seed, int width, int height) {
        this(seed, width, height, Quality.BALANCED);
    }

    public CosmicVoid(long seed, int width, int height, Quality quality) {
        this.seed = seed;
        this.quality = quality;
        this.width = Math.max(40, width);
        this.height = Math.max(16, height);
        this.noise = new Noise(seed * 0x2545F4914F6CDD1DL + 303);
        this.particles = new ParticleSystem(quality.scaled(ParticleSystem.MAX_PARTICLES, 200));
        int w = this.width;
        int h = this.height;

        // --- 1. Camera: fit the disc to the screen, but never shrink the hole to a speck ---
        centreX = w / 2.0;
        centreY = h / 2.0;
        scale = MathUtil.clamp(Math.min(w * 0.235, h * 0.47 / TILT) / 100.0, 0.24, 0.60);
        kx = 2 * scale;
        ky = scale * TILT;

        Rng root = new Rng(seed);
        Rng layout = root.fork("layout");
        spin = layout.chance(0.5) ? 1 : -1;
        boolean gateLeft = layout.chance(0.5);
        hollowGate.x = Math.round(w * (gateLeft ? 0.12 : 0.88));
        hollowGate.y = Math.max(2, Math.round(h * 0.19));
        riftGate.x = Math.round(w * (gateLeft ? 0.87 : 0.13));
        riftGate.y = Math.min(h - 3, Math.round(h * 0.80));
        hollowGate.energy = 0.3;
        riftGate.energy = 0.1;
        gates.add(hollowGate);
        gates.add(riftGate);

        // --- 2. Population targets ---
        int base;
        switch (quality) {
            case LOW:
                base = 220;
                break;
            case HIGH:
                base = 800;
                break;
            default:
                base = 420;
                break;
        }
        targetPopulation = (int) Math.round(base * MathUtil.clamp(w / 120.0, 0.7, 1.5));
        wandererCap = w >= 140 ? 6 : 5;
        clusterStars = quality.scaled(16, 9);

        // --- 3. The hole: body number 1, simply the heaviest body there is ---
        hole = sim.add(BodyKind.HOLE, 0, 0, 0, 0, HOLE_MASS, HOLE_RADIUS, VoidPalette.BLACK);

        // --- 4. Larger bodies first, so their ids are small and easy to type ---
        Rng bodiesRng = root.fork("bodies");
        for (int i = 0; i < wandererCap - 1; i++) {
            spawnWanderer(bodiesRng, false, 0);
        }
        spawnCluster(bodiesRng, true, 0);

        // --- 5. The accretion disc: near-circular orbits, v = sqrt(G M / r) ---
        while (population() < targetPopulation) {
            spawnDiscBody(bodiesRng, discRadius(bodiesRng));
        }
        for (Body b : sim.bodies) {
            b.age = 10; // the initial population is fully visible from the first frame
        }
        selectedId = tracked.isEmpty() ? hole.id : tracked.get(0).id;
        sim.traceId = selectedId;
        sim.computeForces();

        // --- 6. Dust: start with a settled population ---
        spawnRng = root.fork("spawn");
        particleRng = root.fork("particles");
        for (int i = 0; i < dustTarget() * 3 / 4; i++) {
            Particle p = spawnDust(-1, 0);
            if (p != null) {
                p.age = p.life * particleRng.range(0.1, 0.8);
            }
        }

        // --- 7. The first events; each one schedules its own successor when it runs ---
        eventRng = root.fork("events");
        events.schedule(VoidEvent.GRAVITY_SHIFT, eventRng.range(8, 12), eventRng.range(1.08, 1.18), true);
        events.schedule(VoidEvent.METEOR_SHOWER, eventRng.range(14, 20), eventRng.rangeInt(5, 9), true);
        events.schedule(VoidEvent.DUST_SURGE, eventRng.range(23, 29), eventRng.range(18, 26), true);
        events.schedule(VoidEvent.ARRIVAL, eventRng.range(31, 38), 1, true);
        events.schedule(VoidEvent.LIGHT_TRANSITION, eventRng.range(41, 49), eventRng.range(0.7, 1.0), true);
        events.schedule(VoidEvent.RIFT, eventRng.range(53, 64), eventRng.range(10, 14), true);

        painter = new CosmicVoidPainter(this, root.fork("stars"));
    }

    // -------------------------------------------------------------- generation

    /** A radius drawn from the disc's profile: denser toward the hole, with two empty rings. */
    private double discRadius(Rng rng) {
        while (true) {
            double r = DISC_INNER + (DISC_OUTER - DISC_INNER) * Math.pow(rng.nextDouble(), PROFILE);
            if (!inGap(r)) {
                return r;
            }
        }
    }

    private static boolean inGap(double r) {
        for (double[] gap : GAPS) {
            if (r > gap[0] && r < gap[1]) {
                return true;
            }
        }
        return false;
    }

    /** Fraction of the disc's bodies that the profile puts inside radius r. */
    private static double profileFraction(double r) {
        double u = MathUtil.clamp((r - DISC_INNER) / (DISC_OUTER - DISC_INNER), 0, 1);
        return Math.pow(u, 1 / PROFILE);
    }

    /**
     * Where a replacement body should go: the ring of the disc that is
     * furthest below its share of the population. Bodies are lost unevenly
     * (the rim is scattered away, the inner edge is swallowed), so refilling
     * by the profile alone would slowly change the disc's shape. O(n), but
     * only run when a body is actually spawned.
     */
    private double neediestRadius(Rng rng) {
        java.util.Arrays.fill(ringCount, 0);
        double ringWidth = (DISC_OUTER - DISC_INNER) / RINGS;
        List<Body> bodies = sim.bodies;
        for (int i = 1; i < bodies.size(); i++) {
            Body b = bodies.get(i);
            int ring = (int) Math.floor((Math.hypot(b.x - hole.x, b.y - hole.y) - DISC_INNER) / ringWidth);
            if (ring >= 0 && ring < RINGS && b.kind != BodyKind.METEOR) {
                ringCount[ring]++;
            }
        }
        int neediest = 0;
        double worst = Double.NEGATIVE_INFINITY;
        for (int k = 0; k < RINGS; k++) {
            double inner = DISC_INNER + k * ringWidth;
            double share = (profileFraction(inner + ringWidth) - profileFraction(inner)) * targetPopulation;
            if (share - ringCount[k] > worst) {
                worst = share - ringCount[k];
                neediest = k;
            }
        }
        while (true) {
            double r = DISC_INNER + (neediest + rng.nextDouble()) * ringWidth;
            if (!inGap(r)) {
                return r;
            }
        }
    }

    private double eps2() {
        return SOFTENING * SOFTENING;
    }

    /**
     * Adds a body at distance r and the given angle from the hole, moving
     * tangentially (in the disc's direction) at {@code speed} with an extra
     * radial component. All relative to the hole, which may itself be moving.
     */
    private Body place(BodyKind kind, double r, double angle, double speed, double radialSpeed, int direction,
                       double mass, double radius, int color) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double vx = -sin * speed * direction + cos * radialSpeed;
        double vy = cos * speed * direction + sin * radialSpeed;
        return sim.add(kind, hole.x + cos * r, hole.y + sin * r, hole.vx + vx, hole.vy + vy, mass, radius, color);
    }

    /** One small disc body on a near-circular orbit: circular speed with a little eccentricity noise. */
    private Body spawnDiscBody(Rng rng, double r) {
        double circular = Gravity.circularSpeed(sim.g, hole.mass, r, eps2());
        Body b = place(BodyKind.DISC, r, rng.range(0, Math.PI * 2), circular * (1 + rng.range(-0.02, 0.02)),
            circular * rng.range(-0.02, 0.02), spin, rng.range(0.01, 0.05), 0.25, VoidPalette.DISC_VIOLET);
        spawned++;
        return b;
    }

    private static final int[] WANDERER_COLORS = {
        VoidPalette.WANDERER_SILVER, VoidPalette.WANDERER_LAVENDER, VoidPalette.WANDERER_AMBER,
        VoidPalette.WANDERER_ROSE, VoidPalette.WANDERER_SILVER, VoidPalette.WANDERER_LAVENDER
    };

    /**
     * A larger body on an eccentric orbit. It starts at its farthest point
     * moving slower than circular speed, so it falls inward: with speed
     * f * v_circular at distance r the nearest approach is r f^2 / (2 - f^2).
     *
     * @param entering true for a newcomer that starts off screen on a deeper orbit
     * @param side     which screen edge a newcomer enters from (-1 left, +1 right)
     */
    private Body spawnWanderer(Rng rng, boolean entering, int side) {
        double r;
        double angle;
        double f;
        if (entering) {
            r = rng.range(125, 150);
            angle = rng.range(-0.3, 0.3) + (side < 0 ? Math.PI : 0);
            f = rng.range(0.50, 0.68);
        } else {
            r = rng.range(45, 92);
            angle = rng.range(0, Math.PI * 2);
            f = rng.range(0.72, 0.95);
        }
        double mass = rng.range(2, 6);
        int color = WANDERER_COLORS[(tracked.size() + rng.nextInt(2)) % WANDERER_COLORS.length];
        Body b = place(BodyKind.WANDERER, r, angle, f * Gravity.circularSpeed(sim.g, hole.mass, r, eps2()), 0, spin,
            mass, 0.9 + mass * 0.1, color);
        b.trail = new CircularBuffer(TRAIL_CAPACITY);
        tracked.add(b);
        return b;
    }

    /** A heavy body on an open (hyperbolic) path: it swings past the hole once and leaves for good. */
    private Body spawnVisitor(Rng rng, int side) {
        double r = ENTRY_RADIUS;
        double angle = rng.range(-0.3, 0.3) + (side < 0 ? Math.PI : 0);
        double speed = Gravity.escapeSpeed(sim.g, hole.mass, r, eps2()) * rng.range(1.08, 1.2);
        double tangential = speed * rng.range(60, 100) / r;
        double radial = -Math.sqrt(speed * speed - tangential * tangential);
        Body b = place(BodyKind.WANDERER, r, angle, tangential, radial, spin, rng.range(2, 4), 1.2,
            VoidPalette.WANDERER_SILVER);
        b.trail = new CircularBuffer(TRAIL_CAPACITY);
        tracked.add(b);
        return b;
    }

    /**
     * A small star cluster: a massive core and stars on circular orbits
     * around it, all sharing the core's motion around the hole.
     *
     * @param bound true for a satellite on a closed eccentric orbit; false for
     *              a cluster on a near-parabolic path that passes once
     */
    private Body spawnCluster(Rng rng, boolean bound, int side) {
        Body core;
        if (bound) {
            double r = rng.range(80, 92);
            double f = rng.range(0.78, 0.88);
            core = place(BodyKind.CORE, r, rng.range(0, Math.PI * 2),
                f * Gravity.circularSpeed(sim.g, hole.mass, r, eps2()), 0, spin, 40, 1.6, VoidPalette.CORE);
        } else {
            // Near-parabolic: total speed just above escape speed. For a parabola the angular
            // momentum L and the nearest approach q are related by L^2 = 2 G M q, so choosing
            // q fixes the tangential part of the velocity, L / r.
            double r = ENTRY_RADIUS;
            double angle = rng.range(-0.3, 0.3) + (side < 0 ? Math.PI : 0);
            double speed = Gravity.escapeSpeed(sim.g, hole.mass, r, eps2()) * rng.range(1.0, 1.06);
            double q = rng.range(30, 55);
            double tangential = Math.sqrt(2 * sim.g * hole.mass * q) / r;
            double radial = -Math.sqrt(Math.max(0, speed * speed - tangential * tangential));
            core = place(BodyKind.CORE, r, angle, tangential, radial, spin, 30, 1.5, VoidPalette.CORE_MAGENTA);
        }
        core.trail = new CircularBuffer(TRAIL_CAPACITY);
        tracked.add(core);
        int starColor = bound ? VoidPalette.CLUSTER_STAR : VoidPalette.CLUSTER_STAR_ROSE;
        int turn = rng.chance(0.5) ? 1 : -1;
        for (int i = 0; i < clusterStars; i++) {
            double r = rng.range(2.0, 5.0);
            double angle = rng.range(0, Math.PI * 2);
            double v = Gravity.circularSpeed(sim.g, core.mass, r, eps2()) * turn;
            Body star = sim.add(BodyKind.MEMBER, core.x + Math.cos(angle) * r, core.y + Math.sin(angle) * r,
                core.vx - Math.sin(angle) * v, core.vy + Math.cos(angle) * v, rng.range(0.02, 0.06), 0.25, starColor);
            star.coreId = core.id;
        }
        return core;
    }

    /** A meteor: a tiny, fast body on an open trajectory that the hole bends as it passes. */
    private void spawnMeteor() {
        double r = ENTRY_RADIUS;
        double angle = eventRng.range(-0.55, 0.55) + (meteorSide < 0 ? Math.PI : 0);
        double speed = Gravity.escapeSpeed(sim.g, hole.mass, r, eps2()) * eventRng.range(1.25, 1.6);
        double tangential = speed * eventRng.range(25, 115) / r;
        double radial = -Math.sqrt(speed * speed - tangential * tangential);
        place(BodyKind.METEOR, r, angle, tangential, radial, spin, 0.004, 0.2, VoidPalette.METEOR);
    }

    // ------------------------------------------------------------------ update

    @Override
    public void update(double dt) {
        time += dt;
        steps++;

        // Run every event that has come due. O(1) to check, O(log n) to remove.
        WorldEvent due;
        while ((due = events.pollDue(time)) != null) {
            execute(due);
        }

        // Gravity "breathes": G eases toward its target so orbits tighten or relax gradually.
        gScale = MathUtil.approach(gScale, gTarget, 0.12, dt);
        sim.g = gScale;
        flare = MathUtil.approach(flare, 0, 1.1, dt);
        nebulaWarmth = MathUtil.approach(nebulaWarmth, nebulaWarmTarget, 0.15, dt);

        sim.traceId = selectedId;
        sim.step(dt);

        resolveEncounters();
        checkMemberships();
        if (!newlyDead.isEmpty()) {
            sim.removeDead();
            tracked.removeIf(b -> b.dead);
            newlyDead.clear();
            if (sim.find(selectedId) == null) {
                selectedId = tracked.isEmpty() ? hole.id : tracked.get(0).id;
            }
        }
        replenish(dt);
        if (steps % TRAIL_EVERY == 0) {
            for (int i = 0; i < tracked.size(); i++) {
                Body b = tracked.get(i);
                b.trail.push(b.x - hole.x, b.y - hole.y); // as seen from the hole, like everything on screen
            }
        }
        sim.traceId = selectedId;
        sim.refresh();

        updateGates(dt);
        emit(dt);
        steerDust();
        particles.update(dt, time, 0, width, height, height + 8);
    }

    /**
     * Decides the fate of bodies after a step: those inside the hole's
     * radius are captured (their mass and momentum pass to the hole), those
     * beyond the boundary have escaped, and heavy bodies that touch merge.
     */
    private void resolveEncounters() {
        List<Body> bodies = sim.bodies;
        double capture2 = HOLE_RADIUS * HOLE_RADIUS;
        double boundary2 = BOUNDARY * BOUNDARY;
        for (int i = 1; i < bodies.size(); i++) {
            Body b = bodies.get(i);
            double dx = b.x - hole.x;
            double dy = b.y - hole.y;
            double d2 = dx * dx + dy * dy;
            if (d2 < capture2) {
                absorb(hole, b);
                captured++;
                flare = Math.min(2.0, flare + (b.mass > 1 ? 1.4 : 0.35));
                captureSparks(b);
            } else if (d2 > boundary2) {
                b.dead = true;
                newlyDead.add(b);
                if (b.kind == BodyKind.METEOR) {
                    meteorsPassed++;
                } else {
                    escaped++;
                }
            }
        }
        // Heavy bodies are few, so checking every pair of them is cheap.
        for (int i = 0; i < tracked.size(); i++) {
            Body a = tracked.get(i);
            for (int j = i + 1; j < tracked.size() && !a.dead; j++) {
                Body b = tracked.get(j);
                if (b.dead) {
                    continue;
                }
                double dx = b.x - a.x;
                double dy = b.y - a.y;
                double reach = (a.radius + b.radius) * 0.6; // they must overlap well, not merely graze
                if (dx * dx + dy * dy < reach * reach) {
                    if (a.mass >= b.mass) {
                        absorb(a, b);
                    } else {
                        absorb(b, a);
                    }
                    merged++;
                }
            }
        }
    }

    /**
     * Merges {@code victim} into {@code winner}: mass is added and momentum
     * is conserved (v = (m1 v1 + m2 v2) / (m1 + m2)). The victim is marked
     * dead and leaves the list and the hash map at the end of the step.
     */
    private void absorb(Body winner, Body victim) {
        double total = winner.mass + victim.mass;
        winner.vx = (winner.vx * winner.mass + victim.vx * victim.mass) / total;
        winner.vy = (winner.vy * winner.mass + victim.vy * victim.mass) / total;
        winner.mass = total;
        victim.dead = true;
        newlyDead.add(victim);
        sim.invalidate();
    }

    /**
     * Each cluster star knows its core only by id. Every few steps it looks
     * the core up in the hash map; if the core no longer exists (captured,
     * merged) or is too far away (the star has been stripped by the hole's
     * tide), the star becomes an ordinary body of the disc.
     */
    private void checkMemberships() {
        List<Body> bodies = sim.bodies;
        for (int i = 1; i < bodies.size(); i++) {
            Body b = bodies.get(i);
            if (b.coreId < 0 || (b.id + steps) % MEMBERSHIP_EVERY != 0) {
                continue;
            }
            Body core = sim.find(b.coreId);
            boolean lost = core == null || core.dead;
            if (!lost) {
                double dx = b.x - core.x;
                double dy = b.y - core.y;
                lost = dx * dx + dy * dy > STRIP_RADIUS * STRIP_RADIUS;
            }
            if (lost) {
                b.coreId = -1;
                stripped++;
            }
        }
    }

    /** Bodies that count toward the population target (everything except the hole and passing meteors). */
    public int population() {
        int n = 0;
        List<Body> bodies = sim.bodies;
        for (int i = 1; i < bodies.size(); i++) {
            if (bodies.get(i).kind != BodyKind.METEOR) {
                n++;
            }
        }
        return n;
    }

    /** Replaces bodies the disc has lost, a few per second, each on a fresh near-circular orbit. */
    private void replenish(double dt) {
        if (population() >= targetPopulation) {
            spawnBudget = 0;
            return;
        }
        spawnBudget += dt * 6;
        while (spawnBudget >= 1 && population() < targetPopulation) {
            spawnBudget -= 1;
            spawnDiscBody(spawnRng, neediestRadius(spawnRng));
        }
    }

    // ------------------------------------------------------------------ events

    private void execute(WorldEvent e) {
        VoidEvent type = (VoidEvent) e.type;
        switch (type) {
            case METEOR_SHOWER:
                meteorsPending += (int) e.magnitude;
                meteorSide = -meteorSide;
                meteorTimer = 0;
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(38, 70), eventRng.rangeInt(5, 10), true);
                }
                break;
            case DUST_SURGE:
                surgeUntil = time + e.magnitude;
                dustLane();
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(50, 85), eventRng.range(18, 26), true);
                }
                break;
            case GRAVITY_SHIFT:
                gTarget = e.magnitude;
                rippleStart = time;
                if (e.recurring) {
                    double next = e.magnitude >= 1 ? eventRng.range(0.87, 0.95) : eventRng.range(1.06, 1.18);
                    events.schedule(type, time + eventRng.range(30, 55), next, true);
                }
                break;
            case ARRIVAL:
                arrive();
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(45, 80), 1, true);
                }
                break;
            case RIFT:
                riftRuns++;
                if (riftRuns == 1) {
                    riftSignal = true; // the universe unlocks the rift gate in response
                }
                riftFlareUntil = time + e.magnitude;
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(70, 110), eventRng.range(10, 14), true);
                }
                break;
            case LIGHT_TRANSITION:
                nebulaWarmTarget = e.magnitude;
                if (e.recurring) {
                    double next = e.magnitude > 0.5 ? eventRng.range(0.05, 0.3) : eventRng.range(0.7, 1.0);
                    events.schedule(type, time + eventRng.range(45, 80), next, true);
                }
                break;
            default:
                break;
        }
        eventLog.addFirst(String.format(Locale.ROOT, "%.1fs %s", time, type.description));
        while (eventLog.size() > 4) {
            eventLog.removeLast();
        }
    }

    /**
     * Something new enters the void. Which kind depends on what is already
     * here, so the scene stays bounded: a wanderer while there is room for
     * one, otherwise a star cluster (at most two at a time), otherwise a
     * visitor on an open path that leaves again.
     */
    private void arrive() {
        arrivalSide = -arrivalSide;
        int wanderers = 0;
        int cores = 0;
        for (Body b : tracked) {
            if (b.kind == BodyKind.CORE) {
                cores++;
            } else {
                wanderers++;
            }
        }
        if (wanderers < wandererCap) {
            spawnWanderer(spawnRng, true, arrivalSide);
        } else if (cores < 2) {
            spawnCluster(spawnRng, cores == 0, arrivalSide);
        } else if (wanderers < wandererCap + 3) {
            spawnVisitor(spawnRng, arrivalSide);
        } else {
            meteorsPending += 3;
        }
    }

    // --------------------------------------------------------------- particles

    private int dustTarget() {
        return (int) (quality.scaled(Math.max(24, width / 3), 12) * dustLevel);
    }

    private static final char[] DUST_GLYPHS = {'.', '.', Glyphs.DOT, Glyphs.DOT, '∙'};

    /**
     * Spawns one dust mote (a FREE particle the world steers itself).
     *
     * @param radius distance from the hole in world units, or negative for anywhere
     */
    private Particle spawnDust(double radius, double angleCentre) {
        for (int attempt = 0; attempt < 4; attempt++) {
            double r = radius < 0 ? particleRng.range(22, 118) : radius + particleRng.range(-5, 5);
            double angle = radius < 0 ? particleRng.range(0, Math.PI * 2) : angleCentre + particleRng.range(-0.9, 0.9);
            double sx = centreX + Math.cos(angle) * r * kx;
            double sy = centreY + Math.sin(angle) * r * ky;
            if (sx < 0 || sx >= width || sy < 0 || sy >= height) {
                continue;
            }
            boolean warm = particleRng.chance(surgeUntil > time ? 0.45 : 0.12);
            return particles.spawn(ParticleType.FREE, sx, sy, 0, 0, particleRng.range(9, 18),
                particleRng.pick(DUST_GLYPHS), warm ? VoidPalette.DUST_WARM : VoidPalette.DUST,
                particleRng.nextDouble());
        }
        return null;
    }

    /** A dust surge begins with a dense lane of dust along an arc of the disc; orbital shear then smears it out. */
    private void dustLane() {
        double r = eventRng.range(38, 80);
        double angle = eventRng.range(0, Math.PI * 2);
        int count = quality.scaled(46, 20);
        for (int i = 0; i < count; i++) {
            spawnDust(r, angle);
        }
    }

    /** Keeps the dust near its target and releases pending meteors, sparks and gate light. */
    private void emit(double dt) {
        double wanted = surgeUntil > time ? Math.max(weatherDust, 3.0) : weatherDust;
        dustLevel = MathUtil.approach(dustLevel, wanted, 0.5, dt);
        int target = dustTarget();
        int have = particles.count(ParticleType.FREE);
        if (have < target && particleRng.chance(dt * (4 + (target - have) * 0.6))) {
            spawnDust(-1, 0);
        }

        if (meteorsPending > 0) {
            meteorTimer -= dt;
            if (meteorTimer <= 0) {
                spawnMeteor();
                meteorsPending--;
                meteorTimer = eventRng.range(0.3, 1.2);
            }
        }

        // Meteors shed sparks into the linked-list particle engine as they fly.
        if (steps % 2 == 0) {
            List<Body> bodies = sim.bodies;
            for (int i = 1; i < bodies.size(); i++) {
                Body b = bodies.get(i);
                if (b.kind != BodyKind.METEOR) {
                    continue;
                }
                double sx = screenX(b);
                double sy = screenY(b);
                if (sx >= 0 && sx < width && sy >= 0 && sy < height) {
                    particles.spawn(ParticleType.EMBER, sx, sy,
                        particleRng.range(-0.6, 0.6), particleRng.range(-0.3, 0.3), particleRng.range(0.5, 1.1),
                        particleRng.chance(0.3) ? '.' : Glyphs.DOT, VoidPalette.METEOR_SPARK,
                        particleRng.nextDouble());
                }
            }
        }

        if (hollowGate.energy > 0.55 && particleRng.chance(dt * hollowGate.energy * 9)) {
            gateSpark(hollowGate, VoidPalette.GATE_SPARK);
        }
        if (riftGate.energy > 0.55 && particleRng.chance(dt * riftGate.energy * 9)) {
            gateSpark(riftGate, VoidPalette.RIFT_EDGE);
        }
    }

    private void gateSpark(Gate gate, int color) {
        double angle = particleRng.range(0, Math.PI * 2);
        particles.spawn(ParticleType.EMBER, gate.x + Math.cos(angle) * 2.5, gate.y + Math.sin(angle) * 1.2,
            Math.cos(angle) * 1.8, Math.sin(angle) * 0.8, particleRng.range(1.2, 2.6),
            particleRng.chance(0.3) ? Glyphs.SPARK : Glyphs.DOT, color, particleRng.nextDouble());
    }

    /** A captured body leaves a brief spray of sparks where it met the hole. */
    private void captureSparks(Body b) {
        double sx = screenX(b);
        double sy = screenY(b);
        int count = b.mass > 1 ? 14 : 2;
        for (int i = 0; i < count; i++) {
            double angle = particleRng.range(0, Math.PI * 2);
            double speed = particleRng.range(1.5, 5.0);
            particles.spawn(ParticleType.EMBER, sx, sy, Math.cos(angle) * speed, Math.sin(angle) * speed * 0.45,
                particleRng.range(0.6, 1.6), Glyphs.DOT, VoidPalette.CAPTURE_SPARK, particleRng.nextDouble());
        }
    }

    /**
     * Dust is not part of the N-body system (it has no mass); the world
     * steers each mote around the hole at a fraction of the local orbital
     * speed, with a slight inward drift, by walking the particle list.
     */
    private void steerDust() {
        double dustGlow = 0.75 + 0.25 * Math.min(2.0, dustLevel);
        for (ParticleList.Node n = particles.list.head(); n != null; n = n.next) {
            Particle p = n.particle;
            if (p.type != ParticleType.FREE) {
                continue;
            }
            double wx = (p.x - centreX) / kx;
            double wy = (p.y - centreY) / ky;
            double r = Math.sqrt(wx * wx + wy * wy);
            if (r < HOLE_RADIUS * 1.3) {
                p.age = p.life; // swallowed
                continue;
            }
            double v = 0.45 * Gravity.circularSpeed(sim.g, hole.mass, r, eps2());
            double inward = 0.5;
            double vwx = -wy / r * v * spin - wx / r * inward;
            double vwy = wx / r * v * spin - wy / r * inward;
            p.vx = vwx * kx;
            p.vy = vwy * ky;
            double u = p.age / p.life;
            p.brightness = MathUtil.envelope(u, 0.15, 0.25) * dustGlow
                * (0.5 + 0.25 * Math.sin(time * 1.1 + p.phase * 40));
        }
    }

    private void updateGates(double dt) {
        double hollowTarget = time < hollowFlareUntil ? 1.0 : 0.32 + 0.08 * Math.sin(time * 0.5);
        hollowGate.energy = MathUtil.approach(hollowGate.energy, hollowTarget, 1.2, dt);
        double riftRest = riftGate.locked ? 0.1 : 0.5 + 0.08 * Math.sin(time * 0.7 + 1);
        double riftTarget = time < riftFlareUntil ? 1.0 : riftRest;
        riftGate.energy = MathUtil.approach(riftGate.energy, riftTarget, 1.0, dt);
    }

    // ---------------------------------------------------------------- viewing

    /** Screen column (fractional) of a body. */
    public double screenX(Body b) {
        return centreX + (b.x - hole.x) * kx;
    }

    /** Screen row (fractional) of a body. */
    public double screenY(Body b) {
        return centreY + (b.y - hole.y) * ky;
    }

    /** Screen column of a world x coordinate. */
    public double columnOf(double worldX) {
        return centreX + (worldX - hole.x) * kx;
    }

    /** Screen row of a world y coordinate. */
    public double rowOf(double worldY) {
        return centreY + (worldY - hole.y) * ky;
    }

    /**
     * True if a point (given relative to the hole) is behind the hole and
     * inside its silhouette, so the hole hides it.
     */
    public boolean hiddenByHole(double relX, double relY) {
        if (relY >= 0) {
            return false; // nearer to the viewer than the hole
        }
        double dx = relX * scale; // in rows
        double dy = relY * ky;
        double holeRows = HOLE_RADIUS * scale;
        return dx * dx + dy * dy < holeRows * holeRows;
    }

    /** Radius of the hole's silhouette in screen rows (twice this in columns). */
    public double holeRows() {
        return HOLE_RADIUS * scale;
    }

    public CosmicVoidPainter painter() {
        return painter;
    }

    public Body selected() {
        Body b = sim.byId.get(selectedId);
        return b != null ? b : hole;
    }

    public int selectedId() {
        return selectedId;
    }

    /** Selects a body by id. Returns it, or null if no such body exists. */
    public Body select(int id) {
        Body b = sim.find(id);
        if (b != null) {
            selectedId = id;
            sim.traceId = id;
            retrace();
        }
        return b;
    }

    /** Selects the next tracked body (wanderers and cluster cores) after the current one. */
    public Body selectNextTracked() {
        if (tracked.isEmpty()) {
            return null;
        }
        int at = tracked.indexOf(selected());
        Body next = tracked.get((at + 1) % tracked.size());
        selectedId = next.id;
        sim.traceId = next.id;
        retrace();
        return next;
    }

    /**
     * Re-records the Barnes-Hut trace for the newly selected body. Positions
     * and masses have not changed, so the recomputed accelerations are
     * bit-for-bit the same and the simulation is unaffected.
     */
    private void retrace() {
        sim.computeForces();
    }

    public double gravityScale() {
        return gScale;
    }

    public double gravityTarget() {
        return gTarget;
    }

    public double flare() {
        return flare;
    }

    public double rippleStart() {
        return rippleStart;
    }

    public double nebulaWarmth() {
        return nebulaWarmth;
    }

    public double dustLevel() {
        return dustLevel;
    }

    public int targetPopulation() {
        return targetPopulation;
    }

    public Gate hollowGate() {
        return hollowGate;
    }

    public Gate riftGate() {
        return riftGate;
    }

    public int meteorsPending() {
        return meteorsPending;
    }

    public GravityBenchmark.Result lastBenchmark() {
        return lastBenchmark;
    }

    // ----------------------------------------------------------- DreamWorld API

    @Override
    public void render(Compositor compositor, FrameBuffer target) {
        painter.render(compositor, target);
    }

    @Override
    public boolean triggerEvent(String name) {
        VoidEvent type = VoidEvent.fromCommand(name);
        if (type == null) {
            return false;
        }
        double magnitude;
        switch (type) {
            case METEOR_SHOWER:
                magnitude = 8;
                break;
            case DUST_SURGE:
                magnitude = 22;
                break;
            case GRAVITY_SHIFT:
                magnitude = gTarget >= 1 ? 0.88 : 1.16;
                break;
            case RIFT:
                magnitude = 12;
                break;
            case LIGHT_TRANSITION:
                magnitude = nebulaWarmTarget > 0.5 ? 0.1 : 0.95;
                break;
            default:
                magnitude = 1;
                break;
        }
        // Manual events go through the priority queue too: due "now", run on the next step.
        events.schedule(type, time, magnitude, false);
        return true;
    }

    @Override
    public List<String> eventNames() {
        List<String> names = new ArrayList<>();
        for (VoidEvent e : VoidEvent.values()) {
            names.add(e.command);
        }
        return names;
    }

    /** "fog" fills the void with dense dust; "clear" thins it out. */
    @Override
    public boolean setWeather(String name) {
        if ("fog".equalsIgnoreCase(name) || "dust".equalsIgnoreCase(name)) {
            weatherDust = 3.4;
            return true;
        }
        if ("clear".equalsIgnoreCase(name)) {
            weatherDust = 0.45;
            return true;
        }
        return false;
    }

    @Override
    public boolean consumeRiftSignal() {
        boolean signal = riftSignal;
        riftSignal = false;
        return signal;
    }

    @Override
    public String command(String[] words) {
        if (words == null || words.length == 0) {
            return null;
        }
        switch (words[0]) {
            case "gravity":
                return gravityCommand(words);
            case "theta":
                return thetaCommand(words);
            case "benchmark":
            case "bench":
                return benchmarkCommand();
            case "body":
                return bodyCommand(words);
            default:
                return null;
        }
    }

    private String gravityCommand(String[] words) {
        if (words.length < 2) {
            return "gravity: " + sim.method.label + " - use 'gravity bh' or 'gravity direct'";
        }
        switch (words[1]) {
            case "bh":
            case "barnes-hut":
            case "barneshut":
            case "tree":
                sim.method = GravitySim.Method.BARNES_HUT;
                break;
            case "direct":
            case "brute":
            case "pairs":
                sim.method = GravitySim.Method.DIRECT;
                break;
            default:
                return "gravity: use 'gravity bh' or 'gravity direct'";
        }
        sim.computeForces();
        return String.format(Locale.ROOT, "gravity: %s - %d interactions per step for %d bodies",
            sim.method.label, sim.lastInteractions, sim.size());
    }

    private String thetaCommand(String[] words) {
        if (words.length < 2) {
            return String.format(Locale.ROOT, "theta: %.2f - use 'theta <0.2..1.5>'", sim.barnesHut.theta);
        }
        double value;
        try {
            value = Double.parseDouble(words[1]);
        } catch (NumberFormatException e) {
            return "theta: '" + words[1] + "' is not a number";
        }
        if (Double.isNaN(value) || value < 0.2 || value > 1.5) {
            return "theta: must be between 0.2 and 1.5";
        }
        sim.barnesHut.theta = value;
        sim.computeForces();
        return String.format(Locale.ROOT, "theta: %.2f - %d interactions per step (%s)", value,
            sim.lastInteractions, sim.method.label);
    }

    private String benchmarkCommand() {
        lastBenchmark = GravityBenchmark.run(sim.snapshot(), sim.barnesHut.theta, sim.g, SOFTENING, seed, steps);
        StringBuilder sb = new StringBuilder("benchmark (measured, direct vs barnes-hut):");
        for (GravityBenchmark.Row row : lastBenchmark.rows) {
            sb.append(String.format(Locale.ROOT, "  n=%d %.2f / %.2f ms", row.n, row.directMs, row.treeMs()));
        }
        sb.append("  - 'inspect quadtree' for detail");
        return sb.toString();
    }

    private String bodyCommand(String[] words) {
        if (words.length < 2) {
            return describeBody(selected());
        }
        if ("next".equals(words[1])) {
            Body next = selectNextTracked();
            return next == null ? "body: there are no tracked bodies" : describeBody(next);
        }
        int id;
        try {
            id = Integer.parseInt(words[1]);
        } catch (NumberFormatException e) {
            return "body: use 'body <id>' or 'body next'";
        }
        Body b = select(id);
        if (b == null) {
            return "body: the map has no body with id " + id + " (" + sim.byId.size() + " bodies alive)";
        }
        return describeBody(b);
    }

    private String describeBody(Body b) {
        return String.format(Locale.ROOT, "body %d: %s, mass %.2f, at (%.1f, %.1f), speed %.1f", b.id, b.kind.label,
            b.mass, b.x - hole.x, b.y - hole.y, b.speed());
    }

    @Override
    public List<String> helpLines() {
        List<String> lines = new ArrayList<>();
        lines.add("gravity bh | direct   force method: Barnes-Hut tree or all pairs");
        lines.add("theta <0.2..1.5>      Barnes-Hut opening angle (accuracy vs work)");
        lines.add("benchmark             measure direct vs Barnes-Hut on real sets");
        lines.add("body <id> | next      select a body through the id hash map");
        return lines;
    }

    @Override
    public List<Gate> gates() {
        return gates;
    }

    @Override
    public void awakenGate(String target) {
        if (hollowGate.target.equals(target)) {
            hollowFlareUntil = time + 8;
        } else if (riftGate.target.equals(target)) {
            riftFlareUntil = time + 8;
        }
    }

    @Override
    public String tagline() {
        return "everything here is falling, and has been forever";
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
    public Iterable<String> recentEvents() {
        return eventLog;
    }

    @Override
    public int[] eventAnchor(WorldEvent next) {
        int cx = (int) centreX;
        int cy = (int) centreY;
        switch ((VoidEvent) next.type) {
            case METEOR_SHOWER:
                // Showers alternate sides; the next one enters opposite the last.
                return new int[] {meteorSide > 0 ? 4 : width - 5, Math.max(1, cy - height / 5)};
            case DUST_SURGE:
                return new int[] {MathUtil.clamp(cx - width / 5, 0, width - 1), Math.min(height - 1, cy + 2)};
            case GRAVITY_SHIFT:
                return new int[] {cx, Math.max(0, cy - (int) Math.ceil(holeRows()) - 1)};
            case ARRIVAL:
                return new int[] {arrivalSide > 0 ? 3 : width - 4, cy};
            case RIFT:
                return new int[] {(int) riftGate.x, (int) riftGate.y};
            default:
                return new int[] {(int) (width * 0.7), Math.max(1, height / 8)};
        }
    }

    @Override
    public void describeStats(List<String> lines) {
        lines.add("Bodies         " + sim.size() + " (goal " + targetPopulation + ")");
        lines.add("Trails         " + tracked.size() + " x " + TRAIL_CAPACITY + " slots");
        lines.add("Quadtree nodes " + sim.tree.nodeCount() + ", depth " + sim.tree.depth());
        lines.add(String.format(Locale.ROOT, "Force method   %s", sim.method.label));
        lines.add(String.format(Locale.ROOT, "  theta        %.2f", sim.barnesHut.theta));
        lines.add("Interactions   " + sim.lastInteractions + " / step");
        lines.add("  all pairs    " + sim.directPairs());
        lines.add("Captured       " + captured);
        lines.add("Escaped        " + escaped + ", merged " + merged);
        lines.add(String.format(Locale.ROOT, "Hole mass      %.1f", hole.mass));
        lines.add(String.format(Locale.ROOT, "G multiplier   %.3f", gScale));
        lines.add("Map lookups    " + sim.mapLookups);
        if (lastBenchmark != null && !lastBenchmark.rows.isEmpty()) {
            GravityBenchmark.Row row = lastBenchmark.rows.get(0);
            lines.add(String.format(Locale.ROOT, "Bench n=%-5d  %.2f / %.2f ms", row.n, row.directMs, row.treeMs()));
        }
    }

    @Override
    public long stateHash() {
        long h = seed ^ 0x3C6EF372FE94F82BL;
        h = mix(h, steps);
        h = mix(h, Double.doubleToLongBits(time));
        for (Body b : sim.bodies) {
            h = mix(h, b.id);
            h = mix(h, Double.doubleToLongBits(b.x));
            h = mix(h, Double.doubleToLongBits(b.y));
            h = mix(h, Double.doubleToLongBits(b.vx));
            h = mix(h, Double.doubleToLongBits(b.vy));
            h = mix(h, Double.doubleToLongBits(b.mass));
        }
        for (ParticleList.Node n = particles.list.head(); n != null; n = n.next) {
            h = mix(h, n.particle.id);
            h = mix(h, Double.doubleToLongBits(n.particle.x));
            h = mix(h, Double.doubleToLongBits(n.particle.y));
        }
        for (Body b : tracked) {
            h = mix(h, b.trail.size() * 1000L + b.trail.writeIndex());
        }
        h = mix(h, Double.doubleToLongBits(gScale));
        h = mix(h, Double.doubleToLongBits(dustLevel));
        h = mix(h, Double.doubleToLongBits(nebulaWarmth));
        h = mix(h, Double.doubleToLongBits(hollowGate.energy));
        h = mix(h, Double.doubleToLongBits(riftGate.energy));
        h = mix(h, captured * 31 + escaped * 17 + merged);
        h = mix(h, events.size());
        if (events.peek() != null) {
            h = mix(h, Double.doubleToLongBits(events.peek().time));
        }
        h = mix(h, spawnRng.state());
        h = mix(h, particleRng.state());
        h = mix(h, eventRng.state());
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
        return "The Cosmic Void";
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

    /** Every gravitating body, the hole included. */
    @Override
    public int entityCount() {
        return sim.size();
    }

    @Override
    public int scheduledEventCount() {
        return events.size();
    }
}
