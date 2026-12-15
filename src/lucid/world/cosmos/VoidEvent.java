package lucid.world.cosmos;

import lucid.events.EventKind;

/** Everything The Cosmic Void can decide to do on its own. All of them travel through the shared priority queue. */
public enum VoidEvent implements EventKind {
    METEOR_SHOWER("meteor", "meteor shower"),
    DUST_SURGE("dust", "dust surge"),
    GRAVITY_SHIFT("gravity", "gravity shift"),
    ARRIVAL("arrival", "a body arrives"),
    RIFT("rift", "rift formation"),
    LIGHT_TRANSITION("light", "nebula light transition");

    public final String command;
    public final String description;

    VoidEvent(String command, String description) {
        this.command = command;
        this.description = description;
    }

    @Override
    public String command() {
        return command;
    }

    @Override
    public String description() {
        return description;
    }

    public static VoidEvent fromCommand(String name) {
        for (VoidEvent e : values()) {
            if (e.command.equalsIgnoreCase(name) || e.name().equalsIgnoreCase(name)) {
                return e;
            }
        }
        return null;
    }
}
