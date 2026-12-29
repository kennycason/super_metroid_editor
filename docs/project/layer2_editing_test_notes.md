# Layer 2 (L2) editing test notes

Use these checks for room tiles and Library BG programs.

## Scope

- **L2 (BG)** edits the visual tiles stored after `[L1][BTS]` in a room layout, including layouts with parallax motion.
- **L2 (Library BG)** loads a bank-`$8F` program. The picker lists reusable, editable programs by source room. Door-dependent programs support preview in their original rooms.

## Manual Checks

1. Open an embedded Layer 2 room such as Bat Cave (`0xB07A`), Hopper Energy Tank Room (`0xA15B`), or parallax-enabled Dachora Room (`0x9CB3`).
2. Confirm the map toolbar shows **L1 (Terrain)** and **L2 (BG)**. Rooms with a library program also show **L2 (Library BG)**.
3. Select **L2 (BG)**, choose a metatile from the tileset, and paint onto the map.
4. Confirm the visible Layer 2 background updates immediately and Layer 1 collision/block metadata does not change.
5. Use erase on Layer 2 and confirm only the background tile is cleared.
6. Use fill on a small matching Layer 2 region and confirm it fills by background tile, not by Layer 1 collision.
7. Use sample on a Layer 2 tile and confirm the brush picks that background metatile and its H/V flip state.
8. Undo and redo the paint/fill/erase operations.
9. Save the project, reload the same room, and confirm Layer 2 edits replay.
10. Export a ROM and quickly verify the edited room still loads.
11. Create a room with the two background choices enabled independently. Open **Info** to add or remove room tiles and assign or clear its Library BG.
12. In each editable background, toggle **L1 outline**. Check that the guide lines up with foreground walls and slopes at several zoom levels.
13. Select flipped tiles, press **Ctrl+C** (**Cmd+C** on macOS), then paint two copies. Undo each stroke separately. Use **Ctrl+V** or **Cmd+V** for a single placement.
14. On embedded L2, select a rectangle and save it with **Ctrl+P** or **Cmd+P**. Check that its pattern captures only the background art and flips.

## Follow-Ups
- Add a dedicated editor for library-background command programs (`bgDataPtr != 0`).
- Let the map preview choose the incoming door for door-dependent transfers.
