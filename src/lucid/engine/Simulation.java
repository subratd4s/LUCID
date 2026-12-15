package lucid.engine;

import lucid.world.DreamWorld;

/**
 * Fixed-timestep simulation clock.
 *
 * The world always advances in identical slices of {@link #DT} seconds, no
 * matter how fast or unevenly frames are drawn. Real elapsed time is poured
 * into an accumulator; each whole DT in the accumulator buys one world step.
 * Benefits: the simulation is stable, it is reproducible (same seed + same
 * number of steps = same state), and pause / step / slow-motion are trivial.
 */
public final class Simulation {
    /** Seconds of simulated time per step. */
    public static final double DT = 1.0 / 30.0;
    /** Upper bound on catch-up steps per frame, so a stall cannot snowball. */
    public static final int MAX_STEPS_PER_FRAME = 5;

    private DreamWorld world;
    private boolean paused;
    private double speed = 1.0;
    private double accumulator;

    public Simulation(DreamWorld world) {
        this.world = world;
    }

    /**
     * Feeds real elapsed time into the simulation.
     *
     * @return the number of world steps that were run
     */
    public int advance(double realSeconds) {
        if (paused) {
            return 0;
        }
        accumulator += realSeconds * speed;
        int steps = 0;
        while (accumulator >= DT && steps < MAX_STEPS_PER_FRAME) {
            world.update(DT);
            accumulator -= DT;
            steps++;
        }
        if (accumulator >= DT) {
            accumulator = 0; // too far behind: drop the backlog instead of spiralling
        }
        return steps;
    }

    /** Advances exactly one step regardless of pause state (the "step" command). */
    public void step() {
        world.update(DT);
    }

    public DreamWorld world() {
        return world;
    }

    public void setWorld(DreamWorld world) {
        this.world = world;
        this.accumulator = 0;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
        if (paused) {
            accumulator = 0;
        }
    }

    public double speed() {
        return speed;
    }

    public void setSpeed(double speed) {
        this.speed = speed;
    }
}
