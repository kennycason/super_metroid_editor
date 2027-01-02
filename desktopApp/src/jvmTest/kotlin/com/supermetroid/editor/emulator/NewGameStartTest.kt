package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.NewGameStart
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.NewRoomCreationRequest
import com.supermetroid.editor.ui.suggestRoomPosition
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.*

class NewGameStartTest {
    @TempDir lateinit var directory: File

    @Test fun `new file starts at an ordinary Brinstar station through both exporters`() = checkStart(false)
    @Test fun `new file starts in a new room after room and save allocation`() = checkStart(true)

    @Test fun `saved start rejects a stale destination and can reset to the stock patch`() {
        val parser = TestRomHelper.requireRomParser()
        val patch = PatchRepository.loadBundledPatches().single { it.id == NewGameStart.PATCH_ID }
        val project = SmEditProject("fixture.sfc", patches = mutableListOf(patch))
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "test.smedit"), project)
        }
        val save = assertNotNull(parser.readSaveEntry(1, 0))
        editor.loadRoom(save.roomId, parser, assertNotNull(parser.readRoomHeader(save.roomId)))
        editor.selectNewGameStation(editor.workingPlms.single { it.id == 0xB76F })
        val json = kotlinx.serialization.json.Json
        val saved = json.encodeToString(SmEditProject.serializer(), project)
        val restored = json.decodeFromString(SmEditProject.serializer(), saved).patches.single { it.id == NewGameStart.PATCH_ID }
        assertEquals(assertNotNull(patch.startStation), restored.startStation)
        restored.startStation = assertNotNull(restored.startStation).copy(x = 255)
        assertFailsWith<IllegalArgumentException> { NewGameStart.operands(restored, parser, emptyMap()) }
        editor.selectNewGameStation(null)
        assertTrue(patch.enabled)
        assertNull(patch.startStation)
        val built = SmeditBuildService().build(parser.copyRomData(), SmeditBuildRequest(), project).romBytes
        for (record in patch.writes) {
            assertEquals(record.bytes, record.bytes.indices.map { built[record.offset.toInt() + it].toInt() and 255 })
        }
    }

    private fun checkStart(clone: Boolean) {
        val parser = TestRomHelper.requireRomParser()
        val base = File(directory, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        val patch = PatchRepository.loadBundledPatches().single { it.id == NewGameStart.PATCH_ID }
        val project = SmEditProject(base.path, patches = mutableListOf(patch))
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "test.smedit"), project)
        }
        val save = assertNotNull(parser.readSaveEntry(1, 0))
        editor.loadRoom(save.roomId, parser, assertNotNull(parser.readRoomHeader(save.roomId)))
        val original = editor.workingPlms.single { it.id == 0xB76F }
        if (clone) {
            val position = assertNotNull(editor.suggestRoomPosition(parser, 1, 1, 1))
            val room = editor.createNewRoom(NewRoomCreationRequest("Practice room", true, area = 1, mapX = position.first,
                mapY = position.second, width = 1, height = 1, tileset = 0), parser)
            val preview = editor.prepareWorkspaceParser(parser)
            editor.loadRoom(room.previewRoomId, preview, assertNotNull(preview.readRoomHeader(room.previewRoomId)))
            editor.placeStation(RomParser.STATION_PLMS.single { it.plmId == 0xB76F }, original.x, original.y)
        }
        val station = assertNotNull(editor.workingPlms.singleOrNull { it.id == 0xB76F }, editor.statusMessage)
        assertContains(editor.plmsForTileInspection(station.x + 1, station.y - 5), station)
        assertContains(editor.plmsForTileInspection(station.x, station.y - 2), station)
        editor.selectNewGameStation(station)
        val output = File(assertNotNull(editor.exportToRom(parser), editor.statusMessage))
        val built = SmeditBuildService().build(base.readBytes(), SmeditBuildRequest(), editor.project).romBytes
        assertContentEquals(built.sliceArray(0x10F210..0x10F268), output.readBytes().sliceArray(0x10F210..0x10F268))
        assertContentEquals(base.readBytes().sliceArray(0x44E1..0x44EE), built.sliceArray(0x44E1..0x44EE))
        val slot = built[0x10F217].toInt() and 255
        val start = assertNotNull(RomParser(built).readSaveEntry(1, slot))
        assertEquals(clone, start.roomId != save.roomId)
        assertEquals(start.roomId, RomParser(output.readBytes()).readSaveEntry(1, slot)?.roomId)
        val path = LibretroCoreDiscovery.findCore()
        assumeTrue(path != null, "Snes9x is required for the boot test")
        val core = LibretroCore(requireNotNull(path))
        core.setSaveDirectory(directory.path)
        core.init()
        try {
            assertTrue(core.loadGame(output.path))
            fun word(address: Int): Int {
                val (low, high) = core.readWram(address, 2)
                return (low.toInt() and 255) or ((high.toInt() and 255) shl 8)
            }
            repeat(100) { core.run() }
            for (frame in 0 until 1500) {
                if (word(0x998) == 8) break
                core.setInput(0, List(12) { if (frame % 13 == 0 && it == 3) 1 else 0 })
                core.run()
            }
            core.setInput(0, List(12) { 0 })
            repeat(410) { core.run() }
            assertEquals(8, word(0x998))
            assertEquals(start.roomId, word(0x79B))
            assertEquals(1, word(0x79F))
            assertEquals(start.scrollX, word(0x911))
            assertEquals(start.scrollY, word(0x915))
            val x = word(0xAF6)
            core.setInput(0, List(12) { if (it == 7) 1 else 0 })
            repeat(30) { core.run() }
            assertTrue(word(0xAF6) > x, "Samus must have control")
        } finally {
            core.close()
        }
    }
}
