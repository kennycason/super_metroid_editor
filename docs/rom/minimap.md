# Minimap (Pause Screen Map) System

## Overview

The pause screen map stores a 64×32 grid of 8×8 tiles per area in bank `$B5`.
It is physically two 32×32 SNES BG pages. The first stored row of each page is
the engine's fake/padding row: room map coordinate `(0,0)` begins on stored row 1.
Consequently, room rectangles have 64×31 usable coordinates (`x=0..63`,
`y=0..30`), while SMEDIT preserves all 64×32 stored cells so the ROM can round-trip
without losing the padding row.

## Tile Word Format (16-bit LE)
| Bits   | Meaning                              |
|--------|--------------------------------------|
| 0-9    | Tile index (0-1023, typically 0-255) |
| 10-12  | SNES palette index (0-7)             |
| 13     | BG priority                          |
| 14     | Horizontal flip                      |
| 15     | Vertical flip                        |

## ROM Addresses

### Pointer Tables

- `AreaMapPointers` at `$82:964A` contains seven 24-bit tilemap pointers.
- `MapData.pointers` at `$82:9717` contains eight bank-`$82` reveal-mask
  pointers. Areas 0-6 are unique; debug area 7 intentionally aliases Tourian.

Production parsing follows these runtime tables. The vanilla targets are:

### Tilemap Data (SNES → PC)
| Area         | SNES     | PC       |
|-------------|----------|----------|
| Crateria    | $B5:9000 | $1A9000  |
| Brinstar    | $B5:8000 | $1A8000  |
| Norfair     | $B5:A000 | $1AA000  |
| Wrecked Ship| $B5:B000 | $1AB000  |
| Maridia     | $B5:C000 | $1AC000  |
| Tourian     | $B5:D000 | $1AD000  |
| Ceres       | $B5:E000 | $1AE000  |

Note: Crateria and Brinstar indices are swapped vs area numbering.

### Tile Graphics

- **Source asset**: `Tiles_PauseScreen_BG1_BG2`
- **SNES / PC start**: `$B6:8000` / `$1B0000`
- **Format**: standard SNES 4bpp, 32 bytes per 8×8 tile
- **Map portion**: first `$2000` bytes = 256 tiles
- **Whole shared asset**: `$4000` bytes; the remaining half is other pause-screen art
- **Layout**: 16×16 grid of tiles. Tile index → `column = idx % 16`, `row = idx / 16`

## Grid Storage
Each area stores two 32×32 pages:
- Left half: base address, 2048 bytes (32×32 × 2 bytes)
- Right half: base + $0800

SMEDIT's logical row-major array uses `tiles[y * 64 + x]`. Conversion to the ROM
is exact:

```text
page      = x / 32
localX    = x % 32
storageY  = (y + 1) % 32
wordIndex = page * 1024 + storageY * 32 + localX
```

Logical row 31 represents the preserved padding row. A room must never extend into
it: the exploration routine adds one to room Y without wrapping, so a room screen
at Y=31 would write into the next page or beyond the 256-byte explored-map buffer.

## Find a room

Open **Areas** with **Ctrl+7** or **Cmd+7** on macOS. The **Room** menu
searches the current area by name or hexadecimal ID, such as `91F8` or
`0x91F8`. Use the arrows to browse, **Enter** to select or **Esc** to cancel.
Searching preserves a pending move. Choosing a room cancels that preview.

## Export a map image

Use **Areas → Export PNG** after finishing any pending stroke or room move.
The dialog defaults to **All Areas** with full-resolution **Room artwork**.
Choose an individual area for its entire grid, or **Area sheet** for a labeled
sheet of the seven separate areas. Click **Export PNG** to choose the destination.

- **Room artwork** draws terrain and backgrounds at the rooms' map positions.
  It uses the active room's selected state and the usual preview state elsewhere.
  Where rooms overlap, smaller rectangles draw last. The slider offers 12.5%,
  25%, 50%, and 100% at any canvas zoom. Full resolution is 16 × 16 pixels per
  tile and 256 × 256 pixels per screen. A full single-area grid is 16,384 × 8,192 pixels.
- **Pause map** uses the Areas tab's pixel art, palette and flips at 32 pixels
  per map cell. The PNG contains only the map art and the labels you enable.

Turn on **Exit labels** to include destination names
on pause maps, artwork and sheets. Teal arrows mark doors and gold arrows
mark elevators. Follow the lines back to their exit triggers. Nearby exits
facing the same way can share a label. This option starts off and only
affects the PNG. Annotated filenames end in `_exits.png` by default.

Labels use the current directed connections and the source room's doorway
tiles, including pending edits. One-way exits need no matching return door.
If a source is unavailable, a trigger cannot be located, or no nearby space
can fit the text, the editor skips the affected labels and flags incomplete
coverage in the status bar. These images show placement and connections.
They do not verify that an exit is reachable in the game.

If a PNG export fails, the dialog shows the error and **Log** records the
destination and details. Adjust the options or destination and retry.

## Arrange all areas

Choose **Areas → All Areas** to place the seven area maps on a shared grid.
The default layout uses vanilla connections as a starting point and places
Ceres alongside the main map. Different connections can imply different
offsets between the same areas.

- Click an area in the sidebar to show its outline. Click it again to clear
  the selection.
- Drag occupied screens to move an area. Use WASD or the arrow keys to move
  the selected area by one screen, or hold Shift to move it by five. The
  preview follows the cursor and snaps to the screen grid on release.
- Scroll or middle-drag to pan. Hold Shift while scrolling to pan sideways.
  Use Ctrl+scroll or Cmd+scroll to zoom around the cursor. **Fit** keeps the
  map centered while the window resizes. When
  zoomed in, resizing retains your zoom and keeps the same region in view.
- **Show room artwork** loads native pixels automatically as you zoom in.
  Zoom up to 4× native size to inspect individual pixels. The view renders
  visible and nearby artwork in 512 × 512 pixel tiles, with a cache of up
  to 128 MiB. The overview stays visible while tiles load.
- Turn on connections to see aligned exits in green, other links in yellow
  and elevators in blue. When several strips share a door slot, a return link
  with a unique doorway at each end identifies the strip to use for the
  connector. Red highlights mark screens occupied by several areas.
  Double-click an area to open its minimap.
- Use **Lock area** to hold the selection in place while arranging its
  neighbors. **Copy Layout** copies the area coordinates and tile edits, and completed
  moves appear in the editor log. Save the project to keep the arrangement.
  **Reset layout** restores the default and can be undone.
- **All Areas** in **Export PNG** uses those positions for a pause map or
  room artwork. Choose whether to include area names, exit labels, connections,
  a transparent background, or cropped margins. PNG export writes the image in strips.

Positions are project metadata for the editor and image exports. The game
uses the individual area grids.

### Move or hide tiles in All Areas

Select an area and turn on **Edit tiles**. Click one tile or drag a box around a
section. Drag the selection and release to snap it to the screen grid, or use
the arrow keys to move it one screen at a time. Hold Shift with the arrow keys
to move five screens. Scroll or middle-drag to pan while editing.

Use **Hide tiles** or Delete to remove selected screens from the composition.
**Show hidden** marks hidden tiles so you can select them and choose
**Restore tiles**. **Reset area tiles** restores the active area's tile
positions and visibility. Undo and redo cover both area moves and tile edits.

The pause-map view, room artwork and combined PNG use the same tile placements.
Connection markers follow their tiles and disappear when an endpoint is hidden.
Save the project to keep these edits. The individual minimap and the ROM build
continue to use the source grid.

## Rename an area

Select an area and open **Properties** to edit the pause-map label. The native
field accepts up to 12 uppercase letters and spaces. This is the same field
in **Text → Area Names**, including its source ownership in ASM projects.

## Saved exploration

The HUD and pause map use a 256-byte explored bitset per area. Map stations have
separate reveal masks. The original `SaveMap` and `LoadMap` routines persist only
the bytes listed in bank `$81`, covering 327 groups of eight horizontal screens
across areas 0–5. Ceres and Debug do not have normal exploration saves.

During desktop and headless ROM builds, `MapExplorationSave` checks the final
coordinates of new, moved and resized rooms. If their groups are already covered,
the native routines stay unchanged. Otherwise, two checked bank-local jumps at
`$81:8348` and `$81:839C` run extra load and save code after the original loops.
The allocator places the code in bank `$81` and a long-addressed list of missing
group offsets in a single available bank.

The extension uses `$7E:DA64–DE1A` in the existing checksummed save mirror. Each
slot keeps its original size and native map offsets. A six-byte header holds the
four bytes `SMX 01` and a little-endian payload length. Up to 315 records follow.
Each stores a two-byte offset from `$7E:CD52` and one byte of exploration bits.
Coordinates travel with each record, so changing the ROM's group order cannot
move a prior visit to a different map location. Older saves without the tag load
normally. Players must revisit any previously forgotten cells.

A conflicting save routine, insufficient space or a conflicting memory claim blocks
the build. Custom ASM using the spare save mirror or its SRAM equivalents must
reserve those resources explicitly. Rebuild from the project's original base ROM.

## Tile Index Reference
**Verified from the source-owned standard 4bpp pixels at `$B6:8000`.** Pixel
indices are interpreted through the pause-screen palette selected by the tile word.

### Basic Tiles
| Index | Walls | Uses | Pixel pattern |
|-------|-------|------|---------------|
| 0x1F  | —     | bg   | Background checker (palette-dependent) |
| 0x1B  | none  | 62   | Solid fill (open room, no walls) |

### Single Wall
| Index | Walls | Uses | Notes |
|-------|-------|------|-------|
| 0x26  | T     | —    | Top only |
| 0x27  | R     | 67   | Right only |
| 0x5F  | B     | 2    | Bottom only (rare) |

### Two Walls
| Index | Walls | Uses | Notes |
|-------|-------|------|-------|
| 0x22  | T+B   | 197  | Horizontal corridor |
| 0x23  | L+R   | 110  | Vertical shaft |
| 0x25  | T+L   | 185  | Corner |
| 0x10  | L+R   | 5    | Shaft variant (wider bottom) |
| 0x5E  | T+B   | 4    | Corridor variant (center dot) |
| 0x8E  | T+L   | 21   | Corner variant (center dot) |

### Three Walls
| Index | Walls  | Uses | Notes |
|-------|--------|------|-------|
| 0x21  | T+B+L  | 202  | Open right |
| 0x24  | T+L+R  | 104  | Open bottom |
| 0x4F  | T+L+R  | 7    | Shaft cap style |
| 0x6E  | T+L+R  | 8    | Center dot variant |
| 0x8F  | T+B+L  | 24   | Center dot variant |

### Four Walls
| Index | Walls   | Uses | Notes |
|-------|---------|------|-------|
| 0x20  | T+B+L+R | 22   | Fully enclosed |
| 0x4D  | T+B+L+R | 19   | Zigzag inner pattern |
| 0x6F  | T+B+L+R | 43   | Center dot pattern |

### Diagonal Transitions (no walls)
| Index | Pattern | Uses | Notes |
|-------|---------|------|-------|
| 0x28  | BL fill | 4    | Diagonal: fill bottom-left |
| 0x29  | TL fill | 4    | Diagonal: fill top-left |
| 0x2A  | BR fill | 4    | Diagonal: fill bottom-right |
| 0x2B  | TR fill | 4    | Diagonal: fill top-right |
| 0x6D  | checker | 5    | Background checker pattern |

### Elevator & Special
| Index | Walls | Uses | Notes |
|-------|-------|------|-------|
| 0xCE  | none  | 30   | Elevator glyph (alternating lines) |
| 0x11  | none  | 11   | Shaft cap arrow (down-pointing) |

### Item Tiles (room + gold center dot)
| Index | Walls | Uses | Notes |
|-------|-------|------|-------|
| 0x76  | T     | 3    | Item with top wall |
| 0x77  | L     | 4    | Item with left wall |
| 0x78-0x7E | varies | 0 | Not used in vanilla |
| 0x80  | T+B+L+R | 0 | Not used in vanilla |

### Station Tiles (room + colored dot)
| Index | Color  | Uses | Notes |
|-------|--------|------|-------|
| 0x44  | Green  | 0    | Save station (runtime) |
| 0x46  | Cyan   | 0    | Map station (runtime) |
| 0x48  | Orange | 0    | Energy station (runtime) |
| 0x4A  | Red    | 0    | Missile station (runtime) |

### Door Arrow Tiles
| Index | Direction | Uses | Notes |
|-------|-----------|------|-------|
| 0x02  | ↓         | 0    | Generated at runtime |
| 0x03  | ↑         | 0    | Generated at runtime |
| 0x04  | →         | 0    | Generated at runtime |
| 0x05  | ←         | 0    | Generated at runtime |

## Flip Bit Usage
The vanilla game uses H-flip and V-flip to create additional orientations:
- `0x25` (T+L corner) + hflip → T+R corner
- `0x25` (T+L corner) + vflip → B+L corner
- `0x21` (T+B+L) + hflip → T+B+R
- `0x22` (T+B corridor) + vflip → same (symmetric)

**Rendering rule**: H-flip swaps left↔right walls, V-flip swaps top↔bottom walls.

## Map Data / Map Station Reveal Masks

Each area has 256 bytes of bitpacked reveal flags at bank $82:
| Area         | SNES     | PC      |
|-------------|----------|---------|
| Crateria    | $82:9727 | $11727  |
| Brinstar    | $82:9827 | $11827  |
| Norfair     | $82:9927 | $11927  |
| Wrecked Ship| $82:9A27 | $11A27  |
| Maridia     | $82:9B27 | $11B27  |
| Tourian     | $82:9C27 | $11C27  |
| Ceres       | $82:9D27 | $11D27  |

The mask has the same two-page, 32-row layout as the tilemap: `$80` bytes per
page, four bytes per row, and the most-significant bit is the leftmost tile. For a
logical coordinate:

```text
page       = x / 32
localX     = x % 32
storageY   = (y + 1) % 32
byteOffset = page * $80 + storageY * 4 + localX / 8
mask       = $80 >> (localX & 7)
```

When the area's map-station flag is set, the pause-map loader combines this static
mask with the player's explored-map bits. The map-station PLM `$B6D3` activates the
flag; it does not carry a private reveal rectangle. Vanilla has exactly five such
placements: one each in Crateria, Brinstar, Norfair, Wrecked Ship, and Maridia.
Tourian and Ceres have mask data but no vanilla map-station placement.

## Source-Verified Runtime Consumers

- `$80:858C` `LoadMirrorOfCurrentAreasMapExplored`
- `$80:85C6` `MirrorCurrentAreasMapExplored`
- `$82:943D` `LoadPauseMenuMapTilemap`
- `$82:9517` `DrawRoomSelectMap`
- `$84:8C8F` `Instruction_PLM_Activate_MapStation`
- `$84:B18B` `Setup_MapStation`
- `$90:A8A6` `MarkMapTilesExplored`

`parityMinimap` inventories these consumers, all seven area tilemaps, all seven
unique reveal masks plus the debug alias, the five PLM placements, the graphics,
and the coordinate transforms. Tagged production tests compare every tile/mask
cell and perform exact no-op write round trips.

## Source Files
- `shared/.../rom/MinimapData.kt` — Data model, tile word encoding, ROM addresses
- `shared/.../rom/RomParser.kt` — Pointer-driven tilemap/mask parsing and writing
- `desktopApp/.../ui/MinimapEditor.kt` — Canvas rendering, tile palette, wall drawing
- `desktopApp/.../ui/MinimapEditorState.kt` — Paint/sample/fill tools, undo/redo
- `parity/minimap_manifest.py` — Independent source/ROM oracle
