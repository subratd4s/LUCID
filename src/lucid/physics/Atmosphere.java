package lucid.physics;

import lucid.math.MathUtil;

/**
 * The slowly changing state of the air: wind, fog and moonlight. Events set
 * the targets; the current values ease toward them, so the weather never
 * snaps from one state to another.
 */
public final class Atmosphere {
    /** Horizontal wind in cells per second; negative blows left. */
    public double wind = 0.8;
    public double windTarget = 0.8;
    /** Fog density 0..1. */
    public double fog = 0.35;
    public double fogTarget = 0.35;
    /** Moonlight strength; 1 is normal. */
    public double moonlight = 1.0;
    public double moonlightTarget = 1.0;

    public void update(double dt) {
        wind = MathUtil.approach(wind, windTarget, 0.25, dt);
        fog = MathUtil.approach(fog, fogTarget, 0.18, dt);
        moonlight = MathUtil.approach(moonlight, moonlightTarget, 0.15, dt);
    }
}
