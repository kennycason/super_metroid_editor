# Metatile Composer Test Notes

Use these checks after opening a known-good Super Metroid ROM and a normal `.smedit` project.

The Tilesets viewport uses the room canvas navigation controls: middle-button drag pans both axes,
the wheel/trackpad scrolls, Shift+wheel pans horizontally, and Ctrl/Cmd+wheel zooms around the pointer.
Left-click selects a tile and right-click opens its copy/paste menu.

## Copying a tile

1. Select a 16×16 tile and use **Ctrl/Cmd+C**, or right-click it and choose **Copy tile**.
2. Select an area tile or, for a CRE source, an empty CRE slot. Use **Ctrl/Cmd+V** or right-click the destination and choose **Paste tile**.
3. Confirm the destination preserves all four quadrants' palettes, flips and priority, plus the source's effective block type and BTS painting defaults.
4. Open Pixels on the copy and paint. Confirm the original tile remains unchanged.
5. Use Ctrl/Cmd+Z and Shift+Ctrl/Cmd+Z on the grid, or **Undo paste / Redo paste** in its context menu. A later graphics edit blocks a stale paste undo.
6. Save and reopen, then export and inspect the resulting tileset graphics and metatile table.

An independent area paste gives each quadrant its own 8×8 slot in the standard tileset's reserved `$240..27F` area.
Only unreferenced, blank slots or slots exclusively owned by the destination can be reused.
Palette assignments travel with a tile. The tileset's color values remain shared.

### Pasting into CRE

Copy the blue switch **#219** and paste into an X placeholder such as **#224** on a standard tileset.
Verify the copy appears in other tilesets that load CRE. Painting defaults apply to the selected tileset.
If the selected square is occupied, reserved for runtime pickups (`$8E..95`) or room air (`$FF`),
SMEDIT offers another placeholder. Cancel leaves the grid and undo history unchanged.

The standard game has four spare static 8×8 graphics (`$28D`, `$29D`, `$2E6`, `$2E7`), enough for
one independent 16×16 CRE copy. They must retain their original pixels and be unused across the
common and area tables. Beam Ammo uses all four and reserves metatiles `$F0..F3` for its refill station.
If independent pixels are unavailable, **Paste with shared pixels** copies the four references.
Changing flips, palette rows or priority in **Compose** then affects just the new definition.
Painting shared pixels changes every tile using them. For another independent copy, paste into an area tile.

ASM-owned graphics and table assets are both preflighted for shape, sharing conflicts and compressed capacity
before either is saved. Assets that need relocation must first be moved to checked project space.

## Floating pixel editor

1. Select a tile and open **Pixels**. Confirm the tileset remains visible and its selection has only a border.
2. Drag the editor's title bar. Scroll or zoom the tileset beneath it to see the selected artwork in context.
3. Paint, erase, fill, undo and redo; confirm the tileset previews those draft pixels live.
4. Open **?** for shortcuts. The color editor stays closed until a palette swatch is clicked.
5. Edit a swatch using HSV or RGB. **Apply** in the color popup stages that color; **Cancel** restores it.
6. **Save tile edits** (the save icon) commits the draft to the project. Escape or the title-bar **X** restores any pixels and colors changed since the last save of tile edits.
7. Confirm the pixel-editor stroke history survives opening the color picker and remounting the left sidebar.
8. Change the available window size and confirm the floating editor remains within the page.
9. Save a pixel-only change on a copied tile, then return to Rooms without changing the selected room. Confirm both the room canvas and its tileset picker show the saved artwork immediately; the original tile retains its pixels.
10. Use **P/B** (or **D**) for pencil, **E** for eraser, **F/G** for fill and **I** for eyedropper. Confirm these work after using the toolbar, dismissing **?**, applying/canceling a color, and dragging the window after interacting with another panel. Ctrl/Cmd combinations should not switch tools.

### Selecting and copying pixels

1. In **Tiles → Pixels** or **Edit Tile Pixels** in a room, press **S** or **Q** and drag a rectangle in either direction. Check the white dashed outline and dimensions. **Ctrl/Cmd+A** selects all 16×16 pixels.
2. Use **Copy pixels** (**Ctrl/Cmd+C**) or **Cut pixels** (**Ctrl/Cmd+X**). Cut and Delete clear the area to transparent index zero. Undo should restore the entire area in one step.
3. Close the window and open another tile in the same project. The pixel clipboard should still work and leave any copied whole tile alone. Click a destination with Select, then press **Ctrl/Cmd+V**. Confirm the cyan preview uses the destination palette and includes transparent pixels.
4. Drag the preview or nudge it with the arrow keys. Test partial placement at the edges, flipped room tiles and a paste across four quadrants. If shared graphics would require two different values for the same pixel, move the preview or copy a smaller area.
5. **Esc** cancels a preview. **Place** or **Enter** commits it to the draft as one undoable edit. **Save tile edits** in Tiles or **Apply** in Rooms also accepts a pending placement. Confirm changes persist after reopening and that the room layout and tile composition are unchanged.

## Basic Composer Flow

1. Open the Tilesets view.
2. Select tileset `0`.
3. Click metatile `0x100` or any other visible non-CRE area metatile.
4. Click `Compose`.
5. Select each quadrant (`TL`, `TR`, `BL`, `BR`) and change one field at a time:
   - tile number
   - palette row
   - priority
   - H Flip
   - V Flip
6. Confirm the large composer preview updates immediately as fields change.
7. Use `Pick` to open the visual 8x8 tile picker, choose a different tile, and confirm the preview updates immediately.
8. Change the palette row and confirm the picker redraws tiles using that same palette.
9. Use the picker filters (`All`, `Area 000-27F`, `CRE 280-3FF`) and confirm selected tile labels match the source.
10. Click `Apply`.
11. Confirm the full tileset grid and toolbar preview update after Apply.
12. Close the composer and confirm the toolbar preview stays in sync.

## Project Save / Reload

1. Save the project.
2. Close and reopen SMEDIT.
3. Reopen the same project and ROM.
4. Open the same tileset/metatile.
5. Confirm the changed subtile words and rendered preview are still present.
6. Confirm the Revert menu shows `Revert Area Metatiles` as enabled.

## Shared CRE Table

1. Select a low-index CRE metatile, such as `0x000` on a normal non-Kraid tileset.
2. Change one quadrant in `Compose` and click `Apply`.
3. Switch to another tileset.
4. Confirm the same CRE metatile reflects the shared-table change there too.
5. Use `Revert Common Metatiles (CRE)` and confirm it returns to ROM defaults.
6. Pick an Area tile while editing a shared CRE metatile and confirm the warning appears.
7. Open Kraid tileset `27` and confirm the picker labels all tiles as Area/no-CRE rather than showing a usable CRE range.

## ROM Export

1. Make one small area-metatile change and export the ROM.
2. Watch the export log for either an in-place write or a safe relocation.
3. Reopen the exported ROM and confirm the metatile change is present.
4. Make one small CRE-metatile change and export the ROM.
5. Watch the export log for `Patched CRE metatile table in-place`.
6. Reopen the exported ROM and confirm the CRE change is present.
7. Make an area-metatile edit whose compressed data is larger than the original
   allocation. Confirm export reports a relocation, updates that tileset's U24
   pointer, and the exported table round-trips exactly.
8. Test two tileset entries that share a metatile-table pointer. Edit only one
   and confirm copy-on-write gives it a new pointer while the other tileset and
   the old compressed source remain unchanged.

## Known Limit

Variable per-tileset graphics, metatile tables, and palettes can relocate through
their U24 tileset-table fields, including copy-on-write for shared pointers.
Shared CRE graphics and CRE metatile data still use fixed engine references; an
oversized CRE payload blocks export instead of being skipped or placed at an
unproven address. Safe CRE relocation remains open until every engine reference
is patched and emulator-tested.
