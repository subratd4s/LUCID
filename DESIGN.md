# Design

The artistic vision of LUCID and the rules that keep every screen consistent with it.

## Vision

LUCID should feel like a generative art installation that happens to run in a console. A viewer should be surprised that it is a terminal at all. The environment is the attraction; the interface stays out of the way.

Mood: ethereal dark fantasy, calm, slow, deep. Nothing flashes. Nothing is random noise. Every visible element exists because an algorithm produced it, and every algorithm has a visible consequence.

Avoid: green-on-black "hacker" styling, borders around the scene, dashboards, decorative statistics, character noise, generic ASCII art.

## The cell as a pixel

Each terminal cell is one pixel of a low-resolution canvas. A cell has a glyph, a foreground colour and a background colour. LUCID uses all three:

- **Background colour** carries most of the picture: sky gradient, moon, rock, water. On a true-colour terminal a solid shape is a run of spaces with a background colour, which leaves no seams between rows.
- **Shade blocks** `░ ▒ ▓ █` mean coverage (25, 50, 75, 100 percent). On a true-colour terminal the renderer converts them to a blended background colour, so edges such as the rim of the moon are anti-aliased. On other terminals they stay as glyphs.
- **Eighth blocks** `▁ ▂ ▃ ▄ ▅ ▆ ▇` give eight vertical steps inside one cell. Mountain ridges and temple pediments use them, so silhouettes are smooth rather than stair-stepped.
- **Typographic glyphs** are used sparingly for small bright things: stars, birds, sparks, ripples.

A terminal cell is about twice as tall as it is wide. Anything that must look round or move isotropically (the moon, the birds) is computed with that 2:1 ratio. The constant is `Flock.ASPECT`.

## Character palette

| Use | Glyphs | ASCII fallback |
|---|---|---|
| Stars | `.` `·` `+` `*` `✦` | `.` `.` `+` `*` `*` |
| Coverage | `░ ▒ ▓ █` | `: + % #` |
| Silhouette edges | `▁▂▃▄▅▆▇` `▀` | `_` or `#`, `"` |
| Columns, chains | `║` `┆` | `\|` |
| Lanterns, lamps | `◇` `•` | `o` `*` |
| Birds | `v` `-` `^` | same |
| Ripples, glints | `─` `━` | `-` |
| Meteor trails | `╱` `╲` | `/` `\` |
| Inspector frames | `╭ ╮ ╰ ╯ │ ─ ┼` | `+ \| -` |
| Inspector arrows | `▼ ▲ → ↘ ↓ ↙ ← ↖ ↑ ↗` | `v ^ > \ v / < \ ^ /` |

Rules: only single-width characters from the Basic Multilingual Plane; every glyph must have an entry in `Glyphs.toAscii`; no emoji.

## Colour system

All colours are named constants. The sky and the interface use `src/lucid/rendering/Palette.java`; the forest uses `world/forest/ForestPalette.java`; the void uses `world/cosmos/VoidPalette.java`. Do not write colour literals in painters; add a named constant.

### The Forgotten Sky

| Group | Role | Colours |
|---|---|---|
| Sky | Zenith to horizon gradient | `#02030A` → `#070B22` → `#121A45` → `#2A2C66` |
| Nebula, cloud | Faint violet in the sky, soft cloud wash | `#1E1548`, `#3A4178` |
| Moon | Face, shaded seas, halo | `#ECEBFA`, `#B4B6DA`, `#5661AA` |
| Stars | Silver, blue, lavender, warm | `#DDE1F5`, `#AFC6FF`, `#CDBBFF`, `#FFE6C0` |
| Mountains | Far, mid, near, haze | `#161C48`, `#0D1230`, `#070A1C`, `#2C3372` |
| Rock | Dark, mid, moonlit, surface lip | `#14132A`, `#26243F`, `#4A4870`, `#8D8BB5` |
| Stone | Lit, shaded, dark | `#C4C2E0`, `#7673A0`, `#45426B` |
| Warm light | Lanterns, fireflies | `#FFCF8A` |
| Water | Deep, ripple, glint | `#030716`, `#6E7FC8`, `#D5DCFF` |
| Portal | Violet, cyan, core | `#9D6BFF`, `#6FE3FF`, `#EDE4FF` |
| Interface | Text, dim, accent, link, highlight, panel | `#E9EAFB`, `#8588B4`, `#F0C987`, `#A48CF0`, `#6FE3FF`, `#0B0A1C` |

Proportions: the frame is overwhelmingly deep blue and black. Silver and lavender are the lights. Violet and cyan appear only at the portal and in the inspector. Warm amber is the rarest colour: lanterns, fireflies and inspector labels.

### Atmospheric depth

Depth is shown by tone, not by size:

- Distant mountains sit close to the sky colour and dissolve into haze at their base.
- Nearer ranges are darker and crisper; the nearest is almost black.
- Fog lies between the mountains and the islands, so the islands always read as closer.
- Slopes facing the moon catch a faint rim of light.

Note on the brief: the original brief asked for "progressively darker colours for distant layers". LUCID does the opposite, on purpose. With a dark night sky, a far range that is darker than the near one reads as the nearest object and flattens the scene. If the literal behaviour is wanted, swap `MOUNTAIN_FAR` and `MOUNTAIN_NEAR` in `Palette.java` and the haze values in `ForgottenSky`.

### The Silent Forest

| Group | Role | Colours |
|---|---|---|
| Night | Top to low backdrop, cold glow, fog | `#010504` → `#041110` → `#08201F`, `#1D5556`, `#4F8F8C` |
| Trees | Far, mid, hero and near trunks | `#0D2E2E`, `#06130F`, `#091A15`, `#020706` |
| Leaves | Dark to bright | `#0A2A1C`, `#12402A`, `#1E6144`, `#3C9A72` |
| Ground | Far, near, moss | `#0C2A27`, `#040D0B`, `#10382A` |
| Water | Deep, shallow, flowing, glint, pond glow | `#03141C`, `#0A2F3A`, `#13515E`, `#7FD9E2`, `#16707A` |
| Bioluminescence | Mushrooms, bright caps, glow | `#2BB5AE`, `#9AFFF2`, `#2CC7BC` |
| Fireflies | Amber, cyan | `#FFC46B`, `#8AF7E8` |
| Gates | Moon gate, hollow gate | `#B7B4F2`, `#8A5CF0` |

Proportions: almost black and deep green. Cyan is the light. Amber is rare: fireflies only. Depth comes from layers of silhouettes with fog between them: far trees are pale and blue-green, near trees are almost black.

### The Cosmic Void

| Group | Role | Colours |
|---|---|---|
| Space | Background, nebula | `#000000`, `#1A1650`, `#3A1F78`, `#5A1C5E` |
| Stars | Silver, blue, lavender, warm | `#C9CEE8`, `#9FB4F0`, `#B7A6EE`, `#E8D2B0` |
| Disc | Hot inner to cool outer | `#F6F3FF`, `#FFD9A6`, `#A070FF`, `#6A5AE6`, `#4640A8` |
| Ring and halo | Bright edge of the hole | `#FFF1DC`, `#D9CCFF`, `#6A45D8` |
| Wanderers | Silver, lavender, amber | `#E6E8FA`, `#CDB9FF`, `#FFCB8E` |

Proportions: mostly true black. The disc is the only large bright thing and the black disc of the hole is the darkest thing, so the eye goes there first.

### Three dreams, one language

Each dream has one dominant dark hue (blue, green, black), one cool light (silver, cyan, violet-white) and amber as the rarest accent. The interface colours never change, so the inspector looks the same everywhere.

## Composition rules

The world generator places the large shapes first and by rule (`ForgottenSky` constructor, step 1 and step 4):

- The horizon sits at 70 percent of the viewport height.
- The moon is in the upper sky, about a fifth to a quarter in from one side, chosen by the seed.
- The temple island, the hero of the picture, sits on the opposite side, roughly at the golden section.
- The portal island sits below the moon, so the moon side has a second point of interest.
- Smaller ruin islands fill the remaining upper corners.
- Islands never overlap each other and never cover the moon. An optional island that cannot be placed is dropped.
- Stars avoid the moon and thin out toward the horizon.

Different seeds change the side of the moon, its phase, every silhouette, the ruin details and the motion. They never change these rules, which is why every seed looks composed.

## Interface

- **Immersive Mode** shows no interface inside the picture. Below the picture are two rows: a prompt (`›`) and one dim status line.
- **Inspector Mode** draws over the scene in amber and violet with dark opaque label backgrounds for legibility. See [INSPECTOR.md](INSPECTOR.md).
- Panels are thin rounded boxes, one at a time, never wider than 46 cells. A laboratory adds its state, operation count and last step at the bottom of the same panel.
- Travel between dreams is a transition, never a cut: dissolve into the portal, darkness with the next dream's name, growth from the arrival portal.
- Status text is one short lower-case line. No exclamation marks.

## Opening sequence

Black screen, stars emerging one by one, the wordmark `L   U   C   I   D` surfacing letter by letter from violet to silver, a hairline drawn outward, the tagline, then a fade to black and a slow fade into the dream. About eight seconds; Enter skips it; `--skip-intro` removes it.
