# Explain this build

Use **Rooms → Room Info → Explain this build** when a layout edit looks different after export. Choose a room state, select a tile on the map or enter its zero-based block coordinates, then choose Layer 1 or embedded Layer 2. The inspector follows the end of a map selection. It starts with the most recent shared layout edit when available, otherwise block (0, 0).

**Show tile** centers and briefly outlines the block without changing your selection. For a valid ASM layout, the file link opens the declaration line for the block word. **Open layout** opens the layout editor when available. Expanding the inspector alone never adopts source, saves, builds or changes undo history.

## Read the comparison

| Field | What it tells you |
|---|---|
| Owner and shared states | Native data, visual project edits or an ASM layout supplies the working resource. The listed state IDs reference that layout. Check these before deciding whether to fork a shared edit. |
| Working | The block word and, on Layer 1, the BTS byte after visual edits or decoding the current ASM buffer. Invalid source remains unavailable. Library backgrounds have no embedded Layer 2 tile. |
| Saved | The same stable state and coordinates in the saved project and its source override. A missing, changed or unreadable project or state can leave this blank. Unsaved indicators cover the project or the ASM file, so another edit can set them even when this tile agrees. |
| Built | The block decoded from the most recent desktop preview or export in this project session. Export IPS compares against the ROM used to produce the patch. A failed build replaces previous evidence. Reopening a project clears it. |
| Placement | The built room, state position, SNES address and headerless PC offset of the **compressed layout stream**. Individual tiles have no fixed offset in that stream. Writers are recorded ranges overlapping the stream. Unmodified native bytes can have no recorded writer. |

**Older build** means the project, source revision or target changed. Rebuild to compare current bytes. **Matches build** covers this tile only. It says nothing about which state the game takes at runtime. **Values differ** calls for checking the selected state, layout owner and writes. No result is inferred from an old export on disk.

A project with authored ASM layouts needs the desktop ASM source build. The headless service also excludes ROM expansion. Patch-only generation without a base ROM omits room layouts. Use desktop **Export IPS** to include compiled layouts. These notes cover layout support. The exporter still checks the entire project.

## Assistant and development

The read-only `explain_tile_build` tool returns the same comparison. For example, in Flyway use the following arguments.

```json
{"room_id":"9879","state_id":"state-2","x":20,"y":8,"layer":1}
```

Omitting `state_id` chooses the default state. Use `get_room_state_graph` to find stable IDs. Source lines are one-based. The tool reports the zero-based built state index while the panel counts from one. Neither source contents nor local paths are included.

For the code path run `python3 tools/context.py explain`. The [private fixture instructions](../../parity/README.md) cover the clean ROM and pinned disassembly. With those configured, run the following checks from the repository root.

```sh
./gradlew :desktopApp:jvmTest --tests '*.TileBuildInspectionTest' --tests '*.LayoutBuildRoundTripTest'
```

The round trip changes one offscreen block through the Compose source editor, checks undo and redo, accepts symbol completion, saves, exports ROM and IPS, applies the IPS to a copy, decodes the result and reopens the project. It also checks a failed write during staging and a blocked IPS destination. Gameplay verification requires an emulator.
