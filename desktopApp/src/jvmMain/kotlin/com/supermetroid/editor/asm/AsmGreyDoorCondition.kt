package com.supermetroid.editor.asm

import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.ALL_OF
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.ANY_OF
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
        if (condition.children.isNotEmpty()) {
            append(':').append(condition.children.size)
            condition.children.forEach { append(' ').append(render(it)) }
        } else {
            condition.argument?.let { append(":$").append(it.toString(16).uppercase().padStart(4, '0')) }
        }
    }
}
