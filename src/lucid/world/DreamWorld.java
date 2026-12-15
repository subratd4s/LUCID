package lucid.world;

import java.util.List;
import lucid.events.EventScheduler;
import lucid.events.WorldEvent;
import lucid.particles.ParticleSystem;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;

/**
 * The contract every dream world fulfils. The engine only ever talks to this
 * interface, which is how The Forgotten Sky, The Silent Forest and The Cosmic
 * Void share one loop, one renderer and one command system.
 *
 * A world is a pure simulation plus a painter: {@link #update} never touches
 * the terminal, and {@link #render} only writes into in-memory layers.
 */
public interface DreamWorld {
    /** Stable identifier, e.g. "forgotten-sky". It is the vertex id in the dream graph. */
    String id();

    String title();

    long seed();

    int width();

    int height();

    /** Simulation time in seconds since the world was generated. */
    double time();

    /** Number of fixed steps simulated so far. */
    long steps();

    /** Advances the simulation by exactly one fixed timestep. */
    void update(double dt);

    /** Paints layers SKY..PARTICLES and flattens them into {@code target}. */
    void render(Compositor compositor, FrameBuffer target);

    /** A fingerprint of the whole simulation state; equal seeds and steps give equal hashes. */
    long stateHash();

    int particleCount();

    int entityCount();

    int scheduledEventCount();

    /** Schedules a named event to run immediately. Returns false if the name is unknown. */
    boolean triggerEvent(String name);

    /** Names accepted by {@link #triggerEvent}. */
    List<String> eventNames();

    /** Applies a named weather preset. Returns false if the name is unknown. */
    boolean setWeather(String name);

    /** One short line shown under the title when the dream is entered. */
    String tagline();

    /** The linked-list particle engine of this dream. */
    ParticleSystem particles();

    /** The priority-queue event scheduler of this dream. */
    EventScheduler events();

    /** Most recently executed events, newest first. */
    Iterable<String> recentEvents();

    /** The screen cell {x, y} where a pending event will be seen when it runs. */
    int[] eventAnchor(WorldEvent next);

    /** This dream's portals. The universe reads them as edges of the dream graph. */
    List<Gate> gates();

    /** Makes the gate leading to {@code target} glow; called when the dreamer travels through it. */
    void awakenGate(String target);

    /** Appends this dream's own measured figures to the telemetry panel. */
    void describeStats(List<String> lines);

    /**
     * True once if, since the last call, an event in this dream tore open a
     * new connection in the dream network. The universe reacts by unlocking
     * the locked edge.
     */
    default boolean consumeRiftSignal() {
        return false;
    }

    /**
     * Handles a command that only this dream understands (for example the
     * void's "theta 0.7"). {@code words} is the typed line, lower-cased and
     * split on spaces.
     *
     * @return the one-line reply, or null if this dream does not know the command
     */
    default String command(String[] words) {
        return null;
    }

    /** Help lines for this dream's own commands, in the format of the help panel ("command   what it does"). */
    default List<String> helpLines() {
        return java.util.Collections.emptyList();
    }
}
