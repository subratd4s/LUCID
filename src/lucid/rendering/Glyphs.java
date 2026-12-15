package lucid.rendering;

/**
 * The curated character set. Every glyph LUCID draws is a single-width BMP
 * character (no emoji, no surrogate pairs), and every one has an ASCII
 * stand-in for terminals that cannot show Unicode.
 */
public final class Glyphs {
    private Glyphs() {
    }

    public static final char FULL = '█';
    public static final char DARK = '▓';
    public static final char MEDIUM = '▒';
    public static final char LIGHT = '░';
    public static final char UPPER_HALF = '▀';
    public static final char LOWER_HALF = '▄';
    public static final char DOT = '·';
    public static final char SPARK = '✦';
    public static final char DIAMOND = '◇';
    public static final char RING = '○';
    public static final char BULLET = '•';

    /** Lower block filling {@code eighths}/8 of the cell (1..8). */
    public static char lowerBlock(int eighths) {
        return (char) (0x2580 + Math.max(1, Math.min(8, eighths)));
    }

    /** Shade block for a coverage 0..1, or 0 (no glyph) when nearly empty. */
    public static char shade(double coverage) {
        if (coverage > 0.85) {
            return FULL;
        }
        if (coverage > 0.6) {
            return DARK;
        }
        if (coverage > 0.35) {
            return MEDIUM;
        }
        if (coverage > 0.12) {
            return LIGHT;
        }
        return 0;
    }

    /**
     * For the four shade blocks, the fraction of the cell drawn in the
     * foreground colour; 0 for anything else. A true-colour terminal shows
     * these as smooth blends instead of dither patterns.
     */
    public static float shadeCoverage(char ch) {
        switch (ch) {
            case FULL:
                return 1f;
            case DARK:
                return 0.75f;
            case MEDIUM:
                return 0.5f;
            case LIGHT:
                return 0.25f;
            default:
                return 0f;
        }
    }

    /** Approximate ink coverage of any glyph; used when a cell is reflected in water. */
    public static float coverage(char ch) {
        if (ch == ' ' || ch == 0) {
            return 0f;
        }
        float s = shadeCoverage(ch);
        if (s > 0) {
            return s;
        }
        if (ch >= 0x2581 && ch <= 0x2587) {
            return (ch - 0x2580) / 8f;
        }
        if (ch == UPPER_HALF) {
            return 0.5f;
        }
        return 0.12f;
    }

    /** ASCII stand-in used by the fallback mode. */
    public static char toAscii(char ch) {
        if (ch < 128) {
            return ch;
        }
        if (ch >= 0x2581 && ch <= 0x2583) {
            return '_';
        }
        if (ch >= 0x2584 && ch <= 0x2587) {
            return '#';
        }
        switch (ch) {
            case FULL:
                return '#';
            case DARK:
                return '%';
            case MEDIUM:
                return '+';
            case LIGHT:
                return ':';
            case UPPER_HALF:
                return '"';
            case DOT:
            case '∙':
                return '.';
            case SPARK:
            case BULLET:
            case '◆':
                return '*';
            case DIAMOND:
            case RING:
                return 'o';
            case '│':
            case '║':
            case '┃':
            case '┆':
                return '|';
            case '─':
            case '━':
            case '═':
                return '-';
            case '╱':
            case '↗':
            case '↙':
                return '/';
            case '╲':
            case '↘':
            case '↖':
                return '\\';
            case '╭':
            case '╮':
            case '╰':
            case '╯':
            case '┌':
            case '┐':
            case '└':
            case '┘':
            case '┼':
            case '├':
            case '┤':
                return '+';
            case '▼':
            case '↓':
                return 'v';
            case '▲':
            case '↑':
                return '^';
            case '→':
            case '›':
            case '▸':
                return '>';
            case '←':
                return '<';
            case '≈':
                return '~';
            case '×':
                return 'x';
            case '±':
                return '+';
            case '…':
                return '.';
            default:
                return '*';
        }
    }
}
