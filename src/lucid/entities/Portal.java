package lucid.entities;

import lucid.math.MathUtil;
import lucid.structures.SceneNode;

/**
 * The gateway to the next dream. In Phase 01 it awakens and falls dormant on
 * its own (a scheduled event) but cannot be entered: the world it leads to
 * has not been built yet, and LUCID does not pretend otherwise.
 */
public final class Portal {
    /** The stone ring in the scene tree; the portal moves with its island. */
    public final SceneNode node;
    /** Id of the dream this portal will lead to. */
    public final String targetWorld;
    /** Glow level 0..1, eased toward {@link #targetEnergy}. */
    public double energy = 0.12;
    public double targetEnergy = 0.12;
    private double activeUntil = -1;

    public static final double DORMANT = 0.12;

    public Portal(SceneNode node, String targetWorld) {
        this.node = node;
        this.targetWorld = targetWorld;
    }

    /** Wakes the portal for {@code duration} seconds of simulation time. */
    public void activate(double now, double duration) {
        targetEnergy = 1.0;
        activeUntil = now + duration;
    }

    public void update(double dt, double now) {
        if (activeUntil >= 0 && now > activeUntil) {
            targetEnergy = DORMANT;
            activeUntil = -1;
        }
        energy = MathUtil.approach(energy, targetEnergy, 0.7, dt);
    }

    public boolean isActive() {
        return activeUntil >= 0;
    }

    /** Centre of the ring opening in screen cells. */
    public double centerX() {
        return node.worldX + 3.5;
    }

    public double centerY() {
        return node.worldY - 2.0;
    }
}
