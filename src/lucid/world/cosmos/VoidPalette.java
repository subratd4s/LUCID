package lucid.world.cosmos;

/**
 * Colours of The Cosmic Void: absolute black, deep indigo, electric violet,
 * silver-white highlights, and a little amber and magenta. Kept apart from
 * the shared palette so the void can be tuned without touching the sky.
 */
public final class VoidPalette {
    private VoidPalette() {
    }

    public static final int BLACK = 0x000000;

    // Background
    public static final int NEBULA_INDIGO = 0x1A1650;
    public static final int NEBULA_VIOLET = 0x3A1F78;
    public static final int NEBULA_MAGENTA = 0x5A1C5E;
    public static final int STAR_SILVER = 0xC9CEE8;
    public static final int STAR_BLUE = 0x9FB4F0;
    public static final int STAR_LAVENDER = 0xB7A6EE;
    public static final int STAR_WARM = 0xE8D2B0;

    // Accretion disc, hottest (innermost) to coolest
    public static final int DISC_WHITE = 0xF6F3FF;
    public static final int DISC_AMBER = 0xFFD9A6;
    public static final int DISC_VIOLET = 0xA070FF;
    public static final int DISC_INDIGO = 0x6A5AE6;
    public static final int DISC_DEEP = 0x4640A8;

    // The hole
    public static final int RING = 0xFFF1DC;
    public static final int RING_COOL = 0xD9CCFF;
    public static final int HALO = 0x6A45D8;
    public static final int RIPPLE = 0x8C6CFF;

    // Larger bodies
    public static final int WANDERER_SILVER = 0xE6E8FA;
    public static final int WANDERER_LAVENDER = 0xCDB9FF;
    public static final int WANDERER_AMBER = 0xFFCB8E;
    public static final int WANDERER_ROSE = 0xF29AD8;
    public static final int CORE = 0xFFE2B0;
    public static final int CORE_MAGENTA = 0xFF9AE0;
    public static final int CLUSTER_STAR = 0xB6C8FF;
    public static final int CLUSTER_STAR_ROSE = 0xE6B4F4;
    public static final int METEOR = 0xF4F6FF;
    public static final int METEOR_SPARK = 0x9C8CFF;

    // Dust
    public static final int DUST = 0x6A62B8;
    public static final int DUST_WARM = 0xB08A78;
    public static final int CAPTURE_SPARK = 0xFFC890;

    // Gates
    public static final int GATE_RING = 0xCDBBFF;
    public static final int GATE_DIM = 0x4B437F;
    public static final int GATE_GLOW = 0x2B7A70;
    public static final int GATE_SPARK = 0x9FE6D2;
    public static final int RIFT_SCAR = 0x38346A;
    public static final int RIFT_EDGE = 0xDDE1F5;
    public static final int RIFT_SKY = 0x2A2C66;
    public static final int RIFT_GLOW = 0x5661AA;
}
