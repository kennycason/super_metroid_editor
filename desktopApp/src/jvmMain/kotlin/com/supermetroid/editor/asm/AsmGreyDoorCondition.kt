package com.supermetroid.editor.asm

import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.ALL_OF
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.ANY_OF
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.WRAM_EQUALS
import com.supermetroid.editor.data.WramComparison
import com.supermetroid.editor.data.WramReadWidth
import com.supermetroid.editor.rom.SmEditGreyDoors
import com.supermetroid.editor.rom.projectRoomStateCondition

/** Prefix expression in a managed object row. Group operands are their child count. */
internal object AsmGreyDoorCondition {
    fun parse(text: String): ProjectRoomStateCondition {
        val tokens = text.trim().split(Regex("\\s+"))
        require(tokens.size in 1..64) { "Grey door expressions require 1–64 nodes." }
        var index = 0
        fun read(depth: Int): ProjectRoomStateCondition {
            require(depth <= 8 && index < tokens.size) { "Incomplete or overly nested grey door expression." }
            val token = tokens[index++]
            val fields = token.removePrefix("!").split(':', limit = 2)
            val kind = ProjectRoomStateConditionKind.valueOf(fields.first())
            val negated = token.startsWith('!')
            val operand = fields.getOrNull(1)
            if (kind == ALL_OF || kind == ANY_OF) {
                val count = operand?.toIntOrNull()
                require(count != null && count in 2..(tokens.size - index)) { "Grey door groups require a valid child count." }
                return projectRoomStateCondition(kind, negated = negated, children = List(count) { read(depth + 1) })
            }
            if (kind == WRAM_EQUALS) {
                val parts = operand?.split(':').orEmpty()
                require(parts.size in 3..4) { "Expected WRAM_EQUALS:address:BYTE|WORD:value[:mask]." }
                fun literal(index: Int): Int = requireNotNull(AsmPlmDocument.literal(parts[index])) {
                    "Invalid WRAM comparison operand '${parts[index]}'."
                }
                val width = WramReadWidth.valueOf(parts[1])
                val comparison = WramComparison(literal(0), width, literal(2), if (parts.size == 4) literal(3) else width.fullMask)
                return projectRoomStateCondition(kind, negated = negated, wramComparison = comparison)
            }
            val argument = operand?.let { requireNotNull(AsmPlmDocument.literal(it)) { "Invalid grey door condition operand '$it'." } }
            return projectRoomStateCondition(kind, argument, negated = negated).also {
                require(it.argument == argument) { "Missing or unexpected operand on $kind." }
            }
        }
        return read(0).also {
            require(index == tokens.size) { "Extra tokens after the grey door condition." }
            SmEditGreyDoors.validateCondition(it)
        }
    }

    fun render(condition: ProjectRoomStateCondition): String = buildString {
        if (condition.negated) append('!')
        append(condition.kind.name)
        val comparison = condition.wramComparison
        if (comparison != null) {
            fun hex(value: Int, digits: Int) = value.toString(16).uppercase().padStart(digits, '0')
            val digits = comparison.width.byteCount * 2
            append(":$").append(hex(comparison.address, 6)).append(':').append(comparison.width.name)
            append(":$").append(hex(comparison.value, digits))
            if (comparison.mask != comparison.width.fullMask) append(":$").append(hex(comparison.mask, digits))
        } else if (condition.children.isNotEmpty()) {
            append(':').append(condition.children.size)
            condition.children.forEach { append(' ').append(render(it)) }
        } else {
            condition.argument?.let { append(":$").append(it.toString(16).uppercase().padStart(4, '0')) }
        }
    }
}
