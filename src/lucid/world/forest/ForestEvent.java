package lucid.world.forest;

import lucid.events.EventKind;

/** Everything The Silent Forest can decide to do on its own. Each kind travels through the shared priority queue. */
public enum ForestEvent implements EventKind {
    FIREFLY_EMERGENCE("fireflies", "firefly emergence"),
    FOG_SHIFT("fog", "fog shift"),
    WIND_CHANGE("wind", "wind change"),
    BIO_PULSE("pulse", "bioluminescent pulse"),
    MIGRATION("migrate", "creature migration"),
    LIGHT_CHANGE("light", "light change"),
    GATE_STIR("portal", "gate stirring");

    /** Name used by the "event" command. */
    public final String command;
    public final String description;

    ForestEvent(String command, String description) {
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

    public static ForestEvent fromCommand(String name) {
        if (name == null) {
            return null;
        }
        for (ForestEvent e : values()) {
            if (e.command.equalsIgnoreCase(name) || e.name().equalsIgnoreCase(name)) {
                return e;
            }
        }
        switch (name.toLowerCase()) {
            case "firefly":
            case "emergence":
                return FIREFLY_EMERGENCE;
            case "migration":
                return MIGRATION;
            case "gate":
                return GATE_STIR;
            case "bio":
            case "glow":
                return BIO_PULSE;
            default:
                return null;
        }
    }
}
