package com.supermetroid.editor.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue

/** Selection belongs to one pane/document and survives replacing the visible
 * page. Keep its original raw window so a deferred edit can use the same
 * expected-before check as an edit on the visible page. */
internal data class AsmEditorSelection(
    val startLine: Int,
    val startOffset: Int,
    val value: TextFieldValue,
) {
    fun onPage(offset: Int, text: String): TextFieldValue? {
        val delta = startOffset - offset
        if (value.selection.min + delta < 0 || value.selection.max + delta > text.length) return null
        val composition = value.composition?.takeIf { it.min + delta >= 0 && it.max + delta <= text.length }?.shift(delta)
        return TextFieldValue(text, selection = value.selection.shift(delta), composition = composition)
    }

    fun projected() = AsmSourcePresentation(value.text).displayValue(value)

    /** Native cursor navigation uses the measured layout. While parked the
     * layout belongs to a different page, so derive the first move from the
     * actual document, including one viewport on either side of the caret. */
    fun navigate(
        key: Key,
        extend: Boolean,
        viewportLines: Int,
        document: String,
        index: AsmSourcePageIndex,
    ): AsmEditorSelection? {
        val rows = when (key) {
            Key.DirectionUp -> -1
            Key.DirectionDown -> 1
            Key.PageUp -> -viewportLines
            Key.PageDown -> viewportLines
            Key.MoveHome, Key.MoveEnd, Key.DirectionLeft, Key.DirectionRight -> 0
            else -> return null
        }
        val context = viewportLines.coerceAtLeast(1)
        val window = index.page(document, startLine - context, value.text.count { it == '\n' } + 1 + context * 2)
        val raw = onPage(window.startOffset, window.text) ?: return null
        val projection = AsmSourcePresentation(raw.text)
        val display = projection.displayValue(raw)
        val focus = display.selection.end
        val line = asmLineIndexAtOffset(display.text, focus)
        val lineCount = display.text.count { it == '\n' } + 1
        val target = (line + rows).coerceIn(0, lineCount - 1)
        val start = asmLineStartOffset(display.text, target)
        val end = display.text.indexOf('\n', start).let { if (it < 0) display.text.length else it }
        val column = asmColumnIndexAtOffset(display.text, focus)
        val next = when {
            key == Key.DirectionLeft && !extend && !display.selection.collapsed -> display.selection.min
            key == Key.DirectionRight && !extend && !display.selection.collapsed -> display.selection.max
            key == Key.DirectionLeft -> if (focus == 0) 0 else display.text.offsetByCodePoints(focus, -1)
            key == Key.DirectionRight -> if (focus == display.text.length) focus else display.text.offsetByCodePoints(focus, 1)
            key == Key.MoveHome -> start
            key == Key.MoveEnd -> end
            line + rows < 0 -> 0
            line + rows >= lineCount -> display.text.length
            else -> (start + column).coerceAtMost(end)
        }
        val offset = projection.sourceOffset(next)
        val range = if (extend) TextRange(raw.selection.start, offset) else TextRange(offset)
        return AsmEditorSelection(window.startLine, window.startOffset, raw.copy(selection = range))
    }
}

/**
 * When the caret leaves the editing window, keep its bounded, projected text
 * as a non-rendered suffix for native keyboard, clipboard and IME input. The
 * layout and all pointer offsets still address only the visible page. No edit
 * spanning the artificial boundary is ever forwarded to the source buffer.
 */
internal class AsmOffscreenInput(private val visible: String, val caret: TextFieldValue) : OffsetMapping {
    private val prefix = visible + "\n"
    val value = TextFieldValue(
        prefix + caret.text,
        caret.selection.shift(prefix.length),
        caret.composition?.shift(prefix.length),
    )

    override fun originalToTransformed(offset: Int): Int = offset.coerceAtMost(visible.length)
    override fun transformedToOriginal(offset: Int): Int = offset

    fun visibleSelection(updated: TextFieldValue): TextRange? =
        updated.selection.takeIf { updated.text == value.text && it.max <= visible.length }

    fun caretInput(updated: TextFieldValue): TextFieldValue? {
        if (!updated.text.startsWith(prefix)) return null
        if (updated.selection.min < prefix.length) {
            // Select All must never copy both windows or the separator.
            return if (updated.text == value.text && updated.selection.length == value.text.length) {
                caret.copy(selection = TextRange(0, caret.text.length))
            } else null
        }
        return TextFieldValue(
            updated.text.substring(prefix.length),
            updated.selection.shift(-prefix.length),
            updated.composition?.takeIf { it.min >= prefix.length }?.shift(-prefix.length),
        )
    }
}

private fun TextRange.shift(by: Int) = TextRange(start + by, end + by)
