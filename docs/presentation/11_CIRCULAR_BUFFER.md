# 11 - Circular Buffer

## 1. Concept name

Circular buffer (ring buffer) with a fixed capacity.

## 2. Academic definition

A circular buffer is a fixed-size array used as if its two ends were joined. A write index advances by one on every insertion and wraps to 0 after the last slot (index arithmetic modulo the capacity). Once the buffer is full, each new entry overwrites the oldest one. Insertion and indexed access are O(1), and the memory used never changes.

## 3. Why LUCID uses it

Some bodies in the Cosmic Void leave a trail: a fading line showing where they have just been. A trail needs only the last N positions. Two simpler choices would be worse:

- A list that grows would use more and more memory for positions that are never drawn again.
- An array where the oldest entry is removed by shifting everything down would cost O(N) per insertion.

A circular buffer keeps exactly N slots. Recording a position is one write and one index update.

## 4. Which dream demonstrates it

The Cosmic Void. Command word `circularbuffer` (aliases `ring`, `buffer`, `trail`, `circular`). The enum constant is `Concept.RINGBUFFER`. It is in the void's `inspect` overview. It has no laboratory.

## 5. Which visual object it controls

The orbital trail behind each tracked body. The tracked bodies are the wanderers and the cluster cores (`CosmicVoid.tracked`); the small disc bodies have no trail. `CosmicVoidPainter.paintTrails` draws each trail straight from the buffer, oldest entry dim, newest bright.

Each buffer holds `TRAIL_CAPACITY` = 96 positions. One position is recorded every `TRAIL_EVERY` = 2 simulation steps. At 30 steps per second that is 6.4 seconds of orbit.

## 6. Exact source file

- `src/lucid/structures/CircularBuffer.java`
- Owner: `src/lucid/world/cosmos/Body.java` (field `trail`)
- Writer: `src/lucid/world/cosmos/CosmicVoid.java` (`update`; constants `TRAIL_CAPACITY`, `TRAIL_EVERY`)
- Reader: `src/lucid/world/cosmos/CosmicVoidPainter.java` (`paintTrails`)
- Inspector: `src/lucid/inspector/cosmos/TrailInspector.java`

## 7. Exact class and method

- `CircularBuffer.push(double x, double y)`
- `CircularBuffer.slotOf(int i)`
- `CircularBuffer.x(int i)`, `CircularBuffer.y(int i)`
- `CircularBuffer.overwritten()`

## 8. Java code from the implementation

The fields and `CircularBuffer.push`, complete. The constructor and the `pushes` counter field are not shown.

```java
private final double[] xs;
private final double[] ys;
/** The slot the next push will write to. When the buffer is full this is also the oldest slot. */
private int writeIndex;
private int size;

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
```

`CircularBuffer.slotOf`, `x` and `y`, complete.

```java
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
```

The writer, from `CosmicVoid.update`.

```java
if (steps % TRAIL_EVERY == 0) {
    for (int i = 0; i < tracked.size(); i++) {
        Body b = tracked.get(i);
        b.trail.push(b.x - hole.x, b.y - hole.y); // as seen from the hole, like everything on screen
    }
}
```

## 9. Explanation of the code

**State.** Two parallel `double` arrays hold the x and y of each position. `writeIndex` is the slot the next push will use. `size` is how many slots hold data; it grows to the capacity and then stays there.

**Push.** Write at `writeIndex`, then advance it modulo the capacity. While the buffer is filling, `size` grows. Once it is full, `writeIndex` points at the oldest entry, so the next push overwrites exactly that one. Nothing is shifted and nothing is allocated.

**Reading in age order.** The caller asks for logical entry `i`, where 0 is the oldest and `size - 1` the newest. The oldest entry sits `size` slots behind the write index, so the array slot is `(writeIndex - size + i) mod capacity`. The code adds `xs.length` before taking `%` because Java's `%` can return a negative number for a negative left operand.

**Use.** Every second step, `CosmicVoid.update` pushes each tracked body's position relative to the black hole. The painter loops `i` from 0 to `size - 1` and uses `i` to choose brightness and glyph: older entries are dimmer.

## 10. Time complexity

| Operation | Time |
|---|---|
| `push` | O(1), always. No amortisation: the array never grows. |
| `x(i)`, `y(i)`, `slotOf(i)` | O(1) |
| `size`, `isFull`, `writeIndex`, `overwritten` | O(1) |
| `clear` | O(1): it resets the two indices and leaves the arrays as they are |
| Drawing one trail | O(size), at most 96 entries |

## 11. Space complexity

Fixed: two `double` arrays of the capacity, allocated once in the constructor. With capacity 96 that is 192 doubles per tracked body. One headless run on the development machine (`java -jar lucid.jar --world void --headless --frames 600 --size 120x30`) reported `Trails 4 x 96 slots`.

## 12. Important limitations

- **Old data is lost.** That is the point of the structure, but it means the trail cannot show more than the last 96 recorded positions.
- **The capacity is fixed at construction.** There is no resize.
- **There is no remove operation.** Entries leave only by being overwritten, or all at once with `clear`.
- **It is a history buffer, not a queue.** There is a write index but no separate read index and no "dequeue". The forest's `IntQueue` is also a circular array, but it has a head, removes from the front, and grows when full. See [04_QUEUE_BFS.md](04_QUEUE_BFS.md).
- **Positions are stored relative to the black hole**, because the view is centred on it. They are simulation coordinates, not screen cells.
- **A sample is taken every second step.** Between two samples the trail is not recorded; a very fast body leaves gaps between trail cells.
- **Only tracked bodies have one.** When a tracked body dies it is removed from `tracked` and its buffer goes with it.
- **Not thread-safe.** Nothing in LUCID's simulation is multi-threaded, so it does not need to be.

## 13. Terminal commands to show it

```
world void
show circularbuffer
next
next
speed 4
speed 1
pause
step
step
resume
inspect off
```

- `show circularbuffer` labels the tail of the selected body's trail: `CIRCULAR BUFFER  B<id> trail n/96, write index k`. Every stored position is marked. Three tags are drawn on the trail: `oldest [slot]`, `newest [slot]`, and `slot 0` where the array's own seam falls.
- The panel shows `Capacity 96 positions, fixed`, `Size`, `Write index`, `Pushes` and `overwritten`, the `Oldest` and `Newest` entries with their array slots, and the array slots around the write index.
- `next` selects the next tracked body and replies `trail of B<id> (<kind>)`.
- `pause`, then `step` twice: one push happens every two steps. `Write index` and `Pushes` rise by one; once the buffer is full, `overwritten` rises by one as well and the `oldest` tag moves one position along the trail.
- After a few seconds of running the buffer is full (`Size 96 (full)`) and the write index keeps wrapping from 95 to 0.

`show trail`, `show ring` and `show buffer` open the same inspector.

## 14. A short classroom explanation

"This body's trail is its last 96 positions. They are stored in a fixed array with a write index that goes round and round. Each new position is written at the write index, and the index moves on by one, wrapping to zero after slot 95. When the array is full, the slot being written is always the oldest one, so the oldest position disappears by itself. Nothing is shifted and no memory is allocated. Look at the tags: the newest and the oldest entry sit in neighbouring array slots, although they are at opposite ends of the trail on screen. And 'slot 0' is somewhere in the middle: the array's start has no special meaning."

## 15. Likely viva questions and answers

1. **Why not an `ArrayList` and remove the first element when it gets too long?**
   Removing index 0 of an array list shifts every other element: O(N) per recorded position. The circular buffer does the same job in O(1) with no shifting.

2. **How do you get the i-th oldest entry?**
   `slotOf(i) = (writeIndex - size + i + capacity) % capacity`. The oldest entry is `size` slots behind the write index. Adding the capacity keeps the left operand non-negative, because Java's `%` keeps the sign of the dividend.

3. **How do you know where the oldest entry is without a second index?**
   From `writeIndex` and `size`. Before the buffer is full the oldest is slot 0. Once it is full the oldest is the slot at `writeIndex`, the next to be overwritten. One formula covers both cases.

4. **What happens when the buffer is full?**
   `push` overwrites the oldest position. `size` stays at the capacity. `overwritten()` returns `pushes - size`, the number of positions that have been dropped. The test `circularBufferWraps` checks the order after wrapping.

5. **How is this different from your BFS queue? Both are circular arrays.**
   `IntQueue` is a FIFO queue: values are removed from the front, and the array doubles when full, so nothing is ever lost. `CircularBuffer` never removes and never grows; when full it discards the oldest value. One is a work list, the other a sliding window of history.

6. **Why two arrays instead of an array of point objects?**
   Recording a position then allocates nothing. With point objects every push would either create a new object or need a pool. The buffers are written 15 times per second per tracked body.

7. **Why 96 positions?**
   It is a tuning constant, `CosmicVoid.TRAIL_CAPACITY`. With one sample every 2 steps at 30 steps per second it gives a 6.4-second trail, long enough to show the shape of an orbit without filling the screen.

8. **Is `clear` O(n)?**
   No. It sets `writeIndex` and `size` to 0. The old values stay in the arrays but can no longer be reached through `x(i)` and `y(i)`, because `slotOf` rejects any index not below `size`.
