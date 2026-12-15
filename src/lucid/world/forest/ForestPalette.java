package lucid.world.forest;

/**
 * The colours of The Silent Forest. Like the sky's palette, the frame is
 * overwhelmingly dark: forest blacks and deep teal, muted emerald for leaves,
 * and three small lights - bioluminescent cyan, a little warm amber, and the
 * pale glow of the two gates.
 *
 * Depth is shown by tone: the farthest trees sit close to the colour of the
 * cold glow behind them, nearer trees are darker, and the trunks that frame
 * the picture are almost black.
 */
public final class ForestPalette {
    private ForestPalette() {
    }

    // Backdrop: the air between the far trunks
    public static final int NIGHT_TOP = 0x010504;
    public static final int NIGHT_MID = 0x041110;
    public static final int NIGHT_LOW = 0x08201F;
    public static final int COLD_GLOW = 0x1D5556;
    public static final int FOG = 0x4F8F8C;

    // Trees, far to near
    public static final int FAR_TRUNK = 0x0D2E2E;
    public static final int FAR_LEAF = 0x0F3532;
    public static final int MID_TRUNK = 0x06130F;
    public static final int MID_RIM = 0x14362E;
    public static final int MID_BRANCH = 0x0B211A;
    public static final int LEAF_DARK = 0x0A2A1C;
    public static final int LEAF = 0x12402A;
    public static final int LEAF_LIT = 0x1E6144;
    public static final int LEAF_BRIGHT = 0x3C9A72;
    public static final int HERO_TRUNK = 0x091A15;
    public static final int HERO_RIM = 0x1C4A40;
    public static final int NEAR_TRUNK = 0x020706;
    public static final int NEAR_RIM = 0x071A16;
    public static final int NEAR_LEAF = 0x04130D;

    // Forest floor
    public static final int GROUND_FAR = 0x0C2A27;
    public static final int GROUND_NEAR = 0x040D0B;
    public static final int MOSS = 0x10382A;
    public static final int TUFT = 0x1F5C46;
    public static final int SHADOW = 0x020706;
    public static final int ROCK = 0x25322F;
    public static final int ROCK_LIT = 0x46585A;
    public static final int LOG = 0x2E2114;
    public static final int LOG_LIT = 0x5A4326;
    public static final int STEPPING_STONE = 0x60726F;

    // Water
    public static final int WATER_DEEP = 0x03141C;
    public static final int WATER_SHALLOW = 0x0A2F3A;
    public static final int WATER_FLOW = 0x13515E;
    public static final int WATER_GLINT = 0x7FD9E2;
    public static final int POND_GLOW = 0x16707A;

    // Bioluminescence and life
    public static final int MUSHROOM = 0x2BB5AE;
    public static final int MUSHROOM_BRIGHT = 0x9AFFF2;
    public static final int MUSHROOM_STEM = 0x1C6E6A;
    public static final int BIO_GLOW = 0x2CC7BC;
    public static final int FIREFLY = 0xFFC46B;
    public static final int FIREFLY_CYAN = 0x8AF7E8;
    public static final int CREATURE = 0x8FB3AA;
    public static final int CREATURE_DIM = 0x4E6B66;
    public static final int CREATURE_EYE = 0xE6FFF9;

    // Gates
    public static final int GATE_STONE = 0x33423F;
    public static final int GATE_STONE_LIT = 0x61787A;
    public static final int MOON_GATE = 0xB7B4F2;
    public static final int MOON_GATE_CORE = 0xF0EEFF;
    public static final int HOLLOW_GATE = 0x8A5CF0;
    public static final int HOLLOW_GATE_CORE = 0xD9C4FF;
    public static final int GATE_DARK = 0x05040C;

    // Inspector highlights specific to this dream
    public static final int UI_EXPLORED = 0x1B2A55;
    public static final int UI_FRONTIER = 0x7A5A1E;
    public static final int UI_PATH = 0x2F6E3A;
    public static final int UI_STACK = 0x5B2E78;
    public static final int UI_REGION = 0x124A66;
    public static final int UI_CELL = 0x221E5C;
}
