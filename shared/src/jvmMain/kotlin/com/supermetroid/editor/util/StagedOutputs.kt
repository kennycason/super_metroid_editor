package com.supermetroid.editor.util

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.text.Normalizer

/** Validate the whole set up front, including aliases through symlinked
 * directories, hard links and destinations that do not exist yet. */
class StagedOutputs(private val inputs: List<File>, destinations: List<File>) {
    private val targets = destinations.map { it.absoluteFile }

    init {
        validate()
    }

    private fun name(file: File): Path {
        val path = file.canonicalPath
        // On default macOS and Windows volumes, two nonexistent names differing
        // only by case can refer to the same destination once either is created.
        return when {
            System.getProperty("os.name").startsWith("Mac") ->
                Path.of(Normalizer.normalize(path.lowercase(), Normalizer.Form.NFC))
            else -> Path.of(path) // WindowsPath already compares case-insensitively.
        }
    }

    private fun validate() {
        val names = inputs.mapTo(mutableSetOf(), ::name)
        val outputNames = mutableListOf<Path>()
        val keys = mutableSetOf<Any>()
        val existing = mutableListOf<Path>()
        val unkeyed = mutableListOf<Path>()
        for ((index, file) in (inputs + targets).withIndex()) {
            val path = file.toPath()
            val output = index >= inputs.size
            if (output) {
                require(!Files.isSymbolicLink(path) && (!file.exists() || file.isFile)) {
                    "Expected a regular output file, not a directory or symbolic link: $file"
                }
                val name = name(file)
                require(names.add(name)) { "Output conflicts with an input or another output: $file" }
                outputNames.add(name)
            }
            if (!file.exists()) continue
            val key = Files.readAttributes(path, BasicFileAttributes::class.java).fileKey()
            val fresh = key == null || keys.add(key)
            val compare = if (key == null) existing else unkeyed
            require(!output || fresh && compare.none { Files.isSameFile(it, path) }) {
                "Output aliases an input or another output: $file"
            }
            if (key == null) unkeyed.add(path)
            existing.add(path)
        }
        for (path in outputNames) {
            require(generateSequence(path.parent) { it.parent }.none { it in names }) {
                "An input or output file is also required as a directory: $path"
            }
        }
    }

    /** Every producer must finish before the first replacement. Atomicity is per file. */
    fun publish(write: (File, File) -> Unit) {
        val newFiles = targets.filterNot { it.exists() }.toSet()
        val staging = linkedMapOf<File, Path>()
        val published = mutableListOf<File>()
        try {
            for (target in targets) {
                val parent = Files.createDirectories(target.parentFile.toPath())
                val temp = Files.createTempFile(parent, ".smedit-", ".tmp")
                staging[target] = temp
                write(target, temp.toFile())
            }
            validate()
            for ((target, temp) in staging) {
                require(target !in newFiles || Files.notExists(target.toPath())) {
                    "A new output path is already occupied: $target"
                }
                try {
                    Files.move(temp, target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp, target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
                published.add(target)
            }
        } catch (error: Exception) {
            if (published.isEmpty()) throw error
            throw IOException("Could not publish all outputs. Already published: $published. ${error.message}", error)
        } finally {
            staging.values.forEach { Files.deleteIfExists(it) }
        }
    }
}
