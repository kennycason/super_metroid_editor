# Disassembly Parity Program

Updated 2026-12-16

## December parity updates

The room manifest now models `$82:EB3D` with a Blue bottom row and Green
upper rows for preset zero. This changes initial grids in 19 vanilla states.
The sprite editor catalog has 123 entries after excluding `$EFFF`. The
[rendering regression](../../shared/src/jvmTest/kotlin/com/supermetroid/editor/rom/EnemySpriteRegressionTest.kt)
checks that exclusion. The source audit still covers 164 species, with 159
available previews and zero failed species. Its digest includes display names,
catalog membership, renderer paths and frame counts.

Use [the parity guide](../../parity/README.md) for pinned fixtures and
[the contributor guide](../../AGENTS.md) for JVM discovery and skip reporting.

This is the working ledger for validating SMEDIT against the exact Super Metroid
assembly and extracted assets. The immediate goal is not to make SMEDIT depend on
the assembly project. The goal is to turn the assembly into an independent oracle
for every parser, renderer, editor, validator, and exporter we already have.

The long-term north star is two explicit project modes:

1. **ROM patch project** — open an existing ROM and make bounded, validated edits.
2. **Assembly project** — edit source-owned data/code and build a new ROM.

Assembly-project authoring stays out of scope until vanilla ROM parity is measured.
Otherwise we would be building a second workflow on top of assumptions we have not
yet proven.

## Baseline and sources of truth

The pinned reference is:

- Repository: `https://github.com/InsaneFirebat/sm_disassembly.git`
- Managed local checkout: `parity/work/sm_disassembly` (ignored)
- Commit: `11c906f547edc1b57f5a5923cf977fe7b50a3694`
- Commit date: 2026-09-26
- Extracted assets: 1,130 `.bin` files, approximately 5.4 MiB
- Rebuilt ROM: `parity/work/sm_disassembly/SM.sfc` (ignored managed checkout)
- Rebuilt ROM SHA-256: `12b77c4bc9c1832cee8881244659065ee1d84c70c3d29e6eaf92e6798cc2ca72`
- Rebuilt ROM SHA-1: `da957f0d63d14cb441d215462904c4fa8519c613`
- Result: byte-identical to the clean vanilla ROM used by SMEDIT's tests

Use evidence in this order:

1. A byte-identical assembled ROM.
2. Assembly labels, macros, pointer expressions, and control flow.
3. `tools/rip_assets.py` plus the extracted `.bin` payloads.
4. Runtime behavior observed in an emulator.
5. Community documentation and SMILE behavior as supporting context.
6. Existing SMEDIT comments, diagnostic images, and hand-maintained address lists.

The disassembly checkout is a development oracle, not a runtime dependency. Normal
SMEDIT builds and user projects must not require a personal absolute path.
See [`../../parity/README.md`](../../parity/README.md) for portable setup and the
strict fixture-identity command.

## Status language

| Status | Meaning |
|---|---|
| **Verified** | Compared with a named assembly symbol/data range and protected by a deterministic assertion. |
| **Covered** | SMEDIT has useful tests, but they currently prove internal consistency rather than disassembly parity. |
| **Partial** | Some formats or variants work; the supported boundary is not yet measured. |
| **Queued** | Inventory exists but source-backed validation has not started. |
| **Mismatch** | Concrete disagreement with the exact assembly or extracted data. |
| **Blocked** | A named external/runtime fact is required before work can continue. |

An item is not **Verified** merely because it renders a plausible image or because a
test produced no failure.

## Definition of done for one validation unit

Each row we complete should leave behind all of the following where applicable:

- The assembly symbol, source file, SNES address, size, and asset name are recorded.
- SMEDIT reads the same raw bytes and assigns the same field boundaries.
- Parsed semantic values are asserted, including flags and signed values.
- An unchanged parse/serialize or decompress/recompress round trip is checked.
- A one-field edit changes only the expected pointer or owned byte range.
- Rendered output has structural assertions and an approved deterministic golden.
- Complex runtime behavior has at least one emulator-backed smoke case.
- Missing fixtures fail or explicitly skip; they never silently return as a pass.
- The relevant permanent ROM documentation is corrected after the proof lands.

## Initial audit findings

### What is already strong

SMEDIT has much more machinery than a first glance suggests:

- Room headers, selectors, state data, PLMs, enemies, enemy GFX sets, FX, doors,
  scrolls, backgrounds, embedded layer 2, minimaps, and save stations are parsed.
- Room/state export uses allocation and write-safety infrastructure rather than
  unbounded direct writes.
- The graphics layer handles LZ5 data, 2bpp/4bpp tiles, CRE/variable tiles,
  metatiles, palettes, flips, and pixel round trips.
- Enemy rendering supports standard OAM, extended/multibox spritemaps, multiple
  palette rows, and several runtime tile-transfer special cases.
- Kraid, Phantoon, Draygon, Ridley, and Mother Brain have source-pinned complete
  composition and animation renderers; Samus has pose, DMA, tilemap, palette, and
  animation code.
- The focused 2026-10-02 baseline ran 114 tests across the room, tile,
  enemy/OAM, extended-spritemap, Kraid, Phantoon, Ridley, and Samus suites with
  zero failures.

Those tests are a good regression base. They do not yet establish full source parity.

### Remaining validation weaknesses

- P0.2 removed user-specific fixture lookup. The shared test-only helper now aborts
  missing-fixture tests explicitly, so legacy `loadTestRom() ?: return` callers are
  reported as skipped before reaching the silent return. Those redundant nullable
  call sites can be simplified incrementally.
- At least 25 ROM test files are diagnostic/audit/render/export-style tools. Several
  print observations or write PNGs without asserting correctness.
- Some render tests scan arbitrary bank bytes for data that merely looks like a
  spritemap. This is useful for exploration but can produce believable false positives.
- Most address knowledge is duplicated as numeric constants. Nothing currently
  compares those constants to `symbols.sym`.
- Existing PNG resources are useful visual references, but comparing SMEDIT output to
  images originally produced by SMEDIT is not independent validation.

### Confirmed mismatches requiring early correction

#### 1. Legacy Phantoon tile-sheet data points into Mother Brain graphics

The deprecated `EnemySpriteGraphics.PHANTOON_BLOCKS` uses PC offsets `0x1B970F`
and `0x1B9808`, which resolve to `$B7:970F/$B7:9808`.

The exact assembly shows:

- `$B7:9000..9FFF` = `Tiles_MotherBrainLegs`
- `$AC:AA00..B5FF` = `Tiles_Phantoon` (`$C00` raw bytes)
- `$A7:E0AA...` = Phantoon's named extended BG2 tilemaps

Before P0.1, the loader LZ5-decompressed bytes inside Mother Brain's raw leg graphics,
and its self-consistency tests only asserted that the resulting blocks were non-empty.
The legacy exporter could write compressed data back over that same Mother Brain range.

The newer assembled-component path uses Phantoon's room tileset and named extended
tilemaps and is separate from this legacy sheet path. P0.1 removed the legacy
loader/editor/writer surface. Old `phantoon:*` project data is now visible only as a
resettable export blocker.

Status: **Mismatch — P0 safety item**

#### 2. Legacy Kraid tile-sheet export pointed at a BG2 tilemap

The quarantined legacy `EnemySpriteGraphics.KRAID_BLOCKS` identifies `$B9:FA38` as compressed Kraid
sprite graphics. The exact assembly labels it
`Background_Brinstar_1A_Kraid_Upper`, a compressed BG2 tilemap. It is not 4bpp tile
graphics.

The exact source distinguishes three resources:

- `$AB:CC00` = `Tiles_Kraid`, `$1E00` raw enemy/OAM tile bytes
- `Tiles_1A_Kraid.bin` = compressed room tileset graphics
- `$B9:FA38` = compressed upper Kraid BG2 tilemap

Before P0.1, both assembled-component and legacy tile-sheet edits were persisted
under `kraid:0`, and the exporter wrote either form through the false `$B9:FA38`
mapping. P0.1 removed that loader/writer and made old `kraid:*` data a resettable
export blocker. B-01 subsequently proved the complete recipe: tileset `$1A` owns all
1024 BG tiles and has no CRE graphics overlay; `$B9:FA38/$B9:FE3E` form the active
64×64 BG2 room map; and `$A7:97C8..A0C8` are four 32×12 head maps whose first 32×11
rows are uploaded by the custom interpreter. Head pixel editing now saves the complete
32 KiB `Tiles_1A_Kraid` unit through `varGfx["26"]`, while placement maps remain
read-only and `$AB:CC00` remains a distinct linked OAM resource.
The production UI now exposes four full BG2 body states, four exact head animations,
ten paired runtime palette stages, and 12 bounded linked-OAM animations containing 173
frame occurrences. Mini Kraid uses six exact action lists with 24 frame occurrences
and 14 unique poses; the previous shared-bank scan no longer admits Ridley data.

Status: **Resolved and parity-pinned — B-01**

#### 3. Boss documentation has shifted IDs and banks

The exact assembly's source-bank ownership is:

| System | Exact AI/source bank |
|---|---|
| Crocomire | `$A4` |
| Draygon and Spore Spawn | `$A5` |
| Ridley and Mini-Kraid | `$A6` |
| Kraid and Phantoon | `$A7` |
| Mother Brain | `$A9` |
| Bomb/Golden Torizo | `$AA` |
| Botwoon | `$B3` |

The earlier review found shifted species IDs for Draygon, Ridley and Mother
Brain. The [sprite tables](../graphics/sprites.md) now carry the corrected IDs.
Verify future changes against these anchors.

- Draygon body/eye/tail/arms: `$DE3F/$DE7F/$DEBF/$DEFF`
- Ridley: `$E17F` (Ceres Ridley: `$E13F`)
- Kraid: `$E2BF` plus `$E2FF..E47F` parts
- Phantoon: `$E4BF` plus `$E4FF/$E53F/$E57F` parts
- Mother Brain phase 1/2: `$EC3F/$EC7F`

**The three sprite table mismatches were resolved.** Keep source parity as a separate check for the other banks and entries.

#### 4. Hardcoded constants have no drift detector

Some constants do match exact symbols—for example Samus's spritemap and DMA tables
at `$92:808D`, `$92:9263`, `$92:945D`, `$92:D91E`, and `$92:D938`, and the named
Kraid/Phantoon tilemaps. The problem is that correct and stale constants currently
look identical in code review. A generated/reference manifest should make disagreement
an immediate test failure.

Status: **Partial**

## Validation matrix

This matrix tracks source-backed proof, not feature existence.

### Foundation

| ID | Unit | Current status | Next proof |
|---|---|---|---|
| F-01 | Exact assembly build | **Verified** | `parityBuildReference` reproducibly extracts assets, builds pinned Asar, emits symbols, and requires byte identity. |
| F-02 | Portable private-fixture contract | **Verified** | Bootstrap/check commands, shared test-only lookup, exact hash validation, and explicit skip/fail behavior. |
| F-03 | `symbols.sym` reader | **Verified** | Strict WLA parser, searchable JSON catalog, name/address lookups, and seed drift assertions. |
| F-04 | Extracted-asset manifest | **Verified** | All 1,130 active NTSC assets map to named source ranges and exactly match rebuilt ROM bytes; 17 PAL-only declarations are explicit. |
| F-05 | Address drift test | **Partial** | Twelve standalone boss/Samus constants and all 87 tileset pointer fields are source-linked; inventory and map the remainder. |
| F-06 | One parity report command | **Verified** | `parityReport` runs the strict foundation/LZ5/tileset/CRE/tile-format/animated-tile/item-PLM/room/state/resource/runtime-scroll/background/minimap/load-station/export/enemy-header/enemy-OAM/enemy-instruction/enemy-slice/helper-routed-animation/species-status chain and writes ignored JSON/Markdown evidence with status counts. |
| F-07 | Golden-image policy | **Queued** | Separate human-approved/emulator goldens from diagnostic output. |

### Shared graphics and compression

| ID | Unit | Current status | Source-backed target |
|---|---|---|---|
| G-01 | LoROM/headered address conversion | **Covered** | Exhaustively compare symbol addresses and both ROM layouts. |
| G-02 | LZ5 decompression | **Verified** | Independent `$80:B119` oracle plus Kotlin checks match decoded size/hash for all 421 exact streams; malformed input fails closed. |
| G-03 | LZ5 recompression | **Verified** | All 421 payloads survive SMEDIT encode/decode byte-exactly; destination capacity and the 64 KiB engine maximum are enforced. |
| G-04 | 2bpp/4bpp tile decoding | **Verified** | Independent source oracle matches all 10,944 4bpp tiles and 256 Layer-3 2bpp tiles through production decoders, including standard, global split-plane Ceres, blank-gap, and flip cases. |
| G-05 | CRE graphics/tile table | **Verified** | Exact compressed/decoded sizes and hashes, the adjacent ROM split, WRAM/VRAM boundaries, semantic tile range, and all four direct engine consumers are source-backed. |
| G-06 | 29 tileset pointer triples | **Verified** | All 87 fields match the clean ROM, detected catalog, source labels, named assets, and decoded hashes; 20 intentional alias groups are explicit. |
| G-07 | Metatile words | **Verified** | All 45,056 source words match exact runtime placement/ownership and semantic hashes; all 65,536 possible words exhaustively round-trip tile/palette/priority/H/V fields. |
| G-08 | Animated tiles | **Verified** | All 68 bank-$87 payloads, 94 reachable timed frame instructions, 20 object headers/DMA destinations, 64 area-bit mappings, and 15 engine call sites match named source and clean ROM. |
| G-09 | Item/PLM graphics | **Verified** | All 17 bank-$89 payloads / 136 tiles, 51 visible/Chozo/shot-block PLM IDs and load records, five palette profiles, four runtime slots, and eight draw pointers match source, clean ROM, and SMEDIT's catalog/decoder. |

### Rooms and world data

| ID | Unit | Current status | Source-backed target |
|---|---|---|---|
| R-01 | Room catalog and 11-byte headers | **Verified** | All 263 source macros—including explicitly unused/debug records—match rebuilt-ROM bytes, mapping identity, production parsing, and exporter offsets. |
| R-02 | State selectors and 26-byte state data | **Verified** | All 324 state records and 61 conditional selectors match exact branch order, routines, operands, pointers, and every production field. |
| R-03 | 250 source level-data streams | **Verified** | All 246 active plus four source-declared unused streams match compressed/decoded bytes and Layer 1/BTS/optional Layer 2 boundaries; Bowling Alley and Double Chamber's intentional over-allocation is explicit. |
| R-04 | PLM populations | **Verified** | All 285 distinct sets match IDs, coordinates, parameters, terminators, aliases, production parsing, and serialization. |
| R-05 | Enemy populations | **Verified** | All 303 distinct sets / 1,658 entries match every source field, terminator, kill count, and production parse. |
| R-06 | Enemy GFX sets | **Verified** | All 303 distinct sets / 425 entries match species/palette words, terminators, and the four-slot limit. |
| R-07 | FX entries | **Verified** | All 285 distinct lists / 243 entries match every field and terminator; all 50 two-byte `$FFFF` no-FX records now parse correctly instead of bleeding into adjacent bank-$83 data. |
| R-08 | Door lists and DDBs | **Verified** | All 263 lists / 610 associations / 598 unique records match sources, destinations, directions, caps, distances, door ASM pointers, and special null records. |
| R-09 | Static scrolls and sentinels | **Verified** | All 159 named tables / 324 state associations match source and ROM bytes, including 124 sentinel associations and 38 alias groups. Double Chamber's intentional four-byte-table overread is recorded raw and normalized to the engine's green semantics instead of leaking bogus `$1F/$1D/$04` UI values. |
| R-10 | Scroll PLMs and door-ASM overrides | **Verified** | Source proves static → PLM setup → incoming door ASM → room setup ASM precedence; all 231 triggers / 173 streams / 285 writes, 371 extensions, 75 active door writers, and 103 direct writer routines match production. |
| R-11 | BG data and embedded layer 2 | **Verified** | All 79 named programs / 305 commands, 200 state associations, 70 compressed assets, 14 door-dependent transfers, and 124 embedded-L2 state associations match source and production parsing/render reconstruction. |
| R-12 | Minimap and map stations | **Verified** | All seven bank-`$B5` tilemaps / 14,336 words, seven unique 256-byte `MapData` masks plus the debug alias, 911 set cells, five map-station PLMs, 256 4bpp graphics tiles, seven runtime consumers, both two-page transforms, and exact production write round trips match source. Room placement is limited to the engine-safe 64×31 coordinates while all 64×32 stored cells are preserved. |
| R-13 | Save/elevator/debug stations | **Verified** | All eight bank-`$80` lists / 151 entries / 2,114 bytes and every 14-byte runtime field match source. The 48 save-addressable slots (20 occupied + 28 empty), 19 normal save PLMs, 14 occupied elevators, 37 debug records, 17 Ceres records, gunship-owned Crateria slot, and nine consumers are explicit and production-tested. |

### Enemy sprites

| ID | Unit | Current status | Source-backed target |
|---|---|---|---|
| E-01 | All bank `$A0` 64-byte species headers | **Verified** | All 164 assembled headers / 4,756 macro fields match exact source expressions, rebuilt-ROM bytes, and SMEDIT's full production parser; one explicitly unused header remains inventoried. |
| E-02 | `GRAPHADR` raw tile ranges | **Verified** | All 155 nonempty species associations map to 100 unique ranges and 99 named assets with byte/pixel identity; 25 shared-start groups, 24 exact-range aliases, nine overlapping range pairs, and six multi-asset ranges are explicit. |
| E-03 | Palette pointer/bank behavior | **Partial** | Compare every species plus runtime palette overrides and multi-row cases. |
| E-04 | Standard 5-byte OAM entries | **Verified** | All 2,312 named structures / 14,400 entries match source bytes and production decoding for signed X/Y, size, tile/name-table, priority, palette, and flips; lower-index-wins OBJ overlap order is reproduced, and all 12 valid empty structures remain explicit. |
| E-05 | Extended/multibox spritemaps | **Verified** | All 811 named extended structures / 1,984 child links and 99 extended tilemaps / 2,763 words match source offsets, child types, hitbox pointers, runs, and production parsing. |
| E-06 | Instruction-list interpreter | **Partial** | All 1,139 named lists / 7,820 records are source- and ROM-pinned. The generic fixed-chunk fallback recovers 2,543 of 4,395 renderable source frames (57.9%), misses 1,852 frames across 465 lists, and crosses named-list boundaries for 4,718 candidates. A fail-closed bounded interpreter now proves the Zoomer, Sidehopper, and walking Space Pirate visual paths, but broad handler/state semantics remain incomplete. |
| E-07 | VRAM destination/name-table mapping | **Partial** | The eight active zero-transfer species now have exact read-only graphics providers: standard global sprite tiles for Elevator/Steam, Rinka/Polyp core plus tileset-`$0E` casing for Zebetite, shared Mother Brain head tiles for the tubes, normal Baby Metroid tiles for the cutscene entity, and the Sidehopper-owned common corpse payload for three corpse species. The live Sidehopper corpse poses additionally prove the adjacent common-corpse plus large-Sidehopper OBJ layout. Their independently resolved palette ownership remains editable or read-only as appropriate. Full `ProcessEnemyTilesets`, arbitrary room VRAM, and dynamic DMA modeling remain. |
| E-08 | All-species render inventory | **Verified** | All 164 source headers are pinned as 145 assembled, zero tile-sheet-only, 15 source-known composites, four nonvisual, and zero failed. Production paths render 159 species; every former raw-only record now has an exact visual or engine-helper classification. |
| E-09 | Sprite tile edit/export | **Partial** | Parse/edit/export/reparse, assert exact owned ranges and aliases. |
| E-10 | Pre-rendered PNG fallbacks | **Partial** | Make fallback visible; never count it as a successful ROM-derived render. |
| E-11 | Helper-selected ordinary-enemy animations | **Verified** | Puyo, Owtch, Choot, both Sbug/roach headers, Evir plus its internal projectile, Magdollite, Beetom, the three Kihunter color bodies, and both Sidehopper corpse headers now have 59 exact source-routed actions / 255 guided frames with pinned headers, pixels, palettes, OAM, lists, timing, default previews, and render hashes. |

### Composite enemies and bosses

These are case studies, because a single generic “enemy sprite” model cannot describe
BG layers, per-frame DMA, linked enemy slots, palette FX, and room-owned graphics.

| Order | Case | Relevant exact sources | Current status |
|---|---|---|---|
| B-01 | Kraid + Mini Kraid | AI `$A7/$A6`; OAM tiles `$AB:CC00/$AB:8000`; BG2 tilemaps `$A7:97C8...` and `$B9:FA38...`; tileset `$1A` | **Verified** |
| B-02 | Phantoon | AI/extended tilemaps `$A7`; raw OBJ tiles `$AC:AA00`; tileset `$05`; eight health palettes | **Verified** |
| B-03 | Draygon | AI `$A5`; raw tiles `$B0:C800`; tileset `$1C`; four linked species | **Verified** |
| B-04 | Ridley | AI `$A6`; staged tile chunks `$B0:9400...`; ribs/claws `$B0:B800...`; custom OAM add routine | **Verified** |
| B-05 | Mother Brain | AI `$A9`; body `$B0:E800`; head/legs `$B7:8000/$B7:9000`; tileset `$0E`; HDMA/palette phases | **Verified graphics / Partial effects** |
| B-06 | Crocomire | AI `$A4`; body/skeleton/melting transfers; tileset `$1B` | **Verified graphics** |
| B-07 | Spore Spawn | AI `$A5`; extended body plus bank-`$86/$8D` stalk/spawner/spore projectiles | **Verified graphics** |
| B-08 | Botwoon | AI `$B3`; enemy head plus 13 history-following bank-`$86/$8D` body projectiles | **Verified graphics** |
| B-09 | Torizos | AI `$AA`; shared body, runtime tile replacement, health palettes, and bank-`$86/$8D` projectiles | **Verified graphics** |

For each case, validate the complete composition recipe—not only one attractive frame.
That includes which layer draws each part, initial enemy-slot ordering, tile transfer
timing, palette state, hitboxes, and edit/export ownership.

### Samus

| ID | Unit | Current status | Source-backed target |
|---|---|---|---|
| S-01 | Pose/animation tables in `$91/$92` | **Verified structure** | All 253 pose pointers, 156 definitions, 1,982 frame occurrences, and 127 delay streams are source-pinned; full timing-control interpretation remains. |
| S-02 | Top/bottom DMA definition tables | **Verified** | All 24 tables / 435 entries, including intentional contiguous-table indexing, match source addresses and sizes. |
| S-03 | Top/bottom spritemap indices | **Verified** | `$92:9263/$92:945D` and every pose-frame lookup are bounded and source-pinned. |
| S-04 | Spritemap table | **Verified** | All 422 referenced structures / 1,957 entries at `$92:808D` match production geometry, flips, size, and ordering. |
| S-05 | 435 extracted Samus tile assets | **Verified** | All 435 DMA entries and 435 named payloads form a byte-exact one-to-one ownership graph. |
| S-06 | Power/Varia/Gravity palettes | **Partial** | The three normal suit rows are exact; heat, charge, speed, hurt, death, and other runtime programs remain. |
| S-07 | All-pose render atlas | **Partial** | Tilemap and reconstructed-VRAM hashes cover all 1,982 frame occurrences; independently reviewed pixel goldens remain. |
| S-08 | Samus edit/export | **Partial** | Project-owned sources round-trip losslessly. Guarded 3 MiB → 4 MiB export covers catalog sheets and private sheets prepared with the pinned SpriteSomething injector. |
| S-09 | Community sheet import | **Verified catalog path** | The decoder matches all 637 named regions for four real sheets. The 126-entry catalog, exact-revision cache, attribution, portable source/artifact storage, and four byte-exact Map Randomizer ROM exports are pinned. Local sheets remain source-only. |

### Audio and remaining banks

Audio is not the first sprite/room milestone, but the same method applies to the
extracted SPC engine and 24 music payloads in banks `$CF..$DE`. Cinematics, projectiles,
HDMA, menus, and cutscene graphics should enter the matrix after rooms, enemies, and
Samus have a stable validation harness.

## Ordered work queue

Work one checked slice at a time. Do not mark parent rows verified from a spot check.

### P0 — Make the oracle trustworthy and remove known hazards

- [x] **P0.1** Quarantine the disproved Phantoon/Kraid legacy tile-sheet mappings
  with clear validation blockers. Later source-backed component paths use separate keys.
- [x] **P0.2** Add an explicit parity-fixture contract for the vanilla ROM and
  disassembly checkout; remove personal absolute test paths and silent success.
- [x] **P0.3** Parse `symbols.sym` and assert a small seed set of named addresses.
- [x] **P0.4** Parse assembly `incbin`s / `rip_assets.py` into an asset-range manifest.
- [x] **P0.5** Add a single parity-report Gradle task with no source-tree output.
- [x] **P0.6** Correct the Phantoon and Kraid load/edit/export ownership using named
  raw graphics and tileset resources; add expected-before checks for every target.
- [x] **P0.7** Regenerate/correct the boss IDs and bank ownership in permanent docs.

### P1 — Prove the ordinary enemy pipeline end to end

- [x] **P1.1** Generate all species headers from `EnemyHeader` macros and compare all fields.
- [x] **P1.2** Compare every `GRAPHADR` range and alias with named enemy tile assets.
- [x] **P1.3** Turn the OAM parser tests into named-source format fixtures.
- [x] **P1.4** Measure instruction-list opcode/control-flow coverage; list every miss.
- [x] **P1.5** Validate three vertical slices: Zoomer, Sidehopper, and one Space Pirate.
- [x] **P1.6** Produce an all-species status report that distinguishes assembled,
  tile-sheet-only, composite, nonvisual, and failed.
- [x] **P1.7** Resolve every active zero-transfer visual species through source-pinned
  runtime graphics and palette owners; keep borrowed graphics/global palettes read-only
  without suppressing independently loaded header palettes.
- [x] **P1.8** Add exact source routes for helper/state-selected ordinary enemies,
  beginning with Puyo, Owtch, Choot, Sbug, and Evir; retain AI-stepped, direction-table,
  shared-header, and fallthrough semantics rather than inventing generic loops.

### P2 — Prove special composition

- [x] **P2.1** Kraid complete recipe and safe edit ownership.
- [x] **P2.2** Phantoon complete recipe and safe edit ownership.
- [x] **P2.3** Draygon body/eye/tail/arms composition and room dependencies.
- [x] **P2.4** Ridley staged DMA, body/wings/tail, Ceres variant, and palettes.
- [x] **P2.5a** Mother Brain phase 1/2 body/head/legs composition, exact source
  animations, four health pairs, ten rainbow palette stages, and safe head ownership.
- [ ] **P2.5b** Mother Brain rainbow-beam HDMA geometry, projectiles, room destruction,
  and target-dependent neck motion.
- [x] **P2.6a** Crocomire living BG2/OBJ assembly, tongue, melting overlays,
  skeleton DMA, exact source animations, palettes, and safe body ownership.
- [ ] **P2.6b** Crocomire bridge/lava/environmental effects.
- [x] **P2.7a** Spore Spawn body/stalk runtime assembly, spawner/spore projectiles,
  health/death palettes, exact source animations, and shared pixel ownership.
- [ ] **P2.7b** Spore Spawn fight-path simulation, dust/explosion effects, and room
  death-palette rendering.
- [x] **P2.8a** Botwoon enemy head, twelve animated body projectiles, tail, spit,
  circular position-history placement, health palettes, and shared pixel ownership.
- [ ] **P2.8b** Botwoon full hole/fight/death-path simulation and room-priority effects.
- [x] **P2.9a** Bomb/Golden Torizo shared body, low/high OBJ pages, eye/damage/egg
  runtime transfers, Golden health palettes, projectile/effect maps, exact guided
  animations, and safe shared-source ownership.
- [ ] **P2.9b** Torizo full encounter simulation: AI decisions, collision, room events,
  sound/explosion timing, and Bomb statue fragment motion.
- [x] **P2.10a** Normal Metroid three-owner assembly: enemy insides, shell/electricity
  sprite objects, exact independent timing, fallthrough continuations, and shared
  editable pixel ownership.
- [ ] **P2.10b** Metroid gameplay simulation: latch/drain transition phase, freeze,
  bomb-release behavior, collision, and synchronized flashing.

### P3 — Prove Samus

- [x] **P3.1** Build the source-derived pose/DMA/spritemap manifest.
- [x] **P3.2** Associate all 435 extracted tile payloads with their consuming entries.
- [x] **P3.3** Validate every pose structurally and report invalid/missing frames.
- [ ] **P3.4** Interpret bank-`$91` delay/control behavior, then review and freeze
  full Power/Varia/Gravity pose atlases.
- [ ] **P3.5** Model special runtime palette programs and add emulator smoke captures
  for representative dynamic states.
- [x] **P3.6** Pin the SpriteSomething layout contract and add non-mutating community
  PNG validation/preview with clear per-region errors. The Samus workspace now adds
  catalog metadata, compact validation, named-region search/groups, palette inspection,
  transparent-region signals, and a clean return to ROM animations.
- [x] **P3.7** Store a validated, hash-pinned PNG and layout ID as the project-owned
  Samus source; derive all 637 logical images on demand and prove byte-lossless PNG /
  semantic round trips before enabling edits. Add the attributed, on-demand upstream
  catalog and retain local-file import.
- [x] **P3.8a** Add guarded catalog injection: embed a revision-pinned Map Randomizer
  IPS with source/artifact/base hashes, expand 3 MiB → 4 MiB, own all changed ROM
  regions through `RomWritePlan`, and byte-match four independent pinned outputs.
- [ ] **P3.8b** Add a native writer for arbitrary local/community PNGs and future pixel
  edits, then retain representative automated emulator smoke captures.

### P4 — Prove rooms and exporters exhaustively

- [x] **P4.1** Validate all room headers and state selectors.
- [x] **P4.2** Validate all 246 active plus four source-declared unused level-data streams and layer layouts.
- [x] **P4.3** Validate every PLM, enemy, GFX, FX, door, and static-scroll resource.
- [x] **P4.4** Run no-edit parse/export/reparse checks per subsystem. The complete
  room exporter is byte-exact with no edits, and explicit unchanged header/state,
  level/BTS, PLM, enemy/GFX, FX, scroll, and door edits produce an identical ROM
  without unnecessary resource relocation.
- [ ] **P4.5** Run one-field mutation tests and assert the complete ROM diff allowlist.
  All 263 headers plus 324 states currently pass one simultaneous 587-byte allowlist;
  level/resource relocation and mutation allowlists remain.
- [ ] **P4.6** Add representative emulator traversal/state-switch smoke tests.

### P5 — Assembly reference and project workspace

- [x] Pin the supported disassembly revision and provision source plus all 1,130
  ROM-derived assets transactionally.
- [x] Index banks, sections, labels, scoped local labels, references, addresses,
  and asset ownership for bidirectional navigation.
- [x] Keep editable project source isolated from an immutable offline original;
  persist only reviewable overrides and ordered standalone modules.
- [x] Compile with pinned cross-platform Asar, retain diagnostics/symbols, and feed
  the result through the normal owned export transaction and parity guard.
- [x] Materialize eligible GUI edits into exact source assets and explicitly
  migrate patch families between ROM and ASM backends one at a time.
- [x] Provide bounded responsive editing, syntax highlighting, scope-aware
  completion, source navigation, safe Save/Build boundaries, and disabled starter
  modules without changing a clean project's bytes.
- [ ] Expand source-native sinks to variable-sized room resources and migrate more
  curated patches from post-compile writes into readable symbolic modules. The
  complete existing-room graph now has an atomic byte-faithful ASM backend; the
  remaining room work is typed label/table output plus stable source identities
  for project-created rooms.
- [x] Add emulator run-to-address, breakpoints, register/stack inspection, and
  source-mapped crash diagnostics.

## Progress log

| Date | Change | Evidence |
|---|---|---|
| 2026-10-18 | Added explicit project ASM baseline updates with reviewed three-way merges | The Project ASM controls show the actual revision and offer a save/preview/resolve/validate/apply flow. A single captured authored snapshot feeds the old-baseline/project/new-baseline merge; checked symbolic migration includes custom-module references without rewriting comments or literals. Conflicts remain isolated review data until explicitly resolved. Candidate compilation and immutable-ROM identity checks precede installation; stale inputs, unsupported file-inventory changes and unsafe bindings fail closed. Portable authored backups and a recovery journal protect both directory identities, including interruption after each installation move; compilation/reload/save operations share the update lock. The UI clears old source/undo/build state and rebinds native bridges by baseline identity. Added 22 ordinary JVM tests, including 1,000 deterministic diff replay scenarios, stale/build-failure cases, real format-1 upgrades and interrupted-installation recovery. JVM suites pass (desktop: 1,550 tests; shared: 900, with normal fixture-dependent skips). The packaged-Asar update case preserves edited output through symbol migration, custom modules, disabled state and cold headered builds. The real-ROM v1-to-v2 update preserves the complete compiled output with a native Zoomer HP edit and the actual authored Objectives module. `verifyAsmEnrichment` passes five private source/ROM cases and four packaged-compiler cases. Sandbox files and the asset manifest remain unchanged; upgrades require explicit user confirmation. |
| 2026-10-18 | Added the first shared crawler AI enrichment pass | Recipe `super-metroid-ntsc-2` adds 18 guarded comment blocks covering the regular Zoomer's header, initialisation, script-driven dispatch, signed movement scratch, inside/outside corners, falling and slope adjustment. All existing crawler names, upstream comments, instructions and asset extraction ranges are preserved. First-level local anchors require a unique global parent and matching block-local instruction; empty blocks, inline-code guards, ambiguous declarations and duplicate alias locations fail closed. Ten new ordinary JVM regressions pass. The complete JVM suites pass (desktop: 1,528 tests; shared: 900, with normal fixture-dependent skips). `verifyAsmEnrichment` passes all four source/ROM cases and three packaged-compiler cases, including exact original-line preservation, compiled orientation/animation tables and state-transition contracts, full ROM/symbol/reference parity, native bindings and authored Objectives/Fast Doors modules. The 163-entry native catalog also verifies. Generated annotated-bank previews and `docs/asm/crawler_enrichment.md` provide a reading route without replacing any existing project's frozen baseline. No new emulator-backed behavioral claims are made. |
| 2026-10-18 | Hardened frozen ASM identities, shared bindings and enrichment validation | Shared lexical boundaries and strict unique resolution protect span edits, literals and quoted whitespace. A single captured source image supplies indexing, transformation, native-identity selection and provenance hashes while preserving progressive startup. Enemy/boss identities now use 163 compiler-backed native headers and their 29 generated members rather than address comments; format-2 manifests freeze those facts, and old manifest identities survive serializer-default additions. Numerical, hazard, beam, enemy/boss and Fast Doors adapters share baseline spellings; new Objectives/Fast Doors templates bind once without rewriting authored modules. Missing authored baselines cannot be silently reseeded by repair. Added 27 ordinary JVM regressions plus two Asar integration cases. Standard JVM suites pass; `verifyAsmEnrichment` passes all four private source/ROM cases and three packaged-Asar cases. The public ROM-free case covers two naming baselines, new modules, cache reconstruction, source edits and cold headered builds; the private case compares real Objectives/Fast Doors output byte-for-byte across both baselines. The revision-addressed native catalog is reproducibly checked by `parity/native_symbol_manifest.py`. Shipped enrichment rules and the Sandbox's authored modules/overrides remain unchanged. |
| 2026-10-18 | Froze project-owned augmented ASM baselines with guarded documentation and symbol renames | New projects retain the exact augmented source archive, upstream/file hashes, asset ranges, rename mappings and original-line correspondence under authored `asm/base/`. Cache repair preserves that baseline, bank overrides, custom modules, order and enablement instead of replaying a newer app recipe. Seven plain game-code explanations and the checked `SpeedBoostTimerReloadTable` rename leave clean projects unmodified. Unit tests cover address-less anchors, simultaneous/cross-bank/nested renames, collision rejection, snapshot integrity and future-app repair. Standard JVM suites pass. The three-case full-source gate verifies identical complete ROM bytes, every compiled symbol and reference edge, plus native field ownership for both the bundled recipe and a cross-bank scratch/parent rename stress case; both packaged-Asar smoke cases pass. Five targeted isolated Asar integration cases pass for Short Charge relocation, Fast Doors, native settings with cold/headered toggles, cloned-room/native-source coexistence and mixed asset/room/patch ownership. The integration worker uses 2 GiB after the native-settings stress case exhausted 1 GiB. |
| 2026-10-12 | Added the first typed PLM source tables and symbolic room-state references | Existing-state PLM edits emit named six-byte-entry tables and symbolic state pointers while preserving the shared allocator and exact-output oracle. Complete resource ownership, bank/size/terminator checks, and explicit data primitives guard the format. Tests now use isolated projects with explicit ROM/source fixtures rather than the mutable Sandbox; the strict `:desktopApp:asmBuildIntegrationTest` covers growth, copy-on-write, shrinkage, empty lists, mixed backends, and cache/report restoration. A Nintendo-data-free packaged-Asar smoke case relocates a synthetic table and verifies both symbolic pointers, through the existing macOS/Windows/Linux CI task. Generated source is retained in the ignored per-project build directory. Engine-format extensions are documented as coordinated reader/codec changes, not something labels or successful assembly validate automatically. |
| 2026-10-11 | Added the first variable-sized room source backend | In ASM mode, an existing room's complete validated write graph—including compressed layouts, allocator-owned payloads, and pointer updates—is now converted atomically into temporary generated ASM and assembled before the final export. The post-compile room exporter is skipped only when every room write graduated; new project-created rooms retain the proven ROM backend until stable source IDs exist. A real Landing Site edit compiles through the pinned project workspace, reparses with the intended tile value, and produces the same semantic ROM as the established exporter. The parity hash excludes only Asar's four derived SNES checksum/complement bytes and reports exact byte locations for any other mismatch. Focused tests cover deduped allocation claims, all-or-nothing fallback, compiler ownership exclusion, checksum canonicalization, and the end-to-end source build. |
| 2026-10-10 | Added native Library tables and consolidated emulator build feedback | The ASM Library now renders selectable, theme/font-aware tables and includes one Quick-reference page for equivalent decimal/Asar-hex/Asar-binary values, byte/word/long ranges, NVMXDIZC flags, matching call/return forms, and all native/emulation vectors from Super Metroid's bank-`$80` header. Structural tests require equal header/row/weight dimensions and pin `$80:FFEA` to native NMI plus `$80:FFFC` to emulation RESET/Boot. During Run, the emulator shows one centered build status with a spinner instead of repeating the same compiler phase in the placeholder and a second top overlay. |
| 2026-10-10 | Promoted ASM Build and emulator Run to explicit project-wide commands | Per-pane Build controls were removed because both split views edit one project build graph. Project ASM now exposes one global **Build/Build*** beside always-available **Run** and **EMU**: Run saves source/project state, follows the validated cached export path, opens the emulator, and plays; EMU only toggles the window. The obsolete auto-play-on-open setting no longer changes EMU semantics, while the emulator window retains its manual Play control. Cmd/Ctrl+B and Cmd/Ctrl+R invoke the same global actions from editable source. |
| 2026-10-10 | Added a synchronized two-column ASM editor with bounded Undo/Redo | Banks, sections, search results, and non-module source files can open in a resizable split while each pane retains its own caret, scroll position, reference context, and Back/Forward history. Both panes address one file-keyed document buffer, including when the same bank is open twice. Undo/Redo stores at most 250 compact text deltas per file rather than whole large-bank snapshots; state regressions cover pane isolation, shared documents, history, insertion/deletion/replacement round trips, and dirty-state restoration. The prominent Revert/Restore controls were replaced by Save/Build plus a source settings cog containing discard-to-save and confirmed pristine-source recovery. |
| 2026-10-10 | Closed source-wide ASM definition-navigation gaps and made symbol coverage a strict parity check | The parser now models arbitrary Asar dotted-label depth, flattened ancestor-relative aliases, bare local declarations, and colonless struct fields. Indexed struct-array expressions such as `Enemy[1].properties` resolve as their canonical field while remaining one selectable token. The new `asmSymbolCoverageTest` compares 20,000+ navigable references against the rebuilt WLA oracle and currently reports zero unresolved definitions; focused parser, completion, usage, and editor-token regressions cover each syntax family. |
| 2026-10-10 | Indexed Asar's cross-scope `Parent_Local` label form | Ordinary `.Local:` declarations now retain their in-scope dotted identity and also expose the WLA symbol name Asar emits, such as `DebugConst_DisableAudio` for `.DisableAudio:` beneath `DebugConst:`. Definition navigation, syntax affordances, completion, and Find Usages can therefore resolve cross-scope references that previously appeared only as search text. A parser regression proves the alias resolves across files and owns its usage. |
| 2026-10-10 | Prevented intermittent first middle-click loss in editable ASM source | Same-page history navigation no longer clears the measured text layout merely because the navigation serial changed. A definition gesture arriving during a real source/page layout refresh is retained and replayed against the matching text layout, removing the focus/right-click initialization dependency while preserving the existing middle-click and Cmd/Ctrl-click resolver. |
| 2026-10-10 | Consolidated the ASM source chrome and moved destructive module actions behind settings | Project source uses one gray header for navigation, source/module identity, Save, and settings; the redundant shortcut-help row is gone and project-wide Build now lives in the application toolbar. Delete module moved into the settings dialog and retains its second destructive confirmation. Address, PC offset, line count, and build state occupy the otherwise-empty global bottom-right status area, with a state regression proving source-only visibility. |
| 2026-10-10 | Made ASM link affordances and history navigation IDE-like | Navigable source tokens now keep their semantic syntax color without persistent underline noise and switch to a hand cursor only on hover in both editable and selectable source. Middle-click recognition now uses Compose's live tertiary-button state plus the native button mask, and explicitly establishes editor focus before navigation, covering desktop events that report `NOBUTTON`. Cmd/Ctrl+Left and Cmd/Ctrl+Right navigate ASM Back/Forward in editable source and every read-only ASM pane. A regression covers tertiary-button detection when the native button value is absent. |
| 2026-10-10 | Standardized ASM commands and made Find Usages visibly in-place | Editable source now uses Cmd on macOS and Ctrl on Windows/Linux with D=definition, U=usages, Tab=completion, B=Build, and R=validated emulator Run; native X/C/V/A editing remains intact and the themed context menu shows the same bindings. Find Usages keeps the invocation row visible and immediately expands its result list. Caret-only clicks no longer mutate workspace navigation, clear reference results, rerun source analysis, or provoke paged-source positioning. State regressions cover in-place usage expansion and repeatable emulator run requests. |
| 2026-10-10 | Consolidated project-module metadata and enablement UX | A single editor-bar settings cog edits both the normalized module filename and a 240-character description stored as an Asar-safe, source-controlled comment. Settings updates preserve authored source, explicit module order, and disabled state while reparsing the sidebar/header immediately. The duplicate editor-bar Enable/Disable action is removed; the sidebar ON/OFF toggle is authoritative. Repository and state tests cover creation, multiline-description normalization, rename, source preservation, disabled-manifest migration, and deletion. |
| 2026-10-10 | Added macro-aware ASM source intelligence and live Problems feedback | The source index now records Asar macro definitions, parameter signatures, variadic status, locations, and call sites. Completion suggests only active macros and labels, inserts macro parentheses, shows signatures, preserves `%` tokens, and definition navigation works from editable and reference source. Macro definitions expose the normal usage count/list/cycle through Cmd/Ctrl+U and context-menu access. A caret-adjacent signature tracks the active macro argument through nested expressions and quoted commas. Middle-click navigation is handled from the reliable press event and remains available in selectable reference source. A conservative debounced linter checks oversized data literals plus complete macro existence/arity, ignores incomplete calls during typing, replaces stale diagnostics for dirty source, and drives the existing Problems panel and exact red/yellow source rows before a full build. Synthetic completion/navigation/linter tests and the pinned Super Metroid source audit cover the behavior. |
| 2026-10-10 | Restored editable-source references and added scope-aware completion plus an opt-in starter module | Editable project source again exposes semantic/editor links and definition usage bars, distinguishes indexed symbols through syntax color, and supports middle-click, Cmd/Ctrl-click, and Cmd/Ctrl+D navigation. A bounded completion popup uses the existing saved source index for all 92 opcodes, Asar directives, globals, defines, and only in-scope local labels without reparsing a bank per keystroke. New workspaces include the complete Objectives pause-screen example disabled, preserving byte-identical clean builds until explicitly enabled. |
| 2026-10-09 | Made the Project ASM compiler a self-contained cross-platform release toolchain | Each packaging runner builds exact Asar 1.81 revision `a8538ca`, bundles the native executable plus SHA-256 manifest and GPLv3 license/notice in the platform app resources, and makes `prepareAppResources` depend on that payload. `AsmToolchain` verifies package integrity, installs the read-only bundled binary into a versioned per-platform user path, repairs POSIX execute permission, verifies the version banner, and retains explicit/developer fallbacks. The ROM-free `:desktopApp:asarToolchainSmokeTest` resolves through the packaged layout, verifies byte identity after installation, assembles a synthetic LoROM, checks emitted bytes, and requires WLA symbols; the macOS, Windows, and Linux release jobs run it before ordinary tests and installer creation. |
| 2026-10-07 | Proved pause-map tilemaps, reveal masks, and map-station ownership | `parityMinimap` pins all seven bank-`$B5` maps / 14,336 words, seven unique bank-`$82` `MapData` masks plus the debug Tourian alias, 911 set reveal cells, five vanilla map-station PLMs, 256 source-owned 4bpp graphics tiles, and seven direct engine consumers. The audit corrected SMEDIT's flat LSB-first reveal-mask interpretation to the engine's two-page MSB-first layout, made both readers/writers follow the runtime pointer tables, restored the full three-bit palette plus priority semantics, and replaced the stale `$D3200` 2bpp graphics assumption with `$B6:8000` 4bpp ownership. Exact no-op writes cover every cell. Room creation/movement/validation now excludes the hidden padding row that the engine's explored-map calculation cannot safely address. |
| 2026-10-07 | Proved mixed load-station ownership and protected special slots | `parityLoadStations` pins all eight bank-`$80` lists / 151 entries / 2,114 bytes, every runtime spawn field, 19 normal save PLMs, and nine direct engine consumers. It separates the 48 save-addressable slots from elevators, Ceres sequences, debug destinations, and the gunship landing record. The audit fixed Debug's missing seventeenth parsed entry and prevents automatic allocation, validation, or export from overwriting a nonzero record owned by another room—especially Crateria slot 0, which belongs to Landing Site/the gunship without a normal save PLM. |
| 2026-10-06 | Proved the complete background command and embedded-L2 graph | `parityBackgrounds` inventories all 79 named bank-`$8F` programs (68 active + 11 unused), 305 commands, 200 state associations, 70 compressed background assets, and 14 door-dependent transfers. The production parser now covers all eight command forms and reconstructs normal 32×32/64×32 plus Kraid 64×64 VRAM screen blocks without truncating the six wide backgrounds. Embedded Layer 2 is detected from actual level payloads rather than incorrectly treating nonzero motion factors as a separate-background signal; all 124 active embedded-L2 states, including parallax rooms such as Dachora, remain editable. Runtime-generated WRAM sources fail closed, and door-dependent previews select a deterministic variant until incoming-door preview context is added. |
| 2026-10-06 | Proved the complete runtime scroll mutation graph | `parityScrollRuntime` pins load precedence, 231 generic scroll triggers / 173 command streams / 285 writes, 371 extension records, 75 active door writer routines / 87 associations, and all 103 routines / 191 direct `Scrolls` stores across load, PLM, door, FX, enemy, and demo code. Production now follows mixed-direction extension chains, reducing 23 false orphan warnings to the one source-owned East Pants record. Door ASM analysis retains repeated stores and expands 16-bit stores, resize remapping refuses mixed behavior, and generated arrival routines now use the engine-required `RTS` rather than `RTL`. The room scroll grid separately marks orange touch-trigger outcomes and cyan incoming Door ASM initialization so load-time and gameplay-time mutations are not conflated. |
| 2026-10-06 | Proved the complete vanilla room/state/resource graph | `parityRooms` now pins all 263 room headers, 61 conditional selectors, 324 states, and 250 source level streams (246 active + four unused) through exact source expressions, rebuilt-ROM bytes, independent LZ5/layout semantics, and production parsers. It also proves all distinct PLM/enemy/GFX/FX/static-scroll/door resources, exposes Bowling Alley and Double Chamber's intentional payload over-allocation, and guards export with byte-exact empty/no-op checks plus a 587-byte whole-catalog header/state mutation allowlist. No-op guards now prevent unnecessary level, PLM, enemy, FX, scroll, and door rewrites/relocations. The audit fixed a real `$FFFF` no-FX parser overread and normalizes Double Chamber's intentional scroll-table overread to the engine's green semantics; dynamic scroll mutations remain the emulator-backed follow-up. |
| 2026-10-06 | Guarded custom-item patch dependencies and reproduced Community Samus startup | An emulator-backed A/B trace isolated a new-game freeze at game state `$1F` to Landing Site's placed Spider Ball PLM `$F200` while both owning Spider Ball variants were disabled—not to the community Samus injector. Removing only the orphan PLM or enabling Hold Aim Down advances normally into gameplay; Community Samus + Spider Ball also boots together through the adaptive compatibility path. Patch toggles now retain the final required owner, export preflight blocks already-invalid projects with a precise repair message, and validator/export regressions cover disabled, enabled, and removed placements. |
| 2026-10-06 | Completed guarded ROM-ready catalog injection | Each compatible catalog project embeds its original PNG plus a revision-pinned Map Randomizer IPS, hashes, exact clean-base identity, and 4 MiB target. Export stages only bytes that differ from the clean base through `RomWritePlan`; untouched gaps and unchanged IPS padding remain available to compatible hacks, while wrong bases, corruption, and real conflicts still fail. The project exporter understands SpriteSomething's zero-filled `$E0–$FF` expansion banks, and its adaptive Spider Ball path keeps catalog morph art while preserving Spider movement/input behavior. `:desktopApp:communitySamusRomTest` proves Vanilla, Invisible, Outline, and Zero Mission outputs byte-for-byte against independent pinned application and hard-coded output hashes. Local PNGs remain clearly source-only. |
| 2026-10-06 | Completed project-owned community Samus sources and the downloadable catalog | The catalog resolves MapRandoSprites to an exact revision, searches all 126 manifest entries by name/artist/category, downloads only selected sheets, validates before atomic caching, and falls back offline. **Use in Project** embeds the original PNG, format ID, SHA-256, attribution, and catalog provenance; source export is byte-identical and **Restore Base ROM Samus** removes only that layer. This source milestone preceded the guarded catalog injector recorded above. |
| 2026-10-05 | Completed read-only community Samus validation and preview | The bundled SpriteSomething schema defines 52 rows / 637 named regions / 570 DMA entries. `:shared:communitySamusTest` provisions four hash-pinned MapRandoSprites sheets—including TarThoron's Invisible Samus—and compares every decoded region with the independent upstream extractor. The Samus workspace adds guided file validation, catalog metadata, searchable groups, region/palette previews, and transparent-region signals without mutating project or ROM data. |
| 2026-10-05 | Proved the vanilla Samus pose/DMA/spritemap graph | `paritySamus` pins 253 poses / 1,982 frame occurrences, 127 delay streams, all 435 DMA assets, 422 spritemaps, and three normal suit palettes. The production decoder matches every frame's geometry and reconstructed VRAM; the old 418-asset count and inferred frame-boundary scan were corrected. |
| 2026-10-02 | Established exact source oracle | Asar build produced a byte-identical ROM with the hashes above. |
| 2026-10-02 | Inventoried extracted assets | 1,130 `.bin` files; the later DMA ownership pass proved 435 Samus tile payloads (the initial 418 filename-prefix count was incomplete), plus 246 level-data streams, 197 tile payloads, and 70 backgrounds. The initial 64 animated-tile count was likewise corrected to 68. |
| 2026-10-02 | Ran focused SMEDIT baseline | 114 tests, 0 failures across selected room/graphics/sprite/Samus suites. |
| 2026-10-02 | Found Phantoon legacy range mismatch | SMEDIT `$B7:970F/$B7:9808` falls inside exact `Tiles_MotherBrainLegs`; exact Phantoon tiles are `$AC:AA00`. |
| 2026-10-02 | Found Kraid legacy range mismatch | SMEDIT `$B9:FA38` is exact `Background_Brinstar_1A_Kraid_Upper`, not pixel graphics. |
| 2026-10-02 | Corrected Kraid tileset identity | Exact `RoomState_Kraid_0/1` uses tileset `$1A` (decimal 26); SMEDIT UI/comments and its special-case constant incorrectly said decimal 27. |
| 2026-10-02 | Found canonical documentation drift | Exact source bank/ID ownership disagrees with the current boss reference tables. |
| 2026-10-02 | Quarantined disproved boss sprite exports | Removed the dangerous loader/writer paths, added validator/export blockers and regression tests, disabled affected pixel-editing surfaces, and retained reset controls for old project data. Phantoon Components remains editable through its separate tileset-backed path; 86 focused tests pass. |
| 2026-10-02 | Added portable parity fixtures | Added the pinned `parity/` workspace, ignored managed clone, exact ROM hash check, strict `parityCheck`, and one test-only fixture helper across JVM modules. A 107-test configured-fixture run passed; without the ROM, legacy ROM-backed cases report skipped instead of passing. |
| 2026-10-02 | Automated the exact reference build | `parityBuildReference` provisions pinned Asar 1.81 source, extracts private assets into the ignored checkout, emits `SM.sfc` and `symbols.sym`, and fails unless the ROM is byte-identical. |
| 2026-10-02 | Added the source-symbol catalog | A strict WLA parser exports 64,992 named labels; seed parity assertions tie tileset, boss, and Samus constants directly to exact source symbols. |
| 2026-10-02 | Added the extracted-asset manifest | All 1,130 active NTSC `incbin` files now have source labels, exact ROM ranges, sizes, aliases, and hashes; all match the rebuilt ROM. The report also records 17 PAL-only declarations and 55 advisory source-comment size mismatches. |
| 2026-10-02 | Added the unified foundation report | `parityReport` executes the strict build/catalog/manifest/tagged-test chain and writes ignored JSON plus Markdown with exact identity and pass/partial/mismatch/uncovered counts. |
| 2026-10-03 | Proved LZ5 decode/recompression parity | An independent `$80:B119` model classified 421 exact streams (417 active, 4 unused). SMEDIT matches every decoded size/hash and every payload survives re-encoding; strict malformed-input and 64 KiB destination checks replaced two permissive duplicate decoders. |
| 2026-10-03 | Proved all tileset pointer triples | A source-derived manifest maps 87 pointer fields across 29 tilesets to 55 named assets (14 tables, 16 graphics, 25 palettes), verifies the secondary pointer table, and records 20 intentional alias groups. Clean-ROM/catalog pointers and all decoded hashes match. |
| 2026-10-03 | Proved CRE ownership and consumers | CRE graphics are 8,349 compressed / 12,288 decoded bytes and end exactly at the 1,431 compressed / 2,048 decoded-byte CRE tile table. Runtime boundaries, all 1,024 CRE subtile references, and both graphics plus both table consumer routines are asserted. This also corrected the old documentation's reversed metatile-table order. |
| 2026-10-03 | Proved tile pixels and metatile semantics | An independent source oracle now covers 10,944 4bpp tiles, 256 Layer-3 2bpp tiles, and 45,056 metatile words. It proved the two global split-plane Ceres payloads, corrected the unused legacy 2bpp/4bpp decoder, distinguished the normal 576-tile source payload from its 640-tile runtime capacity, and caught Kraid's CRE-table ownership independently of its graphics overlay. |
| 2026-10-03 | Proved animated-tile ownership and DMA | Source/ROM graph traversal covers 68 raw payloads, 94 reachable timed frame instructions, 20 object definitions, all 64 area/FX-bit mappings, and all 15 spawn/handler/DMA call sites. Sixty-five payloads are referenced; three explicitly unused `X` ranges are orphaned. The proof corrected the old 64-file prefix count, which omitted four `UNUSED_AnimatedTiles_CrateriaLava_*` files. |
| 2026-10-04 | Proved item-PLM graphics and slot ownership | All 17 contiguous bank-$89 payloads decode to 136 standard-4bpp tiles / 34 frames. The 51 visible/Chozo/shot-block source PLM IDs match `RomParser.ITEM_DEFS`; all source pointers, palette bytes, four wrapping VRAM/metatile slots, eight draw pointers, and the interpreter call are asserted. This establishes the fifth-item visual-overwrite boundary without confusing pickup images with OAM sprites. |
| 2026-10-04 | Proved every enemy species header and raw graphics range | All 164 bank-$A0 headers / 4,756 source macro fields now match rebuilt-ROM bytes and SMEDIT's full 64-byte parser. All 155 nonempty `GRAPHADR` associations decode byte/pixel-exactly and resolve through 168 contiguous segments into 99 named assets. The manifest makes 25 shared starts, nine overlap pairs, six cross-asset transfers, and six bit-15 alternate-layout headers explicit; it also removed eight catalog IDs that landed mid-header. |
| 2026-10-04 | Proved every named enemy OAM structure | A source-derived manifest and production-parser tests now cover 2,312 standard spritemaps / 14,400 entries, 811 extended spritemaps / 1,984 child associations, and 99 extended tilemaps / 2,763 words. The proof fixed valid zero-entry “nothing” spritemaps and the engine's low-byte-only extended child count (`$1001` Ceres steam), preserves OAM priority, recognizes source naming variants including eight one-off Zebetite labels, and explicitly excludes one source-declared Torizo orphan entry whose count is missing. |
| 2026-10-04 | Measured every named enemy instruction list | The source manifest covers 1,139 lists / 7,820 records: 4,573 timed frames and 3,247 handler occurrences at 502 unique addresses. It pins exact operand widths and conservative control-flow classes, explicitly excludes 21 similarly named lists/routines owned by other interpreters, and validates the report against SMEDIT's generic preview fallback. That scanner recovers only 2,543 of 4,395 renderable source frames, misses 1,852 across 465 lists, and can walk into adjacent named blocks; its explicit miss inventory became the baseline for the bounded P1.5 interpreter. |
| 2026-10-04 | Proved three ordinary-enemy vertical slices | Zoomer, Sidehopper, and the grey walking Space Pirate now have source-backed header, GRAPHADR, palette, entry-list, handler path, timed-frame, standard/extended OAM, geometry, render, and species-animation checks. The bounded interpreter preserves 17 frame occurrences / 15 unique spritemaps and eight handler occurrences, follows fallthrough and loops, stops at sleep, retains repeated poses, and fails explicitly on unknown handlers. This fixed Sidehopper's zero-frame preview and a test that had mislabeled stone Zoomer `$DD3F` as Sidehopper instead of using `$D93F`. |
| 2026-10-04 | Classified every source enemy species | A production-path ledger now covers all 164 source headers: 126 assembled, 14 tile-sheet-only, 14 composite, two nonvisual, and eight failed; 140 have a real assembled preview. It reports source/catalog membership, GRAPHADR/palette availability, preview path, frame count, and an explicit reason per species. The audit also fixed Botwoon routing so the editor uses its 14-part composite pose instead of the generic head-only OAM path. |
| 2026-10-04 | Resolved all zero-transfer visual species | Source-backed runtime ownership recovered Elevator, Ceres Steam, Zebetite, cutscene Baby Metroid, Mother Brain tubes, and the three non-owner corpse species. All eight now render 19 visible timed frames from exact lists/assets/palettes while their shared/global graphics remain read-only. Palette ownership is independent: five retain editable header palettes, two use read-only global rows, and Zebetite uses the read-only Rinka row loaded by Mother Brain's enemy set. The complete ledger moves to 134 assembled / 14 tile-sheet-only / 14 composite / two nonvisual / zero failed, with 148 assembled previews. |
| 2026-10-04 | Proved Kraid's complete graphics recipe | The dedicated manifest pins tileset `$1A`'s complete 32 KiB no-CRE edit unit, three compressed BG2 maps and their active/unreferenced consumers, four stored 32×12 head maps and the interpreter's 32×11 DMA boundary, 21 custom frame occurrences, eight mouth hitboxes, 21 palette states, and eight headers sharing `$AB:CC00`. Production now composes all four 512×512 live BG2 views pixel-exactly and persists head edits through the normal tileset relocation path. Source entity names replace the former belly-spike/flying-claw guesses. |
| 2026-10-04 | Proved Phantoon's complete graphics recipe | The dedicated manifest pins all four enemy slots (body, eye, tentacles, mouth), 22 active BG2 tilemaps / 240 words, 22 extended spritemaps, 19 instruction lists / 27 frame occurrences, three hitbox sets, the raw `$AC:AA00` OBJ payload, tileset `$05` BG ownership, and all eight health palettes. Production now renders all 22 components, nine gaze compositions, and five bounded part animations / 13 full-body frame occurrences. It also corrected the editor from the unused `$A7:CA21` palette clone to active full-health `$A7:CC21`, replaces the stale flame-size species names, and keeps placement data read-only while pixel edits use `varGfx["5"]`. |
| 2026-10-04 | Proved Draygon's complete four-slot graphics recipe | The dedicated manifest pins body/eye/tail/arms (`$DE3F/$DE7F/$DEBF/$DEFF`), tileset `$1C` room BG ownership, the separate `$B0:C800` OBJ payload, 94 standard OAM maps / 632 entries, 103 extended maps, 48 BG2 maps / 980 words, 57 active lists, five source-declared unused lists, 47 hitboxes, six full palettes, and the eight-row health table. Production renders ten complete poses and all 39 frame-bearing lists / 250 full-composition frame occurrences with deterministic hashes. The editor now exposes guided composition, animation, palette, and source-owner views while leaving ambiguous flattened placement/pixel editing read-only. |
| 2026-10-04 | Proved Mother Brain's split phase-1/2 graphics recipe | The dedicated manifest pins head/body `$EC3F/$EC7F`, tileset `$0E`, four physical pixel owners, 26 head maps / 189 OAM entries, 16 active extended body maps / 145 children, six BG2 maps / 290 words, and 49 active body/head lists / 243 timed frames. Production assembles torso, limbs, five neck segments, and independent head; exposes four health and all ten correctly split rainbow main/back-leg palette stages; and hashes every curated composition and animation. Phase-1 room machinery and remaining HDMA/projectile effects stay explicitly outside the sprite canvas. |
| 2026-10-05 | Proved and consolidated Ridley's shared encounter renderer | Ceres `$E13F` and Norfair `$E17F` now share one top-level workspace while remaining distinct ROM headers. The manifest pins five contiguous base assets / `$2000` bytes, the `$0400`-byte low-page forward/explosion asset and `$E001` enemy-set placement, six ribs/claws DMA assets, 11 extended body maps / 41 children, 17 body-child maps / 164 entries, 12 wing maps / 56 entries, 19 tail maps, four palette stages, and eight encounter lists / 34 timed frames. Production hashes all complete compositions and 11 curated animations, including Ceres lunge, the correct forward turn, and baby-Metroid retrieval. |
| 2026-10-05 | Proved Crocomire's living, melting, and skeleton renderer | The dedicated manifest pins body/tongue `$DDBF/$DDFF`, tileset `$1B`, the editable `$2600`-byte living OBJ owner, two `$0C00` melting overlays, six `$0200` skeleton DMA chunks, 74 standard maps / 683 entries, 94 extended maps / 463 children, 11 BG2 maps / 606 words, six palette rows, and 36 active lists / 233 timed frames. Production renders 20 guided animations / 218 frames plus complete compositions and components with deterministic hashes while preserving the room-BG, body, melting, and skeleton ownership boundaries. The audit also replaced a stale mini-boss table that had mislabeled ordinary `$A2` species `$CEFF..D23F` as Spore Spawn, Botwoon, Crocomire, and Torizo. |
| 2026-10-05 | Proved Spore Spawn's cross-bank body and stalk renderer | The dedicated manifest pins body/stalk headers `$DF3F/$DF7F`, their shared `$AC:9C00` / `$0E00`-byte pixel owner, 22 standard maps / 365 entries, 12 active plus seven unused extended body maps, seven bank-`$8D` projectile maps, 27 sprite/room palette rows, and nine active lists / 41 timed frames. Production composes all four bank-`$86` stalk projectiles with the body using the exact `$A5:EC49` quarter/half/three-quarter interpolation, exposes six body animations plus spawner/spore sequences, and preserves one safe editable source. |
| 2026-10-05 | Proved Botwoon's position-history body renderer | The dedicated manifest pins header `$F293`, the shared `$B7:E300` / `$1800`-byte head/body/tail/spit owner, 30 active plus ten unused head maps, 46 active plus 52 unused projectile maps, 26 active plus five unused head lists, 18 active projectile lists, nine runtime tables/routines, and nine palette rows. Production assembles the head with twelve independently oriented body projectiles and one tail from the source's circular-history cadence, preserves the independent four-phase body loop through spits, exposes 17 guided animations / 87 frames, and corrects the former 16-pixel static preview spacing to the source-derived 12 pixels. |
| 2026-10-05 | Proved and consolidated the Bomb/Golden Torizo renderer | One Torizo workspace now represents the real `$EEFF/$EF7F` encounters while keeping `$EF3F/$EFBF` as their actual projectile drop records. The manifest pins four pixel owners / 12,288 bytes, 106 active full-body maps, 91 body-child maps, 70 active plus four unused bank-`$8D` projectile/effect maps, 112 active body lists / 564 timed frames, 50 bank-`$86` projectile instruction symbols, 16 runtime tile transfers, and 26 palette rows. Production preserves both physical OBJ pages, applies eye/damage/egg overlays per state, exposes all eight Golden health pairs, and hashes 206 body plus 30 projectile guided frames while allowing edits only to the shared `$AF:C200` base. |
| 2026-10-05 | Proved the normal Metroid's three-owner renderer | The dedicated manifest pins `$DD7F`, its shared `$AE:9000` / `$1000`-byte pixel owner, four enemy-inside maps, three shell maps, 24 electricity maps, two enemy lists, and four independent bank-`$B4` companion tracks / 124 frame occurrences / 270 ticks. Production synchronizes all three layers, preserves transparent draw intervals, and proves that the lists labelled unused objects `$33/$35` are runtime-active fallthrough continuations of live objects `$32/$34`; the `$35` continuation supplies the previously omitted third shell map. |
| 2026-10-05 | Added exact Puyo, Owtch, and Choot source routes | These three ordinary enemies were tile-sheet-only because init AI selects their lists through helpers/state logic outside the conservative scanner. The new manifest pins three owners / 2,560 bytes, 15 OAM maps / 32 entries, 15 lists / 28 source frames, three palettes, and ten compact actions / 33 guided frames. Production preserves Puyo's AI-stepped sleeping hop poses, Owtch's setup-list fallthrough, and Choot's separate idle/jump/fall states; strict component and animation hashes move the ledger to 137 assembled / 11 tile-sheet-only and 151 previewable species. |
| 2026-10-05 | Corrected false Puyo and added Sbug/roach directions | `$E1BF` was a stale name-table error: it is Ridley's internal explosion/forward-turn payload and is now consolidated under Ridley rather than shown as a second Puyo. Actual Puyo remains `$CFBF`. The `$D87F/$D8BF` headers are source Sbug/roach variants, not Reo; they now share all eight exact four-frame direction loops. The helper-routed manifest grows to five headers, four unique owners / 3,072 bytes, 39 OAM maps / 56 entries, 23 lists / 60 source frames, and 18 actions / 65 guided frames, moving the ledger to 139 assembled / nine tile-sheet-only and 153 previewable species. |
| 2026-10-05 | Consolidated and source-routed the Evir family | Evir `$E63F` and its internal projectile `$E67F` share one pixel/palette owner but retain distinct runtime headers. The standalone “Zero” mislabel was removed; Evir now exposes exact left/right body and arms loops plus the normal projectile pose under one editor entry. All 24 maps / 161 entries and seven lists / 49 source frame occurrences are pinned, growing E-11 to seven headers, 23 actions / 112 guided frames and E-08 to 141 assembled / seven tile-sheet-only / 155 previewable species. |
| 2026-10-05 | Closed the all-species tile-only gap | Magdollite gained 11 source actions across its three slots, Beetom gained eight directional/action routes, and both Sidehopper corpse headers gained four shared behavior routes over their exact two-owner runtime OBJ layout. Kzan bottom and the Tourian soul header are now proved non-drawing helpers, while Ridley's explosion payload is assigned to the consolidated Ridley renderer. E-11 reaches 11 headers / 46 actions / 196 guided frames; E-08 reaches 145 assembled / zero tile-sheet-only / 15 composite / four nonvisual / zero failed, with 159 previewable species. This also corrected stale stats IDs for green Kihunter, Beetom, and Magdollite. |
| 2026-10-05 | Consolidated and source-routed Kihunter | Green/red/gold Kihunter now expose 13 exact body/wing actions per color from 41 maps / 300 OAM entries and 13 lists / 59 source frame occurrences. The three `$0200` wing-transfer headers remain runtime companions but no longer appear as disconnected standalone characters; wing actions synchronize and composite against the matching body in runtime OAM order. Large ordinary tile sheets no longer trigger the bank-wide boss-pose scanner, removing bogus Body Pose panels for Kihunter and the Sidehopper corpse. E-11 reaches 14 routed headers / 59 actions / 255 guided frames. |

### Generated-source browser checks (2026-10-12)

The generated-room browser is tested independently of editable source: emitted
PLM labels retain their room/source-state identity, raw overlays never invent an
owner, navigation restores the previous source location and unsaved buffer, and
generated text cannot enter the source edit index. Artifact tests cover stale
diagnostics versus historical snapshots, failures, empty builds and project
isolation. The real-ROM build matrix also checks the browsable source and cached
artifact restoration. Post-Asar planning/export failures retain their actual
message in the build drawer; line-specific Asar errors keep their source links.
These checks do not prove that an arbitrary custom engine understands the
vanilla records or that a successfully assembled ROM behaves correctly at runtime.

## Deliberately deferred

- Replacing SMEDIT's ROM-patch architecture with assembly builds.
- Writing assembly source directly from the normal ROM editor.
- Treating the disassembly's labels as stable project-file identifiers.
- Claiming arbitrary hacks are supported because vanilla data passes.
- Bulk-fixing every diagnostic test before the first reusable oracle tools exist.

The intended loop is: pick one row, gather exact source evidence, add a failing parity
test, correct the implementation, verify export/runtime behavior, update permanent
docs, and check the row. This keeps the gold mine useful without turning it into one
giant rewrite.
