package lucid.util;

/**
 * Measured runtime statistics. Every number here comes from System.nanoTime()
 * or from a real counter in the engine; nothing is estimated or invented.
 */
public final class Telemetry {
    private static final double SMOOTH = 0.1;

    public double fps;
    public double frameMs;
    public double simMs;
    public double composeMs;
    public double outputMs;
    public int bytesLastFrame;
    public int changedCells;
    public int totalCells;
    public int simStepsLastFrame;
    public long framesRendered;

    private long windowStart;
    private int windowFrames;

    /** Records one finished frame. All arguments are nanosecond durations. */
    public void frame(long now, long frameNanos, long simNanos, long composeNanos, long outputNanos) {
        frameMs = smooth(frameMs, frameNanos / 1e6);
        simMs = smooth(simMs, simNanos / 1e6);
        composeMs = smooth(composeMs, composeNanos / 1e6);
        outputMs = smooth(outputMs, outputNanos / 1e6);
        framesRendered++;
        windowFrames++;
        if (windowStart == 0) {
            windowStart = now;
            windowFrames = 0;
        } else if (now - windowStart >= 500_000_000L) {
            fps = windowFrames * 1e9 / (now - windowStart);
            windowStart = now;
            windowFrames = 0;
        }
    }

    private double smooth(double old, double sample) {
        return old == 0 ? sample : old + (sample - old) * SMOOTH;
    }
}
