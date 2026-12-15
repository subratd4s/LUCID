package lucid.structures;

/**
 * A last-in, first-out stack of ints on a growable array, written by hand.
 * Depth-first search keeps its trail on one, and the dream network uses one
 * to remember the way back through the dreams.
 *
 * push, pop and peek are O(1).
 */
public final class IntStack {
    private int[] items;
    private int size;
    private long pushes;
    private int deepest;

    public IntStack(int capacity) {
        items = new int[Math.max(4, capacity)];
    }

    public void push(int value) {
        if (size == items.length) {
            int[] bigger = new int[items.length * 2];
            System.arraycopy(items, 0, bigger, 0, size);
            items = bigger;
        }
        items[size++] = value;
        pushes++;
        deepest = Math.max(deepest, size);
    }

    public int pop() {
        if (size == 0) {
            throw new IllegalStateException("stack is empty");
        }
        return items[--size];
    }

    public int peek() {
        if (size == 0) {
            throw new IllegalStateException("stack is empty");
        }
        return items[size - 1];
    }

    /** The i-th value counted from the bottom (size-1 is the top). */
    public int get(int i) {
        if (i < 0 || i >= size) {
            throw new IndexOutOfBoundsException("index " + i + " of " + size);
        }
        return items[i];
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }

    public void clear() {
        size = 0;
    }

    public long pushes() {
        return pushes;
    }

    /** The largest size the stack has ever reached. */
    public int deepest() {
        return deepest;
    }
}
