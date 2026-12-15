package lucid.structures;

/**
 * Hand-written circular (ring) buffer of 2D positions with a fixed capacity.
 *
 * The Cosmic Void gives one to every tracked body to remember where it has
 * been: its orbital trail. A trail only ever needs the last N positions, so
 * instead of a list that grows (or an array that has to be shifted every time
 * the oldest entry is dropped) the buffer keeps N slots and a write index that
 * walks round and round them:
 *
 *   push      O(1)   store at writeIndex, advance it modulo the capacity;
 *                    once the buffer is full this overwrites the OLDEST entry
 *   get(i)    O(1)   i = 0 is the oldest entry, i = size - 1 the newest
 *   memory    fixed  two double arrays allocated once, no garbage afterwards
 *
 * The positions are stored in two parallel arrays (xs, ys) rather than in
 * point objects, so recording a position allocates nothing.
 */
public final class CircularBuffer {
    private final double[] xs;
    private final double[] ys;
    /** The slot the next push will write to. When the buffer is full this is also the oldest slot. */
    private int writeIndex;
    private int size;
    private long pushes;

    public CircularBuffer(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        xs = new double[capacity];
        ys = new double[capacity];
    }

    /** Stores a position. When the buffer is full the oldest position is overwritten. O(1). */
    public void push(double x, double y) {
        xs[writeIndex] = x;
        ys[writeIndex] = y;
        writeIndex = (writeIndex + 1) % xs.length; // wrap around to slot 0 after the last slot
        if (size < xs.length) {
            size++;
        }
        pushes++;
    }

    public int capacity() {
        return xs.length;
    }

    /** Number of positions currently stored (never more than the capacity). */
    public int size() {
        return size;
    }

    public boolean isFull() {
        return size == xs.length;
    }

    /** The raw array slot the next push will write to. */
    public int writeIndex() {
        return writeIndex;
    }

    /**
     * The raw array slot holding logical entry {@code i} (0 = oldest).
     * The oldest entry sits {@code size} slots behind the write index.
     */
    public int slotOf(int i) {
        if (i < 0 || i >= size) {
            throw new IndexOutOfBoundsException("entry " + i + " of " + size);
        }
        return (writeIndex - size + i + xs.length) % xs.length;
    }

    /** X of logical entry {@code i}, where 0 is the oldest and size - 1 the newest. */
    public double x(int i) {
        return xs[slotOf(i)];
    }

    /** Y of logical entry {@code i}, where 0 is the oldest and size - 1 the newest. */
    public double y(int i) {
        return ys[slotOf(i)];
    }

    /** True if raw slot {@code slot} holds a stored position. */
    public boolean slotUsed(int slot) {
        return slot >= 0 && slot < xs.length && (size == xs.length || slot < size);
    }

    /** X stored in a raw array slot (array order, not age order). */
    public double rawX(int slot) {
        return xs[slot];
    }

    /** Y stored in a raw array slot (array order, not age order). */
    public double rawY(int slot) {
        return ys[slot];
    }

    /** Total positions ever pushed. */
    public long pushes() {
        return pushes;
    }

    /** Positions that have been overwritten because the buffer was full. */
    public long overwritten() {
        return pushes - size;
    }

    public void clear() {
        writeIndex = 0;
        size = 0;
    }
}
