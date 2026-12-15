package lucid.events;

import java.util.List;
import lucid.structures.BinaryMinHeap;

/**
 * Schedules world events by simulation time using a priority queue (a binary
 * min-heap keyed on the due time).
 *
 * The world asks one question every step - "is the earliest event due yet?" -
 * which the heap answers in O(1). Scheduling and removing are O(log n). The
 * dream therefore keeps evolving by itself, with no per-frame scanning of a
 * list and no hard-coded timeline.
 */
public final class EventScheduler {
    private final BinaryMinHeap<WorldEvent> heap = new BinaryMinHeap<>();
    private long nextSequence;
    private long executed;

    public WorldEvent schedule(EventKind type, double time, double magnitude, boolean recurring) {
        WorldEvent e = new WorldEvent(time, type, nextSequence++, magnitude, recurring);
        heap.push(e);
        return e;
    }

    /**
     * Removes and returns the earliest event if it is due at {@code now},
     * otherwise returns null. Call in a loop to drain everything that is due.
     */
    public WorldEvent pollDue(double now) {
        WorldEvent next = heap.peek();
        if (next == null || next.time > now) {
            return null;
        }
        executed++;
        return heap.pop();
    }

    public WorldEvent peek() {
        return heap.peek();
    }

    public int size() {
        return heap.size();
    }

    public long executed() {
        return executed;
    }

    public long scheduledTotal() {
        return nextSequence;
    }

    /** Event at a raw heap-array index (heap order). */
    public WorldEvent heapSlot(int index) {
        return heap.get(index);
    }

    /** Pending events in the order they will run (a sorted copy; the heap is untouched). */
    public List<WorldEvent> upcoming() {
        return heap.sortedSnapshot();
    }

    public BinaryMinHeap<WorldEvent> heap() {
        return heap;
    }
}
