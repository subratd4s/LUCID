# Linked List

> Presentation notes for this concept: [docs/presentation/02_LINKED_LIST.md](../presentation/02_LINKED_LIST.md). These notes were written for Phase 01 and describe The Forgotten Sky: type `world sky` first. `show <concept>` shows one concept alone; `inspect <concept>` adds it to what is already shown. `demo` with no argument still restores seed 829104; `demo <concept>` opens a laboratory where one exists. The same list class carries the particles of the forest and the void.

## What you see in the terminal

Every drifting mote of light is a node in one linked list: stardust in the sky, dust near the lake, fireflies around the islands, meteors and their trails, portal sparks, and the soft fog patches along the horizon.

Particles are born and die all the time. A meteor trail lives for 0.45 seconds. Each death is an unlink in the middle of the list.

With `inspect particles` the first six on-screen nodes are numbered `1` to `6` in list order and joined by dotted links. The label `LINKED LIST  P0001 STARDUST` (id and type vary) points at the first visible non-fog node. The panel prints the chain from `head` to `null`, with live counters.

## Where it lives in the code

| Class | File | Relevant members |
|---|---|---|
| `ParticleList` | `src/lucid/structures/ParticleList.java` | `Node` (`particle`, `next`); `head`, `tail`, `size`; `addLast`, `addFirst`, `removeAfter`, `removeFirst`, `removeIf`, `forEach`, `clear`; private `obtainNode`, `recycle`; counters `insertions`, `removals`, `freeNodes` |
| `ParticleSystem` | `src/lucid/particles/ParticleSystem.java` | `list`; constructor `ParticleSystem(int capacity)`, `capacity()`, default `MAX_PARTICLES = 640`; `spawn`, `update`, `count`, `rejected`, `pooled` |
| `Particle` | `src/lucid/particles/Particle.java` | `expired()`, `label()` |
| `ParticleType` | `src/lucid/particles/ParticleType.java` | `FIREFLY`, `STARDUST`, `DUST`, `METEOR`, `METEOR_TRAIL`, `FOG`, `PORTAL_SPARK`, `FREE`, `EMBER` |
| `ParticleListInspector` | `src/lucid/inspector/ParticleListInspector.java` | `annotate`, `describe`. It takes a `DreamWorld` and reads `world.particles()`, so the same class serves all three dreams. |

The list is also walked by `ForgottenSkyPainter.paintParticles` (drawing) and `ForgottenSky.stateHash` (determinism check).

## Presentation-ready code

`src/lucid/structures/ParticleList.java`, method `removeAfter`.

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

`src/lucid/particles/ParticleSystem.java`, method `update` (the traversal; the meteor-trail spawning after the loop is elided).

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

## How it works

Each `Node` holds one `Particle` and a `next` reference. The list keeps `head`, `tail` and a `size` counter.

```
head -> [P1] -> [P2] -> [P3] -> [P4] -> null
                                 ^ tail
```

Removing `P3` while standing on `P2` (`prev`):

```
before:  [P2] -> [P3] -> [P4]
after:   [P2] ---------> [P4]        one assignment: prev.next = target.next
```

`ParticleSystem.update` walks the list once per simulation step with two references, `prev` and `node`. It saves `node.next` before doing anything, because the node may be unlinked. If the particle has expired or left the screen, `removeAfter(prev)` unlinks it and `prev` does not move. Otherwise `prev` advances to `node`.

Three cases are handled inside `removeAfter`:

- `prev == null` means the head is being removed, so `head` moves forward.
- The target is the tail, so `tail` moves back to `prev`.
- Otherwise only `prev.next` changes.

Removed nodes are not discarded. `recycle` pushes the node onto a second linked list, `free`, which is used as a stack. `obtainNode` pops from `free` before it allocates:

```
free -> [node] -> [node] -> null      (spare nodes, particle = null)
```

There are two levels of reuse. `ParticleList` recycles `Node` objects through its free list. `ParticleSystem` recycles `Particle` objects through `pool`, a `java.util.ArrayDeque` used as a stack.

Meteors create trail particles while the list is being walked. Those spawns are not inserted during the walk. They are recorded in `pendingTrail` and appended with `spawn` after the loop ends.

The population is bounded. `spawn` refuses to add a particle once `list.size() >= capacity` and counts the refusal in `rejected`. The capacity is set per dream in the constructor: the sky and the void use `quality.scaled(ParticleSystem.MAX_PARTICLES, 200)`, which is 640 at `balanced` quality; the forest sizes it from its firefly target.

## Complexity

n = live particles.

| Operation | Time | Space | Why |
|---|---|---|---|
| `addLast` | O(1) | O(1) | The `tail` reference is kept, so no walk is needed. |
| `addFirst` | O(1) | O(1) | Only `head` and the new node's `next` change. |
| `removeAfter(prev)` | O(1) | O(1) | One link is re-pointed; the caller already holds `prev`. |
| `removeFirst` | O(1) | O(1) | It is `removeAfter(null)`. |
| `removeIf` | O(n) | O(1) | One walk; each removal inside it is O(1). |
| `ParticleSystem.update` | O(n) | O(1) | One walk; move and optional unlink are constant per node. |
| `forEach`, `clear` | O(n) | O(1) | Every node is visited once. |
| `size`, `isEmpty` | O(1) | O(1) | `size` is a counter, not a count of nodes. |
| Access by index | O(n) | - | Not provided; the engine never needs it. |
| Storage | - | O(n) | One node per live particle plus the spare nodes on the free list. A node is only allocated when the free list is empty, so the number of nodes ever allocated equals the peak population, which is at most the system's capacity (640 in the sky at `balanced` quality). |

## Why this structure here

- The engine's pattern is "walk everything once per step, and delete some of them on the way". A singly linked list does the delete in O(1) because the walk already has `prev` in hand.
- An array list would shift every later element on each removal. With many short-lived trail particles dying in the same step, that is repeated shifting every frame.
- Swap-with-last removal in an array is also O(1), but it changes the order of the particles. The list keeps birth order, which the inspector displays and which `ForgottenSky.stateHash` walks.
- A doubly linked list is not needed. Removal only happens during the forward walk, where `prev` is known, so a `prev` field in every node would be unused memory.
- The free list means that after warm-up the list allocates no new nodes while the dream runs.

## Live classroom demonstration

1. Type `demo`, then `inspect particles`.
2. Point at the numbered badges `1` to `6` on screen and the dotted links between them. These are the first six on-screen nodes in list order. The same particles head the chain in the panel, with their ids, types and positions.
3. Read the counters: `Active nodes`, `Insertions`, `Removals`, `Free-list nodes`. Let it run and show `Insertions` and `Removals` both climbing while `Active nodes` stays roughly steady.
4. Type `pause`. All counters freeze. Type `step` (or press Enter alone) a few times. The positions in the panel change by a small amount each step.
5. Type `event meteor`. The reply is `event scheduled: meteor`. Nothing happens yet, because the simulation is paused.
6. Type `step 30`. Meteors appear and leave trails. `Insertions` jumps, because every meteor adds a trail node on every step. The bottom line of the panel now lists `meteor` and `meteor trail` counts.
7. Type `step 30` again. The trails have a life of 0.45 seconds, so `Removals` now jumps and `Free-list nodes` changes as nodes are recycled and reused.
8. Type `resume`. Type `speed 0.25` to watch births and deaths in slow motion, then `speed 1`.
9. Type `inspect off`.

## Likely viva questions

1. **Why a linked list instead of an `ArrayList`?**
   Particles die at arbitrary positions on every step. During the walk in `ParticleSystem.update` the previous node is always known, so `removeAfter(prev)` is one assignment. An array list would shift all later elements for each removal.

2. **Why singly linked and not doubly linked?**
   Removal only happens during a forward traversal that carries a `prev` reference. A backward link in each node would never be used.

3. **What is the free list?**
   A second singly linked list inside `ParticleList`, used as a stack. `recycle` pushes a removed node onto it and `obtainNode` pops from it before allocating a new `Node`.

4. **What happens when the tail is removed?**
   `removeAfter` checks `target == tail` and sets `tail = prev`. If the list becomes empty, `prev` is `null`, so both `head` and `tail` end up `null`.

5. **Why does `update` read `node.next` before processing the node?**
   If the node is removed, `recycle` overwrites its `next` field to link it into the free list. Saving `next` first keeps the traversal on the live list.

6. **Why are meteor trails spawned after the loop and not inside it?**
   Appending during the walk would change the list under the traversal, and the new node would be visited in the same step. The spawns are queued in `pendingTrail` and linked in when the walk has finished.

7. **Is the list from `java.util`?**
   No. `ParticleList` and its `Node` are hand-written. The only library collection in the particle code is the `ArrayDeque` in `ParticleSystem` that pools dead `Particle` objects.

8. **How do you know memory stays bounded?**
   `spawn` refuses new particles at the system's capacity (640 in the sky at `balanced` quality) and counts the refusals. Nodes and particles are both recycled, so allocation stops once the peak population has been reached.

## Tested by

In `tests/lucid/tests/LucidTests.java`:

- `listInsertion` ("insertion keeps order and links")
- `listRemoval` ("removal at head, middle and tail")
- `listRemoveIfAndRecycling` ("removeIf and node recycling")
- `particleExpiration` ("particles expire and are unlinked")
- `particleCap` ("particle population is bounded")
- `inspectorConcepts` ("every concept annotates and reports real data") - checks that the panel's `Active nodes` equals the live `list.size()`
- `soak` ("long run stays bounded")
