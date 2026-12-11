package com.supermetroid.editor.ui

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.LongBeamPatch.Slot
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.ensureStateManifest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.io.TempDir

class ItemLocationPanelTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `same-name patch items keep their rooms and unplaced items have no destination`() {
        val parser = TestRomHelper.requireRomParser()
        val patch = PatchRepository.loadBundledPatches().single { it.id == LongBeamPatch.PATCH_ID }.apply {
            enabled = true
            configData = Slot.entries.associate { it.enabledKey to 1 }.toMutableMap()
            longBeamNames = Slot.entries.associate { it.id to "Long Beam" }
        }
        val project = SmEditProject(romPath = "base.sfc", patches = mutableListOf(patch))
        val landingSite = RoomInfo("0x91F8", "landingSite", "Landing Site", "")
        val sporeSpawn = RoomInfo("0x9B5B", "sporeSpawnSuper", "Spore Spawn Super Room", "")
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "items.smedit"), project)
            loadRoom(0x91F8, parser, checkNotNull(parser.readRoomHeader(0x91F8)))
        }
        val landingEdits = editor.project.getOrCreateRoom(0x91F8)
        landingEdits.ensureStateManifest(parser)
        landingEdits.states.first { it.id != editor.currentPlmStateId() }.plmChanges += PlmChange("add", Slot.LONG.plm, 76, 76, 234)
        editor.project.getOrCreateRoom(0x9B5B).plmChanges += PlmChange("add", Slot.LONGEST.plm + 4, 18, 8, 235)

        fun destinations() = primaryCustomItemLocations(
            collectItemLocations(listOf(landingSite, sporeSpawn), parser, editor, editor.enabledCustomItems()),
        )

        val initial = destinations()
        assertEquals(landingSite, initial.getValue(Slot.LONG.id).room)
        assertEquals(sporeSpawn, initial.getValue(Slot.LONGEST.id).room)
        assertNull(initial[Slot.LONGER.id])

        editor.setLongBeamUpgradeName(Slot.LONGEST, "Longest Beam")
        val renamed = destinations().getValue(Slot.LONGEST.id)
        assertEquals("Longest Beam", renamed.itemName)
        assertEquals(initial.getValue(Slot.LONGEST.id).navigationKey, renamed.navigationKey)
    }
}
