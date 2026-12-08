package com.supermetroid.editor.rom

/** Geometry of the gate body and shot switch drawn by bank $84's gate PLMs. */
object ShotGate {
    const val BODY_LENGTH = 4

    /** Direction of the bars from the gate's anchor, or null for a non-body PLM. */
    fun bodyStepY(plmId: Int): Int? = when (plmId) {
        0xC826, 0xC82A -> 1
        0xC82E, 0xC832 -> -1
        else -> null
    }

    fun isClosedBody(plmId: Int): Boolean = plmId == 0xC82A || plmId == 0xC832

    fun switchOffsetX(plm: RomParser.PlmEntry): Int? {
        if (plm.id != 0xC836 && plm.id != 0xC83A) return null
        if (plm.param !in 0..14 || plm.param % 2 != 0) return null
        return if (plm.param and 2 == 0) -1 else 1
    }

    fun coversBeyondAnchor(plm: RomParser.PlmEntry, x: Int, y: Int): Boolean {
        val switchOffset = switchOffsetX(plm)
        if (switchOffset != null) return x == plm.x + switchOffset && y == plm.y
        if (!isClosedBody(plm.id) || x != plm.x) return false
        val step = bodyStepY(plm.id) ?: return false
        return (y - plm.y) * step in 1..BODY_LENGTH
    }
}
