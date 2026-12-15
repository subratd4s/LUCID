package lucid.rendering;

/**
 * The LUCID colour system. Every colour used on screen is named here, so the
 * art direction (deep blacks, midnight blue, restrained violet / silver / cyan,
 * a little warm light) can be tuned in one place. See DESIGN.md.
 */
public final class Palette {
    private Palette() {
    }

    // Sky
    public static final int SKY_ZENITH = 0x02030A;
    public static final int SKY_UPPER = 0x070B22;
    public static final int SKY_LOWER = 0x121A45;
    public static final int SKY_HORIZON = 0x2A2C66;
    public static final int NEBULA = 0x1E1548;
    public static final int CLOUD = 0x3A4178;

    // Celestial bodies
    public static final int MOON = 0xECEBFA;
    public static final int MOON_SHADE = 0xB4B6DA;
    public static final int MOON_GLOW = 0x5661AA;
    public static final int STAR_SILVER = 0xDDE1F5;
    public static final int STAR_BLUE = 0xAFC6FF;
    public static final int STAR_LAVENDER = 0xCDBBFF;
    public static final int STAR_WARM = 0xFFE6C0;
    public static final int METEOR = 0xF4F6FF;
    public static final int METEOR_TRAIL = 0x8FA6FF;

    // Mountains: nearer ranges are darker; distant ones dissolve into haze
    public static final int MOUNTAIN_FAR = 0x161C48;
    public static final int MOUNTAIN_MID = 0x0D1230;
    public static final int MOUNTAIN_NEAR = 0x070A1C;
    public static final int HAZE = 0x2C3372;
    public static final int FOG = 0x7C86C4;

    // Floating islands and ruins
    public static final int ROCK_DARK = 0x14132A;
    public static final int ROCK_MID = 0x26243F;
    public static final int ROCK_LIT = 0x4A4870;
    public static final int LIP = 0x8D8BB5;
    public static final int STONE = 0xC4C2E0;
    public static final int STONE_SHADE = 0x7673A0;
    public static final int STONE_DARK = 0x45426B;
    public static final int WARM = 0xFFCF8A;

    // Water
    public static final int WATER_DEEP = 0x030716;
    public static final int WATER_GLINT = 0xD5DCFF;
    public static final int WATER_RIPPLE = 0x6E7FC8;

    // Life
    public static final int BIRD = 0xB4B8DA;
    public static final int DUST = 0x6B74A8;
    public static final int PORTAL_VIOLET = 0x9D6BFF;
    public static final int PORTAL_CYAN = 0x6FE3FF;
    public static final int PORTAL_CORE = 0xEDE4FF;

    // Inspector / interface
    public static final int UI_TEXT = 0xE9EAFB;
    public static final int UI_DIM = 0x8588B4;
    public static final int UI_ACCENT = 0xF0C987;
    public static final int UI_LINK = 0xA48CF0;
    public static final int UI_HILITE = 0x6FE3FF;
    public static final int UI_BG = 0x0B0A1C;
    public static final int UI_BORDER = 0x3D3A6E;
}
