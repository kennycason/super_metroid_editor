package com.supermetroid.editor.ui

import com.supermetroid.editor.asm.AsmRomPreview
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.rom.BeamInventoryPatch
import com.supermetroid.editor.rom.ProjectRoomExporter
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SaveLoadHeatProtectionPatch
import com.supermetroid.editor.rom.SteadyShotPatch
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.words
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RomWritePlanIntegrationTest {
    @Test
    fun `removing the Lower Tourian save station exports an empty checkpoint and is undoable`() {
        val parser = TestRomHelper.requireRomParser()
        val room = assertNotNull(parser.readRoomHeader(0xDE23))
        val editor = EditorState().also {
            it.testMode = true
            it.initForRom("/tmp/lower-tourian-save-test.smc")
            it.loadRoom(room.roomId, parser, room)
        }
        val station = editor.workingPlms.single { it.id == 0xB76F }
        val slot = station.param and 0xFF

        editor.removePlm(station.x, station.y, station.id, ItemStateScope.ALL_STATES)
        assertTrue(editor.undo())
        assertTrue(station in editor.workingPlms)
        assertEquals(room.roomId, editor.effectiveSaveStationSpawn(room.area, slot, parser)?.roomId)
        assertTrue(editor.redo())
        assertFalse(station in editor.workingPlms)
        assertEquals(null, editor.effectiveSaveStationSpawn(room.area, slot, parser))

        val logs = mutableListOf<String>()
        val preview = assertNotNull(RomExporter(editor.project, parser, onLog = logs::add).build(), logs.joinToString("\n"))
        val exported = RomParser(preview.resultRom)
        assertTrue(exported.getAllPlmEntriesForRoom(room.roomId).none { it.id == station.id })
        val emptySlot = assertNotNull(parser.readSaveEntry(room.area, 2))
        assertEquals(0, emptySlot.roomId)
        assertEquals(emptySlot.words(), exported.readSaveEntry(room.area, slot)?.words())
        assertEquals(parser.readSaveEntry(room.area, 1), exported.readSaveEntry(room.area, 1))
    }

    @Test
    fun `super norfair upgrades save and load heat protection when exporting with steady shot`() {
        val projectFile = findWorkspaceFile(
            "projects/Super Norfair/Super Norfair.smedit"
        ) ?: return
        val baseRom = File(projectFile.parentFile, "Super Metroid (JU) [!].smc")
        if (!baseRom.isFile) return

        val project = ProjectFileService.loadProject(projectFile).copy(
            romPath = baseRom.absolutePath,
        )
        val patch = assertNotNull(project.patches.singleOrNull {
            it.id == SaveLoadHeatProtectionPatch.PATCH_ID
        })
        assertTrue(patch.enabled)
        val steadyShot = PatchRepository.loadBundledPatches().single { it.id == SteadyShotPatch.PATCH_ID }
        steadyShot.enabled = true
        steadyShot.configData = mutableMapOf(BeamInventoryPatch.SHOW_IN_PAUSE to 1)
        project.patches.removeAll { it.id == steadyShot.id }
        project.patches.add(steadyShot)

        val logs = mutableListOf<String>()
        val preview = RomExporter(
            project = ProjectFileService.snapshotProject(project),
            romParser = RomParser(baseRom.readBytes()),
            onLog = logs::add,
            onStatus = logs::add,
        ).build()

        assertNotNull(preview, logs.joinToString("\n"))
        assertEquals(0x22, preview.resultRom[0x00B3B3].toInt()) // Steady Shot new-save reset
        assertTrue(preview.resultRom[0x01D600].toInt() and 0x80 != 0) // Steady Shot in Weapons
        SaveLoadHeatProtectionPatch.definitions().single().writes.forEach { write ->
            val pc = write.offset.toInt()
            assertEquals(
                write.bytes,
                preview.resultRom.copyOfRange(pc, pc + write.bytes.size).map { it.toInt() and 0xFF },
            )
        }
        assertTrue(logs.none { it.contains("failed safely", ignoreCase = true) })
    }

    @Test
    fun `legacy added Varia save station is reconstructed when moved to Crateria`() {
        val parser = TestRomHelper.loadRomParser() ?: return
        val room = parser.readRoomHeader(0xA6E2) ?: return
        val originalSlot = parser.readSaveEntry(room.area, 1) ?: return
        val editor = EditorState().also {
            it.testMode = true
            it.initForRom("/tmp/minimap-varia-legacy-save-area-test.smc")
        }
        editor.project.getOrCreateRoom(room.roomId).plmChanges.add(
            PlmChange("add", 0xB76F, 11, 11, 0x8001),
        )

        val result = editor.reassignRoomArea(room.roomId, 0, parser)

        assertTrue(result.success, result.message)
        assertTrue(result.message.contains("reconstructed 1 missing AreaSave slot"))
        val edits = editor.project.rooms.getValue(editor.project.roomKey(room.roomId))
        val destination = edits.saveStationSpawns.single {
            !it.clearSlot && it.area == 0 && it.roomId == room.roomId
        }
        assertTrue(edits.saveStationSpawns.none { it.clearSlot }, "Another room owns the legacy PLM's old index")
        val exportedBytes = parser.getRomData().copyOf()
        ProjectRoomExporter(editor.project, RomParser(exportedBytes), exportedBytes).exportRooms()
        val exported = RomParser(exportedBytes)
        assertEquals(0, exported.readRoomHeader(room.roomId)?.area)
        assertEquals(originalSlot, exported.readSaveEntry(room.area, 1))
        assertEquals(room.roomId, exported.readSaveEntry(0, destination.saveIndex)?.roomId)
        val station = exported.getAllPlmEntriesForRoom(room.roomId).single { it.id == 0xB76F }
        assertEquals(destination.saveIndex, station.param and 0xFF)
    }

    @Test
    fun `spike olympics project exports through owned transactional plan`() {
        val projectFile = findWorkspaceFile(
            "projects/Super Metroid Spike Olympics I/Super Metroid Spike Olympics I.smedit"
        ) ?: return
        val baseRom = File(projectFile.parentFile, "Super Metroid Spike Olympics I.smc")
        if (!baseRom.isFile) return

        val tempDir = Files.createTempDirectory("smedit-spike-write-plan").toFile()
        try {
            val tempRom = File(tempDir, "spike.smc")
            baseRom.copyTo(tempRom)
            val project = ProjectFileService.loadProject(projectFile).copy(romPath = tempRom.absolutePath)
            val logs = mutableListOf<String>()

            val preview = RomExporter(
                project = ProjectFileService.snapshotProject(project),
                romParser = RomParser(tempRom.readBytes()),
                onLog = logs::add,
                onStatus = logs::add,
            ).build()

            assertNotNull(preview, logs.joinToString("\n"))
            // The v1.0 IPS sends this Landing Site door to the Frog save room without an arrival routine.
            val built = RomParser(preview.resultRom)
            val landingSite = assertNotNull(built.readRoomHeader(0x91F8))
            val entrance = built.parseDoorList(landingSite.doorOut).single { it.doorDefPtr == 0x892E }
            assertEquals(0xB167, entrance.destRoomPtr)
            assertEquals(0, entrance.entryCode)
            assertFalse(tempDir.listFiles().orEmpty().any { it != tempRom }, "A non-writing build created an output file")
            val comparison = AsmRomPreview.create(
                preview.loadedRom,
                preview.resultRom,
                preview.headerSize,
                preview.writeReport,
            )
            assertTrue(comparison.changedByteCount > 0)
            assertTrue(comparison.diffRanges.isNotEmpty())

            val output = ProjectFileService.exportToRom(
                project = project,
                romParser = RomParser(tempRom.readBytes()),
                onLog = logs::add,
                onStatus = logs::add,
            )

            assertNotNull(output, logs.joinToString("\n"))
            assertTrue(File(output).isFile)
            assertContentEquals(preview.resultRom, File(output).readBytes())
            assertTrue(logs.any { it.contains("[ROM-PLAN] Validated") })
            assertTrue(logs.any { it.contains("patch:bundled_spider_ball") })
            assertTrue(logs.any { it.contains("patch:config_room_name_pause_map") })
            assertTrue(logs.none { it.contains("failed safely", ignoreCase = true) })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun findWorkspaceFile(relativePath: String): File? {
        var cursor: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(4) {
            val candidate = cursor?.resolve(relativePath)
            if (candidate?.isFile == true) return candidate
            cursor = cursor?.parentFile
        }
        return null
    }
}
