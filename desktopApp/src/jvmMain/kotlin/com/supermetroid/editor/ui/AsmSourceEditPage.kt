package com.supermetroid.editor.ui

internal data class AsmSourceEditPage(
    val startLine: Int,
    val text: String,
    val startOffset: Int,
    private val document: String,
    val totalLineCount: Int,
) {
    val lineCount: Int get() = text.count { it == '\n' } + 1
    fun merge(updatedPageText: String): String = document.replaceRange(startOffset, startOffset + text.length, updatedPageText)
}

/** A pane queries this index when it needs a new window, never on each key.
 * The editor publishes immutable strings, so identity is a cheap revision key.
 * Only the most recently requested document is retained. */
internal class AsmSourcePageIndex {
    private var document: String? = null
    private var starts = IntArray(0)

    fun page(text: String, requestedStartLine: Int, maxLines: Int): AsmSourceEditPage {
        require(maxLines > 0) { "maxLines must be positive" }
        if (document !== text) {
            starts = IntArray(text.count { it == '\n' } + 1)
            var next = 1
            text.forEachIndexed { index, ch -> if (ch == '\n') starts[next++] = index + 1 }
            document = text
        }
        val startLine = requestedStartLine.coerceIn(0, starts.lastIndex)
        val endLine = startLine + minOf(maxLines, starts.size - startLine)
        val startOffset = starts[startLine]
        val endOffset = if (endLine < starts.size) starts[endLine] - 1 else text.length
        return AsmSourceEditPage(startLine, text.substring(startOffset, endOffset), startOffset, text, starts.size)
    }
}
