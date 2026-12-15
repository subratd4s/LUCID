package lucid.events;

/** Everything the dream can decide to do on its own. */
public enum EventType implements EventKind {
    METEOR_SHOWER("meteor", "meteor shower"),
    FOG_SHIFT("fog", "fog shift"),
    WIND_CHANGE("wind", "wind change"),
    PORTAL_PULSE("portal", "portal awakening"),
    LIGHT_TRANSITION("light", "moonlight transition");

    /** Name used by the "event" command. */
    public final String command;
    public final String description;

    EventType(String command, String description) {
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

    public static EventType fromCommand(String name) {
        for (EventType t : values()) {
            if (t.command.equalsIgnoreCase(name) || t.name().equalsIgnoreCase(name)) {
                return t;
            }
        }
        return null;
    }
}
