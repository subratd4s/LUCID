package lucid.structures;

import java.util.function.Consumer;
import java.util.function.Predicate;
import lucid.particles.Particle;

/**
 * Hand-written singly linked list that stores every live particle.
 *
 * Why a linked list: particles are born at the tail and die at arbitrary
 * positions every frame. While walking the list we always hold the previous
 * node, so removing a dead particle is O(1) - just re-point one link. An
 * array would have to shift everything after it.
 *
 * Removed nodes are not thrown away: they go onto an internal free list (a
 * second linked list, used as a stack) and are reused by the next insertion,
 * so a running dream allocates no new nodes once it has warmed up.
 *
 *   head -> [P1] -> [P2] -> [P3] -> null
 *                            ^ tail
 */
public final class ParticleList {

    /** One link in the chain. */
    public static final class Node {
        public Particle particle;
        public Node next;
    }

    private Node head;
    private Node tail;
    private int size;

    private Node free;
    private int freeCount;

    private long insertions;
    private long removals;

    /** Appends at the tail. O(1). */
    public Node addLast(Particle p) {
        Node node = obtainNode(p);
        if (tail == null) {
            head = node;
        } else {
            tail.next = node;
        }
        tail = node;
        size++;
        insertions++;
        return node;
    }

    /** Inserts at the head. O(1). */
    public Node addFirst(Particle p) {
        Node node = obtainNode(p);
        node.next = head;
        head = node;
        if (tail == null) {
            tail = node;
        }
        size++;
        insertions++;
        return node;
    }

    /**
     * Unlinks the node that follows {@code prev}; pass null to unlink the
     * head. O(1) - this is the operation the linked list exists for.
     *
     * @return the particle that was removed, or null if there was nothing to remove
     */
    public Particle removeAfter(Node prev) {
        Node target = (prev == null) ? head : prev.next;
        if (target == null) {
            return null;
        }
        if (prev == null) {
            head = target.next;
        } else {
            prev.next = target.next;
        }
        if (target == tail) {
            tail = prev;
        }
        Particle p = target.particle;
        recycle(target);
        size--;
        removals++;
        return p;
    }

    public Particle removeFirst() {
        return removeAfter(null);
    }

    /**
     * Single traversal that removes every particle matching the predicate.
     * O(n) for the walk, O(1) per removal.
     */
    public int removeIf(Predicate<Particle> dead) {
        int removed = 0;
        Node prev = null;
        Node node = head;
        while (node != null) {
            Node next = node.next;
            if (dead.test(node.particle)) {
                removeAfter(prev);
                removed++;
            } else {
                prev = node;
            }
            node = next;
        }
        return removed;
    }

    /** Visits every particle from head to tail. */
    public void forEach(Consumer<Particle> visitor) {
        for (Node n = head; n != null; n = n.next) {
            visitor.accept(n.particle);
        }
    }

    public void clear() {
        while (head != null) {
            removeAfter(null);
        }
    }

    public Node head() {
        return head;
    }

    public Node tail() {
        return tail;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public long insertions() {
        return insertions;
    }

    public long removals() {
        return removals;
    }

    /** Number of recycled nodes waiting on the free list. */
    public int freeNodes() {
        return freeCount;
    }

    private Node obtainNode(Particle p) {
        Node node;
        if (free != null) {
            node = free;
            free = node.next;
            freeCount--;
        } else {
            node = new Node();
        }
        node.particle = p;
        node.next = null;
        return node;
    }

    private void recycle(Node node) {
        node.particle = null;
        node.next = free;
        free = node;
        freeCount++;
    }
}
