package com.supermetroid.editor.asm

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Export the compiled registry so tools/context.py needs neither Gradle at
 * lookup time nor a second parser for Kotlin contract declarations. */
internal object AsmContextManifest {
    private fun strings(values: Collection<String>) = JsonArray(values.sorted().map(::JsonPrimitive))

    fun current() = buildJsonObject {
        for (entry in AsmIntegrationContracts.all) {
            put(entry.id, buildJsonObject {
                put("title", entry.title)
                put("authority", entry.authority)
                put("boundary", entry.unsupportedBoundary)
                put("editors", strings(entry.location.visualEditors.map { it.displayName }))
                put("sources", strings(entry.location.sourceFiles))
                put("implementations", strings(entry.location.implementationFiles))
                put("fast", strings(entry.fastProofSuites))
                put("cold", strings(entry.coldBuildProofSuites))
            })
        }
    }

    @JvmStatic fun main(args: Array<String>) {
        val json = Json { prettyPrint = true }
        File(args.single()).writeText(json.encodeToString(JsonObject.serializer(), current()) + "\n")
    }
}
