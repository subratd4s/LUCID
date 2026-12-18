# Prompt for the LUCID presentation

Copy everything below the line into your slide-making AI tool (Claude, Gamma, Copilot in PowerPoint, Canva, …). Replace the `[brackets]` first.

---

Create a 7-slide PowerPoint presentation for my university Data Structures and Algorithms project, **LUCID**. It must be **visually stunning** and **easy to explain out loud**: few words per slide, big visuals, one clear idea per slide. I will present it live and then answer viva questions.

## Design direction

- **Mood:** a dark, dreamy, cinematic look. Think night sky, glowing forest, black hole. Not a corporate template.
- **Background:** near-black deep navy (#05060F) with a very soft violet glow or star field. Use the same base on every slide.
- **Colours:** silver-white text (#E9EAFB), violet (#9D6BFF) and cyan (#6FE3FF) for highlights, warm amber (#F0C987) only for the most important word on each slide.
- **Fonts:** a clean geometric sans for headings (Montserrat, Poppins or Segoe UI Light, letter-spaced titles), and a monospace font (Cascadia Code, JetBrains Mono or Consolas) for code and anything "terminal".
- **Layout:** a lot of empty space. At most 3 to 5 short bullets per slide, each under 10 words. Put detail in the speaker notes, not on the slide.
- **Motifs:** thin glowing lines, small dots like stars, subtle rounded "terminal window" frames (dark box, three small dots at the top left) around screenshots and code.
- **Animation:** gentle fades only, one bullet at a time. No spinning or bouncing.
- **Speaker notes:** write a short, conversational script for every slide (what I should say, 30 to 60 seconds each).

## Project facts (use only these, do not invent features or numbers)

- **Full title:** LUCID — A Real-Time Procedural Dream World Engine with Interactive Data Structure and Algorithm Visualization Using Core Java.
- **Tagline:** *Where Algorithms Dream.*
- It runs **inside an ordinary terminal**, written in **100% core Java 17 with zero libraries**: no GUI, no images, nothing prerecorded.
- It draws a living, animated world using coloured text characters. Each terminal cell is used like one pixel, and the whole screen is a 2D matrix.
- **Three dream worlds**, connected by portals:
  - **The Forgotten Sky:** moon, mountains, floating temple ruins, a lake, a flock of birds. Uses a 2D matrix, linked list, tree, recursion (midpoint displacement), Boids flocking, spatial hash, priority queue (binary min-heap).
  - **The Silent Forest:** glowing forest with recursive trees, a river, creatures and fireflies. Uses recursive trees, a queue with BFS (shortest path), a stack with DFS (exploration), flood fill (finding connected water).
  - **The Cosmic Void:** a black hole with an orbiting disc and fading trails. Uses a gravity simulation, a quadtree with the Barnes-Hut algorithm, a circular buffer, a hash map.
- **The dreams form a graph** (adjacency list). BFS finds the route between dreams, and a **stack** remembers where you came from, so going back restores a dream exactly as you left it.
- **15 data structures and algorithms in total**, each doing real work on screen. Most are hand-written: linked list, binary heap, tree, spatial hash, queue, stack, quadtree, circular buffer, graph.
- **Interactive inspector:** type `inspect` and every structure is labelled on screen with a number. Type that number and a live box explains exactly what the structure is doing to that element right now. `demo bfs` runs an algorithm step by step.
- **Presentation mode:** `presentation start` gives a guided 23-stop walk through all three worlds.
- **Quality:** runs at 30 frames per second; 124 automated tests pass; the same seed always produces the same world.

## The 7 slides

### Slide 1 — Title and team members
- Huge title **LUCID**, letter-spaced, glowing softly. Under it: *Where Algorithms Dream.*
- Smaller: the full official title.
- Team members: `[Name 1 – Roll No.]`, `[Name 2 – Roll No.]`, `[Name 3 – Roll No.]`. Guide: `[Guide name]`. `[Department, College, Year]`.
- Background: my screenshot of the black hole or the forest, darkened, with the title over it.

### Slide 2 — Abstract
- One strong sentence at the top: *"LUCID turns data structures into a living world you can watch, inspect and step through."*
- Then 4 icons in a row, each with one line:
  - 🖥 **Terminal only:** pure Java, zero libraries
  - 🌌 **3 dream worlds:** generated, never prerecorded
  - 🧠 **15 data structures:** each one doing real work
  - 🔍 **Live inspector:** see and explain every structure
- Speaker notes: a 4-sentence abstract in plain words.

### Slide 3 — Existing system
- Title: *"How DSA is usually taught"*
- Left side: a dull grey sketch of a whiteboard with boxes and arrows (a static linked-list diagram).
- 3 problems, each with a small ✗:
  - Static diagrams: nothing actually runs
  - Visualisers show toy data, not a real use
  - Students learn *what* a queue is, not *why* to use one
- Make this slide deliberately flatter and greyer than the rest, so the next slide feels like waking up.

### Slide 4 — Proposed system
- Title: *"LUCID: data structures as the engine of a living world"*
- Centre: a diagram of the **three worlds as glowing circles connected by lines** (a graph): Sky — Forest — Void, plus a dashed "sealed" line from Sky to Void. Under each circle, 3 to 4 tiny tags of the DSA it uses (from the facts above).
- 3 short points at the bottom:
  - Every structure moves something you can see
  - `inspect` labels it; type a number for a live explanation
  - `demo bfs` runs the algorithm one step at a time
- A small architecture strip along the bottom: **Simulation → 8 layers → 2D frame matrix → only changed cells → terminal (30 fps)**.

### Slide 5 — Screenshots of the project
- A 2×2 grid of my screenshots, each in a rounded "terminal window" frame with a one-line caption:
  1. `[screenshot: Forgotten Sky]`: "Sky: linked list, tree, Boids"
  2. `[screenshot: Silent Forest with BFS path]`: "Forest: BFS shortest path"
  3. `[screenshot: Cosmic Void quadtree]`: "Void: quadtree + Barnes-Hut"
  4. `[screenshot: an explanation box open]`: "Inspector explaining an element live"
- If you cannot insert images, leave clearly marked placeholders of the right size.

### Slide 6 — Sample code
- Title: *"Real code from LUCID: BFS moves the creatures"*
- Show this code in a dark terminal-style code box with syntax highlighting. It is from `src/lucid/algorithms/GridBfs.java`, method `step()`, slightly trimmed:

```java
// One step of Breadth-First Search on the forest floor grid
public boolean step() {
    if (frontier.isEmpty()) {          // nothing left to explore
        finished = true;
        return false;
    }
    int cell = frontier.dequeue();     // 1. take the OLDEST cell (FIFO)
    if (cell == goal) {                // 2. reached the goal?
        found = true;                  //    first time = shortest path
        finished = true;
        return true;
    }
    for (int dir = 0; dir < 4; dir++) {          // 3. look up, down, left, right
        int next = grid.neighbour(cell, dir);
        if (next >= 0 && !visited(next)) {
            visit(next, cell, distance[cell] + 1); // 4. remember parent, enqueue
        }
    }
    return true;
}
```

- Next to the code, 4 numbered amber callouts that match the comments:
  1. **Queue = FIFO:** nearest cells come out first
  2. **First time we reach the goal = shortest path**
  3. **Explore the 4 neighbours**
  4. **Store the parent:** walking parents back gives the route
- One line at the bottom: **Time O(V + E) · Space O(V)**. On a 13 × 120 grid that is about 1,500 cells.
- Add a small second box in the corner titled *"Recursion builds the mountains"*, from `src/lucid/algorithms/MidpointDisplacement.java`:

```java
void subdivide(double[] h, int lo, int hi, double disp) {
    if (hi - lo < 2) return;                 // base case
    int mid = (lo + hi) / 2;
    h[mid] = (h[lo] + h[hi]) / 2 + random(-disp, disp);
    subdivide(h, lo, mid, disp * roughness); // left half
    subdivide(h, mid, hi, disp * roughness); // right half
}
```

  Label it "Simplified from the real method" and add one line: *"Split the line in half, bump the midpoint, repeat on each half."*

### Slide 7 — Conclusion
- Title: *"Where Algorithms Dream"*
- 4 short achievements with ✓:
  - 3 living worlds, 15 data structures, 100% core Java
  - Every structure visible, explainable and steppable live
  - 30 fps in a plain terminal, 124 automated tests
  - A teaching tool: *see why* a data structure is used
- Future scope, in small text: real mouse hover, resizable window, more worlds.
- Final line, large and centred: **"Thank you — let's go inside the dream."**, then a hint to the live demo: `presentation start`.

## Output

A .pptx in 16:9 with speaker notes on every slide. Keep text large enough to read from the back of a classroom (minimum 20 pt for body text, 16 pt for code).
