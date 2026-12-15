package lucid.input;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Reads Enter-confirmed command lines on its own daemon thread and hands them
 * to the simulation through a thread-safe queue.
 *
 * Standard Java cannot read single key presses portably, so LUCID does not
 * pretend to: the blocking readLine() lives here, off the main loop, and the
 * main loop just polls the queue once per frame. The simulation never waits
 * for the keyboard.
 */
public final class InputReader implements Runnable {
    private final BufferedReader reader;
    private final ConcurrentLinkedQueue<String> queue = new ConcurrentLinkedQueue<>();
    private volatile boolean closed;

    public InputReader(InputStream in) {
        this.reader = new BufferedReader(new InputStreamReader(in));
    }

    public void start() {
        Thread t = new Thread(this, "lucid-input");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void run() {
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                queue.add(line);
            }
        } catch (IOException e) {
            // Treated the same as end of input.
        }
        closed = true;
    }

    /** Next pending line, or null if the user has not entered anything new. */
    public String poll() {
        return queue.poll();
    }

    /** True once standard input has ended (for example when it was piped). */
    public boolean isClosed() {
        return closed;
    }
}
