# Explain this build

Use **Rooms → Room Info → Explain this build** to trace changes from the editor to the most recent export. Choose the state you want to check, then select **Tiles**, **Doors**, **PLMs**, **Enemies** or **FX**. Opening the inspector reads a snapshot. It leaves the project, source, undo history and last build untouched.

## Preview an arrival

If you are unsure which state to inspect, click **Simulate** under **Room Info → Room States**. Under **Incoming door**, choose an entrance and set the other load conditions. The first matching branch wins. Later matches are listed so you can see when an earlier condition takes precedence.

Even a room with one state can load different FX and backgrounds depending on the entrance. Check the direction, destination screen, closing door cap, liquid surface and any matching background transfers. An entrance can have a symbolic identity before the build assigns it an address.

The dot on the scroll grid marks the entry screen. Outlines mark screens whose color changes after the decoded door routine. The preview applies only fully decoded native scroll writes. If it cannot predict the result, it shows the initial grid and marks the arrival scroll as unknown. Custom ASM, mixed routines and elevators need a runtime check. Selectors that read WRAM need a runtime snapshot.

**Show arrival on map** switches to the winning state and centers the map on the cap or the middle of the entry screen. Finish any active canvas edit first. The marker locates the entrance, without predicting the exact player position or running the game.

## Inspect a tile

Select a tile on the map or enter its zero-based block coordinates, then choose Layer 1 or embedded Layer 2. The inspector follows the end of a map selection. It starts with the most recent shared layout edit when available, otherwise block (0, 0).

**Show tile** centers and briefly outlines the block without changing your selection. For a valid ASM layout, the file link opens the declaration line for the block word. **Open layout** opens the layout editor when available.

## Inspect a record

Use **Previous** and **Next** to compare the same row in the working, saved and built tables. The panel counts from one. Each table shows its own count so you can follow an addition or removal. **Row absent** means that position is missing in a readable table. **Unavailable** means there is no reliable comparison for that revision.

| Table | Check | Built address |
|---|---|---|
| Doors | The room's outgoing connections, destination, cap, flags and arrival routine | Door definition in bank `$83`. Elevator placeholders have no definition address. |
| PLMs | Object ID, block position and parameter | Object record in bank `$8F` |
| Enemies | Species, pixel position, initial parameters and flags | Population record in bank `$A1` |
| FX | Entrance selector or default, liquid and effect settings | FX record in bank `$83` |

A row number identifies a position. Inserting an enemy before row 2 changes which enemy occupies row 2. Check the fields and counts before assuming an edit was lost. The inspector follows stable room and state IDs across relocation and selector reordering. The compiler can replace a symbolic reference with a numeric address, so **Records differ** can reflect a resolved pointer. Use the source link when available to inspect the declaration.

## Read the comparison

| Field | What it tells you |
|---|---|
| Owner and shared states | The working data comes from the native ROM, visual project edits or authored ASM. Check which states reference the resource before editing. Doors belong to the room. |
| Working | The value after visual edits or decoding the current ASM buffer. For tiles, compare the block word and the Layer 1 BTS byte. Invalid declarations stay unavailable. Library backgrounds have no embedded Layer 2 tile. |
| Saved | The same stable state and position in the saved project and its source overrides. A missing or unreadable project or state can leave this blank. Unsaved indicators cover the whole project or ASM file. |
| Built | Data decoded from the most recent desktop preview or export in this project session. Export IPS compares against the ROM used to produce the patch. A failed build replaces previous evidence. Reopening a project clears it. |
| Placement | The built room, state position, SNES address and headerless PC offset of the selected record or **compressed layout stream**. Individual tiles have no fixed offset in that stream. Writers are recorded ranges overlapping the record or stream. Unmodified native bytes can have no recorded writer. |

**Older build** means the project, source revision or target changed. Rebuild to compare current bytes. A match covers the selected tile or record only. Use **Simulate** to check which branch the game would take. When values differ, check the selected state, owner and writes. The inspector never infers a result from an old export on disk.

A project with authored room ASM needs the desktop ASM source build. The headless service also excludes ROM expansion. Patch-only generation without a base ROM omits room data. Use desktop **Export IPS** to include compiled room edits. The exporter checks the entire project.

## Assistant and development

The read-only `explain_tile_build` tool returns the same comparison. For example, in Flyway use the following arguments.

```json
{"room_id":"9879","state_id":"state-2","x":20,"y":8,"layer":1}
```

Use `explain_room_build` for an ordered record. Set `resource` to `doors`, `plms`, `enemies` or `fx`. The optional `index` is zero-based and defaults to zero. To inspect the first outgoing connection from Landing Site, pass these arguments.

```json
{"room_id":"91F8","resource":"doors","index":0}
```

For both tools, omitting `state_id` chooses the default state. Use `get_room_state_graph` to find stable IDs. Source lines are one-based. The tool reports the zero-based built state index while the panel counts from one. Neither source contents nor local paths are included.

Run `python3 tools/context.py explain` for the inspector or `python3 tools/context.py arrival` for the simulator. The [private fixture instructions](../../parity/README.md) cover the clean ROM and pinned disassembly. With those configured, run the following checks from the repository root.

```sh
./gradlew :desktopApp:jvmTest --tests '*.TileBuildInspectionTest' --tests '*.RoomResourceInspectionTest' --tests '*.RoomArrivalPreviewTest'
./gradlew :desktopApp:asmBuildIntegrationTest --tests '*.LayoutBuildRoundTripTest' --tests '*.AsmBuildPipelineIntegrationTest.selector source conditions*' --tests '*.AsmBuildPipelineIntegrationTest.new rooms compile*'
```

The integration cases cover authored tables and relocated project rooms. The layout round trip changes one offscreen block through the Compose source editor, checks undo and redo, accepts symbol completion, saves, exports ROM and IPS, applies the IPS to a copy, decodes the result and reopens the project. It also checks a failed write during staging and a blocked IPS destination. Gameplay verification requires an emulator.
