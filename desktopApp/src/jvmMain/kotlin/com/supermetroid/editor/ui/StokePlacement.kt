package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset

internal fun EditorState.stokeNeedsFloor(x: Int, y: Int): Boolean =
    workingLevelData != null && layoutPreviewProblem == null && !stokeIsGrounded(x, y)

/** Stoke has an 8 px hitbox radius and probes 2 px down after walking ($A2:8A84). */
internal fun EditorState.stokeIsGrounded(x: Int, y: Int): Boolean {
    val left = (x - 8) shr 4
    val right = (x + 7) shr 4
    val top = (y - 8) shr 4
    val bottom = (y + 7) shr 4
    val probe = (y + 9) shr 4
    if (left < 0 || right >= workingBlocksWide || top < 0 || probe >= workingBlocksTall) return false
    // $A0:BC76 checks bit 15 across the footprint. A slope (type 1) cannot support Stoke.
    return (left..right).any { readBlockWord(it, probe) and 0x8000 != 0 } &&
        (left..right).all { col -> (top..bottom).none { row -> readBlockWord(col, row) and 0x8000 != 0 } }
}

/** Nearest clear landing on regular solid blocks, including off-grid X coordinates. */
internal fun EditorState.nearbyStokeFloor(x: Int, y: Int): IntOffset? {
    if (workingLevelData == null || x !in 0 until workingBlocksWide * 16 || y !in 0 until workingBlocksTall * 16) return null
    val tileX = x / 16
    val tileY = y / 16
    var nearest: IntOffset? = null
    var bestDistance = Int.MAX_VALUE
    fun consider(px: Int, floorRow: Int) {
        val py = floorRow * 16 - 8
        val distance = (px - x) * (px - x) + (py - y) * (py - y)
        if (distance >= bestDistance || px < 8 || px + 7 >= workingBlocksWide * 16) return
        for (col in (px - 8) / 16..(px + 7) / 16) {
            if (readBlockWord(col, floorRow) ushr 12 != 8 || readBlockWord(col, floorRow - 1) ushr 12 != 0) return
        }
        nearest = IntOffset(px, py)
        bestDistance = distance
    }
    for (row in maxOf(1, tileY - 4)..minOf(workingBlocksTall - 1, tileY + 4)) {
        consider(x, row)
        for (col in maxOf(0, tileX - 4)..minOf(workingBlocksWide - 1, tileX + 4)) consider(col * 16 + 8, row)
    }
    return nearest
}
