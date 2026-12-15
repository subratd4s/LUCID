package lucid.terminal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The only class that talks to the real terminal.
 *
 * Screen layout (rows are 1-based, as in ANSI):
 *
 *   rows 1 .. rows-2   the dream viewport, owned by TerminalRenderer
 *   row  rows-1        the command prompt; the terminal itself echoes typing here
 *   row  rows          a one-line status area
 *
 * The scroll region is restricted to the bottom two rows, so pressing Enter
 * can never scroll the artwork. Output is UTF-8 encoded by hand into a
 * reusable byte buffer and sent with one write + flush per frame.
 */
public final class Terminal {
    public static final String ESC = "\u001b";
    public static final String SAVE_CURSOR = ESC + "7";
    public static final String RESTORE_CURSOR = ESC + "8";
    public static final String HIDE_CURSOR = ESC + "[?25l";
    public static final String SHOW_CURSOR = ESC + "[?25h";
    public static final String RESET = ESC + "[0m";
    public static final String CLEAR_LINE = ESC + "[2K";
    /** Synchronised-update markers: supporting terminals present the frame atomically. */
    public static final String SYNC_BEGIN = ESC + "[?2026h";
    public static final String SYNC_END = ESC + "[?2026l";

    public static final int DEFAULT_COLS = 120;
    public static final int DEFAULT_ROWS = 30;

    private final OutputStream out;
    public final int cols;
    public final int rows;
    private byte[] buffer = new byte[1 << 16];
    private boolean entered;
    private long bytesWritten;

    public Terminal(OutputStream out, int cols, int rows) {
        this.out = out;
        this.cols = cols;
        this.rows = rows;
    }

    /** Rows available to the dream viewport. */
    public int viewportRows() {
        return rows - 2;
    }

    public int promptRow() {
        return rows - 1;
    }

    public int statusRow() {
        return rows;
    }

    public static String moveTo(int row, int col) {
        return ESC + "[" + row + ";" + col + "H";
    }

    /** Switches to the alternate screen and prepares the layout. */
    public synchronized void enter() {
        if (entered) {
            return;
        }
        entered = true;
        write(ESC + "[?1049h" + RESET + ESC + "[2J"
            + ESC + "[" + promptRow() + ";" + rows + "r"
            + moveTo(promptRow(), 1));
    }

    /**
     * Restores the terminal: colours, scroll region, cursor, main screen.
     * Idempotent, so it is safe to call from both a finally block and a
     * shutdown hook (Ctrl+C).
     */
    public synchronized void leave() {
        if (!entered) {
            return;
        }
        entered = false;
        write(SYNC_END + RESET + ESC + "[r" + SHOW_CURSOR + ESC + "[?1049l");
    }

    public synchronized boolean isEntered() {
        return entered;
    }

    public long bytesWritten() {
        return bytesWritten;
    }

    /** Encodes {@code s} as UTF-8 and sends it in a single write. Returns the byte count. */
    public synchronized int write(CharSequence s) {
        int n = s.length();
        if (buffer.length < n * 3) {
            buffer = new byte[n * 3 + 1024];
        }
        int p = 0;
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c < 0x80) {
                buffer[p++] = (byte) c;
            } else if (c < 0x800) {
                buffer[p++] = (byte) (0xC0 | (c >> 6));
                buffer[p++] = (byte) (0x80 | (c & 0x3F));
            } else {
                buffer[p++] = (byte) (0xE0 | (c >> 12));
                buffer[p++] = (byte) (0x80 | ((c >> 6) & 0x3F));
                buffer[p++] = (byte) (0x80 | (c & 0x3F));
            }
        }
        try {
            out.write(buffer, 0, p);
            out.flush();
        } catch (IOException e) {
            // The terminal went away; nothing useful can be done with the error.
        }
        bytesWritten += p;
        return p;
    }

    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    /**
     * Core Java has no API for the terminal size, so this asks the operating
     * system's own standard tool ("mode con" on Windows, "stty size"
     * elsewhere) and falls back to 120x30 if that fails for any reason.
     * The --size option overrides all of this.
     *
     * @return {cols, rows}
     */
    public static int[] detectSize() {
        int[] fallback = {DEFAULT_COLS, DEFAULT_ROWS};
        try {
            if (System.console() == null) {
                return fallback;
            }
            ProcessBuilder pb = isWindows()
                ? new ProcessBuilder("cmd", "/c", "mode", "con")
                : new ProcessBuilder("sh", "-c", "stty size < /dev/tty");
            pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            StringBuilder text = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) {
                    text.append(line).append('\n');
                }
            }
            if (!p.waitFor(2, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return fallback;
            }
            // Both tools print the row count first, then the column count.
            Matcher m = Pattern.compile("\\d+").matcher(text);
            if (!m.find()) {
                return fallback;
            }
            int rows = Integer.parseInt(m.group());
            if (!m.find()) {
                return fallback;
            }
            int cols = Integer.parseInt(m.group());
            if (cols < 40 || cols > 500 || rows < 12) {
                return fallback;
            }
            if (rows > 100) {
                // A legacy console reports its scroll-back buffer, not the window.
                rows = DEFAULT_ROWS;
            }
            return new int[] {cols, rows};
        } catch (IOException | RuntimeException e) {
            return fallback;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return fallback;
        }
    }

    /**
     * Best effort: asks a Windows console to interpret our output as UTF-8
     * (the same thing run.bat does with "chcp 65001"). Harmless elsewhere.
     */
    public static void requestUtf8Console() {
        if (!isWindows() || System.console() == null) {
            return;
        }
        try {
            Process p = new ProcessBuilder("cmd", "/c", "chcp 65001 >nul").inheritIO().start();
            if (!p.waitFor(2, TimeUnit.SECONDS)) {
                p.destroyForcibly();
            }
        } catch (IOException | RuntimeException e) {
            // Fall through: run.bat or --ascii cover this case.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
