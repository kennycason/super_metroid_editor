package com.supermetroid.editor.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.v2.ScrollbarAdapter as V2ScrollbarAdapter

internal const val ASM_EDIT_PAGE_LINES = 64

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

internal data class AsmEditPageKey(
    val paneId: Long,
    val fileId: String,
    val editSessionSerial: Long,
    val navigationSerial: Long,
    val startLine: Int,
)

internal class AsmPagedVerticalScrollbarAdapter(
    private val scrollState: ScrollState,
    private val lineHeightPx: Float,
    private val totalLineCount: () -> Int,
    private val pageStartLine: () -> Int,
    private val viewportSizePx: () -> Int,
    private val contentPaddingPx: Float,
    private val requestedOffset: () -> Double?,
    private val onScrollRequested: (Double) -> Unit,
) : V2ScrollbarAdapter {
    override val scrollOffset: Double
        get() = requestedOffset() ?: (pageStartLine() * lineHeightPx.toDouble() + scrollState.value)

    override val contentSize: Double
        get() = totalLineCount() * lineHeightPx.toDouble() + contentPaddingPx

    override val viewportSize: Double
        get() = viewportSizePx().toDouble()

    override suspend fun scrollTo(scrollOffset: Double) {
        onScrollRequested(scrollOffset)
    }
}
