# Priority Queue (Binary Min-Heap)

> Presentation notes for this concept: [docs/presentation/07_PRIORITY_QUEUE.md](../presentation/07_PRIORITY_QUEUE.md). These notes were written for Phase 01 and describe The Forgotten Sky: type `world sky` first. `show <concept>` shows one concept alone; `inspect <concept>` adds it to what is already shown. `demo` with no argument still restores seed 829104; `demo <concept>` opens a laboratory where one exists. `demo events` opens a laboratory that pops a private copy of the heap one event per `lab step`. The forest and the void use the same heap with their own event kinds.

## What you see in the terminal

The dream changes by itself. A meteor shower crosses the sky, the fog thickens or clears, the wind turns, the portal wakes and throws sparks, the moonlight brightens or dims. Nobody presses a key for these. Each one is an event waiting in a priority queue ordered by the simulation time at which it is due.

With `inspect events` a label points at the place where the next event will happen (the top of the sky for meteors, the portal for a portal pulse, and so on). It reads `PRIORITY QUEUE  next: <event> in <t>s`. The panel prints the pending events twice: in the order they will run, and in the order they actually sit in the heap array.

## Where it lives in the code

| Class | File | Relevant members |
|---|---|---|
| `BinaryMinHeap<T extends Comparable<T>>` | `src/lucid/structures/BinaryMinHeap.java` | `push`, `peek`, `pop`, private `siftUp`, `siftDown`, `swap`; `get(index)`, `size`, `clear`, `sortedSnapshot`, `isValidHeap`, counters `pushes`, `pops` |
| `EventScheduler` | `src/lucid/events/EventScheduler.java` | `schedule`, `pollDue`, `peek`, `size`, `executed`, `heapSlot`, `upcoming` |
| `WorldEvent` | `src/lucid/events/WorldEvent.java` | `time`, `type` (an `EventKind`), `sequence`, `magnitude`, `recurring`; `compareTo` |
| `EventKind` | `src/lucid/events/EventKind.java` | Interface for event kinds: `command()`, `description()`. Implemented by the enums `EventType` (sky), `ForestEvent` and `VoidEvent`. |
| `EventType` | `src/lucid/events/EventType.java` | `METEOR_SHOWER`, `FOG_SHIFT`, `WIND_CHANGE`, `PORTAL_PULSE`, `LIGHT_TRANSITION`; `fromCommand` |
| `ForgottenSky` | `src/lucid/world/ForgottenSky.java` | the drain loop in `update`; private `execute`; `triggerEvent`; `recentEvents` |
| `EventQueueInspector` | `src/lucid/inspector/EventQueueInspector.java` | `annotate`, `describe`, `lab`. It takes a `DreamWorld` and reads `world.events()`, so the same class serves all three dreams. |

## Presentation-ready code

`src/lucid/structures/BinaryMinHeap.java`, methods `push`, `pop` and `siftUp` (`siftDown` is the mirror image and is in the same file).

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

`src/lucid/events/EventScheduler.java`, method `pollDue`, and `src/lucid/world/ForgottenSky.java`, the loop in `update` that uses it.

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

## How it works

A binary heap is a complete binary tree stored in an array. No pointers are needed, because the positions follow from the index:

```
parent(i) = (i - 1) / 2      left(i) = 2i + 1      right(i) = 2i + 2

array:   [0]   [1]   [2]   [3]   [4]        (due times; illustrative values)
          7.4  19.0  12.9  27.3  36.1

tree:            7.4            <- always the earliest event
               /     \
            19.0     12.9       <- valid heap, but 19.0 sits before 12.9
            /  \
         27.3  36.1
```

The heap property is: every parent is less than or equal to both of its children. So the smallest element is always at index 0. The array is **not** sorted. Siblings and cousins are in no particular order. The inspector shows this by printing the sorted order and the raw array one above the other.

- `push` writes the new item at the end and calls `siftUp`: while the item is smaller than its parent, swap them.
- `pop` takes the root, moves the last item to the root, and calls `siftDown`: while the item is larger than its smaller child, swap with that child.
- `peek` returns `items[0]`.

Ordering comes from `WorldEvent.compareTo`. Events are compared by `time`. If two events have the same time, the lower `sequence` number wins. `EventScheduler` gives each event the next sequence number when it is scheduled, so ties run in scheduling order and runs are reproducible.

How the world uses it:

1. The constructor of `ForgottenSky` schedules five events, one of each `EventType`, at seeded random times. All are `recurring`.
2. Every simulation step, `update` calls `events.pollDue(time)` in a loop. `pollDue` peeks at the root. If it is not due, it returns `null` and the loop ends after one comparison. If it is due, it is popped and passed to `execute`.
3. `execute` applies the event (for example, sets `atmosphere.windTarget`) and, if the event is recurring, schedules its own successor at a later random time. The queue therefore never runs dry.
4. The `event <name>` command calls `triggerEvent`, which schedules a non-recurring event at the current time. It is not executed directly. It goes through the same heap and runs on the next step.

`sortedSnapshot` produces the execution order for the inspector honestly: it copies the heap and pops the copy until empty. The live heap is not touched.

## Complexity

n = pending events.

| Operation | Time | Space | Why |
|---|---|---|---|
| `peek` | O(1) | O(1) | The minimum is always at index 0. |
| `push` | O(log n), amortised over array growth | O(1) | `siftUp` climbs at most the height of a complete binary tree. The array doubles when full. |
| `pop` | O(log n) | O(1) | `siftDown` descends at most the height of the tree, with two comparisons per level. |
| `EventScheduler.pollDue`, nothing due | O(1) | O(1) | One `peek` and one comparison with the current time. |
| `EventScheduler.pollDue`, event due | O(log n) | O(1) | One `pop`. |
| `EventScheduler.schedule` | O(log n) | O(1) | One `push`. |
| `sortedSnapshot` / `upcoming` | O(n log n) | O(n) | Copies the array and pops the copy n times. Used only by the inspector panel and tests. |
| `isValidHeap` | O(n) | O(1) | Checks each element against its parent. Used only by tests. |
| Storage | - | O(n) | One array slot per pending event; the array starts at 16 slots. |

## Why this structure here

- The world asks the same question on every one of its 30 steps per second: "is the earliest event due yet?" A min-heap answers that in O(1), and almost always the answer is no.
- An unsorted list would need an O(n) scan per step to find the earliest event.
- A sorted array or sorted list gives O(1) access to the earliest event, but every insertion is O(n). Events insert all the time here, because each recurring event schedules its successor when it runs.
- A hard-coded timeline would repeat identically and could not accept `event meteor` typed by the user. With the queue, manual and automatic events share one mechanism.
- The queue is small in this world (five recurring events plus any manual ones), so the practical gain over a list is modest. The design reason is that the per-step cost stays O(1) however many events later phases add.
- `java.util.PriorityQueue` would work, but it does not expose its internal array. The hand-written heap lets the inspector show the real slots through `get(index)`.

## Live classroom demonstration

1. Type `demo`, then `inspect events`.
2. Read the panel. `Pending events` is 5 at the start. Under `Order of execution (sorted copy)` the events are listed with countdowns. Under `Heap array (a heap is not sorted)` the same events are listed by array index with their parent index.
3. Compare the two lists. Slot `[0]` is always entry 1 of the sorted list. The other slots are usually not in time order. Check the heap property aloud: each slot's `t=` is not smaller than the `t=` of the slot named as its parent.
4. Type `pause`. Type `event meteor`. The new event is due now, so it sifts up to the root: it appears at `[0]` and at position 1 with `in   0.0s`. `Pending events` is now 6.
5. Type `event fog` and then `event wind`. All three manual events have the same time. In the sorted list they appear in the order typed: meteor, fog, wind. That is the sequence-number tie-break.
6. Type `step`. All three are popped and executed in that one step. `Executed so far` rises by 3, `Pending events` drops back, and `Recently executed` lists them (newest first).
7. Type `resume`. Meteors appear. Type `speed 8` to fast-forward until a scheduled event runs. Watch its countdown reach zero, the event happen in the scene, and a new event of the same type appear further down the list with a later time: it rescheduled itself.
8. Type `speed 1`. Try `event portal` and `event light` to show the remaining event types, then `inspect off`.

## Likely viva questions

1. **What is the difference between a priority queue and a heap?**
   A priority queue is the abstract type: insert, and remove the smallest. A binary heap is one way to implement it. Here `EventScheduler` is the priority queue the world uses and `BinaryMinHeap` is the array structure behind it.

2. **Is the heap array sorted?**
   No. Only the parent-child relation is ordered. The inspector prints the raw array next to a sorted copy so the difference is visible.

3. **How do you find a node's parent and children without pointers?**
   By index arithmetic: parent `(i - 1) / 2`, children `2i + 1` and `2i + 2`. This works because the tree is complete, so the array has no gaps.

4. **Why are push and pop O(log n)?**
   A complete binary tree with n nodes has height about log2 n. `siftUp` and `siftDown` move an item along one root-to-leaf path and do constant work per level.

5. **What happens when two events have the same time?**
   `WorldEvent.compareTo` falls back to the `sequence` number, which `EventScheduler.schedule` assigns in increasing order. The event scheduled first runs first.

6. **Why is `pollDue` called in a `while` loop?**
   More than one event can be due in the same step, for example several manual events typed while paused. The loop pops until the root is in the future.

7. **Why not keep the events in a sorted list?**
   Reading the earliest would be O(1), but each insertion would be O(n). The heap gives O(1) for the check that runs every step and O(log n) for both insert and remove.

8. **How does the inspector show the execution order without disturbing the queue?**
   `sortedSnapshot` copies the array into a second heap and pops that copy until it is empty. This costs O(n log n) and leaves the live heap unchanged; the test asserts the size is the same afterwards.

## Tested by

In `tests/lucid/tests/LucidTests.java`:

- `heapOrder` ("heap pops in time order") - 500 random pushes with the heap property checked after each, `sortedSnapshot` leaves the heap untouched and matches pop order, empty heap is safe
- `heapStableTies` ("equal times run in scheduling order")
- `schedulerDue` ("only due events are released")
- `worldEventsRun` ("the world's events run autonomously") - five events at start, each reschedules itself, the heap stays valid, manual trigger accepted and unknown event rejected
- `soak` ("long run stays bounded") - the event queue stays small and events keep happening over four simulated minutes
- `inspectorConcepts` ("every concept annotates and reports real data") - checks the panel's `Pending events` equals the live `events.size()`
