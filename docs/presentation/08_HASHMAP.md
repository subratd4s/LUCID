# 08 - Hash Map

## 1. Concept name

Hash map (hash table from key to value).

## 2. Academic definition

A hash map stores key-value pairs. A hash function turns a key into an index into an array of buckets. With a good hash function and a bounded load factor, `get`, `put` and `remove` take O(1) expected time. Two keys that land in the same bucket collide; the table must resolve that, for example by chaining the colliding entries.

## 3. Why LUCID uses it

**Honest statement first: this hash map is `java.util.HashMap`. LUCID did not write it.** The line is in `GravitySim`:

```java
public final HashMap<Integer, Body> byId = new HashMap<>();
```

It is the only `java.util.HashMap` in `src/`.

The Cosmic Void simulates a few hundred bodies. They live in an `ArrayList<Body>` that is walked front to back on every step. A body's position in that list changes when other bodies die, because the list is compacted. Its `id` never changes. Some code knows a body only by its id:

- the selected body (`CosmicVoid.selectedId`), re-checked after bodies die;
- the body whose Barnes-Hut evaluation is traced for the inspector (`GravitySim.traceId`);
- a cluster star looking up the core it orbits (`Body.coreId`, in `CosmicVoid.checkMemberships`);
- the `body <id>` command.

Finding a body by id in the list would be a linear scan. The map answers in O(1) expected time.

**The contrast: a hash table LUCID did write.** `SpatialHash` (`src/lucid/structures/SpatialHash.java`) is hand-written: its own hash function, bucket array and separate chaining, all on `int` arrays. It maps a grid cell to the items in it and serves the sky's flock and the forest's fireflies. See [12_BOIDS.md](12_BOIDS.md). If an examiner asks "did you implement hashing yourself?", the answer is: yes in `SpatialHash`, no in `byId`.

## 4. Which dream demonstrates it

The Cosmic Void. Command word `hashmap` (aliases `map`, `hash`). It is in the void's `inspect` overview. It has no laboratory.

## 5. Which visual object it controls

Which body is selected and highlighted, and which core a cluster star belongs to. With the inspector on, the label reads `HASH MAP  byId.get(<id>) → <kind>` and, for a star cluster, links are drawn between the stars and the core each one finds through the map.

## 6. Exact source file

- `src/lucid/world/cosmos/GravitySim.java`
- Callers: `src/lucid/world/cosmos/CosmicVoid.java` (`update`, `checkMemberships`, `select`, `bodyCommand`)
- Key type: `src/lucid/world/cosmos/Body.java` (field `id`)
- Inspector: `src/lucid/inspector/cosmos/BodyMapInspector.java`

## 7. Exact class and method

- `GravitySim.add(BodyKind kind, double x, double y, double vx, double vy, double mass, double radius, int color)` - `byId.put`
- `GravitySim.find(int id)` - `byId.get`
- `GravitySim.removeDead()` - `byId.remove`
- `CosmicVoid.select(int id)`

## 8. Java code from the implementation

`GravitySim.add` and `GravitySim.find`. The field assignments in `add` are elided.

```java
/** Creates a body, appends it to the list and registers it in the hash map. O(1). */
public Body add(BodyKind kind, double x, double y, double vx, double vy, double mass, double radius, int color) {
    Body b = new Body(nextId++, kind);
    // ... position, velocity, mass, radius, colour
    b.index = bodies.size();
    bodies.add(b);
    byId.put(b.id, b);
    stale = true;
    return b;
}

/** Looks a body up by id through the hash map. O(1) expected. Returns null if it no longer exists. */
public Body find(int id) {
    mapLookups++;
    return byId.get(id);
}
```

`GravitySim.removeDead`, complete.

```java
public int removeDead() {
    int kept = 0;
    int n = bodies.size();
    for (int i = 0; i < n; i++) {
        Body b = bodies.get(i);
        if (b.dead) {
            byId.remove(b.id);
        } else {
            b.index = kept;
            bodies.set(kept++, b);
        }
    }
    for (int i = n - 1; i >= kept; i--) {
        bodies.remove(i);
    }
    if (kept != n) {
        stale = true;
    }
    return n - kept;
}
```

`CosmicVoid.checkMemberships`, the lookup of a star's core. The distance test in the middle is elided.

```java
private void checkMemberships() {
    List<Body> bodies = sim.bodies;
    for (int i = 1; i < bodies.size(); i++) {
        Body b = bodies.get(i);
        if (b.coreId < 0 || (b.id + steps) % 8 != 0) {
            continue;
        }
        Body core = sim.find(b.coreId);
        boolean lost = core == null || core.dead;
        // ... also lost if the star is farther than STRIP_RADIUS from its core
        if (lost) {
            b.coreId = -1;
            stripped++;
        }
    }
}
```

## 9. Explanation of the code

Two structures hold the same bodies. The `ArrayList` gives a fixed order for the integrator. The `HashMap` gives access by id.

`add` creates a body with the next id, appends it to the list and puts it in the map under its id. `find` is a counted `byId.get`. It returns `null` if the body has been removed, and every caller checks for that.

`removeDead` keeps the two structures in step. It compacts the list in one pass: each surviving body is moved down to position `kept` and its `index` is updated; each dead body is removed from the map. The survivors keep their order. The tail of the list is then dropped.

`checkMemberships` shows why ids are used. A star stores `coreId`, not a list index and not an object reference. Each star checks its core once every 8 steps. If the core has been captured or merged away, `find` returns `null` and the star becomes an ordinary body.

## 10. Time complexity

n = bodies.

| Operation | Time |
|---|---|
| `byId.get`, `byId.put`, `byId.remove` | O(1) expected. The worst case depends on collisions; `java.util.HashMap` turns a long bucket chain into a balanced tree, which bounds it at O(log n). |
| `GravitySim.find` | O(1) expected |
| `GravitySim.add` | O(1) amortised (list append and map insert) |
| `GravitySim.removeDead` | O(n): one pass over the list, whatever the number of dead bodies |
| Finding a body by id without the map | O(n) scan of the list |

## 11. Space complexity

O(n) for the map, in addition to the O(n) list. Each entry holds a boxed `Integer` key and a reference to the `Body`. The bodies themselves are not duplicated.

## 12. Important limitations

- **It is not hand-written.** The hashing, the bucket array, the resizing and the collision handling are all inside `java.util.HashMap`. LUCID only chooses when to call `put`, `get` and `remove`. The inspector cannot show buckets or chains, because the class does not expose them.
- **Keys are boxed.** The key type is `Integer`, so a lookup with an `int` id goes through `Integer.valueOf`.
- **Iteration order is unspecified.** The panel's "First entries in the map's own order" shows whatever order the map returns. Nothing in the simulation iterates the map; the integrator walks the list, which is what keeps the simulation deterministic.
- **Two structures must be kept consistent.** Every add and every removal has to touch both. The tests `simRemovalKeepsMapConsistent` and `mapMatchesList` in `tests/lucid/tests/VoidTests.java` check that they stay in step.
- **The lookups are few.** One headless run on the development machine (`java -jar lucid.jar --world void --headless --frames 600 --size 120x30`) reported `Map lookups 1809` over 600 steps with 426 bodies, about three per step. The map is the right tool for "find by id", but it is not where the void spends its time.
- There is no laboratory. `demo hashmap` replies `hashmap has no step-by-step laboratory; showing its inspector`.

## 13. Terminal commands to show it

```
world void
show hashmap
next
next
body 2
body next
body 99999
inspect off
```

- `show hashmap` prints `HashMap<Integer, Body> byId`, `Entries n   (list holds n)`, `Lookups so far`, then the result of `byId.get(<selected id>)`: kind, mass, position, velocity and list index. For a cluster star it also prints the second lookup, `core  byId.get(<coreId>) → cluster core`.
- `next` selects the next tracked body and replies `looking up id <id> (<kind>)`.
- `body <id>` selects any body by id through the map and describes it. `body next` steps through the tracked bodies.
- `body 99999` replies `body: the map has no body with id 99999 (n bodies alive)`. That is `get` returning `null`.

`Entries` and `list holds` should always show the same number. `Lookups so far` rises as the dream runs.

## 14. A short classroom explanation

"There are over four hundred bodies here. They sit in a list, and the list is compacted when a body dies, so a body's position in the list changes. Its id does not. When I select body 2, or when this cluster star asks 'where is my core?', the program only has an id. A hash map turns that id into the body in constant expected time instead of scanning the list. I want to be exact about one thing: this map is Java's own `HashMap`. The hash table I wrote by hand is the spatial hash behind the birds and the fireflies, which hashes grid cells into an `int` array with chaining."

## 15. Likely viva questions and answers

1. **Did you implement this hash map yourself?**
   No. `GravitySim.byId` is a `java.util.HashMap<Integer, Body>`. The hand-written hash table in the project is `SpatialHash`, which has its own hash function and separate chaining on `int` arrays.

2. **Why use the library here and write your own elsewhere?**
   `SpatialHash` is rebuilt 30 times per second and has to avoid allocation, so a special structure on primitive arrays pays off. The id map is touched a few times per step. A general, well-tested map is the sensible choice there.

3. **Why not store a reference to the core in each star instead of an id?**
   A reference would keep a dead core reachable and would need a separate "is it still alive?" protocol. With an id, a removed core simply is not in the map: `find` returns `null` and the star knows.

4. **Why not use the list index as the key?**
   The index changes. `removeDead` compacts the list, so every body after a removed one moves down. Ids are assigned once from `nextId` and never reused.

5. **What is the complexity of a lookup?**
   O(1) expected. It depends on the hash function spreading the keys. `Integer` hashes to its own value, and the ids are consecutive integers, so they spread evenly over the buckets.

6. **What happens on a collision?**
   `java.util.HashMap` chains the entries of one bucket in a linked list and converts a long chain to a balanced tree. That is library behaviour; LUCID does not control it. In `SpatialHash` collisions are handled by my own code: items of different cells that share a bucket are told apart by comparing the stored cell coordinates.

7. **How do the list and the map stay consistent?**
   Only two methods change the population. `add` appends to the list and puts into the map. `removeDead` removes from both in one pass. Nothing else writes to either.

8. **Does the map affect determinism?**
   No. The simulation never iterates the map; it only calls `get`, `put` and `remove` by key. All ordered work walks the `ArrayList`.
