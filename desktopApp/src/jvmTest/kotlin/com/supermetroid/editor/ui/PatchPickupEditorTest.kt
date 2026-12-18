package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.rom.SteadyShotPatch
import com.supermetroid.editor.rom.PatchPickups
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class PatchPickupEditorTest {
    @Test fun `direct desktop builds upgrade Steady Shot legacy resource claims`() {
        val patch = PatchRepository.loadBundledPatches().single { it.id == SteadyShotPatch.PATCH_ID }
        patch.enabled = true
        patch.resources.removeAll { it.start == SteadyShotPatch.DAMAGE_PERCENT_PC.toInt() }
        val codeIndex = patch.resources.indexOfFirst { it.start == 0x09F800 }
        patch.resources[codeIndex] = patch.resources[codeIndex].copy(endInclusive = 0x09F88B)
        val project = SmEditProject("base.sfc", patches = mutableListOf(patch))
        val logs = mutableListOf<String>()
        val result = assertNotNull(ProjectFileService.buildRom(project, TestRomHelper.requireRomParser(), logs::add, logs::add),
            logs.joinToString("\n"))
        val claims = result.writeReport.resources
        assertEquals(0x09F8FF, claims.single { it.label == "Steady Shot damage and pickup routines" }.endInclusive)
        assertEquals(0x09F900, claims.single { it.label == "Steady Shot damage percentage" }.start)
    }

    @Test fun `patch fields and shared pixel editor round trip and restore the pickup`() = runBlocking<Unit> {
        val editor = EditorState().apply { testMode = true; seedDefaultPatches(); selectPatch("bundled_overcharge") }
        val patch = assertNotNull(editor.getSelectedPatch())
        val parser = TestRomHelper.requireRomParser()
        val item = PatchPickups.forPatch(patch).single()
        fun tree(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::tree)
        withHeadlessComposeScene(Constraints.fixed(1000, 900), content = {
            MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) { Surface { PatchEditorCanvas(editor, parser) } }
        }, afterTest = { frame ->
            val out = File("build/test-output/overcharge-pickup-editor.png").apply { parentFile.mkdirs() }
            frame.makeImageSnapshot().use { image -> image.encodeToData()!!.use { out.writeBytes(it.bytes) } }
        }) { scene, render ->
            fun nodes() = scene.roots.flatMap { tree(it.semanticsOwner.unmergedRootSemanticsNode) }
            suspend fun click(text: String) {
                val target = nodes().first { n -> n.config.contains(SemanticsActions.OnClick) &&
                    tree(n).any { child -> child.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } } }
                assertTrue(target.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            fun field(label: String) = nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == label }
            suspend fun set(label: String, text: String) {
                assertTrue(field(label).config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(text)))
                render()
            }
            click("Pickup & sprites")
            assertEquals("Overcharge", field("Fanfare text").config[SemanticsProperties.EditableText].text)
            assertEquals("O CHRG", field("Inventory display name").config[SemanticsProperties.EditableText].text)
            assertTrue(patch.pickupAppearance.isEmpty())
            set("Fanfare text", "Focus Beam")
            set("Inventory display name", "FOCUS")
            set("Inventory display name", "BAD LABEL!")
            assertEquals("FOCUS", patch.pickupAppearance[item.id]?.inventoryName)
            set("Inventory display name", "FOCUS")
            click("Edit pixels")
            val canvas = nodes().single { "Sprite pixels" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            val position = canvas.boundsInRoot.topLeft + Offset(4f, 4f)
            suspend fun paint() {
                scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
                render()
            }
            paint()
            click("Close")
            assertNull(patch.pickupAppearance[item.id]?.graphics)
            click("Edit pixels")
            paint()
            click("Apply")
            val stored = assertNotNull(patch.pickupAppearance[item.id]?.graphics)
            assertNotEquals(PatchPickups.defaultGraphics(patch, item), stored)
            val saved = SmEditProjectFormat.decode(SmEditProjectFormat.encode(editor.project.copy(romPath = "base.sfc")))
            assertEquals(patch.pickupAppearance, saved.patches.single { it.id == patch.id }.pickupAppearance)
            click("Restore sprite")
            assertNull(patch.pickupAppearance[item.id]?.graphics)
            assertEquals("Focus Beam", patch.pickupAppearance[item.id]?.fanfareText)
            click("Restore")
            click("Restore")
            assertTrue(patch.pickupAppearance.isEmpty())
            set("Fanfare text", "Focus Beam")
            set("Inventory display name", "FOCUS")
            click("Edit shared flare pixels")
            assertTrue(nodes().any { "Sprite pixels" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() })
            click("Close")
            click("Show in inventory")
            assertTrue(patch.enabled)
            assertEquals(1, patch.configData?.get("show_in_pause"))
        }
    }
}
