package lucid.structures;

/**
 * A first-in, first-out queue of ints on a circular array, written by hand.
 * Breadth-first search and flood fill use it as their frontier: cells are
 * taken from the front in exactly the order they were discovered.
 *
 * enqueue and dequeue are O(1); the array doubles when it is full.
 */
public final class IntQueue {
    private int[] items;
    private int head;
    private int size;
    private long enqueued;

    public IntQueue(int capacity) {
        items = new int[Math.max(4, capacity)];
    }

    public void enqueue(int value) {
        if (size == items.length) {
            grow();
        }
        items[(head + size) % items.length] = value;
        size++;
        enqueued++;
    }

    /** Removes and returns the oldest value. */
    public int dequeue() {
        if (size == 0) {
            throw new IllegalStateException("queue is empty");
        }
        int value = items[head];
        head = (head + 1) % items.length;
        size--;
        return value;
    }

    public int peek() {
        if (size == 0) {
            throw new IllegalStateException("queue is empty");
        }
        return items[head];
    }

    /** The i-th value from the front (0 is the next one out). */
    public int get(int i) {
        if (i < 0 || i >= size) {
            throw new IndexOutOfBoundsException("index " + i + " of " + size);
        }
        return items[(head + i) % items.length];
    }

    private void grow() {
        int[] bigger = new int[items.length * 2];
        for (int i = 0; i < size; i++) {
            bigger[i] = items[(head + i) % items.length];
        }
        items = bigger;
        head = 0;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }

    public void clear() {
        head = 0;
        size = 0;
    }

    /** Total values ever enqueued (for inspectors). */
    public long enqueued() {
        return enqueued;
    }
}
