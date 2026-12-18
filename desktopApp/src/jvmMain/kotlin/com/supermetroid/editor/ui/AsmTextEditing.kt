package com.supermetroid.editor.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.supermetroid.editor.asm.AsmCompletionResult

private const val ASM_OPCODE_INDENT = 4
private val ASM_LABEL_ONLY_REGEX = Regex("(?:[A-Za-z_][A-Za-z0-9_.]*:|\\.+[A-Za-z0-9_]+:?)")

internal fun asmApplyCompletion(
    value: TextFieldValue,
    completion: AsmCompletionResult,
    replacement: String,
    caretBacktrack: Int = 0,
): TextFieldValue {
    val start = completion.replaceStart.coerceIn(0, value.text.length)
    val end = completion.replaceEnd.coerceIn(start, value.text.length)
    val updated = value.text.replaceRange(start, end, replacement)
    val caret = (start + replacement.length - caretBacktrack).coerceIn(start, start + replacement.length)
    return TextFieldValue(updated, TextRange(caret))
}

internal fun asmAutomaticCompletionRequested(
    previous: TextFieldValue,
    updated: TextFieldValue,
): Boolean = updated.selection.collapsed && updated.text != previous.text

/** A short tail still needs a full editing window above it, not an isolated few-line page. */
internal fun asmEditPageStartForLine(line: Int, totalLines: Int): Int =
    ((line.coerceAtLeast(0) / ASM_EDIT_PAGE_LINES) * ASM_EDIT_PAGE_LINES)
        .coerceAtMost((totalLines - ASM_EDIT_PAGE_LINES).coerceAtLeast(0))

internal fun asmLineStartOffset(text: String, lineIndex: Int): Int {
    if (lineIndex <= 0) return 0
    var remaining = lineIndex
    text.forEachIndexed { index, character ->
        if (character == '\n' && --remaining == 0) return index + 1
    }
    return text.length
}

internal fun asmLineIndexAtOffset(text: String, requestedOffset: Int): Int =
    text.substring(0, requestedOffset.coerceIn(0, text.length)).count { it == '\n' }

internal fun asmColumnIndexAtOffset(text: String, requestedOffset: Int): Int {
    val offset = requestedOffset.coerceIn(0, text.length)
    val lineStart = if (offset == 0) {
        0
    } else {
        text.lastIndexOf('\n', offset - 1).let { if (it < 0) 0 else it + 1 }
    }
    return offset - lineStart
}

/** Explicit, selection-scoped ASM formatting. Tab inserts to the next
 * four-column stop at a caret; selected lines are indented as a group.
 * Shift-Tab removes up to four leading spaces (or one tab). */
internal fun asmApplyTabIndentation(
    value: TextFieldValue,
    unindent: Boolean,
): TextFieldValue {
    val text = value.text
    val selectionStart = value.selection.min.coerceIn(0, text.length)
    val selectionEnd = value.selection.max.coerceIn(0, text.length)
    val lineStart = if (selectionStart == 0) {
        0
    } else {
        text.lastIndexOf('\n', selectionStart - 1).let { if (it < 0) 0 else it + 1 }
    }

    if (selectionStart == selectionEnd) {
        if (!unindent) {
            val column = selectionStart - lineStart
            val insertion = " ".repeat(ASM_OPCODE_INDENT - column % ASM_OPCODE_INDENT)
            return TextFieldValue(
                text = text.replaceRange(selectionStart, selectionStart, insertion),
                selection = TextRange(selectionStart + insertion.length),
            )
        }
        val removable = asmLeadingIndentLength(text, lineStart)
        if (removable == 0) return value
        val removedBeforeCaret = (selectionStart - lineStart).coerceIn(0, removable)
        return TextFieldValue(
            text = text.removeRange(lineStart, lineStart + removable),
            selection = TextRange(selectionStart - removedBeforeCaret),
        )
    }

    val effectiveEnd = if (selectionEnd > selectionStart && text.getOrNull(selectionEnd - 1) == '\n') {
        selectionEnd - 1
    } else selectionEnd
    val lineStarts = buildList {
        add(lineStart)
        var newline = text.indexOf('\n', lineStart)
        while (newline >= 0 && newline + 1 <= effectiveEnd) {
            add(newline + 1)
            newline = text.indexOf('\n', newline + 1)
        }
    }

    data class Edit(val start: Int, val removed: Int, val inserted: String)
    val edits = lineStarts.mapNotNull { start ->
        if (unindent) {
            val removed = asmLeadingIndentLength(text, start)
            if (removed == 0) null else Edit(start, removed, "")
        } else {
            Edit(start, 0, " ".repeat(ASM_OPCODE_INDENT))
        }
    }
    if (edits.isEmpty()) return value

    val updatedText = StringBuilder(text).apply {
        edits.asReversed().forEach { edit ->
            replace(edit.start, edit.start + edit.removed, edit.inserted)
        }
    }.toString()
    fun mappedOffset(offset: Int): Int {
        var mapped = offset
        edits.forEach { edit ->
            mapped += when {
                edit.inserted.isNotEmpty() && edit.start <= offset -> edit.inserted.length
                edit.removed > 0 && offset > edit.start -> -minOf(edit.removed, offset - edit.start)
                else -> 0
            }
        }
        return mapped.coerceIn(0, updatedText.length)
    }
    val mappedStart = mappedOffset(value.selection.start)
    val mappedEnd = mappedOffset(value.selection.end)
    return TextFieldValue(updatedText, TextRange(mappedStart, mappedEnd))
}

private fun asmLeadingIndentLength(text: String, lineStart: Int): Int {
    if (text.getOrNull(lineStart) == '\t') return 1
    var count = 0
    while (count < ASM_OPCODE_INDENT && text.getOrNull(lineStart + count) == ' ') count++
    return count
}

/** Applies only to a single newline entered by the user. Paste, replacement,
 * and formatter-style rewrites pass through untouched. */
internal fun asmApplyAutomaticIndentation(
    previous: TextFieldValue,
    updated: TextFieldValue,
): TextFieldValue {
    val selectionStart = minOf(previous.selection.start, previous.selection.end)
    val selectionEnd = maxOf(previous.selection.start, previous.selection.end)
    val before = previous.text.substring(0, selectionStart)
    val after = previous.text.substring(selectionEnd)
    val expectedCursor = before.length + 1
    if (
        updated.text != before + "\n" + after ||
        !updated.selection.collapsed ||
        updated.selection.start != expectedCursor
    ) {
        return updated
    }

    val currentLine = before.substringAfterLast('\n')
    val inherited = currentLine.takeWhile { it == ' ' || it == '\t' }
    val code = currentLine.trimStart().substringBefore(';').trimEnd()
    val indentation = if (ASM_LABEL_ONLY_REGEX.matches(code)) {
        if ('\t' in inherited) inherited + "\t" else " ".repeat(maxOf(ASM_OPCODE_INDENT, inherited.length))
    } else {
        inherited
    }
    if (indentation.isEmpty()) return updated

    val text = before + "\n" + indentation + after
    val cursor = expectedCursor + indentation.length
    return updated.copy(text = text, selection = TextRange(cursor))
}
