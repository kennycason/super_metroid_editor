package com.supermetroid.editor.api

import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.asm.objectSourceTestRom
import com.supermetroid.editor.data.FxChange
import com.supermetroid.editor.data.DoorChange
import com.supermetroid.editor.data.RoomHeaderChange
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.ScrollChange
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.LZ5Compressor
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.SourceFxResource
import com.supermetroid.editor.rom.SourceEnemyGraphics
import com.supermetroid.editor.rom.SourceEnemyPopulation
import com.supermetroid.editor.rom.emptyDefaultFxEntry
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.ui.EditorState
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertContains
import kotlin.test.assertEquals
import java.io.File
import kotlin.io.path.createTempDirectory

class DesktopSmeditWorkspaceAccessTest {
    @Test
    fun `Ridley approval preserves explicitly requested fade colors`() {
        val editor = EditorState()
        val parser = RomParser(objectSourceTestRom())
        val access = DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { emptyList() }, { null })
        val controller = DesktopSmeditMutationController(editor, access, parser = { parser })
        val fadeId = "sprite:boss_ridley_body_fade"
        val fadeBefore = assertNotNull(access.palette(fadeId))
        val finalColorIndex = (fadeBefore.rowCount - 1) * fadeBefore.colorsPerRow

        fun edit(id: String, index: Int, color: String) = buildJsonObject {
            put("palette", id)
            put("changes", JsonArray(listOf(buildJsonObject {
                put("index", index)
                put("color", color)
            })))
        }
        val planned = controller.plan("set_palette_colors", buildJsonObject {
            put("palette_edits", JsonArray(listOf(
                edit("sprite:boss_ridley", 1, "#FF0000"),
                edit(fadeId, finalColorIndex, fadeBefore.colorsRgbHex[finalColorIndex]),
            )))
        })

        val plan = assertNotNull(planned.plan, planned.result.output.toString())
        controller.approve(plan.id)
        val fadeAfter = assertNotNull(access.palette(fadeId))
        assertEquals(fadeBefore.colorsBgr555, fadeAfter.colorsBgr555)
        assertTrue(fadeAfter.modified)
        controller.undo()
        assertTrue(editor.project.customGfx.spritePalettes.isEmpty())
    }

    @Test
    fun `music catalog exposes stable ids and bounded channel local note handles`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState()
        val access = DesktopSmeditWorkspaceAccess(
            editorState = editor,
            asmWorkspaceState = AsmWorkspaceState(),
            parser = { parser },
            roomInfos = { emptyList() },
            selectedRoom = { null },
        )

        val tracks = access.musicTracks()
        val title = tracks.single { it.id == "03:05" }
        assertTrue(title.noteCount > 0)
        assertTrue(title.activeChannels.isNotEmpty())
        val detail = access.musicTrack("03:05", channel = title.activeChannels.first(), 0, 80001, 1, 1)!!
        val selected = detail.channels.single()
        assertEquals(1, selected.notes.size)
        assertTrue(selected.notes.first().noteName.matches(Regex("[A-G](#)?[1-6]")))
        assertTrue(selected.notes.first().index >= 0)
        assertTrue(selected.notesTruncated || selected.noteCount == 1)

        val instrumentIndex = selected.notes.first().instrument
        editor.project.musicInstrumentNames[
            com.supermetroid.editor.data.MusicTrackEdit.key(0x03, instrumentIndex)
        ] = "API Lead"
        val bank = access.musicInstruments("03:05", setOf(instrumentIndex))!!
        val instrument = bank.instruments.single()
        assertEquals("API Lead", instrument.name)
        assertTrue(instrument.description.isNotBlank())
        assertTrue(instrument.trackUsage.any { it.trackId == "03:05" && it.usesInstrument })
        assertTrue(bank.availableSampleSources.any { it.sourceType == "sample" })
        assertTrue(bank.availableSampleSources.any { it.sourceType == "noise" })
        assertEquals(instrument.nativePitch, ((instrument.pitchAdj and 0xFF) shl 8) or (instrument.pitchAdj ushr 8))
    }

    @Test
    fun `room details expose every state and ordered effective FX records`() {
        val rom = objectSourceTestRom()
        fun word(pc: Int, value: Int) {
            rom[pc] = value.toByte()
            rom[pc + 1] = (value ushr 8).toByte()
        }
        word(0x7920A + 6, 0x8800)
        word(0x79300 + 6, 0x8800)
        SourceFxResource(
            "fixture",
            listOf(
                emptyDefaultFxEntry().copy(doorSelect = 0x9000, fxType = 4, liquidSurfaceStart = 0x120),
                emptyDefaultFxEntry().copy(fxType = 2, fxBitC = 2),
            ),
        ).bytes().copyInto(rom, 0x18800)
        val parser = RomParser(rom)
        val editor = EditorState()
        val edits = editor.project.getOrCreateRoom(0x91F8).also { it.ensureStateManifest(parser) }
        edits.states.last().fxChange = FxChange(paletteBlend = 0x20)
        val access = DesktopSmeditWorkspaceAccess(
            editorState = editor,
            asmWorkspaceState = AsmWorkspaceState(),
            parser = { parser },
            roomInfos = { listOf(RoomInfo("0x91F8", "landing-site", "Landing Site")) },
            selectedRoom = { null },
        )

        val room = access.room(0x91F8)!!

        assertEquals(2, room.states.size)
        assertTrue(room.states.first().conditionKind != "DEFAULT")
        assertTrue(room.states.last().defaultState)
        assertEquals(listOf("door_specific", "default"), room.states.last().fxEntries.map { it.selector })
        assertEquals(listOf("bg_animate"), room.states.last().fxEntries.last().liquidOptions)
        assertEquals(0x20, room.states.last().fxEntries.last().paletteBlend)
        val graph = access.roomStateGraph(0x91F8)!!
        assertEquals(listOf("state-1", "state-2"), graph.states.map { it.id })
        assertEquals("EVENT_SET", graph.states.first().condition?.kind)
        assertTrue(graph.states.last().defaultState)
        assertTrue(graph.sharedResources.any { it.kind == "placed_objects" && it.stateIds.size == 2 })
        val runtime = access.roomRuntime(0x91F8)!!
        assertEquals(listOf("state-1", "state-2"), runtime.states.map { it.id })
        assertEquals("EVENT_SET", runtime.states.first().selector?.condition?.kind)
        assertTrue(runtime.states.first().sharedResources.any { it.kind == "placed_objects" })
        assertEquals(room.states.last().fxEntries, runtime.states.last().details.fxEntries)
        assertEquals(runtime.problems.size, runtime.totalProblemCount)
    }

    @Test
    fun `documentation retrieval is useful and cannot escape the docs root`() {
        val access = DesktopSmeditWorkspaceAccess(
            editorState = EditorState(),
            asmWorkspaceState = AsmWorkspaceState(),
            parser = { null },
            roomInfos = { emptyList() },
            selectedRoom = { null },
        )

        val matches = access.searchDocs("state-sensitive room music", limit = 10)
        assertTrue(matches.any { it.path == "ai/semantic_safety.md" })

        assertTrue(access.searchDocs("FX", 5).any { "FX" in it.text })
        assertEquals("project/layer2_editing_test_notes.md", access.searchDocs("L2", 1).single().path)
        assertEquals("ai/semantic_safety.md", access.searchDocs("room runtime inspector", 1).single().path)
        val drafts = access.searchDocs("room draft previews", 1).single()
        assertEquals("ai/semantic_safety.md", drafts.path)
        val rules = assertNotNull(access.readDoc(drafts.path, drafts.line, 30)).text
        assertContains(rules, "one complete replacement")
        assertContains(rules, "AI undo history")
        assertEquals("project/explain_build.md", access.searchDocs("explain this build", 1).single().path)
        val guide = assertNotNull(access.readDoc("project/explain_build.md", 1, 100)).text
        assertTrue("explain_tile_build" in guide)
        assertTrue("explain_room_build" in guide)
        assertTrue("Show arrival on map" in guide)
        assertNull(access.readDoc("project/codebase_notes.md", 1, 10))
        val excerpt = access.readDoc("ai/semantic_safety.md", startLine = 1, maxLines = 40)
        assertTrue(excerpt?.text?.contains("State-sensitive room music") == true)
        assertNull(access.readDoc("../README.md", startLine = 1, maxLines = 20))
        assertNull(access.readDoc("/etc/passwd", startLine = 1, maxLines = 20))
    }

    @Test
    fun `project files expose hack notes while excluding payloads and traversal`() {
        val root = createTempDirectory("smedit-ai-project-").toFile()
        try {
            File(root, "README.md").writeText("# Test Hack\nBaby room must stay safe.\n")
            File(root, "notes.txt").writeText("Heat during escape is intentional.\n")
            File(root, "Test.smedit").writeText("{\"large\":\"payload\"}")
            File(root, "states").mkdirs()
            File(root, "states/slot_0.meta.json").writeText("{\"state\":true}")
            val editor = EditorState().also {
                it.initForProject(File(root, "Test.smedit"), SmEditProject(romPath = ""))
            }
            val access = DesktopSmeditWorkspaceAccess(
                editorState = editor,
                asmWorkspaceState = AsmWorkspaceState(),
                parser = { null },
                roomInfos = { emptyList() },
                selectedRoom = { null },
            )

            assertEquals(listOf("README.md", "notes.txt"), access.projectFiles().map { it.path })
            val match = access.searchProjectFiles("baby room", 10).single()
            assertEquals("README.md", match.path)
            assertEquals(2, match.line)
            assertTrue(access.readProjectFile("README.md", 1, 20)?.text?.contains("must stay safe") == true)
            assertNull(access.readProjectFile("Test.smedit", 1, 20))
            assertNull(access.readProjectFile("../README.md", 1, 20))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `project change inventory and validator use live semantic state`() {
        val parser = RomParser(objectSourceTestRom())
        val editor = EditorState()
        editor.project.getOrCreateRoom(0x91F8).roomHeaderChange = RoomHeaderChange(mapX = 4)
        val access = DesktopSmeditWorkspaceAccess(
            editorState = editor,
            asmWorkspaceState = AsmWorkspaceState(),
            parser = { parser },
            roomInfos = { listOf(RoomInfo("0x91F8", "landing-site", "Landing Site")) },
            selectedRoom = { null },
        )

        val changes = access.projectChanges()
        assertEquals(1, changes.categories.single { it.category == "edited_rooms" }.count)
        assertTrue(changes.categories.single { it.category == "edited_rooms" }.details.single().contains("Landing Site"))
        assertEquals(1, access.validateProject(100).roomCount)
    }

    @Test
    fun `palette and item catalogs expose boss colors and state aware room items`() {
        val parser = RomParser(objectSourceTestRom())
        val access = DesktopSmeditWorkspaceAccess(
            editorState = EditorState(),
            asmWorkspaceState = AsmWorkspaceState(),
            parser = { parser },
            roomInfos = { listOf(RoomInfo("0x91F8", "landing-site", "Landing Site")) },
            selectedRoom = { null },
        )

        val kraid = access.palette("sprite:boss_kraid_health_bg")
        assertEquals(160, kraid?.colorCount)
        assertEquals(160, kraid?.colorsBgr555?.size)
        assertTrue(kraid?.usage?.contains("indices 128–143") == true)
        assertTrue("sprite:boss_kraid_health_oam" in kraid?.relatedPaletteIds.orEmpty())
        assertTrue("tileset:26" in kraid?.relatedPaletteIds.orEmpty())
        val draygonHealth = access.palette("sprite:boss_draygon_health")
        assertEquals(32, draygonHealth?.colorCount)
        assertEquals(8, draygonHealth?.rowCount)
        assertEquals(4, draygonHealth?.colorsPerRow)
        assertTrue("tileset:28" in draygonHealth?.relatedPaletteIds.orEmpty())
        val draygonTileset = access.palettes().single { it.id == "tileset:28" }
        assertTrue("sprite:boss_draygon" in draygonTileset.relatedPaletteIds)
        val phantoon = access.palette("sprite:boss_phantoon_health")
        assertEquals(128, phantoon?.colorCount)
        assertEquals(128, phantoon?.colorsBgr555?.size)
        assertTrue(phantoon?.usage?.contains("indices 112–127") == true)
        assertEquals(listOf("sprite:boss_phantoon"), phantoon?.relatedPaletteIds)
        val ridley = access.palette("sprite:boss_ridley")
        assertEquals(16, ridley?.colorCount)
        assertEquals(
            setOf("sprite:boss_ridley_health", "sprite:boss_ridley_eye_fade", "sprite:boss_ridley_body_fade"),
            ridley?.relatedPaletteIds?.toSet(),
        )
        val ridleyHealth = access.palette("sprite:boss_ridley_health")
        assertEquals(3, ridleyHealth?.rowCount)
        assertEquals(14, ridleyHealth?.colorsPerRow)
        assertEquals(13, access.palette("sprite:boss_spore_spawn")?.rowCount)
        assertTrue(access.itemTypes().any { it.name == "Missile" && it.variant == "Visible" })
        val roomItems = access.roomItems(0x91F8)
        assertEquals(2, roomItems?.states?.size)
        assertEquals(32, roomItems?.widthBlocks)
        val roomObjects = access.roomObjects(0x91F8)
        assertEquals(2, roomObjects?.states?.size)
        val itemObject = roomObjects?.states?.first()?.objects?.single()
        assertEquals(0, itemObject?.index)
        assertEquals("item", itemObject?.category)
        assertFalse(itemObject?.genericEditable ?: true)
        assertEquals("edit_room_item", itemObject?.mutationTool)
    }

    @Test
    fun `enemy inspection exposes state local eight word handles and paired graphics`() {
        val actor = RomParser.EnemyEntry(0xD13F, 40, 56, 0x1234, 0x2800, 0x5678, 0x9ABC, 0xDEF0)
        val parser = RomParser(enemyInspectionRom(actor))
        val access = DesktopSmeditWorkspaceAccess(
            editorState = EditorState(),
            asmWorkspaceState = AsmWorkspaceState(),
            parser = { parser },
            roomInfos = { listOf(RoomInfo("0x91F8", "landing-site", "Landing Site")) },
            selectedRoom = { null },
        )

        val inspected = access.roomEnemies(0x91F8)!!

        assertEquals(2, inspected.states.size)
        assertEquals(1, inspected.states.first().killCount)
        val enemy = inspected.states.first().enemies.single()
        assertEquals(0, enemy.index)
        assertEquals(actor.id, enemy.enemyId)
        assertEquals(actor.extra3, enemy.extra3)
        val graphics = inspected.states.first().graphics.single()
        assertEquals(actor.id, graphics.enemyId)
        assertEquals(1, graphics.paletteOffset)
    }

    @Test
    fun `initial scroll inspection resolves every state and state local project overrides`() {
        val parser = RomParser(scrollInspectionRom())
        val editor = EditorState()
        val room = editor.project.getOrCreateRoom(0x91F8)
        room.ensureStateManifest(parser)
        room.states[1].scrollChanges += ScrollChange(0, 0, 0, 2)
        val access = DesktopSmeditWorkspaceAccess(
            editorState = editor,
            asmWorkspaceState = AsmWorkspaceState(),
            parser = { parser },
            roomInfos = { listOf(RoomInfo("0x91F8", "landing-site", "Landing Site")) },
            selectedRoom = { null },
        )

        val inspected = access.roomScrolls(0x91F8)!!

        assertEquals(2, inspected.widthScreens)
        assertEquals(2, inspected.heightScreens)
        assertEquals(2, inspected.states.size)
        assertEquals(listOf(1, 1, 0, 2), inspected.states[0].cells.map { it.value })
        assertEquals(listOf(2, 1, 2, 1), inspected.states[1].cells.map { it.value })
        assertEquals("Green", inspected.states[1].cells.first().valueName)
        assertTrue(inspected.states[0].resourceId != inspected.states[1].resourceId)
    }

    @Test
    fun `door inspection exposes exact effective fields and semantic components`() {
        val parser = RomParser(doorInspectionRom())
        val editor = EditorState()
        editor.project.getOrCreateRoom(0x91F8).doorChanges += DoorChange(
            doorIndex = 0,
            destRoomPtr = 0x91F8,
            bitflag = 0x0100,
            doorCapCode = 0x0101,
            screenX = 1,
            screenY = 0,
            distFromDoor = 0x9000,
            entryCode = 0,
        )
        val access = DesktopSmeditWorkspaceAccess(
            editorState = editor,
            asmWorkspaceState = AsmWorkspaceState(),
            parser = { parser },
            roomInfos = { listOf(RoomInfo("0x91F8", "landing-site", "Landing Site")) },
            selectedRoom = { null },
        )

        val inspected = access.roomDoors(0x91F8)!!
        val door = inspected.doors.single()

        assertFalse(inspected.sourceManaged)
        assertEquals(0x9000, door.doorDefPointer)
        assertEquals("0x91F8", door.destinationRoomId)
        assertEquals("Left", door.directionName)
        assertEquals(1, door.screenX)
        assertEquals(0x9000, door.distanceFromDoor)
        assertTrue(door.editable)
    }

    @Test
    fun `tile inspection decodes effective metatile palette colors and searchable coordinates`() {
        val parser = RomParser(tileInspectionRom())
        val editor = EditorState()
        val overridePalette = ByteArray(256)
        val greenOffset = (1 * 16 + 1) * 2
        overridePalette[greenOffset] = 0xE0.toByte()
        overridePalette[greenOffset + 1] = 0x03
        editor.project.customGfx.palettes[TileGraphics.KRAID_TILESET.toString()] =
            java.util.Base64.getEncoder().encodeToString(overridePalette)
        val access = DesktopSmeditWorkspaceAccess(
            editorState = editor,
            asmWorkspaceState = AsmWorkspaceState(),
            parser = { parser },
            roomInfos = { listOf(RoomInfo("0x91F8", "landing-site", "Landing Site")) },
            selectedRoom = { null },
        )

        val inspected = access.roomTiles(
            0x91F8,
            stateId = null,
            coordinates = listOf(SmeditRoomTileCoordinate(2, 3, pixelX = 4, pixelY = 5)),
        )!!
        val tile = inspected.tiles.single()
        assertEquals("state-2", inspected.stateId)
        assertEquals(0x8003, tile.blockWord)
        assertEquals(8, tile.blockType)
        assertEquals(3, tile.metatileId)
        assertEquals(listOf(1), tile.metatile.subtiles.first().usedColorIndices)
        assertEquals(1, tile.metatile.subtiles.first().paletteRow)
        assertEquals(0x03E0, tile.sampledPixel?.color?.bgr555)
        assertEquals("#00FF00", tile.sampledPixel?.color?.rgbHex)

        val found = access.findRoomTiles(
            roomId = 0x91F8,
            stateId = "state-1",
            layer = 1,
            metatileIds = emptySet(),
            paletteRows = setOf(1),
            colorIndices = setOf(1),
            colorsBgr555 = setOf(0x03E0),
            blockTypes = setOf(8),
            btsValues = setOf(0),
            limit = 3,
        )!!
        assertEquals(256, found.totalMatches)
        assertEquals(3, found.matches.size)
        assertTrue(found.truncated)
        assertEquals(listOf(17), found.matches.first().usedPaletteIndices)

        val definition = access.tilesetMetatile(TileGraphics.KRAID_TILESET, 3)!!
        assertEquals("Tileset-local variable metatile table", definition.tableSource)
        assertEquals(0x03E0, definition.subtiles.first().usedColors.single().bgr555)
    }

    private fun tileInspectionRom(): ByteArray = objectSourceTestRom().also { rom ->
        val roomHeader = 0x791F8
        rom[roomHeader + 4] = 1
        rom[roomHeader + 5] = 1
        val tileset = TileGraphics.KRAID_TILESET
        fun long(pc: Int, value: Int) {
            rom[pc] = value.toByte()
            rom[pc + 1] = (value ushr 8).toByte()
            rom[pc + 2] = (value ushr 16).toByte()
        }
        long(0x7920A, 0xA08000)
        long(0x79300, 0xA08000)
        rom[0x7920A + 3] = tileset.toByte()
        rom[0x79300 + 3] = tileset.toByte()

        val level = ByteArray(2 + 16 * 16 * 3)
        level[0] = 0x00
        level[1] = 0x02
        repeat(16 * 16) { index ->
            val offset = 2 + index * 2
            level[offset] = 0x03
            level[offset + 1] = 0x80.toByte()
        }
        LZ5Compressor.compress(level).copyInto(rom, 0x100000)

        val table = ByteArray(TileGraphics.METATILE_COUNT * 8)
        repeat(4) { quadrant ->
            val offset = 3 * 8 + quadrant * 2
            table[offset] = 0x01
            table[offset + 1] = 0x04
        }
        LZ5Compressor.compress(table).copyInto(rom, 0x108000)

        val graphics = ByteArray(TileGraphics.TOTAL_TILES * TileGraphics.BYTES_PER_TILE)
        repeat(8) { y -> graphics[TileGraphics.BYTES_PER_TILE + y * 2] = 0xFF.toByte() }
        LZ5Compressor.compress(graphics).copyInto(rom, 0x110000)

        val palette = ByteArray(256)
        val redOffset = (1 * 16 + 1) * 2
        palette[redOffset] = 0x1F
        LZ5Compressor.compress(palette).copyInto(rom, 0x118000)

        val entry = 0x7E6A2 + tileset * 9
        long(entry, 0xA18000)
        long(entry + 3, 0xA28000)
        long(entry + 6, 0xA38000)
    }

    private fun enemyInspectionRom(actor: RomParser.EnemyEntry): ByteArray = objectSourceTestRom().also { rom ->
        fun word(pc: Int, value: Int) {
            rom[pc] = value.toByte()
            rom[pc + 1] = (value ushr 8).toByte()
        }
        for (stateDataPc in listOf(0x791F8 + 18, 0x79300)) {
            word(stateDataPc + 8, 0x8800)
            word(stateDataPc + 10, 0x8800)
        }
        SourceEnemyPopulation("test population", listOf(actor), 1).bytes().copyInto(rom, 0x108800)
        SourceEnemyGraphics("test graphics", listOf(RomParser.EnemyGfxEntry(actor.id, 1))).bytes()
            .copyInto(rom, 0x1A0800)
        val speciesPc = 0x100000 + (actor.id and 0x7FFF)
        word(speciesPc, 32)
        rom[speciesPc + 12] = 0xA2.toByte()
        word(speciesPc + 54, actor.id)
        rom[speciesPc + 56] = 0xAD.toByte()
    }

    private fun scrollInspectionRom(): ByteArray = objectSourceTestRom().also { rom ->
        fun word(pc: Int, value: Int) {
            rom[pc] = value.toByte()
            rom[pc + 1] = (value ushr 8).toByte()
        }
        word(0x791F8 + 18 + 14, 0x8800)
        word(0x79300 + 14, 0x8810)
        byteArrayOf(0, 1, 2, 1).copyInto(rom, 0x78800)
        byteArrayOf(1, 1, 0, 2).copyInto(rom, 0x78810)
    }

    private fun doorInspectionRom(): ByteArray = objectSourceTestRom().also { rom ->
        fun word(pc: Int, value: Int) {
            rom[pc] = value.toByte()
            rom[pc + 1] = (value ushr 8).toByte()
        }
        word(0x791F8 + 9, 0x8800)
        word(0x78800, 0x9000)
        word(0x78802, 0)
        val door = 0x19000
        word(door, 0x91F8)
        word(door + 2, 0)
        word(door + 4, 0x0101)
        rom[door + 6] = 0
        rom[door + 7] = 0
        word(door + 8, 0x8000)
        word(door + 10, 0)
    }
}
