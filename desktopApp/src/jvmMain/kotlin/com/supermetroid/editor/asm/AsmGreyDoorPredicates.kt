package com.supermetroid.editor.asm

import com.supermetroid.editor.rom.SourcePlmResource
import com.supermetroid.editor.rom.RomSegmentKind

private const val MARKER = "; SMEDIT managed grey door predicate v1"
private val namePattern = Regex("SmeditGreyDoorPredicate_[A-Za-z0-9_]+")

internal data class AsmGreyDoorPredicate(override val macroName: String) : AsmManagedBank8FRoutine {
    override val label = "${macroName}_Unlock"

    init {
        require(namePattern.matches(macroName)) { "Invalid managed grey door predicate name." }
    }
}

internal class AsmGreyDoorPredicates(private val text: String) {
    private val definitions by lazy {
        val pattern = Regex("(?m)^macro (SmeditGreyDoorPredicate_[A-Za-z0-9_]+)\\(\\)[ \\t]*(?:;[^\\r\\n]*)?\\r?\\n([\\s\\S]*?)^endmacro[ \\t]*(?:;[^\\r\\n]*)?(?:\\r?\\n|$)")
        pattern.findAll(text).toList().also { matches ->
            require(matches.map { it.groupValues[1] }.distinct().size == matches.size) { "Duplicate grey door predicate definition." }
        }.associateBy { it.groupValues[1] }
    }

    fun routine(symbol: String): AsmGreyDoorPredicate {
        val name = symbol.removeSuffix("_Unlock")
        val predicate = AsmGreyDoorPredicate(name)
        require(symbol == predicate.label) { "Grey door ASM must reference a managed _Unlock symbol." }
        val body = requireNotNull(definitions[name]) { "Missing grey door predicate macro $name." }.groupValues[2]
        validateManagedBank8FBody(name, body, MARKER, emptySet())
        require(body.lineSequence().any { asmCodeBeforeComment(it).trim().equals("rtl", ignoreCase = true) }) {
            "$name must return via RTL with carry set for unlocked."
        }
        return predicate
    }

    fun routines(): List<AsmGreyDoorPredicate> = definitions.keys.map { routine("${it}_Unlock") }

    fun line(symbol: String): Int {
        val definition = definitions.getValue(routine(symbol).macroName)
        return text.take(definition.range.first).count { it == '\n' }
    }
}

internal fun resolveGreyDoorPredicates(
    source: Map<Int, Map<String, SourcePlmResource>>,
    compiled: AsmCompiledBuildBase?,
): Map<String, Int> {
    val names = source.values.flatMap { states ->
        states.values.flatMap { resource -> resource.entries.mapNotNull { it.greyDoorUnlock?.asmPredicate } }
    }.distinct()
    if (names.isEmpty()) return emptyMap()
    val base = requireNotNull(compiled) { "Grey door ASM requires a checked ASM source build." }
    val symbols = AsmWlaSymbolParser.parse(base.compilerSymbols.toString(Charsets.UTF_8)).labels
    return names.associateWith { name ->
        val address = requireNotNull(symbols[name]) { "Missing grey door ASM symbol $name." }
        val end = requireNotNull(symbols["${name}_End"]) { "Missing grey door ASM boundary $name." }
        val pc = requireNotNull(snesLoRomToPc(address))
        val owned = base.segmentPlacements.any { segment ->
            val allocation = segment.allocation
            segment.request.kind == RomSegmentKind.MANAGED_CODE &&
                pc >= allocation.pcOffset && pc + end - address <= allocation.pcOffset + allocation.size
        }
        require(address in 0x8F8000..0x8FFFFF && end in (address + 1)..minOf(address + 1024, 0x900000) && owned) {
            "$name must be inside a checked grey door predicate allocation."
        }
        address
    }
}
