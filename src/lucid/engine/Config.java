package lucid.engine;

import lucid.rendering.ColorMode;
import lucid.world.Quality;
import lucid.world.Worlds;

/** Command-line options. Everything has a sensible default, so "java -jar lucid.jar" just works. */
public final class Config {
    /** The seed used for classroom demonstrations; "demo" restores it. */
    public static final long DEMO_SEED = 829104L;

    public long seed = DEMO_SEED;
    /** 0 means "detect". */
    public int cols;
    public int rows;
    public int fps = 30;
    public boolean ascii;
    /** null means "detect". */
    public ColorMode colorMode;
    public boolean skipIntro;
    public boolean headless;
    public int frames = 300;
    public boolean snapshot;
    /** Exit automatically after this many seconds; 0 runs until "exit". */
    public double duration;
    public boolean help;
    /** Id of the dream to start in. */
    public String world = Worlds.SKY;
    public Quality quality = Quality.BALANCED;
    /** Travel between dreams without the cinematic transition. */
    public boolean skipTransitions;
    /** Commands run at start-up, as if typed (separated by ';'). */
    public String script;

    public static final String USAGE = String.join("\n",
        "LUCID - Where Algorithms Dream.",
        "",
        "Usage: java -jar lucid.jar [options]",
        "",
        "  --seed <n>        world seed (default " + DEMO_SEED + ")",
        "  --size <WxH>      terminal size in cells, e.g. 120x40 (default: detect)",
        "  --fps <n>         target frames per second, 5-60 (default 30)",
        "  --ascii           ASCII-only characters (no Unicode)",
        "  --color <mode>    truecolor | 256 | none (default: detect)",
        "  --world <name>    dream to start in: sky | forest | void (default sky)",
        "  --quality <q>     low | balanced | high (default balanced)",
        "  --skip-intro      start directly in the dream",
        "  --skip-transitions  travel between dreams instantly",
        "  --run \"a; b; c\"   commands to run at start-up, separated by ';'",
        "  --duration <s>    exit automatically after s seconds",
        "  --headless        simulate without a terminal and print a report",
        "  --frames <n>      number of steps for --headless (default 300)",
        "  --snapshot        with --headless: also print the final frame as text",
        "  --help            show this text",
        "",
        "Inside LUCID, type 'help' and press Enter.");

    /** @throws IllegalArgumentException with a readable message if an option is invalid */
    public static Config parse(String[] args) {
        Config c = new Config();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "--seed":
                    c.seed = parseLong(a, value(args, ++i, a));
                    break;
                case "--size":
                    String[] parts = value(args, ++i, a).toLowerCase().split("x");
                    if (parts.length != 2) {
                        throw new IllegalArgumentException("--size expects WIDTHxHEIGHT, e.g. 120x40");
                    }
                    c.cols = (int) parseLong(a, parts[0]);
                    c.rows = (int) parseLong(a, parts[1]);
                    if (c.cols < 40 || c.rows < 16 || c.cols > 400 || c.rows > 120) {
                        throw new IllegalArgumentException("--size must be between 40x16 and 400x120");
                    }
                    break;
                case "--fps":
                    c.fps = (int) parseLong(a, value(args, ++i, a));
                    if (c.fps < 5 || c.fps > 60) {
                        throw new IllegalArgumentException("--fps must be between 5 and 60");
                    }
                    break;
                case "--ascii":
                    c.ascii = true;
                    break;
                case "--color":
                case "--colour":
                    c.colorMode = ColorMode.parse(value(args, ++i, a));
                    break;
                case "--world":
                    c.world = Worlds.resolve(value(args, ++i, a));
                    if (c.world == null) {
                        throw new IllegalArgumentException("--world expects sky, forest or void");
                    }
                    break;
                case "--quality":
                    c.quality = Quality.fromCommand(value(args, ++i, a));
                    if (c.quality == null) {
                        throw new IllegalArgumentException("--quality expects low, balanced or high");
                    }
                    break;
                case "--skip-transitions":
                    c.skipTransitions = true;
                    break;
                case "--run":
                    c.script = value(args, ++i, a);
                    break;
                case "--skip-intro":
                    c.skipIntro = true;
                    break;
                case "--headless":
                    c.headless = true;
                    break;
                case "--frames":
                    c.frames = (int) parseLong(a, value(args, ++i, a));
                    if (c.frames < 0) {
                        throw new IllegalArgumentException("--frames must not be negative");
                    }
                    break;
                case "--snapshot":
                    c.snapshot = true;
                    break;
                case "--duration":
                    try {
                        c.duration = Double.parseDouble(value(args, ++i, a));
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("--duration expects a number of seconds");
                    }
                    break;
                case "--help":
                case "-h":
                    c.help = true;
                    break;
                default:
                    throw new IllegalArgumentException("unknown option: " + a);
            }
        }
        return c;
    }

    private static String value(String[] args, int i, String option) {
        if (i >= args.length) {
            throw new IllegalArgumentException(option + " needs a value");
        }
        return args[i];
    }

    private static long parseLong(String option, String text) {
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(option + " expects a whole number, got '" + text + "'");
        }
    }
}
