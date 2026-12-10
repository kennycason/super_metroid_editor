package com.supermetroid.editor.asm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SoundEffectProgram
import com.supermetroid.editor.ui.SoundEffectPrograms
import com.supermetroid.editor.ui.writeBytesAtomically
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files

internal const val SAVED_ASM_MODULE_PREFIX = "library/"
private const val BUNDLED_ASM_MODULE_PREFIX = "bundled/"
private const val MODULE_SOUND_EFFECT_PREFIX = "; SMEDIT sound effect: "

internal data class AsmModuleSource(val id: String, val text: String) {
    val fileName: String get() = id.substringAfter('/')
    val title: String get() = text.lineSequence().firstNotNullOfOrNull { line ->
        line.removePrefix(";").trim().takeIf { line.startsWith(';') && it.startsWith("Project module:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()?.takeIf(String::isNotEmpty)
    } ?: fileName.removeSuffix(".asm").replace('_', ' ')
    val description: String? get() = projectModuleDescription(text)
    val revision: String get() = sha256(text.encodeToByteArray())

    fun soundEffects(): List<SoundEffectProgram> = text.lineSequence()
        .filter { it.startsWith(MODULE_SOUND_EFFECT_PREFIX) }
        .map { line ->
            try {
                Json.decodeFromString<SoundEffectProgram>(line.removePrefix(MODULE_SOUND_EFFECT_PREFIX))
            } catch (problem: IllegalArgumentException) {
                throw IllegalArgumentException("Invalid SMEDIT sound effect in $fileName: ${problem.message}", problem)
            }
        }.toList()
}

/** Only the curated entries are app resources. A saved entry is a portable UTF-8 .asm file. */
internal class AsmModuleLibrary(private val directory: File) {
    companion object {
        val local by lazy { AsmModuleLibrary(File(System.getProperty("user.home"), ".smedit/asm-modules")) }
    }

    private val bundled by lazy {
        linkedMapOf(
            "objectives_pause_screen.asm" to "objectives_pause_screen.asm",
            "metroid_queen.asm" to "metroid_queen_render_probe.asm",
            "simple_hud_mod.asm" to "simple_hud_mod.asm",
            "high_jump_without_boots.asm" to "high_jump_without_boots.asm",
            "checked_hook_demo.asm" to "checked_hook_demo.asm",
        ).map { (name, resource) ->
            val text = requireNotNull(javaClass.getResourceAsStream("/asm-templates/$resource")) {
                "Bundled ASM module $resource is missing."
            }.bufferedReader().use { it.readText() }
            AsmModuleSource(BUNDLED_ASM_MODULE_PREFIX + name, text)
        }.associateBy(AsmModuleSource::id)
    }

    var revision by mutableIntStateOf(0)
        private set

    fun entries(): List<AsmModuleSource> = bundled.values.toList() + directory.listFiles().orEmpty()
        .filter { it.isFile && !Files.isSymbolicLink(it.toPath()) && it.name.isModuleFileName() }
        .sortedBy { it.name.lowercase() }
        .map { AsmModuleSource(SAVED_ASM_MODULE_PREFIX + it.name, it.readText()) }

    fun read(id: String): AsmModuleSource? = bundled[id] ?: id.takeIf { it.startsWith(SAVED_ASM_MODULE_PREFIX) }
        ?.let { savedFile(it).takeIf(File::isFile)?.let { file -> AsmModuleSource(id, file.readText()) } }

    fun editorEntries(): List<AsmModuleSource> = entries()
        .associateBy { it.fileName.lowercase() }.values
        .map { it.copy(id = SAVED_ASM_MODULE_PREFIX + it.fileName) }

    fun editorSource(id: String): AsmModuleSource? =
        read(id) ?: bundled[BUNDLED_ASM_MODULE_PREFIX + id.removePrefix(SAVED_ASM_MODULE_PREFIX)]?.copy(id = id)

    fun includeDirectory(): File = directory

    fun sourceIndex(module: AsmModuleSource, context: AsmReferenceIndex? = null): AsmReferenceIndex =
        AsmSourceParser().parseModule(module, savedFile(module.id), context)

    fun import(file: File): AsmModuleSource {
        require(file.isFile && file.extension.equals("asm", ignoreCase = true)) { "Choose an .asm module file." }
        return saveCopy(file.name, file.readText())
    }

    fun saveCopy(name: String, source: String): AsmModuleSource {
        val id = SAVED_ASM_MODULE_PREFIX + normalizeProjectModuleName(name)
        val existing = read(id)
        require(existing == null || existing.text == source) { "${existing?.fileName} already exists in the library. Use a different name." }
        if (existing != null) return existing
        write(id, expected = null, source = source)
        return AsmModuleSource(id, source)
    }

    @Synchronized
    fun updateSettings(id: String, expected: String, name: String, description: String): String {
        val fileName = normalizeProjectModuleName(name)
        val newId = SAVED_ASM_MODULE_PREFIX + fileName
        val updated = updateProjectModuleMetadata(
            expected, fileName.removeSuffix(".asm").replace('_', ' '),
            normalizeProjectModuleDescription(description),
        )
        check(read(id)?.text == expected) { "${savedFile(id).name} in the Module Library changed after review." }
        if (id == newId) {
            write(id, expected, updated)
        } else {
            require(read(newId) == null) { "$fileName already exists in the Module Library." }
            write(newId, null, updated)
            try {
                write(id, expected, null)
            } catch (problem: Exception) {
                runCatching { write(newId, updated, null) }.exceptionOrNull()?.let(problem::addSuppressed)
                throw problem
            }
        }
        return newId
    }

    @Synchronized
    fun write(id: String, expected: String?, source: String?) {
        val target = savedFile(id)
        val current = target.takeIf(File::isFile)?.readText()
        check(current == expected) { "${target.name} in the Module Library changed after review." }
        if (source == null) {
            Files.delete(target.toPath())
        } else {
            require(source.isNotBlank()) { "ASM module source is empty." }
            AsmModuleSource(id, source).soundEffects()
            require(directory.isDirectory || directory.mkdirs()) { "Could not create the Module Library." }
            writeBytesAtomically(target, source.encodeToByteArray())
        }
        revision++
    }

    private fun savedFile(id: String): File {
        val name = id.removePrefix(SAVED_ASM_MODULE_PREFIX)
        require(id.startsWith(SAVED_ASM_MODULE_PREFIX) && name.isModuleFileName()) { "Invalid saved ASM module id: $id" }
        val file = File(directory, name)
        require(!Files.isSymbolicLink(file.toPath())) { "The Module Library cannot write through a symbolic link." }
        return file
    }
}

private fun String.isModuleFileName(): Boolean = matches(Regex("[A-Za-z0-9_-]{1,80}\\.asm"))

internal fun SmEditProject.withAsmModuleSoundEffects(modules: Sequence<AsmModuleSource>): SmEditProject {
    val programs = soundEffectPrograms.toMutableMap()
    for (module in modules) for (program in module.soundEffects()) {
        val key = SoundEffectPrograms.key(program.library, program.id)
        val existing = programs[key]
        require(existing == null || existing == program) {
            "${module.title} needs sound effect $key, which already has a different program in this build."
        }
        programs[key] = program
    }
    return if (programs == soundEffectPrograms) this else copy(soundEffectPrograms = programs)
}
