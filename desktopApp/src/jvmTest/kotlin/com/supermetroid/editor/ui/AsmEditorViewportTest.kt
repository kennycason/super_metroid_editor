package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.asm.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.*

/** The editor must scroll a large bank without needing a ROM or touching a user's project. */
@OptIn(ExperimentalComposeUiApi::class)
class AsmEditorViewportTest {
    @TempDir lateinit var directory: File

    @Test fun `reopening a target near EOF keeps preceding context visible`() = runBlocking {
        val state = workspace()
        state.openSource("bank_8F.asm", 15_751)
        withEditor(state) { scene, render ->
            val editor = editableNode(scene)
            val text = editor.config[SemanticsProperties.EditableText].text
            assertTrue(text.lines().size >= 40, "Tail target must not isolate a four-line page: ${text.lines().size} lines")
            val before = visibleLine(scene)
            scene.sendPointerEvent(PointerEventType.Scroll, Offset(300f, 300f), scrollDelta = Offset(0f, -1f))
            render()
            val after = visibleLine(scene)
            assertTrue(before - after in 1..12, "One wheel notch must scroll without jumping a whole page: $before -> $after")
            assertFalse(state.hasUnsavedSourceChanges("bank_8F.asm"))
        }
    }

    @Test fun `wheel scrolling through page boundaries is continuous in both directions`() = runBlocking {
        val state = workspace()
        state.openSource("bank_8F.asm", 15_240)
        withEditor(state) { scene, render ->
            assertTrue(editableNode(scene).config[SemanticsActions.OnClick].action!!.invoke())
            render()
            for (direction in listOf(1f, -1f)) {
                repeat(30) {
                    val before = visibleLine(scene)
                    scene.sendPointerEvent(PointerEventType.Scroll, Offset(300f, 300f), scrollDelta = Offset(0f, direction))
                    render()
                    val after = visibleLine(scene)
                    assertTrue((after - before) * direction in 0f..12f,
                        "Wheel direction $direction skipped or reversed rows: $before -> $after")
                }
            }
            assertFalse(state.hasUnsavedSourceChanges("bank_8F.asm"))
        }
    }

    @Test fun `navigation to an already visible line preserves the user viewport`() = runBlocking {
        val state = workspace()
        state.openSource("bank_8F.asm", 1_000)
        withEditor(state) { scene, render ->
            val before = visibleLine(scene)
            val visibleTarget = before + 8

            // Debugger rows, definitions, and usage results all use openSource.
            // Re-selecting a line already in this viewport must not pin it to
            // the top; the user remains in control of local scrolling.
            state.openSource("bank_8F.asm", visibleTarget, addToHistory = false)
            render()

            assertEquals(before, visibleLine(scene))
            assertEquals(visibleTarget, state.selectedLineIndex)
        }
    }

    @Test fun `ordinary source click moves the caret without moving the viewport`() = runBlocking {
        val state = workspace()
        state.openSource("bank_8F.asm", 1_000)
        withEditor(state) { scene, render ->
            val editor = editableNode(scene)
            assertFalse(editor.config[SemanticsProperties.Focused], "The regression needs the editor to regain focus")
            val position = Offset(editor.positionInRoot.x + 80f, 360f)
            repeat(12) {
                scene.sendPointerEvent(PointerEventType.Scroll, position, scrollDelta = Offset(0f, 1f))
                render()
            }
            val before = visibleLine(scene)
            assertTrue(before > 1_000, "The old caret must be above the viewport before the click: $before")

            scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
            render()

            val afterEditor = editableNode(scene)
            val caret = afterEditor.config[SemanticsProperties.TextSelectionRange].end
            val layout = textLayout(afterEditor)
            val caretLine = layout.getLineForOffset(caret)
            val caretSourceLine = layout.layoutInput.text.text.lines()[caretLine].substringAfterLast(' ').toInt()
            assertTrue(caretSourceLine >= before, "The click must place the caret in the visible viewport: $caretSourceLine < $before")
            assertEquals(
                before,
                visibleLine(scene),
                "Placing the caret must leave scrolling under user control (caret page line $caretLine)",
            )
            assertFalse(state.hasUnsavedSourceChanges("bank_8F.asm"))
        }
    }

    @Test fun `large font five digit gutter has one visual row per source row`() = runBlocking {
        val state = workspace()
        state.openSource("bank_8F.asm", 15_620)
        withEditor(state) { scene, _ ->
            val gutter = nodes(scene).first { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.lineSequence()
                    ?.all { it.toIntOrNull() != null } == true
            }
            val text = gutter.config[SemanticsProperties.Text].single().text
            val layout = textLayout(gutter)
            assertEquals(text.lines().size, layout.lineCount, "Line numbers must not wrap at the largest font size")
            val editor = editableNode(scene)
            val editorLayout = textLayout(editor)
            assertEquals(editorLayout.lineCount, layout.lineCount)
            for (line in listOf(0, 32, 63)) {
                assertEquals(editor.positionInRoot.y + editorLayout.getLineTop(line),
                    gutter.positionInRoot.y + layout.getLineTop(line), 1f, "Gutter row $line must align with its source")
            }
        }
    }

    @Test fun `scrollbar drag reaches end and returns to start without moving source or history`() = runBlocking {
        val state = workspace()
        state.openSource("bank_8F.asm", 0)
        val original = state.sourceEditText("bank_8F.asm")
        val navigation = state.navigationSerial
        withEditor(state) { scene, render ->
            val expected = TextRange(2, 8)
            selectComposeText(expected, render) { editableNode(scene) }
            val scrollbar = nodes(scene).first {
                it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("asm-source-vertical-scrollbar-") == true
            }.boundsInRoot
            val x = scrollbar.center.x
            val top = scrollbar.top + 6f
            val bottom = scrollbar.bottom - 6f
            scene.sendPointerEvent(PointerEventType.Press, Offset(x, top), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, Offset(x, bottom))
            render()
            scene.sendPointerEvent(PointerEventType.Release, Offset(x, bottom), button = PointerButton.Primary)
            render()
            assertTrue(visibleLine(scene) > 15_700, "Dragging the thumb to the bottom must reach the actual end")
            scene.sendPointerEvent(PointerEventType.Press, Offset(x, bottom), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, Offset(x, top))
            render()
            scene.sendPointerEvent(PointerEventType.Release, Offset(x, top), button = PointerButton.Primary)
            render()
            val topLine = visibleLine(scene)
            assertTrue(topLine < 10, "Dragging back to the top must not recenter on the previous target: $topLine")
            assertEquals(original, state.sourceEditText("bank_8F.asm"))
            assertEquals(navigation, state.navigationSerial)
            assertEquals(expected, editableNode(scene).config[SemanticsProperties.TextSelectionRange])
            assertFalse(state.hasUnsavedSourceChanges("bank_8F.asm"))
        }
    }

    @Test fun `wheel alone never retargets the next native keystroke`() = runBlocking<Unit> {
        val state = workspace()
        val file = "bank_8F.asm"
        state.openSource(file, 0)
        val original = state.sourceEditText(file)
        withEditor(state) { scene, render ->
            assertTrue(editableNode(scene).config[SemanticsActions.OnClick].action!!.invoke())
            render()
            selectComposeText(TextRange(3), render) { editableNode(scene) }
            repeat(35) {
                scene.sendPointerEvent(PointerEventType.Scroll, Offset(300f, 300f), scrollDelta = Offset(0f, 1f))
                render()
            }
            assertTrue(visibleLine(scene) > 32)
            assertTrue(editableNode(scene).config[SemanticsProperties.Focused])
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_TYPED, 0L, 0, AwtKeyEvent.VK_UNDEFINED, 'Z')))
            render()
            assertEquals(original.replaceRange(3, 3, "Z"), state.sourceEditText(file))
            assertEquals(TextRange(4), editableNode(scene).config[SemanticsProperties.TextSelectionRange])
            assertTrue(state.undoSourceEdit(file))
            assertEquals(original, state.sourceEditText(file))
        }
    }

    @Test fun `arrow navigation after a wheel gesture starts at the original caret`() = runBlocking<Unit> {
        val state = workspace()
        val file = "bank_8F.asm"
        state.openSource(file, 0)
        val original = state.sourceEditText(file)
        withEditor(state) { scene, render ->
            selectComposeText(TextRange(3), render) { editableNode(scene) }
            repeat(38) {
                scene.sendPointerEvent(PointerEventType.Scroll, Offset(300f, 300f), scrollDelta = Offset(0f, 1f))
                render()
            }
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0, AwtKeyEvent.VK_DOWN, AwtKeyEvent.CHAR_UNDEFINED)))
            render()
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_TYPED, 0L, 0, AwtKeyEvent.VK_UNDEFINED, 'Z')))
            render()
            assertEquals(original.indexOf('\n') + 1 + 3, state.sourceEditText(file).indexOf('Z'))
        }
    }

    @Test fun `offscreen replacement uses the selected projected text and preserves raw annotations`() = runBlocking<Unit> {
        val file = "bank_8F.asm"
        val raw = "LDA #1 ;A08000; Load counter\r\n" + (1..500).joinToString("\r\n") { "; source line $it" }
        val state = workspace(raw)
        state.openSource(file, 0)
        withEditor(state) { scene, render ->
            val visible = AsmSourcePresentation(raw).text
            val start = visible.indexOf("Load counter")
            selectComposeText(TextRange(start, start + 4), render) { editableNode(scene) }
            repeat(38) {
                scene.sendPointerEvent(PointerEventType.Scroll, Offset(300f, 300f), scrollDelta = Offset(0f, 1f))
                render()
            }
            val node = editableNode(scene)
            assertTrue(node.config[SemanticsActions.InsertTextAtCursor].action!!.invoke(AnnotatedString("Set")))
            render()
            assertEquals(raw.replace("Load counter", "Set counter"), state.sourceEditText(file))
            assertTrue(state.undoSourceEdit(file))
            assertEquals(raw, state.sourceEditText(file))
        }
    }

    @Test fun `clicking the newly visible page deliberately moves the insertion point`() = runBlocking<Unit> {
        val state = workspace()
        val file = "bank_8F.asm"
        state.openSource(file, 0)
        val original = state.sourceEditText(file)
        withEditor(state) { scene, render ->
            selectComposeText(TextRange(3), render) { editableNode(scene) }
            repeat(38) {
                scene.sendPointerEvent(PointerEventType.Scroll, Offset(300f, 300f), scrollDelta = Offset(0f, 1f))
                render()
            }
            val editor = editableNode(scene)
            val position = Offset(editor.positionInRoot.x + 80f, 360f)
            val layout = textLayout(editor)
            val clicked = layout.getOffsetForPosition(position - editor.positionInRoot)
            val firstLine = layout.layoutInput.text.text.substringBefore('\n')
            val expected = original.indexOf("$firstLine\n") + clicked
            assertTrue(expected > 500)
            scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
            render()
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_TYPED, 0L, 0, AwtKeyEvent.VK_UNDEFINED, 'Z')))
            render()
            assertEquals(expected, state.sourceEditText(file).indexOf('Z'))
        }
    }

    @Test fun `typing at a window boundary keeps the inserted line visible and preserves following source`() = runBlocking {
        val state = workspace()
        state.openSource("bank_8F.asm", 63, columnIndex = "; source line 63".length)
        val original = state.sourceEditText("bank_8F.asm")
        withEditor(state) { scene, render ->
            val node = editableNode(scene)
            assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
            // Let Compose handle the focus scroll on the current page before entering text.
            render()
            val focused = awaitComposeValue(render, "The source field did not receive focus") {
                editableNode(scene).takeIf { it.config[SemanticsProperties.Focused] }
            }
            assertTrue(focused.config[SemanticsActions.InsertTextAtCursor].action!!.invoke(AnnotatedString("\n")))
            render()
            assertEquals(original.replace("; source line 63\n", "; source line 63\n\n"), state.sourceEditText("bank_8F.asm"))
            val editor = editableNode(scene)
            val layout = textLayout(editor)
            val selection = editor.config[SemanticsProperties.TextSelectionRange]
            val cursor = layout.getCursorRect(selection.end)
            val caretY = editor.positionInRoot.y + cursor.top
            assertTrue(caretY in 60f..780f, "Typing across the window boundary must keep the new caret visible: $caretY")
        }
    }

    @Test fun `gutter cycles without source changes and missing addresses stay blank`() = runBlocking {
        val raw = "LDA #1 ;A08000; Load counter\nSTA \$12\nRTL ;A08005;"
        val state = workspace(raw)
        state.openSource("bank_8F.asm", 0)
        val navigation = state.navigationSerial
        withEditor(state) { scene, render ->
            val expected = "LDA #1 ; Load counter\nSTA \$12\nRTL "
            fun toggle() = nodes(scene).first { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("asm-source-gutter-toggle-") == true }
            fun addressNode() = nodes(scene).first { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("asm-source-addresses-") == true }
            assertEquals(expected, editableNode(scene).config[SemanticsProperties.EditableText].text)
            assertTrue(nodes(scene).none { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "↻" in it.text } },
                "There must be no gutter header button or visible mode label")
            assertTrue(editableNode(scene).config[SemanticsActions.OnClick].action!!.invoke()); render()
            val selection = editableNode(scene).config[SemanticsProperties.TextSelectionRange]
            repeat(3) { step ->
                val target = toggle()
                val layout = textLayout(editableNode(scene))
                // Click blank space below EOF, a row with no address, then the
                // right-hand address column in Both mode. All are the same target.
                val localY = when (step) {
                    0 -> target.size.height - 12f
                    1 -> editableNode(scene).positionInRoot.y - target.positionInRoot.y + layout.getLineTop(1) + 4f
                    else -> editableNode(scene).positionInRoot.y - target.positionInRoot.y + layout.getLineTop(2) + 4f
                }
                val position = target.positionInRoot + Offset(target.size.width - 3f, localY)
                scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
                render()
                assertEquals(listOf(AsmSourceGutterMode.ADDRESSES, AsmSourceGutterMode.BOTH, AsmSourceGutterMode.LINES)[step], state.sourceGutterMode)
                if (step < 2) {
                    assertEquals("A08000\n\nA08005", addressNode().config[SemanticsProperties.Text].single().text)
                    val code = editableNode(scene)
                    val addresses = addressNode()
                    assertEquals(textLayout(code).lineCount, textLayout(addresses).lineCount)
                    for (line in 0..2) assertEquals(code.positionInRoot.y + textLayout(code).getLineTop(line),
                        addresses.positionInRoot.y + textLayout(addresses).getLineTop(line), 1f)
                }
                assertEquals(raw, state.sourceEditText("bank_8F.asm"))
                assertFalse(state.hasUnsavedSourceChanges("bank_8F.asm"))
                assertEquals(navigation, state.navigationSerial)
                assertEquals(selection, editableNode(scene).config[SemanticsProperties.TextSelectionRange])
                assertTrue(editableNode(scene).config[SemanticsProperties.Focused], "Gutter clicks must not take typing focus")
            }
        }
    }

    @Test fun `native arrows and backspace cross hidden annotation in one step and undo restores exact source`() = runBlocking {
        val raw = "LDA #1 ;A08000;\n : STA \$12 ;A08003;"
        val state = workspace(raw)
        state.openSource("bank_8F.asm", 0)
        withEditor(state) { scene, render ->
            suspend fun select(offset: Int) {
                val node = editableNode(scene)
                assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
                // Establish BasicTextField focus before changing its selection.
                // Combining both semantics actions in one frame races the native
                // editing processor on Windows and can reset the caret to zero.
                render()
                assertTrue(node.config[SemanticsActions.SetSelection].action!!.invoke(offset, offset, false))
                render()
                assertEquals(offset, editableNode(scene).config[SemanticsProperties.TextSelectionRange].end)
            }
            suspend fun key(code: Int) {
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0, code, AwtKeyEvent.CHAR_UNDEFINED)))
                render()
            }
            val lineEnd = "LDA #1 ".length
            select(lineEnd)
            key(AwtKeyEvent.VK_RIGHT)
            assertEquals(lineEnd + 1, editableNode(scene).config[SemanticsProperties.TextSelectionRange].end)
            key(AwtKeyEvent.VK_LEFT)
            assertEquals(lineEnd, editableNode(scene).config[SemanticsProperties.TextSelectionRange].end)
            select(lineEnd + 1)
            key(AwtKeyEvent.VK_BACK_SPACE)
            assertEquals("LDA #1  : STA \$12 ;A08000;", state.sourceEditText("bank_8F.asm"))
            assertTrue(state.undoSourceEdit("bank_8F.asm")); render()
            assertEquals(raw, state.sourceEditText("bank_8F.asm"))
            assertEquals(AsmSourcePresentation(raw).text, editableNode(scene).config[SemanticsProperties.EditableText].text)
            assertTrue(state.redoSourceEdit("bank_8F.asm")); render()
            assertEquals("LDA #1  : STA \$12 ;A08000;", state.sourceEditText("bank_8F.asm"))
        }
    }

    @Test fun `wheel scrolling over the gutter still scrolls project and reference source`() = runBlocking {
        for (reference in listOf(false, true)) {
            val state = workspace()
            if (reference) state.showReferenceWorkspace()
            state.openSource("bank_8F.asm", 0)
            withEditor(state) { scene, render ->
                fun scrollOffset() = nodes(scene).first { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }
                    .config[SemanticsProperties.VerticalScrollAxisRange].value()
                val gutter = nodes(scene).single { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("asm-source-gutter-toggle-") == true }
                val before = scrollOffset()
                scene.sendPointerEvent(PointerEventType.Scroll, gutter.positionInRoot + Offset(4f, 80f), scrollDelta = Offset(0f, 1f))
                render()
                assertTrue(scrollOffset() > before, "The gutter must forward wheel scrolling in reference=$reference")
                assertEquals(AsmSourceGutterMode.LINES, state.sourceGutterMode)
                assertFalse(state.hasUnsavedSourceChanges("bank_8F.asm"))
            }
        }
    }

    @Test fun `breakpoint lane is independent from the display gutter and reveals unavailable debugger state`() = runBlocking {
        val raw = "LDA #1\nRTL"
        val state = workspace(raw)
        state.openSource("bank_8F.asm", 0)
        withEditor(state) { scene, render ->
            val lane = nodes(scene).single {
                it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("asm-breakpoint-gutter-") == true
            }
            val before = state.debuggerRequestSerial
            val position = lane.positionInRoot + Offset(lane.size.width / 2f, 12f)
            scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
            render()

            assertEquals(before + 1, state.debuggerRequestSerial)
            assertEquals(AsmSourceGutterMode.LINES, state.sourceGutterMode)
            assertEquals(raw, state.sourceEditText("bank_8F.asm"))
            assertFalse(state.hasUnsavedSourceChanges("bank_8F.asm"))
        }
    }

    @Test fun `horizontally hidden gutter cannot intercept clicks on source code`() = runBlocking {
        val raw = (0 until 1000).joinToString("\n") { "; " + "x".repeat(160) + " source line $it" }
        val state = workspace(raw)
        state.openSource("bank_8F.asm", 0)
        withEditor(state) { scene, render ->
            val gutter = nodes(scene).single { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("asm-source-gutter-toggle-") == true }
            val position = gutter.positionInRoot + Offset(4f, 10f)
            scene.sendPointerEvent(PointerEventType.Scroll, position, scrollDelta = Offset(100f, 0f))
            render()
            assertTrue(editableNode(scene).positionInRoot.x < 0f, "Horizontal scrolling must move the gutter out of view")
            scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
            render()
            assertEquals(AsmSourceGutterMode.LINES, state.sourceGutterMode)
            assertTrue(editableNode(scene).config[SemanticsProperties.Focused])
            assertEquals(raw, state.sourceEditText("bank_8F.asm"))
        }
    }

    @Test fun `copy and comment edits use visible text while stored source retains annotation`() = runBlocking {
        val raw = "LDA #1 ;A08000; Load counter\nRTL ;A08003;"
        val state = workspace(raw)
        state.openSource("bank_8F.asm", 0)
        var clipboardText: AnnotatedString? = null
        val clipboard = object : ClipboardManager {
            override fun getText(): AnnotatedString? = clipboardText
            override fun setText(annotatedString: AnnotatedString) { clipboardText = annotatedString }
        }
        withHeadlessComposeScene(Constraints.fixed(1000, 800), content = {
            CompositionLocalProvider(LocalClipboardManager provides clipboard) { ViewportEditor(state) }
        }) { scene, render ->
            suspend fun select(start: Int, end: Int) = selectComposeText(TextRange(start, end), render) { editableNode(scene) }
            val visible = AsmSourcePresentation(raw).text
            val selected = select(0, visible.length)
            assertTrue(selected.config[SemanticsActions.CopyText].action!!.invoke()); render()
            assertEquals(visible, clipboardText?.text)
            val start = visible.indexOf("Load counter")
            select(start, start + "Load counter".length)
            assertTrue(editableNode(scene).config[SemanticsActions.InsertTextAtCursor].action!!.invoke(AnnotatedString("Initialize counter"))); render()
            assertEquals(raw.replace("Load counter", "Initialize counter"), state.sourceEditText("bank_8F.asm"))
            assertTrue(state.undoSourceEdit("bank_8F.asm")); render()
            assertEquals(raw, state.sourceEditText("bank_8F.asm"))
            assertTrue(state.redoSourceEdit("bank_8F.asm")); render()
        }
        assertTrue(state.saveSource("bank_8F.asm"), state.error)
        assertEquals(raw.replace("Load counter", "Initialize counter"),
            File(state.projectWorkspace!!.root, "overrides/src/bank_8F.asm").readText())
        assertEquals(raw, File(state.projectWorkspace!!.originalDirectory, "src/bank_8F.asm").readText())
    }

    @Test fun `middle click navigation after earlier hidden tags uses authoritative source offsets`() = runBlocking {
        val raw = "Target:\nRTL ;8F8000;\n\nCaller:\nJSL Target ;8F8001;"
        val state = workspace(raw)
        state.openSource("bank_8F.asm", 4)
        withEditor(state) { scene, render ->
            val field = editableNode(scene)
            val layout = textLayout(field)
            val position = layout.getBoundingBox(layout.layoutInput.text.text.lastIndexOf("Target") + 2).center + field.positionInRoot
            scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Tertiary)
            render()
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Tertiary)
            render()
            assertEquals(0, state.selectedLineIndex)
            assertEquals("bank_8F.asm", state.selectedFileId)
            assertEquals(raw, state.sourceEditText("bank_8F.asm"))
            assertFalse(state.hasUnsavedSourceChanges("bank_8F.asm"))
        }
    }

    @Test fun `reference viewer uses the same projection and retains the gutter mode across workspace changes`() = runBlocking {
        val raw = "LDA #1 ;8F8000; useful comment\nRTL ;8F8003;"
        val state = workspace(raw)
        state.showReferenceWorkspace()
        state.openSource("bank_8F.asm", 0)
        state.sourceGutterMode = AsmSourceGutterMode.BOTH
        withEditor(state) { scene, render ->
            assertEquals(AsmWorkspaceKind.REFERENCE, state.workspaceKind)
            assertTrue(nodes(scene).none { it.config.contains(SemanticsProperties.EditableText) })
            val texts = nodes(scene).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
            assertContains(texts, "LDA #1 ; useful comment")
            assertContains(texts, "8F8000")
            assertTrue(texts.none { ";8F8000;" in it })
            val gutter = nodes(scene).single { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("asm-source-gutter-toggle-") == true }
            val position = gutter.positionInRoot + Offset(gutter.size.width - 3f, gutter.size.height - 12f)
            scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
            render()
            assertEquals(AsmSourceGutterMode.LINES, state.sourceGutterMode)
            state.showProjectWorkspace(); render()
            assertEquals(AsmSourceGutterMode.LINES, state.sourceGutterMode)
            assertEquals(AsmSourcePresentation(raw).text, editableNode(scene).config[SemanticsProperties.EditableText].text)
            assertEquals(raw, state.sourceEditText("bank_8F.asm"))
        }
    }

    @Test fun `vanilla log opens the right-clicked origin in project and reference source`() = runBlocking<Unit> {
        val file = "bank_8F.asm"
        val raw = "RTL ;8F8000;\nNOP ;8F8026;\ndb \";8F8058;\""
        val state = workspace(raw)
        state.openSource(file, 0)
        val draft = "NewLabel:\n" + raw.replace("NOP", "CLC")
        assertTrue(state.updateSourceEditText(file, draft))
        withHeadlessComposeScene(Constraints.fixed(1000, 430), content = { ViewportEditor(state) }) { scene, render ->
            fun menuAction() = nodes(scene).firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "P.JBoy" in it.text }
            }
            suspend fun rightClick(position: Offset) {
                scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Secondary)
                scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Secondary)
                render()
            }
            suspend fun openLog(position: Offset) {
                rightClick(position)
                val item = assertNotNull(menuAction(), "Missing vanilla bank log in ${state.workspaceKind}")
                val button = generateSequence(item) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
                val rows = button.parent!!.children.filter { it.config.contains(SemanticsActions.OnClick) }
                assertEquals(button.id, rows.last().id, "The vanilla bank log belongs at the bottom")
                if (state.workspaceKind == AsmWorkspaceKind.PROJECT) {
                    val labels = rows.map { row -> row.children.first().config[SemanticsProperties.Text].first().text }
                    val actions = listOf("Undo", "Redo", "Find in this file", "Go to Definition", "Find Usages",
                        "Show Completions", "Split View", "Open Debugger")
                    assertEquals(actions, labels.filter { it in actions })
                    val menu = button.parent!!
                    val scroll = menu.config[SemanticsProperties.VerticalScrollAxisRange]
                    assertTrue(scroll.maxValue() > 0f, "A short editor window should have a scrollable menu")
                    assertTrue(menu.config[SemanticsActions.ScrollBy].action!!.invoke(0f, scroll.maxValue()))
                    render()
                }
                assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            fun projectPosition(token: String): Offset {
                val field = editableNode(scene)
                val layout = textLayout(field)
                return layout.getBoundingBox(layout.layoutInput.text.text.indexOf(token)).center + field.positionInRoot
            }

            openLog(projectPosition("CLC"))
            val firstRequest = assertNotNull(state.bankLogRequest)
            assertEquals("https://patrickjohnston.org/bank/8F#8026", firstRequest.url)
            rightClick(projectPosition("db "))
            assertNull(menuAction(), "A tag inside a string has no vanilla origin")
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0, AwtKeyEvent.VK_ESCAPE, AwtKeyEvent.CHAR_UNDEFINED)))
            render()
            assertEquals(draft, state.sourceEditText(file))
            assertTrue(state.undoSourceEdit(file))
            assertEquals(raw, state.sourceEditText(file))
            state.showReferenceWorkspace()
            state.openSource(file, 0)
            render()
            val line = nodes(scene).single { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.trim() == "NOP" }
            }
            openLog(line.positionInRoot + Offset(4f, line.size.height / 2f))
            val secondRequest = assertNotNull(state.bankLogRequest)
            assertEquals(firstRequest.url, secondRequest.url)
            assertNotSame(firstRequest, secondRequest, "Reopening the same address should raise the viewer")
            rightClick(line.positionInRoot + Offset(4f, line.size.height * 4f))
            assertNull(menuAction(), "Blank space below the last row has no vanilla origin")
            assertFalse(state.hasUnsavedSourceChanges(file))
        }
    }

    @Test fun `vanilla log URLs follow published bank boundaries`() {
        val root = "https://patrickjohnston.org/bank/"
        assertEquals(root + "A9#F208", asmVanillaBankLogUrl("a9f208"))
        assertEquals(root + "95#EE21", asmVanillaBankLogUrl("99EE21"))
        assertEquals(root + "B9#C620", asmVanillaBankLogUrl("BAC620"))
        assertEquals(root + "BA#C629", asmVanillaBankLogUrl("BAC629"))
        assertEquals(root + "BA#8DA9", asmVanillaBankLogUrl("C18DA9"))
        assertEquals(root + "C1#B6F6", asmVanillaBankLogUrl("C1B6F6"))
        assertEquals(root + "C1#A75E", asmVanillaBankLogUrl("C2A75E"))
        assertEquals(root + "C2#AD7C", asmVanillaBankLogUrl("C2AD7C"))
        assertEquals(root + "CF", asmVanillaBankLogUrl("DED1C0"))
        for (outsideLogs in listOf(null, "F208", "ZZF208", "807FFF", "7EF208", "B88000", "E08000")) {
            assertNull(asmVanillaBankLogUrl(outsideLogs), outsideLogs)
        }
    }

    @Test fun `explicit completion after scrolling replaces the original token`() = runBlocking<Unit> {
        val raw = "Target:\nRTL ;8F8000;\nCaller:\nJSL Tar ;8F8001;\n" + (1..500).joinToString("\n") { "; line $it" }
        val state = workspace(raw)
        state.openSource("bank_8F.asm", 3, columnIndex = 7)
        withEditor(state) { scene, render ->
            assertTrue(editableNode(scene).config[SemanticsActions.OnClick].action!!.invoke())
            render()
            repeat(38) {
                scene.sendPointerEvent(PointerEventType.Scroll, Offset(300f, 300f), scrollDelta = Offset(0f, 1f))
                render()
            }
            assertTrue(visibleLine(scene) > 32)
            val modifier = if (System.getProperty("os.name").contains("Mac", true)) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifier, AwtKeyEvent.VK_TAB, AwtKeyEvent.CHAR_UNDEFINED)))
            render()
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0, AwtKeyEvent.VK_ENTER, '\n')))
            render()
            assertEquals(raw.replace("JSL Tar ", "JSL Target "), state.sourceEditText("bank_8F.asm"))
            assertTrue(state.undoSourceEdit("bank_8F.asm"))
            assertEquals(raw, state.sourceEditText("bank_8F.asm"))
        }
    }

    @Test fun `completion after hidden tags replaces the raw token and preserves its annotation`() = runBlocking {
        val raw = "Target:\nRTL ;8F8000;\nCaller:\nJSL Tar ;8F8001;"
        val state = workspace(raw)
        state.openSource("bank_8F.asm", 3, columnIndex = 7)
        state.sourceGutterMode = AsmSourceGutterMode.BOTH
        withEditor(state) { scene, render ->
            assertTrue(editableNode(scene).config[SemanticsActions.OnClick].action!!.invoke()); render()
            val modifier = if (System.getProperty("os.name").contains("Mac", true)) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifier, AwtKeyEvent.VK_TAB, AwtKeyEvent.CHAR_UNDEFINED)))
            render()
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0, AwtKeyEvent.VK_ENTER, '\n')))
            render()
            assertEquals(raw.replace("JSL Tar ", "JSL Target "), state.sourceEditText("bank_8F.asm"))
            assertEquals(AsmSourcePresentation(state.sourceEditText("bank_8F.asm")).text,
                editableNode(scene).config[SemanticsProperties.EditableText].text)
            assertTrue(state.undoSourceEdit("bank_8F.asm")); render()
            assertEquals(raw, state.sourceEditText("bank_8F.asm"))
        }
    }

    private suspend fun workspace(bankText: String? = null) = asmEditorTestWorkspace(directory, bankText)

    private suspend fun withEditor(
        state: AsmWorkspaceState,
        test: suspend (ComposeScene, suspend () -> Unit) -> Unit,
    ) = withHeadlessComposeScene(Constraints.fixed(1000, 800), content = { ViewportEditor(state) }, test = test)

    @Composable
    private fun ViewportEditor(state: AsmWorkspaceState) {
        val theme = remember { EditorThemeState().apply { fontSize.value = FontSize.LARGER } }
        CompositionLocalProvider(LocalEditorTheme provides theme) {
            MaterialTheme { AsmWorkspaceCanvas(state) }
        }
    }

    private fun nodes(scene: ComposeScene): List<SemanticsNode> {
        fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)
        return scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
    }

    private fun editableNode(scene: ComposeScene) = nodes(scene).first { it.config.contains(SemanticsProperties.EditableText) }

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
        return layouts.single()
    }

    private fun visibleLine(scene: ComposeScene): Int {
        val node = editableNode(scene)
        val layout = textLayout(node)
        val localLine = layout.getLineForVerticalPosition((70f - node.positionInRoot.y).coerceAtLeast(0f))
        return layout.layoutInput.text.text.lines()[localLine].substringAfterLast(' ').toInt()
    }
}

internal suspend fun asmEditorTestWorkspace(directory: File, bankText: String? = null): AsmWorkspaceState {
    val root = File(directory, "reference")
    val src = File(root, "src").apply { mkdirs() }
    val data = File(root, "data").apply { mkdirs() }
    File(src, "main.asm").writeText("incsrc bank_8F.asm\n")
    File(src, "bank_8F.asm").writeText(bankText ?: (0 until 15_754).joinToString("\n") { "; source line $it" })
    val reference = AsmReferenceWorkspace(root,
        AsmReferenceMetadata(AsmReferenceContract.REPOSITORY_URL, AsmReferenceContract.COMMIT,
            "test", "test.sfc", "ab".repeat(32), 0x300000, 0),
        AsmSourceParser().parse(src, data, emptyList()))
    val projectFile = File(directory, "Test.smedit").apply { writeText("{}") }
    val repository = AsmProjectWorkspaceRepository(emptyList(), emptyList())
    repository.initialize(projectFile.path, reference)
    // Bind a new workspace, as when the app reopens a saved project.
    return AsmWorkspaceState(projectRepository = repository, installedReferenceLoader = { reference }).also {
        it.bindProject(projectFile.path, true)
        it.loadInstalled()
    }
}
