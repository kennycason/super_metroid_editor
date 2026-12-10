package com.supermetroid.editor.asm

import java.io.File
import java.nio.file.Files
import java.time.Instant

internal class AsmModuleAssembler(private val toolchain: AsmToolchain = AsmToolchain()) {
    fun assemble(
        module: AsmModuleSource,
        library: AsmModuleLibrary,
        workspace: AsmReferenceWorkspace?,
        compiledSymbols: AsmCompiledSymbols?,
        romBody: ByteArray?,
        onProgress: (String) -> Unit = {},
    ): AsmBuildReport {
        val directory = Files.createTempDirectory("smedit-asm-module-").toFile()
        try {
            val asar = toolchain.resolve(workspace?.root ?: directory, onProgress)
            val sourceRoot = workspace?.root?.resolve("src")
            val moduleIndex = library.sourceIndex(module)
            val helpers = listOf("macros.asm", "labels.asm", "memory.asm")
                .mapNotNull { sourceRoot?.resolve(it)?.takeIf(File::isFile) }
            val explicitIncludes = module.text.lineSequence().mapNotNull(::asmSourceInclude)
                .map { it.path.replace('\\', '/').substringAfterLast('/') }.toSet()
            val addresses = linkedMapOf<String, Int>()
            val helperIds = helpers.mapTo(hashSetOf(), File::getName)
            val helperNames = workspace?.index?.labels.orEmpty().asSequence()
                .filter { it.fileId in helperIds }.mapTo(hashSetOf(), AsmLabel::name)
            val localNames = moduleIndex.labels.mapTo(hashSetOf(), AsmLabel::name)
            val index = workspace?.index
            if (index != null) {
                val exported = index.labels.filter { it.localScope == null && ASM_GLOBAL_IDENTIFIER.matches(it.name) }
                exported.groupBy(AsmLabel::name).forEach { (name, declarations) ->
                    val label = declarations.singleOrNull() ?: return@forEach
                    if (name in localNames || name in helperNames) return@forEach
                    val address = compiledSymbols?.labels?.get(name)
                        ?: index.addressAtlas.exactAt(label.fileId, label.lineIndex).map { it.snesAddress }.distinct().singleOrNull()
                    if (address != null) addresses[name] = address
                }
            }

            val moduleFile = directory.resolve("src/${module.id}")
            moduleFile.parentFile.mkdirs()
            moduleFile.writeText(module.text)
            val entry = directory.resolve("src/assemble.asm")
            entry.bufferedWriter().use { writer ->
                writer.appendLine("lorom")
                writer.appendLine("math pri on")
                writer.appendLine("!FEATURE_KEEP_UNREFERENCED ?= 1")
                writer.appendLine("!DEBUG ?= 1")
                writer.appendLine("!PAL ?= 0")
                writer.appendLine("!FPS ?= 1")
                writer.appendLine("!SPF ?= 1")
                writer.appendLine("!ANCHOR_LABELS ?= 1")
                writer.appendLine("pushpc")
                helpers.forEach { helper ->
                    val staged = entry.parentFile.resolve(helper.name)
                    helper.copyTo(staged)
                    if (staged.name !in explicitIncludes) writer.appendLine("incsrc \"${staged.name}\"")
                }
                writer.appendLine("pullpc")
                addresses.forEach { (name, address) ->
                    writer.appendLine("$name = $${address.toString(16).padStart(6, '0')}")
                }
                writer.appendLine("incsrc \"${module.id}\"")
            }
            val rom = directory.resolve("module.sfc")
            rom.writeBytes(romBody ?: ByteArray(AsmProjectCompiler.ASM_ROM_SIZE) { 0xFF.toByte() })
            val symbolFile = directory.resolve("module.sym")
            val includes = listOfNotNull(library.includeDirectory(), sourceRoot?.resolve("project"), sourceRoot)
                .filter(File::isDirectory)
            onProgress("Assembling ${module.fileName}…")
            val result = runProcess(
                command = listOf(asar.absolutePath, "--no-title-check", "--symbols=wla", "--symbols-path=${symbolFile.name}") +
                    includes.map { "-I${it.absolutePath}" } + listOf("src/${entry.name}", rom.name),
                workingDirectory = directory,
                timeoutMinutes = 1,
            )
            val diagnostics = AsmBuildOutputParser.diagnostics(result.output).ifEmpty {
                if (result.exitCode == 0) emptyList()
                else listOf(AsmBuildDiagnostic(AsmDiagnosticSeverity.ERROR, "Asar exited with code ${result.exitCode}."))
            }
            val symbols = symbolFile.takeIf(File::isFile)?.let { AsmWlaSymbolParser.parse(it.readText()) }
            return AsmBuildReport(
                succeeded = result.exitCode == 0,
                generatedAt = Instant.now().toString(),
                assemblerVersion = "Asar",
                output = result.output,
                diagnostics = diagnostics,
                symbols = symbols?.copy(
                    labels = symbols.labels.filterKeys { it in localNames },
                    lineAddressesByFile = symbols.lineAddressesByFile.filterKeys { it == module.id },
                    emittedLocations = symbols.emittedLocations.filter { it.fileId == module.id },
                ) ?: AsmCompiledSymbols.EMPTY,
            )
        } finally {
            directory.deleteRecursively()
        }
    }
}
