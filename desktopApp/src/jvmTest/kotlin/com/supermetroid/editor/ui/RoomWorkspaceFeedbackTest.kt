package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.rom.RoomRenderData
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class RoomWorkspaceFeedbackTest {
    @Test fun `project folder preference falls back to the ROM and then home if missing`(@TempDir root: File) {
        val previous = File(root, "projects").apply { mkdir() }
        val rom = File(root, "base.sfc")
        assertEquals(previous.absolutePath, newProjectParent(null, previous))
        assertEquals(previous.absolutePath, newProjectParent(rom, previous))
        assertEquals(root.absolutePath, newProjectParent(rom, File(root, "missing")))
        assertEquals(System.getProperty("user.home"), newProjectParent(null, null))
    }

    @Test fun `foreground outline follows flipped half slopes and excludes internal edges`() {
        fun edges(bts: Int) = buildSet {
            val data = RoomRenderData(32, 16, IntArray(512), 2, 1, intArrayOf(8, 1), byteArrayOf(0, bts.toByte()))
            foregroundEdges(data) { x, y, x2, y2 -> add(listOf(x, y, x2, y2)) }
        }
        val floor = edges(0)
        assertTrue(listOf(16, 2, 16, 3) in floor)
        assertFalse(listOf(16, 9, 16, 10) in floor)
        assertTrue(listOf(20, 8, 21, 8) in floor)
        val ceiling = edges(0x80)
        assertTrue(listOf(16, 9, 16, 10) in ceiling)
        assertFalse(listOf(16, 2, 16, 3) in ceiling)
        assertTrue(listOf(20, 8, 21, 8) in ceiling)
    }

    private fun nodes(root: SemanticsNode): Sequence<SemanticsNode> =
        sequenceOf(root) + root.children.asSequence().flatMap(::nodes)

    @Test fun `empty Rooms links to Help without embedding the walkthrough`() = runBlocking<Unit> {
        var opened = false
        withHeadlessComposeScene(Constraints.fixed(520, 380), content = {
            MaterialTheme { MapCanvas(room = null, romParser = null, onGettingStarted = { opened = true }) }
        }) { scene, _ ->
            val labels = scene.roots.flatMap { nodes(it.semanticsOwner.unmergedRootSemanticsNode) }
            assertFalse(labels.any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { label ->
                label.text == HelpTopic.PLATFORM.article.title
            } })
            val link = labels.first { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { label ->
                label.text == "Getting started in SMEDIT Help"
            } }
            val button = generateSequence(link) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
            assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
            assertTrue(opened)
        }
    }

    @Test fun `Patterns sidebar creates a new named pattern from room selection`() = runBlocking<Unit> {
        val editor = EditorState().apply { testMode = true; initTestLevel(6, 6) }
        withHeadlessComposeScene(Constraints.fixed(620, 520), content = {
            MaterialTheme { PatternThumbnailList(editor) }
        }) { scene, render ->
            fun button(label: String): SemanticsNode {
                val text = scene.roots.flatMap { nodes(it.semanticsOwner.unmergedRootSemanticsNode) }
                    .first { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { text -> text.text == label } }
                return generateSequence(text) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
            }
            val label = "Save selection as new…"
            assertTrue(button(label).config.contains(SemanticsProperties.Disabled))
            editor.mapSelStart = 0 to 0
            editor.mapSelEnd = 1 to 2
            render()
            assertTrue(button(label).config[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertTrue(button("Cancel").config[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertEquals(1 to 2, editor.mapSelEnd)
            val count = editor.project.patterns.size
            assertTrue(button(label).config[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertTrue(button("Save").config[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertEquals(count + 1, editor.project.patterns.size)
            assertEquals(6, editor.project.patterns.last().cells.size)
            assertTrue(editor.dirty)
        }
    }
}
