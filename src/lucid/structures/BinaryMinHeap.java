package lucid.structures;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Hand-written binary min-heap: the priority queue behind the event scheduler.
 *
 * The heap is a complete binary tree stored in an array:
 *
 *   parent(i) = (i - 1) / 2      left(i) = 2i + 1      right(i) = 2i + 2
 *
 * Heap property: every parent is <= both of its children. That makes the
 * smallest element always sit at index 0, but it does NOT make the array
 * sorted - siblings and cousins are in no particular order.
 *
 *   push  O(log n)   add at the end, sift up
 *   pop   O(log n)   take the root, move the last element to the root, sift down
 *   peek  O(1)
 */
public final class BinaryMinHeap<T extends Comparable<T>> {
    private Object[] items = new Object[16];
    private int size;
    private long pushes;
    private long pops;

    public void push(T item) {
        if (size == items.length) {
            items = Arrays.copyOf(items, size * 2);
        }
        items[size] = item;
        siftUp(size);
        size++;
        pushes++;
    }

    /** The smallest element, or null if the heap is empty. */
    public T peek() {
        return size == 0 ? null : get(0);
    }

    /** Removes and returns the smallest element, or null if the heap is empty. */
    public T pop() {
        if (size == 0) {
            return null;
        }
        T root = get(0);
        size--;
        items[0] = items[size];
        items[size] = null;
        if (size > 0) {
            siftDown(0);
        }
        pops++;
        return root;
    }

    private void siftUp(int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (get(i).compareTo(get(parent)) >= 0) {
                break;
            }
            swap(i, parent);
            i = parent;
        }
    }

    private void siftDown(int i) {
        while (true) {
            int left = 2 * i + 1;
            int right = left + 1;
            int smallest = i;
            if (left < size && get(left).compareTo(get(smallest)) < 0) {
                smallest = left;
            }
            if (right < size && get(right).compareTo(get(smallest)) < 0) {
                smallest = right;
            }
            if (smallest == i) {
                return;
            }
            swap(i, smallest);
            i = smallest;
        }
    }

    private void swap(int a, int b) {
        Object t = items[a];
        items[a] = items[b];
        items[b] = t;
    }

    /** Element at a raw array index (heap order, not sorted order). */
    @SuppressWarnings("unchecked")
    public T get(int index) {
        return (T) items[index];
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public void clear() {
        Arrays.fill(items, 0, size, null);
        size = 0;
    }

    public long pushes() {
        return pushes;
    }

    public long pops() {
        return pops;
    }

    /**
     * The contents in priority order, produced honestly: copy the heap and pop
     * the copy until it is empty (O(n log n)). The live heap is untouched.
     */
    public List<T> sortedSnapshot() {
        BinaryMinHeap<T> copy = new BinaryMinHeap<>();
        copy.items = Arrays.copyOf(items, Math.max(1, items.length));
        copy.size = size;
        List<T> sorted = new ArrayList<>(size);
        while (!copy.isEmpty()) {
            sorted.add(copy.pop());
        }
        return sorted;
    }

    /** True if every parent is <= its children. Used by the tests. */
    public boolean isValidHeap() {
        for (int i = 1; i < size; i++) {
            if (get(i).compareTo(get((i - 1) / 2)) < 0) {
                return false;
            }
        }
        return true;
    }
}
