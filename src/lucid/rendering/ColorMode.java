package lucid.rendering;

/** How much colour the terminal can show. */
public enum ColorMode {
    /** 24-bit colour: ESC[38;2;r;g;bm */
    TRUECOLOR,
    /** 256-colour palette: ESC[38;5;nm */
    ANSI256,
    /** No colour escape sequences at all. */
    NONE;

    public static ColorMode parse(String s) {
        switch (s.toLowerCase()) {
            case "truecolor":
            case "24bit":
            case "rgb":
                return TRUECOLOR;
            case "256":
            case "ansi256":
                return ANSI256;
            case "none":
            case "mono":
            case "off":
                return NONE;
            default:
                throw new IllegalArgumentException("unknown colour mode: " + s);
        }
    }
}
