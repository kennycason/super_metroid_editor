# ASM Reference Workspace

SMEDIT's **ASM** tab begins with a deliberately read-only reference layer and can
now opt an editable project into an isolated **Project ASM** workspace. The
reference turns the exact annotated Super Metroid disassembly used by the parity
suite into an IDE-like knowledge browser without making either an ASM checkout
or a second ROM-selection step a prerequisite for ordinary ROM editing. Project
ASM establishes safe source ownership and editing and makes that source the build
base as soon as it is enabled. Ordinary projects remain on the existing loaded-ROM
patch path. A clean Project ASM workspace can temporarily return to **Loaded ROM**;
once a saved or unsaved source edit exists, source mode is required so the edit can
never be silently omitted from an export.

Editor-to-source **ASM** shortcuts appear only when **Project ASM** is enabled
and **ASM source** is the active build mode. This rule covers Info, selected
objects/doors/saves, scrolls, FX, tilesets, sprites, enemy stats, projectile damage, minimap, text and
sound. Downloading the reference alone does not enable these links; returning a
clean workspace to **Loaded ROM** hides them again. ROM edits can relocate data
without updating reference source, so those shortcuts must not imply a mapping in
patch-only projects. The main **ASM** tab, reference navigation and Library remain
available in either mode.

## Frozen augmented project baseline

New Project ASM workspaces start from the exact upstream revision plus the reviewed
recipe rooted at
`desktopApp/src/jvmMain/resources/asm-reference/documentation/manifest.json`.
The manifest owns version metadata and renames; each adjacent `bank_XX.json` owns
the current block and line documentation for one source bank.
The recipe checks the complete upstream source digest before adding ordinary
game-code comments or performing symbol-aware renames. Revision 1 documents Speed
Booster timing, jump/movement storage, escape timers, bomb fuse timing and item
message waits. It renames `SpeedBoostTimerResetValues` to
`SpeedBoostTimerReloadTable` in its declaration and all code references; native
field identities and byte checks use the baseline's symbol mapping.
Revision 2 adds the first enemy-AI documentation pass: the regular Zoomer's shared
crawler initialisation, script-driven dispatch, corner transitions, falling and
slope-adjusted movement. It preserves every existing crawler name. See the
[crawler review guide](crawler_enrichment.md) for source entry points and the
behavioral evidence behind these comments.

The result is frozen under portable `asm/base/`: `manifest.json` records upstream
and augmented file hashes, the augmentation revision, symbol mappings, original
line correspondence, frozen asset ranges and native symbol identities;
`source.zip` contains the complete augmented ASM sources.
It contains no ROM or extracted binary assets. The generated `smedit/asm/original/`
tree is a checked extraction of that baseline, and the working tree applies the
existing full-bank overrides and ordered project modules on top. These actual
working files are both displayed and compiled. Baseline comments/names do not mark
a new project edited or enable a gameplay patch.

Opening a project with a newer app does not replay the current recipe. Repair
reuses its frozen source even if the global reference or bundled recipe changed;
the supplied asset ROM must still match the baseline's recorded identity. Repair
extracts the frozen asset ranges from that ROM, including when a later app's
asset manifest uses different filenames or ranges.
**Restore baseline** restores that project's augmented bank, while
**Original (read-only)** continues to browse raw upstream source. Custom modules
remain separate authored files and retain their order and enabled state.
Upstream/augmentation recipe maintenance remains engineering work. Projects never
upgrade automatically, but **Update ASM Version…** explicitly
merges the project's saved edits onto the current reviewed baseline.
If an already-enabled project loses `asm/base/`, repair reports the missing
authored input instead of silently creating a newer baseline. Restore that folder
from the project's backup or source control; its modules and overrides are not discarded.

### Maintaining the current documentation

The files under `asm-reference/documentation/` are the only authored current
documentation. To add or revise an explanation, edit the JSON file matching its
ASM bank. Records inherit that file's `fileId`, so contributors do not repeat the
bank on every entry. Keep record IDs stable and unique; block targets are unique by
symbol/local label, and guarded line scopes are unique by symbol. When publishing a
new documentation version, advance the manifest revision and `updatedAt` date. Add
a new bank file to the manifest once if documentation reaches a previously unlisted
bank.

The numbered monolithic files under `src/jvmTest/resources/asm-baselines/` are
frozen migration fixtures. They prove old-to-new update behavior and are not files
to edit when improving today's comments. Runtime loading merges the current bank
files directly; there is no generated monolithic authoring copy to keep in sync.

### Explicit baseline updates

The current enrichment revision is `super-metroid-ntsc-57`. It retains the
Zoomer/crawler, Waver, core-loop, pause/door, room-loading, enemy-runtime and
PLM-runtime/item documentation unchanged. Revision 5 added
15 block explanations and 182 line comments for the main frame loop, gameplay
ordering, NMI request/lag paths and scanline IRQ dispatch. Revision 6 adds
23 block explanations and 251 line comments across 19 guarded pause/unpause
and door-transition scopes, without introducing any symbol renames.
Revision 7 adds 16 block explanations and 337 line comments across 13 room/state,
callback and enemy-initialisation scopes, also without new symbol renames.
Revision 8 adds 23 block explanations and 302 line comments across 17 enemy
scheduling, AI dispatch, drawing and instruction-script scopes. Revision 9 adds
10 block explanations and 103 line comments across nine guarded PLM runtime,
interpreter and item-lifecycle scopes. Revision 10 adds 10 block explanations
and 61 line comments across three complete guarded PLM drawing and VRAM-upload
scopes. Revision 11 adds 8 block explanations and 95 line comments across the
three complete bank-$80 scopes that consume ordinary VRAM writes and scrolling
column/row DMA buffers. Revision 12 adds 14 block explanations and 157 line
comments across 10 complete bank-$80/$82 scopes for VRAM reads, music consumption
and the three-library SPC sound handshake. Revision 13 adds 15 block explanations
and 125 line comments across five complete bank-$80 scopes for music and sound
queue producers. Revision 14 adds 9 block explanations and 275 line comments
across five complete bank-$80 scopes for inline DMA setup and the NMI-side PPU,
OAM, CGRAM, Samus-tile and animated-tile presentation pipeline. Existing names,
instructions and upstream comments remain intact. Revision 15 adds 9 block
explanations and 191 line comments across seven complete bank-$80/$82 scopes for
joypad sampling, repeat input and controller-binding load/reset/save/swap behavior.
Revision 16 adds 7 block explanations and 107 line comments across three complete
bank-$81 scopes for SRAM mirror refresh, slot placement, checksum validation and
corrupt-slot clearing. Revision 17 adds 9 block explanations and 157 line comments
across seven complete bank-$82/$90/$91 scopes for energy restoration, raw and
periodic damage, low-energy state, reserve refill, death selection and in-game time.
Revision 18 adds 9 block explanations and 175 line comments across seven complete
bank-$90/$93 scopes for projectile reset, clear, dispatch, data-record selection
and beam/missile explosion conversion.
Revision 19 adds 4 block explanations and 36 line comments across three complete
bank-$91 scopes for missile reserve overflow and super-missile/power-bomb capping.
Revision 20 adds 4 block explanations and 33 line comments across three complete
bank-$90 scopes for cooldown ticking and beam/missile slot reservations. Revision
21 adds 7 block explanations and 94 line comments across five complete bank-$93
scopes for projectile instruction execution, command returns and drawing passes.
Revision 22 adds 6 block explanations and 63 line comments across the complete
117-line bank-$90 uncharged-beam firing scope. Revision 23 adds 5 block explanations
and 54 line comments across the complete 94-line charged-beam firing scope. Revision
24 adds 7 block explanations and 76 line comments across two bank-$90 scopes for
missile/super-missile firing and linked-super construction.
Revision 25 adds 6 block explanations and 63 line comments across the complete
125-line morph-ball weapon constructor. Revision 26 adds 4 block explanations and
35 line comments across two bomb reservation/spread-gate scopes. Revision 27 adds
4 block explanations and 32 line comments across the normal/power-bomb fuse and
explosion handlers. Revision 28 adds 3 block explanations and 38 line comments
across the 80-line projectile-origin/direction scope. Revision 29 adds 3 block
explanations and 29 line comments across the 62-line Hyper Beam firing scope.
Revision 30 adds 7 block explanations and 83 line comments across 227 lines of
charge/flare animation and drawing. Revision 31 adds 4 block explanations and
51 line comments across 85 lines of missile launch and acceleration. Revision 32
adds 4 block explanations and 49 line comments across all eight directional
velocity helpers (110 guarded lines). Revision 33 adds 4 block explanations and
62 line comments across 153 lines of linked-super collision handling. Revision 34
adds 5 block explanations and 66 line comments across 108 lines of ordinary beam/
missile movement. Revision 35 adds 4 block explanations and 51 line comments across
84 lines of super-missile runtime. Revision 36 adds 6 block explanations and 92
line comments across 152 lines of bomb, wave/Hyper, culling and beam-speed runtime.
Revision 37 adds 7 block explanations and 80 line comments across 220 lines of
projectile-trail allocation, paired script interpretation, OAM drawing and freeze behavior.
Revision 38 adds 4 block explanations and 33 line comments across the 53-line
charge/input controller. Revision 39 adds 11 block explanations and 104 line
comments across 229 lines of SBA dispatch and all four constructors. Revision 40
adds 6 block explanations and 44 line comments across 97 lines of ice-SBA runtime.
Revision 41 adds 5 block explanations and 44 line comments across the complete
112-line wave-SBA runtime. Revision 42 adds 5 block explanations and 42 line
comments across 81 lines of plasma-SBA orbit and all three phases. Revision 43
adds 8 block explanations and 99 line comments across 193 lines of spazer-SBA
pair cleanup, circling, inward/outward flight, conversion and ending behavior.
Revision 44 adds 10 block explanations and 91 line comments across 144 lines of
movement-specific HUD/projectile dispatch. Revision 45 adds 10 block explanations
and 66 line comments across 138 lines of item switching and availability handling.
Revision 46 adds 4 block explanations and 40 line comments across 81 lines of
arm-cannon open/close state. Revision 47 adds 6 block explanations and 75 line
comments across the complete 186-line arm-cannon OAM/VRAM renderer.
Revision 48 adds 9 block explanations and 78 line comments across 118 lines of
initial beam collision and reflected beam/missile behavior. Revision 49 adds 6
block explanations and 66 line comments across 123 lines of shinespark trigger,
windup and directional control. Revision 50 adds 9 block explanations and 86
line comments across 228 lines of complete horizontal/vertical shinespark
movement and termination. Revision 51 adds 9 block explanations and 96 line
comments across 204 lines of crash-circle, finish and speed-echo behavior.
Revision 52 adds 10 block explanations and 91 line comments across 207 lines of
Crystal Flash activation, ammo consumption, healing and recovery. Revision 53
adds 7 block explanations and 76 line comments across 185 lines of bomb-spread
construction, tables, movement and collision response.
Revision 54 adds 9 block explanations and 102 line comments across 402 lines of
X-ray activation, environment ownership, aiming poses, animation and restoration.
Revision 55 adds 10 block explanations and 82 line comments across 239 lines of
grapple dispatch, extension, connection, swinging, wall grab and cancellation.
Revision 56 adds 5 block explanations and 58 line comments across 209 lines of
grapple direction/origin selection and complete launch initialization. Revision
57 adds 6 block explanations and 69 line comments across 334 lines of grapple
drop, wall-jump, swing-propulsion and released-flight cleanup.
See the [enemy AI reading routes](crawler_enrichment.md#waver-movement-and-animation-handshake).

For the core engine, start at `MainGameLoop` in bank `$82`, then follow
`GameState_0_ResetStart`, `GameState_7_MainGameplayFadingIn` and
`GameState_8_MainGameplay`. In bank `$80`, follow `WaitForNMI`, `NMI` and `IRQ`.
Boot/common boot, NMI enable/disable and controller sampling have additional
context. `WaitForNMI` publishes a prepared frame; the no-request NMI path skips
uploads and input sampling. `NMI_FrameCounter` and its byte counterpart advance
only on serviced requests, while `NMI_Counter` advances on every NMI. These are
not interchangeable with the in-game clock.

The enrichment gate emits annotated bank `$80`/`$82` review copies alongside the
enemy banks under `desktopApp/build/reports/asm-enrichment/src/`. It checks native
reset/NMI/IRQ vectors, full-width FastROM entry, all 45 state pointers, byte-field
RAM adjacency, request acknowledgement/counter paths and gameplay call order,
in addition to complete ROM parity and source-reference identity. These are
source/compiler contracts, not an emulator or gameplay certification.

### Pause and door-transition reading route

Start with `PauseCheck` in bank `$90`: the new-only Start input must pass the
power-bomb, frozen-time, door-transition, Ceres and game-state checks before
selecting state `$0C`. In bank `$82`, follow `GameState_C_Pausing_NormalGameplayDarkening`
through states `$0D`, `$0E` and `$0F`, then `MainPauseRoutine`. Its eight page
states are separate from `GameState`. `Handle_PauseScreen_StartButton` begins
unpause via `$10`, `$11` and `$12`. Gameplay continues during the `$0C` and
`$12` brightness fades; interactive pause uses the menu/HUD path instead.

Pause and unpause hooks use a synthetic long return frame: `PHK` plus
`PEA return-1`, followed by indirect `JML`. The room hook returns with `RTL`;
separate bank/status saves remain to be restored by the wrapper. By contrast,
`GameState_9_HitADoorBlock` and `GameState_B_LoadingNextRoom` use `PEA` plus
indirect near `JMP`, and transition phases return with `RTS`.

For doors, follow `GameState_9_HitADoorBlock`, `DoorTransitionFunction_HandleElevator`,
`GameState_A_LoadingNextRoom` and `GameState_B_LoadingNextRoom`. Then inspect
`DoorTransitionFunction_WaitForSoundsToFinish`, `DoorTransitionFunction_FadeOutTheScreen`,
`DoorTransitionFunction_ScrollScreenToAlignment` and
`DoorTransitionFunction_FadeInTheScreen_and_RunEnemies_Finish`. Sound-ring and
music-queue waits test queued requests, not whether playback has ended. Door
fades interpolate palettes rather than using the pause flow's brightness fade.

Alignment moves the camera's perpendicular axis one pixel toward a `$100`-pixel
boundary per unfinished call. An unaligned word load places the coordinate's
low pixel byte in A's high byte. `BIT #$FF00` tests alignment while preserving
the load's N flag for `BMI`; immediate BIT does not replace N/V. See the
[WDC CPU datasheet, table 5-5 note 2](https://www.westerndesigncenter.com/wdc/documentation/w65c816s.pdf#page=34).
A step reaching the boundary still returns; the following aligned call advances
the transition phase. Native tests pin the actual loads, immediate opcodes,
branches, return frames, eight pause pointers, fade criteria and queue masks.
The review output now also includes `bank_90.asm`. Upgrades from revisions
1–5 preserve native enemy edits and the authored Objectives pause hook with
byte-identical complete ROM output; Objectives and Fast Doors also compile on
the cross-bank rename stress baseline.

### Room loading and enemy-initialisation reading route

Start with `Load_Room_Header` and `Load_State_Header` in bank `$82`. The fixed
eleven-byte room header is followed by a condition-function stream in bank `$8F`.
`Room_State_Checking_Handler`, `RoomStateCheck_EventHasBeenSet` and
`Use_StatePointer_inX` explain how different payload lengths are consumed.
An unsuccessful condition returns to the scan loop with `RTS`; selecting a state
discards that synthetic two-byte return and exits with `RTL`. The default state
header follows its function word inline: `Use_StatePointer_inX` stores X itself,
not a pointer dereferenced from X.

The selected state supplies separate enemy-population and enemy-set pointers.
The population contains placements, flags and two parameters; the set supplies
graphics/palette bindings. `Load_State_Header` assembles long resource pointers
with overlapping word stores, and caches the room-main callback. It does not
load every state field or decompress the level by itself.

Follow `CreatePLMs_ExecuteDoorASM_RoomSetupASM_SetElevatorStatus` in bank `$82`:
attempt each six-byte PLM record until its zero-ID terminator, then execute door
ASM followed by room setup ASM, including when the PLM list is absent/empty.
Bank `$8F`'s `Execute_Door_ASM`, `Execute_Room_Setup_ASM` and
`Execute_Room_Main_ASM` distinguish the three callback paths and their near/long
return frames. The main wrapper relies on the gameplay caller's register mode
and does not preserve processor status like the other two wrappers.

In bank `$A0`, read `Load_Enemies`, `ClearEnemyData_ProcessEnemySet` and
`Initialise_Enemies`. The base-record clear counts `$0800` bytes, decrementing
twice per word; the later tile/extra-RAM clear counts `$1400` **word writes**,
decrementing once per word and clearing `$2800` bytes at `$7E:7000..97FF`.
For each `$10`-byte population record, the initializer fills a `$40`-byte runtime
slot from header defaults and placement data before calling Init AI. The two
population parameters reach `Enemy.init0` / `Enemy.init1`. The separate generic
init word at population offset `$06` temporarily occupies `Enemy.instList`;
Zoomer's Init AI reads its low two bits as orientation, not an instruction pointer.
Header health is only
the pre-Init-AI default. Init AI returns through the earlier helper `JSL` frame.
The post-call code resets/selects the placeholder spritemap, advances both
cursors, and consumes the `$FFFF` terminator's trailing required-kill byte only
on the nonempty-list tail. The immediate-empty path skips those tail stores.

Finally inspect `DoorTransitionFunction_LoadSpritesBGPLMsAudio_RunDoorRoomASM`
in bank `$82`. Its object/setup/enemy call order and IRQ-driven transfer/scroll
waits connect these pieces. It can remain inside one loading phase until IRQ
signals completion, then runs PLMs and explicitly waits for NMI before scheduling
the next phase. The original PLM/scrolling visibility caveat is retained.

The gate now also emits `bank_8F.asm`. Independent checks read the Landing Site's
actual ordered condition records, inline default state, state-resource pointers,
six-byte PLM records, three enemy population records and kill-count terminator.
They also pin callback instruction encodings, Init AI bank/return handling, both
clear-loop counters, field-copy/stride contracts and IRQ wait branches. This
complements full-ROM parity and the complete source-reference audit; it does not
execute a CPU or certify runtime gameplay. Upgrades from baselines 1–6 preserve
authored enemy tuning and the Objectives module with identical full-ROM output.

### Enemy scheduling and instruction-script reading route

In bank `$A0`, start at `Determine_Which_Enemies_to_Process`, then
`Main_Enemy_Routine`. The active and interactive lists contain runtime slot
offsets, not header IDs. They have independent byte cursors and `$FFFF`
terminators. Property `$0800` and the per-enemy frozen-AI bit `$0004` bypass the
ordinary viewport filter; property `$0400` excludes interaction, not active AI.
The global offscreen-processing path still filters empty, respawn and deleted
slots. Its extra interaction-array store at the active cursor is retained and
explained, not silently simplified. Viewport checks use X hitbox radius but
fixed Y margins, not a general rectangle intersection.

Main AI processing distinguishes collision eligibility, pre/post-AI paralysis
checks, global time freeze, the per-enemy AI selector and drawing eligibility.
For example, the tangible-enemy invincibility timer decrements before freeze
checks; that branch bypasses the pre-AI paralysis check. An AI selector of zero
uses header offset `$18`; otherwise the **lowest set bit** selects subsequent
words (`$1A`, `$1C`, `$1E`, ...). The global-time-freeze path instead uses the
separate header word at `$20`. The inline helper supplies the AI bank and
tail-jumps through `EnemyAIPointer`; AI returns with `RTL` through the earlier
`JSL` frame. With no enemies to process, the common sprite-object/counter tail
still runs. Its execution counter is not an NMI frame counter.

Follow `ProcessEnemyInstructions` for animation scripts. A pre-decremented
`Enemy.instTimer` must reach zero before fetching a word; an initial zero wraps
to `$FFFF`, rather than immediately fetching. Bit 15 distinguishes command
addresses from nonnegative duration words. A duration/spritemap pair consumes
four bytes and sets property-2 bit `$8000`; the no-update path clears that bit.
The per-enemy frozen-AI bit returns before the decrement. The command pointer's
bank comes from the caller; the interpreter separately selects the data bank
using the enemy's bank field.

`PHK` / `PEA .loop-1` / indirect `JML` creates the command's synthetic long
return frame. Ordinary command `RTL` resumes the fetch loop. Read
`Instruction_Common_GotoY`, `...TimerInY`,
`...DecrementTimer_GotoYIfNonZero`, `...Sleep`, `...WaitYFrames` and
`...DeleteEnemy`, plus their `Instruction_CommonA3_` copies in bank `$A3`.
An `$812F` word in an A3 enemy's script executes A3's local Sleep copy, not the
same-numbered A0 copy. Sleep, Wait and Delete replace only the return **word**,
preserving the synthetic A0 bank byte, to exit via
`ProcessEnemyInstructions_return` and its `PLB` / `RTS`. Sleep rewinds the saved
cursor to itself without installing a timer or spritemap. Wait saves the next
cursor and its own instruction timer; the loop-count commands instead use
`Enemy.loopCounter`. Delete sets property `$0200`; a later selection pass clears
the ID. These command exits do not take the duration-pair marker update.

Finally, `CheckIfEnemyIsOnScreen` and `AddEnemyToDrawingQueue` explain the
separate drawing path. Extended-spritemap enemies bypass that viewport helper;
visibility/deletion flags and explicit drawing suppression still gate queuing.
The queue helper appends a slot offset to one of eight layer queues. Actual OAM
emission happens later.

Independent contracts pin compiled AI-header offsets, all eight drawing-queue
pointers, the AI bank/return sequence, interpreter return frames and all six
reviewed command copies in both banks. Complete-scope guards cover eligibility,
selector priority, timer and marker paths; a separate arithmetic test checks all
nonzero 16-bit selectors and timer wraparound. These remain source/compiler and
arithmetic checks, not CPU emulation. Updates from baselines 1–7 preserve authored
enemy tuning and the Objectives module with byte-identical complete ROM output.
The test-only cross-bank stress recipe now also renames the main enemy routine
and interpreter, checking dependent local-label references from other banks;
Objectives and Fast Doors compile against this 18-rename baseline as well.

### PLM runtime and item-lifecycle reading route

In bank `$84`, start at `Spawn_Room_PLM`. A six-byte room population row contains
a PLM header address, byte X/Y block coordinates and a word argument. The spawner
scans forty word-indexed runtime slots from `$4E` down to zero, converts
`Y * room width + X` into the level-data byte offset and initializes the parallel
slot arrays. The PLM header's first word is setup code and its second word is the
initial instruction list. Setup runs with X pointing at the header and Y holding
the runtime slot. Exhaustion returns carry set; success explicitly clears carry.

`PLM_Handler` runs only while bit 15 of `PLM_Flag` is set. It resets the shared
draw-tilemap cursor once and processes occupied slots from high to low.
`PLM_Index` preserves the current slot because dispatched code may reuse X.
`Process_PLM` calls the pre-instruction every eligible pass, then pre-decrements
the 16-bit instruction timer. Only a result of zero advances the list; an initial
zero wraps to `$FFFF`.

An instruction-list word with bit 15 set is a bank-`$84` command address.
`PEA .loop-1` plus indirect near `JMP` gives the command an RTS return to the next
fetch. `Instruction_PLM_Sleep` and `Instruction_PLM_Delete` instead remove that
synthetic return, so their RTS exits `Process_PLM`; sleep parks the cursor on
itself while delete clears the ID that owns slot liveness. A nonnegative list word
is a frame duration followed by a draw-instruction pointer. It immediately updates
level data, derives block coordinates and queues visible tilemap work. A zero
duration also wraps on the next pre-decrement rather than advancing immediately.

`Calculate_PLM_Block_Coordinates` halves the stored level-data byte offset, divides
the linear block number by room width and publishes quotient Y plus remainder X.
The six NOPs are the hardware divider's result latency, not arbitrary padding.

For placed items, `Instruction_PLM_GotoY_ifRoomArg_ItemIsCollected` interprets the
room argument as a global collected-item bit. A set bit follows the empty-item
target; an unset or negative argument continues the visible pickup path.
`Instruction_PLM_SetRoomArg_ItemCollected` sets that bit before the reward.
`InstList_PLM_MissileTank_0` is the concrete reading route: test persistence,
install the pickup continuation and wait-for-trigger pre-instruction, then set the
bit, clear queued music and award five missiles.

Independent contracts pin the PLM RAM arrays, forty-slot bound, compiled synthetic
return bytes and the missile tank's six-word route. Complete-scope guards cover
spawning, coordinate division, handler order, timer/command dispatch, terminating
commands and item-bit reads/writes. Arithmetic tests cover slot enumeration,
coordinate boundaries, timer wraparound and all 512 collected-item bits. These are
source/compiler and arithmetic checks, not CPU emulation. Updating a frozen v8
baseline preserves authored enemy tuning and modules with byte-identical ROM output.

### PLM drawing and VRAM-upload reading route

Continue in bank `$84` at `Process_PLM_Draw_Instruction`. Each draw entry starts
with a run header: bit 15 selects a vertical column rather than a horizontal row,
and the low byte is the block count. The following words replace complete
`LevelData` block words. A row advances two bytes per block; a column advances
`RoomWidthBlocks * 2`. A zero word ends the instruction. Otherwise its two bytes
are signed X/Y offsets relative to the PLM's original block, followed immediately
by another run header.

`DrawPLM_HardCoded` supplies the native BG1 screen bases and falls through to
`DrawPLM`. That renderer clips each run to the camera's update window before it
reserves VRAM-write records. Horizontal runs use paired top/bottom tile rows;
vertical runs set the `$8000` VRAM increment flag and use adjacent tile columns.
Runs crossing a BG1 screen boundary need four records, while a run contained in
one screen uses `PartiallySetupVRAMWriteTableEntries_SingleScrnPLMDrawTilemap` to
create two. Offscreen runs still changed level data in the earlier interpreter,
but do not consume staging or upload space.

At `DrawPLM_loopHorizBlock` and `DrawPLM_loopVertBlock`, the low ten bits of each
level word select one of the four-word metatiles in `TileTable`; multiplying by
eight reaches its top-left, top-right, bottom-left and bottom-right words. Bits
`$0400` and `$0800` reorder those quadrants and toggle the tilemap's `$4000`
horizontal and `$8000` vertical flip bits. Each block consumes eight bytes in the
`$200`-byte `PLMDrawTilemap` staging buffer. Each paired VRAM record copies four
bytes per block.

`Calculate_PLMDrawTilemap_VRAMDestination` combines the visible row, wrapped
32-column coordinate, BG1 bases and `BG1XOffset` bit 8. That scroll bit and the
column `$10` boundary choose which `$400`-word screen half receives the upload.
Independent contracts pin the staging/VRAM RAM addresses, run-header and signed
offset encodings, metatile masks and flip XORs, eight-byte cursor advance and
`$0200` cap. Source contracts separately pin horizontal/vertical clipping and the
two-record destination setup. Updating a frozen v9 baseline preserves authored
enemy tuning and modules with byte-identical complete ROM output.

### NMI presentation and DMA-setup reading route

In bank `$80`, begin at the serviced-request branch of `NMI`. After the queued
VRAM write/read consumers, it calls `UpdateOAM_CGRAM`,
`TransferSamusTilesToVRAM`, `ProcessAnimatedTilesObjectVRAMTransfers` and
`Update_IO_Registers` in that order. These routines present the software state
prepared by the main thread; the no-request NMI path skips all of them.

`UpdateOAM_CGRAM` configures channel 0 for the complete `$220`-byte OAM image and
channel 1 for the `$200`-byte CGRAM image, resets both hardware destinations, and
starts the two channels together. `TransferSamusTilesToVRAM` consumes independent
top/bottom requests. Each definition has a 24-bit source followed by two sizes;
the second size may be zero, otherwise its source immediately follows part 1.
The top destinations are `$6000/$6100` and the bottom destinations are
`$6080/$6180` in VRAM word addressing.

`ProcessAnimatedTilesObjectVRAMTransfers` visits six word-indexed slots from
`$0A` down to zero. A nonzero object ID keeps the object alive; a nonzero source
offset is the one-frame upload request. Successful DMA clears only that source,
so the same prepared graphics are not uploaded twice.

`Update_IO_Registers` finally copies the CPU/PPU shadows to hardware. Scroll and
Mode 7 values use the PPU's two-write latches. The Mode 7 matrix/origins are sent
only if the real or Ceres fake BG-mode value selects mode 7. Gameplay copies of
the main-screen and colour-math values record what this NMI actually presented.

Also read `SetupHDMATransfer`, a utility used by loading and cutscene paths. Its
call sites place an eight-byte descriptor directly after `JSL`: channel, DMA
mode, B-bus target, 24-bit source and 16-bit size. The helper writes the selected
`$43x0` block, advances the stacked return address over those bytes, and returns
without starting DMA. The caller subsequently writes `$420B` or `$420C`.

Complete-scope guards pin all 296 executable/label lines. Focused contracts cover
the inline descriptor length and channel offsets, complete OAM/CGRAM sizes,
Samus VRAM destinations and the six animated-tile slots. A current-source parity
case verifies the additions remain byte-identical after assembly.

### Controller input and binding ownership reading route

Continue in bank `$80` at `ReadControllerInput`, called near the end of the
serviced NMI path. It waits for automatic joypad polling to finish, publishes the
16-bit held mask, and calculates real new presses as
`current AND (current XOR previous)`. `DP_Controller1New` remains edge-only.
`DP_FakeController1New` initially receives those same edges, then receives the
entire unchanged chord when the initial/subsequent repeat timer expires. Releasing
or changing any button reloads the longer initial delay.

The conditional debug tail repeats that bookkeeping for controller 2. It also
guards the Start+Select+L+R soft reset while an SPC upload is active and retains
the original controller-1 debug chords. These paths are documented as preserved
runtime behavior, not recommended editor-facing controls.

For editable bindings, move to bank `$82`. `GameOptionsMenu_ControllerBindings`
converts the seven live action masks into compact indices: X=0, A=1, B=2,
Select=3, Y=4, L=5 and R=6. The parallel action-address table orders them as
shot, jump, dash, item select, item cancel, aim up and aim down.
`Save_GameOptionsMenu_ControllerBindings` performs the reverse conversion and
writes the live RAM words. The reset routine restores X/A/B/Y/Select/R/L.

`GameOptions_ControllerSettings_SetBinding` deliberately maintains a permutation
of those seven buttons. It finds the other action that owns the newly selected
button and exchanges the two compact indices. Thus assigning Select to Item
Cancel moves Item Cancel from Y to Select and moves Item Select from Select to Y;
the `$4000/$2000` project diff is the intended swap, not an ASM-version overwrite.

Complete-scope guards pin 302 executable/directive/label/data lines, including
the input-edge formula, default masks, action order, hardware-bit table, circular
six-owner search and final exchange. Focused permutation tests and the current
full-source parity case verify that the documentation changes no ROM bytes.

### Save/SRAM mirror and checksum reading route

In bank `$81`, begin at `SaveToSRAM`. The routine first refreshes the WRAM save
mirror: the `$60`-byte equipment/options region, the current area's `$100`-byte
explored-map slice, save station and area. It then selects one of the three SRAM
slot offsets from `SaveSlotOffsets`, copies the complete mirror, and accumulates a
16-bit wrapping checksum. Two checksum copies and two bitwise complements protect
each slot; this is duplication for validation, not four independent checksums.

Follow `LoadFromSRAM` for the reverse path. It stages SRAM in the WRAM mirror and
validates the first checksum/complement pair before trying the second. Only a
successful pair commits equipment, map and location to live state. If both pairs
fail, the routine clears that slot in SRAM and returns carry set; untrusted staged
bytes never become live game state. The slot table values `$0010`, `$066C` and
`$0CC8` are separated by `$65C` bytes.

Complete-scope guards pin all 154 executable/data/label lines. Focused tests cover
slot spacing, complement arithmetic and preservation of existing comments. An
explicit revision-15 upgrade case verifies the added prose does not alter the ROM.

### Samus health, damage and reserve reading route

Start in bank `$91` with `Restore_A_Energy_ToSamus`: main-tank overflow moves into
reserve, reserve clamps at capacity, and the first nonzero reserve fill enables
automatic mode when it was off. `Deal_A_Damage_to_Samus` is the raw-damage path;
it deliberately performs no suit reduction, ignores the retained 300-damage
sentinel, respects frozen time, and clamps lethal subtraction to zero.

In bank `$90`, `HandlePeriodicDamageToSamus` is the separate signed 16.16 path.
Varia halves and Gravity quarters the complete pending value before fractional
energy is subtracted; its borrow flows into whole energy. Every return consumes
the pending words, including frozen time. `LowEnergyCheck` owns the warning-sound
state around the 31-energy threshold, while
`HandleSamus_AutoJumpTimer_HurtFlashCounter_PrevInputEnergy` compares current and
previous energy to start hurt flashing without mistaking restoration for damage.

Finish in bank `$82`. `HandleSamusRunningOutOfEnergy_and_IncrementGameTime` chooses
automatic reserve refill when enabled and nonempty, otherwise begins the normal
death transition only from gameplay state 8. Its shared tail also advances the
regional frame count and cascades seconds/minutes/hours, clamping at 99:59:59:59.
`Reserve_Tank_Auto_Refill` transfers one unit per call and queues its sound every
eight serviced NMI frames. Guards pin 285 source lines; focused arithmetic and an
explicit revision-16 upgrade case protect these contracts.

### Projectile lifecycle and data-record reading route

In bank `$90`, read `Reset_Projectile_Data`, then `Clear_Projectile`. Ten slots use
word offsets `$00..$12`; the first five are ordinary projectiles and the last five
are bombs. A zero instruction pointer marks a slot inactive. `Handle_Projectiles`
walks those offsets backward, calling the bank-$90 pre-instruction before the
bank-$93 instruction handler and reloading the shared index afterward.

`Kill_Projectile` moves a beam to its leading collision edge before converting it
to an explosion. Missiles convert in place; other categories are cleared. Move to
bank `$93` for `InitializeProjectile`: direction selects a record pointer, beam
type selects charged/uncharged tables, and non-beam type selects its own table.
The record supplies damage, instruction list and first-frame collision radii.
`InitializeBomb` uses the same non-beam table but has one instruction-list pointer.

Finally, `Initialize_Beam_Missile_Explosion` changes beams to category `$07` and
missiles/supers to `$08`. It selects distinct instruction lists and impact sounds;
cinematics suppress the missile sound. Super missiles additionally start quake
type `$14` for 30 ticks. Cooldowns of 21 or more become 20, shorter values remain
unchanged, and every resulting explosion receives damage 8. Guards pin 287 lines;
focused boundary tests and an explicit revision-17 upgrade case accompany the
current full-source/ROM parity check.

### Ammunition restoration reading route

In bank `$91`, follow `Restore_A_Missiles_ToSamus`. A pickup first updates the live
count. Overflow beyond normal capacity moves into the otherwise rarely used
`ReserveMissiles` word; live missiles then clamp to maximum. Reserve missiles cap
at the lesser of 99 and normal missile capacity. A pickup that remains below
normal capacity does not change the reserve word.

`Restore_A_SuperMissiles_ToSamus` and `Restore_A_PowerBombs_ToSamus` are simpler:
they add directly to the live count and clamp only values strictly above maximum.
Equality returns without a redundant clamp store. The three guarded scopes cover
75 source lines, with arithmetic tests for under-capacity, overflow, 99-cap and
exact-maximum behavior. Updating revision 18 adds only these comments.

### Projectile cooldown and slot-reservation reading route

In bank `$90`, start at `Handle_Samus_Cooldown`. Positive cooldowns tick toward
zero, negative values canonicalize to zero, and zero returns unchanged. Frozen
time instead refreshes the cooldown to 32 every call.

Then compare `Check_if_Samus_Can_Fire_Beam` and
`Check_if_Samus_Can_Fire_Missile`. Both inspect only the cooldown's low byte and
reserve ownership before construction by setting cooldown to one, incrementing
the ordinary projectile counter and returning carry set. Beams and normal
missiles allow counts below five. Super missiles require a count below four so a
second slot remains for their linked projectile. Carry clear means no reservation
occurred. Guards pin 58 source lines; revision-19 migration checks keep output
byte-identical.

### Projectile instruction and drawing reading route

Continue in bank `$93` at `ProjectileInstructionHandler`. It decrements the active
slot's timer; expiry loads the instruction cursor. Negative words are bank-$93
commands. The handler advances Y past the opcode and pushes a synthetic near
return to its loop, so an `RTS` command may consume arguments or replace Y.
`Instruction_SamusProjectile_Delete` deliberately discards that return and exits
the long handler after clearing the slot. `Instruction_SamusProjectile_GotoY`
replaces Y with its word argument and returns to interpretation.

Nonnegative words are eight-byte timed frames: duration, spritemap pointer,
byte-sized X radius, byte-sized Y radius and the next cursor. `DrawProjectiles`
visits the five ordinary slots. Uncharged ordinary beams alternate visibility by
slot group and frame parity; spazer/plasma use frame-counter bit 1. Categories
`$03+` are left for `DrawBombsAndProjectileExplosions`, which visits all ten slots,
hides power bombs with zero timers, and culls ordinary coordinates from -48 through
303 pixels horizontally. Both paths account for the Ceres rotating room and reload
the shared slot after drawing code repurposes X. Guards pin 178 source lines;
focused record, slot, category and culling tests accompany the revision-20 update.

### Uncharged and charged beam firing reading route

In bank `$90`, start at `Fire_Uncharge_Beam`. Hyper Beam redirects immediately;
ordinary beams first reserve cooldown/counter ownership, then scan the five normal
slots for a zero damage word. Origin/direction is pose-dependent. Successful setup
adds the live flag to equipped beam bits, chooses sound and bank-$93 projectile
data, then probes collision at zero velocity before installing motion.

Cooldown selection has an important split. With Charge Beam equipped—or for a new
shot edge—the routine uses `ProjectileCooldowns_Uncharged`. Without Charge Beam,
a held auto-fire continuation uses `BeamAutoFireCooldowns`. Both byte tables are
indexed by the low six projectile-type bits. Non-wave beams destroyed by their
spawn-point collision return before motion; surviving combinations select one of
twelve pre-instruction pointers and receive directional velocity.

`FireChargeBeam` follows the same reservation, slot, origin and collision structure.
It retains only equipment bit `$1000` and the low beam combination, then adds live
`$8000` and charged `$0010`. Despite its name, this routine deliberately also uses
`ProjectileCooldowns_Uncharged`; the projectile type remains charged. Charged wave
combinations use the shared wide-wave handler, non-wave combinations use the
straight handler, and completed construction starts a four-tick glow. Together the
two guarded scopes pin 211 source lines; revision-21/22 upgrades add comments only.

Continue at `InitializeProjectilePositionDirection` for the shared pose-to-shot
bridge. A one-shot transition direction is consumed before the current pose record;
normal direction bytes have a zero high nibble. Marker `$10` retries with the last
different pose, while any unresolved special marker rolls back the projectile-count
reservation and returns carry set. Direction selects signed origin offsets, with
running and poses `$75/$76` using the alternate tables; the pose Y offset is then
subtracted from the projectile's world Y.

`FireHyperBeam` still uses the ordinary beam reservation and five-slot scan, but
constructs fixed type `$9018`, forces damage 1000 and installs Hyper Beam behavior.
It seeds cooldown, charged glow and all three flare components. Follow that state
through `HandleChargingBeamGraphicsAudio`: ordinary charging begins drawing at 15
ticks, queues its sound at 16 and adds both spark components at 30. Delay-script
bytes `$FF` and `$FE` mean restart and step backward. Hyper Beam counts its three
components down instead. `DrawFlareAnimationComponent` resolves facing, pose,
direction and running offsets, temporarily transforms coordinates in rotating
Ceres, and submits only byte-page-zero screen Y coordinates. These three revisions
guard 369 lines and explain both shot construction and its complete presentation.

### Beam spawn collision and reflection reading route

Continue at `InitialBeamBlockCollision_NoWaveBeam`. The low direction nibble
selects ten vertical, diagonal and horizontal entries while X temporarily holds
the table offset, so each helper reloads the firing slot from `ProjectileIndex`.
Diagonal shots probe horizontally first and skip the vertical probe on collision.
Left-facing helpers seed signed X velocity -1 because firing otherwise reaches
this check with zero velocity. `InitialWaveBeamBlockCollision` has the same
direction grouping and axis priority, but calls the wave-aware movement helpers.

At `ProjectileReflection`, scratch `$14` identifies the reflected slot and category
bits distinguish beams, missiles and supers. A beam rebuilds velocity/data and
selects charged behavior from its low beam nibble. A missile reinstalls its data,
pre-instruction and `$00F0` launch accumulator. A super first clears the linked
slot named by its variable low byte, then returns through the same launch path so
a fresh link can be constructed. Revision 48 guards all 118 lines in this route.

### Missile and linked-super firing reading route

Continue at `HUDSelectionHandler_Missiles_SuperMissiles`. A current or retained
new-shot edge calls the shared reservation gate before checking ammo and damage-word
occupancy. Zero ammo or no zero-damage slot decrements the counter to undo that
reservation. Once pose origin succeeds, the routine starts a 20-tick interaction
window, consumes one ammo unit, encodes HUD item 1/2 as category `$01/$02`, and adds
the live flag. Cinematics suppress the firing sound but not construction.

Velocity and bank-$93 data are initialized before selecting normal- or super-missile
movement. The category chooses its byte cooldown. Auto-cancel clears HUD selection
immediately; otherwise firing the final unit clears it. `Spawn_SuperMissileLink`
finds a second normal slot, marks category `$02` plus the link flag, copies primary
position/direction, and installs link data/behavior. Its word offset is packed into
the primary variable's low byte, preserving the high byte, and the projectile count
increments for that second owned slot. Guards cover 148 lines; focused tests protect
ammo rollback, type encoding, selection clearing and the link back-reference.

For missile motion, start at `InitializeMissileVelocities`: it deliberately passes
base speed zero through `InitializeProjectileVelocities`, which clears subpositions
and dispatches the low direction nibble through ten pointers. `AccelerateMissile`
uses the projectile variable high byte as its initialization marker. Before it is
set, each update adds `MissileInitializedBitset`; the crossing update installs
directional velocity and creates a super-missile link. Later updates select signed
X/Y pairs from `MissileAccelerations` or `SuperMissileAccelerations`.

The eight directional helpers preserve a notable original quirk. Reads such as
`ProjSpeed_SubDistanceSamusMovedRight+1` and `CameraYSubSpeed+1` are unaligned:
their low and high bytes come from adjacent RAM fields. The comments describe the
actual shifts/additions, including the contaminated low byte, rather than treating
them as clean recent-movement words.

Finish at `SuperMissileLink_VerticalBlockCollisionDetection` and its horizontal
counterpart. Only initialized categories `$0200/$0800` participate; the primary
variable low byte identifies the link. A speed magnitude of at least `$0B00`
positions the link behind the primary and performs an extra missile collision
probe. Slower live supers synchronize the matching coordinate directly. Explosion
category `$0800` clears the link on both paths. Revisions 31–33 guard 348 lines;
focused tests pin initialization, direction dispatch, unaligned-byte behavior,
the 11-pixel threshold and explosion cleanup.

Continue backward to the projectile pre-instructions for the per-frame motion loop.
Non-wave beams and ordinary missiles honor the direction high nibble as a deletion
flag, emit trails every four updates, add direction-indexed acceleration, move
horizontal before vertical for diagonals, and cull against the expanded viewport.
Missiles additionally run `AccelerateMissile`. Super missiles emit trails every two
updates and maintain the link after each moved axis; deletion or offscreen culling
scans all five ordinary slots and clears every category `$0200` entry. A link-side
deletion performs the same sweep.

Wave beam variants join `WaveBeamSharedPreInstruction`, using wave-specific block
movement. Charged/spazer/plasma paths emit trails every four updates; uncharged
ice-wave uses three and falls through to the shared mover. Hyper Beam jumps there
without either trail-entry path. `DeleteProjectileIfTooFarOffScreen` retains only
screen-relative X/Y in `[-64, 320)` and reports deletion through carry. Finally,
`InitializeBeamVelocities` selects cardinal/diagonal base speed by beam combination
before joining the shared directional helpers. Bomb and power-bomb pre-instructions
run fuse/effect handling and block collision in the same update. Revisions 34–36
guard 344 lines and close the main ordinary projectile motion path.

The visible tail continues at `Spawn_ProjectileTrail`. Beam type indices use their
low six bits; missile/super categories map to `$20/$21`. Eighteen paired slots are
scanned from `$22` down, with the left timer owning pair liveness. Allocation sets
both timers to one, installs independent left/right scripts and seeds position from
the source projectile.

`HandleProjectileTrails` interprets both halves separately. Timers pre-decrement;
negative words dispatch bank-$90 commands through a synthetic return, while a
nonnegative duration is followed by tile/attribute data and zero ends that half.
Visible halves append four-byte low-OAM entries only below the `$200` cursor cap
and when both screen coordinates fit byte page zero. Frozen time redraws active
halves without changing timers, cursors, tiles or scripted positions. The three
position commands move one half vertically by one pixel. Revision 37 guards all
220 executable/label lines in this allocation/interpreter/drawing route.

### Beam charge and special-beam-attack reading route

Return to `HUDSelectionHandler_Nothing_PowerBombs`. It snapshots charge before
each update. Hyper Beam or a loadout without Charge Beam fires while shot is held.
With Charge equipped, the first held tick fires an uncharged shot and begins charge;
release below 60 fires uncharged, while 60 or more fires charged. At 120 ticks,
held input attempts an SBA every update. A pending pose-transition direction forces
the same release decision immediately. SBA carry clear preserves charge for retry;
success clears flare state and restores the suit palette.

At `FireSBA`, power bombs must be selected. The low equipped-beam nibble indexes
cost and dispatch tables; only pure wave, ice, spazer and plasma have constructors,
each costing one power bomb. Cost is committed before dispatch and underflow clamps
to zero. Empty inventory clears HUD selection, while constructor carry flows back
to charge control.

Each constructor owns four ordinary slots and reuses the normal beam cooldown.
Wave starts at four signed square corners. Ice/plasma use cardinal angle bytes and
choose angular step +4/-4 from facing, rejecting a duplicate active attack. Spazer
creates two main charged projectiles plus two type-`$8024` trail projectiles through
the echo initializer. Their sounds are `$28/$23/$25/$27` respectively.

Follow ice into `ProjectilePreInstruction_IceSBA_Main`: four slots orbit Samus at
radius 32 while their regional timer counts down, then switch to ending behavior at
radius 40. The ending phase expands radius by eight per update and clears each slot
outside X `[-32, 288)` or Y `[16, 256)`. Both phases refresh cooldown two and clear
ordinary charge, preventing overlap. Revisions 38–40 guard 379 lines across input,
construction and the complete ice runtime.

For wave, follow `ProjectilePreInstruction_WaveSBA`. Its regional countdown and
direction flags own lifetime. Packed 8.8 X velocity and the variable-field Y
velocity steer toward Samus by `$40`, under retained limits `$F801/$0800`, before
being split into 16.16 position additions. Only slot offset six queues sound `$28`
when horizontal velocity crosses zero; every slot still trails and homes alike.

Plasma's `ProjectilePreInstruction_PlasmaSBA` calculates a Samus-centered orbit,
advances its byte angle by the facing-derived shared delta and dispatches through
the phase number stored in Y velocity. `PlasmaSBA_Phase0_Expanding` grows radius
to `$C0`; phase 1 contracts below `$2D`; phase 2 grows outward until X leaves
`[-32, 288)` or Y leaves `[16, 256)`. The projectile slot is preserved in Y while
X becomes the phase-table offset.

Spazer's main pre-instruction dispatches phase offsets 0/2/4 and treats slots 0/4
and 2/6 as cleanup pairs. Phase 0 circles Samus until angle `$80`, then starts at
radius `$A0` around a point 114 pixels above Samus. Phase 2 contracts by five to
the center, reverses angular direction and rotates angle by `$80`; phase 4 expands
until its radius crosses `$60` or it leaves the top. `FireEndOfSpazerSBA` separates
the pairs horizontally, converts the two main slots to special trail type `$8024`,
and installs a falling ending behavior that clears at screen Y `$F8`. Revisions
41–43 guard all 386 lines in the wave, plasma and spazer runtime paths.

### HUD selection and arm-cannon reading route

Continue at `HandleHUDSpecificBehaviorAndProjectiles`. Facing-forward poses 0 and
`$9B` run projectile handling directly. Other poses tick cooldown, process item
switching and dispatch one of 28 movement-specific handlers. Frozen time still
allows that HUD behavior to run but then suppresses `Handle_Projectiles`.

`HUDSelectionHandler_Standard` gives an active grapple priority over the selected
item and gives frozen X-ray state priority when grapple is inactive. Otherwise the
selection 0..5 dispatches beam/charge, missile/super, power-bomb, grapple or X-ray
behavior. Turning and transition poses may suppress ordinary handling, cancel an
active grapple or use the transition-supplied shot direction. Draygon pose `$DF`
uses morph-ball weapons; its other grabbed poses use the standard path.

`HandleSwitchingHUDSelection` gives a new cancel press priority, while a new select
press cycles through six candidates. Candidate handlers return carry set to skip
unavailable ammo/equipment and carry clear to accept; the always-available nothing
entry guarantees termination. Held cancel can assign the accepted item as the
auto-cancel owner. A changed selection resets arm-cannon settling state to one;
an unchanged selection advances it and clamps at two.

At `UpdateArmCannonIsOpenState`, selections map to closed/open bytes as
`0,1,1,0,1,0`. A state change writes desired open state and transition byte one
together through adjacent RAM fields. Opening advances frames 0 to 3; closing
advances 4 to 0. Reaching either endpoint clears the transition byte.

`DrawArmCannon` skips closed frame zero and odd invincibility-flicker frames. Its
pose record chooses orientation and signed per-animation X/Y offsets. A visible
coordinate in `[0, 256)` appends one low-OAM entry; tile orientation and transition
frame choose a bank-`$9A` source, then a seven-byte VRAM-write record transfers
`$20` bytes to `$61F0`. Revisions 44–47 guard all 549 lines of this HUD-selection,
state and renderer route.

### X-ray activation and pose-lifecycle reading route

Follow `HUDSelectionHandler_Xray` into bank `$91`'s `XrayHandler`. It does nothing
when time is already frozen or Dash is not held. `XraySetup` must return carry set
before the window HDMA object is spawned. Setup rejects the special five-bomb/
cooldown-seven liquid case, landing poses `$A4..A7` and `$E0..E7`, non-gameplay
states, an active power-bomb effect, any vertical speed, and unsupported previous
or current movement types. Its table accepts standing/running/ran-into-wall as
standing class one and crouching as class two.

Success requests facing-specific pose `$D5/$D6/$D9/$DA`, freezes time, initializes
all 256 window entries, pauses enemy projectiles, PLMs, animated tiles and palette
FX, constructs the indirect HDMA regions and seeds beam angle `$40` right or `$C0`
left. The spawned object's existing setup-stage list then performs the BG tilemap
backup/build/transfer sequence. These paused systems are explicit owners, not a
generic side effect of merely selecting X-ray in the HUD.

`XraySamusPoseInputHandler` mirrors the angle around `$100` when opposite-direction
input begins a standing/crouching turn. It completes that turn only at animation
frame two, timer one, and commits pose history on both boundaries. In bank `$90`,
`SamusMovementHandler_Xray` maps facing-aware angle bands to five fixed Samus
frames while holding their timer at fifteen. `Set_NonXray_SamusPose` restores the
normal pose/movement/input handlers, compensates Y for a smaller restored radius
and resumes all four paused subsystems. Treating turning as standing preserves the
original X-ray stand-up glitch. Revision 54 guards all 402 lines in this lifecycle.

### Grapple launch, connection and release reading route

`HUDSelectionHandler_Grappling` reaches bank `$9B`'s `GrappleBeamHandler`. The
handler ticks pose-change auto-fire, clears the per-update connected bit, rejects
incompatible poses and jumps through `GrappleBeam_Function` using a synthetic near
return. After the selected state returns, it enables grapple liquid physics only
for active pre-cancel states below a valid room liquid surface and without Gravity
Suit.

Inactive grapple fires from either live or retained new-shot input. At
`GrappleBeamFunction_Fire_GotoCancel`, ordinary pose records supply direction and
Y offset; Draygon-held poses derive three directions per facing from the D-pad.
Direction selects extension velocity and angle. Running and non-running tables
independently place origin/start/endpoint and flare. The shared tail clears swing
and collision state, starts length zero with delta twelve, initializes segments,
takes drawing/palette ownership and enters `GrappleBeamFunction_Firing`.

Extension stops at length `$80`, checks enemies before blocks, and accepts only a
valid grapple reaction. Connection reverses length delta to -8 and selects locked,
swinging or wall-grab behavior. Locked and wall-grab states continuously revalidate
their endpoint. Swinging processes D-pad length, angular acceleration, velocity,
kick, movement and special angles before rechecking enemy/block attachment and
synchronizing Samus. Releasing wall grab opens a thirty-update, sixteen-pixel
wall-jump probe window.

Common cancellation clears grapple/flare state, restores palette/drawing and runs
post-grapple collision correction. A zero-velocity release at angle `$8000` uses
`GrappleBeamFunction_Dropped`, which selects standing/crouching recovery and clears
motion. A successful wall jump requests pose `$83/$84` with command six. Other
swing releases call `PropelSamusFromGrappleSwing`: angular magnitude and endpoint
sine produce 16.16 Y speed plus decelerating X base speed, intentionally excluding
extra kick velocity. `GrappleBeamFunction_ReleasedFromSwing` keeps that new motion
while retiring grapple ownership. Revisions 55–57 guard all 782 lines in this route.

### Shinespark trigger, flight and crash reading route

Start at `TriggerShinesparkWindup`. It clears ordinary motion, seeds boost/extra-run
state, installs a thirty-tick windup and consumes any beam charge. At windup expiry,
`SamusMovementHandler_ShinesparkWindup` chooses pose `$CB/$CC`, installs vertical
flight and clears horizontal speed echoes. The vertical, diagonal and horizontal
handlers refresh contact damage/hurt flash, sample echoes, run their required axes,
then call `EndShinesparkIfCollisionDetectedOrLowEnergy`. Energy drains by one only
when the pre-drain value is at least thirty; energy below thirty or a published
solid-enemy collision begins the crash and returns carry set.

`Shinespark_Horizontal_Movement` accumulates and caps extra-run speed at fifteen,
tests solid enemies before block movement and clamps previous X to fifteen pixels
from current X. `Shinespark_Vertical_Movement` caps integer speed at fourteen,
negates it for upward travel and clamps previous Y only after movement more than
fourteen pixels upward. The shared ending path clears flight state, seeds the two
crash echoes and installs the circle controller and drawing handler.

Follow `SamusMovementHandler_ShinesparkCrash_EchoesCircleSamus` through phases
0/1/2: radius grows to sixteen, angles rotate until the retained counter reaches
`$80`, then radius shrinks to zero. A thirty-tick hold leads to
`ShinesparkCrash_Finish`, which fills available ordinary projectile slots toward
five with outward type-`$8029` echoes and requests the normal facing pose.
`ProjectilePreInstruction_SpeedEcho` grows distance by eight and clears offscreen
echoes; its retained low-byte wrap at distances `$F8..$FF` is documented as an
original bug. Revisions 49–51 guard all 555 lines of this lifecycle.

### Crystal Flash reading route

Begin at `CrystalFlash`. Before game state `$28`, held input must exactly equal
`$0430 | ShotBinding`; later states skip only that input test. Activation also
requires zero vertical speed, energy below 51, no reserve energy, and at least ten
missiles, supers and power bombs. Pose `$D3/$D4` must resolve to movement type
`$1B` before the routine installs special input, palette and movement state.

`SamusMovementHandler_CrystalFlash_RaiseSamus_GenerateBubble` raises Samus two
pixels for ten updates (twenty total), then centers/spawns the HDMA bubble and
switches to ammo consumption. The dispatcher consumes ten missiles, ten supers
and ten power bombs, one unit every eight serviced NMI frames, restoring fifty
energy each time for a nominal 1500 total. The final power-bomb tick installs
`SamusMovementHandler_CrystalFlash_Finish`; it descends to the saved Y coordinate,
waits for movement type zero, clears the effect/palette and restores normal input.
Revision 52 guards all 207 lines in this route.

### Morph-ball bombs and power-bomb runtime reading route

In bank `$90`, begin at `HUDSelectionHandler_MorphBall`. Held shot with HUD item 3
selects power bombs; other selections use normal bombs. Releasing shot cancels a
nonzero charge/flare state and restores the suit palette. A successful normal-bomb
reservation scans offsets `$0A..$12`, creates category `$05` at Samus's position,
loads the regional fuse, bank-$93 data and bank-$90 pre-instruction, then selects
the category cooldown.

Power bombs reject while their signed global active flag is negative. A new shot
edge reserves a bomb slot, consumes ammo, sets the active flag to `$FFFF`, creates
category `$03` at Samus's position and installs its fuse behavior. Auto-cancel
clears HUD selection/request together; otherwise selection clears after the final
power bomb.

Follow `FireBombOrBombSpread`. Bombs equipment bit `$1000` is mandatory. Fewer
than 60 charge ticks or any active bomb tail into `FireBomb`. With full charge and
zero active bombs, controller bit `$0400` holds the spread until release or until
the timeout's `$C0` bits become set. Spread release creates the spread, restores
the suit palette and returns carry clear because it did not reserve one single
bomb slot.

`FireBomb` requires a real new shot edge. The first active bomb bypasses the
subsequent-bomb limit/cooldown checks; later reservations require a count below
five and cooldown low byte zero. Success increments bomb count and a provisional
cooldown that construction replaces. Failure cancels active charge presentation.

Finally, `HandleBomb` and `HandlePowerBomb` tick their regional fuses. At 15 ticks
remaining, both advance the animation cursor by `$1C`; at zero, a normal bomb
loads its explosion animation while a power bomb publishes its origin, enables
HDMA objects and spawns the global effect. Its slot timer becomes `$FFFF`. A later
zero-timer call waits for the global flag to clear before releasing the slot.
Together these five scopes guard 241 source lines; focused tests cover charge,
reservation, slot/category, fuse and effect-cleanup boundaries.

### Bomb-spread construction and movement reading route

Continue at `BombSpread`. It rejects duplicate construction when bomb slot zero
already uses spread behavior, then fills fixed offsets `$0A..$12` with five type-
`$8500` bombs centered on Samus. `BombSpreadData` supplies staggered fuse timers
120/110/100/110/120, symmetric packed horizontal velocities, base upward speeds
0/1/2/1/0 and the center bomb's fractional `$8000` Y speed. Timeout bits 6..7 add
0..3 to each base Y speed before negation, so longer charge strengthens the spread
without changing its shape.

At `ProjectilePreInstruction_BombSpread`, a direction high-nibble deletion marker
clears the slot; otherwise ordinary fuse/explosion handling runs before motion.
Gravity updates 16.16 Y velocity. Vertical collision restores the prior position,
then falling bombs reload their stored upward bounce while rising bombs stop.
Horizontal velocity packs direction in bit 15 and an unsigned 8.8 magnitude in the
remaining bytes. A wall collision undoes that update and flips bit 15, sending the
bomb away on the next frame. Revision 53 guards all 185 lines in this route.

### NMI VRAM-write and scrolling-DMA reading route

Continue in bank `$80` at `HandleVRAMWriteTable_ScrollingDMAs`, called from the
serviced-request path in `NMI`. Main-thread systems append seven-byte records to
`VRAMWrite`: a word byte count, 24-bit source and word VRAM destination.
`VRAMWriteStack` is the byte offset immediately after the last record. The
consumer writes a zero-size terminator there and walks from offset zero in exact
seven-byte strides; it clears the stack only after the queue has been consumed.

Each ordinary record runs DMA channel 1 in mode 1, alternating writes to `$2118`
and `$2119`. Destination bit 15 also chooses VMAIN `$81` instead of `$80`:
ordinary rows advance one VRAM word after each high-byte write, while columns
advance 32 words. This is how revision 10's vertical PLM records reuse the same
queue format as ordinary row writes. After that queue—even when it was empty—the
routine always checks the independent scrolling-column and scrolling-row flags.

Follow `ExecuteHorizontalScrollingDMAs` for BG1 and BG2 columns. VMAIN `$81`
turns the staged left/right tile halves into adjacent columns, advancing down the
tilemap between words. Each background first uploads its unwrapped segment, then
an optional wrapped segment with adjusted WRAM sources and VRAM destination.
The update flag is cleared before DMA so the prepared column is consumed once.

`ExecuteVerticalScrollingDMAs` uses VMAIN `$80` for BG1/BG2 rows. The prepared
destination receives the top tile row; OR `$20` selects the tilemap row 32 words
below it for the bottom half. The same top/bottom pair is repeated for an optional
wrapped segment. All staging buffers live in bank `$7E`, and every transfer uses
DMA channel 1. In the BG2 wrapped path, `SEP #$02` explicitly sets the processor
zero flag, so the following `BEQ` always skips the retained self-loop on a
conforming 65816; it is not a data-dependent runtime failure check.

Complete-scope guards pin all 219 executable/label lines, including the record
stride, source-bank overlap, VMAIN modes, paired destinations, wrap sizes and the
forced-status branch. Arithmetic tests cover queue boundaries, destination-mode
selection and row/column pairing. Updating a frozen v10 baseline is compiled
before and after migration to retain authored enemy tuning and modules with
byte-identical complete ROM output. These are source/compiler and arithmetic
contracts, not cycle-level DMA emulation.

### VRAM-read and audio-runtime reading route

Continue at `HandleVRAMReadTable` in bank `$80`. The serviced NMI path consumes
nine-byte `VRAMRead` records: a VRAM word address, DMA control byte, B-bus target,
24-bit WRAM destination and 16-bit byte count. The routine configures channel 1 for
VRAM-to-WRAM DMA, primes the VRAM read buffer through `$2139`, then advances by
nine bytes. `VRAMReadStack` is the byte offset after the final record.

The retained table terminator deserves care. The routine enters with an eight-bit
accumulator and writes one zero byte at the queue end, but changes to a 16-bit
accumulator before testing the source word. The upstream note observes that normal
producers queue only one read in a frame; the following byte must already be zero.
The enrichment documents and guards this historical mismatch rather than changing
it or implying that arbitrary multiple-record queues are safe.

For music, read `CheckIfMusicIsQueued` and `HandleMusicQueue`. The first scans all
eight queued timer words and reports only whether one is nonzero; it does not test
the active timer or SPC playback. The consumer decrements a signed active timer:
a positive value waits, zero dispatches the active entry and a negative value
loads the next ring slot. Ring offsets are even values `$00..$0E`. A nonnegative
entry sends its low seven-bit track number through `$2140`; a negative entry uses
its low byte to select a 24-bit `Music_Pointers` source for `UploadToAPU_long`.
Both paths suppress sound-effect handshakes for eight calls, but the upload path
loads a following ring entry on the next call rather than falling through directly.

The request side begins at `QueueMusicDataOrTrack_8FrameDelay`. It rejects demo
states, assigns eight calls of delay and checks the prospective producer against
the consumer before writing, retaining one empty slot in the eight-entry word
ring. `QueueMusicDataOrTrack_YFrameDelay` instead stores max(Y, 8) and advances
without a capacity comparison. That variant can overwrite an unread slot; callers
choose it specifically when replacing older music requests is acceptable. Both
use bit 15 of the request to distinguish music data from a track when consumed.

Sound-effect callers first select a library and a maximum outstanding count of
1, 3, 6, 9 or 15. The small wrappers preserve X/Y/status, use `XBA` to retain the
sound ID in A high and put the threshold in A low, then branch to
`QueueSound_Lib1`, `QueueSound_Lib2` or `QueueSound_Lib3`. Each common body rejects
requests at its threshold, when sounds are disabled, during demo states or during
an active power-bomb explosion. A successful insert advances the library's
producer modulo 16 and clears the new producer slot as a zero sentinel.

The retained `.queueFull` path calls `NOPRTS_8091A7`, compares the new ID with the
current producer byte and replaces it only for a numerically lower ID without
advancing. With consistent indices, the official thresholds reject a full ring
before this path, so it is documented as retained collision behavior rather than
the ordinary insertion policy.

Then follow `HandleSounds` in bank `$82`, called after each game-state handler.
Libraries 1, 2 and 3 independently use ports `$2141`, `$2142` and `$2143`, adjacent
state bytes and separate 16-byte rings. State 0 sends and consumes a queued sound;
state 1 waits for the SPC to echo its ID; state 2 holds the acknowledged request
for two calls before clearing it; state 3 waits for the echoed zero and can send
the next request immediately. If selected, state 4 is a separate delayed state
reset. During
music-imposed downtime, the dispatcher decrements the counter and keeps all three
ports and current-request mirrors clear without advancing these states.

`ResetSoundQueues` demonstrates the packed metadata layout: four word stores clear
the adjacent start, next and first two state-byte pairs, followed by one byte store
for the third state. Queue payload bytes and ports remain untouched; equal zero
indices make the three rings logically empty. Revision 12 guards all 230 runtime
executable/label lines, including the nine-byte VRAM stride, eight-slot music wrap,
state dispatch table, acknowledgement branches and overlapping reset stores.
Revision 13 adds 173 guarded producer lines for capacity, minimum-delay, wrap,
global-gate, insertion and numeric replacement paths. Focused tests cover the
record/ring boundaries and two-call/underflow behavior. Frozen v11/v12 migrations
are included in the periodic full historical gate; they need not run during each
authoring iteration. The comments themselves remain source-preserving and are
checked against the current disassembly independently.

### Applying an update

Expand the **Project ASM enabled** controls to see the project's actual baseline
revision and upstream commit. Choose **Update ASM Version…**.
Any unsaved source buffer is first saved through its normal source/model bridge, then
compares the old frozen baseline, authored source and new augmented baseline.
Opening, repairing or redownloading the reference never invokes this operation.

The preview starts with a short summary: the baseline versions, files whose changes
are limited to comments/formatting, files with code/data/symbol changes, and the
authored banks/custom modules carried forward. A selectable changed-file list opens
a syntax-highlighted, line-numbered diff with aligned old/new gutters and exact
added/removed counts. **Project vs vN** compares the frozen version with saved
project source, **vNext vs vN** compares the two frozen versions, and **Merged
result** compares saved source with the completed merge. Previous/Next visits one
change hunk at a time, so generated room blocks are not laid out all at once. This
is a lexical description, not a claim of gameplay equivalence.

A conflict is resolved inside its selected file: keep the project fragment, use the
updated fragment, or enter a custom fragment. **Final result** becomes available
after that file's conflicts have choices. Clean merges need no additional acceptance
step. **Validate & apply update** remains the single final action; selecting a file
only changes the review view and never installs a partial ASM version.

Non-overlapping edits are combined with a bounded, exact-line three-way merge.
CRLF and final-newline differences remain meaningful. Overlaps are typed conflict
records in a separate draft, not conflict markers written into compilable source.
For each conflict, keep the project fragment, use the updated fragment or edit a
custom resolution. Clean fragments surrounding a conflict remain merged. Large
localized insertions first use unique stable-line anchors, allowing generated room
source and independent documentation edits to remain separate hunks. A region with
no safe anchors and an exhausted bounded matcher conservatively remains a review
conflict rather than guessing.

Symbol-map changes first migrate both the old baseline and the complete authored
image, including custom modules, through the existing strict symbol-aware
refactoring engine. Comments/literals and unrelated names are preserved. Unsupported
scopes, shadowed parameters, missing declarations or unclassified references stop
the preview rather than using broad textual substitution. Unchanged modules are
copied verbatim; order, disabled state and additional authored files are preserved.

**Validate & apply update** requires every conflict to be resolved. The candidate's
immutable source must rebuild the expected base ROM, and the merged source and
enabled modules must assemble successfully before publication. This is not a
substitute for reviewing gameplay semantics or running the normal export/native
guards. Wrong ROMs, source-file inventory additions/removals, unsafe paths and
stale source/module settings are rejected. File-inventory changes currently need
an explicit engineering migration rather than an inferred delete/add merge.

The draft uses one captured authored byte snapshot, including the portable base,
overrides, modules and their metadata. Hash inventories are rechecked before and
after validation. Compilation, workspace reloads, source-save persistence and
baseline installation share the workspace lock. After installation,
buffers/undo/navigation/build views are invalidated and native editor bridges
rebind to the new baseline identity.

Before installation, the exact previous authored tree is retained under
`asm-backups/<UUID>/asm/`. Its generated cache is retained separately under
`smedit/asm-update-backups/<UUID>/cache/`. A small installation journal rolls an
interrupted, uncommitted directory swap back on the next workspace load. Partly
installed trees are preserved beside the cache backup, not deleted. A committed
journal never rolls back a successful update. Backups are not automatically pruned.

**Previous ASM versions…**, inside the same expanded Project ASM settings, lists
each local copy's baseline, creation date and combined ASM/cache size. Opening the
list or **Open folder** does not save or adopt source. **Delete…** requires a
separate confirmation and permanently removes only that UUID's previous ASM copy
and companion cache. Active source, modules, `.smedit` and other backups are not
deleted. The source lock, a fresh authored-content fingerprint and a pending-journal
guard protect deletion. Changed copies require a fresh review; symbolic links,
incomplete snapshots and interrupted-update artifacts are left for manual inspection.
There is no automatic cleanup or Restore button. Folder-access/listing failures
stay in the dialog rather than becoming source/build failures.

Canceling a review or failing candidate compilation leaves the active baseline
unchanged. Review drafts are disposable; reopening does not resume unsaved conflict
choices. Source-file additions/removals and unsupported symbolic migrations require
an explicit follow-up migration, not a destructive reset.
These are ASM-only recovery copies, not full-project restore points. Manual
recovery must also reconcile the associated `.smedit` ownership/settings, using a
matching project revision or an engineering review. With SMEDIT closed, restore
the complete `asm/` tree as a unit and repair the generated workspace from its
frozen baseline. Never mix manifests/archives or assume an older ASM tree matches
the current project metadata.

`AsmSourceAugmentationTest` and `AsmSourceBaselineTest` cover transformation guards,
cross-file and nested-label renames, collisions, simultaneous renames, exact source
persistence and cache repair. `:desktopApp:asmSymbolCoverageTest`, with the existing
private parity fixtures, additionally builds both the shipped recipe and a
cross-bank scratch/parent rename stress case. It checks every compiled symbol,
source-reference edge, declaration and mapped original line, unchanged complete ROM
bytes, and numerical field/consumer bindings. Run this gate whenever the recipe or
source transformation machinery changes. Namespaced or unclassified rename cases
require an explicit supported transformation rather than partial replacement.

Renames are reviewed recipe changes, not a user-facing global refactor. A new
rename also requires auditing native codecs and bundled module templates that
depend on that spelling. Templates inserted into an older project must respect
that project's symbol mapping, not assume the current app's names. Existing
authored modules are never rewritten on open.

### Shared bindings and supported transformations

`AsmSourceBindings` separates stable contract identities from active source names.
Numerical settings, environmental damage, beam pointers, enemy/boss fields and
Fast Doors consume the same baseline naming map. Newly inserted bundled templates
are written using canonical contract names and bound to the target project's
spellings once. This applies to the Objectives starter and both Fast Doors
insertion paths. Saved modules, module order and enablement are not regenerated.

Native enemy identities no longer come from `;A0XXXX;` annotations. The
revision-addressed TSVs under `asm-reference/native-symbols/` record the pinned
compiler's header addresses and verified macro-generated member names. New
format-2 snapshots freeze this inventory in their manifest. The existing
format-1 reader uses the matching revision's bundled inventory without modifying
its saved source or manifest. Keep these revision-addressed catalogs available
when changing the application's upstream pin.

The manifest identity hashes its exact saved JSON bytes. Decoding and re-encoding
with a future serializer's additional default fields must not change an existing
project's identity. Source/hash inventories and archive entries remain validated;
missing, corrupt or ambiguous bindings fail rather than guessing an address.
`AsmSourceImage` captures source contents once. Baseline creation refreshes a
partial/stale browser index against that captured image; transformation,
native-identity selection and upstream fingerprints all use that same complete
image. A directly supplied transformation index must match it exactly. Native
inventories are validated before any snapshot is published.

Navigation, auditing and transformation now share lexical token boundaries.
Refactoring requires unique resolution even where navigation can offer a
best-effort destination. String contents, comments, numerical literals and line
endings are preserved. Documentation guards ignore formatting whitespace but
retain whitespace within string data. This is still a conservative source model,
not a general macro expander or CPU data-flow analyzer. Generated member spellings
are known compiler facts; unindexed source uses of those members still require
explicit resolver support before a source rename is allowed. Namespaces, template
scope collisions and bound function/macro parameter collisions are rejected.
Other native-source families must be audited before expanding their rename rules;
this is not a claim that every adapter already supports arbitrary renaming.

Documentation can also name a first-level `localLabel` under its uniquely
declared global `symbol`. Repeated branch names in other routines do not match.
The first executable statement must match `expectedCode` before the next
declaration; an empty block cannot borrow another block's instruction. Missing or
ambiguous anchors, unsupported nested spellings and two aliases targeting the
same source location fail before publication. Anchors must be standalone label
declarations, so an inline instruction cannot be skipped by the guard. Inserted
comments preserve the target's indentation and line endings, and their provenance
is explicitly marked as added lines rather than fabricated upstream addresses.

### Engineering verification

Normal JVM tests exercise commentless identities, literal/token boundaries,
ambiguous bindings, serializer-default changes and frozen-inventory repair.
The public `:desktopApp:asarToolchainSmokeTest` additionally builds copyright-free
source against two frozen naming baselines, including newly inserted modules,
authored Objectives-style source, cache reconstruction, source edits and cold
headered builds. It runs through the existing release workflow on each OS and
does not require a private ROM.

With the existing private parity fixtures, `:desktopApp:verifyAsmEnrichment`
combines packaged-toolchain smoke tests with the complete source/ROM gate. The
stress recipe exercises scratch memory, parent/local aliases, generated enemy
members, hazard accumulators, beam pointers, door routines and pause dispatch.
It verifies all compiler symbols/reference edges and native editor guards. A
separate case binds the real Objectives and Fast Doors modules to two baselines,
preserves authored notes/placements, checks definition coverage and compares their
complete output byte-for-byte through cold headered builds. Its custom Fast Doors
helper placement explicitly avoids the Objectives payload's free-space range.

After building the pinned oracle, check the generated native inventory with:

```sh
python3 parity/native_symbol_manifest.py --rom "$SMEDIT_TEST_ROM"
```

Regeneration requires explicit `--write`; review the resulting TSV and run the
enrichment gate before publishing a recipe. The generator validates the clean
ROM/source fixture and reads addresses/member facts from WLA output, not comments.

## User workflow

1. Open a ROM normally in SMEDIT.
2. Open the **ASM** tab and choose **Download ASM Reference**.
3. SMEDIT downloads the pinned `sm_disassembly` source revision and extracts all
   1,130 NTSC binary assets from the ROM already open in memory.
4. Browse banks as chapters, expand a bank into its authored `;;; $address:
   description ;;;` sections, search bank names, labels, addresses, or literal
   source text—including instructions, values, and comments—and click a label operand
   to follow it to its definition. Only the active bank chapter is expanded by
   default, and selecting it again collapses it. Back/forward navigation
   preserves the trail. At a definition, the compact **References** bar reports
   every resolved use; **Prev**, **Next**, and **Show all** navigate callers and
   data references without losing the active symbol. Definition names are
   clickable, so reference browsing also works from search/address
   landings instead of only from an operand. Literal-text results land on the
   exact matching column, and ASM back/forward history retains that caret target.
5. Open **Library** for a practical learning path covering source/data syntax,
   registers and banks, width state, `.B`/`.W`/`.L`, addressing modes, flags and
   loops, calls and stack discipline, and common SNES runtime patterns.
6. Click any 65C816 mnemonic in Source to open its full Library page. A sized
   spelling such as `LDA.W` retains its suffix context, and each instruction page
   shows common forms, a concise example, editing cautions, and direct usages in
   the downloaded Super Metroid source that navigate back into the relevant bank.
   The Library index automatically reveals the opened instruction.
7. Click a source `incbin` path, or switch to **Assets**, to inspect the derived
   file, its PC/SNES provenance, and a read-only hex view.
8. Search a full SNES address (`$8F:805A`, `$8F805A`, `8F805A`, or
   `SNES:8F805A`) or an unheadered PC offset (`0x07805A`, `PC:07805A`, or
   `07805A`) to find exact source anchors, a containing extracted asset, and the
   nearest authored source context. Full 24-bit address operands in source are
   clickable. Clicking anywhere in the source gutter cycles line numbers,
   original annotated SNES addresses, or both; missing addresses remain blank. Address annotations
   are hidden from code without changing saved source. See
   [Source presentation](source_presentation.md) for the editing/offset contract.
9. Open **ROM** and choose **Build SMEDIT Result** for a non-writing snapshot of
   the real export transaction. **Loaded ROM** shows the bytes from the opened
   file, **SMEDIT Result** shows the fully validated bytes SMEDIT would export,
   and **Diff** groups only changed bytes with their write owner, mutation kind,
   label, PC/SNES range, and a link back into ASM context. Refresh the snapshot
   after making more edits. Loading a different ROM invalidates the old snapshot
   automatically.
10. When a source anchor or extracted asset has an exact semantic owner, use the
    compact **Open in SMEDIT** actions to return to the existing visual editor.
    The reverse bridge covers room headers and complete runtime-state resources,
    door definitions, library-background programs and payloads, tileset graphics,
    metatiles, palettes and CRE, enemy/boss and Samus graphics, pause-map tilemaps
    and graphics, editable text entries, and music song sets. Intentional aliases
    produce explicit destinations instead of silently choosing one owner.
11. Use the persistent workspace control at the bottom of the sidebar and choose
    **Enable Project ASM** to create an isolated source workspace beside the
    `.smedit` file. Its collapsed summary always reports whether Project ASM is
    disabled, enabled, or needs repair; expand it for provenance and asset-sync
    details. Enabling Project ASM automatically selects the **ASM source** build and
    opens **Project (editable)**. Switch between **Original (read-only)** and
    **Project (editable)** at any time; the original view also provides an explicit
    shortcut back to editable source. Project source offers syntax-aware
    editing, a compact `Save *` dirty indicator, `Cmd/Ctrl+S`, buffer
    Undo/Redo, and confirmed recovery actions under the source settings cog.
    **Discard unsaved changes** returns to the last save, while **Restore
    bank to project baseline** removes the project override and returns to its frozen
    augmented source snapshot. Enter inherits the
    current instruction indentation and opens an instruction column after a
    label. **Tab** advances a caret to the next four-column stop or indents the
    selected rows; **Shift+Tab** removes up to one indentation level. Paste and
    multi-line replacement are deliberately never reformatted.
    Saving persists both the source override and the `.smedit` project without
    waiting for a full index rebuild. The bottom status bar shows **Indexing ASM…**
    and then **Checking ASM…** while background work refreshes navigation and
    checks saved files for unsafe data literals. Editing remains available;
    newer typing stays unsaved, and obsolete jobs cannot replace a newer index
    or build report. On startup, room banks are available before the full source
    index. Visual-editor links wait for their source dependencies and refresh
    automatically when indexing completes, without reopening the tab. Missing
    source never becomes an empty editable bank; semantic edits remain blocked
    until their real source is available. Asar `!defines` such as `!SPF` are colored and
    navigate to their declarations like ordinary source symbols. Resolvable
    references retain syntax colors without persistent underlines; hovering any
    navigable token changes the text cursor to a hand. Use **Cmd+D** on macOS or
    **Ctrl+D** on Windows and Linux to open a definition. Cmd/Ctrl-click and
    middle-click remain convenient pointer equivalents, while ordinary click
    only moves the caret or changes the selection and never recenters the source.
    **Go to Definition** is also in the editor's right-click menu. Literal
    `incsrc` filenames (quoted or unquoted) open the included source in the current
    Project/Reference workspace, relative to the containing file. Nested paths,
    `..` segments within the source tree and unsaved include operands are supported;
    missing files and expression-based paths are never guessed by basename.
    Read-only source includes are clickable too. **Find Usages**
    uses **Cmd/Ctrl+U** and immediately expands the in-place result list; labels
    and macros share the same usage count, Prev/Next cycle, and navigation history.
    Editable-source pointer navigation retains its measured text layout across
    same-page history moves. If a genuinely new page is still being measured,
    the first definition gesture is replayed as soon as that layout is ready
    instead of being silently discarded.
    Completion opens automatically after two typed characters or explicitly with
    **Cmd/Ctrl+Tab** or **Show Completions** in that menu. **Cmd/Ctrl+B** invokes
    Build, and **Cmd/Ctrl+R** saves the active ASM source/project as needed and
    opens or resumes the emulator through the normal validated ROM build path.
    **Cmd/Ctrl+Left** and **Cmd/Ctrl+Right** move through ASM navigation history.
    Standard **Cmd/Ctrl+X**, **C**, **V**, and **A** text editing remains native.
    Size-qualified mnemonics preserve and complete `.B`, `.W`, and `.L`
    rather than collapsing back to a bare opcode. It offers 65C816 instructions,
    Asar directives, `!defines`, global labels, only the `.localLabels` valid in
    the current scope, and indexed `%macros` with their parameter signatures and
    source locations. Inside a call, a compact caret-adjacent signature tracks
    the active argument while respecting nested expressions and quoted commas.
    Accepting a macro completion inserts its parentheses and leaves the caret
    inside. Macro calls use the same definition navigation as labels.
    Disabled modules are excluded from active completion so the editor does not
    suggest source that the current build cannot see. Use
    Up/Down and Enter/Tab to accept or Escape to dismiss it. The completion
    engine reuses the saved project index rather than reparsing a large bank on
    every keystroke.
    With literal source text in the Find field, **Replace in project…** opens an
    explicit project-wide preview. It reports every occurrence and affected file,
    shows before/after rows, and offers a case-sensitive option. Applying the
    preview only stages unsaved bank buffers; it does not touch the source tree,
    project file, or ROM until the normal Save/Build boundary. Replacement text
    is literal, so Asar punctuation such as `!`, `$`, and `\\` is never treated
    as a regular-expression or replacement escape.
    An **EDITED** badge in the bank tree means the source intentionally differs
    from the frozen project baseline; only `Save *` or an explicit
    **unsaved** count means a buffer or project still needs to be written.
    Use **+ Module** above the banks for new standalone project code. Modules are
    immediately portable authored files. The source-header settings cog changes
    the module name and description; the description is a source-controlled,
    assembler-safe comment inside the `.asm` file. Destructive module deletion
    lives inside that settings dialog and still requires a separate confirmation,
    while the sidebar owns the single ON/OFF toggle and explicit include-order
    arrows. Their
    empty template is safe by default: adding emitted code still requires an
    intentional `org`/free-space target and a hook from existing engine code.
12. **ASM source** is now the active ROM build base. A project with no source
    edits may choose **Loaded ROM** to use the established patch-only path. The
    first new source edit selects ASM source again; Loaded ROM is unavailable
    while any saved or unsaved source edit exists, and export independently rejects
    stale projects that would otherwise ignore a saved override. In source mode
    SMEDIT compiles both the
    immutable snapshot and project tree in isolated temporary directories,
    measures the authored delta, registers it as `asm-source:project`, and then
    plans the normal semantic-edit transaction. Fixed-range editor writes that
    fit wholly inside one known `incbin` are staged into temporary project
    `data/` overrides and assembled into the source base. They appear in ROM
    ownership as `asm-asset:<path>`. Inline ASM data and ambiguous aliases remain
    in the normal post-compile transaction. Existing-room edits now have an
    additional atomic generated-ASM backend: the proven room exporter first
    plans the complete final graph, including variable-sized allocations and
    every pointer update, and SMEDIT assembles that exact graph before export.
    Project-created rooms join this generated graph with durable project-ID labels,
    independent from preview and allocated room IDs (see below). SMEDIT
    requires the staged and unstaged routes to produce the same final semantic
    ROM hash before export succeeds. Patches, conflict checks, validation, and
    atomic output remain shared with Loaded ROM mode.
    The ROM preview uses the same selection and performs the same build without
    writing an output file.

The application-level **Back** and **Forward** buttons beside **EMU** preserve
the workspace and selected resource across these jumps. For example, opening a
room from bank `$8F`, pressing Back, and then Forward returns to the exact ASM
bank/line and the same room respectively. Ordinary tab, room, tileset, sprite,
sound-track, map-area, and text-entry context joins the same bounded history.
ASM's own compact history remains available for fine-grained
source/asset/Library browsing.

When **Project** source is selected, the source pane is immediately editable;
there is no second per-file edit mode. Its compact gray source header combines
Back/Forward, file or module identity, **Save**, and the source or module
settings cog; it does not spend another row listing keyboard shortcuts. Build
is project-wide, so its single **Build** button lives in the application toolbar
beside **Run** and **EMU** whenever Project ASM is enabled.
Right-click a bank, bank section, search result, or non-module source entry and
choose **Open in Split Right** to inspect both locations side by side. Each
column retains its bank/section, caret, scroll position, and navigation history,
while both views edit one shared document buffer. Opening the same bank in both
columns is therefore safe and changes appear in each view. The editor menu also
provides **Split View** and **Close View**; source headers expose a close-view
button while split. Project modules remain single-view inputs. **Cmd/Ctrl+Z**
and **Cmd/Ctrl+Shift+Z** provide bounded, delta-backed Undo/Redo without retaining
whole copies of large banks.
The current address, PC offset, line count, and compact build state live in the
application's existing bottom-right status bar. **Restore baseline** provides
the recovery boundary for a modified pinned source file. Large
banks are presented in bounded line pages so syntax highlighting, selection,
and scrolling remain reliable; one continuous right scrollbar addresses the
whole bank, the bottom scrollbar exposes long lines, and edits from every page
are merged into the same whole-file project buffer. The paging implementation
is intentionally hidden from the editing workflow; the toolbar does not expose
internal page ranges. Search, symbol, and diagnostic
navigation highlights the complete destination row with surrounding context;
the highlight then follows the editing caret. **Save** is deliberately a fast
persistence boundary: it atomically writes the source override and saves a detached
snapshot of the `.smedit` project. Disk writes run off the UI thread. Indexing and
saved-file literal validation run afterward, coalescing multi-bank saves into one
index rebuild. Source Save does not regenerate optional graphics PNGs or refresh
the entire bundled-patch catalog; explicit Project Save retains graphics exports
and pattern-library saving. It does not wait for Asar. The button becomes `Build*` whenever unsaved or
newly saved source has not produced a successful build; an explicit **Build**,
**Run**, preview, or export performs the complete validated build. **EMU** only
opens or closes the emulator window; Run builds if needed and starts play. This keeps
ordinary source-saving responsive without allowing execution to use stale
bytes. Unsafe source fails before Asar is launched. Asar still
assembles its include tree as one program rather than incrementally compiling an
individual bank, but SMEDIT reuses an unchanged compiled base and unchanged
generated inputs. Successful builds update only that compact global status.
Source-validation and Asar diagnostics use one collapsible strip
below the source editor, where it cannot obscure a linked line; located problems
open the exact source file with several lines of surrounding context rather than
adding a permanent Problems tool window. Every located error row is also shaded
red with an edge marker directly in source; warning rows use the corresponding
amber treatment, while the ordinary caret/navigation row remains blue. Failed
builds expand the drawer automatically. Located error rows and the failed-build
heading link to source (the heading opens the first located error); the disclosure
arrow still collapses the drawer. Explicit file/line locations from room-data
validation are retained alongside Asar locations. The top Build button uses a
subtle error tint while the current build report is failed. Successful builds leave
a compact status, and the drawer's top divider can be dragged to resize a scrollable
multi-problem list; the chosen height is retained in global SMEDIT layout settings.
Build diagnostics do not open the unrelated ASM workspace/download controls in
the sidebar.

Clicking Build from another editor page in ASM mode opens ASM when the build
fails, revealing the first located error and the diagnostics drawer. General
patch/planning failures still open the drawer even when they have no source line.
This transition is recorded in global navigation history so Back returns to the
previous editor page; a successful Build leaves the current page selected.

Editable banks use a bounded 250-line text window over the whole saved buffer;
the continuous scrollbar hides that implementation detail. Tail targets retain
preceding context even when the file ends just after a window boundary. Wheel
and scrollbar navigation preserve the absolute viewport across overlapping windows,
with scroll restoration deferred until the new text is measured (not a competing
caret-recentering coroutine). The line-number gutter scales with the font and digit
count and never wraps. `AsmEditorViewportTest` exercises the rendered editor with
a synthetic 15,754-line bank, including reopening, large fonts, focused boundary
scrolling and end-to-end scrollbar dragging;
it needs no ROM and cannot modify a real project. Caret movement does
not reparse the complete bank, and an open Source search is refreshed when its
query or saved source index changes rather than rescanning every bank on each
keystroke.

The **Library** and **Original (read-only)** source views are read-only. To turn a Library
example into a real edit, switch to **Source**, select **Project (editable)**, open or search
for the referenced bank/label, click into the source text, and save with
`Cmd/Ctrl+S` or **Save**. Enabling Project ASM creates the editable tree and selects
it as the build base. Loaded ROM remains available only while that tree has no
source edits; beginning an edit returns the project to ASM source automatically.

Source and hex text are selectable and copyable without giving up clickable
labels, mnemonics, or assets. The source tree, asset tree, source canvas, and hex
canvas expose draggable scrollbars for fast navigation. Mouse wheels and
two-axis trackpads scroll normally; **Shift + mouse wheel** scrolls editable
source horizontally, and holding the middle mouse button and dragging pans both
axes in read-only canvases. Mouse back/forward buttons, `Alt+Left` / `Alt+Right`, and
`Cmd/Ctrl+[` / `Cmd/Ctrl+]` follow navigation history, including transitions
between source and Library pages. **Cmd/Ctrl+F** in a source pane opens its compact
**Find in this file** control; the magnifying glass in that pane's header does the
same. Search covers the whole document (including unsaved edits, comments, and
off-screen pages), highlights literal matches, and shows a match count.
**Enter / Shift+Enter** or the arrow buttons cycle matches with wraparound;
**Aa** toggles case sensitivity and **Escape** closes Find and returns focus to
the text. Each split pane keeps its own find session. Original source and Room
Data support the same control. **Cmd/Ctrl+Shift+F** from a source pane focuses the
broader sidebar search; **Cmd/Ctrl+F** while the sidebar is focused stays there.
Sidebar search includes room names/IDs as well as sources, labels, and addresses.
**Cmd+Left/Right** on macOS (**Ctrl+Left/Right** on Windows/Linux) follows ASM
Back/Forward history throughout the sidebar and canvas, including while Find,
sidebar search, or a Library/header control has focus. Shift-modified arrows
remain native text-selection commands. History handling sits above individual
text fields so adding a focused control cannot silently disable navigation.

The Library is bundled and remains available before the external disassembly is
downloaded. Its ten foundational lessons and focused workflow guides are
intentionally a field guide, not a general computer-science course. Their selectable, syntax-highlighted
examples progress from literal formats, strings, tables, and bit masks through
width state, pointers, comparisons, calls, and SNES runtime patterns; mnemonics
inside the examples open their instruction pages. A selectable Quick-reference
page adds native tables for equivalent decimal/Asar-hex/Asar-binary values,
data widths, NVMXDIZC flags, matching call/return forms, and Super Metroid's
source-verified native/emulation interrupt vectors. A capstone walkthrough traces
Samus's jump from `Make_Samus_Jump` to its paired fixed-point physics tables,
makes a reversible project-owned source edit, and defines the exact compilation
and ROM-diff checks that will eventually prove it safe. The complete 92-mnemonic index
is validated against undisbeliever's **65816 Opcodes** reference (CC BY-SA 4.0),
the official Asar manual, and Western Design Center processor documentation.
Attribution and source links are visible both at the bottom of Library pages and
under **Settings → Credits**.

The checked [ASM / Visual Editor capability matrix](capability_matrix.md) is the
current inventory of reciprocal integrations and intentional ASM-only boundaries.
The same registry is browsable under **ASM Library → ASM / Visual Editor capability
matrix**: search by data, bank, bridge class, or proof suite, then expand a row to
see and navigate its Visual Editor, ASM source, implementation, and evidence.
Every reciprocal row uses one shared ten-scenario completion gate, with a fast
normal-development task and a focused cold-build task whose suite lists are
checked against the registry.

**Sync assets** re-extracts data from the currently loaded ROM without a network
request. **Redownload** transactionally refreshes the pinned source and derives
the assets again. These controls live in a compact, expandable status bar at the
bottom of the sidebar so the bank chapters remain the primary navigation. A ROM
fingerprint status makes stale assets visible after the loaded ROM changes.

## Source, ROM, and cache boundary

The immutable source contract is shared with the parity harness:

- Repository: `https://github.com/InsaneFirebat/sm_disassembly.git`
- Commit: `11c906f547edc1b57f5a5923cf977fe7b50a3694`
- NTSC asset ranges: 1,130

The managed workspace lives at `~/.smedit/asm/sm_disassembly/`. It contains the
downloaded source plus `data/` files derived from the active ROM. SMEDIT does not
copy the complete ROM into this directory, store its path in the reference, add
the reference to a `.smedit` project, or commit downloaded source/assets to this
repository. Metadata retains only the ROM display name, normalized size, and
SHA-256 fingerprint.

An opted-in project's authored files live in `asm/` at the project root; generated
files live in `smedit/asm/`. See [project layout and manual reorganization](../project/project_format.md#project-root-and-opening-workflow).
Within the generated cache, `original/` is an immutable, offline snapshot of
the pinned source and ROM-derived assets at opt-in time; `workspace/` is the
editable tree that future compilation will consume. Both generated trees are
ignored by the cache's own `.gitignore`; intentionally saved source changes are
mirrored under `asm/overrides/src/`, which is small, reviewable, and suitable for
source control. A recreated local tree reapplies those overrides automatically.
Standalone project-authored routines and tables live under `asm/modules/`, beside an
explicit `.order` file and, when needed, a small `.disabled` manifest. Names and
descriptions are portable metadata comments in the module itself. Modules appear
first in the Project Source tree and can be created, configured, disabled,
re-enabled, deleted, and reordered without editing the pinned `main.asm`.
New workspaces begin with the documented Objectives pause-screen module present
but disabled. It is a readable, buildable reference and contributes no bytes
until the user explicitly enables it.
At build time SMEDIT creates a reserved gateway that includes those modules after
the vanilla source and before generated patch backends. Disabled modules remain
editable and retain their position, but are omitted from the gateway and source
validation until re-enabled. Both `asm/modules/` and
`asm/overrides/src/` are portable authored inputs; their generated mirrors under
`smedit/asm/workspace/src/` are ignored and never treated as source authority.
The ignored `smedit/asm/build/` directory retains the latest Asar log and WLA symbol map so
compiled addresses and diagnostics remain available to the ASM workspace. These
are reproducible local products, never project-authored source.
The `.smedit` JSON records that ASM mode is enabled, its source revision, and the
ROM build-base choice. Existing non-ASM projects default to **Loaded ROM**; enabling
Project ASM selects **ASM source**. A clean workspace may switch back, but saved
source overrides make Loaded ROM invalid until they are restored.
Initial creation is staged and validated before activation. Repairing an
incomplete sidecar preserves the prior tree as a recoverable hidden backup rather
than deleting it.

Installation uses a staging directory and activates it only after the archive,
entry point, asset ranges, and counts validate. Refreshing assets uses the same
staged replacement. Archive paths, expanded size, entry count, and extraction
destinations are bounded before writes occur.

No Git or Python installation is required to download/browse source or extract
assets. A checked-in, data-only range manifest lets Kotlin perform extraction
directly. Source compilation requires exact Asar 1.81. SMEDIT release packages
carry a native build for their own OS/architecture; on first use it is copied
from the read-only application resources into
`~/.smedit/asm/toolchains/asar/1.81/<platform>/`, given executable permissions
where required, checked against the platform package's SHA-256 manifest, and
version-verified before use. Users therefore do not need
Git, CMake, or a C++ compiler. `SMEDIT_ASAR`/`smedit.asar` remains the highest
priority developer override, and source checkout/build into
`~/.smedit/asm/asar/` remains a final development fallback.

Each release runner builds Asar from the pinned revision used by SMEDIT, bundles
the GPLv3 license and distribution notice, then runs
`./gradlew :desktopApp:asarToolchainSmokeTest`. That ROM-free test resolves Asar
through the packaged-resource path, installs it into an isolated home directory,
verifies the 1.81 banner and native executable permission, assembles a synthetic
LoROM, checks its emitted bytes, and confirms WLA symbol output. It runs on the
macOS, Windows, and Linux GitHub Actions jobs before application packaging.
That manifest is regenerated from the pinned upstream `tools/rip_assets.py` with:

```bash
python3 tools/generate_asm_asset_manifest.py \
  parity/work/sm_disassembly \
  desktopApp/src/jvmMain/resources/asm-reference/asset-manifest.tsv
```

The manifest records paths and ROM ranges only; it contains no extracted bytes.

## Accuracy boundary

The global workspace is an annotated **vanilla-source reference**, not a general
binary decompiler. For a normal layout-preserving hack, the data files reflect
the bytes at the loaded ROM's known vanilla ranges and are useful for comparison.
If a hack relocates a resource or adds new custom assembly, the vanilla source
cannot automatically describe that new code and a fixed source range may no
longer own the resource suggested by its filename. The browser therefore stays
read-only and identifies its pinned revision and asset ROM at all times.

The same distinction applies to editor changes that have not yet become a ROM:
**Sync assets** derives from the current in-memory parser image, but it does not
turn project deltas into new symbolic source.

The Address Atlas follows the same accuracy rule. `org` directives, authored
section headings, and recorded six-digit disassembly comments are exact anchors.
A label inherits an address only when it is directly attached to one of those
anchors. SMEDIT does not guess instruction sizes through macros or assembler
conditionals. When an address falls after an anchor but has no exact record, the
UI says **Near** and shows the byte delta; that is navigation context, not a
claim that the selected source line assembled at that address.

The editor provides semantic bridges into the Atlas rather than making users
retype addresses. Room headers, door lists, room-state records, layouts,
backgrounds, FX, PLM/object sets, enemy sets and graphics, special X-Ray data,
room ASM, and scroll data expose compact **ASM** links wherever the ROM stores a
valid address. The tile inspector links a selected door to its `$83`
DoorDef preview/authored declaration; the adjacent **Arrival ASM** link opens the
separate executable routine in `$8F`. For an item/object, **ASM** instead targets its selected room/state's
placement: the exact `%PLMPopEntry` line in editable Bank `$8F` source when
verified. The adjacent dropdown offers **Behavior** for the shared `$84` PLM
header (setup/instructions), independently of the placement. Expanded enemy stats link
to the `$A0` species header, and the selected enemy/boss in the sprite catalog
offers the same source jump. A link may land on exact source, the extracted
asset that owns the byte, or clearly labeled nearby source context.
Project-created data without a pinned vanilla anchor remains honest about that
boundary and is not assigned a fictional vanilla address.

The tileset toolbar exposes its detected area metatiles, area graphics,
palette, CRE metatiles, and CRE graphics as one compact **ASM** menu. The sound
editor links the selected track's effective song-set table entry and transfer
data, including when a compatible ROM has relocated the table. Those links use
the same addresses the active decoders consume; they do not assume vanilla
locations when the parser has already discovered a valid relocation.

The reverse bridge applies that rule in the other direction. It builds one
semantic index for the loaded ROM from the room catalog, decoded room states,
door lists, library-background command streams, placed-object definitions,
pause-map tables, decoded text entries, discovered tileset catalog, enemy
species headers, and discovered music pointers. Source lines only offer an
editor destination for an **exact** address anchor; nearby context never
inherits a potentially false visual-editor link. Composite boss, Samus, and
shared pause-map asset names are used only where the engine has no single
semantic pointer for the complete visual source.
Multiple reverse links are collapsed by default (**Used by · N rooms** for room
consumers), with a bounded scrollable list when expanded. They describe the
loaded-ROM index, not the current project's unbuilt changes. A single destination
remains a compact direct link. Read-only source gutters grow with font size so
five-digit line numbers and SNES addresses do not wrap.

The ROM comparison has a different boundary from the extracted reference assets.
It does not infer changes from project JSON. It invokes the same transactional
export builder used by **Export ROM**, including preflight validation, patch
preconditions, write-conflict detection, generated hooks, allocation/relocation,
post-build verification, and write ownership. The resulting arrays remain in
memory; building or refreshing the preview writes neither a ROM nor the project
file. An explicit refresh keeps the snapshot model honest when the user continues
editing.

In **ASM source** mode, source compilation is not an untracked pre-step. The
immutable and edited trees are assembled separately; only their byte delta is
claimed as project source. Asar's generated SNES checksum/complement bytes are
excluded from source ownership because later deterministic writers may replace
them. Any patch, community sprite injection, or semantic exporter that tries to
write a different value over an authored source byte fails through the same
`RomWritePlan` conflict used by loaded-ROM builds.

Emulator launch and restart run this build on a worker dispatcher so Compose can
continue painting and accepting window events. While it runs, the toolbar,
bottom status bar, and emulator viewport show the current compiler/export phase;
duplicate Play/Restart requests are disabled. This removes the operating-system
wait cursor but does not weaken the clean-build contract. The current safe path
may still perform an immutable-baseline compile, a project compile for ownership
and planning, and a final project compile when generated source assets or patch
modules are present. The final pass reuses the immutable ROM compiled by the
first pass instead of assembling that same baseline twice.

Compiled bases also use bounded, session-local content-addressed caches. Their
keys contain the SMEDIT compiler-contract version, loaded-ROM identity, exact
Asar binary and version, immutable or compiled reference input, editable
`src/`/`data/` trees, and every generated source-asset, room, and patch claim. An exact
project/source match can reuse the already prepared base and avoid both Asar and
the preliminary materialization-planning pass. A change handled only by the ROM
patch backend misses that whole-project shortcut but still reuses both compiled
bases, so Asar runs zero times and only planning plus post-compile export remain.
A saved ASM edit invalidates the project base, while a GUI edit mapped into an
`incbin` asset or a source-backed patch invalidates the generated-input base.
Cache entries are copied before use and are never accepted as the final ROM:
every Play/Restart still runs the current export transaction, conflict checks,
and final-ROM/parity validation. The caches are deliberately memory-only for
now, so restarting SMEDIT establishes a fresh trust boundary without adding
generated build artifacts to the project.

Editor-owned source assets follow an equally strict boundary. SMEDIT first runs
the complete validated export plan against the compiled source, then maps only
fixed writes wholly contained by one manifest asset into an in-memory override
of that project `data/` file. Allocator-owned ranges, the community-Samus
injection, inline source data, crossings, and intentional aliases are never
guessed. The working sidecar is not rewritten: overrides exist only in the clean
temporary build tree. Generated ranges are excluded from authored-source
ownership, reintroduced as `ASM_ASSET`/`asm-asset:<path>` claims, and the final
ROM must match the pre-materialization plan except for the derived checksum
bytes described below. Unsupported domains
therefore retain the proven post-compile behavior instead of blocking source
mode or being silently reclassified. Existing-room graphs graduate atomically
rather than write-by-write: generated source owns all planned room bytes or
none. The initial implementation is deliberately byte-faithful to the existing
exporter so it can prove identical semantic ROM output before individual
resources become typed label-driven tables. Asar's four derived internal
checksum/complement bytes are the only exclusion from that parity hash; all
semantic bytes remain exact.

### Reciprocal tileset assets and project-space relocation

Area graphics, area metatiles, CRE graphics, CRE metatiles and tileset palettes
are reciprocal when their table/source declarations retain the supported direct
symbolic shape. The Visual Editor reads the saved project `incbin` asset, not a
second JSON value. A visual save recompresses and round-trips the complete decoded
resource. Shared source labels remain one shared owner: every tileset alias changes
together and is named in the UI.

An edit stays at its native address while its encoded stream fits the frozen asset
envelope. The ownership line shows encoded bytes and native capacity. If it grows,
SMEDIT offers **Move to project space** with the required/capacity values. Cancel
does not write anything. Confirm creates these durable authored inputs:

```text
asm/managed-assets.json
asm/managed-assets/smedit-managed/<stable-id>.bin
```

The source declaration receives a small ownership marker, but no address is stored
as project intent. Each clean build first compiles with managed payloads muted,
excludes authored source, complete checked-module envelopes and other generated
owners, then allocates the payload in verified space. Expansion banks are preferred
when the project has 4 MiB capacity. Generated source restores the original public
label at that checked address, so supported symbolic consumers follow it naturally.
The compiler additionally verifies the exact payload, start/end symbols and every
declared consumer byte: 24-bit tileset table fields and CRE's low-word/bank-word
immediates. A changed or unknown consumer shape fails closed as **ASM only**.

The current address is visible after a build in **Project ASM Changes** and the
**ROM Space Planner**. Project ASM Changes also shows current size, original path,
native capacity and source label. Unsaved ASM buffers block declaration-moving or
restore transactions. Already-open clean source buffers refresh immediately after
the Visual Editor changes a declaration; reopening the project is unnecessary.

**Restore ASM Data** removes the manifest record and managed binary, restores the
frozen direct declaration and releases the allocation as one guarded transaction.
It refuses stale source/data. A cold reopen/build derives the same bytes and a safe
placement from the authored manifest rather than depending on generated cache files.
Arbitrary expressions, numeric pointers, unknown macros and arbitrary native code
are not relocated.

### Shared managed segments and checked-hook helpers

Relocatable assets and generated code use one typed allocation contract. A request
records a stable logical ID, owner, resource kind, exact size, alignment, permitted
LoROM banks and a human-readable pointer/runtime constraint. It deliberately does
not store a compiled address. The checked build resolves that intent against the
verified free-space catalog and all other planned owners; its placements are then
adopted by the final export allocator so a later room, patch or asset cannot reuse
the same bytes. Generated room and patch allocations, managed source assets,
managed bank-`$8F` room code, checked-hook helpers and editor-planned music,
graphics/custom-ASM allocations now retain this typed identity. The ROM Space
Planner reads the same requests and placements instead of estimating from a
separate scanner.

Capacity remains an explicit project choice. A 3 MiB build allocates only within
its verified banks; a 4 MiB build can use verified expansion banks. Allocation
never silently expands a project or moves fixed native code. Failure reports the
requested size/alignment/banks, largest compatible block, total compatible bytes,
fragmentation, known blocking owners and the request's constraint. It also gives
safe next steps: inspect/move another planned owner when space is fragmented,
reduce or release a segment when total compatible capacity is insufficient, and
enable the supported 4 MiB project capacity only when the request permits an
expansion bank. Generated addresses must not be hand-edited around a failed
constraint.

The final desktop and headless exporters enforce the same contract for every
production writer. Music transfers, intro payloads, graphics relocations, custom
ASM, room-name patches and new/relocated room data cannot reserve anonymous ROM
space. The final transaction asserts that every reservation still has its typed
request. ROM Space Planner no longer guesses an allocation owner by matching a
write at the same address; it reads the request retained by the allocator.

Writers publish explicit planned writes rather than mutating the final ROM behind
the transaction. Fixed/configured patches, per-frame hooks, minimap/text data,
graphics and music stage their known bytes directly. The mature room-graph encoder
runs against a private ROM image and an isolated fork containing the exact current
reservations/protected ranges. Only after the complete room image validates does
the transaction atomically stage full allocation envelopes plus remaining byte
changes and adopt those placements into the root allocator. A failed plan leaves
no output file and cannot expose a half-written room graph to a later writer.

Runtime resources participate in the same ownership report even when they are not
ROM allocations. The combined per-frame feature records its shared native hook
and the exact WRAM words used by enabled boss flags, Hyper Beam and Infinite Blue
Suit; the room-name pause-map patch records both hooks and its VRAM row. Conflicting
exclusive WRAM/VRAM/hook claims fail before output.

**Create Checked Hook…** emits `@smedit-checked-hook-v2`. The native `JML` detour,
complete overwritten instruction envelope and exact continuation stay fixed and
are verified against the immutable source on every build. Only the helper is a
managed code segment. The `seed`, `probe_limit`, `org` and `warnpc` visible in the
authored module make the newly created source understandable, but they are not a
persisted placement decision. A clean build gives each helper an independent
single-bank size-probe location, measures its `_Helper` through `_Helper_End`
symbols, allocates the exact byte count, and substitutes the selected `org` and
exact `warnpc` in temporary build source. The saved module is not rewritten.

Growing a helper therefore repacks it and any following managed helpers when
needed. The final Asar symbols must match every selected segment, each detour must
encode a long jump to its current helper, the displaced prefix and terminal long
jump must still match the reviewed native flow, and the module may emit no other
bytes. Multiple adjacent helpers retain separate IDs even when ROM comparison
coalesces their changed bytes. Size probing supports the single-bank envelope;
the practical limit is the largest compatible verified block reported by Space
Planner. Arbitrary native routines are never inferred to be safe or relocated.
Cold builds reproduce placement from authored helper bodies and current ownership,
not from an old generated address or memory cache.

The first typed resource is now a PLM list and its room-state references.
Reachable, edited lists in an existing selector graph emit readable `dw`/`db`
records under names such as `SmeditRoom_91F8_State1_Plms`. State pointers use
`dw SmeditRoom_91F8_State1_Plms&$FFFF`, so Asar resolves the relationship.
Shared pointers emit one table; equal contents at distinct pointers remain
distinct resources. Complete table/pointer ranges are claimed, including bytes
unchanged by the edit, and conflicting source/patch ownership blocks promotion.
The emitter verifies the zero terminator, field widths, and bank-$8F placement,
and asserts the compiled list size. Explicit data primitives avoid inheriting
an edited upstream macro's layout.

The existing room allocator still selects placements, and the original exporter
still provides the exact-output oracle. Other room resources, including rewritten
selector graphs, retain the atomic byte backend. Allocations beyond the compiled
source ROM retain the ROM backend. Project-created rooms now join the generated
graph with explicit checked placements and durable project-ID labels. This layer
therefore establishes symbolic PLM references without claiming that Asar now
chooses all room allocations. The GUI model remains authoritative.

After compilation, `smedit/asm/build/generated-rooms.asm` retains the
generated input for inspection beside `symbols.sym`. It describes that compilation,
not unsaved/current GUI edits; rebuild to refresh it. It is a disposable build
artifact, not an editable project module. Cached prepared builds restore their
matching source and symbol report.

The project source sidebar lists **Custom ASM** (your modules, with **+ Module**),
then **Room Data**, followed by **Banks** and **Build & symbols**. Room Data uses
the same theme-colored section heading and retains its expand/collapse control.

In **ASM → Source → Project (editable) → Room Data**, a collapsible tree groups
read-only listings by the same room names used in the room list. Each room exposes
its annotated header, runtime-state fields and objects (PLMs), including object
names, tile coordinates, parameters, shared-list notes and terminators. These
listings are decoded from the **last successfully validated ROM build**, not
editable assembler inputs. They are published automatically to
`smedit/asm/build/room-data.asm` on Build/Run/export in ASM mode, even without GUI
room edits. Project-created rooms now join this catalog using their checked build
placements and durable project IDs. A failed build retains the prior successful snapshot.
The room inventory comes from the loaded project's input catalog, while all
displayed values are decoded from the build. This retains stable room names and
IDs even when generated state redirects would hide a room from heuristic ROM
discovery (notably Landing Site). Build again to refresh older incomplete snapshots.
The hierarchy uses distinct indentation for Room Data, rooms, and state/object
sections; typing **Landing Site** or **91F8** in the sidebar narrows to that room.

**Build writes**, collapsed separately beneath Room Data, retains the actual
`generated-rooms.asm` input from the last successful source compilation. Typed PLM
sections group under their room names; unmapped raw writes appear under **Other
build writes** with SNES addresses, not meaningless numbered "Room bytes" entries.
No room ownership is inferred from proximity or a shared byte value. Source-state
numbers in generated PLM labels remain original source identities; runtime-state
order in the decoded catalog reflects the built ROM instead.

Both views have syntax colors, selectable multi-line text with real newline
characters for copy/paste, scrollbars, symbolic navigation and Back/Forward.
**Edit room** returns to the owning GUI room. Search includes room names, section
titles and generated labels. Generated text never enters editable buffers, source
replacement or modules. Expanding/collapsing the room tree does not modify source.

The compact **Format checks** action explains the supported six-byte PLM format
and validation limits. Structural/ownership failures still appear in the build
panel, including failures after Asar succeeds: planning/export failures retain
their actual reason instead of only a generic build-failed message. Existing
Asar errors keep their clickable source locations. No claim is made that
arbitrary engine-layout edits can be detected.
The **Build writes** snapshot belongs to a successful *source compilation*, not
necessarily a successful final export, and is not live GUI data. It remains
inspectable after source edits or a later failed compilation. A successful
compilation with no generated input clears it, including a preliminary pass or
ROM-backend fallback. Such a preliminary compilation does not clear the separate
last-successful-build **Room Data** catalog. `$00`/`$FF` in raw writes are data,
not error indicators; their meaning depends on the specific resource.

After GUI room data has been compiled, manifest preflight uses the retained
**pre-materialization source-built ROM**. Revalidating original state identities
against an already-rewritten selector graph falsely rejected condition edits and
reordered states. The initial planning pass, genuine source-identity checks,
ownership conflicts, exact final-ROM parity and postflight structural checks
remain in force; this is not a blanket validation bypass. Prepared cache copies
retain their own immutable validation input. Room-specific preflight errors also
include the room name/address for context.

The real-ROM tests create disposable projects from the explicit fixture contract;
they never read or modify a user's Sandbox. They cover all-state list growth,
selected-state growth and shrinkage with copy-on-write, empty lists, symbolic
addresses, combined room/graphics/patch output, and cache reuse. Synthetic tests
cover ownership conflicts, copier headers, bank boundaries, unsupported allocation
space, new-room fallback, and missing terminators. The packaged-Asar smoke test
also moves a synthetic table and verifies that both state pointers follow its
label; it needs no Nintendo data and runs in the existing cross-platform CI job.

Run the strict real-ROM check with the pinned checkout provisioned:

```sh
export SMEDIT_TEST_ROM='/path/to/clean/unheadered/Super Metroid.sfc'
./gradlew parityBootstrap
./gradlew :desktopApp:asmBuildIntegrationTest
```

`SMEDIT_DISASSEMBLY_DIR` optionally overrides the pinned checkout location. Missing
fixtures fail this strict task, while the ordinary JVM suite reports them as skipped.
The task stages the same pinned Asar executable as the desktop package (requiring
the normal CMake/native build toolchain on a fresh checkout).
Future placement changes that intentionally differ from the legacy allocator must
retain byte-exact tests where applicable and add decoded-resource, pointer/sharing,
and relocation-diff allowlist proofs.

### Extending engine data formats

Adding a field is different from changing its value or adding another record.
The original PLM population is `word ID, byte X, byte Y, word parameter`, followed
by a word-zero terminator. Bank `$82:EB74` reads the population pointer from state
offset `$14`; `$82:EB85` advances it by six bytes. Changing a macro to emit a seventh
byte can assemble successfully while making the engine interpret the next entry
at the wrong offset. Changing the 26-byte state record has the same issue across
its many consumers. Labels fix addresses, not record layouts or runtime contracts.

For small extensions, prefer an existing custom PLM parameter or a separate,
explicitly keyed metadata table when the design permits it. A true format change
requires coordinated engine readers, encoded data, GUI parsers/writers, validators,
and any affected import/export/patch paths. A future supported variant should name
its format/version and provide those codecs and compatibility checks. Unsupported
formats should remain source-owned rather than being rewritten using vanilla GUI
assumptions. Arbitrary ASM can disguise a layout change as plausible vanilla bytes;
current ownership/parity checks are not a general detector or runtime proof of such
changes. Automatic format detection/adapters are not implemented by this pilot.

### Authority and patch backends

SMEDIT does not try to reverse-edit arbitrary handwritten assembly. Each value
has one authority for a given build:

- Saved files under project `overrides/src/` are user-authored ASM.
- Saved files under project `modules/` are user-authored standalone ASM, compiled
  in the explicit order stored beside them when enabled. Disabled module source
  is preserved without contributing bytes or blocking the build. Module bytes receive an
  `asm-module:<name>` owner when Asar's source map identifies their range.
- Structured room, graphics, music, map, and patch settings in the `.smedit`
  model are GUI-authored data.
- Source generated from GUI data is a temporary, reserved build product. It is
  deliberately absent from the editable workspace, which effectively freezes
  that generated region against a second source of truth.

If user-authored ASM and a GUI feature target the same byte, the ownership plan
reports a conflict instead of choosing one silently. For reciprocal structures
such as room data, the safe future path is a shared typed codec—decode source or
ROM into the semantic model, edit that model, then encode a generated asset—not
text replacement inside a bank file.

Both build modes ultimately produce the same kind of output: a binary SNES ROM.
The difference is where an edit enters the pipeline:

```text
Loaded ROM mode
  loaded ROM
    → SMEDIT semantic edits and ROM-byte/IPS patches
    → validation
    → final ROM

ASM source mode
  ASM source + extracted data assets
    → generated assets and supported ASM patch modules
    → Asar compilation into a ROM
    → remaining post-compile ROM-byte/IPS patches
    → validation and parity proof
    → final ROM
```

In other words, ASM is an earlier build stage rather than a different final
format. ASM mode does not require every existing patch to acquire a source
implementation before it can be used.

Terminology matters at this boundary:

- An extracted **`.bin` source asset** is input to the disassembly, normally
  consumed by an `incbin` directive. Graphics and compressed room data are
  common examples.
- A **ROM-byte patch** is a set of writes to offsets in an already compiled ROM.
  IPS records and SMEDIT's fixed hex writes are examples.
- A generated **ASM overlay/module** is source input compiled by Asar before the
  remaining ROM-byte patches run.

All three contain or produce bytes, but they belong to different stages. The
documentation avoids calling ROM-byte patches “`.bin` patches” so `.bin` remains
unambiguous shorthand for disassembly source assets.

A patch can advertise a ROM implementation, an ASM implementation, or both,
but one build selects exactly one implementation. **Loaded ROM** uses direct ROM
writes. **ASM source** prefers an explicitly registered source implementation;
patches that have not migrated yet continue through the post-compile ROM backend.
Migration is atomic per patch family: if any required record cannot be represented
safely, the complete patch stays on the ROM backend for that build.
The two current ASM implementation levels are:

1. **Generated overlay** — validated write intents become a readable temporary
   Asar `org`/`db` module. This establishes source ownership without pretending
   byte patches are already symbolic source.
2. **Curated module** — a future patch-specific implementation can use labels,
   mnemonics, macros, and source-level allocation while keeping the same backend
   and parity contract.

Samus Physics is the first dual-backend patch. Its GUI remains authoritative;
Loaded ROM mode uses the established writer, while ASM mode compiles the
generated overlay and records those bytes as `ASM_PATCH`. The pre-materialized
ROM plan remains the oracle, so the final output must be byte-identical. This
lets patch families migrate incrementally rather than forcing an unsafe all-at-
once conversion.

The real-Asar combined-backend regression also includes an enabled legacy byte
patch and a disabled conflicting byte patch. It compares the enabled legacy and
Samus Physics results with Loaded ROM mode, checks unchanged-build cache reuse,
and verifies that a later invalid patch is still reported as a build failure.

## Architecture

- `AsmReferenceRepository` owns download, archive safety, transactional cache
  activation, ROM normalization, exact range extraction, and metadata.
- `AsmProjectWorkspaceRepository` owns transactional project-sidecar creation,
  immutable original/working-tree separation, bounded atomic source writes,
  trackable source overrides, modified-file detection, offline restore, and
  recoverable repair of incomplete workspaces.
- `AsmProjectCompiler` performs clean out-of-tree reference/project builds,
  preserves optional copier headers, captures Asar diagnostics, requires a valid
  emitted symbol map, applies size-checked staged data overrides, and returns
  separate minimal authored-source, generated-asset, generated-room, and generated-patch ranges
  rather than an opaque ROM replacement.
- `AsmBuildArtifactRepository` retains the latest local Asar log and WLA map;
  `AsmBuildOutputParser` turns compiler messages into file/line diagnostics and
  `AsmWlaSymbolParser` indexes emitted labels and exact source-line addresses.
  Every retained report includes a fingerprint of the source tree that produced
  it, so repaired source can never inherit stale errors after reopening SMEDIT.
- `AsmSourceLinter` catches data literals that exceed their explicit
  `db`/`dw`/`dl`/`dd` storage width before Asar can silently keep only the low
  bits. It also resolves complete `%macro(...)` calls and checks their argument
  counts, including variadic minimums. The editor runs these conservative checks
  after a short typing pause and immediately feeds Problems plus red/yellow source
  rows; incomplete calls are ignored while being typed, and Asar remains the
  authority for the complete language. Intentional truncation remains expressible
  with an explicit mask.
- `AsmSourceAssetMaterializer` projects eligible write-plan bytes into exact
  manifest-owned `data/` files, excludes allocations and ambiguous ownership,
  and leaves the project workspace unchanged.
- `AsmSourceRoomMaterializer` atomically converts the complete validated
  existing-room write graph—including allocator-owned payloads and pointer
  changes—into a temporary ASM input. It cannot partially migrate a graph, and
  project-created rooms deliberately fall back until source IDs are defined.
- `AsmRoomPlmTable` encodes the first typed generated room resource. Its name
  follows a consuming room/state identity rather than its allocation address;
  all consuming state-pointer fields reference that label. Discovery decodes
  reachable lists from the validated plan and checks full-resource ownership.
- `AsmPatchBackendRegistry` explicitly declares which patch families have an
  ASM implementation; unregistered patches retain the ROM backend.
- `AsmSourcePatchMaterializer` converts validated writes for a selected generated
  overlay backend into temporary Asar source and separately owned `ASM_PATCH`
  ranges. Overlapping or out-of-ROM records fall back instead of being guessed.
- `AsmToolchain` pins and verifies Asar 1.81, preferring an explicitly configured
  executable, then the release-bundled native compiler, and only then using or
  provisioning a managed developer compiler.
- `AsmSourceParser` reads `main.asm` include order and descriptions, then indexes
  every source file, authored section, global label, arbitrarily nested dotted
  label, flattened local alias, struct member (including indexed forms such as
  `Enemy[1].properties`), Asar/WLA `Parent_Local` alias, cross-reference, and
  extracted asset. This lets
  a reference such as `DebugConst_DisableAudio` navigate to the `.DisableAudio:`
  declaration beneath `DebugConst:`. Reference resolution uses the same
  local-scope rules as label navigation and ignores comments and quoted strings;
  it is not a raw text search.
- `AsmSourceReferenceAuditor` compares every navigable reference in the pinned
  source with Asar's emitted WLA symbols. `:desktopApp:asmSymbolCoverageTest`
  fails if any emitted symbol used by source cannot reach a SMEDIT definition;
  the strict parity report runs that audit after rebuilding the reference.
- `AsmAddressAtlas` is the shared bidirectional address layer. It converts
  canonical LoROM SNES/PC coordinates and resolves exact source anchors,
  contextual anchors, and extracted asset ownership without decoding assembler
  output heuristically.
- `AsmSemanticBridge` indexes exact addresses consumed by SMEDIT's production
  decoders and maps recognized source/assets back to Rooms, Tiles, Sprites, and
  Sound. The index is built once per loaded ROM so browsing assets does not
  repeatedly scan the room and species catalogs.
- `AsmWorkspaceState` owns reference/project selection, source edit buffers and
  dirty state, guarded multi-bank replacement staging, source/asset/library mode,
  cross-mode history, ROM freshness, preview state, progress, and safe navigation.
- `RomExporter.build()` is the single disk-independent export transaction.
  `RomExporter.export()` only adds the atomic output-file write around that
  validated result, so preview and export cannot drift into separate pipelines.
- `AsmRomPreview` compares canonical unheadered PC bytes, retains the write-plan
  owners and labels for each changed range, handles optional copier headers and
  expanded results, and supplies the three deliberately named read-only views.
- `AsmLibrary` owns the original guided lessons, complete mnemonic catalog,
  practical forms/examples, categories, and stable page identifiers.
- `AsmWorkspaceSidebar` and `AsmWorkspaceCanvas` provide the bank tree, search,
  syntax-colored source, navigable Library, real-source instruction examples,
  and binary inspector. Typography is taken from SMEDIT's global UI setting.
  Shared selectable, two-axis text panes keep source and hex navigation behavior
  consistent.

The install contract is covered by normal synthetic archive/range tests. The
real pinned download plus all 1,130 byte-exact extractions can be exercised with:

```bash
export SMEDIT_TEST_ROM='/path/to/clean/unheadered/Super Metroid.sfc'
./gradlew :desktopApp:asmReferenceIntegrationTest
```

## Reciprocal source/GUI ownership — first authoring slice

The generated room backend above proved compilation/export parity; it was **not**
yet reciprocal source editing. The target is one authoritative representation per
resource, with GUI and source/raw views acting on the same document. Source-owned
tables belong in authored ASM; graphical/level assets can instead own project
data files referenced by ASM. Neither requires a second editable `db` dump of the
built ROM. Room Data remains a last-successful-build inspection report.

In ASM source mode, supported PLM lists now resolve their authority automatically
against the immutable source/ROM baseline. There is no per-room **Link** step:

| Authored ASM list | Room-editor changes | Authority / behavior |
|---|---|---|
| Unchanged | None | Normal room editing remains available; opening the field dialog does not take ownership. |
| Unchanged | Objects, scroll commands, or state graph | Room editor. Existing additions, removals and state differences remain authoritative and are included by the established build backend. |
| Changed, supported fixed layout | None | ASM. The room preview follows source automatically, including after save/reopen. |
| Changed | Overlapping GUI resource/graph changes | Explicit conflict. Neither version is discarded; build stops until ownership is resolved. |

Comparison uses decoded values, not whitespace, comments or literal spelling.
Sharing is checked across every consumer, not only the currently selected room.
Automatic ownership is derived from the documents rather than saved as another
toggle. Source Undo back to the original values releases that automatic ownership.
Build-time checks run independently of the GUI, so visiting Info first is
not required for either protection or correct export.

**Info → State Data → Placed Objects → Edit objects…** opens compact field
controls for an unchanged or source-owned supported list. The dialog names the
rooms/states sharing the list and the current fixed-size boundary. Changing
a literal X/Y or parameter updates the actual `%PLMPopEntry` token in project
`bank_8F.asm`, retaining surrounding labels, comments, other literal spellings and
line endings. The **ASM** action opens that same editable declaration, not the
built-ROM report. Editing a supported source field updates the room's PLM preview
without building. GUI and source edits share the source document and undo/redo
history. Normal project Save (including Cmd/Ctrl+S outside ASM) saves pending source
buffers too; it does not trigger a build.

Until first opened as placement source, GUI-managed rooms show **Objects · Room
editor**. Their original Bank `$8F` list is a baseline, not a second edited version.
For example, Landing Site may have a rewritten state graph, common item additions
and state-specific exceptions—not merely a longer vanilla list. The migration
below preserves those differences instead of flattening them into one shared table.

### Selected-object navigation

Right-click an item/PLM's tile on the room canvas, find **Items / PLMs** in the
tile properties panel, then click **ASM** next to its name. In source
mode, navigation verifies the selected room/state's list identity and matches
the full ID/X/Y/parameter tuple against the **current buffer**, including unsaved
changes. It highlights the matching entry rather than stopping at the population
label or opening the shared behavior definition. Identical duplicate records,
invalid drafts, ownership conflicts and unmatched states are not guessed.

Original list identity follows the room state's symbolic `%PLMPop` reference,
verified against the base ROM's complete list. This recovers the missile-refill
and Big Pink lists despite their duplicated `$8F:8550` population annotations in
the pinned reference. Address-only lookup retains all candidates and requires a
unique full-list ROM match; conflicting state references remain unavailable.

For a supported GUI-managed room, this action now automatically migrates its
complete effective object lists into project source, then opens the selected entry.
This changes source/ownership **in memory**, without compiling, exporting or
touching the base ROM. Project Save persists both the source and state identities.

If safe migration is unavailable, ASM opens a compact **Placement** inspection: room,
selected condition, PLM type, tile X/Y and parameter, plus the reason source
navigation is unavailable. This is explicitly a read-only snapshot of the room
preview at selection, not the last build and not another editable ASM dump.
The actual migration refusal is shown; no guessed conversion occurs.
**Behavior** still opens the shared implementation. Back/Forward preserves the
captured placement context; snapshots are discarded when switching projects.
Navigation never uses the source lens's last-valid cached preview as if it were
current authored text.

### Fixed-layout authoring boundary

Earlier explicit links remain supported through the project's
`asmWorkspace.plmSourceBindings` identities (label, original pointer, record count),
**not another list of object values or PLM deltas**. No new binding is needed for
automatic source recognition or field edits.
The immutable original source supplies the initial identity/layout checks; the
project's authored source owns the values. The existing ROM-only workflow is
unchanged for unlinked resources. Linked resources require ASM mode.

This intentionally bounded pilot supports the standard six-byte records expressed
as single-line `%PLMPopEntry(ID, X, Y, Param)` calls and a zero-word terminator:

- Decimal, `$` hexadecimal and `%` binary literals are editable through the GUI.
  Known pinned source labels are decoded, but the GUI never silently replaces a
  symbolic field with a literal. Edit that expression in ASM explicitly first.
- Record count and source/state-pointer placement stay fixed. Add/remove,
  relocation, per-state detachment and arbitrary expressions are next steps, not
  implemented reciprocal capabilities. Existing unlinked room editing still
  supports its usual additions/removals through the established build backend.
- Invalid/incomplete source or a changed PLM macro keeps the session's last valid
  preview, marks it out of date and blocks visual writes to that resource. A stale
  object dialog cannot overwrite a newer source revision. On reopen there may be
  no last-valid session preview; the source problem is still explicit.
- For older explicit links, **Use room editor** requires original object values
  first. Automatic source ownership instead releases on restoring the source
  values. Neither action hides changed source behind a base-ROM preview.
- Saving checks both workspace and authored override text against the buffer's
  saved baseline. External changes are rejected, not overwritten. Automatic
  external-file merging/reloading is not implemented.

Builds verify the decoded model against actual Asar bytes **and** its emitted
label address, confirm every existing state reference, then claim the complete
table and state-pointer fields as source-owned, including unchanged bytes. Thus a
patch cannot overwrite an unchanged byte in a linked list, and the GUI exporter
cannot replay an independent PLM delta on top. Compiled source cache reuse retains
these ownership claims. The project compiler does not guess custom engine layouts.

Validation: `AsmPlmDocumentTest` covers lossless field edits and rejected formats;
`AsmPlmSourceBridgeTest` covers reciprocal buffers, shared undo, invalid/stale
drafts, ownership, persistence and external-edit rejection, plus exact placement
navigation, GUI-owned fallbacks, state mismatch and inspection history. The strict
`asmBuildIntegrationTest` includes a disposable real-ROM Landing Site test proving
GUI → source → GUI → Asar output **without linking**, retained sharing, undo/reopen
and patch-conflict rejection. Another fixture combines a rewritten Landing Site
with common/per-state item edits and an independently source-edited Wasteland,
then verifies that overlapping source/GUI edits fail without dropping either.
Tests never edit the user's Sandbox or other live project.

### Fast room projections and startup

The desktop opens a small room-source workspace (`main.asm`, `macros.asm`, and
`bank_8F.asm`) before the full IDE index. Room objects can render and be edited
while the remaining banks, references, and diagnostics initialize in the background.
The bottom status bar reports **Loading room objects…**, **Indexing ASM…**, and
**Checking ASM…** without adding another toolbar. A failed index retains the usable
room workspace and offers **Index unavailable · Retry** in that same bar. A late
global-reference load never locks project editing or replaces the project view.

`smedit/asm/projections/` contains disposable decoded views and immutable baseline
symbol lookups. Room snapshots include source/dependency SHA-256 keys, a codec version,
payload checksums, ROM identity, and stable room/state identities. Symbol lookups
are keyed to the complete immutable source snapshot. Cached scalar
tokens are checked against the current source. Missing, truncated, incompatible,
or checksum-invalid snapshots are rebuilt; cache write failures do not prevent
valid previews. Only a few generations per cache family are retained. No preview
cache is an editable authority or a ROM-build input. Builds retain their independent
source decoding, allocation, Asar output, and final-ROM parity checks.

The live object model is keyed to its relevant source, macro definitions, and state
membership rather than the global editor/index revision. Editing another bank or
changing unrelated room content therefore does not reparse the PLM view. ASM edits
invalidate the affected model; GUI edits still change those same source values.
Invalid drafts retain the session's last valid preview, mark it **out of date**, and
block visual mutations. With no valid source preview, the canvas does not silently
substitute vanilla ROM items.

Before source is indexed, generated bank mirrors are reconciled with their authored
overrides or immutable original snapshot. Differing old mirror contents are preserved
under `smedit/asm/recovery/`; authored files are never overwritten by this recovery.
Per-project synchronization serializes short mirror/save transactions, not the full
index rebuild. External helper consumers are read from authored sources and unsaved
buffers, including disabled modules, even while the IDE index is incomplete.

Future resource codecs can reuse `AsmVerifiedCache` with their own format version
and complete dependency keys. Their cached models must remain disposable, must be
validated, and must not bypass the resource's normal source/build ownership checks.

### Relocatable room-object source

`AsmRoomObjectSource` is the next, bounded step beyond fixed original lists. On
first **item → ASM** navigation for a supported GUI-owned room, the bridge:

1. Resolves its stable state manifest and computes complete effective PLM lists
   from the loaded ROM, common edits and state exceptions. Existing independent
   source edits, changed record layouts and unsupported resource changes refuse
   conversion without deleting either version.
2. Appends authored `SmeditObjects_<room>_…` macros to editable `bank_8F.asm`.
   State wrappers reference List macros and shared lists retain sharing. Lists
   contain direct `%PLMPopEntry` records and managed rows for grey door rules
   and [shot, pressure and collision switches](../rom/data_format.md#shot-pressure-and-collision-switches).
   A switch can open or toggle a gate or door, or reveal a Visible pickup.
   Its managed row can include a pressed tile and a half-height pressure
   plate setting. Toggle doors reset on room entry and use only linked
   switches in that state. The pickup
   stays a normal authored row with its own position and collection flag.
   The planner replaces those managed rows with allocated header addresses in
   the compiled population. State-local exceptions stay local.
   Original vanilla declarations and surrounding source are unchanged.
3. Verifies that decoding those macros reproduces every effective list, then
   retires only the room/state `plmChanges` streams. Project JSON stores
   `RoomEdits.asmPlmSourceVersion = 1`, plus existing state identities—not a second
   authoritative copy of the object values. Historical operations and unrelated
   tile/enemy/FX edits remain intact.

Both ASM edits and ordinary GUI object add/remove now change those macros. A
state-local edit first forks a shared List, while **All states** writes the actual
PLM row into each current list (once per physical list, not once per consumer).
Duplicated rows retain the same pickup flag ID: they represent one collectible
across room states, not multiple pickups.
Added conditions clone their template's list, inheriting common additions/removals
**and template exceptions**.
Editing a row directly in ASM or the scalar dialog changes that list and any
states sharing the whole list. Equal rows in different lists are independent;
editing one does not silently rewrite the others. Use **All states** in the room
view to deliberately apply a change to every list. The scope indicator describes
current membership: an identical object present once in every state shows All states,
not a hidden per-object link.

The inspector's **Add new PLMs to** preference defaults to **All states** and applies
to items, stations, gates, door caps and scroll triggers/extensions in both backends.
It is not an existing object's scope indicator. Each object's membership menu shows
its actual coverage and offers **Edit this state**, **Edit all states**, **Apply to all
states**, and explicit removal scopes. Normal edits preserve existing membership;
an intentional local edit detaches a shared list. A broad edit refuses distinct
objects/command streams or incompatible gate/door-cap collision geometry in another
state. Save rows keep one shared spawn; gate body/shot-block rows move together in
GUI transactions. Raw ASM edits still affect the list/resource explicitly edited,
not every independently duplicated row.

In single-state rooms, All states and This state have the same membership. Adding
a condition shares its template's existing List; a subsequent state-local placement
forks the List. This direct-row form also matches the pinned vanilla bank `$8F`
PLM declarations (`%PLMPopEntry`, followed by `dw $0000`). Identical bytes in independent lists
are **not** evidence of intentional sharing and are never automatically merged.

Migration, GUI placement/scalar edits, and source/project Save tidy the affected
room's owned helper graph in the same source undo step. Legacy Common calls expand
to direct rows in every active list, including shared and independent multi-state
lists. Unreferenced Common/List definitions and wrappers for deleted states are
removed without changing entry order, literal spelling, values, or live List
identities. Surviving list names are not renumbered. Handwritten comments are retained;
generated item-name comments and the old helper-based header are refreshed. Calls
elsewhere in the bank or other indexed project sources, including unsaved/disabled
custom modules, protect legacy definitions even though managed lists now contain
direct rows. Unknown helper bodies are conservatively retained. This is
a bounded source transformation, not an arbitrary Asar dead-code optimizer.
The decoded resource graph must match before/after cleanup or the edit is refused.

Malformed authored records block GUI placement/removal without queuing an edit or
overwriting the draft. The status bar reports **Object edit blocked** in error
color for 12 seconds; malformed PLM rows include `bank_8F.asm:<line>`. Correct the
source and retry the placement. A successful edit replaces the stale error status.

Older saved rooms receive this cleanup on their next GUI object edit or Save, even
if the bank was already saved and no GUI placement changed. Build/Run preparation
also saves managed source first. Merely opening or navigating does not rewrite
authored text. Invalid drafts remain saveable and are not cleaned until repaired;
Build still validates the complete tree. Cleanup is source-undoable, and newer
typing during Save remains unsaved. Redo, save/reopen, and item → ASM navigation use
the resulting document. Synthetic
tests cover repeated add/remove, single-to-multi-state transitions, state exceptions,
external consumers, comments/CRLF, and exact undo. The strict Asar integration test
also builds Bubble Mountain before and after adding a condition and compares every
compiled state list with the source model.

Authored PLM entries carry short `; PLM: <name>` comments, using
the editor's item/door/scroll names (including project custom items), plus a field
legend and list terminator comment. Unknown IDs remain identified by hex, not a
guessed item name. GUI object edits refresh these names in the same undo step;
handwritten comments, numeric spelling and original bank declarations are retained.
Additional notes can follow a second semicolon. Comments never determine object
values. Existing authored rooms acquire comments on their next GUI object edit or Save;
merely opening a source file or typing ASM does not automatically rewrite it.

At build time the shared room planner receives the decoded source lists. It
allocates variable-sized, whole resources in bank `$8F` and rewires every state
pointer. The generated placement plan calls the **authored macro**, not a copied
editable dump. Asar must emit exactly the planned bytes, table sizes and pointers;
whole-resource claims and final-ROM parity still protect against overlapping
patches. A missing source document, unknown format version or leftover independent
PLM deltas fails closed. ROM-only/headless builds cannot silently ignore the marker.
Allocation addresses remain build results, not persisted source identities.

Migration is one source-undo step that restores both text and the prior GUI PLM
streams. It refuses undo across changed state membership. GUI object Undo/Redo
uses source history and rejects stale revisions. A newly added state's declaration
cannot be undone while that state still references it. Source Save also persists
the project's room-state/ownership metadata. Ordinary Project Save includes all
dirty source banks and checks already-saved managed room blocks for cleanup.

Current boundaries: this conversion supports existing rooms in projects without
added rooms. Changed resource links, conflicting
original-source edits and arbitrary macro expressions still need review. Compound
tile/PLM operations and whole-room reset now use the transactions described below.
Original fixed-layout declarations retain their earlier count/address restriction;
the appended managed lists support growth/shrinkage and state-local detachment.
This is **object-source migration, not full room-header/selector/level-data source
authoring**. Room Data remains a read-only build report.

Validation adds synthetic `AsmRoomObjectSourceTest` coverage and migration/undo/
save/reopen bridge tests. The strict real-ROM integration compares migrated Landing
Site states with the established ROM exporter, then exercises GUI edits, shared
undo, a new condition, source-list growth, real Asar output and cache reuse. No test
reads or modifies a user's live Sandbox project.

Next: other source-aware compound edits, initial room scroll tables, a first asset-owned
graphics example, and stable source identities for project-created rooms; then
extend the same authority contract to the rest of the room graph.

### Reciprocal scroll-trigger commands

Source-owned room objects now support the referenced command resource of a `$B703`
scroll trigger. In a source-owned room, select its tile → **Edit commands** to use
the screen grid; **ASM commands** opens the exact command declaration. **ASM** on
the object still opens its placement row. Creating a scroll behavior writes the
placement and commands in one shared source/undo transaction.

```asm
macro SmeditObjects_ACB3_Scroll_1()
    db $00, $01 ; Screen (1, 1) → Blue (normal)
    db $03, $02 ; Screen (2, 2) → Green (open + lower view)
    db $80 ; End of scroll commands
endmacro

; Inside each affected state's object-list macro:
    %PLMPopEntry($B703, $04, $05, SmeditObjects_ACB3_Scroll_1&$FFFF)
```

Screen IDs in code are zero-based row-major indices; the GUI and generated comments
use one-based screen coordinates. Each command is a byte screen index plus a byte
scroll value (`0` red, `1` blue, `2` green); `$80` terminates the stream. This is
**runtime trigger behavior**, not the room's initial scroll table or a simulation
of the running camera. The grid uses the editor's configured font sizes and can
scroll horizontally instead of shrinking cells in wide rooms.

Command values are authoritative in the authored Bank `$8F` source. A named
reference has no physical pointer until Build: its numeric preview parameter is
an internal placeholder, not an address. The typed preview cache retains the
resource name and verifies its body and room bounds against current source.
Build allocates each referenced identity once in bank `$8F`, emits its label and
macro invocation, then assembles the referencing PLM lists. Exact command bytes,
terminators, list bytes, state pointers, complete allocation claims, and other
write owners are checked against the established planner. No command values are
duplicated in project JSON or reapplied as a second post-compile room patch.

GUI edits target the selected trigger in its chosen scope. New placement defaults
to **All states**; existing triggers retain their membership unless their scope
menu requests otherwise. **This state** copies shared lists/commands on write;
**All states** updates the affected trigger rows together with their command reference.
Another trigger is not changed implicitly. Editing a
shared command macro directly in ASM updates all its references. Independent
equal streams are not deduplicated by their contents. Unused supported owned
macros are pruned; helpers mentioned by custom source (including disabled modules)
remain protected. Source Save refreshes screen/value annotations and preserves
handwritten notes. Stale open GUI drafts refuse to overwrite newer source.

Existing custom room/state command maps migrate into named resources with their
sharing preserved; source undo restores their legacy metadata. Original numeric
ROM command pointers remain intact until a GUI edit creates a private named
resource. Verified `RoomPLM_*` declarations are read from current project source,
so supported literal ASM edits are visible immediately. Unknown hack pointers use
the loaded ROM; a changed or unsupported known declaration does **not** silently
fall back to old ROM bytes. Matching an address alone does not establish source
ownership: a hack's differing ROM commands are retained when the source baseline
is untouched, while changes on both sides require review. Build verifies original
fixed pointers against actual compiler labels and command bytes; a mismatch
blocks the build with guidance to import a named resource. Original declaration
resizing is not a new general room-source layout guarantee; use the relocatable
named form for GUI growth.

The bounded codec rejects missing/misplaced terminators, non-byte expressions,
invalid values, out-of-room screens, duplicate screen writes that the grid would
otherwise discard, cross-room resource references, and ambiguous placements.
An empty named stream is a valid no-op and remains visible as an empty-behavior
diagnostic. Invalid drafts remain saveable, but source-owned edits/builds fail
closed. The synthetic tests cover source/GUI round trips, shared-state isolation,
undo, save/reopen, cache validation, growth/removal, header handling and conflicts;
the strict real-Asar integration checks migration, growth, empty streams, actual
pointers and preservation of a ROM-only patch in a disposable project.

### Reciprocal save-station spawns

Source-owned existing rooms now support save-station PLMs **and their paired
load-station records**. In the tile inspector use **Add Station / Gate → Save
Station**, then **Apply Spawn**, **Reset/Auto**, or **Spawn ASM** on the station.
The ordinary **ASM** link still opens its placement. The spawn link adopts an
unchanged native record on demand, then opens the authoritative authored fields.
No extra toolbar or second editable generated-data page is introduced.

```asm
macro SmeditObjects_91F8_Save_0_2()
    dw $91F8 ; Room · bank $8F
    dw $8916 ; Incoming door · bank $83 (example: must actually enter this room)
    dw $0000 ; Door BTS
    dw $0000 ; Camera X
    dw $0000 ; Camera Y
    dw $0068 ; Samus Y · screen top
    dw $FFE0 ; Samus X · screen center (-32)
endmacro

; In a state's PLM list: this parameter is a slot, NOT the record's address.
    %PLMPopEntry($B76F, $08, $08, $8002) ; Save slot 2 in the room's area
```

The name encodes owning room, area, and slot. The seven words are one fourteen-byte
bank-`$80` record; authored values live beside the PLM macros in the same Bank
`$8F` source buffer, while the checked build placement invokes the macro at the
actual load-table slot. Its original Bank `$80` declaration is baseline data,
not a competing editable authority after adoption. Editing that baseline record
too produces an ownership conflict before the authored record can overwrite it.

The spawn is **shared across room states** because the engine indexes by area
and slot, not by state. State-local placement still detaches the PLM list. Removing
one state's station keeps its spawn while another state references it; removing
the last reference through the GUI writes an explicit seven-zero-word released
record. That declaration intentionally survives list cleanup, so reopening or
rebuilding cannot resurrect the original slot. Raw ASM can retain an independent
nonzero checkpoint record after removing its PLM; that is an explicit source
choice, not an automatic deletion. Released source slots remain claimed by their
room and may be reused there, not silently transferred to another room.

Ordinary source saves are limited to areas `0..5` and indices `0..7`. Allocation
reserves occupied native records, other rooms' authored records, and legacy GUI
overrides. A matching room pointer is insufficient to claim the gunship: an occupied
native record must also have a verified ordinary save PLM for that slot. Elevator,
Ceres, debug, and other engine-owned destinations are not spare save capacity.
The incoming door must enter the owning room; cross-area save migration is still
a separate compound operation. Duplicate owners, a PLM pointing at a released or
missing spawn, wrong rooms/doors, altered record widths and out-of-word values
fail closed. Invalid drafts remain saveable and a last-good preview is not an
editable current model.

Placement plus spawn authoring is one source/undo transaction. **Apply Spawn** also
updates camera and Samus fields in one undo step. Negative offsets use ordinary
sixteen-bit two's-complement values; out-of-range GUI input is rejected rather
than wrapped. Unchanged scalar spelling, CRLF, symbolic fields and handwritten
notes survive GUI edits. Changing a symbolic field visually requires first making
that expression a supported literal in ASM. Native door BTS is preserved when
creating/adopting a record, and remains directly editable in authored source.
Legacy GUI spawn overrides migrate into source with metadata restored by undo;
there is no duplicate JSON spawn value for an adopted slot.

Typed caches verify current save declarations, native ownership, area/state links
and the base ROM. Builds claim all fourteen record bytes (including unchanged
bytes), assemble the actual macro, check its byte count and exact planner output,
and preserve the post-compile ROM-patch path. The regression tests cover headers,
negative offsets, notes/symbols, slot protections, shared-state lifetime, stale and
invalid previews, undo/reopen and mixed ASM/ROM-patch output. Header coverage also
fixed a pre-existing parser bug: the load-station pointer-table read must include
the copier-header offset, just like its target-record reads.

#### Batch acceptance checks

1. In an already source-owned room, add a save station through the tile inspector.
   Select it, open **Spawn ASM**, change a Samus offset and verify the inspector.
2. Change both camera and spawn fields with **Apply Spawn**; one Undo restores both.
   Save/reopen and confirm the same values return without a full IDE index wait.
3. Duplicate the room state, remove the station from one state, then from its last
   state. Verify the first removal keeps the shared record and the last releases it;
   Undo restores the station and record together.
4. Build/Run with an unrelated existing ROM patch enabled. In the emulator, test
   saving and resuming from the station on a suitable floor (the PLM does not build
   room geometry for you).
5. Batch-check energy/missile refill stations, map stations, gate color/direction,
   door-cap variants and scroll extensions. These use the same direct PLM-row lens;
   only save and scroll triggers require the new linked-resource codecs.
6. Leave **Add new PLMs to → All states** selected and verify new placements appear
   in every branch. Use an object's membership menu to **Edit this state**, recolor
   a gate/door cap, and verify the sibling is unchanged. Undo restores the complete
   operation. Distinct sibling variants should block **Apply to all states**.

## Reciprocal initial screen scrolls

**Info → Screen Scrolls → Initial grid → ASM** opens the selected state's
actual authored table. Changing a grid cell automatically adopts the room in ASM
mode; there is no Link step and no dependency on adopting PLMs. ROM-patching mode
continues to use its existing state-scoped scroll edits.

Initial values live only in `bank_8F.asm`:

```asm
macro SmeditScrolls_91F8_Table_1()
    db $02 ; Screen (1,1) · Green
    db $01 ; Screen (2,1) · Blue
    ; ... exactly width × height bytes; no terminator
endmacro
macro SmeditScrolls_91F8_State_73746174652d31()
    %SmeditScrolls_91F8_Table_1()
endmacro
```

`asmInitialScrollSourceVersion = 1` is an ownership marker, not a stored second
grid. Adoption imports current GUI common/state overrides and retires those deltas
with metadata-aware Undo/Redo. Sharing follows original pointer identity **and**
effective values; independent equal-valued tables never become aliases. GUI edits
fork a shared table for the selected state. Raw edits of a shared table affect all
its wrappers. Added states clone their template; reordering uses stable IDs.
Private scalar edits preserve whitespace, CRLF and handwritten notes. Generated
coordinate/color comments refresh on GUI edits/Save; unreferenced owned tables and
deleted state wrappers are pruned, except those referenced elsewhere in project ASM.

The small typed lens is independent of the full IDE index and caches the macro
envelopes for the exact buffer revision. It accepts `db` color literals and verified
baseline symbols, validates every active wrapper and exact dimensions (at most
50 screens), and never guesses arbitrary expressions. Invalid drafts stay saveable;
the last-good grid is shown with an error and cannot overwrite that draft via GUI.
Build decodes current saved source, never a preview/cache, then allocates each named
table once in bank `$8F`. Asar invokes the authored macro and writes symbolic state
pointers at `+$0E`; full allocation/pointer claims and exact compiled-byte parity
protect the result. Original ASM pointer/table/header changes which conflict with
this adopted resource fail before replacement. The source-built native scroll loader
at `$82:EB20-$EB6B` must also match the loaded baseline; a custom byte layout/preset
needs a matching codec rather than silently reusing this lens. Ordinary ROM patches retain their
normal post-compile ownership checks. `$0000/$0001` presets are never treated as
addresses; adopted grids always receive concrete tables.

Engine correction: `$82:EB3D-$EB67` generates Green on upper rows and Blue on the
bottom row for `$0000`; only a one-row room is uniformly Blue. `$0001` remains all
Green. This preview correction applies to both build modes. Initial tables still
precede PLM setup, incoming Door ASM, room setup ASM and gameplay writers, so changing
one does not remove a trigger/door override. Trigger command macros are a distinct
format with an `$80` terminator.

Acceptance: use Landing Site, change a cell, open **Initial grid → ASM**, change
its `db` byte and return to the room. Switch states to check isolation, Undo/Redo,
save/reopen, then Build/Run with an unrelated patch enabled. Native multi-row preset
rooms should preview Green above/Blue bottom before editing. Synthetic tests cover
round trips, aliasing, migration, malformed drafts, notes, headered allocations and
ownership guards; `asmBuildIntegrationTest --tests '*initial screen scrolls*'`
checks real Asar output, coexistence with PLM authoring, sentinel materialization,
new-state graph relocation, ordinary patches and base-ROM immutability.

Current boundaries: project-created rooms are guarded rather than partially
translated. Room generation, resizing and reset now have joint
source/layout transactions (see below). Explicit re-sharing controls remain
future work.

## Reciprocal room FX

**Info → Default FX → ASM** opens the selected state's authored header in
`bank_83.asm`. Each existing door-specific row also has an **ASM** link. A visual
FX edit automatically adopts the room's supported tables in ASM mode, independently
of PLMs or initial scrolls. ROM-patching mode retains its normal FX overrides.

The authored table contains readable, commented `dw`/`db` fields: four words
(incoming door, liquid start, target, signed 8.8 speed), then eight bytes
(delay, type, A/B/C options, palette effects, animated tiles, palette blend).
State wrappers name the table; JSON records only `asmFxSourceVersion = 1`, not
a second copy of its values. Adoption imports existing common/state/door overrides
and retires them with metadata-aware Undo/Redo.

Generated type fields include the native effect name, for example
`db $06 ; FX Type - Water`. GUI edits and Save refresh those generated names while
preserving scalar values, CRLF and semicolon-separated handwritten notes. The
dropdown, decoded header and writer share `NativeFxTypes`; old SMILE labels such
as `$18 = Lightning` are not used as native handler names. `$0E-$1E` are explicitly
Unused/no-op-handler slots in this dispatch. Invalid drafts still save unchanged.

Ordered incoming-door headers remain intact. The engine chooses the first match
or the complete Default header (`door = $0000`); that header ends lookup itself.
A table without Default ends with the **two-byte** `dw $FFFF` stop, which also
represents an empty/no-FX table. Editing Default in such a table adds a complete
header without removing its door branches. FX type is an **even byte offset** into
the native dispatch table (`$00-$2C`), not a sequential enum. Palette blend is also
a byte offset, not an arbitrary palette ID.

GUI edits detach a shared table for the selected state. Raw edits affect every
state wrapper referencing that table. Room-wide FX operations update each distinct
resource once; new conditions inherit their template and later detach on editing.
Independent equal-valued tables never become aliases. Scalar edits preserve manual
notes and whitespace. Save/GUI cleanup removes unreachable owned declarations while
keeping references from custom ASM. The lightweight startup index includes both
banks `$8F` and `$83`, so FX adoption does not wait for the full IDE index.

The typed lens validates every active wrapper, field width, record layout, selector
order, unique selectors, incoming-door destination, native type offset, stop and
bank boundary. Invalid drafts remain saveable; the last-good preview is marked with
the problem, and GUI writes cannot overwrite it. Format failures retain an authored
file/line in the build drawer; an unsafe FX type links directly to its field.
The map previews **Default FX**,
not a simulated incoming-door choice or later runtime mutation. Door-specific
values remain editable in their separate rows.

Build decodes saved source, allocates whole tables in bank `$83`, invokes the
authored macros at checked placements, and emits symbolic state pointers at `+$06`.
Complete resource/pointer claims and final Asar-byte parity compose with PLM,
initial-scroll and save-spawn authoring, state-graph relocation and ordinary ROM
patches. Conflicting edits to original state pointers/FX bytes fail explicitly.
The initial source-built native loader at `$89:AB82-$89:ACC2` and dispatch pointers
at `$83:AC18-$83:AC45` must match the loaded baseline; custom layouts/dispatches need
a matching codec. These checks are bounded ABI checks, not proof of arbitrary hack
runtime behavior.

**Indexed FX is a separate boundary.** Mother Brain's table at `$83:A0A4` has
two additional headers *after* Default, selected by her AI through `Load_FX_Entry`
(`$89:AB02`). Moving only the door-visible prefix would break her acid transitions.
Adoption therefore blocks that native table without replacing source or metadata.
Supporting it needs explicit indexed records/consumers, not a relaxed door parser.
Project-created rooms remain guarded. Whole-room reset and biome themes have joint
source transactions (below). Arbitrary expressions are not interpreted
by this first FX lens.

Acceptance: in an ASM project use **Info → Default FX**, change water/height,
open **ASM**, edit a field, return and switch states. Check Undo/Redo, save/reopen,
and Build/Run with an unrelated patch enabled. Also check a room with incoming-door
FX: editing one branch must preserve Default and its siblings. `AsmFxSourceTest`
covers reciprocal edits, adoption, aliases, invalid drafts, startup-independent
preview, notes, strict reads, state cloning and headered allocation/ownership.
`asmBuildIntegrationTest --tests '*authored FX compose*'` verifies real Asar output
alongside PLMs, initial scrolls, door variants, empty tables, added states and ROM
patches; fixtures are isolated and the base ROM remains immutable.

## Reciprocal enemy populations and GFX

Existing-room actors now use the same source/GUI authority as objects and FX.
In an ASM-source project, **Info → Enemy Actors / Enemy Graphics → ASM**, or
an actor's **ASM** shortcut in tile properties, opens that room/state's authored
data rather than the species header. The first GUI add/remove/update also adopts
the effective lists automatically. ROM-only projects keep their established delta
path and do not show these source shortcuts.

One `bank_A1.asm` buffer contains the paired definitions, so population and GFX
changes have one atomic edit/save/undo boundary. The build planner places each
population macro in `$A1` and each graphics macro in `$B4`; their stable identities
do not encode allocated addresses. Per-state wrappers reference each list
independently: a GUI population edit forks only its shared population, and a new
species forks/adds graphics only when necessary. Raw edits to a shared declaration
affect every referring state. New conditions inherit the template's two references.
These paired state wrappers are planner recipes, not contiguous records to invoke
inline from a custom module; placement invokes the two tables in their own banks.
Saving removes unreachable owned helpers but retains definitions referenced by
other project source. Scalar GUI edits retain other literal spellings and notes;
source saves refresh only generated descriptions, leaving executable text intact.

```asm
macro SmeditEnemies_91F8_Population_1()
    ; species, pixel X, pixel Y, init, properties, extra properties, parameter 1, parameter 2
    dw $D13F, $0028, $0038, $0000, $2800, $0000, $0000, $0000
    dw $FFFF ; End of population
    db $00   ; Required kills
endmacro

macro SmeditEnemies_91F8_Graphics_1()
    dw $D13F, $0001 ; species, VRAM destination (palette offset 1 → OBJ palette 9)
    dw $FFFF
endmacro
```

All eight actor words, list ordering, trailing required-kill count, intentional
no-GFX actors and transfer-only GFX entries survive adoption. Zero-transfer headers
do not acquire invented transfers. Equal `GRAPHADR` addresses are not treated as
species aliases: `$A0:8BF3` matches the species ID itself. The native engine has
**32 runtime enemy slots**, regardless of the preview parser's 64-record safety
cap. Graphics validation checks four entries, palette offsets 0–7, raw LoROM source
bounds, nonzero/aligned transfer sizes and the `$7000..97FF` staging footprint;
special size-bit-15 quadrant offsets are retained. Native tables are audited with
the clean ROM fixture. Companion initialization and dynamic AI spawning still need
encounter-specific knowledge; these checks are not a gameplay simulation.

Source-only values are decoded from a revision-local typed lens, including during
progressive startup, without waiting for the full IDE index or invoking Asar.
Invalid drafts remain saveable, preserve the last valid live preview and block GUI
overwrites/builds. Project JSON stores `asmEnemySourceVersion = 1`, not another
population/GFX value list; common/state enemy deltas retire with metadata-aware
source undo. Header/population macro layout changes, native loader changes and
competing original tables/state pointers/selectors fail explicitly instead of
being hidden by generated output. Missing or partial paired placements fail before
a ROM is published. Allocations and every state pointer are checked against actual
Asar output and the same write-owner planner used by normal ROM patches.

Try updating an actor's X or parameter in the map, following **ASM**, editing the
same row back, switching states, then Undo/Redo and Save/reopen. A GFX-less actor
such as an existing elevator should retain its native arrangement. Build/Run with
an unrelated patch enabled. `AsmEnemySourceTest` covers these boundaries, raw
aliases, malformed/missing GFX, fifth transfers, macro layout changes, helper
cleanup, headered claims and the complete native-table audit.
`asmBuildIntegrationTest --tests '*authored enemy populations*'` proves real Asar
composition with PLMs, scrolls, FX, new conditional states and ordinary patches in
isolated projects. Project-created rooms remain guarded pending stable reciprocal
source identities; existing-room reset now spans all authored resource banks.

## Compound tile / object pattern strokes

Functional tile patterns (including floating pattern placement) now work in
existing-room ASM projects. Painting an item, door cap, refill, gate or save
station pattern automatically adopts its object lists when needed. The drag
previews tiles and objects in memory; releasing it validates and publishes all
PLM rows and save-spawn resources as **one** Bank `$8F` source edit. JSON retains
the layout edits, not a parallel stream of PLM values. There is no new toolbar or
special ASM-only placement workflow.

Undo/Redo from either the room editor or ASM reverses both halves together,
including when viewing a different state sharing that layout. The source-history
sidecar captures the layout identity and before/after operations, rather than
depending on whichever room happens to be selected later. Newer layout/state
changes must be undone first; a rejected undo changes neither source nor model.
Saving/reopening and compiling use the ordinary resource-owned layout exporter
and checked authored PLM placements.

Placement keeps the existing This state / All states semantics. Private object
edits detach their PLM list, independently of the tile layout's sharing choice.
Gate shot blocks retain their paired body. A final prospective-geometry check
prevents an All-states gate or door-cap pattern from leaving an incompatible
independent state layout. Save strokes reserve distinct free slots across the
whole drag; repainting retains the station's slot and customized spawn. Slot
exhaustion, invalid source and source changes during a drag never leave a
half-applied pattern. A rejected stamp rolls back that stamp while retaining
earlier valid stamps in the same drag; an abandoned drag discards its preview.
Objects can still be added when their decorative tile bytes already match.

Scroll-trigger patterns remain explicitly guarded: a tile-only pattern does not
carry a named command-list resource. Use **Add scroll trigger** for those. This
slice does not imply that selecting/moving tiles also selects or moves actors or
PLMs. Added-room source identities retain their existing guards; whole-room reset
and themed generation transactions are described below.

`AsmPlmSourceBridgeTest` exercises staging, rollback, scopes, gate pairs, slots,
cross-view undo, interrupted strokes, reopen and the ROM-only backend using
synthetic fixtures. The real-Asar `authored enemy populations` integration also
stamps patterns, undoes/redoes them, and checks the final geometry and PLMs in the
same compiled ROM alongside enemies/GFX, FX, scrolls, new states and ROM patches.

## Compound room generation

In ASM mode, **Generate** and applying a reviewed learned-room candidate now
combine layout changes, initial camera grids and scroll-PLM cleanup in one
source/model transaction. If objects or grids still use GUI deltas, both
adoptions are planned privately first. No source, ownership metadata or tiles
change until the complete plan validates. One Undo/Redo from Rooms or ASM reverses
the whole action, including adoption, legacy command maps and save-spawn overrides.
The same layout sidecar used by pattern strokes owns the geometry history.

Generation follows the existing layout-sharing choice. Choosing **This state**
forks its layout; choosing all sharing states updates those states' initial grids
and removes their old scroll triggers/extensions together. Unrelated layouts and
their camera data are untouched. The generated camera grid is Blue above / Green
on the bottom row, matching the existing generator policy. Target states retain
their shared list/grid identities where possible; a shared subset forks once,
and independent resources are never merged simply because their values match.

States sharing a generated layout may have different object and actor lists.
Generation protects the union of their placements, including state-specific
door caps and important-object approach areas, then writes one common maze.
Each state's non-scroll objects, actors, graphics, FX and scripts remain separate;
generation does not merge those lists. Private geometry overrides that disagree
with the shared layout still require **Make layout unique to this state…**.
Placements changed while the sharing prompt is open require a fresh generation.
Malformed drafts, changed inputs, custom unsupported initial presets,
or competing original PLM source block the entire operation. A later source undo
also refuses to overwrite newer layout/state changes. Existing handwritten notes,
custom references and save resources survive; only unreachable owned scroll
helpers are collected. Source plans check the project source revision so a newer
macro/custom reference cannot be overwritten by an older plan.

Generated rooms persist resource-owned tile edits until layout-source adoption;
adopted layouts instead update their authored `SmeditLayout_*` declarations.
Bank `$8F` PLM/grid values remain authored, not duplicate JSON values. Reopen, raw ASM edits, subsequent
GUI edits, and checked compiled placements use the same existing lenses. ROM-only
generation retains its delta backend. Bulk Generate/Reset skips source-owned
rooms: bulk reset must not remove only geometry while leaving generated camera
source behind. Use the single-room reset or Undo on the complete source transaction
instead. Added-room identities remain separate work; themes now participate in
the generation transaction described below.

`AsmRoomGenerationSourceTest` covers atomic adoption, shared subsets, invalid
drafts, stale plans, save preservation, cross-view undo, reopen, typed export,
ordinary Generate and the ROM-only backend. The real-Asar integration
`compound generated room data` builds the authored result with an ordinary ROM
patch, then undoes adoption and builds the restored legacy inputs as well.
The Flyway shared-maze integration builds generation, undo and redo across its
different native states, checking one layout pointer and unchanged state-specific
object lists, enemy populations/GFX, FX and scripts.

## Compound room resize

**Info → Size → Resize** now works with authored initial scroll grids.
Room dimensions apply to every state: all Layer 1/BTS/embedded Layer 2 layouts
and every physical initial grid resize together. Existing sharing and independent
resource identities survive. New geometry is air and new camera cells are Blue;
overlapping cells retain their values, literal/symbol spelling and handwritten notes.
Private layout differences are rebased onto the resized native resource so Save,
reopen and subsequent edits preserve the same result. Shrink followed by growth
does not resurrect cropped tiles.

The transaction adopts existing GUI object/grid values when needed, then remaps
each scroll command by its old screen coordinates. Writes to cropped screens are
removed. Named command sharing survives; original ROM streams become named room
resources instead of being modified where other rooms may still reference them.
ASM resizing now coordinates incoming DoorDefs and proven scroll-only arrivals
before publishing the edit; the ROM-only backend retains its final export remap.
Managed source arrivals are never remapped again by the byte exporter.

### Coordinated incoming doors and arrivals

Existing source-owned entrances no longer block every resize. Arrival screens
and closing-door caps must fit the new geometry; the editor does not clamp them
or discard objects/actors to make a shrink succeed. When row-stride changes move
scroll indices, unchanged verified native scroll routines are copied into managed
arrival macros and their stable DoorDefs bind symbolic entry labels. The native
routine and every unrelated connection field stay intact. Unowned neighboring
DoorDefs adopt only when a binding actually changes; already-owned participating
records join the same undo boundary even when their text is unchanged.

The recognizer is deliberately bounded: straight-line literal loads and long
scroll writes inside a balanced outer PHP/PLP/RTS envelope, with the known native
dispatch scaffold as an optional prefix. It handles byte/word stores, repeated
writes and row-boundary splitting, preserving return A, flags, stack balance,
native A/scratch context, authored values, comments and CRLF. It does not invent
the high accumulator byte after an eight-bit load. Native source must still
match its original routine, and its decoded writes must match the loaded ROM.
This is not a general decompiler or a proof of arbitrary engine modifications.

One routine shared only by affected entrances updates once. A binding to another
door's shared routine uses copy-on-write when its private identity is free.
An explicitly shared canonical routine with external consumers, retained identity
collisions, unknown native/source behavior, branches and mixed effects require
manual ASM review instead of a speculative rewrite. Opaque routines survive
height-only growth unchanged; width changes and shrinking remain guarded. Only
the unsafe geometry operation is blocked, not the rest of the room editor or ASM.

All banks, neighboring ownership and room geometry share source/canvas/minimap
Undo/Redo. New references cannot be left dangling by Undo. Pending map gestures,
stale source/ROM/build mode, changed entrances and newer dependent edits block
the entire restoration. Opening an untouched room requires no preparatory edit:
its manifest is staged privately, a failed resize creates nothing, and Undo of
its first resize removes the new edit record. Map art/reveal cells are not
automatically repainted or moved; the outline follows the new dimensions.

Reset composes this same door plan with its native room/relocation reset. It
remaps neighboring managed arrivals back to native dimensions while retaining
their newer authored values and comments. Opaque geometry blocks Reset before
room resources are retired. Raw JSON dimension changes do not authorize a silent
build-time replacement of source-owned arrival pointers.

Shrinking refuses to strand previously in-room objects, actors, incoming-door
destinations, incoming ASM scroll writes or save cameras outside the room. Mixed
incoming routines that cannot be rewritten safely, invalid source, stale previews,
unsupported dimensions (the existing initial-grid limit is 50 screens), and added
room projects fail before publishing source, dimensions, metadata or geometry.
An unsuccessful Apply leaves the resize controls open and reports the reason.

Source and GUI undo/redo restore dimensions, layouts, grid/command declarations
and any retired GUI inputs together. Newer room/layout edits, actor source changes,
incoming door changes and active strokes prevent stale source undo from overwriting
the current project. The base ROM remains unchanged. This adds no project schema or
second persisted copy of authored camera values.

`AsmRoomResizeSourceTest` covers sharing, independent layouts/commands, growth,
cropping, adoption, invalid/stale inputs, reciprocal undo, save/actor/entrance guards,
reopen and typed export. `asmBuildIntegrationTest --tests '*source room resize*'`
checks real Asar output, an ordinary ROM patch, byte-identical layout/grid previews,
remapped trigger commands and a subsequent build after undo.
`--tests '*coordinated resize authors*'` grows Landing Site from 9x5 to the
50-screen 10x5 limit with Gauntlet Entrance already source-owned, edits its arrival
in ASM, saves/reopens, resizes back, and verifies symbolic addresses, precise
compiled writes, unchanged native code/other DoorDefs/maps, source/map Undo/Redo,
patch conflicts and coordinated native Reset. Instruction-level tests also check
the preserved accumulator, flags, return stack and split-word writes.

Manual check: in ASM mode, open Map once to initialize its shared history, then
open Landing Site and resize **9x5 → 10x5** using **Info → Size → Resize**.
Gauntlet Entrance's door into Landing Site should
now bind a managed arrival; its scroll `$13` write becomes `$15`. Build, Undo in
`bank_83.asm`, then Redo in Map. Save/reopen and resize back to 9x5: the write
returns to `$13`, without patching `DoorASM_Scroll_13_Blue` in place.

## Compound room reset

**Generate → Reset room** now works for existing rooms in ASM-source projects.
It restores the native room header, dimensions, state graph, layouts/BTS/embedded
Layer 2, objects, initial scrolls, FX, enemies/GFX, doors and save-spawn records.
This room's resources and their connection dependencies are reset together. Native state identities remain as lightweight
metadata; source ownership and independent GUI overrides are retired together.
Global palettes, patches, unrelated map cells/room edits and handwritten original-bank
edits are deliberately not reset. Relocation and size-dependent connection data
are coordinated as described above and in the area-move section.

The reset removes unreachable generated declarations across banks `$8F`, `$83`
and `$A1`. Custom/disabled-module references pin helpers and their transitive
dependencies, even across banks; handwritten notes and unknown custom declarations
remain intact. Malformed macro envelopes fail before any transaction is published.
This is a reset of room-editor-owned data, not a checkout of all ASM affecting a room.

One shared undo boundary spans every participating bank and the complete room
model. Undo/Redo from the canvas or any participating ASM bank restores all of them,
including added states, resource sharing, prior ownership and the previously selected
state. Older room-editor history remains usable after undoing reset. Newer edits in
any participating bank, changed room metadata, external helper references, incoming
doors or unfinished strokes block a stale transition without changing part of it.
Incoming entrances on expanded screens must be moved before resetting dimensions.
Project-created rooms now join the same source-aware reset transaction. Bulk reset
remains a separate workflow.

`AsmRoomResetSourceTest` and `AsmProjectWorkspaceTest` cover cleanup, stale inputs,
metadata-only transactions and reciprocal cross-bank history. The isolated real-Asar
test `whole room source reset` builds the edited room, its native reset and its
restored authored result, checking all resource families, save records, state graphs,
an unrelated room/ROM patch and base-ROM immutability.

## Compound biome themes

**Generate → Theme → Generate room** now stages theme and layout changes together
in existing-room ASM projects. One transaction owns generated Layer 1/BTS geometry,
initial grids and obsolete scroll-trigger cleanup in bank `$8F`, Default FX in
bank `$83`, state tileset overrides and any palette recolor. Invalid FX drafts,
unsupported indexed FX, unavailable palettes, malformed inputs or stale previews
leave every part unchanged. Any layout-scope choice happens before publication.

The theme applies to the states sharing the generated layout; choosing a private
layout limits it to that state. FX keeps all incoming-door variants, unrelated
fields, handwritten notes and independent resource identities. Shared target subsets
fork once rather than modifying sibling states. Source values remain authored in
ASM, not duplicated as JSON FX overrides. Tileset selectors and palette overrides
still use the existing project metadata/export backend; this is not yet reciprocal
graphics-asset authoring.

Palette recolors are **global to the selected tileset**, as before. Other rooms
using that tileset see the same recolor. Undo restores the previous palette bytes
and effect tag, not a guessed vanilla palette, and refuses to overwrite a newer
edit to that palette. Unrelated palettes are untouched. Clearing a theme's palette
effect selection does not implicitly delete an existing custom override.

Canvas Undo/Redo or ASM Undo/Redo from a participating bank restores source,
ownership, geometry, tileset and palette together. Newer raw source or room-model
changes block the whole transition; prior GUI history remains usable after undo.
Raw edits through **Info → Default FX → ASM** continue to update the GUI.
Save/reopen and Build use the same projections. Added-room projects, bulk
generation of source-owned rooms, and Mother Brain's indexed after-Default FX
remain guarded.

`AsmRoomThemeSourceTest` covers adoption, scope, aliasing, palette guards,
reciprocal raw edits, save/reopen and the actual Generate entry point.
`asmBuildIntegrationTest --tests '*themed generation compiles*'` checks actual
Asar output for theme and layout data, the previous result after undo, redo,
ordinary ROM patches and base-ROM immutability.

## Reciprocal room layouts

**Info → Layout → ASM** opens decoded data in the normal editable source
pane, with no **Create editable source** confirmation. Before the first actual
text change this is an editor-only full-bank overlay: opening, navigating, selecting,
saving unchanged text and building do not change project data, source buffers,
undo history, disk files or a matching build. First typing atomically adopts every
state's effective layout and stages the changed bank in memory; **Save** writes it
to project `bank_8F.asm`. An already-adopted layout opens directly. This is
different from the read-only, last-build **Room Data** catalog. Navigation does
not require a build first. The source pane's **Edit room** link returns to a
state using that exact shared/private layout, including after the canvas reloads.

`SmeditLayout_<room>_Data_<identity>()` macros contain a `dw` L1 byte count,
row-major `dw` L1 tile words, row-major `db` BTS bytes, and any embedded L2/tail
data. Comments show zero-based row/column coordinates; rows are at most sixteen
cells long. The first word is the allocation header, not a tile. State wrappers
reference the same macro when their complete layouts are linked. Hidden allocated
blocks, embedded L2, odd tails and unused bytes survive adoption without
normalization. These are typed source assets: do not invoke an uncompressed
layout macro at a ROM `org`. SMEDIT's build encoder validates the literals and
LZ5-compresses them before Asar compiles the generated placement plan.

Painting, filling, selection-property edits and ordinary tile batches update
those same literals; raw source edits refresh the canvas. Existing handwritten
comments and literal spelling survive unrelated GUI edits. **Make layout unique**
clones a whole source asset; **Use another state's layout** relinks it explicitly.
Equal independent assets are not merged. Invalid drafts retain the last valid
preview (or show an unavailable-source warning on fresh load), remain saveable,
and block GUI writes and builds rather than falling back to native geometry.

First-edit adoption retires only legacy tile deltas with one reciprocal undo
boundary, preserving non-layout operations and existing state objects. Undoing
that first edit restores both the old model and the actual canvas, along with
earlier GUI history; source Redo re-enters normal editing without another prompt.
CRLF/trailing notes are preserved. Stale overlays, retained declarations and newer
model/source edits fail before any ownership transition. An incomplete first edit
remains saveable and seeds every state's last-good preview from the pre-edit data;
cold builds must decode the actual draft, never this preview. New source
edits prevent older GUI undo from overwriting them. Generation, themed generation,
functional tile/PLM patterns, resize and whole-room reset retain their joint
source/model history without reintroducing duplicate tile operations. Source
builds use validated resource inputs and checked allocations/pointers; ROM-only
export cannot ignore authored ownership. Project JSON records ownership and
resource identities only. New rooms use the same first-edit workflow with durable
identities and joint compound operations (see below); selection-to-multiple-state
application retains its separate scope checks.

Manual round trip:

1. Generate Flyway, then open **Info → Layout → ASM**. No confirmation is
   needed, and just opening the source does not require a build.
2. Find an `L1 tiles` row. Copy a visibly different nearby tile's word into one
   ordinary wall cell to see an appearance change. Changing only `$8xxx` to
   `$0xxx` changes collision to air but keeps the same graphic. Do not change
   the allocation header or door/trigger cells for this test.
3. Use **Edit room** to inspect the change. Paint a block in the canvas, then
   reopen **Layout → ASM** to see its authored value.
4. Check shared/private states and Undo/Redo. Save and Build to refresh **Room Data**.

`AsmRoomLayoutSourceTest` covers adoption/retirement, raw and GUI edits, sharing,
invalid drafts, reopen, typed export, generation/themes, patterns, resize/reset,
retained allocation bytes and reverse navigation. The real-Asar integration
`authored layout code round trips` builds Flyway after raw edits, undo, a private
fork and restored sharing, checking decoded bytes and state-specific resources.

## Reciprocal room header/state fields

In ASM source mode, **Info → Header → ASM** opens ordinary header/state fields
directly in the editable source pane, without a **Create editable source** step.
**State fields → ASM** opens the selected state's declaration. Like doors, an
unowned room initially uses a staged full-bank editor view: opening, selecting,
finding, saving or navigating away does not adopt source or add `BUILD*`.
The first actual text change adopts the room's supported header/state-scalar
family and retires legacy scalar overrides in the same undoable source edit.
The staged declarations never leak into Save, Build or project-wide replacement
before that change. This is a general room-editing workflow;
generation is not required. The source pane's **Edit room** returns to the exact
state without needing a build.

`SmeditRoomInfo_<room>_Header()` contains seven labeled `db` scalars: room index,
area, map X/Y, up/down scrollers and CRE flags. Each
`SmeditRoomInfo_<room>_State_<identity>()` contains tileset, music data, music
track (`db`) and background scrolling (`dw`). GUI edits and raw source edits
share these literal declarations and preserve unrelated comments. Like decoded
layouts, these are typed input macros: the build validates them and uses the room
encoder's checked placement plan, rather than invoking them at an arbitrary `org`.

Project JSON records source ownership, not duplicate scalar values. Adoption
preserves earlier GUI overrides in the source, retires the JSON overrides and
supports reciprocal undo. Invalid drafts remain saveable, retain a last-valid
preview even when the first keystroke is incomplete, and block GUI writes and builds.
Undo of first typing restores legacy metadata, the earlier source, selected-state
tileset/scroll preview and GUI history together, then reopens an untouched editor
overlay with Redo available. ASM-first typing can attach an absent room without
loading a canvas or disturbing another room's state/history. Stale model/source,
project/mode/ROM or view changes reject adoption before any write; retained
declarations require review rather than being overwritten. Existing bank bytes,
notes, line endings, state identities and independent field values survive.
Builds claim all seven owned header bytes and five bytes per state, including
unchanged values, at their actual native/relocated record addresses. This keeps
comment-only first edits and native-valued ownership buildable and prevents a
ROM patch from silently overriding those source fields. Dimensions, pointers and
selector instructions are not included in scalar claims.
Fresh loads without a valid source
projection show an unavailable-source warning instead of presenting native room
data as the authored preview. The engine's debug/unused area 7 remains outside
the existing writable-room contract. Clone-state, themes, resize and reset preserve the
source ownership boundary.

Header/scalar ownership does **not** include dimensions or door pointers; selector
ownership is a separate layer described below. Use **Resize** for dimensions.
Minimap room drags now commit positions, map tiles and reveal cells together;
cross-area moves also coordinate doors and saves as described below. Changing raw map/area scalars alone
does not relocate minimap tiles or migrate area-specific records. Added-room
projects now use durable source identities and the verified project workspace.

Manual round trip:

1. Open an existing room such as Flyway, select a state in **Info**, and
   open **State fields → ASM**. It should already be editable, without changing
   the project or build status just by opening it.
2. Change its music-track `db` literal, for example `$05` to `$07`. Use
   **Edit room** and confirm that state's Music Track control changed.
3. Change Music Track back using the GUI, then reopen **State fields → ASM**
   and inspect the same literal. The other state's fields should stay unchanged.
4. Open **Header → ASM**, change the CRE-flags byte to `$01`, and return to
   Info to inspect the flags. Check Undo/Redo, save/reopen and Build.

`AsmRoomPropertiesSourceTest` covers pure first-edit overlays, reciprocal ownership
Undo/Redo, GUI/native preview restoration, inherited scalar overrides, CRLF/notes,
incomplete first drafts, stale/no-write guards, adoption, raw/GUI edits,
reopen/export, navigation, clone-state, resize/themes/reset
and structural-edit guards. The real-Asar `room header and state source fields`
integration types through the production automatic-header entry point, then
builds headlessly after GUI/raw edits and ownership Undo/Redo, checking all eleven scalar
fields and retaining state geometry, PLMs, enemies, FX and scripts.
The literal-format test also round-trips the native fields of every writable
vanilla catalog room.

## Reciprocal door connections

In ASM source mode, select an existing door tile and open its **DoorDef** ASM
link. Supported door data opens directly in the normal ASM editor; there is no
**Create editable source** step. Before the first edit this is a staged view of
the real bank plus the room's effective DoorDefs: opening it, moving the caret,
using Find, saving, or building does not adopt data or invalidate a successful
build. The first text change adopts the room's connections and that exact edit
in one undoable transaction. Undo restores the previous GUI overrides and source
ownership together, while keeping the door data visible and ready to edit.
A normal GUI connection edit also adopts automatically after preflight validation.
Source/Assets offers **Edit door data…** from a native DoorDef, without loading a visual room.
Connections are room-wide, not state-specific; intentional one-way links are valid.

The staged view is editor-only: project search/replace, saves, semantic writers
and build inputs continue to use actual source, not provisional declarations.
Stale room/project/ROM/source snapshots reject a first edit without publishing
partial changes; reopen the link to see the current data. Unsupported ownership,
shared native records and retained conflicting declarations still require review.
Incomplete first edits are saveable drafts, not rejected keystrokes; invalid
door data blocks GUI writes and builds until repaired, just like later edits.

Each `SmeditDoors_<room>_Door_<identity>()` macro contains the exact twelve bytes:
destination `dw`, flags/direction `db`, cap tile X/Y `db`, arrival screen X/Y `db`,
distance `dw`, and bank-$8F arrival ASM pointer `dw` (`$0000` means none). Cap
coordinates are **not** an ASM pointer. GUI edits replace literal tokens only,
preserving comments and line endings; raw edits refresh the GUI and **Edit room**
returns to the owning room immediately from the live buffer, before Save/Build.
The normal source editor preserves its typing caret across first-edit adoption.
Native escape-gate directions are supported alongside
ordinary door directions. Native exceptional entrance geometry is retained on
adoption/distance edits; changed geometry or destination dimensions must pass
bounds validation rather than silently inheriting that exception.
The inspector's **Advanced** controls distinguish None / Blue door / Escape gate
closure; travel and elevator edits preserve unrelated flag bits.

Project JSON stores ownership only, retiring old GUI door overrides with reciprocal
undo/redo. Source-only undo also restores ownership. Invalid drafts remain
saveable, show the last valid read-only preview (or an unavailable-source notice
on a cold load), and block door GUI writes/builds. Other supported room resources
stay editable. A stale visual edit cannot overwrite a newer ASM row. Older
minimap undo/redo snapshots cannot restore retired GUI door overrides over source
ownership, even before the map pane has refreshed its external-edit version.

Ordinary field-only builds preserve the native list order/count and every bank-$83 DoorDef address:
BTS indices, incoming-door state selectors, FX variants and saves retain their
identities. Checked generated macro invocations own each complete twelve-byte
record, plus the room's list pointer and pointer list, including unchanged bytes.
Competing patches/native-table edits fail. Known native `DoorASM_*` anchors must
still resolve to the declared arrival address; moved/removed anchors cannot leave
a silently stale pointer. This checks identities and ownership, not arbitrary
arrival-code behavior. Literal pointers to custom code remain the author's
responsibility. Managed arrival routines and symbolic references now extend this
codec as described below; numeric legacy pointers retain their fixed-address guard.

Shared native DoorDefs use the canonical ownership workflow below. Structural
lists use the checked workflow below; editable added-room resources remain guarded.
Resizing a destination with authored incoming doors now
uses the coordinated scroll-only geometry transaction described above. Cross-area
reassignment is supported through the coordinated area-move action below.
Mother Brain exit retargeting that
would require automatic arrival-code cleanup is refused rather than replacing
custom code. Room reset already retires door ownership/source with compound undo.

Manual round trip: in Flyway select a door and open its DoorDef link directly.
Check that merely opening it does not add a build marker or project edit.
Change the distance word to `$1234`, use **Edit room**, and check the **Advanced →
Distance** control. Change that control to `$2345`, reopen the source, then Undo/Redo and
Build. This is a data-sync check, not a recommendation to play with arbitrary
spawn distances. **Arrival ASM**, when present, opens the separate routine.

`AsmDoorSourceTest` covers staged no-op/save/build isolation, atomic first-edit
adoption and history, invalid first drafts, stale snapshots, ASM/GUI/source history, stale
UI writes, invalid/cold drafts, literal preservation, native catalog formats,
shared-owner rejection, relocation guards, complete claims and reset. A Compose
source-action test selects/replaces a field in the real ASM text box and checks
caret preservation, live **Edit room**, and staged Undo/Redo. The shared
navigation suite exercises ASM-first adoption without a loaded canvas. Real Asar
integration builds Flyway with other owned room resources, checks exact bytes and
stable identities, save/reopen and undo/cache parity, and rejects both an
overlapping patch and competing original-bank edits.

## Structural door lists

Structural doors use an optional `SmeditDoors_<room>_List()` declaration in bank `$83`.
It contains ordered `dw SmeditDoors_<room>_Door_<identity>_Entry` references and a
final `dw $0000`. Position is the doorway BTS index; declaration identities are
independent and never renumbered or reused by GUI operations. Inactive declarations
retain their notes and reserve identities. Existing native DoorDefs keep their
addresses; new DoorDefs and the relocated bank-$8F list receive checked build-time
allocations. Live previews use an unresolved zero for a new DoorDef, never a
persisted or guessed physical address. The header displays **Symbolic · placed at
build** and navigates to the authored list.

In Loaded ROM the [tile inspector](../project/room_model.md#place-a-doorway) can append a
private exit to an ordinary native list. It preserves the native pointer prefix and uses
the same checked build allocations. Later ASM adoption includes these additions. The return
picker reads an inactive room's authored preview layout and ignores invalid layout drafts.

In ASM mode, **Info → Door Connections → Add connection** lets you choose a
travel direction and an actual destination opening. Opening/canceling the chooser
is read-only. The first completed addition automatically adopts door fields and
all-state layouts in one cross-bank source/model action; there is no Enable ASM
prompt. Selecting a destination on an unlinked doorway or a shared connection in
the tile inspector creates and links a private connection in the same transaction.
The normal shared-layout scope choice still applies to those tile changes. A
standalone Info addition does not invent doorway tiles or a reciprocal door.
Use **Advanced → Stored connection (BTS)** in the tile inspector to link a source
opening to a previously added connection without entering a raw BTS index.
Both views have unbuilt **ASM** links; Go to Definition on a list entry opens its
current declaration before Save/Build.

**Remove** checks every state, not just the active preview. A doorway still using
the deleted index must be erased or relinked first. Higher indices are remapped
in every shared/private layout, preserving the BTS elevator flag and all other
tile/L2 data. Native/typed state conditions, door-specific FX, save/load records,
and explicit DoorDef symbol references block removal with an explanation until
retargeted. Surviving DoorDefs and managed arrival names keep their identities.
Lists allow zero through sixteen entries and always emit a zero terminator.

Source/canvas/initialized Map Undo/Redo restores both banks, ownership and tile
indices together. Pending gestures, changed room data, newer source and added
external references prevent partial restoration. Reset retires the structural
list and new declarations and restores the native list; explicit external DoorDef
symbol references must be retargeted before retiring their ownership.

ASM-first editing uses the same optional list grammar after ordinary automatic
door-source adoption. No layout adoption is required merely to author a list in
ASM: the build validates doorway indices in every final runtime state, including
legacy GUI tile deltas. An explicit source reorder deliberately changes index
meaning; only the GUI Remove action performs automatic BTS remapping. Invalid
drafts remain saveable with last-valid door previews and blocked door writes/builds.

The allocator is shared with other room resources. Generated output invokes the
authored list and DoorDef macros using checked symbols and exact size/bank claims,
including unchanged bytes and the terminator. Native-table competing edits and
overlapping patches fail before a ROM is returned. Save/reopen rebuilds identities
from source, not disposable preview addresses. `AsmDoorSourceTest` covers native
middle deletion, notes, hidden layouts, elevator bits, stable arrivals, no-write
failures, sixteen-entry limits, ASM-first runtime validation and reciprocal history.
`asmBuildIntegrationTest --tests '*structural doors allocate*'` checks cold real-Asar
placement, preserved native lists/records, managed arrivals, rebuilt Undo/Redo,
terminator patch conflicts and Reset.

Project-created rooms and private shared-door copies use the workflows below.
Arbitrary ASM index dependencies are not inferred. Typed state
conditions, entrance FX and ordinary save spawns support symbolic DoorDefs as
described below; existing literal native pointers remain supported.
Generated entry labels can be used by the authored list and navigated unbuilt,
but external handwritten references to build-generated DoorDef labels are not yet
supported by the initial compilation pass (unresolved references fail the build).

## Canonical shared native DoorDefs

A DoorDef referenced by multiple native room lists is **one shared record**, not
independent connection values. The GUI lists the affected room names/IDs and keeps
its fields read-only until **Edit shared record** is selected. That acknowledgement
does not adopt source or dirty the project. Ordinary unshared doors keep automatic
first-edit adoption. Shared edits deliberately affect every consumer; this feature
does not silently fork a record or alter any list address.

Adoption creates one `SmeditSharedDoors_<pointer>()` declaration and an explicit
fixed native placement in bank `$83`. Room-scoped `SmeditDoors_*_Door_*()` macros
reference that canonical macro. Editing its fields in ASM or the GUI updates both
managed and unadopted room previews. Unknown/cyclic aliases, wrong shared pointers,
independent conflicting room declarations, invalid fields and competing GUI
overrides fail closed. Invalid drafts retain marked last-good previews and remain
saveable. Incoming-link choices do not use invalid shared previews.

Build validates native consumers, exact entry/end symbols, all twelve assembled
bytes, native executable anchors and destination geometry. These checks and
referenced managed arrivals survive resetting every room-local owner.
The complete record is claimed, including unchanged
zero/fill bytes. Multiple room aliases compile through one typed placement/claim;
overlapping patches cannot bypass ownership by writing an unchanged field. A
shared-only declaration remains protected even when no room owns a local door macro.

Shared records are global resources. **Reset room leaves the shared declaration
intact**, rather than resetting another room's connection behind the user's back.
Undo the shared edit, or edit the canonical declaration, to restore those values.
Private copies and coordinated shared-door area/geometry changes use the workflow
below; opaque arrival behavior and arbitrary numeric ASM dependencies remain guarded.
Synthetic GUI/source/history tests and a real-Asar copyright-free shared-ROM fixture
cover both aliases, cold reopening, reset and unchanged-byte patch conflicts.

### Independent shared-door connections

**Make this connection independent** is available in the tile inspector and Room
Info → Doors. It keeps the `Door_N_Entry` identity and BTS/list position, snapshots
the effective shared fields/arrival binding, and allocates a private twelve-byte
record at Build. No destination return connection or tile data is changed. The
literal macro contains `; @smedit-relocatable-door` and a symbolic List owns order.
The canonical record remains available to its other consumers and native pointers.

Explicit symbolic references follow the selected connection. A modeled numeric
incoming-door condition means every entrance using the old pointer: the transaction
preserves that behavior with `(old pointer OR private connection)`, retaining any
outer NOT/nested logic. Numeric entrance FX retains its old record and gains the
same values for the private entrance. Native save records keep their still-valid
entrance; explicit symbolic save references already follow the selected identity.
Ownership/source changes and affected selector/FX adoption share one Undo/Redo.
Reset cannot discard another room's explicit references; undo the copy or retarget
those consumers first. Handwritten numeric ASM comparisons remain author-owned.

Area moves privately split shared records when per-room cross-area flags differ,
inside the existing source/canvas/map transaction. Resizing a destination coordinates
all shared incoming consumers and rewrites a proven scroll arrival only once.
Native routines remain untouched; opaque width/shrink behavior still fails preflight.
Tests cover nested negation, stale/invalid drafts, native checkpoints, unchanged BTS,
history, compiled symbolic references, moved allocations and byte-identical cold builds.

## Context-aware visual editor navigation

The source link bar follows the editable caret or clicked read-only line, separately
from navigation history and Find Usages. Right-click recognized code and choose
**Visual Editor** to open its existing GUI. Shared resources offer an explicit,
scrollable destination chooser instead of selecting a consumer silently. Split views
keep independent contexts even when both display the same file.

Beam labels/data blocks and enemy headers, HP/contact damage, drop and vulnerability
tables use live symbolic bindings, including aliases and repairable invalid drafts.
Structured room layouts, headers/states, selectors, doors, arrivals and project-room
resources use their existing source identities. Unchanged reference sections can
also reuse known semantic address mappings; shifted unsaved text never reuses stale
indexed line addresses. Unknown code has no visual-editor action. These links are
navigation only: they never adopt source, edit values or dirty the build.

## Reciprocal enemy HP, contact damage, drops and vulnerabilities

In ASM source mode, the Enemy tabs edit the actual `%health(...)` / `%damage(...)`
arguments in `bank_A0.asm`, six literal drop weights and 22 raw vulnerability bytes
in `bank_B4.asm`. There is no Enable ASM step. Inspection, source links and unchanged
edits stay non-mutating.
Opening ASM and **Edit … stats/drops/vulnerabilities** links return to the matching
tab/species. In Vulnerabilities, focusing a value highlights matching table rows
across categories instead of repeating long consumer lists. A single note explains
that edits affect every enemy using the table, including species outside the picker.
Physical table identity (not matching values) determines the highlight; ASM rebinding
updates the group immediately, and focus/scroll inspection never adopts source.
ROM-mode edits keep visible aliases' patch values consistent too.

Vulnerability headings use measured 45-degree single-line labels and compact numeric
columns. Header height and end padding reserve the rotated text's full bounds at
every font size. When the chart is wider than its viewport, a horizontal scrollbar
stays at the panel bottom; vertical scrolling is independent of the fixed page note.

Right-aligned sidebar **ASM** links open the start of the native Stats, Drop Rates
or Vulnerabilities section, using live source lines without adopting or dirtying
anything. Per-enemy links still open that species' exact field/table, and live native
`%drops` / `%vulnerabilities` bindings link back before Save/Build too. Invalid table
drafts keep their repair destination; missing table names navigate to the binding.

First edits retire only the affected old patch-config keys. Source Undo/Redo restores
those keys and ownership together, preserving unrelated overrides. Ownership stores
field identities in `asmWorkspace.enemyTuningSourceKeys`, never duplicate values or
compiled addresses. Source edits are active source, not a toggleable byte patch;
disabling the old config patch does not undo them. Conflicting external ASM/config
edits have an explicit **Use ASM value** repair. Incomplete drafts remain saveable
with marked last-good values; only the affected scalar or table is read-only.
Weights are not silently normalized, including unusual sums.

Vulnerabilities preserve all 256 raw byte values, including `$80` freeze-prevention
flags, `$FF` freeze-without-damage and the 22nd unused slot. Editing a shared slot
updates every alias, while retiring only that slot's legacy overrides. **Reset All
to Source Defaults** uses the immutable source baseline, not a previously built
preview ROM, and is one atomic Undo/Redo operation. If manually rebound shared
species have incompatible original defaults, reset fails without publishing any
edits; edit individual shared bytes or separate their tables explicitly in ASM.

Build decodes saved source and validates actual compiler symbols/bytes. Species
header identities must stay fixed; drop/vulnerability tables may relocate within
bank B4 and their header pointers follow the symbol. Typed word/byte claims include
unchanged bytes, and shared pointer bindings (including species outside the picker)
are protected. Missing/moved headers, malformed tables,
wrong banks, dual authority and overlapping patches fail without exporting a ROM.
Cold builds cannot substitute preview caches, and ROM-only export cannot ignore
authored tuning. Standard native feature guards and explicit `org` boundaries after
the fixed-size tables are recognized without interpreting arbitrary Asar expressions.

Advanced AI/GFX pointer config fields remain ROM-only in the GUI. In ASM mode use
the symbolic native header arguments; existing advanced overrides can be removed
with an undoable action. A fixture-backed Asar regression checks every listed native
species, reciprocal edits, real drop/vulnerability relocation, cold rebuild parity, moved
header rejection and unchanged-byte patch conflicts. No project-format bump is needed.

## Reciprocal player-projectile damage

The **Projectile Damage** editor exposes independent normal/charged words for all
five base beams and seven combinations, plus Hyper Beam, missile, super missile,
the super-missile link, bomb, Power Bomb, and the Plasma/Wave/Spazer special-beam
attacks. In active ASM source mode its section and per-field **ASM** links open
`bank_93.asm` without adopting or dirtying anything. Live damage words and native
beam pointer bindings offer **Edit … damage** return links; the returned row is
highlighted and revealed. Focus a charged input before using its row link to open
that charged word.

The nearby beam, missile, bomb and super-missile *explosion* records are excluded:
the native source explicitly marks those damage words as ignored. SMEDIT does not
present inert data as a working gameplay control.

First GUI/text edits adopt literal words automatically. Values live only in source;
`asmWorkspace.beamDamageSourceKeys` stores identities. Existing normal-only config
patches retain their established 3× charged meaning until adopted. Adoption writes
the untouched effective half into source before retiring its implicit patch value,
and one source Undo restores text, ownership and old config together. New charged
overrides are independent in ROM mode and the headless exporter too. The ordinary
patch checkbox also works in ASM mode: edits enable it automatically, and disabling
customized values asks for confirmation. Exact custom values are saved while the
original words are restored in source; re-enabling restores the customization.
Source Undo/Redo includes the checkbox and saved values. Opening links stays read-only.

The beam lens follows each live symbolic pointer, including shared/aliased records;
the other projectile fields follow their exact symbolic table labels.
Shared GUI changes adopt all matching words together; bulk reset rejects incompatible
defaults atomically. Unsupported drafts show marked last-good values, lock only the
affected field and retain a repair link. Conflicting external source/config edits
offer **Use ASM values**. Owned unsupported literals must be repaired before build.

Build checks verify actual compiler symbols, bank-93 bounds, 12-word beam pointer
lists, each field's complete native record envelope and the emitted pointer/damage values. Full two-byte
damage words and their pointer bindings are protected, including unchanged bytes.
Existing pending ROM configs resolve checked compiler locations, so relocating a
record cannot make a legacy override write to the old address. Real-Asar tests cover
native parity, relocated overrides, independent charged damage, cold rebuilds and
patch conflicts, including copier-header preservation and headerless ownership PCs.
The same header-offset coverage protects enemy HP/drop/vulnerability claims.
ROM-only/headless builds cannot silently drop authored tuning.

## Reciprocal boss HP and contact damage

**Boss Stats** (in the Boss tab or patch editor) reads native `%health` / `%damage`
arguments in `bank_A0.asm`. Section and per-field **ASM** links are inspection-only;
the first actual GUI/text edit adopts just the affected control. Return links on
health/damage arguments select and reveal the matching GUI row, including Kraid's
secondary headers. Native source values use source Undo, not the patch toggle.

Grouped controls update all configured sub-species together, but never silently
skip a missing or unsupported argument. If ASM gives those parts different literal
values, only that grouped GUI input becomes **managed in ASM**; the individual words
remain intact and build normally. Invalid drafts preserve the last-good display and
repair links. A competing legacy config offers **Use ASM values** without flattening
independent parts. One source Undo restores source, ownership and retired configs;
a paste affecting ordinary enemies and bosses is also one atomic transaction.

Builds validate every participating header's native compiler identity and every
emitted word, then protect full words, including unchanged secondary bytes. This
also applies to saved external edits and pending legacy configs. Boss headers are
not relocation-capable: moved/missing records fail safely instead of accepting a
fixed-address patch. Real-Asar coverage includes native parity, grouped and independent
parts, cold builds, headered ROMs, patch conflicts and invalid/moved records. ROM-only
and headless builds cannot silently omit authored boss stats. Specialized boss AI,
timing and behavior tables are separate from this HP/contact-damage integration.

## Common numerical patches

Environmental damage now uses reciprocal native word pairs with automatic first-edit
ownership, exact fractional preservation, cross-bank source/model Undo, per-field
navigation and checked compiler destinations/bindings. See the
[environmental damage workflow](../rom/environmental_damage.md#asm--visual-editing).
Ceres/Zebes timers, bombs, fanfares and controller defaults also support first-edit
native source ownership, reciprocal controls/links and reversible Enable/Disable.
Controllers target both new-game initialization and Options reset, leaving the
button decoder untouched. See [patch workflows and manual checks](patch_support.md#timers-bombs-fanfares-and-controllers).
Samus physics now uses the same reciprocal workflow for all seventeen controls,
including native word/dword preservation and checked movement-table bindings across
banks $90/$94. The previous GUI-generated physics overlay is retired; see
[physics source editing](patch_support.md#samus-physics).
Short Charge likewise shares its packed counter and five-word timer table with the
stage selector, preserving custom timing and validating all three native consumers.
See [Short Charge source editing](patch_support.md#short-charge).

## Project-created room ASM builds and navigation

Project-created rooms now use the atomic generated-ASM graph backend. The existing
checked planner allocates the complete graph; Asar assembles those exact allocations
and all byte claims are verified before export. Their graphs are no longer silently
deferred to post-compile room patching. Loaded-ROM builds retain the existing backend.

Each room has a durable symbol `SmeditProjectRoom_<UTF8-project-ID-hex>_Entry`, plus
an annotated header label. The name depends on the saved project ID, **not** the
preview address, current room name, order or final allocation. Newly created IDs
are UUID-backed and never recycled after deletion; existing saved IDs remain valid.
Allocation maps are disposable build results, not saved project values.

After Build, **ASM → Source → Room Data** includes new rooms' annotated headers,
state fields and PLMs. Generated-resource links open that read-only listing; **Edit room** resolves
its durable ID to the current visual workspace, even when the built address has
moved. Deleted IDs fail closed instead of opening whatever now occupies an old
address. Inspection does not adopt source or mark Build dirty. Before the first
successful build, navigation asks for a build rather than presenting invented data.
The GUI continues editing new-room layouts, objects, scalar fields and effects;
Build refreshes the listing. A relocation/cold-build real-Asar regression checks
GUI tile/PLM/FX/state values, self-links, stable symbols and read-only navigation.

New-room Room Data and Build writes remain read-only generated artifacts. Editable
resource links open the authored declarations before Build; the following sections
describe their single-authority source/GUI workflow. No project format version or
automatic project migration is required.

Creating a room no longer blocks just because a native room already owns door,
selector or enemy source. All native source families can coexist with the new-room
graph, including checked executable selector routines. Ordinary native adoption
also remains available after adding rooms, using the verified workspace parser.
Structured room authoring uses one verified seed/identity context for both native
and new rooms. Native records retain their original ownership/ABI guards.

**Clone current state** copies outgoing doors by default. These are independent
DoorDefs with the same destinations and arrival geometry; no destination return
door is changed or created. The cross-area flag follows the effective source and
destination areas at placement. Cloning snapshots live source-backed graphics,
actors (including their kill quota), layout and default FX, not stale native values. Incoming-door FX selectors
are not copied: duplicating outgoing doors does not create new incoming doors.
Invalid source previews cannot be persisted as clone seeds. Scroll-trigger streams
are copied by value into independent creation-seed resources, not saved ROM pointers.
Symbolic arrivals retain their source label and checked bank/ABI/envelope validation;
sharing their code does not share or retarget the cloned DoorDef. Numeric native
arrivals retain the assembler-label anchor check, rather than trusting moved code.
Inherited opaque setup/main scripts, separate backgrounds and X-ray data likewise
retain native pointer-anchor checks; scalar adoption does not silently rewrite or
infer the behavior of those routines.
Save stations are deliberately not cloned: copying outgoing doors does not create
an incoming entrance or a private load-station slot. Creation explains that an
incoming connection and a new station must be placed before the clone has a checkpoint.

A real-Asar regression adopts every native source family, clones the visible
state, adopts a second native room after creation, edits the clone independently,
and verifies cold rebuild/relocation, original/destination doors, paired actor GFX,
default FX and executable predicate preservation. Focused tests cover default
copying, no-write failures and area-flag correction without seed/destination writes.

### Editable new-room header and state metadata

**Header/State ASM** opens the same first-edit source overlay as native rooms, even
before the first build. Looking, searching, saving an unchanged overlay or returning
to the editor does not adopt source. First typing adopts effective seed/GUI fields
with the existing source/model history; ordinary GUI scalar changes adopt source
automatically. No separate Enable ASM confirmation is needed.

Declarations use `SmeditRoomInfo_Project_<UTF8-project-ID-hex>_Header` and stable
state-ID suffixes. Preview addresses never enter these names. The exact existing
literal/width/range codec is reused, including native room-index, area, map X/Y,
scrollers/CRE, tileset, music and background-scrolling fields. Comments/CRLF survive
GUI edits. Invalid saveable drafts retain marked last-good previews, block scalar
writes and fail cold builds; caches/projections never substitute for source.

New rooms may coexist with native header/state-field source. Build remaps their
decoded fields and complete byte claims to checked physical headers/state records;
it does not persist placements or duplicate owned scalar values. Semantic source
links resolve the project ID back to the current preview. Adding/deleting states
joins scalar declarations and project-state metadata in one source/GUI history
transaction, including the typed selector layer described below. Cleanup preserves
externally referenced declarations and handwritten notes; identities are never reused.
Ownership and state-history callbacks also resolve the durable ID after preview
reallocation; a sibling reusing the old address cannot acquire that history or its
reopened source overlay. The known workspace parser and original-ROM context are
checked before visual writes/source navigation, retaining the native stale-ROM guard.

### Editable new-room layout data

**Layout ASM** opens editable decoded data for a project-created room before the
first Build, without a confirmation. Inspection and unchanged saves do not change
ownership, source buffers or build status. The first actual text edit captures
every state's effective layout, including earlier GUI tile edits, and retires only
the tile deltas in one reversible source/model action. Ordinary GUI painting remains
on the GUI backend until this first edit; afterwards painting and
ASM edits share the same decoded `dw` tile words / `db` BTS bytes. Embedded Layer 2
and retained allocation/tail bytes follow the existing bounded layout codec.

Declarations use `SmeditLayout_Project_<UTF8-project-ID-hex>_Data_<level-ID-hex>`
and stable state wrappers. Preview addresses never enter these names. Header/state
scalar ownership is independent. State add/delete joins whichever of these families
is owned in one source/model transaction, with typed source selectors. Shared
layouts, explicit private copies, wrapper/data notes and source/GUI Undo/Redo are
preserved. Removed states retain inactive declarations rather than discarding user
notes or recycling identities. **Edit room** resolves the durable room and layout
identity even after preview relocation; old addresses cannot redirect ownership or
history to a sibling room.

Invalid saveable drafts retain a marked last-good preview and block visual writes.
Cold builds decode saved source, never that preview. Native and new layouts may
coexist; checked build allocations remap every new-room layout to the final physical
header/state records. Placements and decoded source values are not persisted as a
second JSON representation, and the base ROM is untouched.

### Complete reciprocal new-room resources

New rooms use the existing strict codecs for PLMs and scroll commands, initial
screen grids, FX, paired enemy populations/GFX, selectors, and DoorDefs. Resource
names contain the UTF-8 durable project ID, never the current preview address.
Simple resource links are non-mutating full-bank first-edit overlays; typing adopts
effective seed/GUI data and the edited draft in one source/model history action.
Invalid drafts remain saveable with marked last-good previews and block incompatible
GUI writes/builds. Selector conversion and opaque executable logic retain the
same explicit typed-versus-managed-in-ASM policy as native rooms.

Adding/deleting states clones or retires all owned wrappers atomically, including
the door-list roots sharing the FX bank. Generation, themes, Resize, structural
door add/remove and whole-room Reset use the joint resource transactions. Existing
geometry, save-slot, reference and opaque-arrival guards still reject unsafe
operations before publication. Reset returns a new room to its creation seed,
not an unrelated native address.

Project DoorDef entry symbols and project-room destination labels survive reordering
and allocation changes. Incoming-door conditions, FX and save records link those
durable identities, and the complete graph is allocated before references are
encoded. The headless decoder reads creation seeds and saved declarations rather
than depending on preview headers being present in the base ROM. Typed claims are
remapped to this build's physical IDs and verified against assembled bytes. No
authored values or compiled placements are duplicated in project JSON.

`AsmProjectRoomLayoutTest` covers pure first-edit inspection, resource ownership,
invalid drafts, state lifecycle, structural doors, compound operations/history,
scroll/arrival cloning, and cold relocated cyclic door/selector/FX/save graphs.
Fixture-backed Asar integration additionally checks real emitted pointers, resource
coverage, native/new coexistence and byte-identical cold rebuilds.

## Symbolic incoming-door conditions

The **Entered through a specific door** condition lists live incoming connections,
including new DoorDefs that have not been built. Entries identify their source
room, current connection number and stable declaration ID. Selecting one uses
the existing automatic selector-source workflow; there is no extra adoption prompt
and opening/canceling a picker remains read-only. Existing literal native pointers
remain valid and are not silently rewritten just by viewing a condition.

In a typed selector macro, the incoming-door argument may name the exact active
entry label:

```asm
    db $01, $00, $00 ; INCOMING_DOOR: kind, NOT, child count
    dw SmeditDoors_91F8_Door_5_Entry ; stable declaration, not BTS index 5
```

The same token works in bounded AND/OR/NOT trees and round-trips through GUI
edits without replacing handwritten notes. No arbitrary expression evaluation,
unknown labels, pointer arithmetic or bank truncation is accepted. The label must
refer to an active source-owned connection whose destination is the condition's
room. Retained macros for deleted doors are not link targets.

Live previews and the state simulator use semantic identities, never pointer zero
as a stand-in. The planner allocates every new DoorDef before resolving any room's
selectors. Its private build projection uses the actual bank-$83 pointers, then
the existing checked generated-ASM/parity pipeline owns the final bytes. Neither
resolved addresses nor source-owned condition projections become project JSON
values. Reordering/removing an earlier connection cannot retarget a surviving
condition, and occupying an old allocation in ASM causes both consumers to relink.

Missing, retired and wrong-destination references retain the last good selector
preview with a warning; selector writes and builds are blocked, while unrelated
room resources remain editable. Repair the reference in source (or undo the door
change). GUI connection removal refuses explicit symbolic users; resetting an
owner is blocked by other rooms' users, but resetting a room's own doors and own
conditions together is allowed. Direct ASM drafts may be temporarily invalid and
remain saveable. Arbitrary executable predicate references and stable
project-created-room identities remain separate work.

The current project-format contract includes these authored tokens. Codec, semantic
linking, cross-room ordering, simulator, stale-draft, state lifecycle and reciprocal
history regressions live beside the existing selector/door tests. The structural
real-Asar scenario additionally reserves a former DoorDef address in source and
checks the nested runtime condition follows its new address after cold reopen.
Related export regressions exposed by this work are covered too: negated native
door/event/boss-bit leaves retain their compiled expression pointer and six-byte
ABI, rather than overwriting that pointer with a native argument or state word.

## Symbolic entrance FX and save spawns

**Info → FX Data → Add entrance FX** lists live incoming connections, including
unbuilt structural doors. The first completed edit automatically adopts FX source;
opening/cancelling the picker does not change source or ownership. A new entrance
header starts with the current Default values. Edit and Remove affect only the
selected state, privately copying a shared table when needed; raw ASM edits still
affect all wrappers sharing that table. The canvas continues to preview Default FX,
not a simulated entrance effect.

For a save station with editable object source, **Change entrance** in its spawn
details uses the same live choices. Spawn/camera edits and Reset Auto preserve the
selected identity. A new station can derive its spawn from an unbuilt incoming
door, without requiring an intermediate build. It never substitutes an unrelated
outgoing connection. Fixed slots, gunship/special-load protections, source ownership
and explicit release records still apply.

Both typed macros accept the exact entry label in their incoming-door word:

```asm
    dw SmeditDoors_91F8_Door_5_Entry ; FX selector, or save record's second word
```

This is a semantic `(sourceRoomId, declarationId)` binding, even if a previous build
has symbols for that label. Arbitrary label arithmetic is not interpreted. The
connection must be active and enter the owning room. Numeric and symbolic aliases
cannot create duplicate/shadowed FX selectors. Zero is only an internal unresolved
placeholder, never Default FX or an encodable save entrance.

The shared planner allocates the whole DoorDef graph before resolving selectors,
FX or saves. Only private build copies contain allocated pointers. Generated
placements invoke the original authored macros and verify complete record claims
against actual Asar output. Reallocation and list reordering cannot silently change
the selected door; no placed address or second source-owned value is saved in JSON.
Cross-area save migration and reset history preserve the binding too. Cached object
previews revalidate live door targets across bank changes.

Retired, missing and wrong-destination bindings produce section warnings and block
unsafe edits/builds; drafts still save unchanged. Repair the authored token or undo
the door change. GUI connection deletion refuses explicit users. Removing an FX
record can repair its dangling link without requiring the old target to resolve.
These changes do not relax Mother Brain's indexed-FX boundary, special load records,
shared native DoorDef ownership or arbitrary executable references to second-pass
generated labels. Project-created rooms use the durable identities described above.
These bindings add no project-format version.

Codec/shared-link tests and door/area-move regressions cover reciprocal edits,
copy-on-write, comments/CRLF, releases, stale choices, warm caches and cold builds.
The real-Asar structural-door scenario reserves a former DoorDef address and checks
that nested selectors, FX and a save spawn all follow the new allocation through
cold reopen, removal, rebuilt Undo/Redo and Reset.

## Managed arrival ASM and symbolic connections

The door inspector offers **Create managed arrival ASM…** without a preliminary
door-data opt-in. This explicitly creates a marked routine in `bank_8F.asm`
and binds that connection's arrival word in `bank_83.asm`, in **one cross-bank
Undo/Redo transaction**, including automatic DoorDef adoption when needed. Unknown
native code or other preflight failures leave both banks and ownership untouched.
Opening an existing arrival link never creates code or
requires a build. The source pane's **Edit room** returns to the owning room.

When there is a known native arrival, the scaffold restores the native
dispatcher's A / `$12` scratch-pointer context and tail-jumps to its `DoorASM_*`
label, preserving its behavior and caller stack rather than discarding it or
copying shared code. A native symbol may move within bank `$8F`; both that jump
and symbolic DoorDef references follow the actual compiled label. An unknown
numeric target cannot be replaced automatically: review/preserve it in ASM first.
A connection with no previous arrival gets a minimal `RTS` body.

For example, an originally empty second Flyway arrival becomes:

```asm
; bank_8F.asm
macro SmeditArrival_9879_Door_1()
    ; SMEDIT managed arrival v1
    rts
endmacro

; Last word of SmeditDoors_9879_Door_1() in bank_83.asm:
    dw SmeditArrival_9879_Door_1_Entry ; Arrival ASM
```

Do not add `org`, placement/end labels or includes inside that body. The checked
gateway accepts instructions, local labels, data, bounded fill and assertions;
placement and entry/end symbols are generated out-of-tree. Each routine is
limited to 1,024 assembled bytes. Arrivals and managed state predicates share
one deterministic packed bank-$8F pool. Reference/current-source bytes and
explicit manual envelopes constrain placement; complete code ranges, including
unchanged `$FF` padding, are owned and excluded from room allocations. Growth
relinks subsequent routines and DoorDefs automatically. The generated-input pass
must retain the first pass's symbols, exact bytes and complete ROM parity.

Arrival entry uses the verified native dispatcher: native mode, 16-bit A/X/Y,
DB=`$8F`, an `RTS` return, and a balanced routine-owned stack. The compiler checks
that dispatcher ABI and actual symbol banks/bounds. These are **trusted code
contracts, not a proof of arbitrary behavior**, stack balance, termination or
side effects. Ordinary external helpers and advanced numeric fixed-address
dependencies remain the author's responsibility. Changing engine dispatch to an
incompatible ABI blocks symbolic arrivals rather than running them with guessed
assumptions.

The GUI shows **Managed in ASM · address resolved on build** and the target label,
not a fabricated allocation address. Only the numeric arrival-address control is
replaced by that source link; destination, screens, flags/cap and distance remain
reciprocal. GUI edits and destination-picker suggestions preserve the binding.
Use a known native `DoorASM_*` name or a managed `_Entry` symbol for the final
`dw`; expressions and unverified arbitrary labels are not silently interpreted.
Restoring a literal (including `$0000`) automatically restores the numeric control.
It does not delete the authored routine: declared managed bodies still assemble
and own space until explicitly removed/reset, even if currently unreferenced.
Go to Definition on generated entry/end symbols opens their current authored
macro body, including unsaved text before the first build.

An unfinished executable body remains saveable and does not lock connection-data
editing. Missing/ambiguous binding declarations are different: they make that
data projection stale/unavailable and block its writes/builds until repaired.
Incoming scroll diagnostics follow effective connection targets but do not show
base-ROM scroll writes as the execution of authored arrivals; they identify
source-managed effects as unsimulated while leaving the initial grid editable.
Room-only JSON cannot carry these code dependencies and is explicitly refused;
save the portable ASM project or build/export a ROM instead. This source-ownership
boundary is explicit; no labels, code or guessed addresses are copied
into persisted room deltas.

Room reset retires unreferenced arrival macros with the door declarations and
restores both through Undo. External symbolic references retain the code and its
transitive dependencies. Shared DoorDefs, structural door-list edits, added-room
identities remain guarded. Recognized scroll-only arrivals now join coordinated
resize/Reset; managed code placement does not make arbitrary routines safe to
rewrite for new geometry.

Manual smoke test: choose **Create managed arrival ASM…** directly
on its Bomb Torizo connection (the native empty arrival). Insert `nop` before
`rts`, Build, and use **Edit room**. Change **Advanced → Distance** and check its
DoorDef source still contains the same `_Entry` word. Test Undo from either bank
and the canvas. On the Parlor connection, the scaffold should preserve the
original native routine through a context-preserving tail jump instead.

Coverage includes codec/bank/ABI/envelope checks, headered builds, direct native
relink ownership handoff, instruction-level dispatcher/scaffold context parity,
unbuilt symbol navigation, reciprocal field/history/reset/draft flows, and a real
Asar scenario with two arrivals plus a predicate, growth/relocation, moved native
labels, headless reopen, unchanged-padding patch conflicts and ABI/oversize failures.

## Coordinated ASM area moves

In ASM source mode, **Info → Area** and the minimap's **Move to area** action
can move an existing room even when its header, outgoing/incoming DoorDefs or
save objects are already source-owned. No preliminary adoption or setup clicks
are needed. The action stages everything before publishing one shared source,
room-editor and minimap Undo/Redo transaction:

- The header's area and collision-free destination map position; other header
  scalars and every state's properties remain unchanged.
- The room-owned visible map cells and station-reveal mask. Nested/shared source
  rectangles keep their cells; the source-area view remains selected after Apply.
- Only the cross-area `$40` flag of affected incoming/outgoing connections.
  Other flags, geometry, identity, order and literal/symbolic arrival bindings survive.
- Ordinary AreaSave records and every state's save PLM parameter, retaining the
  high parameter byte and all seven spawn words, including door BTS and signed
  positions. Allocation uses genuinely available preallocated slots, not another
  room's live, reserved or source-claimed slot.

Supported unowned headers and changed DoorDefs adopt automatically. Objects/save
source adopts only when save migration is needed; independent state lists and
sharing are retained. Authored literals, handwritten notes, custom arrival code
and unrelated resources are preserved. The move does not interpret or rewrite
arbitrary arrival routines, state logic or area-specific engine graphics behavior.
Room index is preserved rather than guessed or renumbered.

Authored save resources permit explicit all-zero historical releases in earlier areas.
Live save records must still match the owning room's current area, and historical
releases must pass native slot ownership checks. The old and new fourteen-byte
records retain complete build claims. JSON stores existing ownership/identity
metadata only, not duplicate decoded values. Cold/headless readers and versioned
projection caches obtain the current area from authored source, not a missing or
stale GUI projection. Repeated moves preserve earlier releases without confusing
equal slot numbers in different areas.

Undo from either participating bank, the current room canvas, or the minimap
restores the entire action. A newer source, map, room/slot-consumer edit or pending
canvas/map stroke blocks restoration before any part changes. Source Undo also
updates the minimap's history/view without navigating away from ASM. Moving another
room leaves the active canvas state, geometry and session history untouched.
Opening source, inspecting, or selecting an already-current area remains a no-op.

Known boundaries: added-room projects, shared DoorDefs, engine-owned start/elevator
load records, save-table expansion, and destinations without a free map rectangle
remain guarded with an explanation. Recognized incoming scroll-only routines now
join the compound resize/Reset transaction; opaque geometry still needs ASM review.
**Reset** now returns a relocated room to its native header and map location in
the same transaction as its room resources. Current/native owned map cells and
reveal bits, incoming cross-area flags and room-owned save declarations return
together; historical save releases retire too. Unrelated later edits and
neighboring custom arrival code survive. This works after save/reopen, without
session move history. If a neighbor remains in another area, the reset room
retains only the required authored outgoing cross-area-bit corrections.
Repeated Reset of that result is a no-op. Native exceptional flags are retained
when the relevant room areas have not changed.

The original location must still be safe: a moved-in room, new map art/reveal
data, reused save slot or retained conflicting DoorDef reference blocks the
whole reset before publication. Native nested rooms/ambiguous cells remain
untouched. Pending map gestures block Reset and its Undo/Redo; source, canvas
and an open minimap share the reset's single history identity. Newer conflicting
source/model/map edits block the whole restoration. Reset restores native data,
not a snapshot of the room just before its last move, and does not guess arbitrary
arrival-code geometry transformations.
Raw ASM header edits intentionally do not trigger hidden map/save migrations;
authors making those changes directly must maintain their dependent data.

Manual check: select **Frog Savestation**, make a small ordinary ASM/GUI edit if
desired, then choose **Brinstar** from Info's Area selector or the minimap
area action. It should disappear from Norfair's map and appear at a free Brinstar
position, with its save index updated. Check the header/DoorDef/save source, Build,
then Undo from `bank_83.asm`; the room, both maps, reveal cells, flags and save
records should return together. Redo from the minimap should reproduce the build.

`AsmRoomAreaMoveTest` covers first-use/owned data, private states, notes, repeated
moves, cold source/cache/export, full rollback, source/map/GUI history, slot/map
exhaustion, stale headers, shared definitions and coordinated relocation reset. Real-Asar coverage
moves Frog Savestation with authored incoming doors and a managed arrival, checks
exact maps/flags/spawn words and stable identities, headless reopen/Undo/cache
parity, and rejects a patch that attempts to reclaim the released save bytes.
A separate reset scenario moves and saves Frog Savestation, reopens without
session history, resets it while retaining a newer neighboring DoorDef edit and
managed arrival, and verifies exact headless compiled Undo/Redo parity.

Manual reset check: move Frog Savestation to Brinstar, then use **Generate →
Reset room**. It should return to Norfair with its original save station and
native room data. Undo in ASM restores the moved room; Redo in Map returns it
home again. No earlier move Undo is required.

### Same-area map dragging

In ASM mode, the existing Select-tool drag, middle-button drag and arrow-key
Apply/Cancel controls work for both unowned and already-authored room headers.
Only an applied move adopts the header/state-scalar family if needed. Previewing,
cancelling, clicking without moving, and clamped no-motion drops do not write
source, create history or dirty the project. Existing authored scalar values,
private state data, notes and line endings survive.

Apply stages the header's Map X/Y literals, visible map cells and station-reveal
cells in the same source/model transaction used by area moves. Partial overlap
with the room's old footprint works; nested/ambiguous source cells stay with their
existing owners. Destination rooms, art and reveal cells cannot be overwritten,
and room positions stay within logical rows 0–30 rather than the padding row.
A room without pause-map art receives the existing automatic outline only on
Apply. Dimensions, area, room index, doors, PLMs, saves and executable code do not
change; a position-only action does not anchor the door bank's unrelated history.

Hit testing refreshes authored positions first. Apply also verifies the preview's
project/ROM/build mode, effective room rectangles and original map/reveal data.
Changed positions/dimensions, invalid header drafts or map contents refuse the stale
drop before any persistent write. Pointer rejection restores the current map;
an arrow-key preview remains available to Cancel. Pending canvas/map strokes
cannot be silently committed by a room move.

Source, current-room canvas and map Undo/Redo share one identity and compose with
cross-area moves. Newer conflicting edits block every part together; moving a
different room preserves the current canvas and its earlier history. Reset after
relocation now restores native room/map/save/connection data atomically as
described above. Raw ASM position edits still do not trigger an implicit tile migration.

Manual check: drag **Frog Savestation** to an empty position in Norfair (or select
it and use arrow keys then Apply), inspect its header Map X/Y, then Build. Undo
from `bank_8F.asm` and Redo from Map should move both the outline and its art/reveal
cells together. Check that its save index, spawn and arrival ASM stay unchanged.
Synthetic tests cover previews, stale/no-write failures, nested/occupied/bounded
drops, authored notes/private states and mixed move history; a real-Asar test
checks exact maps, every room's non-position fields/doors, save words, preserved
arrival code and headless build/Undo/Redo ROM parity.

## Room/source workflow safety contracts

Room source links share the production `RoomAsmNavigation` router. Layout,
selectors, initial scrolls, FX, enemies/GFX and object-source
adoption follow the same rule: inspection is read-only; **Create editable
source** is an explicit ownership/edit boundary. A verified native PLM placement
opens its existing code directly without creating wrapper declarations. Save-spawn
links preview before authoring a missing declaration or retiring legacy spawn
metadata. Scroll-command links already refer to existing owned source.
Door data and ordinary header/state scalar fields instead open in the normal
editor with adoption on the first text change; area/map moves also adopt their
supported dependencies within the one action. State-selector/code conversion
remains a separate workflow, not part of scalar ownership.

ASM-first authoring is available directly in **Source** and **Assets** through
**Preview / make editable…**, in either Original (read-only) or Project views when
project ASM authoring is enabled. Native room/state headers offer the supported
room-wide resource families; native resource addresses offer their matching family.
Whole-file layout `incbin` declarations resolve through the asset manifest, so
searching `LevelData_Flyway` in Source or `LevelData_Flyway.bin` in Assets leads to
the same preview/adoption workflow. Shared addresses list their room/state consumers
explicitly. Opening a preview never adopts data or dirties the build; Create editable
source performs explicit conversions for the remaining families. Header/state
scalars and doors use first-edit adoption; already-owned resources open directly.

No visual room needs to have been loaded. Preview/adoption of another room leaves
the active canvas, selected state and GUI history untouched; the source document
holds that adoption's undo step. The preview names its target room, and failed
adoption rolls back provisional identity metadata. Source actions are hidden while
displayed text differs from its indexed snapshot, and are never inferred from an
unrelated nearby label or asset filename. Raw graphics/unknown payloads are not
advertised as supported room resources. Station-specific save-spawn actions still
require a selected station rather than guessing ownership from a global save table.

Inspection must leave project JSON, ownership, source revisions, undo stacks,
dirty/build state and project files unchanged. Previews use private room snapshots
and the adoption planners, not a second preview format. Explicit adoption stages
one GUI/source undo boundary in the appropriate bank; reopening owned source is
idempotent. Preview callbacks reject changes to the room, selected state, source
revision, project/workspace, build mode or loaded ROM. Invalid actor/object/state
or door selections are rejected before migration.

Returning to the same room/parser/ROM preserves the active state and GUI history,
including from an unadopted preview. A different room, ROM or parser still reloads.
Read-only ASM shortcuts cannot undo hidden source, but semantic room-editor undo
remains usable after returning from a preview. Source-only ownership undo/redo
notifies the live editor; plain source edits need no redundant JSON dirty flag.
Project save prunes empty rooms only in its serialized snapshot, preserving live
room identities held by undo/redo.

`RoomAsmNavigationTest` exercises these contracts across all source families using
the same router and bridge wiring as Main, including mixed-resource undo, stale
callbacks, navigation history, actual file immutability and save/undo/save/redo.
Resource-specific suites retain the detailed raw/GUI edit, invalid-draft,
sharing/detachment, transaction and reopen tests. The real-Asar selector integration
also uses production navigation/adoption before combining all resource families,
changing conditions/order and verifying headless builds without GUI projections.
These contracts cover supported resources; the structural/added-room guards and
remaining integrations below still apply.

## Reciprocal conditions and selector order

**Info → Selectors → ASM** previews an existing room's branch conditions
and order without setting `BUILD*`. **Create editable source** adopts them into
`bank_8F.asm`. Existing owned selectors open directly. An ordinary GUI condition
edit/reorder also adopts source when necessary because that is an explicit edit.
The source pane's **Edit room** returns to the condition's exact state.

`SmeditSelectors_<room>_Order()` lists references to stable condition macros in
engine selection order. Reorder those references, or use the GUI arrows. Every
state must appear exactly once and the original mandatory default must remain
last. Resource identities are not reordered or merged: PLMs, actors, geometry,
FX and ordinary state fields remain attached to their own state IDs. Encoder
and symbolic pointer discovery use the same private source-order projection,
including on headless builds with no GUI preview caches.

Each `SmeditSelectors_<room>_Condition_<identity>()` is a prefix tree:

```asm
    db $04, $00, $00 ; EVENT_SET: stable kind ID, NOT (0/1), child count
    dw $0007         ; argument (event 7)
```

The declaration header lists the fixed kind-ID dictionary. No-argument and
compound nodes use argument zero. Compound nodes are followed by their children
in order; ALL/ANY, negation, the native predicates and existing extended typed
predicates use the same validated build encoders as the GUI. Arbitrary expressions,
unknown IDs, malformed trees, invalid argument widths and default replacement are
rejected. These are typed input macros, not tables to invoke at an arbitrary `org`.

Project JSON records `asmStateSelectorsSourceVersion = 1`; current predicate values
and branch order are authored only in source. JSON retains native conditions as
baseline provenance, not competing overrides. Invalid drafts remain saveable,
retain last-good previews and block selector writes/builds. Adoption, raw/GUI
edits, reordering, source undo and GUI undo preserve their shared history.
Resize, themes and whole-room reset retain this ownership; reset retires the
owned declarations and undo restores them. Add/duplicate/delete state commands now
stage selector membership, all owned resource wrappers and identity metadata as
one cross-bank transaction. Existing pre-adoption added states can also be adopted
with stable IDs.

### Source-owned state lifecycle and projection status

In **Info → Room States**, Add and Duplicate inherit the selected state's
effective content and existing sharing, then insert a conditional branch directly
after that state in the actual source selection order (or before ELSE when cloning
the default). Nested AND/OR/NOT conditions use the existing typed condition model.
No room resource is silently merged by equal contents. Existing-room source-owned
families participate together: selectors, header/state scalars, decoded layouts,
PLMs/save resources, initial scrolls, FX, and paired enemy populations/GFX. A state
change adopts selectors if another family was already owned, but does not adopt
unrelated native families. New state identities are never reused after deletion.

Planning validates each participating family before publishing anything. Invalid
drafts, active strokes/selections, stale project/ROM/source inputs, or inconsistent
resource sharing reject the entire operation. A single history group covers all
participating banks, including unchanged banks whose resources are dependencies.
Undo/Redo from ASM or the room editor restores the whole source/model transition
and selected state. Newer edits in any participating bank prevent partial undo.

Delete preserves shared or custom-referenced helpers and handwritten comments.
An authored save slot is released with an explicit zero record only when its last
state consumer disappears. If retained custom code still references that station's
list, deletion is blocked rather than clearing a potentially live save record.
The default state cannot be deleted. Resource/model metadata remains separate
from source-owned condition values, so serialized/headless builds do not depend
on transient GUI projections.

Selector projections distinguish **current**, **ASM-only** (valid executable binding), **recognized conversion proposal**,
**stale last-valid**, and **unavailable**. An unreadable draft keeps source editable/saveable, displays the
reason, and locks visual state creation/deletion, condition edits, reordering and
simulation. Known state identities remain inspectable; the panel follows the same
selection as the canvas and ASM navigation. Repairing source re-enables controls.
On a fresh reopen without a last-valid projection, the canvas must not present
native data as an authored selector result.

This is not a general handwritten-ASM decompiler. Explicit executable predicates
now have the separate source-only backend described below. Manually changing state membership still requires the matching
identity/resource declarations; the current bounded lens rejects unmatched edits
instead of inventing resources. Branch instructions inside condition macros remain
non-buildable drafts; the opt-in importer below can propose an explicit conversion
for a bounded subset. Arbitrary calls inside typed/import macros remain unsupported;
an explicitly bound executable routine may contain calls. Neither path ignores
lens failures or rebuilds stale GUI conditions as a fallback.

UX decisions recorded for follow-up:

- Duplicate currently requires a different condition before confirmation, retaining
  the existing protection against an exactly shadowed branch. Whether to allow an
  intentionally unreachable draft state is a product choice, not an automatic
  condition rewrite.
- Stale selector simulation is disabled; inspecting a specifically selected state's
  known resources is distinct from claiming that state wins at runtime.
- State-operation errors stay in the Add/Delete dialog so the user can repair a
  source dependency without losing the proposed condition.
- Opaque executable predicates now have an explicit binding/adapter authority
  boundary. Malformed typed declarations still block builds; arbitrary code
  behavior and hidden references are not claimed safe merely because it assembles.
- Recognized handwritten drafts require a reviewed, whole-room conversion before
  editing selectors visually or building. Conversion is not a claim that the
  original routine executes. All marked predicates must be recognizable and all
  typed siblings/order valid; there is no partial conversion or implicit fallback.
  Allowing simulation of an unconverted proposal, or per-predicate conversion,
  remains a UX choice. The current UI keeps those paths deliberately explicit.

Manual check: open Flyway's conditional state in **Selectors → ASM**. After
explicit adoption, set the node's first row to `db $04, $00, $00` and its argument
to `dw $0007`. **Edit room** should show “Event is set” with event 7. Change it to
event 8 in the GUI and inspect `dw $0008` in the same macro. Try Undo/Redo and
Build. For order testing, choose a room with multiple non-default branches.

`AsmRoomSelectorsSourceTest` covers raw/GUI edits, retirement/reopen, compiled
compound predicates, order/resource identity, invalid drafts, resize/reset,
navigation and every writable vanilla selector graph. The real-Asar selector
test combines source-owned layouts, headers, PLMs, initial scrolls, FX and enemy
tables, then builds reordered compound conditions and their undo states from a
serialized/headless project model while checking all state-specific resources.

### Bounded handwritten predicate import

This is an **explicit import/conversion workflow**, not automatic two-way rewriting
of arbitrary executable code. In an adopted room's non-default
`SmeditSelectors_<room>_Condition_<state>()` macro, replace the typed body with a
predicate draft containing the exact standalone marker `; smedit:predicate-v1`.
The input contract is 16-bit A and literal absolute reads of the supported game
RAM fields. `SEC`/`CLC` followed by `RTS` return true/false; this is **not** the
native room-selection handler's stack/pointer protocol.

For example, retain the existing macro name and `endmacro`, replacing only its body:

```asm
    ; smedit:predicate-v1
    lda.w $09A4       ; CollectedItems
    bit.w #$0004     ; Morph Ball
    beq .no
    lda.w $09C8       ; MaxMissiles
    cmp.w #$0019     ; 25, unsigned
    bcc .no
    sec
    rts
.no:
    clc
    rts
```

Return to **Info**. The panel shows a recognized conversion proposal for
“Morph collected AND maximum missiles at least 25” and offers **Review recognized
predicates…**. Inspect the proposed condition summaries and confirm **Convert to
typed selectors**. Conversion retains the original code/comments as non-executing
comments, leaves unrelated declarations and resource identities unchanged, and
participates in both ASM and GUI undo/redo. Cancel or a source change while the
dialog is open cannot publish the proposal. After conversion, ordinary GUI edits
update the typed literals; they do not regenerate the original branch structure.
Build uses the existing checked typed-condition runtime.

The recognizer tracks A, Z and C across local control flow and reconstructs nested
AND/OR/NOT, including branch joins, masked equality and unsigned threshold/equality
tests. Supported input is `LDA.W`, immediate `AND.W`/`BIT.W`/`CMP.W`, named-local
`BEQ`/`BNE`/`BCC`/`BCS`/`BRA`/`JMP`, `SEC`, `CLC`, `NOP`, and `RTS`.
RAM reads cover `$09A2/$09A4/$09A6/$09A8` (equipped/collected items/beams) and
`$09C2/$09C4/$09C6/$09C8/$09CA/$09CC/$09CE/$09D0/$09D4/$09D6`
(current/maximum energy, ammunition and reserves). Operands must be literals,
not symbol expressions. Capacity comparisons require an unmasked field; gear
equality/mask tests expand to individual bit predicates.

Unknown registers/flags, writes, calls, mode changes, indexed/indirect reads,
unknown RAM, loops, unreachable statements, invalid relative-branch distances,
fall-through and excessive control flow are rejected. Limits are 64 instructions,
512 symbolic execution steps, 512 nodes per intermediate expression, and the
existing 8-level/64-node final condition model. Complement simplification compares
leaf predicates directly rather than recursively rebuilding their negations.
Unsupported import drafts remain editable/saveable, but do not become executable
by bypassing recognition. Use the separate explicit binding contract below for
trusted custom routines. Neither a last-valid projection nor a recognized
proposal is supplied to a headless build in place of validated typed source.

`AsmSelectorPredicateRecognizerTest` checks truth tables, flag preservation,
unsigned boundaries, RAM bindings and rejection limits. Source-flow tests cover
non-mutating previews, cold reopen, CRLF/comments, invalid siblings, stale-dialog
guards and reciprocal history. A real-Asar integration test builds the converted
predicate from a serialized model, verifies all owned room resources, rejects
unconverted undo states even after a successful cached build, and checks redo ROM
parity.

### Executable ASM-only predicates

Existing source-owned rooms can bind a conditional state to actual authored
bank-`$8F` code without converting that code into GUI logic. The mandatory default
remains typed and last. Manual source edits do **not** themselves switch authority:
supported tables and typed conditions stay bidirectional. Custom executable logic
uses an explicit marker and locks only the visual selector section.

#### Recommended: inline code with managed placement

Open **Info → Selectors** (or navigate directly to that state's condition
macro in ASM Source). Replace **only the non-default condition macro's body**:

```asm
    ; smedit:managed-predicate-v1
    jsr.w .test
    rts
.test:
    lda.w $09C8         ; MaxMissiles
    and.w #$0001
    cmp.w #$0001        ; Carry set iff capacity is odd
    rts
```

Leave the surrounding `macro SmeditSelectors_...Condition_...()` / `endmacro`
intact. There is no `dw` binding, `org`, entry label or end label to maintain.
The build generates a stable `<condition macro name>_Predicate` symbol and its
`_End` boundary without changing authored source. Local helper labels live under
that generated entry label. The body must contain 1–1024 assembled bytes.

The build first assembles authored source with discovery-only symbol stubs, then
chooses verified trailing free space in bank `$8F` using both reference and authored
ROM bytes. Complete manually declared `Label` / `Label_End` envelopes in that bank
are excluded too, including unchanged padding. Managed bodies are packed to their
actual sizes in deterministic symbol order; code growth can move following bodies.
Authored allocations can move the whole block. Symbolic calls and selector adapters
are reassembled against the actual placement. The placement stays pinned during
generated-room/asset/patch passes of the same build. Bounds, full ownership and
generated-claim collision checks fail the build rather than overwrite other data.

Managed bodies accept normal 65C816 instructions, local labels, `db/dw/dl/dd`,
and literal `fill` / `fillbyte`, one statement per line. Placement directives,
includes, macro calls and global labels are deliberately excluded so the body
cannot escape the allocation. Use the advanced binding below for metaprogramming
or intentionally fixed placement. All predicates use the calling contract below;
managed placement does not prove runtime logic correct. Refer to other routines
symbolically rather than copying their current compiled addresses.

#### Advanced: an explicitly placed routine

The original fixed-address workflow remains available and is never silently
relocated. In the existing condition macro, replace **only its body**:

```asm
    ; smedit:asm-predicate-v1
    dw MyRoomPredicate
```

This marker is distinct from the import-only `; smedit:predicate-v1`. The binding
must contain exactly one plain global label; numeric pointers, expressions,
multiple words, mixed markers and inline instructions are rejected. Room/state
identity and resource declarations still use the existing manifest. Raw source
can reorder existing references while retaining exact identity coverage; this
does not create missing states/resources automatically.

Define the routine and a matching `MyRoomPredicate_End` label in project source.
The complete envelope must be 1–1024 bytes inside bank `$8F`, in space that was
`$FF` in the verified reference ROM. Choose source space that no other authored
routine/module already uses. For a project with an unused native bank-`$8F` tail,
this example binds a condition that has no current typed threshold equivalent:

```asm
pushpc
org Freespace_Bank8F_E99B ; Only if this source area is still unused!
MyRoomPredicate:
    jsr.w .test
    rts
.test:
    lda.w $09C8         ; MaxMissiles
    and.w #$0001
    cmp.w #$0001        ; Carry set iff capacity is odd
    rts
MyRoomPredicate_End:
pullpc
```

The predicate enters in native mode with 16-bit A/X/Y. Return carry set for a
match, clear for a non-match, via `RTS`. Balance the routine's own stack and do not
change emulation mode. A generated tagged adapter saves/restores P, DB, D, X and Y,
normalizes register widths before restoration, and handles the native selector
success/skip protocol. **Do not** pop the selector-loop return address or jump
directly to the game's state-selection exit from inside this predicate.

Build first assembles project source, resolves both labels from real assembler
symbols, verifies the native `$8F:E5D2–E5EA` dispatcher/exit ABI, and claims the
entire routine envelope—including unchanged `$FF` bytes. Allocators exclude those
full ranges. The room graph uses an allocated adapter pointing to the resolved
routine; no guessed GUI condition is emitted for that state. A second assembly
checks stable label placements, and the existing full-ROM parity and structural
checks still apply. Moving a routine between builds updates its adapter through
symbols, not a fixed numeric GUI pointer. Missing labels, bad bounds, occupied
reference data, changed engine ABI, and conflicting ROM patches fail the build.

**Info** displays `Managed in ASM · MyRoomPredicate` with a neutral notice and
an **Open selector ASM** action. Valid custom logic is not an invalid-source error.
Selector editing, state
membership controls and simulation lock for that room; selecting known states,
tiles/BTS, headers/state scalars and other supported source resources remain
editable. Scope prompts and resource labels also identify the opaque state rather
than showing its old native condition. Invalid binding drafts retain a clearly
stale preview where possible; they remain saveable but cannot build. Source edits
use ordinary ASM history, and visual resource edits retain their existing shared
history. Restoring supported typed declarations automatically restores visual
selector controls; no separate mode toggle is needed. Typed-only rooms keep their
full state lifecycle workflow.

The Room Data build snapshot decodes the exact tagged adapter as an explicit
opaque condition and still shows its state resources. An exported ROM alone does
not contain the project source/identity contract: opening it cannot synthesize an
editable typed state manifest. Use the original source project/base ROM for that
workflow. No JSON copy of executable predicate values is introduced.

Safety boundary: this is trusted game code, **not a sandbox or a proof of arbitrary
routine correctness**. Assembly/adapter/ownership checks cannot prove stack balance,
termination, intended side effects, assumptions about visually edited geometry,
hidden calls/references or arbitrary engine-format changes. Helpers outside the
declared envelope remain ordinary ASM dependencies. Raw source/module overlap and
reference correctness remain the author's responsibility. A valid binding also
does not imply that an unsaved/invalid routine body will assemble successfully.

UX follow-ups recorded: consider an explicit reviewed GUI-to-custom-code scaffold
that preserves existing behavior (never silently replace a condition with a blank
routine); consider allowing edits to known
typed sibling predicates without unlocking opaque branches or pretending the full
graph can be simulated. The current policy locks only the selector section, not
the room's supported resource editors.

Coverage includes instruction-level native dispatch for both outcomes with
register/width clobbers, exact adapter/tag decoding and corruption rejection,
headered ROMs, opaque-manifest rejection, symbol/bounds/free-space/ABI guards,
unchanged-byte ownership, stale/cold projections, unrelated GUI edits, and a
real-Asar scenario covering routine relocation, headless reopen/builds, resource
parity, undo/cache parity and ROM-patch conflicts.
Managed-inline coverage additionally checks packed sizes, local and cross-routine
JSR relocation, growth, complete fill ownership, unchanged source on builds,
oversize rejection, reciprocal PLM edits, repair/unlock transitions and cache/undo
ROM parity.

## Reciprocal native sprite pixels and palettes

In ASM source mode the supported native-sprite Visual Editor no longer creates a
second ROM/project override. Pixel sheets resolve to the exact pinned manifest
asset consumed by one direct `Label:` + `incbin` declaration. The visual decoder
reads that authored asset, and Apply writes it back with an optimistic byte guard.
Shared visual recipes use the same source key, so editing the title sprite sheet,
for example, updates every title composition that consumes it rather than
forking another copy.

Compressed LZ5 sheets stay in place while they fit their frozen source envelope.
When a larger stream has a complete supported set of symbolic pointer consumers,
SMEDIT offers **Move to project space**. Accepting creates one managed source
asset and allocation intent; its address is chosen during the checked build.
The build validates the complete emitted payload, every supported pointer and
exclusive allocation ownership. Restore reverses the declaration, asset and
managed ownership together. Raw/uncompressed sheets retain their exact size.

Native 16-colour rows are inline source rather than extracted files. A row is
visual-editable only when SMEDIT finds exactly 16 contiguous literal
`dw $hhhh` words with matching six-digit ROM-address comments. Labels, blank
lines and comments may divide those words. Expressions, macro-generated values,
extra emitting statements, missing/stale shape evidence, duplicate candidates and resized rows fail closed
as **ASM only**. Palette rows are fixed native data; SMEDIT never relocates them.
Only the 16 literal values change, with palette entry 0 treated as transparent by
the visual picker.

Both directions refresh live after a saved source change. An unsaved source
draft blocks Visual Apply, relocation, Restore and Undo/Redo; a newer durable
edit also fails the optimistic guard. Visual Undo/Redo stores exact source
snapshots and can cross direct/managed pixel ownership without retaining a stale
address. Project ASM Changes shows data-asset changes, managed relocation details
and inline palette-bank changes. Save/reopen and cache-free headless builds read
the durable authored source/assets, and ASM builds ignore retired legacy native
sprite JSON rows so source cannot be overwritten late in export.

The reciprocal boundary is pixels and independently proven palette rows. OAM
composition, animation instruction lists, DMA/runtime transfer programs,
runtime palette effects and other custom expressions remain read-only unless a
separate semantic bridge proves their ownership and exact round trip.

## Reciprocal scene map assets

The Visual Sprite viewer's **Scenes** group has reciprocal layout editing for six
compressed maps whose source shape and visual meaning are both exact:

| Scene map | SNES source | Decoded format |
|---|---:|---|
| Title Mode 7 | `$96:FC04` | 128×32 tile-number bytes |
| Ceres / gunship Mode 7 | `$96:FE69` | 128×6, 128×6, 128×12 and 128×8 byte frames |
| Intro Mother Brain room | `$96:FF14` | Four independent 32×32 SNES BG-word frames |
| Intro Samus portrait | `$97:88CC` | 32×32 SNES BG words |
| Ending Samus waiting | `$97:96F4` | 32×32 SNES BG words |
| Post-credits Super Metroid icon | `$99:ECC4` | 32×32 SNES BG words |

Each map resolves to one direct global label followed by one pinned
manifest-backed `incbin`. In ASM source mode that data asset is authoritative;
the project does not retain another visual override. **Title screen** and
**Title background** are two visual recipes over the same `$96:FC04` identity,
so an edit made through either selection refreshes both. Saved source edits also
refresh the Scenes and Intro Sequence previews without reopening the project.

The cell editor changes semantic map fields, not rendered pixels. Mode 7 cells
are one tile-number byte. The Ceres/gunship source is four runtime frames—two
six-row gunship frames, one twelve-row Ceres/flight frame and an eight-row clear
map—so the editor selects those slices explicitly instead of presenting a false
128×32 canvas. The intro BG1 source likewise exposes its four independent
32×32 story frames rather than a false 64×64 composite. BG cells are
little-endian words stored in the SNES's consecutive 32×32 screen-block order;
their tile number, palette row, priority, horizontal-flip and vertical-flip
fields are edited independently while all other bits survive. The image preview
is never flattened back into guessed map or tile data.

LZ5 output remains at the native address while it fits the frozen asset
envelope. On growth, **Move to project space** is available only when every
consumer is a supported symbolic 24-bit pointer or split bank/low-word load. A
checked build chooses the allocation and validates decompression, emitted bytes,
allocation ownership, and every consumer. Project ASM Changes shows direct and
managed data changes; ROM Space Planner shows the final managed placement.
Restore and source-aware Undo/Redo cross direct/managed ownership atomically.
Unsaved declaration drafts and newer asset bytes block every visual mutation.

The boundary is intentionally narrower than “all cinematic data.” OAM
composition, frame/instruction programs, graphics tiles, menu layouts, native
credit sections, and runtime effects remain read-only unless their own exact
semantic model applies.
PAL options branches, English/Japanese controller and special-settings maps,
the Japanese intro font/text path, and regional credits branches are inventoried
but not routed through the NTSC scene editor. Their active branches and encodings
must be modeled before reciprocal editing is safe.

## Reciprocal fixed tilemap text

In ASM source mode, the Text Editor uses project source as the sole authority for
three fixed-layout families: the seven pause-map area labels, nine in-game
message rows, and nineteen item pickup names. A saved compatible source edit
refreshes the visual value without reopening. A visual edit updates the exact
literal words in the owning bank file, Project ASM Changes reports that bank,
and save/reopen and cache-free builds consume those same durable words.

The reciprocal lens is intentionally strict. Every owned word must be a literal
`dw $hhhh` token covered by an exact six-digit ROM-address comment. A field may
begin or end inside a larger directive: SMEDIT resolves each contiguous address
and replaces only the selected tokens, preserving adjacent words, labels,
comments, whitespace and line structure. Area-name property bytes and message
tilemap layout survive encoding. These fields have fixed sizes and fixed native
addresses, so no allocation or pointer relocation is involved.

The first source-backed visual edit retires an older `textEdits` JSON value for
the same field. The ASM exporter independently ignores stale fixed-tilemap text
overrides, including values from an older project version, so source cannot be
overwritten after assembly. Source-aware Undo/Redo and Restore use optimistic
snapshots: an unsaved draft or a newer durable source edit blocks the operation
instead of being merged or replaced. Restore changes only the selected field
back to the frozen project ASM baseline.

Expressions, macros, missing or stale address evidence, duplicate matches,
resized fields, and fields moved into an unproven source shape fail closed as
**ASM only**. Their ASM remains editable, but the visual control is read-only and
shows the reason. Ceres/Zebes typewriter streams and English NTSC intro-story
scripts use separate reciprocal contracts because they mix text with control
words, implicit-bank pointers, timing/position records and cinematic commands;
they are never routed through this literal-word lens.

## Reciprocal Ceres and Zebes typewriter streams

The two English escape messages in bank `$A6` now have a typed reciprocal
contract. They are control streams, not zero-terminated strings:

```asm
TypewriterText_ZebesEscapeTimer:
    dw $0001,$0002       ; timer command and reset value
    dw $000D,$4905       ; line 1 VRAM tilemap destination
    db "TIME BOMB SET!"
    dw $000D,$4945       ; line 2 VRAM tilemap destination
    db "ESCAPE IMMEDIATELY!"
    dw $0000             ; terminal command
```

The visual field owns only the quoted line characters. Timer reset, per-line
VRAM addresses, control order, terminal word, and line count remain typed source
controls and round-trip byte-for-byte. The native handler supports uppercase
letters, spaces and `!`; the latter maps to the warning glyph. Compatible saved
ASM updates appear in the Text Editor immediately. Expressions, custom commands,
unsupported characters, moved declarations and other unproven shapes fail closed
as **ASM only**.

When edited text fits each native line slot, SMEDIT pads the remainder with
spaces and changes only the existing quoted bytes. A longer line must not shift
all subsequent bank `$A6` code/data. **Move to project space** instead retains
the original bytes without the public label, records the typed stream as a
managed binary input, and asks the shared allocator for verified free space.

This relocation has a stricter constraint than ordinary 24-bit assets. Both
setup routines use `LDA.W #TypewriterText_…`, storing only the low 16 bits; the
handler implicitly reads bank `$A6`. The managed request therefore allows bank
`$A6` only. The compiler validates the emitted data, label, low-word consumers,
exclusive allocation, and final bank. If no contiguous verified `$A6` range can
hold the message, planning fails rather than placing it in an expanded bank that
would assemble but fail at runtime. Project ASM Changes reports the inline-to-
managed transaction and ROM Space Planner reports the checked placement.

Unsaved drafts and newer durable edits block visual saving, relocation, Restore,
and Undo/Redo. Restore atomically removes managed ownership and returns the exact
frozen declaration. Save/reopen and cache-free compiler tests cover both streams,
fixed-slot edits, relocation, low-word output, cold placement and restoration.
PAL subtitle tilemaps, Japanese Ceres glyph/tilemap data and other regional text
remain separate assets; this English NTSC editor does not claim them.

## Reciprocal English intro-story pages

The six English NTSC story pages in bank `$8C` are cinematic programs rather
than strings. Each visible character is one fixed six-byte record:

```asm
dw $0005*!FPS
db $01,$04
dw IndirectInstructions_IntroText_I ;8CC38F; "I"
```

The Text Editor owns only the symbolic `IndirectInstructions_IntroText_*` glyph
operand in each proven record. The timing expression, X/Y position, page setup,
record order and count, blinking-marker wait, movie flow, caret, finish and
delete instructions stay source-owned and byte-identical. Y coordinates define
the visual line layout. A visual edit must preserve the number of positioned
lines and fit inside every row's existing X-position slots; a shorter row is
padded with the symbolic Space glyph so no following address moves.

For source readability, a visual save updates the adjacent quoted character
comments and the page-summary comments above the instruction list. Compatible
saved ASM glyph edits refresh the visual field without reopening. The first
source-backed visual edit retires an older `textEdits` JSON value, and ASM export
independently ignores stale intro overrides. Project ASM Changes therefore shows
the ordinary `bank_8C.asm` change that a cold build consumes.

Undo/Redo and Restore use guarded source snapshots. An unsaved ASM buffer or a
newer durable source edit blocks visual saving, history and restoration instead
of being overwritten. Restore replaces only the selected native page from the
frozen project ASM baseline. No relocation is offered: the fixed layout is the
safety contract, and keeping it fixed preserves all low-word page consumers and
the surrounding cinematic program.

Changed timing or coordinates, added/removed records, custom glyph expressions
or macros, moved pages, stale address evidence, changed setup/wait/movie/finish
controls and unsupported glyphs fail closed as **ASM only**. The visual field
shows the reason and does not fall back to stale ROM or project text. The
Japanese font/text path and other regional branches have separate encodings and
remain explicitly outside this English NTSC contract.

## Reciprocal English NTSC end-credit groups

The Credits editor and `project/smedit_credits.asm` now share one managed source
authority. The hand-editable portion is deliberately small:

```asm
; CREDIT GROUP: SMEDIT TEAM
; CREDIT NAME: SAMUS ARAN
; CREDIT NAME: BABY METROID
```

Saving validates A-Z/space text, the five-group limit, per-group name counts and
the global row budget. It then regenerates three coupled outputs, the LZ5 tilemap at
`$97:EEFF`, a self-reference-rebased instruction list at `$8C:F3E9`, and its
bank-local pointer at `$8B:F6FC`. The compressed map cannot exceed the frozen
`$A88` source envelope, and the list cannot cross bank `$8C`.

Compatible ASM declarations refresh the visual groups immediately. Visual edits
rewrite the same module and share guarded source Undo/Redo. An invalid draft
remains editable, while the Credits editor keeps its last valid projection and
shows the error; Save and Build fail closed. A newer ASM edit blocks an older
visual undo. Project JSON mirrors the declarations for UI persistence but the
normal GUI ROM writer is disabled while source ownership is active, preventing
the same credits from being emitted twice.

Project-module isolation attributes the tilemap, instruction list, and pointer
bytes to `smedit_credits.asm`; a second module touching them fails the collision
audit. Save/reopen and cache-free compiler proofs reparse the live compiled
pointer. Headered ROMs use physical offsets consistently, and unsupported
headless ROM export rejects credit groups rather than dropping them.

This contract displays original Nintendo sections read-only, marks the exact
custom insertion boundary, and appends English NTSC custom groups using the
native small header and large name fonts. Editing native sections, arbitrary
instruction programs, unsupported glyphs, custom payload shapes, and
PAL/regional branches remains ASM only.

Drag the handle beside a custom section or a name to reorder it. Each drop is
one visual/source history entry. Accessible Move up and Move down actions use
the same ordering operation. Reordering publishes the complete list after the
drop, preserving text, attribution and source ownership.

**Auto Credits** is an opt-in project setting in End Credits and the community
Samus browser. Applying a ROM-ready community sprite adds an editable group at
the end of the custom credits. New user sections are inserted before the trailing
attribution groups. Refresh adds missing active attribution and removes obsolete
untouched generated text. Manually edited groups retain their wording and order.
Capacity or source errors appear beside the setting and can be retried with
**Refresh attribution**. The setting affects future synchronization.

An optional `CREDIT ATTRIBUTION` declaration stores JSON metadata for the asset,
authors, source, repository, provider and revision. Full author names and URLs
survive the in-game font conversion. Digits are spelled out in generated names,
and diacritics are normalized to the native alphabet. The JSON and ASM mirrors
retain this metadata through save, reorder and undo for community sprite sources.

## Compiled Output Inspector

Editable project source has a compact **Compiled Output** row below its existing
Visual Editor and reference links. It follows the caret and resolves the exact
statement through Asar's retained WLA address-to-line map. Expanding it shows:

- every emitted SNES and canonical PC range for the statement;
- immutable project-ASM baseline bytes, loaded-ROM bytes, and the validated
  current SMEDIT result side by side;
- compiled symbols within the range, exact export/write owners, a managed
  allocation when present, and the allocator's post-build bank headroom;
- resolved incoming label/macro uses and outgoing source references; and
- diagnostics attached to that exact authored line.

Labels, comments and directives may legitimately emit no bytes. They remain
useful for symbols, references and diagnostics; SMEDIT does not inherit nearby
bytes and call them output. Fixed native code reports that it has no allocator
placement instead of inventing an owner. Unchanged statements remain visible as
**Current · unchanged**.

The three byte sources have deliberately different meanings. **Baseline** is
the immutable ASM snapshot frozen with the project, **Loaded ROM** is the file
the project opened, and **SMEDIT** is the result of the same validated in-memory
transaction used by Export ROM. A project/source edit after that transaction
marks the inspector **Stale · last successful output**; the old evidence remains
inspectable but is never presented as current.

Navigation reuses existing authorities. **ROM Comparison** selects the
containing changed range when one exists, **Space Planner** focuses the bank,
**Project ASM Changes** opens the source/asset review, and **Visual Editor** is
offered only when the semantic bridge proves an editor owner. Reference rows
open their exact authored source locations.

Build reports also retain the exact disposable statement for generated room,
patch, managed-bank-`$8F`, and managed-asset compiler inputs. The Problems panel
labels these as generated build input and explains the durable editing authority;
it never adds generated files to editable project source. Generated room errors
can open the read-only Room Data projection, while repair still happens in the
owning room, patch, source declaration, or Visual Editor resource.

## Semantic Project ASM Changes

**Project ASM Changes** keeps the exact three source layers—immutable project
baseline, saved authored source and an open unsaved buffer—but now leads with
the recognized gameplay meaning and editing authority. Proven changed lines and
assets are classified as room resources, palettes, graphics/metatiles, map data,
text, hooks/modules or allocations. **Baseline → saved**, **Saved → unsaved**
and **Baseline → current** remain selectable raw, syntax-highlighted diffs; a
semantic label never replaces the exact evidence.

Origins are deliberately conservative. A project module and managed relocation
have durable identities. A direct `incbin` is labeled as reciprocal only when
the semantic resolver proves its Visual Editor owner; otherwise it remains an
authored source asset. A normal changed bank retains its exact authored text,
but the project does not record whether each line was last produced by typing in
ASM or by a reciprocal Visual Editor, so the UI says **Authored project source**
and explains that boundary. Visual Editor links appear only when the existing
semantic resolver proves an owner. Unknown source remains **ASM source** rather
than receiving a filename-based guess.

**Restore selected** always restores one complete ownership transaction:

- a bank restores the complete file to its immutable project baseline;
- a project module deletes the complete module and updates module order;
- a direct asset restores all of its frozen bytes; and
- a managed resource removes its allocation manifest and authored asset,
  restores the exact source declaration, and restores the native asset override
  when applicable.

There is intentionally no hunk restore. A source file containing a managed
ownership marker cannot be restored while that managed record exists, because
doing so would leave the manifest, asset and source declaration split between
two authorities. Restore the managed resource transaction first, then restore
any remaining unrelated source change. An unsaved draft, newer disk source,
newer asset bytes, a changed immutable baseline or a review from another project
causes Restore to fail without overwriting anything. Successful restore reloads
the project workspace and invalidates retained build/ROM evidence.

**Update ASM Version** reuses the same semantic kind/origin cards for project,
candidate-version and combined changes. Conflict choices still operate on
complete merge regions. The full candidate still passes the existing stale-plan
inventory check, compile and validation before the update is installed as one
transaction; semantic summaries do not loosen that boundary.

## ASM editor assistance

Project source diagnostics and completion share the same scope-aware source index
used by Go to Definition and Find Usages. Live diagnostics debounce while typing;
saved-source validation and a cold build use the same analyzer. Inactive project
modules are excluded from active macros, symbols and diagnostics.

The expression evaluator is deliberately exact and bounded. It understands
hex/binary/decimal literals, parentheses, arithmetic and bit operators, exact
project defines, `low`/`high`/`bank`/`word`, and LoROM address conversion. An
unknown label, custom function, macro expansion or conditional shape produces an
unknown result and stops dependent inference. It is never guessed as zero.

That exact evidence drives the following inspections:

- `db`/`dw`/`dl`/`dd` expressions that Asar would silently truncate are errors;
- an exact `org` cursor plus exactly sized output reports a bank crossing;
- `warnpc` reports a proven overflow or a suspicious different-bank boundary;
- unresolved-symbol errors are limited to direct branch/call/jump targets that
  the current index proves are absent;
- JSR/JSL versus RTS/RTL warnings require a unique direct target and a simple
  routine with one proven terminal return kind; and
- immediate-width warnings require a straight-line `REP`/`SEP` state. Labels,
  branches, calls and unknown control flow clear that state.

Errors stop a build before Asar can silently truncate or wrap known data.
Review warnings remain in the Problems strip and compiled output but do not block
the build. Macro/conditional/custom shapes intentionally fall through to Asar
when SMEDIT cannot prove a stronger fact.

Operand completion now includes expression functions alongside scoped labels,
defines and macros. Exact defines show their value, directives show their form,
and accepting a function inserts `()` with the caret inside. Comments, strings
and disabled modules remain excluded.

### Safe symbol rename

Right-click an ordinary global label or a proven use and choose **Rename
Symbol…**. Enter the new global name, then review the complete file/line list
before applying. Apply re-plans against the live index and publishes every file
as one guarded Undo/Redo transaction; a newer source edit cancels the operation
without modifying any document.

Rename refuses local labels, defines, macros and their parameters, function
parameters, namespaces, collisions, ambiguous references, stale/unsaved indexes
and any occurrence it cannot classify. Comments and quoted strings are not
rewritten. A flattened descendant such as `Routine_Loop` changes with `Routine`
only when the index proves that it is generated by a local declaration under
that parent.

There is intentionally no whole-file formatter. Automatic indentation and
Tab/Shift-Tab remain local editing aids; diagnostics, completion and rename do
not normalize authored expressions, literal forms, `.B`/`.W`/`.L` suffixes,
spacing or comments.

## Source-level runtime debugger

Editable project source also has a compact **Runtime Debugger** row. It is an
optional capability of SMEDIT's bundled Snes9x core, not a promise made by
libretro: stock cores and the external RetroArch backend continue to run frames,
but debugger controls fail closed and explain that the bundled core is required.
The editor probes a versioned native ABI before exposing any CPU state.

Start the current project in the bundled emulator, pause it, then open the bottom
**Debugger** tab. **Step** executes exactly one 65c816 opcode. **Run to Cursor**
and **Add Breakpoint** use the selected statement's exact retained WLA address; a
label-only line is supported when it owns an exact compiled symbol. The narrow
left breakpoint lane toggles that exact address directly, while a source-line
right click offers Add/Remove Breakpoint, Run to Cursor and Open Debugger. A
filled red circle is armed; a hollow red circle retains a mapping that became
stale. Stale/unbuilt source disables address actions and opens the debugger's
explanation instead of guessing. **Resume** advances in
bounded frame chunks and stops before executing a target PC. Continuing from a
breakpoint steps over that one stopped instruction before re-arming it, so it
does not immediately stop on the same PC forever. Debugger-driven frame chunks
still publish the current controller input, so arming a breakpoint does not
freeze or reuse stale gameplay controls. Breakpoints belong only to the active
emulator session, may be removed individually or cleared together, and are
cleared on close/restart. The tab lists each one by symbol, SNES address and
file/line, and an authored row navigates back to source.

Debugger ABI v2 also provides **Step Over** and **Step Out**. These are native
execution controls, not stack guesses: the core follows executed `JSR`, `JSL`,
`JSR (abs,X)`, `RTS` and `RTL` instructions and their nested calls. `RTI` is not
treated as a selected-routine return; NMI, IRQ, BRK and COP instead maintain a
separate interrupt scope so handler-local calls cannot alter the selected call
depth. Existing user breakpoints stay active and may stop either operation first;
the current-PC breakpoint is skipped only for the first structured-step
instruction. Both operations retain instruction and frame safety limits. An ABI
v1 bundled core can still use Step, breakpoints and Run to Cursor, but the two
structured controls remain disabled until its native core is rebuilt.

When the core stops, SMEDIT opens the exact authored source statement and marks
it with a yellow execution arrow plus a subtle full-line highlight when the
current build maps that PC. Generated checked-hook helpers
and relocated managed segments keep their generated line and symbol as
first-class execution evidence, but their disposable compiler files never
become an editing authority. The emulator session retains the exact successful
build-artifact identity of its loaded ROM. If source is rebuilt without
restarting that ROM, or source changes after the mapped build, the panel marks
the mapping stale, removes address-based controls and does not auto-navigate
using the newer symbols.

The register view includes A/X/Y, D/DB/PB, S, packed P flags, M/X widths,
emulation mode, interrupt-wait state, scanline, cycle and core frame. Nearby
stack bytes remain raw; native-mode reads wrap within bank `$00`, while
emulation-mode reads correctly wrap within page `$01xx`. An RTS/RTL return candidate is labeled only when
return-address-plus-one matches an exact retained source or symbol address; the
UI deliberately says *candidate* rather than claiming a perfect reconstructed
call stack. A stopped CPU, execution in WRAM and a PC absent from a non-empty
source map are called out as investigation evidence.

Selected memory and the nearby stack use a side-effect-free paused-bus peek for
directly mapped ROM, WRAM and SRAM. CPU/PPU/coprocessor registers are refused
because reading them can acknowledge or advance hardware state. A refused stack
or selected-memory range is shown inline as **unavailable** without discarding
the CPU/register state. Every run also has instruction and frame limits. A
missing target, WAI loop, stopped CPU or mismatched ROM therefore returns control
with a distinct halt reason instead of locking the editor.

The same safe peek powers named **Watches** in the Debugger tab. Each watch has
a name, current compiled symbol or explicit 24-bit SNES address, 8/16/24/32-bit
little-endian width. The watch table always shows aligned **DEC**, **HEX** and
**BIN** columns instead of hiding representations behind a display setting.
Right-click a resolved symbol in fresh project source or choose **Add Watch…**
for the selected WRAM byte in Hex; both routes open the same editor and create
the same Watch model. A WRAM watch offers **Hex** to open and highlight its
exact byte range. While the emulator runs, watches refresh after each completed
core call, when the bus is synchronously safe to inspect; unsafe ranges remain
unavailable. Watch definitions are saved in the `.smedit` project, while live
values and read failures are not; adding a Watch therefore never invalidates the
prepared ASM build. Editing WRAM remains an explicit Hex action.

The eye on a Watch opens its session-only **Watchpoint** controls. **Pause on
Read** and **Pause on Write** are independent because reads often occur much more
frequently than writes. Selecting either promotes the existing Watch rather than
creating a separate debugger object. The bundled debugger ABI v3 observes the
actual CPU bus access, completes that instruction, then pauses with the triggering
PC, address, width and read value or write before/after values. The same popover
keeps the most recent 10, 25, 50 or 100 hits and links retained PCs back to proven
source. Register values, including the CPU's real next PC, remain the truthful
post-instruction state while the editor highlights the separate triggering PC.
DMA and HDMA transfers are excluded because they do not have a triggering
65c816 instruction or source statement to explain.
Pause choices, history and the selected limit clear with the emulator
session; the saved Watch returns to passive display. Symbol-backed watchpoints
require a fresh match to the exact running ROM, while explicit addresses remain
eligible; an old saved symbol address is never used to pause execution silently.

## Next layers

The separation between editable source and executable output is intentional.
Follow-up work can now be incremental:

1. Keep the shipped expression-aware diagnostics, completion and guarded symbol
   rename conservative as new Asar source shapes appear. Add a new inspection
   only with a pinned positive and negative corpus; do not grow this into a
   whole-file formatter.
2. Continue the artifact sinks for semantic editors. Existing-room graphs now
   have an atomic byte-faithful generated-ASM backend, including variable-sized
   allocations and pointer changes. Replace that bridge incrementally with
   typed labels/tables. The generated PLM-list/state-pointer pilot and read-only
   result navigation are implemented. The separate reciprocal authoring pilot now
   shares fixed-layout declarations and relocatable authored object macros with the
   GUI, including state exceptions and copy-on-write. Initial screen grids,
   scroll-trigger commands, paired save-spawn records and ordinary door/default FX
   now use the same authority contract, including paired enemy populations/GFX.
   Tile/PLM pattern strokes, room generation, themes, resizing and reset now have atomic source/model undo boundaries.
   Decoded room layouts/BTS/L2 now have a reciprocal typed source asset as well.
   Ordinary header/state scalars now have reciprocal source declarations too.
   Conditions and selector order now have reciprocal source ownership too.
   Add/duplicate/delete now publish atomically across owned source resources.
   Bounded handwritten predicate import now has explicit review/conversion.
   Explicit executable predicates now have an ASM-only binding/adapter boundary.
   Broader recognition and placement/scaffolding assistance can follow incrementally.
   Existing DoorDef fields now have reciprocal declarations with stable identities.
   Managed arrival ASM now shares checked placement with predicates and symbolic DoorDefs.
   Cross-area header/map/door/save transactions now work from the existing GUI actions.
   Same-area source/map drags now share header/map/reveal history without door/save changes.
   Relocation-aware reset now returns native room/map/save/connection ownership atomically,
   including after reopen and with source/canvas/map history.
   Coordinated resize now handles incoming source-owned DoorDefs, proven scroll
   arrivals and geometry-dependent Reset with the same shared history boundary.
   Structural connection edits now use stable declaration identities, checked symbolic
   lists, all-state BTS remapping and automatic adoption on a completed edit.
   Symbolic incoming-door conditions now link stable identities through the live
   GUI, simulator and checked build, including nested logic and address relocation.
   Symbolic entrance FX/save records now share those stable references, including
   GUI choices, cross-area save migration and checked address relocation.
   Project-created room build identities and canonical shared native ownership now
   have checked build/navigation layers. Reciprocal new-room resource authoring,
   state lifecycle and compound operations now share those identities. Independent
   shared-native connections and coordinated area/geometry transactions are supported.
   Enemy HP/contact damage, drop weights, all raw vulnerability bytes and normal/charged
   beam/projectile damage and boss HP/contact damage now have reciprocal native-source lenses; specialized
   boss tuning tables are subsequent candidates.
   Asset-owned tileset/palette/separate-background
   authoring follows those room workflows.
   Graphics, map, text, and sound encoders should follow the same
   project-owned `data/`/source boundary before Asar.
3. Extend the reverse semantic bridge to remaining specialized title/menu,
   remaining cinematic programs, and generated-runtime assets as those editors gain stable semantic
   selection entry points. The inventory must explicitly include regional
   Japanese content: the Japanese font/tile encoding, Japanese strings and intro
   text/control streams, regional intro/cinematic images and frame tables, plus
   item-drop, weapon, beam, and projectile graphics/animations.
Arbitrary-hack disassembly and automatic source merge/conflict resolution are not
implied by the current editable workspace.
