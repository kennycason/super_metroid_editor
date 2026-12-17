package com.supermetroid.editor.asm

internal data class AllocationSource(val fileId: String, val lineIndex: Int, val name: String)

/** Resolve only authored identities in the current project. Display labels and error text are never parsed. */
internal fun allocationSources(
    segmentId: String,
    sourceMacro: String?,
    assetFile: (String) -> String?,
    source: (String) -> String?,
): List<AllocationSource> {
    fun exact(fileId: String, name: String, matches: (String) -> Boolean): List<AllocationSource> {
        val lines = source(fileId)?.lineSequence() ?: return emptyList()
        val index = lines.withIndex().filter { matches(it.value.trim()) }.singleOrNull()?.index ?: return emptyList()
        return listOf(AllocationSource(fileId, index, name))
    }
    if (sourceMacro != null) {
        val file = when (sourceMacro.substringBefore('_')) {
            "SmeditEnemies" -> ENEMY_SOURCE_FILE
            "SmeditFx", "SmeditDoors", "SmeditSharedDoors" -> FX_SOURCE_FILE
            "SmeditLayout", "SmeditObjects", "SmeditScrolls", "SmeditSelectors" -> PLM_SOURCE_FILE
            else -> return emptyList()
        }
        return exact(file, sourceMacro) { it.substringBefore(';').trimEnd() == "macro $sourceMacro()" }
    }
    if (segmentId.startsWith("checked-hook-helper:")) {
        val file = segmentId.removePrefix("checked-hook-helper:").substringBeforeLast(':')
        val label = segmentId.substringAfterLast(':')
        if (!file.startsWith(ASM_PROJECT_MODULE_PREFIX) || !file.endsWith(".asm")) return emptyList()
        return exact(file, label) { it.substringBefore(';').trimEnd() == "$label:" }
    }
    if (segmentId.startsWith("asm-managed-asset:")) {
        val id = segmentId.removePrefix("asm-managed-asset:")
        val file = assetFile(id) ?: return emptyList()
        return exact(file, id) { it == "; smedit:managed-asset-v1 begin $id" }
    }
    if (segmentId != "asm-managed-code:room-bank8f") return emptyList()
    val text = source(PLM_SOURCE_FILE) ?: return emptyList()
    val routines = AsmRoomSelectorsSource(text).managedPredicates() +
        AsmDoorArrivalsSource(text).routines() + AsmGreyDoorPredicates(text).routines()
    val names = routines.mapTo(hashSetOf()) { it.macroName }
    return text.lineSequence().mapIndexedNotNull { index, line ->
        val macro = line.substringBefore(';').trim().removePrefix("macro ").trim().removeSuffix("()")
        if (macro in names && line.trimStart().startsWith("macro "))
            AllocationSource(PLM_SOURCE_FILE, index, macro) else null
    }.toList()
}
