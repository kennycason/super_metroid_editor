package com.supermetroid.editor.rom

/** Emits small 65816 routines with checked relative branches. */
internal class AsmBuilder {
    private val bytes = mutableListOf<Int>()
    private val labels = mutableMapOf<String, Int>()
    private val branchFixups = mutableListOf<Pair<Int, String>>()

    fun add(vararg values: Int) {
        for (value in values) bytes.add(value and 0xFF)
    }

    fun word(value: Int) {
        add(value and 0xFF, (value shr 8) and 0xFF)
    }

    fun label(name: String) {
        labels[name] = bytes.size
    }

    fun branch(opcode: Int, label: String) {
        add(opcode)
        branchFixups.add(bytes.size to label)
        add(0x00)
    }

    fun toByteArray(): ByteArray {
        for ((offsetIndex, label) in branchFixups) {
            val target = labels[label] ?: error("missing branch label: $label")
            val relative = target - (offsetIndex + 1)
            require(relative in -128..127) { "branch to $label is out of range: $relative" }
            bytes[offsetIndex] = relative and 0xFF
        }
        return ByteArray(bytes.size) { bytes[it].toByte() }
    }
}
