# Roadmap

**See also:** `smile_parity.md` for complete SMILE vs SMEDIT feature comparison.
**See also:** `plan.md` for detailed implementation notes per feature.
**See also:** `room_model.md` for the current state model and delivery chunks, and
`project_format.md` for the native `.smedit` boundary.
Updated 2026-12-16

---

## Completed ✅

### Core Editors
- Boss Stats Editor — 6 bosses + 7 mini-bosses, per-attack damage fields
- Enemy Stats Editor — 60+ species, HP + contact damage, AI pointers, GFX/layer priority
- Enemy Vulnerability Editor — 22 weapon slots per species
- Enemy Drop Rate Editor — 6 fields per species
- Samus Physics Editor — 17 verified fields (jump, gravity, running, air control)
- Environmental Damage Editor — Heated-room, lava, and acid base rates with native suit behavior
- Palette Editor — HSV/RGB picker, 8x16 grid, import/export .pal
- Beam Damage Editor — Per-beam damage values
- Boss Defeated Flags — GUI toggles with ASM hook generation
- Phantoon Behavior Editor — 30+ parameters (timers, movement, flames)

### Room Editing
- [Explain this build](explain_build.md) — Compare tiles, doors, PLMs, enemies and FX across the working project, saved files and last desktop build. Room Info and the assistant share the same inspection code.
- [Arrival preview](explain_build.md#preview-an-arrival) — Open a connection in Doors or pick an entrance in the simulator. Compare the state, FX type and scroll grid with a [sampled in-app transition](explain_build.md#compare-a-live-arrival).
- [Allocation diagnostics](../rom/write_safety.md#diagnose-an-allocation-failure) — Inspect the failed segment, owner, allowed banks, aligned SNES range and reservations in the Space Planner. Jump to an identifiable source declaration from the planner or build panels.
- Room Header Editor — All 11 fields writable, minimap links to Map tab
- Room Resize — Level data + BTS + L2 resize with scroll/door ASM remapping
- Room Shifting Tool — Selection + arrow keys, Ctrl for screen-step
- Stateful Room Editing — Ordered preview; add/duplicate/delete/reorder; state-scoped layouts, actors, objects, scrolls, music, tilesets, and FX; grouped vanilla/generated and compound conditions; load simulation; relocatable selector-graph export and semantic reopen
- Layer 2 Editing — Embedded L2 paint/sample/resize plus room-map zoom shortcuts
- Scroll Trigger PLM Editor — Visual screen grid for scroll commands
- Door Cloning Tool — Auto-detect direction from screen edge
- Space Utilization Monitor — Per-section byte counts in Room Info
- Auto-Repointing Engine — Level data, PLMs, scroll data, door ASM auto-relocate
- Save Station Spawn Editing — Auto-derived AreaSave overrides, manual X/Y/scroll editing, export to existing slots
- Project Room Lifecycle — New rooms receive visible pause-map tiles; moving a tileless room creates them; deletion is limited to project-created rooms and previews/blocks external door, save, state-condition, and FX references

### Text & Data
- In-Game Text Editor — Intro story (6 parts), area names (7), escape messages (2), UI messages (9), item pickup names (19)
- Mapshot / Save as PNG — Export button on canvas toolbar
- [Room JSON 1.0](room_model.md#room-json-10) — Export a selected state and import an independent project room, with a layout-only option and additive 1.x compatibility.
- [AI room previews](../ai/README.md#review-a-room-draft) — Compare layouts by state, attach selected blocks for a copy or repeat, and approve the final draft as one undoable edit.
- [Assistant tile regions](../ai/semantic_safety.md#room-tile-regions) — Fill, copy and repeat block regions, reuse a library background or seed a new room with suggested map placement.
- [Live state sync](explain_build.md#compare-a-live-arrival) — Follow the actual selected state and reuse pre-load inputs for a matched door arrival.
- Custom ASM Embedding — Hex bytes → free space + auto-link pointer

### Beam Patches

- **Steady Shot** — A placeable, saved upgrade that multiplies normal, charged, and overcharged beam damage when Samus fires while standing or crouching in place. Damage is configurable from 100–1000% (125% by default), applies after Overcharge, rounds down and saturates at 32767. The optional Weapons entry lets players toggle the bonus.

### Infrastructure
- Enemy-AI enrichment — Frozen, explicitly upgradable baselines include block/line explanations for Zoomer/shared crawlers and Waver movement/animation. Complete-scope guards, compiled tables, source-reference identities and full-ROM parity protect the documentation pass; authored names and existing comments remain intact.
- Core-engine enrichment — The main frame loop, gameplay ordering, NMI request/lag handshake and scanline IRQ dispatch have guarded block/line comments. Compiled vectors, state tables, RAM widths and authored-baseline upgrades are checked alongside full-ROM parity; opening a project never upgrades its source silently.
- Pause/door enrichment — Pause eligibility, page dispatch, pause/unpause graphics and synthetic hook returns, elevator delays, sound queues, camera alignment and final palette fade are documented. Tests pin native return frames, page pointers, queue masks, fade criteria and the unaligned coordinate loads used for door alignment; existing Objectives/Fast Doors modules retain byte-identical builds.
- Room loading / Init-AI enrichment — Guarded comments connect room/state selection, separate population/set resources, PLM creation, door/setup/main callbacks and enemy initialisation. Tests pin compiled Landing Site records, callback frames, word/byte clear loops, parameter copies, runtime/population strides and IRQ wait paths; frozen-baseline upgrades preserve enemy tuning and authored modules.
- Enemy runtime / script enrichment — Active/interactive selection, lowest-set-bit AI dispatch, freeze/paralysis paths, drawing queues and animation-script commands have guarded block/line comments. Compiled bank-local command copies and synthetic returns, queue pointers, timer arithmetic and cross-bank interpreter renames are checked; baselines 1–7 retain authored edits and modules through explicit upgrades.
- PLM runtime / item enrichment — Room-population spawning, forty-slot scheduling, pre-instructions, timer/command dispatch, terminating sleep/delete commands, coordinate division and persistent item-bit routing have guarded block/line comments. Compiled return frames, RAM arrays and missile pickup pointers plus slot/timer/bit arithmetic are checked; the frozen v8 baseline upgrades without changing authored ROM output.
- PLM drawing / VRAM enrichment — Counted row/column level-data writes, signed relative draw entries, viewport clipping, metatile expansion/flips and paired VRAM uploads have guarded block/line comments. Compiled masks, buffer limits, cursor increments and RAM identities plus source clipping/destination contracts are checked; the frozen v9 baseline upgrades without changing authored ROM output.
- ASM baseline update/recovery UX — Selectable changed-file review shows syntax-highlighted, aligned project/version/result diffs one hunk at a time. Stable-line anchoring keeps large generated room insertions separate from documentation updates; focused conflict choices retain compile-before-install validation and never create partial-version installs. Previous ASM versions stay under expanded settings with dates/sizes, folder access and guarded, confirmed deletion of only the selected recovery pair; no automatic pruning or unsafe partial-project Restore.
- Project-root workflow — NEW/OPEN, original-name immutable base ROM, portable relative path + ROM fingerprint, missing-ROM recovery, project-named builds, authored `asm/`, generated `smedit/`, `states/` and `exports/`; no automatic legacy-folder migration
- Enemy/Boss promoted to top-level tabs
- TestRomHelper migration — 73 test files, eliminated hardcoded ROM paths
- FlowRow tab navigation — Tabs wrap when column is narrow
- Minimap Room Move — Buffer-based with Apply/Cancel
- Minimap Area/Transform Hardening — Shared safe area reassignment, context actions, station-reveal migration, exact flip/rotation UX, and coherent undo/redo
- Transactional ROM write planner — desktop/headless byte ownership, overlap and bounds failures, base-ROM hashes, expected-hook bytes, full allocation claims, runtime-resource declarations, and ownership reports
- Scalable editor typography — Material control defaults plus Patch, Enemy, and Boss tuning surfaces use the global semantic font-size presets
- Room sidebar continuity — Stable global bottom-tab preference plus per-panel session scroll states survive navigation to ASM/other views. Edit Objects has neutral visual fields in ROM/ASM modes and a separate right-aligned source link; ROM field edits preserve scope/undo while paired station/scroll/gate changes keep their dedicated controls.
- ASM reference and project workspace — On-demand pinned source, current-ROM extraction of all 1,130 assets, bank/function/label/macro navigation, editable project source and ordered modules, per-pane whole-file Find (including unsaved text) alongside workspace search, scope-aware opcode/symbol/macro completion, debounced source diagnostics, cross-platform Asar builds, semantic links, ROM ownership/diff inspection, and a practical 65C816 Library. Editor-to-source shortcuts require enabled Project ASM and the ASM source build; patch-only projects retain the standalone reference browser without misleading source links.
- First typed room-source pilot — Existing-state PLM lists compile as named tables with symbolic state pointers, retain sharing/copy-on-write semantics, and match the ROM exporter; isolated fixture tests and a portable synthetic Asar relocation check protect the boundary. The shared allocator still chooses placement; broader symbolic room formats remain follow-ups.
- Reciprocal PLM authoring — Fixed original lists and relocatable authored object macros share Bank $8F buffers with the GUI. Item → ASM automatically migrates supported GUI-managed existing-room lists, retaining state exceptions, shared/private resources and All-states provenance. GUI add/remove, source undo and variable-size allocation have real Asar/ROM-exporter parity coverage. Project JSON stores ownership, not duplicate PLM values. Compound operations and stable added-room identities are integrated below; asset-owned graphics authoring remains separate.
- Reciprocal scroll-trigger commands — Named Bank $8F command macros and trigger parameters share source/GUI authority. State-local GUI edits detach shared resources; raw ASM updates every reference. Existing custom command maps migrate with undo, typed caches validate references/room bounds, command-only changes refresh diagnostics, and checked Asar placements preserve ordinary ROM patches. Initial scroll tables and incoming Door ASM remain separate resources.
- Reciprocal save-station spawns — Save PLMs and their shared area/slot records use one authored buffer, metadata-aware undo and typed preview validation. Slot allocation protects native/foreign/special records; Apply Spawn is atomic; final state removal writes an explicit release. Checked fourteen-byte bank-$80 placements compose with ROM patches. Cross-area save migration and station geometry remain separate work.
- Reciprocal initial screen scrolls — Grid edits and Initial grid → ASM adopt existing-room state tables independently of PLMs, retire GUI deltas with undo and author readable row-major `db` colors. GUI edits detach shared states; raw source affects aliases; new conditions inherit their template. Typed Asar placements and full pointer/allocation claims preserve ROM patches. Engine-verified `$0000` preset previews are Green above/Blue bottom, not uniformly Blue. Native and project-created rooms use the same durable source workflow; generation, resizing and reset use joint source/model transactions.
- Reciprocal room FX — Default/door header fields share Bank $83 authoring with state-local copy-on-write, metadata-aware adoption/undo, last-good invalid-draft preview and checked Asar placements. Ordered entrance variants and two-byte no-FX stops are preserved; initial loader/dispatch changes fail explicitly. Real builds compose with PLMs, scrolls, new states and ROM patches. Mother Brain's runtime-indexed after-Default tail is guarded pending a dedicated indexed FX codec.
- Reciprocal enemy populations/GFX — Existing-room lists share one authored Bank $A1 buffer and checked $A1/$B4 placements. Population order, eight fields, required kills, independent state sharing, native no-GFX actors and transfer-only entries survive adoption. GUI edits detach state resources and add bounded transfers; raw source updates previews with last-valid drafts and shared undo. Four-entry, palette, bank/staging and dual-authority guards compose with PLMs, scrolls, FX, new conditional states and ROM patches. Project JSON persists ownership only. Project-created rooms use the same codecs below; arbitrary encounter/AI correctness remains an author responsibility.
- Compound tile/PLM pattern strokes — Functional patterns and floating pattern placement stage in memory, then publish one Bank $8F source/layout transaction. GUI and ASM undo restore geometry, objects and save spawns together; source changes, invalid drafts and slot exhaustion roll back safely. Private lists retain their scope; gates carry their body and All-states prospective geometry is checked. ROM-only strokes retain the delta backend. Named scroll-trigger copying remains guarded.
- Compound room generation — Generate/learned candidate application jointly authors initial grids, removes obsolete scroll PLMs, and records geometry. Adoption, GUI delta retirement and both source/model undo are atomic; shared subsets fork once and independent states stay untouched. Shared generation protects the union of state-specific objects/actors without merging their lists; conflicting private geometry still requires a unique layout. Invalid/stale inputs fail before mutation. Save overrides survive adoption. Bulk Generate/Reset skips source-owned rooms. Synthetic, typed-export and real-Asar tests cover authored output and undo back to legacy inputs, including Flyway's differing native states.
- Compound room resize — Shared dimensions, all state layouts/BTS/L2, initial grids and scroll commands change in one reciprocal source/model transaction. Resource identities, private state differences and handwritten notes survive; source/GUI undo restores ownership and geometry. Shrinks protect objects, actors, save cameras and entrances. Original command streams remain intact, and incoming Door ASM follows final GUI DoorDefs during export. Synthetic, reopen, typed-export and real-Asar tests cover the 50-screen existing-room boundary.
- Compound room reset — Existing-room reset restores native geometry, state graph, objects, grids, FX, enemies/GFX, doors and save records through one cross-bank source/model undo boundary. Undo from the canvas or any participating bank restores ownership, sharing, added states and older editor history; stale edits block every part together. Cleanup preserves custom references/notes, other rooms and global assets. Project-created Reset restores the creation seed through the same resource transactions below. Bulk reset remains guarded; synthetic and real-Asar tests cover native reset and rebuilt undo.
- Compound biome themes — Generate stages geometry, grids, objects, authored Default FX, state tilesets and global tileset palette recolors in one cross-bank undo transaction. Shared subsets fork once; unrelated states, entrance variants and palette overrides survive. Invalid drafts, missing palettes and newer source/model/palette edits fail without partial mutation. Raw FX edits remain reciprocal. Synthetic and real-Asar tests cover generated output, palette bytes, undo and redo; graphics-asset authoring remains a separate boundary. Project-created room identities are integrated below.
- Reciprocal room layout source — Layout → ASM adopts effective L1/BTS/embedded L2 into editable decoded `dw`/`db` declarations, retaining allocation/tail bytes and shared/private resource identities. Raw code refreshes the canvas; painting updates the same literals. Edit room returns to the matching layout state. Existing-room generation/themes, functional patterns, resize/reset and source/GUI undo remain atomic without duplicate JSON tile deltas. Project JSON records ownership only. Typed export and real-Asar Flyway builds cover raw edits, undo and private/shared allocations. Added-room layout support is covered below; multi-state selection application and full room-graph source authoring remain separate boundaries.
- Unified PLM scopes — All-state new placement is the default in ROM/ASM modes; existing objects report actual membership and retain their scope, with explicit per-object editing/removal choices. Complete gate pairs, save-spawn lifetime and command-aware scroll membership share atomic undo. Distinct state variants and incompatible gate/door-cap collision geometry fail closed.
- Fast ASM room projections — Progressive room-source loading decouples rendering/editing from the full IDE index. Versioned, hash-verified typed caches and baseline symbol lookups rebuild on corruption or dependency changes; live views reuse unaffected models. Background index retry, project-switch guards, last-valid invalid-draft previews, external-source mirror recovery, and per-project save/mirror synchronization preserve source authority. The same disposable-cache contract is available for future resource codecs.
- Room Data browser — Collapsible named-room/state/object listings from the last validated ASM build, including unchanged rooms; actual generated input stays under collapsed Build writes. Search, symbolic links, copyable multiline ASM, navigation history and Edit room share the existing UI. Project-created rooms resolve durable source identities as described below. Selector edits/reordering validate against the pre-materialization source, with final parity and structural checks retained.
- Source-owned state lifecycle — Add/duplicate/delete stage selectors and every owned room-resource family in one cross-bank source/model transaction. Nested AND/OR/NOT conditions, first-match order, independent sharing, custom-pinned helpers, final save-slot release, stable non-reused identities, and ASM/GUI undo are preserved. Invalid selector drafts explicitly distinguish current/stale/unavailable projections and lock selector controls/simulation without locking ASM saving. General handwritten-branch recognition and an executable source-only selector backend remain separate work; see the recorded UX decisions in `../asm/reference_workspace.md`.
- Bounded handwritten predicate import — Explicitly marked, side-effect-free 16-bit loads/tests/comparisons/local branches can be recognized into AND/OR/NOT proposals. A reviewed conversion retains the original code as comments and publishes typed selectors with ASM/GUI undo; source changes or invalid siblings abort atomically. Recognition alone never enables building from stale GUI conditions. Truth-table, headless/real-Asar and history tests cover the boundary. Executable bindings are a separate backend, not an implicit extension of this importer.
- Executable ASM-only predicates — Conditional states can use inline managed bodies (automatic bank-$8F placement and entry/end labels) or explicitly placed routines through a tagged carry/RTS adapter. Packed routine growth/relocation, compiled symbols, reference free-space checks, full-range claims including unchanged fill, allocator exclusions, native dispatcher ABI checks and final parity protect the build boundary. A neutral “Managed in ASM” selector notice leaves supported room resources reciprocal; restoring typed declarations unlocks automatically. Instruction-level, symbol/ownership and real-Asar growth/relocation/headless/PLM/patch-conflict tests cover the contract. Arbitrary code behavior and advanced fixed-address dependencies remain author responsibilities; a behavior-preserving GUI scaffold remains a UX follow-up.
- Reciprocal existing-room door connections — Exact twelve-byte DoorDef fields in bank $83 share ASM/GUI authority, room-wide adoption, source/GUI undo, stale-UI protection and invalid-draft isolation. Stable native order/count/addresses retain BTS, selector, FX and save identities. Full unchanged-byte claims, native-table dual-authority checks and arrival-symbol guards protect builds; native exceptional geometry/escape gates remain intact. Source/Assets supports ASM-first adoption and separate arrival-code navigation. Native-format, synthetic and real-Asar tests cover the boundary. Canonical shared native ownership, structural lists and project-created identities are covered below.
- Managed arrival ASM — Behavior-preserving native scaffolds and empty-entry RTS bodies bind symbolic DoorDef words through one cross-bank transaction. Predicate/arrival code shares a checked packed bank-$8F pool, full unchanged-byte claims, real symbol/bank/ABI validation and pinned generated-pass placement. Growth and native-symbol relocation relink without persisted address guesses. Only executable arrival authority stays in ASM; data fields remain reciprocal, invalid bodies stay saveable, and missing bindings fail closed. Unbuilt Go to Definition, reset/shared-reference preservation, opaque scroll notices and room-only JSON export guards keep authority explicit. Instruction-level, codec/history and real-Asar growth/relocation/patch-conflict tests cover the boundary. Recognized scroll geometry and structural lists are covered below; arbitrary code behavior remains the author's responsibility.
- Coordinated ASM area moves — Existing-room Room Info/minimap area actions stage automatic header/door/object adoption, collision-free map placement, visible/reveal cells, affected incoming/outgoing cross-area flags and ordinary save migration in one source/canvas/map history transaction. Private states, all seven spawn words, parameter high bytes, custom arrival code and stable identities survive. Source resources retain checked all-zero historical save releases; cold source/cache/export paths use the authored area. Synthetic and real-Asar builds cover repeated moves, untouched canvases, no-write failures, exact Undo/Redo output and full save-byte patch claims. Project-created rooms use the same joint operation with durable source identities below.
- Reciprocal ASM map drags — Select/middle drags and arrow-key Apply automatically adopt existing-room headers only on a real commit. Map X/Y, visible cells and reveal data share one source/canvas/map history, including partial source overlap and mixed cross-area Undo/Redo. Authored notes, private states, other canvases, doors, save payloads and arrival code survive; stale previews, invalid drafts and occupied destinations publish nothing. Preview/cancel/no-motion remains read-only. Synthetic and headless real-Asar tests cover exact compiled maps/headers, preserved doors/saves/code and rebuilt Undo/Redo parity. Raw header edits retain explicit dependency responsibility; project-created identities use the same map transaction below.
- Relocation-aware room reset — Reset returns existing rooms to native data/location without requiring move Undo, including after reopen. Owned current/native map/reveal cells, foreign incoming flags and room-owned save declarations publish with the existing cross-bank reset; unrelated later edits and neighboring managed arrivals survive. Moved neighbors retain necessary outgoing area corrections, and repeated Reset is a no-op. Occupied original cells, reused save slots, conflicting retained declarations, stale dependencies and pending canvas/map gestures fail without partial writes. Source/canvas/minimap history and cold real-Asar builds verify exact reset Undo/Redo output. Arbitrary arrival-code geometry remains a follow-up; project-created Reset uses its creation seed below.
- Coordinated incoming-door resize — Existing source-owned entrances now join room resizing and native Reset. Proven literal scroll programs and native dispatch scaffolds become symbolic managed source; row-stride changes, byte/word splitting, final A/flags/stack and native A/scratch context are preserved without patching native routines. All affected consumers retain sharing, or copy privately when a free canonical identity permits; external sharing and opaque geometry fail explicitly. Caps/screens, every room state, save cameras, actor/object bounds, source/model ownership and source/canvas/map history remain one transaction. Untouched-room first edits, invalid/no-write cases, repeated/cold resize, comments/CRLF, reset composition and instruction-level semantics have regression coverage. Headless real-Asar Landing Site builds verify the 50-screen boundary, exact writes, unchanged native code/DoorDefs/maps, rebuilt Undo/Redo and patch conflicts. Shared-native consumers now use coordinated resize; arbitrary-code geometry remains guarded. Project-created identities use the same resize transaction below.
- Structural ASM door lists — Optional symbolic lists separate BTS position from stable declaration identity. Completed GUI Add/Remove automatically adopt door/all-state layout source without an Enable ASM prompt; destination picking and cancellation stay read-only. Removal checks hidden layouts and modeled pointer references, remaps higher BTS indices with elevator bits intact, and preserves native DoorDef addresses and managed arrival identities. New records/lists use the shared checked allocator; source/canvas/map history, cold rebuilds, invalid-draft isolation, full unchanged-byte/terminator claims and native Reset have synthetic and real-Asar coverage. ASM-first lists validate final runtime layouts without requiring layout adoption. Independent shared-native copies are integrated below; project-created identities use the same structural transactions.
- Symbolic incoming-door conditions — Typed selector arguments can name active source DoorDefs before building. Live named GUI choices, nested AND/OR/NOT, simulation and shared source history use stable declaration identities; the planner links actual bank-$83 allocations before encoding any room's graph. Literal native pointers remain compatible. Missing/retired/wrong-destination references disable selector writes and fail builds without locking unrelated resources; removal and external-owner Reset guard dependencies. Cold real-Asar builds exercise address relocation, surviving identity after middle deletion, exact runtime condition pointers, rebuilt history and source ownership.
- Symbolic entrance FX/save spawns — Fixed FX selectors and ordinary save records accept the same stable DoorDef identities before build. Live Add entrance FX/Change entrance pickers, first-edit FX adoption, per-state FX copy-on-write/removal, coordinate-preserving save edits, derived unbuilt entrances, cross-area save migration and reciprocal history share the existing authority contract. Missing/retired/retargeted links, duplicate FX aliases, unresolved-zero encoding and stale cached targets fail safely; special loads/indexed FX remain protected. Shared allocation resolves private build copies, and cold real-Asar relocation tests verify selectors, FX and saves all follow moved addresses. No project-format bump or placed-pointer persistence.
- Canonical shared native doors — One fixed shared declaration owns all twelve bytes; room aliases compile once and all native consumers see the same data. The GUI names affected rooms and requires an explicit shared-edit acknowledgement, without dirtying on acknowledgement alone. Live/stale previews, source undo, cold builds, unchanged-byte patch protection and global ownership across room reset have regression coverage. Independent copies and coordinated shared geometry/area changes are integrated below; opaque arrival semantics remain guarded.
- Project-room ASM build/navigation foundation — Complete new-room graphs now assemble through the checked atomic backend, with durable project-ID symbols, disposable build placements and Room Data entries that navigate back through the current project identity. UUID-backed new IDs avoid reuse after deletion. GUI tile/PLM/FX/state edits, moved allocations, self-links and cold real-Asar output have coverage. Generated listings remain read-only; reciprocal authored resources are integrated below.
- Reciprocal new-room metadata — Ordinary header/state fields use durable project-ID source namespaces, the native literal codec and automatic first-edit ownership. Pre-build inspection stays non-mutating; ASM/GUI edits, notes, invalid saveable drafts, marked last-good previews, preview relocation and semantic links share existing history. Native scalar source can coexist with new rooms; state add/delete joins scalar declarations and project metadata atomically. Real-Asar builds cover independent states, mixed ownership, moved addresses and cold validation. The remaining structured resources and joint new-room operations are now integrated below.
- Reciprocal new-room layouts — Layout ASM previews decoded tile/BTS/embedded-L2 assets before Build and adopts through the existing layout workflow. Durable project-ID declarations, state sharing/private copies, source/GUI edits, notes, last-good invalid previews and history survive preview relocation; state add/delete joins owned wrappers with typed selectors. Native/new layouts can coexist and cold real-Asar builds remap them to independently allocated physical rooms. Compound new-room generation, Resize/Reset/themes and structural door-list changes now join the same checked transactions. No schema bump or duplicate authored tile values in JSON.
- Complete reciprocal new-room resources — PLMs/scroll commands, initial grids, FX, paired enemy/GFX data, selectors and symbolic doors use durable project-ID declarations and the normal source codecs. Simple source links adopt on first typing; GUI edits, state lifecycle, generation, themes, Resize/Reset and structural doors share checked history. Cold exports resolve cyclic room/door/selector/FX/save references after allocation. Clones snapshot independent scroll streams and retain checked symbolic arrivals; checkpoint stations require a new incoming entrance/private slot rather than copying the original save record.
- Automatic header/state-field source — Ordinary header and per-state scalar links use the same first-edit source experience as DoorDefs, without an adoption confirmation. Editor-only full-bank views keep inspection/Save/Build/search non-mutating; first typing adopts effective GUI/native values with one metadata-aware source/canvas Undo/Redo boundary. Incomplete drafts retain last-good previews and stay saveable; source Undo restores legacy tileset/scrolling without discarding canvas history. ASM-first absent-room edits, stale-view guards, CRLF/notes and independent state values have regression coverage; headless real-Asar Flyway builds verify all scalar fields, other resources and ownership Undo/Redo. Selector/code conversions and structural/map workflows remain independent.

- Mixed native/new-room stabilization — Native source-owned doors, selectors (including executable
routines), actors/GFX and other resource families no longer globally block room
creation or later ordinary native adoption. Clones default to independent outgoing
doors with unchanged destinations/return links, correct effective-area flags and
live source-backed snapshots. Cold relocated real-Asar builds cover both adoption
orders; invalid drafts fail before room creation. Symbolic arrival cloning and
independent command snapshots now have the reciprocal layer described above.

- Automatic layout source — Layout ASM uses automatic first-edit ownership for native and project-created
rooms. Opening, navigation and unchanged saves remain non-mutating; typing captures
all shared/private effective layouts, retires only tile deltas and stages the bank
until Save. Source/canvas Undo restores legacy data/history, including after preview
relocation. Incomplete first drafts keep marked last-good previews without becoming
build authority. Source/Assets expose direct layout editing, not an enable prompt.

---

- Independent shared-native connections — Explicit private copies retain connection/BTS identities and leave other consumers untouched. Numeric incoming conditions and FX preserve both entrances, while native checkpoints retain valid pointers. Area moves split incompatible flags atomically; shared incoming scroll arrivals resize once for every consumer. Source/canvas/map Undo, invalid/no-write cases, compiled symbolic references, cold parity and native-byte protection have coverage. Opaque arrival behavior and arbitrary handwritten numeric dependencies remain author-owned.
- Reciprocal enemy tuning — HP/contact damage, six-byte drop weights and all 22 raw vulnerability bytes edit native ASM arguments/tables directly. Automatic per-field ownership retires only corresponding legacy config keys, with shared-table scope, source/editor links, last-good invalid drafts and source Undo/Redo. Vulnerability freeze flags and the unused byte remain exact; bulk source-default reset is atomic and rejects incompatible defaults after manual sharing. Checked header anchors, symbolic bank-B4 relocation, every native shared pointer binding and unchanged-byte claims protect builds. Real-Asar/native-species, cold parity, patch-conflict, moved-header and rendered-canvas tests cover the workflow. Advanced AI/GFX config fields remain explicitly ROM-only, with undoable removal in ASM mode.

- Reciprocal beam damage — Base/combo normal and charged words have first-edit adoption, atomic legacy-config retirement, shared aliases, source Undo, navigation and field-scoped invalid drafts. Checked pointer/record layouts and compiler-resolved patch destinations protect relocation and unchanged bytes; real Asar, cold-build, canvas and headless-export tests cover the workflow. Remaining patch families still need an explicit ROM/ASM compatibility audit.

- Reciprocal boss stats — Native HP/contact-damage arguments support automatic first edits, grouped sub-species, exact-row navigation and source Undo. Independent ASM sub-part values lock only the grouped GUI control and remain buildable. Every configured part has checked compiler identity, emitted-word parity and full-word ownership; mixed enemy/boss edits adopt and undo atomically. Regression coverage includes real Asar, cold/headered builds, conflict rejection, invalid/missing parts, rendered GUI refresh and ROM/headless omission guards. Specialized boss behavior tables remain separate work.

- Context-aware source navigation — The caret-driven link bar and right-click **Visual Editor** share live/structured mappings for beams, enemies and room resources, explicit shared-resource choices and independent panes. Navigation preserves source ownership, history and Find Usages; interaction and viewport regressions cover editable and read-only source.

- Reciprocal environmental damage — Heat/lava/acid rates adopt their native fixed-point pairs on the first real edit, with atomic config retirement and source Undo across banks. Exact non-GUI fractions remain intact and ASM-managed. Checked compiler symbols, accumulator instructions and live table bindings protect relocation, complete unchanged words and independent suit patches. Native parity, relocated legacy overrides, cold/headered Asar builds, rendered controls and omission guards have coverage.
- Reciprocal common patches — Ceres/Zebes BCD timers, bomb slots/fuse/cooldown/explosion timing, ten-site item fanfares and both controller-default paths use native ASM ↔ GUI editing and ordinary reversible patch toggles. Controller defaults now target new-game initialization and Options reset, not the menu decoder; occupied-button swaps match the game. Checked placements/consumers, no-op inspection, source Undo, rendered panels, pending relocated overrides and cold/headered Asar builds have coverage. [Next](../asm/patch_support.md): other derived settings and individual QoL patch audits, before detailed boss AI.
- Reciprocal Short Charge — The stage selector owns the packed initial counter and five-word timer table, preserving custom delays through GUI/text edits, shared Undo and reversible toggles. Checked initialization/transition consumers, precise anonymous branches and complete-byte claims follow relocated tables. Legacy scalar/stages/taps settings retire atomically; ROM/headless builds preserve timing and reject changed native consumers.
- Reciprocal Samus physics — All seventeen byte controls edit native words, swapped dwords and checked operands through the common source/GUI transaction. Other bytes/fractions survive GUI edits and reversible toggles; unsupported drafts retain last-good values and lock only affected controls. Symbolic Bank $90/$94 movement bindings and full storage claims protect relocated pending overrides and unchanged bytes. The generated physics overlay is retired, and ordinary ROM/headless physics patches respect copier headers.
- Fast Doors curated ASM module — The bundled behavior patch has an editable, retained project module with a reciprocal on/off gate, source Undo, ASM/Visual Editor links and module-browser toggle integration. Checked symbolic native hooks and helper placements follow relocation; a gated-off safety compilation rejects collisions with other authored ASM. Complete-byte ownership, IPS parity, cold/headered builds and omission guards cover the first code-patch migration. Other QoL patches still require individual audits.

## Remaining — Prioritized

### Number input migration

Use the existing DEC/HEX/BIN number input as the shared standard when adding or
revisiting numeric controls. `EditableNumberRow` in
[`RoomPropertyInputs.kt`](../../desktopApp/src/jvmMain/kotlin/com/supermetroid/editor/ui/RoomPropertyInputs.kt)
provides the base switcher and draft validation; `EditableIntRow` and
`EditableHexRow` set sensible starting formats. Adapt the shared control for
compact layouts instead of duplicating its parsing and editing logic.

- The tile-properties popup now uses the shared control for raw BTS, advanced
  door words, save-spawn coordinates and enemy numeric fields. Mixed BTS values
  stay mixed until explicitly edited; save/enemy drafts retain Apply/Save boundaries.
  The Patches tab also uses the shared control for beam upgrades, projectile
  damage, native tuning, environmental rates, intro scene numbers and custom room
  IDs. `EditableNumberField` supports compact cells; fractional temperature rates
  use decimal energy/sec and raw hundredths in HEX/BIN. Continue with related
  Tiles and pattern controls as they are updated.
- Continue through room-creation fields and legacy controls such as
  `StatNumberInput`, `CompactNumberField`, and other bespoke numeric text fields
  as their screens are updated.
- Preserve each field's range, signed values, sentinel meanings, mixed-selection
  display, and Apply/live-edit/undo behavior. Changing DEC/HEX/BIN must preserve
  the numeric value without committing a draft or marking the project dirty.
- Retain incomplete or invalid drafts visibly so typing and replacing values
  stays usable; do not silently filter, truncate or clamp text during entry.
  Extend `RoomStateNumberInputTest` for shared behavior and add focused coverage
  for migrated fields where their editing semantics differ.

### Beam patch ideas

- **Emergency Cell** — A placeable Beam Ammo upgrade that restores one round after Samus spends five seconds at zero beam ammo.
- **Ammo Recycler** — A placeable Beam Ammo upgrade that adds one round to each small and large blue ammo pickup. With the default refill amounts, pickups restore 3 and 4 rounds respectively.

### Tier 1: High Impact, Next Up

| # | Feature | Effort | Why |
|---|---------|--------|-----|
| 1 | **Expand runtime arrival checks** | Medium | Extend typed pre-load inputs to arbitrary WRAM comparisons. Add end-to-end elevator and custom arrival fixtures. |
| 2 | **Metatile composer follow-up** | Medium | The composer edits quadrants today. [Check shared CRE ownership](metatile_composer_test_notes.md) and document safe relocation limits. |
| 3 | **Room JSON dependency mapping** | Medium | Map missing project destinations and remap pickup flags when moving a room between projects. |
| 4 | **AreaSave Expansion / Conflict UI** | Small-Medium | Save station spawn editing and cross-area moves safely allocate existing empty slots; table expansion and manual collision resolution remain. |

### Tier 2: Medium Impact

| # | Feature | Effort | Why |
|---|---------|--------|-----|
| 5 | **Navigate from a failed allocation to its source** | Medium | Resolve owners to their source declarations and retain a plan for failures during source compilation. |
| 6 | **Palette Blending / FX Tint** | Medium | SNES color math register editing for transparency/blending effects. |
| 7 | **Layer 2/BG Scrolling Hardening** | Medium | Embedded L2 editing exists; still need richer parallax mode, BG pointer, and door-dependent transfer workflows. |
| 8 | **Generated Room Output** | Medium | Send biome/generator results into the same project-owned-room lifecycle. Dedicated static templates are deferred because Clone current state already covers the immediate workflow. |
| 9 | **Auto Item/Door ID Assignment** | Small | Scan all rooms, deduplicate collection bits, sequential ID assignment. |
| 10 | **Cinematic + Regional Asset Coverage** | Medium | Source-link and visualize title/menu/intro/cutscene images and frame/control tables, Japanese font tiles and encoded Japanese text/intro streams, plus currently disconnected item-drop, weapon, beam, and projectile graphics/animations. Treat regional game content separately from SMEDIT UI localization. |
| 11 | **Optional graph canvas** | Medium | [Connections browsing and directed route search](room_connections.md) are implemented for the UI and AI. A spatial canvas and save topology remain optional follow-ups; one-way and disconnected content stays valid. |

### Tier 3: Backlog

| # | Feature | Effort | Why |
|---|---------|--------|-----|
| 12 | **Projectile Editor** | Medium | Edit projectile behaviors, damage values, graphics. |
| 13 | **Block Grouping (2x1, 1x2, 2x2)** | Small | Grouped destructible blocks that break together with respawn toggles. |
| 14 | **Hotkey Configuration** | Small | Custom keyboard shortcut mapping. |
| 15 | **Samus Pose/Animation Editor** | Large | Configure animation poses per equipment state. |
| 16 | **Color Math Editor** | Medium | SNES Add/Subtract color math registers. |
| 17 | **Plugin System** | Large | Extensibility framework for custom tool integration. |

---

### Room editing ideas

- [ ] Evaluate SMR room import and export with round-trip fixtures.
- [ ] Evaluate SMART room import and export with round-trip fixtures.
- [ ] Investigate independent in-game areas beyond the six normal areas, including map data, exploration, save stations and transitions.

## Shelved / Deferred

- **Non-layout state-resource relinking** — Layouts now support explicit shared/unique whole-resource
  ownership, make-unique, copy, share, and revert. Equivalent link controls for PLM, enemy, FX, scroll, and background
  resources remain deferred until a concrete workflow requires intentional re-sharing.
- **State-triggered action authoring** — Conditions select content when a room loads. Typed actions that mutate events or flags during play belong to a separate future Logic & Triggers feature.
- **Legacy behavioral materializer** — Current-format projects are supported; automated conversion of early development-only project behavior is deferred while there are no external consumers.
- **Instant Respawn on Death** — Multiple patch attempts freeze after death animation. Needs deeper investigation.
- **Death Counter** — SRAM persistence for tracking deaths. Low priority.
- **Kill Count Editor** — Enemy kill count byte exposure. Low priority.
