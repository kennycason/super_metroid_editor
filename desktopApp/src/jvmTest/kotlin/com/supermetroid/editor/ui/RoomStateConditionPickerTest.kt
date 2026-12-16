package com.supermetroid.editor.ui

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.LongBeamPatch.Slot
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.ensureStateManifest
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoomStateConditionPickerTest {
    @TempDir lateinit var directory: File

    @Test
    fun `picker groups every selectable leaf exactly once`() {
        val actual = STATE_CONDITION_KIND_PICKER_GROUPS.flatMap { it.kinds }
        val expected = ProjectRoomStateConditionKind.entries.filter {
            it != ProjectRoomStateConditionKind.DEFAULT &&
                it != ProjectRoomStateConditionKind.ALL_OF &&
                it != ProjectRoomStateConditionKind.ANY_OF &&
                it.isRoomSelectorKind
        }

        assertEquals(expected.toSet(), actual.toSet())
        assertEquals(actual.size, actual.distinct().size)
        assertTrue(STATE_CONDITION_KIND_PICKER_GROUPS.all { !it.title.isNullOrBlank() && it.kinds.isNotEmpty() })
    }

    @Test
    fun `threshold picker labels use N instead of a stale default value`() {
        assertEquals(
            "Super Missile capacity ≥ N",
            stateConditionKindPickerLabel(ProjectRoomStateConditionKind.SUPER_MISSILE_CAPACITY_AT_LEAST),
        )
        assertEquals(
            "Current Power Bombs ≥ N",
            stateConditionKindPickerLabel(ProjectRoomStateConditionKind.CURRENT_POWER_BOMBS_AT_LEAST),
        )
    }

    @Test
    fun `pickup choices use enabled custom items and every effective room state`() {
        val parser = TestRomHelper.requireRomParser()
        val patch = PatchRepository.loadBundledPatches().single { it.id == LongBeamPatch.PATCH_ID }.apply {
            enabled = true
            configData = mutableMapOf(Slot.LONG.enabledKey to 1)
            longBeamNames = mapOf(Slot.LONG.id to "Custom Long Beam")
        }
        val project = SmEditProject("base.sfc", patches = mutableListOf(patch))
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "items.smedit"), project)
        }
        val basePlms = parser.roomCatalog.rooms.associate { room ->
            val id = room.getRoomIdAsInt()
            id to parser.getAllPlmEntriesForRoom(id)
        }
        val vanillaRoom = 0x9B5B // Spore Spawn Super Room
        val vanilla = basePlms.getValue(vanillaRoom).first { RomParser.isItemPlm(it.id) }
        val customBit = 0x1F7
        fun choices() = itemPickupConditionOptions(editor, parser, basePlms).associateBy { it.id }

        assertTrue(vanilla.param in choices())
        editor.project.getOrCreateRoom(vanillaRoom).plmChanges += vanilla.change("remove")
        val landingStates = editor.project.getOrCreateRoom(0x91F8).ensureStateManifest(parser)
        landingStates.first { it.condition.kind != ProjectRoomStateConditionKind.DEFAULT }.plmChanges +=
            PlmChange("add", Slot.LONG.plm, 76, 76, customBit)

        val updated = choices()
        assertFalse(vanilla.param in updated)
        assertTrue(updated.getValue(customBit).label.startsWith("Custom Long Beam — Landing Site"))
        editor.project.patches.single { it.id == LongBeamPatch.PATCH_ID }.enabled = false
        assertFalse(customBit in choices())
    }
}
