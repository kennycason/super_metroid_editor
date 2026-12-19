package com.supermetroid.editor.ui

import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.EnemyChange
import com.supermetroid.editor.data.EnemyUpdate
import com.supermetroid.editor.rom.RomParser.EnemyEntry

/** Replace one placement's consecutive population slots as a single inspector edit. */
internal data class EnemyPlacementEdit(val index: Int, val before: List<EnemyEntry>, val after: List<EnemyEntry>) {
    fun applyTo(entries: List<EnemyEntry>, undo: Boolean = false): List<EnemyEntry>? {
        val expected = if (undo) after else before
        val replacement = if (undo) before else after
        if (index !in 0..entries.size - expected.size || entries.subList(index, index + expected.size) != expected) return null
        if (!undo && before.isEmpty() && index != entries.size) return null // New placements append.
        return entries.take(index) + replacement + entries.drop(index + expected.size)
    }

    fun operation(name: String): EditOperation {
        fun EnemyEntry.change(action: String, offset: Int, original: EnemyEntry? = null) =
            EnemyChange(action, id, x, y, initParam, properties, extra1, extra2, extra3,
                origX = original?.x ?: 0, origY = original?.y ?: 0, origIndex = index + offset)

        return when {
            before.isEmpty() -> EditOperation(name, enemyAdds = after.mapIndexed { i, entry -> entry.change("add", i) })
            // Removing from the end keeps each saved index valid as the ROM exporter replays the deltas.
            after.isEmpty() -> EditOperation(name, enemyRemoves = before.indices.reversed().map { i ->
                before[i].change("remove", i, before[i])
            })
            else -> {
                require(before.size == after.size)
                EditOperation(name, enemyUpdates = before.mapIndexed { i, old ->
                    EnemyUpdate(old.change("update", i, old), after[i].change("update", i, old))
                })
            }
        }
    }

    companion object {
        /** Older unindexed and combined operations retain their original history path. */
        fun fromHistory(op: EditOperation): EnemyPlacementEdit? {
            if (op.edits.isNotEmpty() || op.copy(enemyAdds = emptyList(), enemyRemoves = emptyList(),
                    enemyUpdates = emptyList()).hasNonLayoutChanges()) return null
            val adds = op.enemyAdds
            val removes = op.enemyRemoves.asReversed()
            val updates = op.enemyUpdates
            if (listOf(adds, removes, updates).count { it.isNotEmpty() } != 1) return null
            val original = if (updates.isEmpty()) removes else updates.map { it.old }
            val changed = if (updates.isEmpty()) adds else updates.map { it.new }
            val start = (original.firstOrNull() ?: changed.first()).origIndex ?: return null
            if (listOf(original, changed).any { records -> records.indices.any { records[it].origIndex != start + it } }) return null
            fun EnemyChange.entry() = EnemyEntry(enemyId, x, y, initParam, properties, extra1, extra2, extra3)
            return EnemyPlacementEdit(start, original.map { it.entry() }, changed.map { it.entry() })
        }
    }
}

internal fun EditOperation.enemyPlacementChanges() = enemyAdds + enemyRemoves + enemyUpdates.map { it.new }
