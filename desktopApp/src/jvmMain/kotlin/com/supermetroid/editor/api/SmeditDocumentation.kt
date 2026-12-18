package com.supermetroid.editor.api

/** Application references are identical in a checkout and in the installed
 * editor. Project documentation is only accessed by the project-file tools. */
internal object SmeditDocumentation {
    private fun lines(path: String): List<String> =
        checkNotNull(javaClass.getResourceAsStream("/smedit-docs/$path")) { "Missing SMEDIT reference $path" }
            .bufferedReader().use { it.readLines() }

    private val documents by lazy { lines("index.txt").filter(String::isNotBlank).associateWith(::lines) }

    private data class Entry(val path: String, val line: Int, val text: String, val section: Int) {
        val lower = text.lowercase()
        val heading = text.startsWith('#')
        val words = lower.split(separators).toSet()
    }

    private val separators = Regex("[^a-z0-9]+")
    private val index by lazy {
        documents.flatMap { (path, lines) ->
            var section = 0
            lines.mapIndexedNotNull { i, line ->
                val text = line.trim()
                if (text.startsWith('#')) section = i + 1
                if (text.isBlank()) null else Entry(path, i + 1, text, section)
            }
        }
    }

    fun search(query: String, limit: Int): List<SmeditDocumentationMatch> {
        val phrase = query.trim().lowercase()
        val tokens = phrase.split(separators).filter { it.length >= 2 }.distinct()
        if (tokens.isEmpty()) return emptyList()
        val ranked = index.mapNotNull { entry ->
            val hits = tokens.count { if (it.length <= 2) it in entry.words else it in entry.lower }
            if (hits == 0) return@mapNotNull null
            val exact = if (phrase.length <= 2) phrase in entry.words else phrase in entry.lower
            val score = hits * 30 + (if (exact) 1000 else 0) + (if (entry.heading) 20 else 0) +
                (if (tokens.all { it in entry.path }) 8 else 0)
            entry to score
        }
        return ranked.sortedByDescending { it.second }.asSequence()
            .map { it.first }
            .distinctBy { it.path to it.section }
            .take(limit.coerceIn(1, 100))
            .map { SmeditDocumentationMatch(it.path, it.line, it.text.take(700)) }
            .toList()
    }

    fun read(path: String, startLine: Int, maxLines: Int): SmeditDocumentationExcerpt? {
        val key = path.trim().replace('\\', '/')
        val lines = documents[key] ?: return null
        val from = startLine.coerceAtLeast(1) - 1
        if (from >= lines.size) return null
        val selected = lines.subList(from, minOf(lines.size, from + maxLines.coerceIn(1, 200)))
        return SmeditDocumentationExcerpt(
            path = key,
            startLine = from + 1,
            endLine = from + selected.size,
            text = selected.joinToString("\n").take(30_000),
        )
    }
}
