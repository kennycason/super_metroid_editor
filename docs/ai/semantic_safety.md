# SMEDIT AI Semantic Safety

SMEDIT AI operates through the same provider-neutral semantic API intended for the desktop UI, CLI, MCP, and future web clients. Models may propose work, inspect structured state, and stage mutations. SMEDIT—not the model—owns validation, exact planning, approval, atomic application, and undo/redo.

For user setup, provider data disclosure, supported workflows, and current Beta
limits, see the [AI Assistant guide](README.md).

## Desktop Auto mode

The checkbox in the desktop composer grants permission for new plans in
the active conversation and project. History cannot enable it. A staged
tool result still describes an unapplied proposal. After a successful turn
the desktop checks that Auto is still enabled and passes the pending ID to
the same controller approval used by the manual card. All snapshot checks,
resource guards, rollback and undo records remain in force. Other clients
and the tool registry have no new write permissions.

Only a successful approval or an explicit tool-budget signal starts another
turn. Assistant prose never authorizes a continuation. Cancel, timeout,
provider failure or a blocked approval leaves any pending plan for review.
See [Auto](README.md#auto) for billing, limits and controls.

## Explaining a room build

Call `explain_tile_build` with a stable state ID and zero-based block coordinates to compare the working, saved and last built values. The [inspector guide](../project/explain_build.md) describes freshness, sharing and address conventions. Report an older build or unavailable tile explicitly. A compressed stream address identifies the layout as a whole.

For `doors`, `plms`, `enemies` or `fx`, call `explain_room_build` with `room_id`, `resource` and an optional `state_id` and zero-based `index`. A missing index selects the first row. Compare counts and fields before attributing a difference to a specific object. An insertion can shift every later row. Symbolic references can become numeric pointers during a build. A record address refers to that row in the last output. An unavailable table provides no evidence about its contents.

Inspection does not authorize a write or replace the required preflight for any mutation.

## State-sensitive room music

A room-level music edit is exported to every native runtime state. That is safe only when those states are semantically interchangeable for music.

Boss, event, escape, and progression rooms often use different music pairs in different states. For example, Bomb Torizo room `$9804` uses three source pairs (`$00:$00`, `$00:$03`, and `$24:$03`). Flattening them to Lower Norfair (`$18:$05`) removes encounter-specific behavior and can conflict with scripted song-set/play-index transitions.

The `set_room_music` contract therefore:

- inspects source music for every runtime state;
- detects existing project-owned state music edits;
- protects state-sensitive rooms by default;
- lists protected rooms in the approval plan;
- requires `overwrite_special_state_music=true` for an explicit destructive opt-in;
- preserves optimistic snapshots so stale approval, undo, and redo fail closed.

Tourian has a second, independent safety rule. Metroid, Baby Metroid, Mother
Brain, and escape sound effects borrow instruments from the native Tourian song.
Many Tourian room states use `$00:$00` to inherit the song loaded by an earlier
room, so protecting only the room containing the enemy is insufficient. A bulk
write to a preceding corridor can carry an incompatible song into the encounter.
The resulting SPC failure can leave all three sound queues non-empty; door state
`$000B` then waits forever in `$82:E29E` for those queues to drain.

SMEDIT therefore protects every Tourian room by default, even when all of its
source states have the same music bytes. `overwrite_special_state_music` does not
bypass this rule. Replacing Tourian music requires the separate, explicit
`overwrite_audio_sensitive_music=true` opt-in, and the approval plan warns that
doing so can glitch audio or deadlock a door transition.

Documentation and model instructions explain this invariant, but correctness does not depend on the model remembering it. The mutation boundary enforces it deterministically.

## Exact room-state scalar fields

`set_room_state_fields` changes one stable state ID in one room. It can stage
partial updates to tileset, music data, music track, and Layer 2 scrolling;
unmentioned fields and sibling states remain unchanged. The approval card shows
the effective before/after value for every changed field, and project-model or
ASM-source application uses optimistic snapshots so a newer edit blocks the
approval, undo, or redo.

An exact state target does not flatten intentional boss/event music differences,
but Tourian's song-dependent audio constraint still applies. Any Tourian music
change requires `overwrite_audio_sensitive_music=true` and carries the same
runtime warning as the bulk music tool.

## Room runtime inspector

The UI and `inspect_room_runtime` both describe a specific room and state. For
questions about current data, inspect the live project first. The assistant's
tool definitions use a local recursive JSON Schema reference for conditions.
The mutation planner independently checks the depth and node limits and exact
expected values before approval.

`inspect_room_runtime` is the preferred first read for a room-wide request or
diagnosis. In one bounded response it joins the ordered selector graph, typed
conditions, state scalar fields and FX, shared resource identities, effective
PLMs, enemy populations and GFX transfers, initial scroll grids, doors, source
ownership, and room-specific validator findings. State data is joined by stable
state ID rather than list position; any component whose membership disagrees
with the runtime graph is reported as an error instead of being silently
misassociated.

The inspection also reports actionable local problems, including unreadable
components, executable ASM predicates, undecodable B703 command streams, and
the existing project validator's findings for that room. Problems carry a
severity, stable code, optional state ID, and suggested follow-up tool. Normal
resource sharing is exposed as topology, not mislabeled as a problem.

This tool intentionally omits full room tile payloads and its state-local
indices remain snapshots. Before an index-based mutation, agents must still
call the dedicated latest inspection tool such as `list_room_objects`,
`list_room_enemies`, or `list_room_doors` and copy its complete compare-and-set
handle.

## Project-owned room creation

`create_room` stages one project-owned room. Pass both `map_x` and `map_y` to
choose a position or omit both to suggest an empty footprint in the requested
area. The approval shows the placement. The room starts with blue scroll cells,
default None FX, automatic pause-map tiles and no objects, enemies or doors.
Use [regions](#room-tile-regions) to draw the first pass in that same approval.

For example, inspect Parlor with `get_room` and `inspect_room_tiles` first. On
the clean fixture `92FD` / `state-1` has tileset 0 and a reusable library
background. This `create_room` request stages a 5×5-screen Brinstar room with
that graphics set, background and motion, a floor and two platforms.

```json
{
  "name": "Brinstar ascent", "area": 1, "width": 5, "height": 5, "tileset": 0,
  "library_background": {"room_id": "92FD", "state_id": "state-1"},
  "regions": [
    {"op": "fill", "layers": "l1", "x": 0, "y": 79, "width": 80, "height": 1, "block_word": 32781, "bts": 0},
    {"op": "fill", "layers": "l1", "x": 8, "y": 74, "width": 12, "height": 1, "block_word": 32781, "bts": 0},
    {"op": "fill", "layers": "l1", "x": 24, "y": 69, "width": 8, "height": 1, "block_word": 32781, "bts": 0}
  ]
}
```

The floor word in this example is a solid block. Inspect the actual tileset
before choosing a pattern. This is an editable sketch. Playability, door
connections and final art still require review. Using `library_background`
at creation omits embedded L2. Omit it for a blank embedded plane.

`clone_room` requires the complete latest state order and exact typed condition
from `get_room_state_graph`, then snapshots one explicit effective state. It
does not copy the full state graph. Layout, scalar fields, default FX, objects,
typed scroll-trigger streams, enemies/GFX, initial scrolls, background and
X-ray/setup/main ASM pointers are included. Save stations, door-selected FX,
incoming doors, and reciprocal links are excluded. Optional outgoing doors are
materialized as independent DoorDefs.

Planning occurs in an isolated editor/project snapshot and cannot change live
selection, project data, minimap data, ROM bytes, or ASM source. Approval,
undo, and redo compare complete project snapshots, SHA-256 ROM revisions, and
all saved/unsaved ASM source buffers. A successful transition rebuilds the live
workspace and retains the durable project-room identity across allocation
changes. Any materialization failure restores the prior project graph.

## Room-state lifecycle

`add_room_state` and `duplicate_room_state` clone one exact template state's
effective content under a new non-default typed condition. The clone includes
state scalar fields, layout, FX, PLMs, enemies and GFX, initial scrolls,
background/X-ray links, local deltas, and typed scroll-trigger streams. Its
resource identities initially retain the template's sharing topology; later
visual edits use the editor's normal state-local copy-on-write behavior.

`delete_room_state` removes one exact conditional state. Resources still used
by surviving states remain live, while declarations unique to the removed state
are cleaned by the same lifecycle transaction as the visual editor. ASM-owned
save-station declarations are released only when the deleted state held their
final reference. The mandatory default state is never deletable.

All three tools require the complete ordered state-id list and the relevant
complete typed condition copied from `get_room_state_graph`. A changed order or
condition rejects the request before staging. Executable ASM predicates keep
their membership ASM-authored. Project-model changes freeze complete before and
after room snapshots; source-owned changes validate and atomically replace all
participating bank `$8F`, `$83`, `$A1`, and `$B4` declarations. Approval,
rejection, AI undo/redo, and ordinary ASM history remain guarded against newer
room, source, macro, or external-reference changes.

## Room-state FX

FX is state-scoped and one FX table can contain ordered incoming-door variants
before its default record. `get_room` and `list_room_fx` therefore expose every
runtime state and every effective FX record; an agent must not infer a room's
other states from the currently previewed state.

`set_room_fx` initially edits default records only and preserves door-specific
records. Its approval planner deep-copies the affected room models, materializes
state identities only in those staged copies, and freezes exact before/after
snapshots. Approval, undo, and redo compare the whole affected room snapshots so
an unrelated newer room edit cannot be overwritten accidentally.

The mutation boundary protects these cases by default:

- conditional boss, event, progression, and incoming-door states unless the
  request explicitly sets `include_conditional_states=true`;
- ASM-managed FX and unreadable state graphs;
- Mother Brain's runtime-indexed `$83:A0A4` FX table;
- both tide modes selected together;
- a real tide combined with `$FFFF/$FFFF` liquid heights, which can wrap liquid
  through the room.

The canonical `fxBitC` meanings are `flow_left=0x01`,
`bg_animate=0x02`, `bg_liquid=0x04`, `large_tide=0x40`, and
`small_tide=0x80`. Tides are independent from the BG2 shimmer. For an invisible
lava heat wave, use Lava with `$FFFF/$FFFF`, `bg_animate`, and no tide. See
[`rom/lava_acid_fx_rendering.md`](../rom/lava_acid_fx_rendering.md).

## Music tracks and instrument banks

`list_music_tracks`, `get_music_track`, and `get_music_instruments` expose the
project's effective arrangement, notes/commands, and bank-local playback
configuration. Note indices are channel-local ephemeral handles. Update and
delete requests repeat the exact inspected index, tick, and note value, and a
new inspection is required after every index-changing mutation.

For whole voices, set both `note_limit` and `command_limit` to zero in
`get_music_track`. The summary includes counts by instrument, pitch and
volume ranges, and the piano roll's one-based `voice` beside the zero-based
`channel`. These statistics describe each entire voice. The `revision`
covers the full effective arrangement even when a read selects a window.
Copy it to `expected_track_revision` in `edit_music_track`.

Use `voice_edits` for one operation per voice, up to all eight in one plan.
The planner rejects a stale revision, duplicate voices, range filters and
mixed individual note edits. Separate `note_operations` requests retain
their limit of 128 operations.

- `adjust_volume` adds a signed `delta` to the starting volume, later
  levels and fade targets, clamping each to 0–255. `mute` sets them to zero.
  Both keep the notes. Undo restores the original automation.
- `transpose` shifts notes by `semitones`, rejecting out-of-range pitches.
- `replace_instrument` changes every matching note from `from_instrument`
  to a playable `to_instrument` in the same bank.
- `clear_notes` removes every note in the voice and keeps the commands.
  Use it only for an explicit request to remove notes.

SMEDIT validates the resulting arrangement on a copy before it offers
one approval card with per-voice results and a single undo entry.

Track cloning can retain or deliberately isolate an instrument bank. Rename,
arrangement replacement, and note/command edits preserve validated native
limits. Cross-bank arrangement replacement is rejected because instrument and
sample numbers have bank-local meaning.

For a remix, inspect consumers and shared sounds before editing the requested
track. Create a separate version only when the user wants one. Prefer
`same_bank` when sharing the palette is appropriate. Check the full upload
cost of `independent_bank` before choosing it.

`inspect_music_bank` separates free SPC RAM from the extra ROM reservations
for sound, the current bank and its full upload. A failed estimate returns
`romCheckProblem`. Music proposals that affect playback report the proposed
ROM cost and, when measurable, the previous total and difference in
`sound_rom`. The approval card shows these costs too. Patched-ROM projects
run a detached trial build before staging, including in Auto. Allocation
conflicts block staging. An existing unrelated build error limits the check
to sound. ASM source projects need a compiled build to verify placement.
Approval and redo check that the reviewed project and ROM still match.

`edit_music_track` accepts `master_volume` (0–255) for the track-wide level at
tick 0. `get_music_track` reports the starting level and whether fades or later
master-volume events can change it during playback. Those events stay on the
track when its starting level is edited.

Instrument source, envelope, tuning, and display-name edits compare every
relevant current field. The approval plan reports every track sharing the bank
and requires an explicit shared-bank acknowledgement when applicable. Planning
validates an isolated project copy; approval and AI undo/redo use frozen music
catalog snapshots and rebuild the editor's derived music state.

`inspect_music_bank` reports the bank revision, track sharing, destination
note counts, free sample directory entries, verified empty instruments,
project sample users and contiguous SPC space. `list_sound_presets` reads
bounded metadata from the local sound library. Include a track to check
reuse and fit. These checks estimate capacity. Staging validates the resolved
bank, transitions and music export on a copy of the ROM.

`apply_sound_preset` requires the inspected preset ID and revision.
`create_music_sample` generates a recording with the sample workbench's
encoder. Both tools take an instrument number and `expected_bank_revision`.
For a shared bank they also require `acknowledge_shared_bank=true`. Explicit
`compact=true` allows resampling an oversized library preset. The original
stays in the library. By default both tools retain all project samples.
Use `replace_sample` with a project recording's source number to check fit
or stage a replacement that releases that recording. Only the sole instrument
using it can perform this replacement.

`preview_music_change` compares native renders for a pending plan. Omit the
instrument for the first 15 seconds of the track. Supply a changed instrument
and optional note value for single-note checks. The tool reports peak levels
and whether samples differ. Listening is local to the approval card. Preview
and approval check the ROM, music snapshot and any selected preset again.
Undo and redo use the approved project data even if the library changes.

## Palette edits

`list_palettes` exposes stable tileset and sprite-palette IDs, while
`get_palette` returns the complete current color table in native SNES BGR555 and
provider-friendly `#RRGGBB` form. `set_palette_colors` accepts partial indexed
changes only. Compute an index as `row * colors_per_row + column` using that
palette's returned width. Every unmentioned color is
preserved. RGB inputs are quantized to the SNES five-bit channels before the
approval plan is frozen.

The provider-facing mutation schema has one canonical shape: `palette_edits`
contains one or more palette entries, and each unique palette ID should appear
once with changes from every relevant row combined into that entry. The desktop
boundary defensively coalesces repeated entries for the same palette when their
indices are disjoint (or request the same quantized color). It rejects only a
true conflict where one index is assigned two different SNES colors. This keeps
model formatting mistakes from blocking safe plans without making ambiguous
writes possible.

Some tilesets share one source palette asset. The read API and approval plan
list every affected tileset, and optimistic source-byte checks prevent approval,
undo, or redo from replacing a newer edit. In ASM-source mode, an unsaved draft
for the palette declaration blocks AI planning so the data asset and live source
buffer cannot silently diverge.

Boss palettes are often split by rendering role and runtime phase. Kraid has
separate initial sprite/background palettes plus BG and OAM health-stage tables.
Changing one region never implies changing the others. The default assembled
Kraid preview uses full-health row 8 (indices 128–143) from both health-stage
tables; editing only the base `sprite:boss_kraid` palette will not recolor that
view. `set_palette_colors.palette_edits` can freeze the related base, BG, and OAM
diffs into one atomic approval.

Use the [boss palette handoffs](../graphics/sprites.md#boss-palette-handoffs) to
choose the tables for each encounter. Draygon has an 8×4 health table and needs
its spawn BG row aligned with the runtime BG row. Spore Spawn packs projectile,
body/stalk health, and death rows into one region. Phantoon uses full-health
runtime row 7 (indices 112–127) for BG2 fade-in, combat, and the default assembled
preview. The second header row is unused.

Ridley's header, entrance fades, and damage stages have separate palette IDs.
Header edits generate matching entrance ramps where no explicit fade overrides
exist. Inspect both fade tables for existing authored values. Stage a matching
three-row health palette for a whole-fight recolor, using 14 colors per row.
The approval describes the requested changes and related runtime sources.
After approval, SMEDIT refreshes preview caches. Report the project and preview
results separately from observations of an exported ROM or gameplay.

## Item placement

`list_room_items` reports zero-based 16x16 room-block coordinates for every
effective state. `place_item` requires a PLM ID returned by `list_item_types`
and an explicit scope: `all_states` targets every current runtime state, while
`single_state` requires one stable state ID from the room-item response.

Item collection parameters are global collection-bit identities, not cosmetic
metadata. SMEDIT allocates an unused safe value by default, rejects duplicate
explicit values, validates coordinates against room bounds, and rejects an
existing item at the requested position. Project-owned rooms receive frozen
room-model snapshots. ASM-managed rooms receive an exact full-source replacement
with a stale-source guard. Both routes remain approval-backed and participate in
AI undo/redo.

`edit_room_item` updates, moves, or removes an existing item only after
`list_room_items`. The request must repeat the complete inspected PLM ID,
coordinate, and collection parameter. A single-state edit requires the returned
stable state ID; an all-state edit succeeds only when the exact item is present
in every target state. This compare-and-set identity prevents a stale request
from moving or removing a different item. For removal, supply the inspected
identity through the `expected_*` fields and omit the replacement fields.

## Room enemies and paired graphics

`list_room_enemies` returns every effective state independently. Each actor has
a state-local index and all eight native 16-bit population words: species, X,
Y, initialization, properties, and three enemy-specific trailing parameters.
It also returns the kill quota and the paired GFX/VRAM table. Indices are
ephemeral: inspect again after every actor mutation.

`edit_room_enemy` requires the latest index plus all eight expected words for
an exact compare-and-set update or removal. It does not change species; replace
a species with a separately inspected removal and addition. `add_room_enemy`
and `edit_room_enemy` target one explicit state, validate the 32-actor native
limit, and validate population and GFX together. A newly introduced species
receives a safe transfer only when one can be proven without exceeding the
four-entry GFX limit or colliding with native palette/VRAM constraints.

Project-model changes use frozen approval snapshots and ASM-owned populations
use checked full-source replacements. Unmanaged JSON enemy overrides are
rejected in ASM-source build mode so two ownership systems cannot compete. Both
routes remain approval-backed and participate in AI undo/redo.

## Initial room-entry scroll grids

`list_room_scrolls` exposes the initial per-screen camera grid for every room
state. These cells are separate from scroll-trigger PLMs and their command
streams: changing one does not rewrite the other. Values retain the native
meaning: `0` is Red (camera blocked), `1` is Blue (normal), and `2` is Green
(open with the lower vertical clamp offset).

`set_room_scrolls` requires the stable state ID, zero-based screen coordinate,
and exact value from the latest inspection. The expected value is checked again
before staging, duplicate state/coordinate targets are rejected, and up to 256
cell changes across multiple states form one atomic approval. A state-local edit
does not silently modify sibling states; when states share a native table, the
project resource model or managed ASM codec safely represents the divergence.

Project-model changes use frozen room snapshots. ASM-owned grids use a checked
full-source replacement, so approval, undo, and redo fail closed if the source
has changed. In ASM-source build mode, a native grid must first be adopted into
managed project ASM; unmanaged JSON scroll overrides are rejected with
`source_adoption_required`.

## Room-state selector graphs

`get_room_state_graph` is the authority for state identity and selector
priority. It returns states in execution order, with the mandatory default
fallthrough last, and exposes each editable selector as a tool-facing typed
condition tree. Derived engine fields are deliberately omitted, so the tree
can be copied unchanged into `set_room_state_condition` as the complete
`expected_condition` compare-and-set value.

`set_room_state_condition` replaces one complete non-default tree. It rejects
stale expected trees, malformed or oversized expressions, attempts to replace
the default fallthrough, and conditions owned by executable handwritten ASM.
`reorder_room_states` likewise requires both the complete current ordered ID
list and a complete replacement permutation. It rejects missing or duplicate
identities, stale order, a default state anywhere but last, and graphs that
contain executable predicates. Selector order is semantically significant:
the first true condition wins.

The graph also reports resource identities for level data, FX, enemies,
enemy graphics, initial scrolling, placed objects, backgrounds, and special
X-ray data, plus every resource shared by multiple states. Reordering never
changes those ownership links. Project-model and managed-ASM mutations are
both staged without publication, require explicit approval, use checked
replacement at application time, and participate in AI undo/redo.

## State-local room objects and scroll-trigger streams

`list_room_objects` exposes every effective PLM/object independently for every
room state. Its object index is an ephemeral, state-local compare-and-set
handle; agents must copy the index plus PLM ID, X, Y, and parameter from the
latest inspection and inspect again after every mutation. Results include a
semantic category and the correct mutation tool so generic editing does not
bypass a more strongly typed workflow.

`add_room_object` and `edit_room_object` operate on one exact state. Generic
mutation rejects item PLMs because collection-bit allocation belongs to the
item tools, save stations because their load-station spawn record must stay in
sync, and B703 scroll triggers because their parameter owns a command stream.
Exact duplicate rows fail closed. Project overrides that cannot distinguish
same-ID rows at one coordinate also fail closed instead of deleting multiple
objects accidentally.

For a B703 trigger, inspection returns its typed ordered commands as
`screen_index` plus Red/Blue/Green value. `set_room_scroll_trigger_commands`
requires the complete current object identity and complete current command
list, validates in-room indices and unique screen writes, then replaces the
complete stream for that state. This is deliberately separate from
`set_room_scrolls`: trigger commands run when Samus crosses the PLM, while the
initial grid is loaded when the room state begins.

Project-model command edits allocate a state-local `0xCCxx` resource and
repoint only that trigger. ASM-managed edits allocate a named stream and fork
shared state resources through a checked full-source replacement. Both routes
remain preview/approval backed and participate in AI undo/redo.

## Existing room-door fields

For incoming/outgoing room links or a directed route, use
[`inspect_room_connections`](../project/room_connections.md#ai-inspection).
Its bounded lists include full counts and truncation flags. Search runs on the
whole current graph. Invalid or unavailable managed sources are omitted with
problems, so `graphComplete=false` limits negative and shortest-route claims.
One-way links are allowed; a reverse room link is not proof of a reciprocal
opening. The graph does not evaluate playability. Inspect `list_room_doors`
again before any index-based edit.

`list_room_doors` returns every native door-list slot, including connection
index, stable authored identity, DoorDef pointer, destination, direction/flag
word, packed closing-cap coordinate, destination screen, spawn distance, and
arrival routine. It also identifies engine elevator-routing placeholders,
symbolic managed arrivals, and native DoorDefs shared by multiple rooms.

`edit_room_door` updates fields on one existing connection only after all of
those native values are repeated from the latest inspection. This complete
compare-and-set handle prevents a reordered list, replaced source declaration,
or intervening manual edit from changing the wrong DoorDef. Destination screen
and closing-cap geometry are checked against the effective destination room;
cross-area transitions must carry the native `0x40` flag.

The tool deliberately does not add or remove connections, edit doorway BTS
indices, create a reciprocal connection, or rewrite an arrival-ASM body.
Elevator-routing placeholders are read-only. Shared native DoorDefs must first
be made independent in the visual door editor, and symbolic managed arrivals
retain their source label rather than accepting a numeric replacement.

Project-model edits use frozen room snapshots. ASM-owned DoorDefs use a checked
full-source replacement. Both paths remain approval-backed and participate in
AI undo/redo. Unmanaged JSON door overrides are rejected in ASM-source mode
with `source_adoption_required`.

## Room tiles, metatiles, and palette provenance

A visible 16x16 room block does not directly name one palette color. Its room
word selects a metatile and carries room-level horizontal/vertical flips plus a
Layer 1 collision type. The metatile then contains four independent 8x8 SNES
tilemap words; each word selects a physical tile, palette row, priority, and its
own flips. The 4bpp pixel finally selects one of the 16 colors in that row.

Agents must use this exact chain instead of inferring a palette ramp from its
appearance:

1. `find_room_tiles` searches one effective room state by metatile, palette row,
   used color index, exact current BGR555 color, block type, or BTS.
2. `inspect_room_tiles` decodes chosen room coordinates and optionally samples
   one rendered pixel inside a block. It reports the room word, all four
   metatile words, area/CRE tile ownership, palette rows, used color indices,
   and current project palette colors.
3. `get_tileset_metatile` performs the same decode directly for a tileset asset.
4. `get_palette` and `set_palette_colors` read or stage the proven palette
   indices. A palette recolor is global to every consumer of that palette asset.

`set_room_tiles` stages room-layout block changes, not global tileset-definition
changes. Unspecified metatile, collision, BTS, and flip fields are preserved.
An all-state request edits each distinct layout resource. A single-state request
forks a shared layout before adding its operation, so sibling states do not
change accidentally. ASM-source-owned layouts fail closed until the mutation
can be expressed as a checked source edit. Globally shared metatile-word changes
remain a separate authoring boundary because a CRE or tileset-table edit can
affect many rooms.

### Room tile regions

`set_room_tiles` accepts exactly one of `tile_edits` (1–256 explicit blocks),
`regions` (1–32 ordered rectangles) or `library_background`. Use `get_room` for
the stable state IDs and `inspect_room_tiles` for dimensions, tileset,
`hasLayer2` and `reusableLibraryBackground`. A library program and embedded L2
can coexist. Reusing a library program on an existing room preserves its
embedded plane and motion. It requires matching tilesets and rejects custom
library edits. Door-dependent programs need the background editor.

Coordinates are zero-based 16×16-pixel blocks. Each screen spans 16×16
blocks. Convert inclusive endpoints with `width = right - left + 1` and the
same rule for height. State the units if a user's coordinates are ambiguous.
Validate both rectangles before staging. A 5×5 room ends at block (79,79).

- `copy` reads the source rectangle once at destination size.
- `tile` repeats a `source_width` by `source_height` rectangle across the
  destination. A partial last repetition stops at its edge. Keep source
  height equal to destination height to repeat only horizontally.
- `fill` writes `block_word` and optionally L1 `bts`. Omitted BTS stays intact.
- `layers` accepts `l1`, `l2` or `both`. L1 copies include collision and BTS.
  Use `graphics_only: true` for L1 appearance and flips without collision/BTS.
  Object records and DoorDefs are separate. A new trigger with a missing
  door index is rejected. Block indices use the destination tileset.
- Source rectangles come from effective layouts captured before any writes.
  Later rectangles win at overlaps. Approval and redo recheck donor data.
  Split work beyond 65,536 block-layer writes across distinct layouts.
  Keep large copies compact by describing the rectangles directly.

For example, after inspecting both rooms, this `set_room_tiles` request
copies a terrain patch and repeats a single screen of embedded background
horizontally. Replace the example IDs and dimensions with the actual ones.

```json
{
  "room_id": "ABCD", "state_scope": "single_state", "state_id": "state-1",
  "regions": [
    {"op": "copy", "layers": "l1", "source_room_id": "ADAD", "source_state_id": "state-1",
     "source_x": 4, "source_y": 4, "x": 0, "y": 0, "width": 8, "height": 8, "graphics_only": true},
    {"op": "tile", "layers": "l2", "source_room_id": "ADAD", "source_state_id": "state-1",
     "source_x": 0, "source_y": 0, "source_width": 16, "source_height": 16,
     "x": 0, "y": 0, "width": 80, "height": 16}
  ]
}
```

`restore_room_defaults` restores a room's layout, pickups, or both across all
states from the project's source ROM. The layout reset covers Layer 1, BTS, and
embedded Layer 2. The pickup reset restores the original PLMs and collection
parameters. The approval card shows the tile and pickup differences by state,
and one undo action reverses the reset. ASM-owned data uses the source editor.

## Room draft previews and revisions

The desktop approval card renders the complete staged layout for
`create_room`, `clone_room`, `set_room_tiles` and layout resets. Creation uses
the detached project seed. Existing rooms use before and after models with the
selected state’s effective dimensions, layout ownership, tileset and
background. Counts refer to the selected state. A block changed on both
planes counts once in each plane. A library pointer change is listed separately.
The textual tile list is a bounded sample. Never use it to reconstruct a layout.

A preview has no live selection, room history or save effects. Preview images
and layout bytes stay out of the provider payload and conversation store.
Door-dependent library programs use the renderer’s default variant. Compare
actual entrances and effects in the editor or emulator.

Until the first selection edit, **Revise** without an attachment authorizes
one complete replacement request with the same tool.
Keep the target room and state scope for tile edits and the source room and
state for clones. In a `create_room` revision include every region and
background choice to retain. The draft has no live address. Read tools
continue to inspect the project as it was before the draft.

For a full replacement, SMEDIT supplies the previous arguments up to 16,384
characters. For larger requests, consult the prior tool call or ask for
clarification. The desktop rechecks the original plan before planning a
replacement, checks both snapshots again after the provider reply and swaps
the pending ID only on success. Stale IDs cannot approve the replacement.
Invalid calls, cancellation, timeouts and provider failures preserve the
original proposal. Approval still checks current revisions. Only approval
affects the project and AI undo history.

### Revise a selected region

When SMEDIT offers `edit_draft_regions`, send one `regions` array describing
only the changes. The pending draft fixes the destination room, dimensions
and state scope. Never replay earlier regions or supply a plan ID. Read tools
still see the live project. The attachment names a single frozen state and
view, including the original layout when the user selects **Before**. An
`all_states` proposal writes the chosen pattern across all target layouts.

For a terrain selection 4 blocks wide and 2 high beginning at (8, 12) in an
80-block-wide draft, “repeat this to the right edge” can use this request.

```json
{"regions":[{"op":"tile_selection","layers":"l1","x":8,"y":12,"width":72,"height":2}]}
```

- `copy_selection` copies once at the exact selection size. `tile_selection`
  repeats the selection within the destination, including partial repeats at
  the edges. Omit all `source_*` fields for either operation.
- For a fill or external copy into the selection, use its destination bounds.
  Keep every write within the attached layers. Combined includes embedded L2
  only when the preview shows it. Library background programs cannot be tiled
  as blocks. L1 copies include collision and BTS unless `graphics_only` is true.
- All reads use the frozen sources. Writes run in order, including overlaps.
  Keep to 32 regions and 65,536 block-layer writes per request across layouts.
  Normal bounds, door, donor and stale-plan checks still apply.
- A selection lasts one turn. Later revisions retain the latest layout and
  offer `fill`, `copy` and `tile` without a new attachment. Request a new selection
  for further local copies. The attachment adds only coordinates, dimensions,
  state, view, layers and tileset to the user prompt. The conversation stores
  the user's message and approval summaries, which can include coordinates.

## Context hierarchy

Use the smallest authoritative context that answers the question:

1. Structured workspace tools for live project, room, patch, and state data.
2. `list_project_files`, `search_project_files`, and `read_project_file` for
   hack-specific intent beside the `.smedit` file. Project `README.md` files are
   discoverable automatically; ROMs, images, save states, hidden workspace
   internals, and the raw project payload are excluded.
3. `search_docs` and `read_doc` for curated SMEDIT/ROM constraints and verified behavior.
4. `list_asm_files`, `read_asm_file`, and `search_asm` for the loaded source
   workspace. Live unsaved buffers take precedence over saved text.
5. `get_project_changes` for bounded semantic edit and ASM source/asset
   inventory, `find_resource_usages` before shared-resource edits, and
   `validate_project` for the same ROM-wide checks exposed by the editor.
6. Explicit build/export/emulator validation before claiming runtime behavior.

Do not inject the entire documentation tree or ASM corpus into every prompt. Retrieval keeps context current, focused, attributable, and within provider limits.

## Learning from incidents

When an AI-assisted edit reveals a new failure mode:

1. Repair the affected project without discarding unrelated edits.
2. Reduce the incident to a semantic invariant.
3. Enforce that invariant in the provider-neutral API or mutation planner.
4. Expose the relevant evidence in read tools and approval output.
5. Add regression coverage.
6. Document the behavior and validation route.

Conversation history can preserve user intent, but it is not a safety database. Durable lessons belong in versioned docs, schemas, policy code, and tests.
