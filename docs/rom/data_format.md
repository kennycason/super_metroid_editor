# Super Metroid ROM Data Format Reference

Verified against authoritative sources:
- **Kejardon's `mdb_format.txt`** — room header, state select, room state byte layouts
- **Kejardon's `PLM_Details.txt`** — PLM header structure, door PLM specifics
- **Patrick Johnston's bank $8F disassembly** — fully annotated PLM sets, state conditions
- **Metroid Construction wiki** — room data format page

All addresses are for an **unheadered** LoROM image unless noted.

---

## LoROM Address Mapping

```
PC offset = ((bank & 0x7F) * 0x8000) + (snes_offset - 0x8000)

Examples:
  $8F:8000 → PC 0x078000
  $8F:91F8 → PC 0x0791F8
  $A1:8000 → PC 0x108000
  $84:8000 → PC 0x020000
```

---

## Room Header (11 bytes, bank $8F)

```
Offset  Size  Field
  0      1    Room index
  1      1    Room area (00=Crateria, 01=Brinstar, 02=Norfair, 03=WS, 04=Maridia, 05=Tourian, 06=Ceres, 07=debug/unused; area 07 has no normal pause map)
  2      1    X position on minimap (engine-safe range 0-63)
  3      1    Y position on minimap (engine-safe range 0-30; stored row 0 is padding)
  4      1    Width in screens (1–15, actual count)
  5      1    Height in screens (1–15, at most 50 screens total)
  6      1    Up scroller
  7      1    Down scroller
  8      1    Special graphics bitflag (00=normal, 01=unload CRE, 02=refresh CRE, 05=Ceres/Kraid)
  9-10   2    Door out pointer [bank $8F]
```

Max room area = 50 screens (width × height). Max dimension = 0x0F (16 screens).

---

## State Select (variable length, immediately after room header)

State conditions are checked in order; the first that passes is used.
The final entry is always `E5E6` (default), whose 26-byte state data follows inline.

| Code   | Name                              | Args after code | Total bytes |
|--------|-----------------------------------|-----------------|-------------|
| `E5E6` | Default                           | 26-byte state data follows | 28 |
| `E5EB` | Incoming door = [X]               | 2-byte door + 2-byte state ptr | 6 |
| `E5FF` | Main area boss dead               | 2-byte state ptr | 4 |
| `E60F` | Never (always false)              | 2-byte state ptr | 4 |
| `E612` | Event [X] is set                  | 1-byte event + 2-byte state ptr | 5 |
| `E629` | Boss [X] is dead                  | 1-byte boss + 2-byte state ptr | 5 |
| `E640` | Morph Ball collected              | 2-byte state ptr | 4 |
| `E652` | Morph ball + missiles collected   | 2-byte state ptr | 4 |
| `E669` | Power bombs collected             | 2-byte state ptr | 4 |
| `E678` | Speed Booster collected           | 2-byte state ptr | 4 |

State pointers are 16-bit offsets in bank `$8F`.

**Example** — Landing Site (`$8F:91F8`), state select after 11-byte header:
```
E612 xx PPPP   → event "Zebes timebomb set" → state $9261
E669    PPPP   → power bombs collected      → state $9247
E612 xx PPPP   → event "Zebes is awake"     → state $922D
E5E6           → default, 26-byte state data for $9213 follows
```

### SMEDIT relocatable state graph

Changing a selector's encoded size, adding/deleting a state, or reordering states can make the
original inline list too small. SMEDIT preserves the room header's address and replaces the first
four selector bytes at `room header + 11` with:

```text
Offset  Size  Field
  0      2    Pointer to SMEDIT redirect routine in bank $8F
  2      2    Pointer to relocated selector graph in bank $8F
```

The redirect routine's executable bytes are:

```text
BD 00 00    LDA $0000,X   ; X points at the graph-pointer word
AA          TAX
60          RTS           ; return to the vanilla selector loop
```

They are followed by the unreachable ASCII tag `SMEDITSG` and format byte `01`. The full signature
lets the parser recognize this extension without mistaking an arbitrary custom selector routine for
a redirect. The relocated graph supports both the vanilla selector encodings above and SMEDIT's
typed predicate encoding below. It still ends with one final `$E5E6` followed by its inline 26-byte
default record. Conditional state pointers and the graph pointer remain 16-bit bank-`$8F` addresses.

This bridge is deliberately at the stable room ID. Door definitions, load/save-station tables, and
engine code may all refer directly to the original room-header pointer; relocating the whole header
would require rewriting more than the selector graph. `RomParser.inspectRoomStates()` follows and
validates the tagged bridge transparently.

### SMEDIT typed state predicates

Vanilla has no general room-state checks for arbitrary equipment, capacity thresholds, individual
item pickups, or bosses outside the current area. SMEDIT allocates one shared, tagged 65816 routine
in bank `$8F` and points generated selector entries at it. Each entry is eight bytes:

```text
Offset  Size  Field
  0      2    Pointer to the shared SMEDIT predicate routine in bank $8F
  2      1    Predicate type
  3      1    Flags (bit 0 = invert the result)
  4      2    Value (mask, threshold, item bit index, or packed area/boss mask)
  6      2    State pointer in bank $8F
```

Predicate types are stable ABI values: `1` collected equipment mask (`$7E:09A4`), `2` collected
beam mask (`$7E:09A8`), `3` maximum missiles (`$09C8`), `4` maximum Super Missiles (`$09CC`),
`5` maximum Power Bombs (`$09D0`), `6` maximum energy (`$09C4`), `7` maximum reserve energy
(`$09D4`), `8` exact persistent item-pickup bit (`$7E:D870..D8AF`), and `9` boss bit for an explicit
area (`$7E:D828 + area`). Threshold predicates mean “current maximum is greater than or equal to
value”; inversion therefore means “below value.” Boss values pack the area in the high byte and the
boss mask in the low byte. Vanilla uses mask `$01` for an area's main boss, `$02` for its mini-boss
(including Mother Brain), and `$04` for a Torizo. SMEDIT accepts any single-bit mask through `$80`
so ASM hacks can give the otherwise-unused slots their own meanings without changing this format.

The current routine ends in unreachable ASCII `SMEDPRED` plus format byte `02`. Version `02` restores
the persistent-bit test flags after restoring the selector's X register. The parser also recognizes
version `01` for read compatibility, but all new exports use version `02`. The parser requires the
entire routine signature before interpreting an eight-byte selector, so unrelated custom ASM still
fails closed instead of being guessed.

### SMEDIT compiled/compound state predicates

Conditions which cannot use a vanilla selector or the fixed typed-predicate descriptor above are
stored as a tagged postfix expression. This includes nested `AND`, `OR`, and `NOT`, checks against
current health/ammo, equipped-vs-collected item checks, persistent door/Chozo-block bits, and the
named escape-active check. One shared bank-`$8F` interpreter evaluates every such expression.

Each selector entry is six bytes:

```text
Offset  Size  Field
  0      2    Pointer to the shared SMEDIT expression interpreter in bank $8F
  2      2    Pointer to a tagged expression in bank $8F
  4      2    State pointer in bank $8F
```

An expression begins with `SMEX`, format byte `01`, a one-byte bytecode length, and canonical postfix
bytecode ending in `FF`. Every leaf is encoded as `[opcode, value-low, value-high]`; binary `AND` and
`OR` are `F0` and `F1`, and unary `NOT` is `F2`. The interpreter is tagged `SMEXRUN` version `01`.
The writer limits an expression to 64 nodes, eight nesting levels, and 255 bytecode bytes. The parser
accepts it only when the interpreter bytes, expression tag, bounds, stack shape, and canonical
re-encoding all match. Unknown or corrupt custom code therefore remains opaque instead of being
misidentified as editable logic.

Leaf predicates use these verified runtime values:

| Predicate family | Runtime value |
|------------------|---------------|
| Collected/equipped equipment | `$09A4` / `$09A2` |
| Collected/equipped beams | `$09A8` / `$09A6` |
| Maximum missiles/Supers/Power Bombs | `$09C8` / `$09CC` / `$09D0` |
| Current missiles/Supers/Power Bombs | `$09C6` / `$09CA` / `$09CE` |
| Maximum/current energy | `$09C4` / `$09C2` |
| Maximum/current reserve energy | `$09D4` / `$09D6` |
| Item, Chozo-block, and door persistent bits | `$7E:D870`, `$7E:D830`, `$7E:D8B0` (512 bits each) |
| Events and escape | the engine event checker; escape is event `$0E` |
| Per-area boss bits | `$7E:D828 + area` |

The expression interpreter preserves the selector payload pointer on the CPU stack, uses the same
engine bit-index/event helpers as vanilla, and either jumps to `$8F:E5E6` with the selected state
pointer or advances X by its four-byte payload and returns to the selector loop. Its emitted opcodes
are exercised by an instruction-level test machine and its semantics are also tested independently
by the editor's condition simulator.

### Implementation: `RomParser.findAllStateDataOffsets()`

---

## Room State Data (26 bytes, bank $8F)

Each state condition points to one of these blocks. The default state's block
follows inline after the `E5E6` code.

```
Offset  Size  Field                        Bank    Notes
  0-2    3    Level data pointer           any     Compressed LZ2/LZ5 tile data
  3      1    Tileset index                        0-28, indexes tileset table at $8F:E6A2
  4      1    Music: collection
  5      1    Music: track
  6-7    2    FX1 pointer                  $83
  8-9    2    Enemy population pointer     $A1     List of enemy entries
 10-11   2    Enemy GFX/set pointer        $B4     Which enemy tilesets to load
 12-13   2    Layer 2 scrolling                    X-axis byte, then Y-axis byte
 14-15   2    Scroll pointer               $8F     Room scroll data (00/01/02 per screen)
 16-17   2    Special X-Ray block table pointer    $8F; 0000 for none
 18-19   2    Main ASM / FX2 pointer       $8F
 20-21   2    PLM set pointer              $8F     ← Critical for door/gate/item placement
 22-23   2    BG data pointer              $8F
 24-25   2    Setup ASM / Layer1_2         $8F     FX0/setup code
```

### Implementation: `RomParser.readStateData()`

### Initial screen scroll data

State offset `+$0E` selects a bank-`$8F` table with one byte per screen, row-major:
`$00` Red, `$01` Blue, `$02` Green. There is **no terminator**. The native loader
at `$82:EB20-$EB39` copies 50 bytes into WRAM, although only `width × height`
screen entries belong to the room; original declarations may therefore be shorter
than that copy. The camera treats bytes other than `$00/$01` as Green, which is
why SMEDIT normalizes adjacent-header bytes read by vanilla Double Chamber.
New authored tables explicitly use only `$00/$01/$02`.

Nonnegative scroll fields enter the preset generator at `$82:EB3D`. For the two
supported normal presets, `$0000` produces Green upper rows and a Blue bottom
row, while `$0001` produces all Green. `$0000` is only all Blue in a one-row room.
Do not write through either value as a ROM pointer. ASM/ROM visual edits allocate
a concrete table and repoint the selected states when required.

This is the **initial** camera grid, not the `$B703` PLM's `(screen, value)` stream
with an `$80` terminator. Door ASM, room setup and later triggers can overwrite
the initial values. See [`../asm/reference_workspace.md`](../asm/reference_workspace.md#reciprocal-initial-screen-scrolls)
for authored source/GUI ownership.

---

## Room FX headers (bank $83)

State `+$06` points to an ordered table of 16-byte headers: four little-endian
words (incoming DoorDef, liquid start Y, target Y, signed 8.8 velocity), then
eight bytes (delay, FX type, layer-blend A, layer-blend B, liquid options C,
palette-FX bitset, animated-tile bitset, palette-blend byte offset).

`Load_FX_Header` at `$89:AB82-$89:ACC2` selects the first matching incoming door,
or the full Default header whose door word is `$0000`. That Default ends lookup;
do **not** append another stop/header to describe ordinary door fallback. Without
Default, a **two-byte** `$FFFF` word ends lookup with no FX. A pointer of `$0000`
also skips loading. SMEDIT's bounded authored codec supports at most 16 headers,
checks every record fits bank `$83`, and requires door-specific records to name
DoorDefs entering the owning room.

FX type is an even **byte offset** into the 23 function pointers at
`$83:AC18-$83:AC45` (`$00-$2C`); odd values can construct an invalid handler
pointer. SMEDIT's shared `NativeFxTypes` names drive decoded headers, UI choices and
generated source comments. Native `$28` is Ceres Ridley and `$2A` is Ceres Elevator. Some old SMILE
names for other slots describe effects not implemented by this dispatch: offsets
`$0E-$1E` point to an `RTL` stub. Consult the native function table when extending
the UI rather than treating legacy labels as engine guarantees.

`Load_FX_Entry` at `$89:AB02-$89:AB81` is a **different** indexed consumer
(`index & 7`, then ×16). Mother Brain's table starts at `$83:A0A4` with Default
and has headers at `$83:A0B4/$83:A0C4` used by AI calls at `$A9:86EE/$A9:888F`.
Those rows are invisible to normal door lookup but must survive relocation.
The current reciprocal FX pilot explicitly guards this table until indexed
headers and consumers have a typed ownership model. ROM-mode FX editing retains
its existing behavior. See [FX source/GUI authoring](../asm/reference_workspace.md#reciprocal-room-fx)
and [field offsets](limits.md#fx-data-structure-16-bytes-per-entry).

---

## PLM Set Format (bank $8F)

Each PLM entry is **6 bytes**. The set is terminated by a 2-byte `0x0000`.

```
Offset  Size  Field
  0-1    2    PLM ID (pointer to PLM header in bank $84)
  2      1    X position (in 16×16 blocks from left edge of room)
  3      1    Y position (in 16×16 blocks from top edge, +2 for HUD)
  4-5    2    Parameter (meaning varies by PLM type)
```

**Terminator:** `00 00` (2 bytes)

Total set size = `(N × 6) + 2` bytes, where N = number of PLMs.

The source consumer at `$82:EB74` reads the state record's `+$14` pointer, and
`$82:EB85` advances by six bytes per entry. Adding fields to `%PLMPopEntry` does
not update this reader. A new record layout requires matching engine consumers
and editor codecs; successful assembly alone does not prove compatibility.
SMEDIT's generated PLM ASM uses explicit `dw`/`db` fields plus named table
references and preserves this original layout. See the engine-format extension
boundary in [`../asm/reference_workspace.md`](../asm/reference_workspace.md).

Coordinates are not a universal footprint declaration. For example, Landing Site's
escape list includes `$DB44` at `(8,8)`: its `$84:DB1E` setup selects an event
pre-instruction and its `$84:DB42` list sleeps without drawing. GUI broad-placement
conflict checks preserve that verified script-only row instead of treating it as
a physical station/item at those coordinates. Unknown PLMs are not assumed inert.

### PLM Parameter Meanings

| PLM Type       | Parameter meaning |
|----------------|-------------------|
| Door caps      | Door index into room's door-out table |
| Scroll PLMs    | Pointer to scroll modification command (bank $8F) |
| Gate top (C836)| Color/direction selector (see gate param table) |
| Items          | Item index for pickup tracking |
| Save station   | Load-station index; runtime masks to `0..7` |
| Grey doors     | High byte 0x90 = door bit tracking |

### Implementation: `EditorState.exportToRom()` — PLM set writing

---

## PLM Header Format (bank $84)

PLM headers live in bank `$84`. The PLM ID in a PLM set entry is the
16-bit offset of the header within bank `$84`.

**Standard PLMs** — 4-byte header (2 pointers):
```
Offset  Size  Field
  0-1    2    Setup routine pointer (bank $84)
  2-3    2    First instruction pointer (bank $84)
```

**Door PLMs** — 6-byte header (3 pointers):
```
Offset  Size  Field
  0-1    2    Setup routine pointer (bank $84)
  2-3    2    Open instruction pointer (bank $84)
  4-5    2    Close instruction pointer (bank $84)
```

> **CRITICAL:** Because door PLMs have 6-byte headers, consecutive
> door directions (Left, Right, Up, Down) are spaced **6 bytes apart**,
> not 4. Getting this wrong produces invalid PLM IDs that crash the game.

---

## Door Cap PLM IDs

All door cap PLMs have 6-byte headers. Left → Right → Up → Down are +6 each.

### Opening Door Caps (shootable, placed on door tiles)

| Color  | Left   | Right  | Up     | Down   |
|--------|--------|--------|--------|--------|
| Grey   | `C842` | `C848` | `C84E` | `C854` |
| Yellow | `C85A` | `C860` | `C866` | `C86C` |
| Green  | `C872` | `C878` | `C87E` | `C884` |
| Red    | `C88A` | `C890` | `C896` | `C89C` |
| Blue   | `C8A2` | `C8A8` | `C8AE` | `C8B4` |

### Closing Door Caps (auto-close behind Samus)

| Color  | Left   | Right  | Up     | Down   |
|--------|--------|--------|--------|--------|
| Blue   | `C8BA` | `C8BE` | `C8C2` | `C8C6` |

Blue closing caps have 4-byte headers (standard PLM format).

### Door Cap Setup Routines

| Setup  | Behavior |
|--------|----------|
| `C7B1` | Colored doors: set block to shootable, BTS 0x44 |
| `C7BB` | Blue doors: if power bomb, delete PLM; else make block solid |
| `C794` | Grey doors: complex condition checking |

### Implementation: `EditorState.seedBuiltInPatterns()` — door pattern definitions

---

## Gate PLM IDs

Gates use a single PLM ID `C836` ("Shot Gate Top PLM") for all variants.
The **parameter** selects color and direction:

| Param | Gate type |
|-------|-----------|
| `0x00` | Blue, facing left |
| `0x02` | Blue, facing right |
| `0x04` | Red, facing left |
| `0x06` | Red, facing right |
| `0x08` | Green, facing left |
| `0x0A` | Green, facing right |
| `0x0C` | Yellow/Orange, facing left |
| `0x0E` | Yellow/Orange, facing right |

Gate setup routine `C6E0` reads the parameter to select the appropriate
instruction list for open/close animations.

`$C836` is the downwards **shot block**, not the moving gate body. Vanilla room
lists pair it with the downwards closed body `$C82A` (or open body `$C826`) at the
same X/Y. `$C82A` setup at `$84:C6BE` spawns the gate projectile and writes a
five-block BTS column below the anchor. The upwards counterparts are shot block
`$C83A` and bodies `$C82E/$C832`. SMEDIT's GUI adds/removes a shot gate and its
body in one scoped transaction, preserving existing open/closed body choices.
The advanced **Gate Body (closed)** entry authors only that component.

The gate preview uses the room renderer’s head, colored shot block and
four visible bar segments. The head anchors placement. The fifth BTS block
below the anchor still needs space in the room.

### Shot, pressure and collision switches

1. Place the target first. For a reward, set the toolbar eye to **Visible**
   and place the item on the exact tile where it should appear.
   Use a clear air tile with BTS 0. The 21 standard Visible pickups and enabled
   custom Visible pickups such as Hyper Beam and Spider Ball work here.
   Only enabled Long Beam tiers appear, using their project names. Chozo
   orbs and hidden blocks use different setup scripts and cannot be rewards.
   For a gate, choose **Gate → Gate Body (closed)** in the toolbar and click its anchor.
   You can also use an existing compatible door cap.
2. Choose **This state** if the link only belongs in the current room state.
   Pick a trigger from **Switch** to open its settings. **Shot** responds to a beam or missile. **Pressure**
   activates when Samus stands on the plate. **Collision** activates when
   Samus overlaps the pass-through tile.
3. Pick **Reveal** or **Open** with the target's one-based coordinates.
   For example, placing a Visible Hyper Beam adds **Reveal Hyper Beam** in
   each room state that contains that pickup.
   For a gate or door, **Toggle open / closed** lets the next activation
   close it. Leave this off for an opening-only control.
4. **Shot** starts with a gate button. **Pressure** and **Collision** start
   with a plate and a round button, each with resting and pressed artwork.
   The plate sinks eight pixels by default. **Change** opens the template
   gallery for a paired design. Use **Remove template** to assign existing
   tiles individually. If graphics space is tight, use **Library…** to review
   storage or **Use existing tiles** to choose artwork already in the room.
5. Click **Choose location**. The switch follows the pointer and the target
   stays outlined. Click an unoccupied tile in the room to place the switch.
   Esc or right-click cancels placement without installing artwork.

Right-click a switch and use **Edit** or the pencil beside **✕** in
**Items / PLMs** to change its activation, target or tile. **Apply** makes
one undoable edit. **Cancel** restores the saved preview. The target lists
its switches. Retarget or remove them before deleting the target. Inspect
any part of the gate or door cap to outline it and all its linked switches
in white. Tile Meta opens opposite the first selection and keeps its position
as you inspect other tiles. Drag its header to move it or close it to reset.

- A linked pickup stays hidden and cannot be collected until any linked switch
  fires. Leaving before collection resets the reveal. Collection uses the
  pickup's normal saved flag. Removing the last link makes it an ordinary
  Visible pickup again. States without a link keep the original item behavior.
- Toggle switches use the actual gate or door position. Shoot again, or leave
  the tile and step on or touch it again. Holding a contact counts once.
  The switch ignores requests during motion and checks for Samus in the
  opening before starting to close. Gates retain their native animations.
- A door with **any** toggle link is controlled only by switches in that state.
  It starts closed each visit and neither reads nor writes its saved door flag.
  Removing the last toggle link restores the cap's usual behavior.
- With ordinary links, a plain locked grey cap (`$9000`) resets on
  room entry. Red, green and yellow caps retain their usual weapon reactions
  and saved door flags. Blue doors, boss locks and custom grey conditions are
  excluded.
- The four standard appearances use the room's `$DB..$D8` metatiles. In the picker, choose
  **CRE…** to browse the common tiles in the room palette, or **Use brush tile**
  to copy a single tile and its flips. Flip either axis and preview the result
  before placing or applying. Tilesets without a common table can use the brush.
  With a single tile, activation gives a brief blink, then a dark tile for
  the four presets or the original artwork for other tiles. With custom
  pressed art, **Unpressed tile** and **Pressed tile** can be changed
  independently. Click **✕** beside **Pressed tile** to restore automatic
  feedback. **Sink 8 px when pressed** changes a pressure plate's collision
  to a half-height floor (type 1, BTS 0). Choose art with a clear top half
  to match. When a lowered toggle plate closes its target, it lifts Samus
  8 px as it rises. If there isn't room overhead, the plate stays down
  until Samus steps off. A one-shot plate stays down for the visit.
- The PLM draws the switch over the room layout. Choosing an existing tile
  leaves the layout and graphics unchanged. To redraw an existing switch,
  right-click it and choose **Edit switch pixels** or **Edit pressed pixels**
  when the two tiles differ. Pixel edits affect every use
  of the shared graphics, potentially across tilesets. **Edit underlying tile
  pixels** opens the room tile revealed when the switch is removed.

#### Switch library

Open **Change → Library…** on the resting tile. Each card previews the
resting and pressed states in the current palette. Choose one of the two
floor plates, round or square contact buttons, levers or a custom design.
Both arrows indicate artwork orientation. Stand on top of either plate
to lower it by 8 pixels. The template supplies an initial trigger and
sink setting. You can adjust them and keep your chosen target and toggle.

1. Leave **Storage** on **Automatic** to reuse matching artwork or
   install a new design in area graphics when possible. Choose **Area
   graphics** or **Shared CRE** to control where it goes. The library lists
   available 16×16 tiles and 8×8 graphics pieces separately.
2. Click **Choose area tiles** or **Choose CRE tiles**. The editor proposes
   destinations for both frames. To move a frame, click its card and pick
   a highlighted square. The area grid has three pages. Clicking a frame
   jumps to its page. A lever uses one tile and flips it for the second
   frame. **Review area** or **Review CRE** shows an existing installation
   or explains a storage limit.
3. Check the target and state scope, then click **Place switch** or
   **Apply switch** in the library. This updates the room and installs
   the artwork, tile definitions and painting defaults. `Save*` marks
   pending project changes. Click **Save** to write them to disk.
4. To check the result first, choose **Preview in room** instead. The
   preview stays local to Tile Meta until you click **Place switch** or
   **Apply** there. **Remove template** restores the earlier artwork.
   **Cancel** discards the preview without editing project graphics.

To find installed frames, open **Tiles → Tilesets** and choose the tileset
listed in Tile Meta. **Added tiles** shows thumbnails for slots that were
placeholders in the base ROM. Click a thumbnail to select its 16×16 tile
in the grid, then choose **Pixels**. Area tiles appear in each tileset
where they were installed. Shared CRE tiles appear in every tileset that
uses those slots.

Room undo removes the switch edit and keeps the art. The tile pixel
editor changes every use, including repeated or mirrored pieces within
a design.

To manage designs independently, right-click the Tiles grid and choose
**Switch library…**. Use **Clone** on a bundled design or **+ New** for
a blank canvas. **Edit pixels** opens the sprite editor with palette
indices. For paired designs, draw the resting tile on the left and the
pressed tile on the right. **Apply** updates the draft. **Save template**
writes a local copy under `~/.smedit/switch-templates/`. Editing or deleting
the local copy leaves installed art alone.

Each 16×16 tile combines four 8×8 pieces. An XXXX tile is a placeholder
definition. It still needs space for pixels. A plate uses four distinct
pieces across both frames, a button or lever uses two.

- **Area graphics** uses blank, unreferenced pieces in the standard
  tileset's 64-slot range `$240–$27F`. Other rooms using that tileset can
  use the new art. For a switch spanning multiple room states, the library
  shows all affected tilesets and counts space available in all of them.
  Each gets a separate copy at the same tile numbers. Palettes and
  subsequent pixel edits are local to each tileset.
- **Shared CRE** uses four verified spare pieces shared across standard
  tilesets. Beam Ammo reserves them for stations. When a single existing
  project tile owns all four pieces, **Review CRE** may offer **Pack #…**.
  This uses flip flags for exact mirrors and borrows the transparent air
  piece. The pixel editor locks shared air in packed tiles. SMEDIT checks
  the old tile pixel by pixel and stages the change until placement.
  Automatic never packs existing tiles.

SMEDIT checks room layouts, known background graphics, switches, painting
defaults, graphics references, and fixed CRE compression limits. When
two entries exceed a limit, **Try resting tile only** previews one frame
with automatic feedback and no sinking. The original design keeps both
frames. Custom ASM may contain references the editor cannot discover.
See [CRE pasting](../project/metatile_composer_test_notes.md#pasting-into-cre).

#### Switch source and encoding

Managed object source uses `%SmeditShotSwitch($60DB, $17, $04, $0703)` for
a blue button at zero-based (23, 4) opening a gate at (3, 7). The same macro
supports all three activations. The high nibble selects the behavior.
Optional fifth and sixth arguments select `once`, `toggle`, `sink` or
`toggleSink` and either `auto` or a pressed metatile including flips.
For example, `%SmeditShotSwitch($30DB, $17, $04, $0703, toggleSink, $04D6)`
makes a sinking plate with a horizontally flipped pressed tile.

| Activation | Open gate | Open door | Reveal pickup |
|---|---|---|---|
| Shot | `6` | `7` | `5` |
| Pressure | `3` | `3` | `4` |
| Collision | `1` | `1` | `2` |

Bits 0–11 encode metatile and flips. The
parameter packs target Y in the high byte and X in the low byte. These IDs
are project values only. The planner emits allocated bank `$84` PLM headers
and ordinary six-byte bank `$8F` rows. Shot uses the type C / BTS `$44`
reaction. Pressure and collision use Samus's current hitbox and the switch's
own PLM storage. The compiler resolves gates and caps from the target anchor.
A linked pickup has a dormant header in that state's population and resumes
its original setup in the same slot on activation. For custom rewards, export
checks the installed bank `$84` header for the Visible setup (`$EE64`), graphics
load, collection check and contact loop. The patch keeps its own graphics and
grant routine. One of the 40 PLM slots must
remain available for reactions.
The build rechecks links after state-local edits and camera triggers.

---

## Other Common PLM IDs

| PLM ID | Type | Notes |
|--------|------|-------|
| `B703` | Scroll PLM | Normal scroll trigger; param = ptr to scroll command |
| `B63B` | Rightwards extension | Copies scroll trigger rightward |
| `B647` | Upwards extension | Copies scroll trigger upward |
| `B76F` | Save station | Param = save station index |
| `B6DF` | Energy refill station | |
| `B6EB` | Missile refill station | Param = station index |
| `B6D3` | Map station | |
| `B70B` | Elevator platform | |

---

## Load-Station / AreaSave Entry (bank `$80`)

`LoadStationListPointers` at `$80:C4B5` selects one list per area. Each entry is
14 bytes: room pointer, incoming door pointer, Door BTS, camera X, camera Y,
Samus Y relative to screen top, and Samus X relative to screen center. The save
PLM masks its index with `AND #$0007`; indices `8+` are not spare save slots.
The lists also contain elevators, Ceres sequences, debug destinations, and the
gunship landing sequence. See [`load_stations.md`](load_stations.md) for exact
addresses, counts, and ownership rules.

---

## Item PLM Graphics System (bank $84)

Item PLMs display room-layer pickup images using CRE tile table entries and VRAM tile
data. These are BG/metatile drawings, not OAM sprites.
There are two distinct categories with different rendering mechanisms:

### Expansion Items (ETank, Missile, Super Missile, Power Bomb)

Use **hardcoded CRE metatiles** that are always present in VRAM. No dynamic loading.

| Item           | Frame 0 metatile | Frame 1 metatile | DF0C value |
|----------------|-----------------|-----------------|------------|
| Energy Tank    | 0x4A            | 0x4B            | 0x08       |
| Missile        | 0x4C            | 0x4D            | 0x0A       |
| Super Missile  | 0x4E            | 0x4F            | 0x0C       |
| Power Bomb     | 0x50            | 0x51            | 0x0E       |

Their setup routines ($EE4D-$EE5C) store fixed DF0C values and use direct draw data
pointers in their instruction streams. **No slot limit.**

### Upgrade Items (Bombs through Reserve Tank — 17 types)

Use instruction `$8764` to DMA custom 8×8 tile graphics from bank `$89` into
the last 2 rows of CRE VRAM, and write tile table entries for metatiles 0x8E-0x95.

Each payload is exactly `$100` uncompressed bytes: eight standard-interleaved 4bpp
tiles. Tiles 0-3 form frame 0 in TL/TR/BL/BR order; tiles 4-7 form frame 1. For each
tile, `$8764` writes `startingTile + quadrant | (paletteByte << 10)` into the runtime
tile table.

**Slot allocation** — `$84:8764` uses counter `$7E:1C2D`:
```
$8764: LDA $1C2D       ; current slot (0, 2, 4, or 6)
       STA $7EDF0C,X   ; assign to this PLM
       ...
       INC A
       INC A           ; next slot
       AND #$0006      ; wrap: 0→2→4→6→0→2→4→6...
       STA $1C2D       ; store back
```

| Slot | $1C2D | Frame 0 metatile | Frame 1 metatile | VRAM dest  |
|------|-------|-----------------|-----------------|------------|
| 0    | 0     | 0x8E            | 0x8F            | $3E00      |
| 1    | 2     | 0x90            | 0x91            | $3E80      |
| 2    | 4     | 0x92            | 0x93            | $3F00      |
| 3    | 6     | 0x94            | 0x95            | $3F80      |

The `AND #$0006` hard-codes a **4-slot limit**. The 5th upgrade item PLM wraps
to slot 0 and overwrites the 1st item's graphics. The draw pointer tables at
`$84:E05F` (frame 0) and `$84:E077` (frame 1) each contain exactly 4 entries.

Items still **function correctly** when collected (PLM ID and param are unaffected) —
only the visual pickup image is wrong.

### Graphics source (bank $89)

Each upgrade item's `$8764` argument points to its 8×8 tile data in bank `$89`:

| Item           | Bank $89 ptr | Palette bytes                    |
|----------------|-------------|----------------------------------|
| Bombs          | $8000       | 00 00 00 00 00 00 00 00          |
| Gravity Suit   | $8100       | 00 00 00 00 00 00 00 00          |
| Spring Ball    | $8200       | 00 00 00 00 00 00 00 00          |
| Varia Suit     | $8300       | 00 00 00 00 00 00 00 00          |
| Hi-Jump Boots  | $8400       | 00 00 00 00 00 00 00 00          |
| Screw Attack   | $8500       | 00 00 00 00 00 00 00 00          |
| Space Jump     | $8600       | 00 00 00 00 00 00 00 00          |
| Morph Ball     | $8700       | 00 00 00 00 00 00 00 00          |
| Grapple Beam   | $8800       | 00 00 00 00 00 00 00 00          |
| X-Ray Scope    | $8900       | 01 01 00 00 03 03 00 00          |
| Speed Booster  | $8A00       | 00 00 00 00 00 00 00 00          |
| Charge Beam    | $8B00       | 00 00 00 00 00 00 00 00          |
| Ice Beam       | $8C00       | 00 03 00 00 00 03 00 00          |
| Wave Beam      | $8D00       | 00 02 00 00 00 02 00 00          |
| Plasma Beam    | $8E00       | 00 01 00 00 00 01 00 00          |
| Spazer         | $8F00       | 00 00 00 00 00 00 00 00          |
| Reserve Tank   | $9000       | 00 00 00 00 00 00 00 00          |

There are five unique palette-byte profiles: the all-zero default and the distinct
X-Ray, Ice, Wave, and Plasma profiles shown above. Each asset is referenced by three
instruction lists: visible, Chozo orb, and shot block.

### Source-backed verification (2026-10-04)

`./gradlew parityItemPlmGraphics` generates ignored
`parity/reports/item-plm-graphics.json` and fails on any source/ROM/catalog drift.
It verifies all 17 payloads (4,352 bytes, 136 tiles, 34 frames), all 51 PLM IDs and
load records, all palette bytes, the four VRAM/TileTable/starting-tile table entries,
the eight frame draw pointers, and the interpreter dispatch call. JVM parity tests
also compare the 51 IDs with SMEDIT's `RomParser.ITEM_DEFS` and decode every payload
through the production 4bpp decoder.

### CRE VRAM reservation (MapRandomizer context)

MapRandomizer's `load_plms_early.asm` explicitly skips the last 2 CRE rows during
door transitions to avoid clobbering item PLM graphics:
- Ordinary rooms: load `$1C` rows (28 of 32), reserving 4 8×8-tile rows for items
- Kraid's Room: loads all `$20` rows (no items allowed)
- `validate_bts.py` flags metatiles 0x8E-0x95 as overwritable by item PLMs

---

## Door-Out Table (bank $8F)

Pointed to by room header bytes 9-10. Contains a list of 2-byte pointers
to Door Data Blocks (DDBs) in bank `$83`.

```
Entry 0: PPPP   → DDB for door index 0
Entry 1: PPPP   → DDB for door index 1
...
```

Door cap PLM params and door-tile BTS values reference indices into this table.

### Door Data Block (DoorDef, 12 bytes, bank $83)

```
Offset  Size  Field
  0-1    2    Destination room ID (SNES pointer in bank $8F)
  2      1    Bitflag (elevator bit, region switching; 0x40 = cross-area)
  3      1    Direction (0=Right, 1=Left, 2=Down, 3=Up; +4 for closing door cap)
  4      1    x_pos_plm — X block position of door cap PLM (used by SpawnDoorClosingPLM)
  5      1    y_pos_plm — Y block position of door cap PLM
  6      1    Spawn screen X coordinate
  7      1    Spawn screen Y coordinate
  8-9    2    Samus distance from door (0x8000 = use default)
  10-11  2    Door ASM pointer (bank $8F, scroll update code)
```

**Note**: Bytes 4-5 are the position where `SpawnDoorClosingPLM` ($82:E8EB) places
the blue closing cap if no colored cap PLM exists in the room's PLM set at that position.
See `~/code/sm/src/sm_82.c` DoorDef structure and `SpawnDoorClosingPLM()`.
In our editor these are stored as a single 16-bit `doorCapCode` field (little-endian: x=low, y=high).

---

## Level Data (Compressed, any bank)

Pointed to by state data bytes 0-2 (3-byte SNES address). Compressed with
LZ2/LZ5 format.

### Decompressed Layout

For a room of width W screens and height H screens, with `totalBlocks = W × H × 256`:

```
Offset              Size              Content
0-1                 2 bytes           Layer 1 size in bytes (= totalBlocks × 2)
2                   layer1Size bytes  Layer 1 metatile words (16-bit, little-endian)
2 + layer1Size      totalBlocks bytes BTS data (1 byte per block)
2 + layer1Size      totalBlocks × 2   Layer 2 metatile words (optional; presence
  + totalBlocks     bytes             is determined by the decompressed payload size)
```

**Important**: The order is `[L1][BTS][L2]`, NOT `[L1][L2][BTS]`.
The room state's two BG-scrolling bytes are Layer 2 horizontal/vertical movement
factors; nonzero values do **not** mean embedded Layer 2 is absent. For example,
Dachora Room (`$9CB3`) has embedded Layer 2 while using nonzero parallax motion.

A nonzero `bgDataPtr` separately points to a bank-`$8F` library-background command
program. That program initializes BG2 VRAM from compressed assets and direct
ROM/WRAM transfers; it may coexist with the room's custom Layer 2 payload, which the
engine loads into its runtime background buffer for scrolling updates.

### 16-bit Tile Word Format

```
Bits 15-12: Block type
  0=Air, 1=Slope, 3=Treadmill/Speed, 5=H-copy, 8=Solid, 9=Door,
  A=Spike, B=Crumble, C=Shot, D=V-copy, E=Grapple, F=Bomb

Bits 11:    V-flip
Bits 10:    H-flip
Bits 9-0:   Metatile index (0-1023)
```

### BTS (Block Type Special)

One byte per tile. Meaning depends on block type:

| Block Type | BTS meaning |
|------------|-------------|
| 0x9 (Door) | Door index into room's door-out table |
| 0x1 (Slope) | Slope angle/shape index |
| 0xB (Crumble) | 0x00-0x03=reform (sizes), 0x04-0x07=permanent, 0x0E/0x0F=speed booster |
| 0xC (Shot) | 0x00-0x03=any weapon (sizes), 0x04-0x07=hidden, 0x08/0x09=PB, 0x0A/0x0B=super |
| 0xF (Bomb) | 0x00-0x03=reform (sizes), 0x04-0x07=permanent |

**Shot block BTS detail** (verified against PLM table at `$94:9EA6`):
- 0x00-0x03: Any weapon breakable (beam, missile, bomb, super, PB) — reform, sizes 1×1 to 2×2
- 0x04-0x07: Hidden (invisible until X-Ray/revealed) — same breakability, sizes 1×1 to 2×2
- 0x08: Power bomb only, reform
- 0x09: Power bomb only, permanent
- 0x0A: Super missile only, reform
- 0x0B: Super missile only, permanent
- 0x0C-0x0F: Map to PLM `$B62F` (no-op) — **non-functional in vanilla SM**

### Implementation: `LZ5Codec`, `RomParser.decompressLZ2WithSize()`, `LZ5Compressor.compress()`

`LZ5Codec` is the single strict decoder used by parsing and export verification. It
returns both decoded bytes and exact source consumption (including the terminator),
rejects malformed streams, and enforces the engine's destination-bank capacity. The
source-backed corpus and recompression proof are documented in
[`internals.md`](internals.md#lz5-compression-compatibility-verified-2026-10-03).

---

## Enemy Population Set (bank $A1)

Pointed to by state data bytes 8-9 (16-bit offset in bank `$A1`).

Each enemy entry is **16 bytes**:
```
Offset  Size  Field
  0-1    2    Enemy ID
  2-3    2    X position (pixels)
  4-5    2    Y position (pixels)
  6-7    2    Init parameter
  8-9    2    Properties (word 1)
 10-11   2    Properties (word 2)
 12-13   2    Extra parameter 1
 14-15   2    Extra parameter 2
```

**Terminator:** `FFFF` (2 bytes, at the enemy ID position)

After the terminator: 1 byte for "required kill count" (usually 0x00).

---

## Station PLM Placement Rules

Station PLMs (Energy Refill `$B6DF`, Missile Refill `$B6EB`, etc.) have specific
requirements derived from the game engine (verified via `snesrev/sm` decompilation):

### Runtime behavior (`PlmSetup_PlmB6DF_EnergyStation` at `$84:B21D`)

When a station PLM spawns, its setup function modifies three blocks:
- **Center** (PLM position): block type set to `0x8` (solid)
- **Left** (x-1, same y): block type `0xB`, BTS `0x4A` (left-access trigger)
- **Right** (x+1, same y): block type `0xB`, BTS `0x49` (right-access trigger)

The PLM's draw instruction renders the station tiles (the animated sprite).

### Activation conditions (`PlmSetup_B6E3_EnergyStationRightAccess`)

When Samus collides with a BTS trigger block, an access PLM spawns and checks:
1. Samus is **facing the station** (ran-into-wall pose)
2. Samus is **NOT at full health** (`samus_health != samus_max_health`)
3. **Pixel-exact Y alignment**: `samus_y_pos == trigger_block_y * 16 + 11`

If Samus is at full health, the station silently acts as a solid wall. No error.

### Y alignment requirement

The Y check means the **floor must be exactly 2 blocks below the PLM center**.
Standing Samus has a Y radius of ~20 pixels. The math works out to:

```
samus_y_pos = floor_top_pixel - 1 - y_radius
            = (plm_y + 2) * 16 - 1 - 20
            = plm_y * 16 + 11  ✓
```

### Pattern layout (3×3)

```
Row 0 (plm_y-1): decorative top tiles     (blockType 0x0, air)
Row 1 (plm_y):   station center + sides   (blockType 0x8, solid — overridden by PLM)
Row 2 (plm_y+1): bottom-center tile       (blockType 0x8, solid)
                  floor at plm_y+2         (must be solid — existing room data)
```

Bottom-left and bottom-right pattern cells are `null` (skip painting, preserve room data).

### Missile station (`$B6EB`)

Same rules apply. Setup writes BTS `0x4B`/`0x4C` instead. Activation checks
`samus_missiles != samus_max_missiles` instead of health.

---

## Export Process Summary

Desktop and headless ROM builds now stage this order through `RomWritePlan`:

1. **Apply IPS patches** — custom code/data written to ROM first
2. **Scan free space** — banks `$8F` (PLM sets), `$A1` (enemies), `$C0-$CE` (level data)
3. **For each edited room:**
   - Recompress level data (LZ5), write in-place or relocate to free space
   - Build new PLM set, write to free space in bank `$8F`, update all state pointers at offset +20
   - Build new enemy set, write to free space in bank `$A1`, update all state pointers at offset +8
   - Update door-out table entries as needed
4. **Apply GFX patches** — tileset modifications

Patches are applied **before** free space scanning so fixed code/data is visible
to allocators (for example, `skip_intro` writes ASM to bank `$A1`). Ordering alone
is not the safety mechanism: every mutation is assigned an owner and replayed
through bounds, expected-byte, overlap, and declared-resource validation. Full
allocation ranges are claimed even when payload bytes remain `$FF`. Export is
transactional and no output file is written if validation fails. See
[`write_safety.md`](write_safety.md).

---

## Sources

- Kejardon's docs: https://patrickjohnston.org/ASM/ROM%20data/Super%20Metroid/Kejardon's%20docs/
- Patrick Johnston's bank logs: https://patrickjohnston.org/bank/8F
- Metroid Construction wiki: https://wiki.metroidconstruction.com/doku.php?id=sm:technical_information:room_data_format
- SMILE RF documentation: https://metroidconstruction.com/SMMM/
