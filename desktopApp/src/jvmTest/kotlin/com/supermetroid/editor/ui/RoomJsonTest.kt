package com.supermetroid.editor.ui

import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import java.util.Base64
import kotlin.test.*

class RoomJsonTest {
    private val bytes = ByteArray(2 + 3 * 256).also { it[1] = 2 }
    private val example = RoomExportData(roomId = "9000", roomName = "Demo", width = 1, height = 1,
        area = 0, tileset = 0, levelDataBase64 = Base64.getEncoder().encodeToString(bytes), scrollData = listOf(1))

    @Test
    fun `version is explicit and additive minors and old exports remain readable`() {
        val text = RoomJson.encode(example)
        val field = """"version": "1.0","""
        assertTrue(field in text)
        for (replacement in listOf("", """"version": 1,""")) assertEquals(example, RoomJson.decode(text.replace(field, replacement)))
        val future = text.replace(field, """"version": "1.17", "extra": {"nested": true},""")
        assertEquals(example.copy(version = "1.17"), RoomJson.decode(future))
        for (version in listOf("0.9", "2.0", "1.bad", "1.0.0"))
            assertFailsWith<IllegalArgumentException> { RoomJson.decode(text.replace("1.0", version)) }
        for (bad in listOf(example.copy(scrollData = listOf(5)), example.copy(width = 3),
                example.copy(levelDataBase64 = "AA=="), example.copy(levelDataBase64 = "!!")))
            assertFailsWith<IllegalArgumentException> { RoomJson.decode(RoomJson.encode(bad)) }
    }

    @Test
    fun `oversized room imports are rejected before decoding the layout`() {
        for ((w, h) in listOf(16 to 1, 1 to 16, 13 to 4)) {
            val problem = assertFails { RoomJson.validateLayout(example.copy(width = w, height = h)) }
            assertTrue(problem.message.orEmpty().contains("Room size"))
        }
    }

    @Test
    fun `legacy layout keeps graphics but removes door collision and dependencies`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        bytes[3] = 0x92.toByte()
        bytes[2 + 512] = 3
        val data = example.copy(levelDataBase64 = Base64.getEncoder().encodeToString(bytes),
            doors = listOf(DoorExport("91F8")), enemies = listOf(EnemyExport("FFFF", 0, 0)))
        val seed = editor.importSeed(data, parser, true)
        val clean = Base64.getDecoder().decode(seed.state.levelDataBase64)
        assertEquals(2, clean[3].toInt())
        assertEquals(0, clean[514].toInt())
        assertTrue(seed.doors.isEmpty() && seed.state.enemies.isEmpty())
        assertFails { editor.importSeed(data, parser, false) }
        assertFails { editor.importSeed(example, parser, false) }
    }

    @Test
    fun `effective project layout round trips both layers and survives project reopen`() {
        val base = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val original = editor.createNewRoom(NewRoomCreationRequest("Example", false, area = 0,
            mapX = 4, mapY = 4, width = 1, height = 1, tileset = 6), base)
        val parser = editor.prepareWorkspaceParser(base)
        val id = original.previewRoomId
        editor.loadRoom(id, parser, requireNotNull(parser.readRoomHeader(id)))
        editor.applyBulkEdits("Both", listOf(TileEdit(0, 0, editor.readBlockWord(0, 0), 0x8112),
            TileEdit(0, 0, 0, 0x42, layer = TILE_EDIT_LAYER_2)))
        val gate = RomParser.PlmEntry(0xC82A, 5, 4, 0x8000)
        val plate = ShotSwitch.create(8, 3, gate, trigger = ShotSwitch.Trigger.PRESSURE,
            options = SwitchOptions(0x486, toggle = true, halfHeight = true))
        editor.addPlm(gate.id, gate.x, gate.y, gate.param)
        editor.addPlm(plate.id, plate.x, plate.y, plate.param, switchOptions = plate.switchOptions)
        assertTrue(plate in editor.workingPlms, editor.statusMessage)
        val data = RoomJson.decode(editor.exportRoomToJson(id, parser))
        assertEquals(plate.switchOptions, data.plms.single { it.id == plate.id.toString(16).uppercase() }.switchOptions)
        val (x, y) = requireNotNull(editor.suggestRoomPosition(parser, 0, 1, 1))
        val request = NewRoomCreationRequest("Imported", false, area = 0, mapX = x, mapY = y, width = 1,
            height = 1, tileset = 6, imported = data)
        val before = SmEditProjectFormat.encode(editor.project.copy(romPath = "base.smc"))
        for (bad in listOf(data.copy(baseRomSha256 = "wrong"), data.copy(setupAsmPtr = 1234),
                data.copy(doors = listOf(DoorExport("91F8", projectDestinationId = "missing"))))) {
            assertFails { editor.createNewRoomWorkspace(request.copy(imported = bad), parser) }
            assertEquals(before, SmEditProjectFormat.encode(editor.project.copy(romPath = "base.smc")))
        }
        val (copy, _) = editor.createNewRoomWorkspace(request, parser)
        assertNotEquals(original.id, copy.id)
        val reloaded = SmEditProjectFormat.decode(SmEditProjectFormat.encode(editor.project.copy(romPath = "base.smc")))
        val rom = base.copyRomData()
        val built = RomParser(rom)
        val result = ProjectRoomExporter(reloaded, built, rom).exportRooms()
        val header = requireNotNull(built.readRoomHeader(result.newRoomIds.getValue(copy.id)))
        assertTrue(plate in built.parsePlmSet(header.plmSetPtr))
        val layout = built.decompressLZ2(header.levelDataPtr)
        assertEquals(0x8112, levelWordAt(layout, 0, 0, 1, 16, 16))
        assertEquals(0x42, levelWordAt(layout, 0, 0, 2, 16, 16))
    }

    @Test
    fun `Double Chamber imports visible blocks with BTS and Layer 2 after the padded native allocation`() {
        val editor = EditorState().apply { testMode = true }
        val parser = editor.prepareWorkspaceParser(TestRomHelper.requireRomParser())
        val id = 0xADAD
        val header = requireNotNull(parser.readRoomHeader(id))
        editor.loadRoom(id, parser, header)
        val data = RoomJson.decode(editor.exportRoomToJson(id, parser))
        val native = parser.decompressLZ2(header.levelDataPtr)
        val legacy = data.copy(levelDataBase64 = Base64.getEncoder().encodeToString(native))
        val compact = RoomJson.validateLayout(data)
        assertContentEquals(compact, RoomJson.validateLayout(legacy))
        assertEquals(0x03C1, levelWordAt(compact, 0, 0, 2, 64, 32))
        assertEquals(0x03C0, levelWordAt(compact, 42, 2, 2, 64, 32))
        assertContentEquals(native.copyOfRange(0x1802, 0x2002), compact.copyOfRange(0x1002, 0x1802))
    }

    @Test
    fun `imported custom rewards preview on a clean base and only compile with a valid installed pickup`() {
        val base = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val parser = editor.prepareWorkspaceParser(base)
        val hyper = RomParser.PlmEntry(0xF300, 8, 3, 0x101)
        val patch = PatchRepository.loadBundledPatches().single { it.id == "bundled_hyper_beam_item" }
        editor.project.patches += patch
        patch.enabled = true
        val button = ShotSwitch.create(4, 6, hyper, custom = editor.switchPickups())
        val data = example.copy(baseRomSha256 = bytesSha256(base.getRomData()),
            plms = listOf(button, hyper).map { PlmExport(it.id.toString(16), it.x, it.y, it.param) })
        patch.enabled = false
        assertFailsWith<IllegalArgumentException> { editor.importSeed(data, parser, false) }
        patch.enabled = true
        val (room, preview) = editor.createNewRoomWorkspace(NewRoomCreationRequest("Reward", false, area = 0,
            mapX = 4, mapY = 4, width = 1, height = 1, tileset = 0, imported = data), parser)
        val previewHeader = requireNotNull(preview.readRoomHeader(room.previewRoomId))
        assertEquals(listOf(button, hyper), preview.parsePlmSet(previewHeader.plmSetPtr))
        val bytes = base.copyRomData()
        val missing = assertFails { ProjectRoomExporter(editor.project, RomParser(bytes), bytes).exportRooms() }
        assertContains(missing.message.orEmpty(), "Cannot reveal Hyper Beam")
        val staged = base.copyRomData()
        for (write in PatchPickups.writes(patch)) write.bytes.map(Int::toByte).toByteArray().copyInto(staged, write.offset.toInt())
        val output = RomParser(staged)
        val builtId = ProjectRoomExporter(editor.project, output, staged).exportRooms().newRoomIds.getValue(room.id)
        val ptr = requireNotNull(output.readRoomHeader(builtId)).plmSetPtr
        assertEquals(listOf(button, hyper), output.parsePlmSet(ptr))
        val dormant = output.parsePlmSet(ptr, decodeGreyDoors = false).last()
        assertTrue(ShotSwitch.isCompiled(output, dormant.id))
        staged[output.snesToPc(0x84F300)] = 0
        assertFalse(ShotSwitch.isCompiled(output, dormant.id))
    }

    @Test
    fun `native selected state keeps outgoing connections actors and default effects`() {
        val editor = EditorState().apply { testMode = true }
        val parser = editor.prepareWorkspaceParser(TestRomHelper.requireRomParser())
        val id = 0x92FD
        editor.loadRoom(id, parser, requireNotNull(parser.readRoomHeader(id)))
        val data = RoomJson.decode(editor.exportRoomToJson(id, parser))
        val (x, y) = requireNotNull(editor.suggestRoomPosition(parser, 1, data.width, data.height))
        val (copy, workspace) = editor.createNewRoomWorkspace(NewRoomCreationRequest("Imported", false,
            area = 1, mapX = x, mapY = y, width = data.width, height = data.height, tileset = data.tileset,
            imported = data), parser)
        assertTrue(copy.doors.isNotEmpty())
        assertEquals(data.doors.size, copy.doors.size)
        assertEquals(data.plms.size, copy.initialState.plms.size)
        assertEquals(data.enemies.size, copy.initialState.enemies.size)
        assertEquals(data.fx?.type, copy.initialState.fxEntries.single().fxType)
        val header = requireNotNull(workspace.readRoomHeader(copy.previewRoomId))
        assertEquals(data.bgDataPtr, header.bgDataPtr)
        assertContentEquals(RoomJson.validateLayout(data), workspace.decompressLZ2(header.levelDataPtr))
    }
}
