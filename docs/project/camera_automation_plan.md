# Entrance cameras and presets

Camera intent is saved in the project and resolved from the current room data at
preview and build time. Adding a door before or after its scroll triggers produces
the same camera behavior when the final inputs match. Building does not create
project edits or undo entries.

## Connecting rooms

**Automatic** is the ordinary default. SMEDIT infers setup for added connections
and connections whose destination room or screen changed, including connections
saved before camera metadata existed. Working native entrances, shared records,
and custom arrival code retain their existing behavior automatically. Changing
travel direction or a cap within the same destination screen keeps that setup.

The override is under **Door Connection → Advanced**, also available from a door
row's **Advanced** control in Room Info. It says **Camera when entering [room]**
to identify which arrival it affects. Choose a named preset or **Keep existing**
only to override the default. Choosing **Automatic (recommended)** removes that
override. Clear cases add no project metadata or undo steps. A real conflict is
shown in the normal view with **Review camera setup**, which opens Advanced.

Automatic compares preserved entrances that land on the same destination screen.
Travel direction does not restrict this comparison: an entrance from the other
side can provide the required camera initialization. Every readable reference must
agree, including entrances with no arrival code, which contribute the initial grid.
Only fully decoded scroll-only routines provide code evidence. Native entrance
evidence is frozen before authored room changes and generated arrivals are applied.
An unchanged native entrance remains evidence even if explicitly set to Automatic;
generated results never become evidence for another connection. Later trigger
writes are never merged into the initial grid. A routine that already produces the
resolved grid is retained instead of allocating another copy.

When native arrival ASM differs from its reference, the editor conservatively
marks that ROM-based preview evidence unknown. Builds decode the current compiled
bytes again; the editor never executes custom code to obtain a preview.

Green Pirates Shaft demonstrates the distinction. Its initial grid is
`[2, 2, 2, 0, 2, 2, 1]`. The original upper-right entrance changes screen index 3
to Green with `$8F:BA2C`. Automatic gives a new upper-left connection that same
initialization. It leaves the initial table, lower entrances and existing triggers
alone. A Secret Room 1 connection with no override receives this setup without
manually enabling a setting. An explicit Keep existing or preset choice is honored.

With no reference entrance, Automatic uses the initial grid. Conflicting or opaque
references produce an explanation and block the build until the policy is resolved.
Choose a named destination preset or Keep existing as appropriate. The resolver
conservatively checks every destination state; it does not use the state currently
shown on the canvas as proof that other states are unreachable. State-aware custom
arrival code remains under its existing ASM owner.

## Creating camera behavior

Open **Room Info → Camera presets** and create a named preset from the initial grid.
Click its screens to cycle Blue → Green → Red and save the whole edit once. Presets
can then be selected as the starting camera on incoming connections.

Select a corridor on the room canvas and use **Add trigger from selection…**. Choose
the preset to activate, the state scope (all states or one stable state identity),
and the rectangle in zero-based tiles. One trigger plus directional extensions
covers the rectangle. These game objects make the activation area passable: place
it clear of terrain, doors and other objects. Overlaps with other objects or camera
activation areas are rejected. Show locates the area on the canvas; orange outlines
also appear in the Scroll Triggers overlay.

Each preset writes its complete grid, so revisiting a trigger restores its values
regardless of which preset ran previously. Camera-owned objects are generated
separately from authored PLM rows. Continue editing ordinary scroll objects in the
tile inspector; they are not adopted or rewritten by the camera controls.

Preset, trigger and policy edits participate in Undo/Redo. Presets referenced by an
entrance or trigger cannot be deleted until those assignments are removed. After
resizing, edit the preset and choose **Resize preset grid**; retained screen
coordinates keep their values, and new screens start Blue. Review cropped trigger
areas and deleted state references. Invalid dependencies block builds instead of
reusing a last-good camera plan. The engine reserves 50 camera bytes at
`$7E:CD20..CD51`; presets use that existing room-size limit.

## Ownership and export

`RoomEdits.cameraEntries` stores policies by source declaration identity, new-room
connection identity or retained native DoorDef pointer. `cameraPresets` and
`cameraTriggers` store room-owned semantic intent, with stable preset/state IDs.
Missing fields select the inferred default. Native additions use an append-only
slot key only when overridden; structural source edits canonicalize authored
overrides to declaration identities before changing order, including Keep existing.
The default itself is not serialized as an override.

The shared `ProjectCameraExporter` runs after destination rooms, selectors, initial
grids and authored PLMs have been placed. Desktop and headless ROM builds use this
same backend. It freezes entrance evidence before generating any routines, allocates
bank-$8F arrival/trigger resources and updates the appropriate DoorDefs/state records.
The ASM room materializer emits checked literal fields for camera-owned words and
PLMs, retaining the authored source as the owner of the other connection fields.
Allocation labels identify the entrance or preset/trigger owner. Source-owned
entrance allocations also carry the declaration macro for diagnostic navigation.

Shared DoorDefs cannot acquire conflicting camera policies. Make a connection
independent before assigning its individual policy. Symbolic or unverified custom
arrival code cannot be silently replaced. Creating managed arrival ASM from an
already source-owned camera connection transfers its resolved writes and selects
Keep existing in the same source transaction; undo restores the live camera policy.
Later preset changes do not alter that custom routine. Unadopted connections must
adopt their door source or choose Keep existing before that handoff.

Room seeds and assistant clones bake camera triggers for the selected state into ordinary PLMs and
portable command streams. Outgoing live camera policies depend on their destination
project; room-only JSON and door-copying seeds reject that dependency. Keep the full
project, or explicitly choose Keep existing before copying those doors. This does
not change the room JSON 1.x schema. Assistant reads expose presets/triggers through
`list_room_scrolls` and policies, resolved grids and problems through `list_room_doors`.

## Implementation and evidence

Run `python3 tools/context.py camera` for source locations and focused checks.

- `RoomCameraTest` covers agreement, unknown code, multiple states, complete preset
  writes, activation footprints, serialization and bounded routine decoding.
- `ProjectCameraExporterTest` checks Green Pirates, unchanged initial/lower behavior,
  repeated builds, authoring order, headless output and rejected dependencies.
- `RoomCameraEditingTest` checks preview/build agreement, stable new-room connection
  identities, undo and seed copying. `AsmDoorSourceTest` checks generated source
  claims and the atomic custom-ASM ownership handoff.
- `RoomCameraRuntimeTest` crosses both upper entrances and the lower entrance using
  the bundled core. It repeatedly activates generated trigger PLMs by mirroring the
  native collision activation, then compares WRAM grids. This isolates command
  execution from player movement; a natural walk down/up the edited Lo Beam shaft
  remains a useful playtest for trigger placement and terrain.
