package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.LongBeamPatch.Slot
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.ensureStateManifest
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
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

        fun destinations() = customItemLocationsById(
            collectItemLocations(listOf(landingSite, sporeSpawn), parser, editor, editor.enabledCustomItems()),
        ).mapValues { (_, placements) -> placements.first() }

        val initial = destinations()
        assertEquals(landingSite, initial.getValue(Slot.LONG.id).room)
        assertEquals(sporeSpawn, initial.getValue(Slot.LONGEST.id).room)
        assertNull(initial[Slot.LONGER.id])

        editor.setLongBeamUpgradeName(Slot.LONGEST, "Longest Beam")
        val renamed = destinations().getValue(Slot.LONGEST.id)
        assertEquals("Longest Beam", renamed.itemName)
        assertEquals(initial.getValue(Slot.LONGEST.id).navigationKey, renamed.navigationKey)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun `pickup sections count placements and number each type in navigation order`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = parser.roomCatalog.rooms.single { it.handle == "landingSite" }
        val patches = PatchRepository.loadBundledPatches()
            .filter { it.id in setOf(BeamAmmoPatch.PATCH_ID, "bundled_auto_charge") }
            .onEach { it.enabled = true }.toMutableList()
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "items.smedit"), SmEditProject(romPath = "base.sfc", patches = patches))
            loadRoom(room.getRoomIdAsInt(), parser, requireNotNull(parser.readRoomHeader(room.getRoomIdAsInt())))
        }
        fun place(plm: Int, x: Int) = editor.addPlm(plm, x, 8, 200 + x, ItemStateScope.ALL_STATES)
        place(0xF508, 8)
        place(0xF004, 9)
        place(0xF500, 2)
        place(0xF000, 3)
        place(0xEEE3, 4)

        var navigate: ((Int) -> Boolean)? = null
        withHeadlessComposeScene(Constraints.fixed(320, 1350), content = {
            MaterialTheme {
                ItemLocationPanel(listOf(room), room, parser, editor, onRoomSelected = { assertEquals(room, it) },
                    onKeyboardNavigatorChanged = { navigate = it })
            }
        }) { scene, render ->
            fun SemanticsNode.tree(): List<SemanticsNode> = listOf(this) + children.flatMap { it.tree() }
            fun nodes() = scene.roots.flatMap { it.semanticsOwner.unmergedRootSemanticsNode.tree() }
            fun label(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text
            fun labels() = nodes().mapNotNull(::label)

            val labels = labels()
            assertTrue("Power Bombs (1)" in labels && "Missiles (0)" in labels)
            assertEquals(2, labels.count { it == "Beam Ammo Expansion (2)" }, "Shortcut and group should agree")
            assertEquals(listOf(
                "Auto Charge (2)", "#1 Crateria", room.name, "(3,8)", "#2 Crateria", room.name, "(9,8)",
                "Beam Ammo Expansion (2)", "#1 Crateria", room.name, "(2,8)", "#2 Crateria", room.name, "(8,8)",
            ), labels.dropWhile { it != "Other Items" }.drop(1))

            val firstExpansion = nodes().single { label(it) == "(2,8)" }
            val row = generateSequence(firstExpansion) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
            assertTrue(row.config[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertTrue(requireNotNull(navigate)(1))
            assertEquals(8, editor.scrollTargetBlockX)
            place(0xF504, 5)
            render()
            assertEquals(2, labels().count { it == "Beam Ammo Expansion (3)" })
            assertTrue("#3 Crateria" in labels())
            assertTrue(editor.undo())
            render()
            assertEquals(2, labels().count { it == "Beam Ammo Expansion (2)" })
        }
    }
}
