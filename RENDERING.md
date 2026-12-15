# Rendering

How a world state becomes characters on the screen, and what the terminal limits.

## Pipeline

```
world state
   │  the dream's painter            reads state, writes layers
   ▼
8 layers (Layer)                     glyph[][], fg[][], bg[][], tint
   │  Compositor.compose             painter's algorithm, per cell
   ▼
back buffer (FrameBuffer)            one opaque glyph + fg + bg per cell
   │  TerminalRenderer.render        compare with front buffer
   ▼
ANSI text for changed cells only     in one StringBuilder
   │  Terminal.write                 UTF-8 encode, one write, one flush
   ▼
terminal
```

## Layers

`Compositor` owns eight `Layer` objects, flattened from back to front.

| # | Constant | Contents in The Forgotten Sky |
|---|---|---|
| 8 | `UI` | Inspector labels, highlights, panels, help. Empty in Immersive Mode. |
| 7 | `PARTICLES` | Fireflies, stardust, dust, portal sparks. |
| 6 | `FOREGROUND` | The lake. |
| 5 | `ENTITIES` | Birds. |
| 4 | `ARCHITECTURE` | Floating islands, ruins, the portal and its halo. |
| 3 | `FOG` | Fog band and fog particles, as tints. |
| 2 | `MOUNTAINS` | Three ranges, far to near. |
| 1 | `SKY` | Gradient, moon, stars, clouds, meteors and their trails. |

A layer cell has three independent parts:

- `glyph`: `0` means "no character here; lower layers show through". A space is an explicit blank.
- `bg`: `Layer.NONE` means "no background here".
- `tintAlpha` and `tintColor`: a translucent wash that blends whatever is beneath it toward a colour. Fog, cloud and the portal halo are tints.

Composition for one cell: start black; for each layer in order, take its background if it has one, take its glyph and foreground if it has one, then apply its tint. A glyph without a background keeps the background from below, which is how a mountain edge block sits on the sky.

All layer writes are bounds-checked (`Layer.put`, `setBg`, `tint`, `text`), so painters draw shapes that hang off the screen without their own clipping.

### Why the lake needs two passes

The lake reflects the finished picture above it. So the world flattens layers 1 to 5, lets `WaterSurface.sample` read colours out of that result into the reflection matrix, paints the lake into layer 6, then flattens layers 6 and 7 on top of the same buffer. `Compositor.compose(target, from, to)` supports this: starting at layer 0 begins from black, starting higher continues on what the target holds.

## Differential rendering

`TerminalRenderer` keeps a front buffer: what it believes is on the screen. For each cell of the new frame it:

1. Resolves the cell to what the terminal can show (see below).
2. Skips it if it equals the front buffer.
3. Otherwise emits a cursor jump `ESC[row;colH` unless the cursor is already there, a background colour code if it differs from the last one sent, a foreground code if the glyph is not a space and it differs, then the character.

Consecutive changed cells therefore cost one cursor jump in total, and a run of one colour costs one colour code.

Resolution rules:

- True colour: the shade blocks `░▒▓█` become a space whose background is the foreground and background blended by coverage. This anti-aliases edges and avoids seams between rows of full blocks.
- `--ascii`: every glyph goes through `Glyphs.toAscii`.
- 256 colour: colours are mapped to the xterm palette (`Color.to256`) before comparison, so tiny true-colour changes that map to the same palette entry cost nothing.
- No colour: colours are dropped; tints are turned into light shade glyphs by the compositor (`tintAsGlyphs`).
- A space has no visible foreground, so its foreground is ignored.

A frame never contains a newline or a full-screen clear. Both would scroll or flash the display.

## Terminal layout and the prompt

```
rows 1 .. R-2   the picture (TerminalRenderer)
row  R-1        prompt:  › typed text
row  R          status line
```

- On entry: alternate screen (`ESC[?1049h`), clear once, scroll region set to the bottom two rows (`ESC[R-1;Rr`).
- Each frame is wrapped as: begin synchronized update (`ESC[?2026h`), save cursor (`ESC7`), hide cursor, picture changes, status line if it changed, restore cursor (`ESC8`), show cursor, end synchronized update.
- The terminal itself echoes typed characters at the cursor, which rests on the prompt row. Because each frame saves and restores the cursor inside one write, drawing does not disturb what is being typed.
- After a line is entered, the prompt row is cleared and redrawn and the cursor returns to it.
- The scroll region means that even an over-long input line can only scroll the bottom two rows, never the picture.
- On exit, `Terminal.leave()` resets attributes, resets the scroll region, shows the cursor and returns to the main screen. It is idempotent and also runs from a shutdown hook.

## Aspect ratio

Cells are treated as 1 wide by 2 tall (`Flock.ASPECT = 2.0`).

- The moon's coverage and halo divide x distances by the ratio, so the disc is round.
- Birds are simulated in square world units and their y is divided by the ratio when choosing a row, so flocks are not squashed and a perception radius is a circle.
- Island rock profiles and the portal halo use the same correction.

The ratio is a compile-time constant. Fonts with a different cell shape will show a slightly oval moon.

## Performance

Measured on the development machine (Windows 11, JDK 21), seed 829104, one run each.

Headless, 120x28 picture, 900 steps, balanced quality (`java -jar lucid.jar --world <w> --headless --frames 900 --size 120x30`):

| Dream | Simulate (ms/step) | Paint and compose (ms/frame) | Diff and encode (ms/frame) | ANSI characters per frame |
|---|---|---|---|---|
| Forgotten Sky | 0.063 | 0.673 | 0.116 | 15 707 |
| Silent Forest | 0.162 | 0.635 | 0.086 | 9 046 |
| Cosmic Void | 0.584 | 0.495 | 0.155 | 27 066 |

Quality presets, same size, 600 steps:

| Dream | Low: simulate | High: simulate | What changes |
|---|---|---|---|
| Forgotten Sky | 0.078 | 0.086 | particle targets |
| Silent Forest | 0.139 | 0.252 | fireflies (88 / 175 / 299 live) |
| Cosmic Void | 0.313 | 1.251 | bodies (226 / 426 / 806) |

Real terminal (the Claude desktop app's terminal panel, 120x30), from the exit summary:

| Run | Result |
|---|---|
| Sky, then travel to the forest, 9 s | 30.0 fps, 434.5 KB/s |
| Forest with `inspect all`, 8 s | 30.0 fps, 232.2 KB/s |
| Void, 8 s | 30.0 fps, 798.0 KB/s |
| Void at high quality with `show quadtree`, 8 s | 30.0 fps, 243.7 KB/s |

Every frame costs under 2 ms of a 33 ms budget in Java. The limit is the terminal consuming output. The void sends the most because the disc changes in nearly every cell; that is the first thing to reduce if a slow terminal struggles. The `stats` command shows live figures.

Allocation: layers, buffers, the output builder and the UTF-8 byte buffer are allocated once. Particles, list nodes and quadtree nodes are pooled. The inspector allocates small strings per frame while it is visible.

## Limitations

- **Terminal size is read once at start.** Resizing the window while LUCID runs is not handled; restart it or use `--size`.
- **Size detection uses the operating system's tools** (`mode con` on Windows, `stty size` elsewhere) because core Java has no API for it. If detection fails the size is 120x30.
- **UTF-8 on Windows.** The console must be in code page 65001 for block characters. `run.bat` does this and restores the old code page. Launching the jar directly asks the console for UTF-8 as a best effort; if characters look wrong, use `run.bat` or `--ascii`.
- **Legacy Windows console.** Windows Terminal is the tested host. The old console host may not enable ANSI processing for a Java process; if raw escape codes appear, use Windows Terminal.
- **Synchronized updates** are ignored by terminals that do not support them; a slow terminal may then show partial frames.
- **256-colour mode** shows visible bands in the sky gradient. **No-colour mode** is a functional fallback, not a showcase: solid shapes become `#` fills.
- **Ambiguous-width characters** (`·`, `◇`, `•`, `✦`, box drawing) are assumed to be one cell wide. A terminal configured for wide East Asian ambiguous characters will misalign; use `--ascii` there.
- **Sub-cell motion.** Islands bob by whole rows. The movement is slow and rare, but it is a one-row step.
