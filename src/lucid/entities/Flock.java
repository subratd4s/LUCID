package lucid.entities;

import lucid.algorithms.Boids;
import lucid.math.Noise;
import lucid.math.Vec2;
import lucid.structures.SpatialHash;
import lucid.util.Rng;

/**
 * The flock: owns the birds, the spatial hash that finds their neighbours,
 * and the per-step update that applies the Boids rules.
 *
 * World units. A terminal cell is about twice as tall as it is wide. If birds
 * were simulated directly in cells, "distance 5" would reach twice as far
 * vertically as horizontally and flocks would look squashed. So the flock
 * lives in square world units (1 unit = 1 cell width) and the painter divides
 * y by ASPECT when it picks a screen row.
 */
public final class Flock {
    /** Height of a terminal cell divided by its width. */
    public static final double ASPECT = 2.0;

    public final Bird[] birds;
    public final Boids.Params params = new Boids.Params();
    public final SpatialHash hash;

    /** Flight volume in world units. */
    private final double minX;
    private final double maxX;
    private final double minY;
    private final double maxY;
    /** Obstacles (islands) as {minX, minY, maxX, maxY} in world units. */
    private final double[][] obstacles;
    private final Noise noise;

    private final int[] candidates;
    private final int[] neighbours;
    private final Vec2 scratch = new Vec2();

    /** Index of the bird the inspector follows. */
    private int selected;
    public final int[] selectedNeighbours;
    public int selectedNeighbourCount;

    /** Statistics from the most recent step. */
    public long lastQueries;
    public long lastCandidates;
    public long lastNeighbourLinks;

    public Flock(int count, double minX, double minY, double maxX, double maxY,
                 double[][] obstacles, Rng rng, Noise noise) {
        this.minX = minX;
        this.minY = minY;
        this.maxX = maxX;
        this.maxY = maxY;
        this.obstacles = obstacles;
        this.noise = noise;
        birds = new Bird[count];
        hash = new SpatialHash(params.perception, count);
        candidates = new int[count];
        neighbours = new int[count];
        selectedNeighbours = new int[count];

        // Birds start in a few loose groups, each sharing a rough heading.
        int groups = count > 24 ? 3 : 2;
        double[] gx = new double[groups];
        double[] gy = new double[groups];
        double[] heading = new double[groups];
        for (int g = 0; g < groups; g++) {
            gx[g] = rng.range(minX + 12, maxX - 12);
            gy[g] = rng.range(minY + 4, maxY - 4);
            heading[g] = rng.range(0, Math.PI * 2);
        }
        for (int i = 0; i < count; i++) {
            Bird b = new Bird(i);
            int g = i % groups;
            b.position.set(gx[g] + rng.range(-7, 7), gy[g] + rng.range(-5, 5));
            double a = heading[g] + rng.range(-0.5, 0.5);
            double speed = rng.range(params.minSpeed, params.maxSpeed);
            b.velocity.set(Math.cos(a) * speed, Math.sin(a) * speed * 0.4);
            b.flap = rng.range(0, Math.PI * 2);
            birds[i] = b;
        }
    }

    /** Advances every bird by one fixed timestep. */
    public void update(double dt, double time, double wind) {
        // 1. Rebuild the spatial hash from current positions: O(n).
        hash.clear();
        hash.resetStats();
        for (Bird b : birds) {
            hash.insert(b.id, b.position.x, b.position.y);
        }

        // 2. Compute every bird's acceleration from the current state.
        long links = 0;
        double perception2 = params.perception * params.perception;
        for (Bird b : birds) {
            int found = hash.query(b.position.x, b.position.y, params.perception, candidates);
            int n = 0;
            for (int k = 0; k < found; k++) {
                int j = candidates[k];
                if (j == b.id) {
                    continue;
                }
                double dx = birds[j].position.x - b.position.x;
                double dy = birds[j].position.y - b.position.y;
                if (dx * dx + dy * dy <= perception2) {
                    neighbours[n++] = j;
                }
            }
            b.neighbourCount = n;
            links += n;
            if (b.id == selected) {
                System.arraycopy(neighbours, 0, selectedNeighbours, 0, n);
                selectedNeighbourCount = n;
            }

            Boids.separation(b, birds, neighbours, n, params.separationRadius, params, b.separation);
            Boids.alignment(b, birds, neighbours, n, params, b.alignment);
            Boids.cohesion(b, birds, neighbours, n, params, b.cohesion);

            b.acceleration.set(0, 0);
            b.acceleration.addScaled(b.separation, params.separationWeight);
            b.acceleration.addScaled(b.alignment, params.alignmentWeight);
            b.acceleration.addScaled(b.cohesion, params.cohesionWeight);
            addEnvironment(b, time, wind);
        }
        lastQueries = hash.queries();
        lastCandidates = hash.candidates();
        lastNeighbourLinks = links;

        // 3. Integrate. Done in a second pass so every bird reacted to the
        //    same snapshot of the flock (the result does not depend on order).
        for (Bird b : birds) {
            b.velocity.addScaled(b.acceleration, dt);
            b.velocity.y *= 1 - 0.5 * dt; // birds prefer level flight
            double speed = b.velocity.length();
            if (speed > params.maxSpeed) {
                b.velocity.scale(params.maxSpeed / speed);
            } else if (speed < params.minSpeed) {
                if (speed < 1e-6) {
                    b.velocity.set(params.minSpeed, 0);
                } else {
                    b.velocity.scale(params.minSpeed / speed);
                }
            }
            b.position.addScaled(b.velocity, dt);
            b.flap += dt * (5.0 + speed * 0.9);
        }
    }

    /** Forces that are not part of Boids: stay in the sky, avoid islands, wander, wind. */
    private void addEnvironment(Bird b, double time, double wind) {
        Vec2 p = b.position;
        double marginX = 18;
        double marginY = 5;
        double turn = 26;
        if (p.x < minX + marginX) {
            b.acceleration.x += turn * (minX + marginX - p.x) / marginX;
        } else if (p.x > maxX - marginX) {
            b.acceleration.x -= turn * (p.x - (maxX - marginX)) / marginX;
        }
        if (p.y < minY + marginY) {
            b.acceleration.y += turn * (minY + marginY - p.y) / marginY;
        } else if (p.y > maxY - marginY) {
            b.acceleration.y -= turn * (p.y - (maxY - marginY)) / marginY;
        }

        for (double[] o : obstacles) {
            double pad = 3;
            if (p.x > o[0] - pad && p.x < o[2] + pad && p.y > o[1] - pad && p.y < o[3] + pad) {
                scratch.set(p.x - (o[0] + o[2]) / 2, (p.y - (o[1] + o[3]) / 2) * 1.5);
                scratch.setMagnitude(22);
                b.acceleration.add(scratch);
            }
        }

        // A slowly changing flow field gives the flock somewhere to go.
        double angle = noise.value2(p.x * 0.025 + time * 0.04, p.y * 0.03 - time * 0.03) * Math.PI * 4;
        b.acceleration.add(Math.cos(angle) * 1.6, Math.sin(angle) * 0.8);
        b.acceleration.x += wind * 0.25;
    }

    public Bird selectedBird() {
        return birds[selected];
    }

    public int selectedIndex() {
        return selected;
    }

    public void select(int index) {
        selected = Math.floorMod(index, birds.length);
        selectedNeighbourCount = 0;
    }

    public int size() {
        return birds.length;
    }

    /** Screen column of a bird. */
    public static int column(Bird b) {
        return (int) Math.floor(b.position.x);
    }

    /** Screen row of a bird (world y compressed by the cell aspect ratio). */
    public static int row(Bird b) {
        return (int) Math.floor(b.position.y / ASPECT);
    }
}
