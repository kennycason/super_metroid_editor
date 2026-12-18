package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.TestRomHelper
import java.io.File

/** Explicit maintenance command. The fixture loader verifies the clean ROM's size and SHA-256. */
internal object ExtractVanillaTileDefaults {
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 1) { "Pass the output TSV path." }
        val entries = VanillaTileDefaults.extract(TestRomHelper.requireRomParser())
        val output = File(args.single())
        output.parentFile.mkdirs()
        output.writeText(buildString {
            appendLine("# Vanilla Super Metroid JU tile defaults v1")
            appendLine("# ROM SHA-256 ${TestRomHelper.sha256(TestRomHelper.requireRomBytes())}")
            appendLine("# Unique layouts across all room states. Palette variants share observations.")
            appendLine("# Slope BTS normalized to unflipped artwork. Air, solid and door BTS use zero.")
            appendLine("# Extension offsets omitted. Background-only graphics use air.")
            appendLine("# tileset\tmetatile\ttype\tbts\tsamples\talternatives (first four columns hexadecimal)")
            for (entry in entries) appendLine(listOf(
                entry.tileset.toString(16).padStart(2, '0'), entry.metatile.toString(16).padStart(3, '0'),
                entry.properties.blockType.toString(16), entry.properties.bts.toString(16).padStart(2, '0'),
                entry.samples, entry.alternatives,
            ).joinToString("\t"))
        })
        println("Wrote ${entries.size} vanilla tile defaults to ${output.name}")
    }
}
