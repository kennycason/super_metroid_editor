package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class TileMetadataNumberInputTest {
    @Test
    fun `BTS bases preserve history and invalid drafts stay visible until replaced or selection changes`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        val x = mutableStateOf(0)
        withHeadlessComposeScene(Constraints.fixed(600, 900), content = {
            MaterialTheme { panel(editor, parser, x.value) }
        }) { scene, render ->
            assertEquals("\$00", scene.numberText("BTS"))
            scene.described("BTS DEC").click(); render()
            assertEquals("0", scene.numberText("BTS"))
            scene.described("BTS BIN").click(); render()
            assertEquals("%0", scene.numberText("BTS"))
            assertFalse(editor.dirty)
            assertTrue(editor.undoStack.isEmpty())

            for (invalid in listOf("0x", "\$100", "-1")) {
                scene.setNumber("BTS", invalid); render()
                assertEquals(invalid, scene.numberText("BTS"))
                assertEquals(0, editor.readBts(0, 0))
                assertFalse(editor.dirty)
                assertTrue(editor.undoStack.isEmpty())
            }
            x.value = 1; render()
            assertEquals("\$00", scene.numberText("BTS"), "Another tile with the same BTS must not inherit the invalid draft")
            scene.setNumber("BTS", "0b10100101"); render()
            assertEquals(165, editor.readBts(1, 0))
            assertEquals(0, editor.readBts(0, 0))
            assertEquals(1, editor.undoStack.size)
            scene.described("BTS DEC").click(); render()
            assertEquals("165", scene.numberText("BTS"))
            assertEquals(1, editor.undoStack.size)
            editor.undo()
            assertEquals(0, editor.readBts(1, 0))
        }
    }

    @Test
    fun `mixed BTS stays mixed across base changes and accepts the first tiles value for the whole selection`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply {
            setTileProperties(1, 0, 0, 1)
            mapSelStart = 0 to 0
            mapSelEnd = 1 to 0
        }
        val history = editor.undoStack.toList()
        withHeadlessComposeScene(Constraints.fixed(600, 900), content = {
            MaterialTheme { panel(editor, parser, mixed = true) }
        }) { scene, render ->
            for (base in listOf("DEC", "BIN", "HEX")) {
                scene.described("BTS $base").click(); render()
                assertEquals("", scene.numberText("BTS"))
                assertTrue(scene.nodes().any { it.hasText("Mixed") })
                assertEquals(history, editor.undoStack)
                assertEquals(1, editor.readBts(1, 0))
            }
            scene.setNumber("BTS", "\$00"); render()
            assertEquals(listOf(0, 0), listOf(editor.readBts(0, 0), editor.readBts(1, 0)))
            assertEquals(history.size + 1, editor.undoStack.size)
            editor.undo()
            assertEquals(listOf(0, 1), listOf(editor.readBts(0, 0), editor.readBts(1, 0)))
        }
    }

    @Test
    fun `save spawn keeps signed local drafts and commits once only when all fields are valid`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply {
            setRoomIdForTest(0x93D5)
            addPlm(0xB76F, 5, 11, 0x8000)
        }
        val station = editor.workingPlms.single { it.id == 0xB76F }
        val slot = station.param and 255
        val before = assertNotNull(editor.effectiveSaveStationSpawn(0, slot, parser))
        val history = editor.undoStack.toList()
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, 5, 11) }
        }) { scene, render ->
            scene.setNumber("Samus X", "-64"); render()
            scene.described("Samus X HEX").click(); render()
            assertEquals("-\$0040", scene.numberText("Samus X"))
            scene.setNumber("Scroll X", "\$100"); render()
            scene.setNumber("Scroll Y", "65536"); render()
            assertTrue(scene.button("Apply Spawn").config.contains(SemanticsProperties.Disabled))
            assertEquals(before, editor.effectiveSaveStationSpawn(0, slot, parser))
            assertEquals(history, editor.undoStack)
            scene.setNumber("Scroll Y", "0"); render()
            assertFalse(scene.button("Apply Spawn").config.contains(SemanticsProperties.Disabled))
            scene.button("Apply Spawn").click(); render()
            val after = assertNotNull(editor.effectiveSaveStationSpawn(0, slot, parser))
            assertEquals(-64, after.samusXSigned)
            assertEquals(256, after.scrollX)
            assertEquals(0, after.scrollY)
            assertEquals(history.size + 1, editor.undoStack.size)
        }
    }

    @Test
    fun `enemy numbers remain local until Save and invalid drafts disable Save without preventing Cancel`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xDCFF, 8, 8) }
        val before = editor.workingEnemies.single()
        val history = editor.undoStack.toList()
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            scene.setNumber("X:", "\$10"); render()
            scene.described("X: BIN").click(); render()
            assertEquals("%10000", scene.numberText("X:"))
            scene.setNumber("Speed:", "\$10000"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            assertEquals(before, editor.workingEnemies.single())
            assertEquals(history, editor.undoStack)
            scene.button("Cancel").click(); render()
            assertEquals(before, editor.workingEnemies.single())
            assertEquals(history, editor.undoStack)

            scene.button("✎").click(); render()
            assertEquals("8", scene.numberText("X:"))
            scene.setNumber("X:", "16"); render()
            scene.setNumber("Speed:", "%1010"); render()
            scene.button("Save").click(); render()
            assertEquals(16, editor.workingEnemies.single().x)
            assertEquals(10, editor.workingEnemies.single().extra2)
            assertEquals(history.size + 1, editor.undoStack.size)
            editor.undo()
            assertEquals(before, editor.workingEnemies.single())
        }
    }

    private fun fixture() = EditorState().apply { testMode = true; initTestLevel(16, 16) }

    @Composable
    private fun panel(editor: EditorState, parser: RomParser, x: Int = 0, y: Int = 0, mixed: Boolean = false) {
        TilePropertiesPanel(x, y, 0, 0, editor.readBts(x, y), initialBtsMixed = mixed,
            selectionEndX = if (mixed) 1 else x, selectionTileCount = if (mixed) 2 else 1,
            editorState = editor, romParser = parser, rooms = emptyList(), roomHeader = null,
            roomId = editor.currentRoomId, emulatorConnected = false, onMoveSamusHere = null, onDismiss = {})
    }

    private fun ComposeScene.nodes() = roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
    private fun SemanticsNode.hasText(text: String) = config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
    private fun ComposeScene.described(label: String) = nodes().single {
        label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }
    private fun ComposeScene.numberText(label: String) = described(label).config[SemanticsProperties.EditableText].text
    private fun ComposeScene.setNumber(label: String, value: String) {
        assertTrue(described(label).config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value)))
    }
    private fun ComposeScene.button(label: String) = nodes().first {
        it.config.contains(SemanticsActions.OnClick) && walk(it).any { child -> child.hasText(label) }
    }
    private fun SemanticsNode.click() { assertTrue(config[SemanticsActions.OnClick].action!!.invoke()) }
}
