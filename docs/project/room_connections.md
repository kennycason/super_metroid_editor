# Room connections and routes

In **Rooms**, select **Routing** in the lower-left pane. The tabs are ordered
**Info · Tileset · Patterns · Routing**, followed by **Generate** when
experimental features are enabled. The browser starts at the selected room and
shows its incoming and outgoing door-list connections. Click a linked room to
explore it locally. **Open** selects that room in the editor; browsing alone
leaves the canvas, undo history and project untouched.

**Settings → General → Enable experimental features** controls the unfinished
Generate tab. It is an app-wide preference, stored as `experimentalEnabled`,
and defaults to false. Turning it off while Generate is selected returns to
Info. Saved tab preferences use stable names, so existing selections survive
the reorder. New settings start on Info.
At narrow widths or larger text sizes the tab strip scrolls horizontally and
keeps the selected tab in view.

Use **From** or **To** to search by room name, area or hexadecimal ID. Choosing
a destination finds the fewest known directed door transitions. **Swap** checks
the opposite journey. **Clear route** returns to ordinary browsing. **Refresh**
captures the latest project and ASM draft while retaining the chosen rooms.
The view also refreshes when room edits or source drafts change. Routing
choices and scrolling survive tab switches. Selecting another room in the
editor updates **From**; switching projects clears the old destination.

## Place a complete door

1. In **Rooms**, select Layer 1 and click the blue door icon after Export. Click a door in
   the row for its cap color and the column for the edge Samus leaves through.
   Hover over a door to see what opens it.
2. Move over the map. The preview uses the room’s tileset and snaps to the
   chosen edge of each 16 × 16 screen. Click to hold it there and open the
   link dialog. **Cancel** returns to the preview without changing the room.
3. Search for the destination room and choose a centered opening on its
   opposite edge. The menu shows where each opening currently leads back.
4. Click **Link door** to place the frame, shootable cap and outgoing connection.
   Choose the layout scope if prompted. **Undo** removes them together.

Choose **Leave unlinked** to place just the frame and cap. **Shift-click**
on the map skips the dialog and leaves the door unlinked.

To plan the link before placement, open the blue door menu and choose **Choose destination first…**.
Pick the edge, cap and destination, click **Apply**, then click the map.
During placement, **Configure** revises the draft. **Esc** or a right-click
cancels it. Your ordinary tile clipboard stays available.

If the door wizard covers part of the room, drag the title bar of either
**Add door** or **Link door** to move it without losing your selections.

An unlinked door has a solid outer wall, so it takes no connection slot and
blocks passage even if you shoot the cap. With **Select**, click any tile in
the intact frame to link it. Shift-click keeps ordinary tile selection.
Linking changes the four outer blocks together and keeps the existing cap.
The wizard also offers these frames as destinations for one-way trips.

Side doors replace a 2 × 4 rectangle. Ceiling and floor doors replace 4 × 3.
A red cross marks an occupied spot. Make sure Samus has a clear approach.
If the destination is an unlinked frame in another room, check **Set up the
return link** before clicking **Link door**. Once the first edit succeeds,
the editor opens the other room with the source doorway preselected. Review
it and click **Link return door**. Each room has its own undo step. Canceling
the second dialog leaves the first link one-way. Existing exits keep their
connections. Right-click a linked doorway to edit it in Tile Meta.

**Ctrl-click** (**Cmd-click** on macOS) a doorway tile or its cap to follow the link.
The canvas keeps your zoom for this visit and centers the arrival screen
where space permits. At high zoom it follows the cap. Over the Rooms canvas,
the mouse Back and Forward buttons undo and redo. Hold **Shift** to move
through visited rooms or **Alt** to cycle tools.

Blue doors use the built-in shootable tiles. Colored locks reset on room entry
so they do not share another door’s saved unlock flag. Set grey door conditions
in Tile Meta. Rooms with 16 connections, reserved elevator slots or incompatible
graphics cannot accept a standard door through the wizard.

## What a connection proves

This is a snapshot of the current door lists, including unsaved visual edits,
new project rooms and valid managed ASM drafts. It is not built-ROM evidence or
a gameplay solver. It does not evaluate terrain, opening BTS blocks, room-state
selectors, item/boss/event requirements, closing caps, custom arrival routines
or custom code that redirects travel. An elevator DoorDef can be listed, but
engine elevator-routing placeholders are omitted and never treated as rooms.

Each row names the source's connection number (one-based in the UI), travel
direction and destination screen (zero-based). Several connections between the
same two rooms remain separate. **No reverse room link** is informational:
one-way and disconnected content are allowed. Conversely, a reverse room link
does not prove that two doors use matching openings or can be traversed freely.

Unreadable room headers, unavailable/invalid managed door sources and unknown
destinations make the graph incomplete. Last-good source previews are not used
as current route evidence. Affected links are omitted and explained. A missing
route then means no route was found in the readable links; missing data might
hide one. A found route always uses the fewest known transitions, but missing
links could hide a shorter journey. Neither case changes export validation.
Native lists extending past the editor's supported 16 slots are explicitly
marked incomplete instead of silently claiming every connection was scanned.

## AI inspection

`inspect_room_connections` provides the same graph without changing selection,
adopting source, writing files or starting a build. For example:

```json
{"room_id":"91F8","destination_room_id":"92FD","limit":30}
```

Omit `destination_room_id` for local connections only. Results report total
room/connection counts, `graphComplete`, incoming/outgoing counts, bounded
connection lists, missing-data explanations and an optional route. The limit
is 1–100 (default 30), independently applied to incoming, outgoing, route and
problem lists. Each list has a truncation flag. Route search uses the whole
snapshot before truncation; `stepCount` reports its full length. A route's
status is `found`, `not_found` or `incomplete`. Same-room routes are `found`
with zero steps. A request outside the catalog returns an unavailable error.

IDs, door indices and source identities are inspection evidence. Before editing
a door, call `list_room_doors` again and copy its complete compare-and-set
handle. An index from a route is not an edit authorization. Never describe a
topological route as a verified playable path.

## Implementation and verification

- `RoomConnectionGraph` owns directed edges, reverse-room-link lookup and
  deterministic breadth-first search. Parallel connections retain native slot
  order; the lowest slot wins equivalent route ties.
- `EditorState.captureRoomConnections` captures effective native/visual and
  managed-source doors without creating room-state manifests. Native elevator
  placeholders still occupy their original indices.
- `RoomConnectionsPanel` and `inspect_room_connections` use this shared model.

Focused checks:

```sh
./gradlew :shared:jvmTest --tests '*.RoomConnectionsTest'
./gradlew :desktopApp:jvmTest --tests '*.RoomConnectionSnapshotTest' --tests '*.RoomConnectionsPanelTest' --tests '*.SmeditToolRegistryTest' --tests '*.AsmDoorSourceTest' --tests '*.RoomListViewTest'
python3 tools/context.py connections
```

The vanilla catalog test needs `SMEDIT_TEST_ROM`. Synthetic graph, source and
rendered UI tests cover direction, route ties, cycles, parallel links,
truncation, invalid-source handling and browsing without canvas changes.
These checks do not exercise in-game traversal.
