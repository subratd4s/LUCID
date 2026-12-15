# 07 - Priority Queue (Binary Min-Heap)

## 1. Concept name

Priority queue, implemented as a binary min-heap in an array.

## 2. Academic definition

A priority queue is an abstract data type with two main operations: insert an element, and remove the element with the smallest key. A binary heap is one implementation. It is a complete binary tree stored in an array, where every parent is less than or equal to its children (the heap property). The smallest element is always at index 0. The array as a whole is not sorted.

```
parent(i) = (i - 1) / 2      left(i) = 2i + 1      right(i) = 2i + 2
```

## 3. Why LUCID uses it

Each dream changes by itself: a meteor shower, a fog shift, a firefly emergence, a gravity shift. Every such event is scheduled for a simulation time. On every step the world asks one question: "is the earliest event due yet?" A min-heap keyed on the due time answers that in O(1), and almost always the answer is no. Inserting and removing cost O(log n). There is no hard-coded timeline and no per-step scan of a list.

## 4. Which dream demonstrates it

All three. `DreamWorld.events()` returns the dream's `EventScheduler`, and `EventQueueInspector` takes a `DreamWorld`. The concept is in every dream's `inspect` overview and has a laboratory in every dream. Command word `events` (aliases `heap`, `pq`).

Each dream has its own event kinds. All implement the interface `EventKind` and travel through the same heap class.

| Dream | Enum | Names accepted by `event <name>` |
|---|---|---|
| The Forgotten Sky | `EventType` | `meteor`, `fog`, `wind`, `portal`, `light` |
| The Silent Forest | `ForestEvent` | `fireflies`, `fog`, `wind`, `pulse`, `migrate`, `light`, `portal` |
| The Cosmic Void | `VoidEvent` | `meteor`, `dust`, `gravity`, `arrival`, `rift`, `light` |

## 5. Which visual object it controls

When things happen. The label points at the screen cell where the next event will be seen (`DreamWorld.eventAnchor`) and reads `PRIORITY QUEUE  next: <event> in <t>s`.

## 6. Exact source file

- `src/lucid/structures/BinaryMinHeap.java`
- `src/lucid/events/EventScheduler.java`
- `src/lucid/events/WorldEvent.java`, `src/lucid/events/EventKind.java`
- Event kinds: `src/lucid/events/EventType.java`, `src/lucid/world/forest/ForestEvent.java`, `src/lucid/world/cosmos/VoidEvent.java`
- Inspector: `src/lucid/inspector/EventQueueInspector.java`

## 7. Exact class and method

- `BinaryMinHeap.push(T item)`, `BinaryMinHeap.pop()`, `BinaryMinHeap.peek()`; private `siftUp(int i)`, `siftDown(int i)`
- `EventScheduler.schedule(EventKind type, double time, double magnitude, boolean recurring)`
- `EventScheduler.pollDue(double now)`
- `WorldEvent.compareTo(WorldEvent other)`

## 8. Java code from the implementation

`BinaryMinHeap.push` and `BinaryMinHeap.pop`, complete.

```java
public void push(T item) {
    if (size == items.length) {
        items = Arrays.copyOf(items, size * 2);
    }
    items[size] = item;
    siftUp(size);
    size++;
    pushes++;
}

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
```

`BinaryMinHeap.siftUp`, complete.

```java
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
```

`BinaryMinHeap.siftDown`, complete.

```java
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
```

`EventScheduler.pollDue`, complete, and the loop in `ForgottenSky.update` that uses it. `SilentForest.update` and `CosmicVoid.update` contain the same loop.

```java
public WorldEvent pollDue(double now) {
    WorldEvent next = heap.peek();
    if (next == null || next.time > now) {
        return null;
    }
    executed++;
    return heap.pop();
}
```

```java
// Run every event that has come due. O(1) to check, O(log n) to remove.
WorldEvent due;
while ((due = events.pollDue(time)) != null) {
    execute(due);
}
```

## 9. Explanation of the code

`push` writes the new item in the first free slot at the end of the array, then `siftUp` swaps it with its parent while it is smaller than the parent. `pop` saves the root, moves the last item to index 0, and `siftDown` swaps it with its smaller child until neither child is smaller. Both follow one path between the root and a leaf.

`pollDue` peeks at the root. If there is no event, or the earliest one is still in the future, it returns `null` after one comparison. Otherwise it pops and returns the event. The world calls it in a `while` loop because several events can be due in the same step.

The order comes from `WorldEvent.compareTo`: first by `time`, then by `sequence`. `EventScheduler.schedule` gives each event the next sequence number, so events with the same time run in the order they were scheduled, and runs are reproducible.

A recurring event schedules its own successor when it runs, so the queue never runs dry. The `event <name>` command does not execute anything directly: `triggerEvent` schedules a non-recurring event at the current time, and it runs through the same heap on the next step.

## 10. Time complexity

n = pending events.

| Operation | Time |
|---|---|
| `peek` | O(1) |
| `push` | O(log n); the array doubles when full, so O(n) on that one call |
| `pop` | O(log n) |
| `EventScheduler.pollDue`, nothing due | O(1) |
| `EventScheduler.pollDue`, event due | O(log n) |
| `sortedSnapshot` (used by the inspector panel) | O(n log n): it copies the heap and pops the copy |
| `isValidHeap` (tests) | O(n) |

## 11. Space complexity

O(n): one array slot per pending event. The array starts with 16 slots.

## 12. Important limitations

- **The queues are small.** One headless run per dream on the development machine (`java -jar lucid.jar --world <sky|forest|void> --headless --frames 600 --size 120x30`) reported 5, 7 and 6 events queued. At that size a sorted list would be just as fast in practice. The heap is the right structure because its per-step cost stays O(1) however many events are added, not because it is measurably faster here.
- **No removal of an arbitrary event and no decrease-key.** Only the root can be removed. A scheduled event cannot be cancelled or moved.
- **The array is not sorted.** Reading the events in time order needs `sortedSnapshot`, which costs O(n log n) and allocates a copy. Only the inspector and the tests do that.
- **Ties are broken by a sequence number**, not by the heap. A binary heap alone is not stable.
- **The laboratory pops a copy.** `demo events` copies the pending events into a private heap and pops that. The dream's own queue is untouched, so nothing actually happens in the scene when the laboratory pops an event.
- `java.util.PriorityQueue` would also work. The hand-written heap exposes `get(index)`, which lets the inspector print the real array slots.

## 13. Terminal commands to show it

```
world sky
show events
pause
event meteor
event fog
event wind
step
resume
demo events
lab pause
lab reset
lab step
lab step
lab off
inspect off
```

- `show events` prints the pending events twice: `Order of execution (sorted copy)` and `Heap array (a heap is not sorted)`, each heap slot with its parent index.
- While paused, `event meteor`, `event fog`, `event wind` schedule three events for the same instant. They appear at the top of the sorted list in the order typed (the sequence tie-break). The reply to each is `event scheduled: <name>`.
- `step` executes all three in one step. `Executed so far` rises by 3 and `Recently executed` lists them.
- `demo events` opens the laboratory on a copy. After `lab reset`, each `lab step` is one `pop()`. The panel shows `Heap array now` and `Popped, in order`: the times come out ascending although the array was never sorted. The status line reads `popped <name>, n left`.

The same commands work in the forest and the void with their own event names, for example `world forest`, `event fireflies`, or `world void`, `event arrival`.

## 14. A short classroom explanation

"The dream changes by itself, and this is the schedule. It is a priority queue: the event with the earliest time always comes out first. It is stored as a binary heap in an array. Look at the two lists. The top one is sorted by time. The bottom one is the real array, and it is not sorted. The only promise is that each slot is no earlier than its parent, so slot zero is always the next event. Checking it costs one comparison per frame. Inserting and removing cost log n. When I type `event meteor` it does not run directly; it goes into the same heap and sifts up to the root."

## 15. Likely viva questions and answers

1. **What is the difference between a priority queue and a heap?**
   A priority queue is the abstract type: insert, and remove the smallest. A binary heap is one implementation. Here `EventScheduler` is the priority queue the world uses and `BinaryMinHeap` is the array structure behind it.

2. **Is the heap array sorted?**
   No. Only the parent-child relation is ordered. The inspector prints the raw array beside a sorted copy to show the difference.

3. **How do you find a parent or child without pointers?**
   By index arithmetic: parent `(i - 1) / 2`, children `2i + 1` and `2i + 2`. It works because the tree is complete, so the array has no gaps.

4. **Why are push and pop O(log n)?**
   A complete binary tree with n nodes has height about log2 n. `siftUp` and `siftDown` move one item along one root-to-leaf path with constant work per level.

5. **What happens when two events have the same time?**
   `WorldEvent.compareTo` falls back to the `sequence` number, which `EventScheduler.schedule` assigns in increasing order. The test `heapStableTies` checks it.

6. **With five to seven events, is a heap really needed?**
   Not for speed. A sorted list would do at this size. The heap keeps the per-step check O(1) and insertion O(log n) for any number of events, and the hand-written array lets the inspector show how a heap is laid out.

7. **How do the three dreams share one queue class when their events differ?**
   `WorldEvent.type` is an `EventKind`, an interface with `command()` and `description()`. `EventType`, `ForestEvent` and `VoidEvent` are enums that implement it. The heap only compares `WorldEvent`s by time and sequence, so it does not care which enum the kind comes from.

8. **Can an event be cancelled?**
   No. The heap supports `push`, `peek` and `pop` only. Removing an arbitrary element would need its index and a sift in both directions; that is not implemented.
