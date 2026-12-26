package com.supermetroid.editor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class EditorLogTest {
    private fun tree(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::tree)
    private fun text(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }

    @Test fun `a loaded ROM project can change capacity without enabling Project ASM`() = runBlocking<Unit> {
        val state = AsmWorkspaceState(installedReferenceLoader = { null })
        state.loadInstalled()
        val parser = TestRomHelper.requireRomParser()
        var expanded by mutableStateOf(false)
        withHeadlessComposeScene(Constraints.fixed(380, 820), content = {
            MaterialTheme {
                AsmWorkspaceSidebar(state, parser, "base.sfc", "Example.smedit", false,
                    onProjectAsmEnabled = { error("No ASM workspace required") },
                    projectRomExpanded = expanded, onProjectRomExpandedChanged = { expanded = it })
            }
        }) { scene, render ->
            fun nodes() = scene.roots.flatMap { tree(it.semanticsOwner.unmergedRootSemanticsNode) }
            assertTrue(nodes().any { text(it) == "Open ROM Space Planner…" })
            for (label in listOf("4 MiB expanded", "3 MiB")) {
                val button = nodes().last { it.config.contains(SemanticsActions.OnClick) && tree(it).any { n -> text(n) == label } }
                assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                render()
                assertEquals(label == "4 MiB expanded", expanded)
            }
        }
    }

    @Test fun `retention drops old entries without splitting the most recent diagnostic`() {
        val history = EditorLogHistory(maxEntries = 2, maxCharacters = 40)
        history.record("first")
        history.record("second")
        history.record("third")
        assertEquals(listOf("second", "third"), history.snapshot().drop(1).map { it.message })
        val failure = "Export preview failed safely\n" + "a long compiler message\n".repeat(30) + "end"
        assertTrue(history.record(failure, isStatus = true))
        assertEquals(EditorLogEntry(failure, true), history.snapshot().last())
        assertTrue(history.snapshot().first().message.contains("trimmed"))
    }

    @Test fun `clicking a status opens the current log and Log reopens it after the message fades`() = runBlocking<Unit> {
        val history = EditorLogHistory()
        val context = List(120) { "[EXPORT] Step $it" }
        context.forEach { history.record(it) }
        val failure = "Export blocked by two issues"
        val detail = "[PREFLIGHT] PROJECT ERROR: room header\nFull diagnostic"
        history.record(detail)
        history.record("ERROR: $failure")
        assertTrue(history.record(failure, isStatus = true))
        var showStatus by mutableStateOf(true)
        var retries = 0
        var copied: AnnotatedString? = null
        val clipboard = object : ClipboardManager {
            override fun getText(): AnnotatedString? = copied
            override fun setText(annotatedString: AnnotatedString) { copied = annotatedString }
        }
        withHeadlessComposeScene(Constraints(maxWidth = 800, maxHeight = 480), content = {
            CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                MaterialTheme {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        EditorStatusBar(history) {
                            Row {
                                if (showStatus) Text(failure)
                                Text("Retry", Modifier.clickable { retries++ })
                            }
                        }
                    }
                }
            }
        }) { scene, render ->
            fun nodes() = scene.roots.flatMap { tree(it.semanticsOwner.unmergedRootSemanticsNode) }
            suspend fun press(label: String) {
                val point = nodes().single { text(it) == label }.boundsInRoot.center
                scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
                render()
            }
            suspend fun click(label: String) {
                val node = nodes().last { it.config.contains(SemanticsActions.OnClick) && tree(it).any { n -> text(n) == label } }
                assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            press("Retry")
            assertEquals(1, retries)
            assertFalse(nodes().any { text(it) == "SMEDIT Log" })
            press(failure)
            assertTrue(nodes().any { text(it) == detail })
            val diagnostic = nodes().single { text(it) == "ERROR: $failure" }.boundsInWindow
            val start = Offset(diagnostic.left + 1f, diagnostic.center.y)
            val end = diagnostic.center
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
            render()
            scene.sendPointerEvent(PointerEventType.Move, end, buttons = PointerButtons(isPrimaryPressed = true))
            render()
            scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary)
            render()
            val command = if (System.getProperty("os.name").contains("Mac", true)) InputEvent.META_DOWN_MASK
                else InputEvent.CTRL_DOWN_MASK
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L,
                command, AwtKeyEvent.VK_C, AwtKeyEvent.CHAR_UNDEFINED)))
            render()
            assertEquals("ERROR: $failure", copied?.text)
            click("Copy all")
            assertEquals((context + detail + "ERROR: $failure").joinToString("\n"), copied?.text)
            history.record("ERROR: later failure")
            awaitComposeValue(render, "Live build output did not arrive") { nodes().find { text(it) == "Errors (3)" } }
            click("Errors (3)")
            assertFalse(nodes().any { text(it).startsWith("[EXPORT]") })
            click("Copy errors")
            assertEquals("$detail\nERROR: $failure\nERROR: later failure", copied?.text)
            click("Close")
            showStatus = false
            render()
            press("Log")
            assertTrue(nodes().any { text(it) == "ERROR: later failure" })
            assertTrue(nodes().any { text(it) == context.last() })
        }
    }
}
