package lucid.world;

import java.util.Arrays;
import java.util.List;
import lucid.world.cosmos.CosmicVoid;
import lucid.world.forest.SilentForest;

/**
 * The catalogue of dreams: their ids, the short words the commands accept for
 * them, and how each one is built.
 */
public final class Worlds {
    private Worlds() {
    }

    public static final String SKY = ForgottenSky.ID;
    public static final String FOREST = SilentForest.ID;
    public static final String VOID = "cosmic-void";

    /** Every dream, in the order the dreamer first meets them. */
    public static final List<String> ALL = Arrays.asList(SKY, FOREST, VOID);

    public static String title(String id) {
        switch (id) {
            case SKY:
                return "The Forgotten Sky";
            case FOREST:
                return "The Silent Forest";
            case VOID:
                return "The Cosmic Void";
            default:
                return id;
        }
    }

    /** The signature colour of a dream, used by transitions and the dream map. */
    public static int accent(String id) {
        switch (id) {
            case SKY:
                return 0x9D8BFF;
            case FOREST:
                return 0x5FE0C8;
            case VOID:
                return 0xC79BFF;
            default:
                return 0xFFFFFF;
        }
    }

    /** The word used in commands: sky, forest or void. */
    public static String shortName(String id) {
        switch (id) {
            case SKY:
                return "sky";
            case FOREST:
                return "forest";
            case VOID:
                return "void";
            default:
                return id;
        }
    }

    /** Turns "sky", "forest", "void" (or a full id or number 1-3) into a world id, or null. */
    public static String resolve(String word) {
        if (word == null) {
            return null;
        }
        switch (word.toLowerCase()) {
            case "sky":
            case "1":
            case "forgotten-sky":
                return SKY;
            case "forest":
            case "2":
            case "silent-forest":
                return FOREST;
            case "void":
            case "cosmos":
            case "3":
            case "cosmic-void":
                return VOID;
            default:
                return null;
        }
    }

    /** Builds a dream from a seed. The same id, seed, size and quality always give the same dream. */
    public static DreamWorld create(String id, long seed, int width, int height, Quality quality) {
        switch (id) {
            case SKY:
                return new ForgottenSky(seed, width, height, quality);
            case FOREST:
                return new SilentForest(seed, width, height, quality);
            case VOID:
                return new CosmicVoid(seed, width, height, quality);
            default:
                throw new IllegalArgumentException("unknown dream: " + id);
        }
    }
}
