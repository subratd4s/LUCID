package lucid;

import java.io.BufferedOutputStream;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import lucid.engine.Config;
import lucid.engine.Engine;
import lucid.input.InputReader;
import lucid.rendering.ColorMode;
import lucid.terminal.Terminal;

/**
 * LUCID - Where Algorithms Dream.
 *
 * Entry point: reads options, works out what the terminal can do, then hands
 * over to the engine.
 */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        Config config;
        try {
            config = Config.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("lucid: " + e.getMessage());
            System.err.println();
            System.err.println(Config.USAGE);
            System.exit(2);
            return;
        }
        if (config.help) {
            System.out.println(Config.USAGE);
            return;
        }

        if (config.headless) {
            int cols = config.cols > 0 ? config.cols : Terminal.DEFAULT_COLS;
            int rows = config.rows > 0 ? config.rows : Terminal.DEFAULT_ROWS;
            Engine engine = new Engine(config, null, null, cols, rows - 2, ColorMode.TRUECOLOR, !config.ascii);
            PrintStream utf8 = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
            utf8.print(engine.runHeadless(config.frames, config.snapshot));
            utf8.flush();
            return;
        }

        int cols = config.cols;
        int rows = config.rows;
        if (cols <= 0 || rows <= 0) {
            int[] size = Terminal.detectSize();
            cols = size[0];
            rows = size[1];
        }
        if (!config.ascii) {
            Terminal.requestUtf8Console();
        }
        ColorMode colorMode = config.colorMode != null ? config.colorMode : detectColorMode();

        Terminal terminal = new Terminal(
            new BufferedOutputStream(new FileOutputStream(FileDescriptor.out), 1 << 16), cols, rows);
        InputReader input = new InputReader(System.in);
        input.start();

        Engine engine = new Engine(config, terminal, input, cols, terminal.viewportRows(), colorMode, !config.ascii);
        try {
            System.out.println(engine.run());
        } catch (RuntimeException e) {
            // The engine's finally block has already restored the terminal.
            System.err.println("lucid stopped unexpectedly: " + e);
            e.printStackTrace();
            System.exit(1);
        }
        System.exit(0); // the input thread may still be blocked in readLine()
    }

    /** Chooses the richest colour mode the environment advertises. */
    static ColorMode detectColorMode() {
        if (System.getenv("NO_COLOR") != null) {
            return ColorMode.NONE;
        }
        String colorterm = String.valueOf(System.getenv("COLORTERM")).toLowerCase();
        if (colorterm.contains("truecolor") || colorterm.contains("24bit") || System.getenv("WT_SESSION") != null) {
            return ColorMode.TRUECOLOR;
        }
        if (Terminal.isWindows()) {
            return ColorMode.TRUECOLOR; // Windows 10+ consoles understand 24-bit colour
        }
        String term = String.valueOf(System.getenv("TERM")).toLowerCase();
        if (term.equals("dumb")) {
            return ColorMode.NONE;
        }
        return ColorMode.ANSI256;
    }
}
