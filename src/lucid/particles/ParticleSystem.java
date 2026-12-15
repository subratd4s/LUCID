package lucid.particles;

import java.util.ArrayDeque;
import lucid.math.MathUtil;
import lucid.rendering.Palette;
import lucid.structures.ParticleList;

/**
 * Simulates every particle. All live particles sit in one custom linked list
 * ({@link ParticleList}); each step walks the list once, advances each
 * particle by its type's motion rule, and unlinks the ones that have expired.
 *
 * The population is bounded: once the capacity (by default {@link #MAX_PARTICLES}) is reached, new
 * spawns are refused (and counted), so memory use stays predictable however
 * long the dream runs. Dead Particle objects are pooled and reused.
 */
public final class ParticleSystem {
    /** Default population cap. */
    public static final int MAX_PARTICLES = 640;

    public final ParticleList list = new ParticleList();
    private final ArrayDeque<Particle> pool = new ArrayDeque<>();
    private final int[] counts = new int[ParticleType.values().length];
    private int nextId = 1;
    private long rejected;
    private final int capacity;

    /** Spawns requested during a traversal are queued and linked in afterwards. */
    private final double[][] pendingTrail = new double[32][2];
    private final boolean[] pendingTrailRight = new boolean[32];
    private int pendingTrails;

    public ParticleSystem() {
        this(MAX_PARTICLES);
    }

    /** @param capacity the most particles that may be alive at once */
    public ParticleSystem(int capacity) {
        this.capacity = Math.max(1, capacity);
    }

    public int capacity() {
        return capacity;
    }

    /**
     * Creates a particle and appends it to the linked list.
     *
     * @return the particle, or null if the population cap has been reached
     */
    public Particle spawn(ParticleType type, double x, double y, double vx, double vy,
                          double life, char glyph, int color, double phase) {
        if (list.size() >= capacity) {
            rejected++;
            return null;
        }
        Particle p = pool.isEmpty() ? new Particle() : pool.pop();
        p.id = nextId++;
        p.type = type;
        p.x = x;
        p.y = y;
        p.vx = vx;
        p.vy = vy;
        p.age = 0;
        p.life = life;
        p.brightness = 0;
        p.phase = phase;
        p.size = 0;
        p.tag = 0;
        p.glyph = glyph;
        p.color = color;
        list.addLast(p);
        counts[type.ordinal()]++;
        return p;
    }

    /**
     * One fixed simulation step: traverse the list, move each particle, and
     * remove the dead in O(1) each by keeping track of the previous node.
     */
    public void update(double dt, double time, double wind, int width, int height, int horizon) {
        ParticleList.Node prev = null;
        ParticleList.Node node = list.head();
        while (node != null) {
            Particle p = node.particle;
            ParticleList.Node next = node.next;

            p.age += dt;
            move(p, dt, time, wind, horizon);
            boolean outside = p.x < -12 || p.x > width + 12 || p.y < -6 || p.y > height + 4;

            if (p.expired() || outside) {
                list.removeAfter(prev); // prev stays where it is
                counts[p.type.ordinal()]--;
                pool.push(p);
            } else {
                prev = node;
            }
            node = next;
        }

        for (int i = 0; i < pendingTrails; i++) {
            spawn(ParticleType.METEOR_TRAIL, pendingTrail[i][0], pendingTrail[i][1], 0, 0, 0.45,
                pendingTrailRight[i] ? '╲' : '╱', Palette.METEOR_TRAIL, 0);
        }
        pendingTrails = 0;
    }

    private void move(Particle p, double dt, double time, double wind, int horizon) {
        double u = p.age / p.life;
        switch (p.type) {
            case STARDUST:
                p.x += (p.vx + wind * 0.12 + Math.sin(time * 0.7 + p.phase * 6) * 0.25) * dt;
                p.y += p.vy * dt;
                p.brightness = MathUtil.envelope(u, 0.15, 0.25)
                    * (0.62 + 0.38 * Math.sin(time * 2.1 + p.phase * 40));
                break;
            case DUST:
                p.x += (p.vx + wind * 0.55) * dt;
                p.y += (p.vy + Math.sin(time * 0.5 + p.phase * 9) * 0.12) * dt;
                p.brightness = MathUtil.envelope(u, 0.2, 0.3) * 0.7;
                break;
            case FIREFLY:
                // A lazy, curving wander: the heading is steered by two slow sines.
                p.vx += Math.cos(time * 0.9 + p.phase * 13) * 1.6 * dt;
                p.vy += Math.sin(time * 1.3 + p.phase * 7) * 0.7 * dt;
                p.vx *= 1 - 0.8 * dt;
                p.vy *= 1 - 0.8 * dt;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                double blink = Math.max(0, Math.sin(time * 1.7 + p.phase * 20));
                p.brightness = MathUtil.envelope(u, 0.1, 0.15) * blink * blink;
                break;
            case METEOR:
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.brightness = 1;
                if (p.y >= horizon - 1) {
                    p.age = p.life; // burnt out before reaching the lake
                } else if (pendingTrails < pendingTrail.length) {
                    pendingTrail[pendingTrails][0] = p.x - p.vx * dt * 0.5;
                    pendingTrail[pendingTrails][1] = p.y - p.vy * dt * 0.5;
                    pendingTrailRight[pendingTrails] = p.vx > 0;
                    pendingTrails++;
                }
                break;
            case METEOR_TRAIL:
                p.brightness = 1 - u;
                break;
            case FOG:
                p.x += (p.vx + wind * 0.8) * dt;
                p.brightness = MathUtil.envelope(u, 0.2, 0.25);
                break;
            case PORTAL_SPARK:
                // Rotate the velocity a little each step so sparks spiral outward.
                double turn = 2.4 * dt;
                double cos = Math.cos(turn);
                double sin = Math.sin(turn);
                double nvx = p.vx * cos - p.vy * 2 * sin;
                double nvy = p.vx * 0.5 * sin + p.vy * cos;
                p.vx = nvx;
                p.vy = nvy - 0.25 * dt;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.brightness = MathUtil.envelope(u, 0.1, 0.5);
                break;
            case FREE:
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                break;
            case EMBER:
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.brightness = 1 - u;
                break;
            default:
                break;
        }
    }

    public int size() {
        return list.size();
    }

    public int count(ParticleType type) {
        return counts[type.ordinal()];
    }

    /** Spawns refused because the population cap was reached. */
    public long rejected() {
        return rejected;
    }

    public int pooled() {
        return pool.size();
    }
}
