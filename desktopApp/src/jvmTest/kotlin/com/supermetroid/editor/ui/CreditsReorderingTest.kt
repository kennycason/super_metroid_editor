package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.ProjectCreditsGroup
import com.supermetroid.editor.rom.TestRomHelper
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CreditsReorderingTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun `dragging credit handles reorders complete sections and individual names with one undo each`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        editor.project.creditsGroups += ProjectCreditsGroup("MY TEAM", mutableListOf("KENNY", "SAMUS"))
        editor.project.creditsGroups += ProjectCreditsGroup("THANKS", mutableListOf("ARTIST", "MAP RANDO"))
        val navigation = TextEditorState().apply { select(TEXT_CREDITS_SECTION_ID) }
        withHeadlessComposeScene(Constraints.fixed(1050, 1100), content = {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { TextEditorPreview(parser, editor, navigation) }
            }
        }, afterTest = { surface ->
            val file = File(TestRomHelper.outputDir(), "credits-reordering.png")
            surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { file.writeBytes(it.bytes) } }
        }) { scene, render ->
            fun children(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::children)
            fun handle(label: String) = scene.roots.flatMap { children(it.semanticsOwner.unmergedRootSemanticsNode) }
                .firstOrNull { label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            val scroller = scene.roots.flatMap { children(it.semanticsOwner.unmergedRootSemanticsNode) }
                .first { it.config.contains(SemanticsActions.ScrollBy) }
            assertTrue(scroller.config[SemanticsActions.ScrollBy].action!!.invoke(0f, 100000f))
            render()
            suspend fun drag(fromLabel: String, toLabel: String) {
                val from = awaitComposeValue(render, "Missing visible $fromLabel") { handle(fromLabel)?.takeIf { it.boundsInRoot.height > 0f } }.boundsInRoot.center
                val to = awaitComposeValue(render, "Missing visible $toLabel") { handle(toLabel)?.takeIf { it.boundsInRoot.height > 0f } }.boundsInRoot.center
                assertTrue(from.y in 0f..1100f && to.y in 0f..1100f, "Both drag handles should be visible")
                scene.sendPointerEvent(PointerEventType.Move, from)
                render()
                scene.sendPointerEvent(PointerEventType.Press, from, button = PointerButton.Primary)
                render()
                scene.sendPointerEvent(PointerEventType.Move, from + androidx.compose.ui.geometry.Offset(0f, 5f))
                render()
                scene.sendPointerEvent(PointerEventType.Move, to)
                render()
                val moving = handle(fromLabel)?.config?.getOrNull(SemanticsProperties.StateDescription)
                scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary)
                render()
                assertTrue(moving != null, "The handle must receive the drag. from=$from to=$to state=$moving")
            }
            drag("Reorder name 1 in section 1", "Reorder name 2 in section 1")
            assertEquals(listOf("SAMUS", "KENNY"), editor.project.creditsGroups[0].names)
            assertEquals(1, editor.undoStack.size)
            drag("Reorder section 2", "Reorder section 1")
            assertEquals(listOf("THANKS", "MY TEAM"), editor.project.creditsGroups.map { it.header })
            assertEquals(listOf("SAMUS", "KENNY"), editor.project.creditsGroups[1].names)
            assertEquals(2, editor.undoStack.size)
            assertTrue(editor.undo(), editor.statusMessage)
            render()
            assertEquals(listOf("MY TEAM", "THANKS"), editor.project.creditsGroups.map { it.header })
            assertTrue(editor.undo(), editor.statusMessage)
            assertEquals(listOf("KENNY", "SAMUS"), editor.project.creditsGroups[0].names)
            assertTrue(editor.redo(), editor.statusMessage)
            render()
            assertEquals(listOf("SAMUS", "KENNY"), editor.project.creditsGroups[0].names)
        }
    }
}
