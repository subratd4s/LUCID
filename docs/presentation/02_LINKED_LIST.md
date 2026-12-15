# 02 - Linked List

## 1. Concept name

Singly linked list (with a tail reference and a free list).

## 2. Academic definition

A linked list is a sequence of nodes. Each node holds one element and a reference to the next node. Elements are reached by following the references from the head. Inserting or removing a node costs O(1) once the neighbouring node is known, because only references change. Access by position costs O(n).

## 3. Why LUCID uses it

Particles are born and die all the time, at arbitrary positions in the sequence. Each simulation step walks every particle once, moves it, and removes the ones that have expired. During that walk the previous node is already in hand, so a removal is one assignment. An array would have to shift every later element.

## 4. Which dream demonstrates it

All three. Every dream owns one `ParticleSystem` (returned by `DreamWorld.particles()`), and every `ParticleSystem` keeps its live particles in one `ParticleList`. `ParticleListInspector` takes a `DreamWorld`, so the same inspector works in each dream. The concept is in the `inspect` overview of all three.

## 5. Which visual object it controls

- The Forgotten Sky: stardust, dust, fireflies, meteors and their trails, fog patches, portal sparks.
- The Silent Forest: the fireflies (particles of type `FREE`, steered by the forest) and gate sparks.
- The Cosmic Void: drifting dust (`FREE`) and embers (`EMBER`).

## 6. Exact source file

- `src/lucid/structures/ParticleList.java`
- `src/lucid/particles/ParticleSystem.java`
- Inspector: `src/lucid/inspector/ParticleListInspector.java`

## 7. Exact class and method

- `ParticleList.addLast(Particle p)`
- `ParticleList.removeAfter(Node prev)`
- `ParticleSystem.update(double dt, double time, double wind, int width, int height, int horizon)`

## 8. Java code from the implementation

`ParticleList.removeAfter`, complete.

```java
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
```

`ParticleSystem.update`, the traversal. The meteor-trail spawning after the loop is elided.

```java
public void update(double dt, double time, double wind, int width, int height, int horizon) {
    ParticleList.Node prev = null;
    ParticleList.Node node = list.head();
    while (node != null) {
        Particle p = node.particle;
        ParticleList.Node next = node.next;
        p.age += dt;
        move(p, dt, time, wind, horizon);
        boolean outside = p.x < -12 || p.x > width + 12 || p.y < -6 || p.y > height + 4;
        if (p.expired() || outside) {
            list.removeAfter(prev); // prev stays where it is
            counts[p.type.ordinal()]--;
            pool.push(p);
        } else {
            prev = node;
        }
        node = next;
    }
    // ...
}
```

`ParticleList.obtainNode` and `recycle`, the free list.

```java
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
```

## 9. Explanation of the code

`removeAfter(prev)` unlinks the node that follows `prev`. Passing `null` removes the head. There are three cases: the head moves forward, or `prev.next` skips the target, and in either case the tail moves back if the target was the tail. The removed node is handed to `recycle`.

`update` walks the list with two references, `prev` and `node`. It reads `node.next` first, because a removed node's `next` field is about to be reused. If the particle has expired or left the screen, `removeAfter(prev)` unlinks it and `prev` does not move. Otherwise `prev` advances.

`recycle` pushes the removed node onto `free`, a second linked list used as a stack. `obtainNode` pops from `free` before it allocates. After warm-up the list creates no new nodes.

## 10. Time complexity

n = live particles.

| Operation | Time |
|---|---|
| `addLast`, `addFirst` | O(1) |
| `removeAfter(prev)`, `removeFirst` | O(1) |
| `removeIf` | O(n): one walk, O(1) per removal |
| `ParticleSystem.update` | O(n): one walk |
| `size`, `isEmpty` | O(1): `size` is a counter |
| Access by index | not provided; it would be O(n) |

## 11. Space complexity

O(n) nodes for the live particles, plus the spare nodes on the free list. A node is only allocated when the free list is empty, so the number of nodes ever allocated equals the peak population. That peak is bounded by the `ParticleSystem` capacity.

## 12. Important limitations

- No random access. Reaching the k-th particle means following k links.
- Removal needs the previous node. The list is singly linked, so a node cannot remove itself.
- Nodes are separate heap objects. A traversal follows references and is less cache-friendly than scanning an array.
- The population is capped. `ParticleSystem.spawn` returns `null` and counts a rejection once `list.size() >= capacity`. The default is `ParticleSystem.MAX_PARTICLES = 640`. The sky and the void pass `quality.scaled(MAX_PARTICLES, 200)`; the forest computes its capacity from its firefly target.
- `ParticleSystem` pools dead `Particle` objects in a `java.util.ArrayDeque`. Only the list itself is hand-written.
- There is no laboratory for this concept. `demo particles` shows the inspector.

## 13. Terminal commands to show it

```
world sky
show particles
pause
event meteor
step 30
step 30
resume
inspect off
```

`show particles` numbers the first six on-screen nodes `1` to `6` in list order and joins them with dotted links. The label reads `LINKED LIST  P0001 STARDUST` (id and type vary). The panel prints the chain from `head` to `null`, then `Active nodes n / capacity`, `Insertions`, `Removals` and `Free-list nodes`.

`event meteor` while paused schedules a shower. `step 30` runs it: each meteor adds a trail node on every step. The next `step 30` shows `Removals` rise, because a trail segment lives 0.45 seconds.

The same command works in the other dreams: `world forest` then `show particles`, or `world void` then `show particles`. The aliases `show list` and `show linkedlist` are accepted.

## 14. A short classroom explanation

"Every mote of light on screen is a node in one linked list that I wrote by hand. The badges 1 to 6 are the first six nodes, and the dotted lines are the `next` references. Particles die in the middle of the list all the time. When one dies I already hold the node before it, so removing it is one assignment: `prev.next = target.next`. Watch the counters: insertions and removals keep climbing while the number of active nodes stays about the same. The removed nodes go onto a free list and are reused, so the list stops allocating."

## 15. Likely viva questions and answers

1. **Why a linked list instead of an `ArrayList`?**
   Particles die at arbitrary positions on every step. The walk in `ParticleSystem.update` always knows the previous node, so `removeAfter(prev)` is O(1). An array list would shift all later elements for each removal.

2. **Could an array do the same with swap-with-last removal?**
   Yes, that is also O(1) and it is more cache-friendly. It changes the order of the elements. The list keeps birth order, which the inspector displays and the state hash walks. This is a design choice, not a proof that the list is faster.

3. **Why singly linked and not doubly linked?**
   Removal only happens during a forward walk that carries `prev`. A backward link in each node would never be used.

4. **What is the free list?**
   A second singly linked list inside `ParticleList`, used as a stack. `recycle` pushes a removed node; `obtainNode` pops one before allocating.

5. **Why does `update` read `node.next` before processing the node?**
   If the node is removed, `recycle` overwrites its `next` field to link it into the free list. Reading `next` first keeps the walk on the live list.

6. **Why are meteor trails spawned after the loop?**
   Appending during the walk would change the list under the traversal. The spawns are queued in `pendingTrail` and added when the walk has finished.

7. **Is the list from `java.util`?**
   No. `ParticleList` and its `Node` are hand-written. The only library collection in the particle code is the `ArrayDeque` that pools dead `Particle` objects.

8. **How do you know memory stays bounded?**
   `spawn` refuses new particles at the capacity and counts the refusals (`rejected()`). Nodes and particles are both recycled, so allocation stops at the peak population.
