# ROM Write Safety

Updated 2026-12-25

SMEDIT exports through a shared transactional write plan. The planner exists to
prevent patches, generated code, room relocation, graphics, music, text, and
other editor features from silently overwriting each other or writing into an
unexpected base ROM.

## Diagnose an allocation failure

Click the export error in the bottom bar to read the full request in **SMEDIT Log**.
After the message fades, click **Log** at the right end of the bar.

In **ASM**, expand the project section at the bottom of the sidebar. **ROM capacity** and
**Open ROM Space Planner…** are available to loaded ROM projects even when Project ASM is disabled.
Select **4 MiB expanded** to allow eligible assets to use managed banks `$E0–$FF` on the next build.
This saves a project setting and leaves the base ROM intact.

Open **ROM Space Planner** and refresh **SMEDIT Result**. A failed export can still supply a
partial plan. **Allowed** lists the request's banks in order of their largest usable aligned block,
including exhausted banks. **All** shows the rest of the ROM. If source compilation stopped before
the export allocator started, check the build error. There may be no partial plan.

**Music** lists individual sound reservations by size. Select one to open its
ROM bank. When music competes with graphics or another music upload, the
desktop exporter retries once from a fresh transaction, preferring smaller
compatible gaps for uploads. Both attempts enforce the same bank, alignment
and ownership rules. Only the final attempt supplies the planner snapshot.
The export log separates music bytes in the failed request's banks from the
project-wide total and identifies the largest uploads.

Small sequence extensions can use the checked continuation loader if the
arrangement encoder owns every missing byte in low song RAM
(`$582C` through `$6BFF`). Existing transfer bytes still require exclusive
write ownership. Imported data and unverified gaps cannot use this shortcut.
The exporter reparses the serialized streams and checks bank contents and
transitions before publishing any writes.

Use **Open source** in Problems, Build Output or the space planner to jump to a checked helper, managed asset marker or authored resource macro. The same action appears on resolvable reservations and placements. For combined bank `$8F` code choose a contributing predicate or arrival routine. Source links use typed allocation metadata and resolve again in the current project buffer when clicked. Missing, ambiguous and anonymous allocations have no guessed destination. A compiler allocation can have a source link even before a bank snapshot exists.

Read the segment ID, owner, requested size, alignment and pointer constraint together. Each block
starts at an aligned headerless PC offset. The reported SNES range includes its last byte. A segment
must fit a single block inside one allowed bank. A larger total across many blocks means fragmentation
can still prevent placement. A full bank has no candidate address. Expanding the ROM helps only if
the request can use the added banks. A single segment larger than 32 KiB cannot fit in any LoROM bank.

Select a bank to see reservations recorded at the point of failure, including other segments from the
same owner. A private planning pass can fail before those reservations enter the export transaction.
The general bank totals and placements describe the export transaction. Review the named owners
before resizing assets or changing placement constraints. The planner is read-only.

Run `python3 tools/context.py allocation` for the shared allocator, export handoff, UI and tests.

## Structural verification after planning

Desktop and headless builds capture readable headers and complete selector
graphs from the input room catalog before writes. Postflight includes physical
IDs for newly allocated rooms. A missing readable header, a lost default or
an unexpected loss of states fails the build. An authored state-graph change
supplies its intended count. Existing incomplete input graphs are not assumed
to be ordinary vanilla graphs.

## Safety Invariants

1. The input ROM is immutable. Export works on an isolated copy and writes an
   output file only after the full plan and post-export validation succeed;
   verification errors are export blockers rather than advisory log lines. Final
   ROM/IPS emission uses a completed same-directory temporary file and atomic
   replacement where the filesystem supports it, with completed-file replacement
   as the compatibility fallback.
2. Every planned byte has an owner, label, canonical headerless PC offset, and
   write kind.
3. A second owner cannot write any claimed byte. Byte-identical sharing is also
   rejected unless the caller explicitly requests `ALLOW_IDENTICAL`. A stateful
   exporter may explicitly evolve bytes held by its own owner, but cannot use
   that permission against any other subsystem.
4. Fixed writes can carry `expectedBefore` bytes. A stale hook or operand fails
   before it is overwritten.
5. Curated IPS patches declare compatible input-ROM SHA-256 hashes. ROM builds
   reject a patch when the input does not match. Patch-only builds warn because
   no input ROM is available to verify.
6. Bounds errors are fatal. Writes are never clipped, partially applied, or
   silently skipped by the write-plan layer.
7. Allocations claim their complete range, including bytes whose payload value
   remains `$FF`. A later free-space user therefore cannot mistake an internal
   `$FF` byte for unowned space.
8. Copier-header handling is centralized. Reports and IPS offsets remain
   canonical headerless PC offsets.
9. One allocation session owns the entire export. Room data, music transfer
   chains, Room Names, graphics relocation, palettes, and custom ASM share its
   per-bank cursors; subsystem-specific observers report ownership without
   starting a second free-space scan.
10. Requested edits are fail-closed. Invalid, unaddressable, out-of-bounds, or
    unlinked project data aborts export rather than producing a ROM that omits
    part of the project. Lossy music trimming and payload-only song fallbacks
    are likewise refused.
11. Pointer-based data uses copy-on-write when another tileset or room shares
    the source pointer. Old compressed allocations are preserved unless a
    complete reference graph proves they are unreferenced.
12. Engine sentinel values are not treated as ROM pointers. Editing a room whose
    scroll field is `$0000` (Green above, Blue bottom row) or `$0001` (uniform Green) allocates
    a concrete table and repoints its states instead of writing through the
    sentinel or dropping the edit.
13. Compressed payloads must fit both their ROM allocation and their decompressed
    engine destination. Normal graphics retain the 20 KiB area/12 KiB CRE VRAM
    split; established Mode-7/no-CRE layouts retain their larger valid capacity.
    Fixed CRE and boss DMA regions fail closed when exceeded.
14. Postflight validation parses the staged ROM, including edited room headers
    and state pointers, and blocks structural errors newly introduced by export.

The implementation lives in
`shared/src/commonMain/kotlin/com/supermetroid/editor/rom/RomWritePlan.kt`.
Desktop export and the headless/service build path both use it.

## Conflict Classes

### ROM byte conflicts

The plan rejects overlapping ranges before applying the later write and names
both owners, both labels, the exact PC offset, and both byte values. This covers:

- one IPS patch overwriting another IPS patch;
- a generated hook overwriting a fixed patch;
- relocated room data or graphics entering patch-owned ROM space;
- text, minimap, music, custom ASM, or graphics overwriting an earlier owner;
- aliases that point at the same shared data but contain different results.

Some vanilla tileset IDs intentionally share graphics, metatile tables, or
palettes. Editing one tileset now gives it a private relocated allocation and
updates only its U24 table pointer. The shared source remains intact for every
other tileset.

### Base-ROM conflicts

An overlap-free patch can still be wrong if its fixed addresses were authored
for a different ROM revision or for already-modified code. SMEDIT uses two
checks:

- `compatibleRomHashes` validates the whole input ROM for curated patches;
- `expectedBefore` validates exact bytes at sensitive fixed writes and hooks.

The built-in one-line hex edits have exact vanilla preconditions. Generated
Room Names and the combined per-frame hook verify the original hook bytes and
verify that allocated payload space is free.

### Runtime resource conflicts

Two patches can occupy different ROM addresses and still conflict at runtime.
Patch metadata can claim named ranges in independent namespaces such as:

- `wram`
- `vram`
- `rom_hook`
- `samus_item_bit`
- `message_id`
- `plm_id`
- `pause_bg_tile`

Claims are exclusive by default. A shared claim is accepted only when both
features opt into the same non-empty sharing group. Spider Ball declares its
known WRAM, item-bit, message, PLM, and pause-tile usage. Room Names declares
its pause-map hooks and VRAM row. Combined per-frame features share one managed
hook group.

Runtime claims catch known semantic ownership collisions, but they cannot infer
every interaction in arbitrary 65816 code. Emulator-backed combination tests
remain necessary.

## Legacy Writers

Some mature exporters still mutate a `ByteArray` directly. The planner wraps
them transactionally:

1. snapshot the current staged ROM;
2. run the legacy writer;
3. capture its exact diff;
4. restore the snapshot;
5. replay the diff through normal ownership, bounds, and precondition checks.

Writers that allocate data also report complete reservations so unchanged
`$FF` bytes are owned. Room Names declares its complete generated writes rather
than relying on a diff. A shared `RomFreeSpaceAllocator` session prevents two
captured legacy writers from reserving the same trailing free bytes even before
their diffs are replayed through the plan.

Desktop export runs project validation before applying patches. Errors already
present in the input ROM remain visible as base-ROM diagnostics, while errors
introduced by project data block the transaction. This distinction avoids both
unsafe output and the opposite failure mode where an unrelated known vanilla
quirk makes every edit impossible to export.

This adapter makes current export safe while patch/config, graphics, music,
text, minimap, and custom ASM code are incrementally moved to direct planned
writes.

## IPS Input

External IPS parsing is fail-closed. It requires a valid header, complete record
headers and payloads, non-zero RLE lengths, 24-bit range validity, a valid EOF,
and only the standard optional three-byte post-EOF size.

The bundled `skip_intro_ceres.ips` is a known legacy asset with complete records
but no EOF marker. Only trusted bundled-resource loading accepts this exact
legacy shape at a complete record boundary and logs a warning; normal parsing
remains strict.

## Reports

Every successful plan reports:

- total writes and logical claimed bytes;
- each owner and its min/max PC range;
- every non-ROM resource claim;
- fixed writes that lack both exact preconditions and stronger compatibility
  coverage.

The headless/service result exposes this as structured `writePlan` data. Desktop
export emits the same ownership summary to the export log.

Click the bottom status bar in any editor tab to open **SMEDIT Log**. **All messages**
includes editor and emulator status messages, saves, build previews and ROM and IPS
export output. **Errors** filters the log to diagnostics such as individual preflight
blockers. Select text to copy an excerpt, or use **Copy all** or **Copy errors** to
include entries outside the visible area. Review local file paths before sharing.

The log stays in memory until you open another project or ROM or close SMEDIT.
It keeps up to 10,000 recent messages or two million characters, whichever limit
comes first, and preserves the newest message in full.

## Spike Olympics Result

The real `Super Metroid Spike Olympics I` project was exported through both
paths with Spider Ball and Room Names enabled. The plan found no direct ROM-byte
or declared-resource overlap between those two features. It did find an
unrelated real alias: multiple project tileset IDs write the same palette ROM
address. Their payloads are identical, so the export now permits that sharing
explicitly and would reject it if the palettes diverged.

A stricter per-room pass also exposed an intentional aggregate update: the
`A6E2` and `B167` cross-area door edits successively rebuild and repoint Landing
Site's shared door-dependent BG transfer table. Room edits now carry individual
labels under one controlled `room-graph` owner, allowing that stateful rebuild
while continuing to reject writes from patches, graphics, text, ASM, or any
other subsystem.

The Varia-only black bar was not a Room Names/Spider Ball byte collision. It was
a semantic collision inside the Spider Ball patch: its custom label graphics
replaced pause BG tiles `$1DE-$1E5`, while the Varia wireframe tilemap uses
`$1E0-$1E7`. The write planner correctly knew that Spider Ball owned those ROM
writes, but the original `pause_bg_tile` claim incorrectly treated live vanilla
tiles as available. The label now uses `$23E-$241` and `$257-$25A`, two holes
verified against every vanilla pause/equipment/wireframe tilemap and all menu
spritemap footprints. Generation fails on a future overlap, and a bundled-patch
test proves the IPS leaves Varia's `$B6:BC00-$BCFF` graphics untouched. An
emulator equipment-state pass is still required for final visual confirmation.

The Hyper Beam Item patch was also built as an independent custom-item owner.
Its PLMs (`$F300/$F304/$F308`), bank `$89` graphics, bank `$84` routines, and
beam-refresh hook do not overlap Spider Ball. A combined headless build places
Hyper Beam while both patches are enabled and verifies both patch owners and
the `$90:AC8D` persistence hook in the staged ROM. The two patches deliberately
share byte-identical message-table lookup hooks and the relocated table at
`$85:9C00`; Spider Ball owns message `$1E`/tilemap `$85:9D00`, while Hyper Beam
owns message `$1F`/tilemap `$85:9D40`. Shared resource claims and the combined
headless and desktop-export tests cover that cooperation explicitly. Both
export paths use the same declared-shared-range rule: overlapping bytes are
accepted only when both patches name the shared range and the bytes are
identical; different payloads still fail safely.

## Required Metadata For New Patches

Before a new fixed patch is treated as production-safe:

- declare supported headerless ROM SHA-256 hashes;
- provide expected-before bytes for hooks and small fixed edits;
- declare WRAM, SRAM, VRAM, hardware slot, item-bit, message-ID, PLM-ID, and
  shared-hook ownership where relevant;
- route all writes and full allocation reservations through `RomWritePlan`;
- add a collision test and a stale-base/precondition test;
- add emulator tests for meaningful equipment, room, pause-screen, and state
  combinations.

## Remaining Hardening

The planner prevents known and declared stomps; it is not a complete linker or
an emulator proof. The next safety work is:

1. move every legacy captured writer to direct planned write intents;
2. expand runtime resource declarations for complex bundled ASM patches;
3. add an automated emulator matrix for patch combinations and equipment state;
4. expose structured desktop blockers and a preflight ownership map before the
   user chooses Export;
5. add managed ROM expansion only after allocation, pointer, checksum/header,
   and mapper rules are centralized.

The current manual acceptance matrix and restriction review live in
`docs/project/rom_write_safety_test_notes.md`.
