package com.supermetroid.editor.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class EditorLogEntry(val message: String, val isError: Boolean)

/** One open project. Workers keep the history they started with, even if the editor switches projects. */
internal class EditorLogHistory(
    private val maxEntries: Int = 10_000,
    private val maxCharacters: Int = 2_000_000,
) {
    private val entries = ArrayDeque<EditorLogEntry>()
    private var characters = 0
    private var trimmed = false
    private val changes = MutableStateFlow(0L)
    val revision = changes.asStateFlow()

    /** The exporter usually sends the same diagnostic to the console and the short status bar. */
    @Synchronized
    fun record(message: String, isStatus: Boolean = false): Boolean {
        val text = message.trimEnd()
        if (text.isBlank()) return false
        val previous = entries.lastOrNull()
        if (isStatus && previous != null && previous.echoes(text)) {
            return previous.isError
        }
        val body = text.removePrefix("[EMU] ")
        val error = body.startsWith("ERROR", ignoreCase = true) || body.contains(" error:", ignoreCase = true) ||
            body.contains(" failed:", ignoreCase = true) || errorPrefixes.any { body.startsWith(it, ignoreCase = true) }
        entries.addLast(EditorLogEntry(text, error))
        characters += text.length
        // Keep a single long diagnostic intact, including any continuation lines.
        while (entries.size > 1 && (entries.size > maxEntries || characters > maxCharacters)) {
            characters -= entries.removeFirst().message.length
            trimmed = true
        }
        changes.value++
        return error
    }

    private fun EditorLogEntry.echoes(status: String): Boolean = message == status ||
        message == "ERROR: $status" || message == "WARN: $status" || message == "[ASM-BUILD] $status" ||
        (status == "Save failed" && message.startsWith("Save failed:"))

    /** Only copy the buffer while someone is looking at it. */
    @Synchronized
    fun snapshot(): List<EditorLogEntry> = buildList {
        if (trimmed) add(EditorLogEntry("Earlier messages were trimmed.", false))
        addAll(entries)
    }

    private companion object {
        val errorPrefixes = listOf(
            "Export failed", "Export preview failed", "Export blocked", "Save failed", "Build failed",
            "Save pending ASM", "Wait for ASM sources", "Project changed during save",
            "Could not save", "Failed to", "Enemy edit blocked", "Beam edit blocked", "Boss stats edit blocked",
            "Environmental edit blocked", "Patch edit blocked", "Patch toggle blocked", "Patch synchronization blocked",
            "Source edit blocked", "Source Undo/Redo blocked", "Text edit blocked", "Text restore blocked",
            "Palette edit blocked", "Rotation blocked", "Object edit blocked",
        )
    }
}
