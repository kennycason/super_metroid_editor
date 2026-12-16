package com.supermetroid.editor.cli

import com.supermetroid.editor.data.ProjectPaths
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.headless.SmeditBuildReport
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.headless.SmeditColorizeRequest
import com.supermetroid.editor.headless.SmeditPatchCatalog
import com.supermetroid.editor.rom.RoomMapExporter
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.util.StagedOutputs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.FileOutputStream
import kotlin.system.exitProcess

private val jsonPretty = Json { prettyPrint = true }
private val jsonCompact = Json { prettyPrint = false }

fun main(args: Array<String>) {
    if (args.isEmpty()) {
        printUsage()
        exitProcess(1)
    }

    var romPath: String? = null
    var compact = false
    var command: String? = null
    val commandArgs = mutableListOf<String>()

    val iter = args.iterator()
    while (iter.hasNext()) {
        val arg = iter.next()
        when {
            arg == "--rom" && iter.hasNext() -> romPath = iter.next()
            arg == "--compact" -> compact = true
            arg == "--help" || arg == "-h" -> { printUsage(); return }
            command == null -> command = arg
            else -> commandArgs.add(arg)
        }
    }

    if (romPath == null && command != "build" && command != "patches" && command != "schemas" && command != "schema") {
        System.err.println("Error: --rom <path> is required")
        exitProcess(1)
    }
    if (command == null) {
        System.err.println("Error: no command specified")
        printUsage()
        exitProcess(1)
    }

    val json = if (compact) jsonCompact else jsonPretty
    try {
        when (command) {
            "rooms", "room", "graph", "export", "training-data", "render-rooms", "rooms-metadata" -> {
                val requiredRomPath = romPath ?: error("ROM path was already validated")
                val parser = RomParser.loadRom(requiredRomPath)
                when (command) {
                    "render-rooms" -> cmdRenderRooms(File(requiredRomPath), parser, commandArgs)
                    "rooms-metadata" -> cmdRoomsMetadata(parser, json)
                    "training-data" -> cmdTrainingData(File(requiredRomPath), parser, json, commandArgs)
                    else -> {
                        val roomExporter = RoomExporter(parser)
                        when (command) {
                            "rooms" -> cmdRooms(roomExporter, json)
                            "room" -> cmdRoom(roomExporter, json, commandArgs)
                            "graph" -> cmdGraph(roomExporter, json)
                            "export" -> cmdExport(File(requiredRomPath), roomExporter, json, commandArgs)
                        }
                    }
                }
            }
            "build" -> cmdBuild(json, romPath, commandArgs)
            "patches" -> cmdPatches(json)
            "schemas" -> cmdSchemas(json)
            "schema" -> cmdSchema(json, commandArgs)
            else -> {
                System.err.println("Unknown command: $command")
                printUsage()
                exitProcess(1)
            }
        }
    } catch (e: java.io.IOException) {
        System.err.println("File error: ${e.message}")
        exitProcess(1)
    } catch (e: IllegalStateException) {
        System.err.println("Build failed: ${e.message}")
        exitProcess(1)
    } catch (e: IllegalArgumentException) {
        System.err.println("Error: ${e.message ?: "invalid argument"}")
        exitProcess(1)
    }
}

private fun cmdTrainingData(input: File, parser: RomParser, json: Json, args: List<String>) {
    var outDir: String? = null
    val iter = args.iterator()
    while (iter.hasNext()) {
        val arg = iter.next()
        when {
            (arg == "-o" || arg == "--output") && iter.hasNext() -> outDir = iter.next()
            else -> throw IllegalArgumentException("Unknown training-data option: $arg")
        }
    }
    if (outDir == null) {
        throw IllegalArgumentException("Usage: training-data -o <directory>")
    }

    val dir = File(outDir)
    require(dir.mkdirs() || dir.isDirectory) { "Could not create output directory: ${dir.absolutePath}" }
    val roomsDir = File(dir, "rooms")
    require(roomsDir.mkdirs() || roomsDir.isDirectory) { "Could not create rooms directory: ${roomsDir.absolutePath}" }

    val exporter = RoomTrainingExporter(parser)
    val (rooms, skipped) = exporter.exportAll()
    val files = rooms.associateBy { File(roomsDir, "room_${it.roomIdHex.removePrefix("0x").lowercase()}.json").absoluteFile }
    val indices = files.map { (file, room) ->
        val filename = file.name
        RoomTrainingIndex(
            roomId = room.roomId,
            roomIdHex = room.roomIdHex,
            handle = room.handle,
            name = room.name,
            area = room.area,
            tileset = room.tileset,
            widthBlocks = room.widthBlocks,
            heightBlocks = room.heightBlocks,
            contentHash = room.contentHash,
            file = "rooms/$filename",
        )
    }
    val manifest = RoomTrainingManifest(
        schemaVersion = RoomTrainingExporter.SCHEMA_VERSION,
        roomCount = indices.size,
        skippedRoomCount = skipped,
        rooms = indices,
    )
    val manifestFile = File(dir, "manifest.json").absoluteFile
    StagedOutputs(listOf(input), files.keys.toList() + manifestFile).publish { target, temp ->
        if (target == manifestFile) temp.writeText(json.encodeToString(manifest))
        else temp.writeText(json.encodeToString(files.getValue(target)))
    }
    System.err.println("Wrote ${indices.size} lossless room samples to ${dir.absolutePath} ($skipped skipped)")
}

private fun cmdRooms(exporter: RoomExporter, json: Json) {
    val summaries = exporter.exportRoomSummaries()
    println(json.encodeToString(summaries))
}

private fun cmdRoom(exporter: RoomExporter, json: Json, args: List<String>) {
    if (args.isEmpty()) {
        System.err.println("Usage: room <roomId|handle>")
        System.err.println("  roomId: hex like 0x91F8 or 91F8")
        System.err.println("  handle: string like landingSite")
        exitProcess(1)
    }
    val roomId = exporter.resolveRoomId(args[0]) ?: run {
        System.err.println("Room not found: ${args[0]}")
        exitProcess(1)
    }
    val export = exporter.exportRoom(roomId) ?: run {
        System.err.println("Failed to parse room 0x${roomId.toString(16)}")
        exitProcess(1)
    }
    println(json.encodeToString(export))
}

private fun cmdGraph(roomExporter: RoomExporter, json: Json) {
    val graphExporter = GraphExporter(roomExporter)
    val graph = graphExporter.exportGraph()
    println(json.encodeToString(graph))
}

private fun cmdExport(
    input: File,
    roomExporter: RoomExporter,
    json: Json,
    args: List<String>,
) {
    var outDir: String? = null
    val iter = args.iterator()
    while (iter.hasNext()) {
        val arg = iter.next()
        if ((arg == "-o" || arg == "--output") && iter.hasNext()) {
            outDir = iter.next()
        }
    }
    if (outDir == null) {
        System.err.println("Usage: export -o <directory>")
        exitProcess(1)
    }

    val dir = File(outDir)
    dir.mkdirs()
    val roomsDir = File(dir, "rooms")
    roomsDir.mkdirs()

    // Export all rooms once and cache results
    val summaries = roomExporter.exportRoomSummaries()
    val roomExports = summaries.mapNotNull { s -> roomExporter.exportRoom(s.roomId)?.let { s to it } }

    val summaryFile = File(dir, "rooms.json").absoluteFile
    val graphFile = File(dir, "nav_graph.json").absoluteFile
    val graph = GraphExporter(roomExporter).exportGraphFrom(roomExports.map { it.second })
    val files = roomExports.map { it.second }.associateBy {
        File(roomsDir, "room_${it.roomIdHex.removePrefix("0x")}.json").absoluteFile
    }
    StagedOutputs(listOf(input), files.keys.toList() + listOf(summaryFile, graphFile)).publish { target, temp ->
        when (target) {
            summaryFile -> temp.writeText(json.encodeToString(summaries))
            graphFile -> temp.writeText(json.encodeToString(graph))
            else -> temp.writeText(json.encodeToString(files.getValue(target)))
        }
    }
    System.err.println("Wrote rooms.json (${summaries.size} rooms) and nav_graph.json (${graph.nodes.size} nodes, ${graph.edges.size} edges)")
    val failed = summaries.size - roomExports.size
    System.err.println("Wrote ${roomExports.size} room files to rooms/ ($failed failed)")
}

private fun cmdRenderRooms(input: File, parser: RomParser, args: List<String>) {
    var outPath: String? = null
    var showItems = false
    var highlightItems = false
    val iter = args.iterator()
    while (iter.hasNext()) {
        val arg = iter.next()
        when {
            (arg == "-o" || arg == "--output") && iter.hasNext() -> outPath = iter.next()
            arg == "--items" -> showItems = true
            arg == "--highlight-items" -> highlightItems = true
        }
    }
    if (outPath == null) {
        System.err.println("Usage: render-rooms -o <output.zip> [--items] [--highlight-items]")
        exitProcess(1)
    }

    val outFile = File(outPath)
    outFile.parentFile?.mkdirs()

    val exporter = RoomMapExporter(parser)
    StagedOutputs(listOf(input), listOf(outFile)).publish { _, temp ->
        val result = FileOutputStream(temp).use { fos ->
            exporter.renderToZip(fos, showItems = showItems, highlightItems = highlightItems)
        }
        System.err.println("Rendered ${result.renderedCount} rooms (${result.failedCount} failed) → ${outFile.absolutePath}")
    }
}

private fun cmdRoomsMetadata(parser: RomParser, json: Json) {
    val exporter = RoomMapExporter(parser)
    val metadata = exporter.exportMetadata()
    println(json.encodeToString(metadata))
}

private fun cmdPatches(json: Json) {
    val schemas = SmeditPatchCatalog.configSchemas().associateBy { it.configType }
    val summaries = SmeditPatchCatalog.defaultPatches().map { patch ->
        val schema = schemas[patch.configType]
        val support = SmeditPatchCatalog.support(patch, schema)
        val publicId = SmeditPatchCatalog.publicPatchId(patch)
        CliPatchSummary(
            id = publicId,
            internalId = patch.id.takeIf { it != publicId },
            aliases = SmeditPatchCatalog.patchAliasesFor(patch.id),
            name = patch.name,
            description = patch.description,
            exclusiveGroup = patch.exclusiveGroup,
            configType = patch.configType,
            headlessSupported = support.headlessSupported,
            supportsPatchOnly = support.supportsPatchOnly,
            requiresRom = support.requiresRom,
            configFieldCount = schema?.fields?.size ?: 0,
            writeRecords = patch.writes.size,
            writeBytes = patch.writes.sumOf { it.bytes.size },
        )
    }
    println(json.encodeToString(summaries))
}

private fun cmdSchemas(json: Json) {
    println(json.encodeToString(SmeditPatchCatalog.configSchemas()))
}

private fun cmdSchema(json: Json, args: List<String>) {
    if (args.isEmpty()) {
        System.err.println("Usage: schema <patchId|configType>")
        exitProcess(1)
    }
    val schema = SmeditPatchCatalog.configSchema(args[0]) ?: run {
        System.err.println("No config schema found for: ${args[0]}")
        exitProcess(1)
    }
    println(json.encodeToString(schema))
}

internal fun cmdBuild(
    json: Json,
    romPath: String?,
    args: List<String>,
) {
    var configPath: String? = null
    var outputPath: String? = null
    var patchPath: String? = null
    var reportPath: String? = null
    var strictConfigValidationOverride: Boolean? = null
    var colorizeEffectOverride: String? = null

    val iter = args.iterator()
    while (iter.hasNext()) {
        val arg = iter.next()
        when {
            arg == "--config" && iter.hasNext() -> configPath = iter.next()
            (arg == "-o" || arg == "--output") && iter.hasNext() -> outputPath = iter.next()
            arg == "--patch" && iter.hasNext() -> patchPath = iter.next()
            arg == "--report" && iter.hasNext() -> reportPath = iter.next()
            arg == "--colorize" && iter.hasNext() -> colorizeEffectOverride = iter.next()
            arg == "--lenient-config" -> strictConfigValidationOverride = false
            else -> {
                System.err.println("Unknown build option: $arg")
                printBuildUsage()
                exitProcess(1)
            }
        }
    }

    if (configPath == null || (outputPath == null && patchPath == null)) {
        printBuildUsage()
        exitProcess(1)
    }
    if (outputPath != null && romPath == null) {
        System.err.println("Error: build --output requires --rom <path.smc>; use --patch for ROM-free patch generation")
        exitProcess(1)
    }
    if (colorizeEffectOverride != null && romPath == null) {
        System.err.println("Error: build --colorize requires --rom <path.smc> because palette effects read base ROM palettes")
        exitProcess(1)
    }

    val configFile = File(configPath).absoluteFile
    val decodedRequest = Json.decodeFromString(SmeditBuildRequest.serializer(), configFile.readText())
    val requestWithStrict = strictConfigValidationOverride
        ?.let { decodedRequest.copy(strictConfigValidation = it) }
        ?: decodedRequest
    val request = colorizeEffectOverride
        ?.let { requestWithStrict.copy(colorize = SmeditColorizeRequest(effect = it)) }
        ?: requestWithStrict
    val projectFile = request.project?.let { resolveRelative(configFile.parentFile, it) }
    // A patch-only build never reads this ROM, but it must still protect it.
    val (project, projectRom) = projectFile?.let { file ->
        val decoded = SmEditProjectFormat.decode(file.readText())
        decoded to ProjectPaths(file).resolveBaseRom(decoded.romPath)
    } ?: (null to null)
    val romFile = romPath?.let(::File)
    val romOut = outputPath?.let { File(it).absoluteFile }
    val ipsOut = patchPath?.let { File(it).absoluteFile }
    val reportOut = reportPath?.let { File(it).absoluteFile }
    val outputs = StagedOutputs(
        listOfNotNull(configFile, projectFile, romFile, projectRom),
        listOfNotNull(romOut, ipsOut, reportOut),
    )
    val service = SmeditBuildService()
    val built = romFile?.let { service.build(it.readBytes(), request, project) }
    val patch = if (built == null) service.buildPatch(request, project) else null
    val report = built?.report ?: checkNotNull(patch).report
    val reportJson = json.encodeToString(SmeditBuildReport.serializer(), report)
    outputs.publish { target, temp ->
        when (target) {
            romOut -> temp.writeBytes(checkNotNull(built).romBytes)
            ipsOut -> temp.writeBytes(built?.ipsPatchBytes ?: checkNotNull(patch).ipsPatchBytes)
            reportOut -> temp.writeText(reportJson)
            else -> error("Unrecognized output: $target")
        }
    }
    romOut?.let { System.err.println("Wrote ROM: $it") }
    ipsOut?.let { System.err.println("Wrote IPS: $it") }
    reportOut?.let { System.err.println("Wrote report: $it") }
    println(reportJson)
}

private fun resolveRelative(baseDir: File?, path: String): File {
    val file = File(path)
    return if (file.isAbsolute) file else File(baseDir ?: File("."), path)
}

@Serializable
private data class CliPatchSummary(
    val id: String,
    val internalId: String? = null,
    val aliases: List<String> = emptyList(),
    val name: String,
    val description: String,
    val exclusiveGroup: String? = null,
    val configType: String?,
    val headlessSupported: Boolean,
    val supportsPatchOnly: Boolean,
    val requiresRom: Boolean,
    val configFieldCount: Int,
    val writeRecords: Int,
    val writeBytes: Int,
)

private fun printBuildUsage() {
    System.err.println("""
Usage: build --config <build.json> [--output <patched.smc>] [--patch <patch.ips>] [--report <report.json>] [--colorize <effect>] [--lenient-config]

At least one of --output or --patch is required.
--output requires global --rom <path.smc>. --patch can run without --rom for ROM-free IPS generation.
--colorize applies a palette effect such as psychedelic and requires global --rom <path.smc>.
Config validation is strict by default. --lenient-config reports unknown config keys and out-of-range values as warnings.
    """.trimIndent())
}

private fun printUsage() {
    System.err.println("""
Super Metroid Editor CLI - Export ROM data and apply headless patches

Usage: [--rom <path.smc>] [--compact] <command> [options]

Commands:
  rooms              List all rooms with metadata (JSON to stdout)
  rooms-metadata     Export room metadata JSON (IDs, names, areas, positions)
  room <id|handle>   Export single room with full collision grid
  graph              Export navigation graph (nodes + edges)
  export -o <dir>    Export everything: rooms.json, nav_graph.json, rooms/*.json
  training-data -o <dir>
                     Export lossless room grids for model training (full layer-1 words + BTS)
  render-rooms -o <zip> [--items] [--highlight-items]
                     Render every room map to PNG and bundle into a ZIP with rooms.json
                     --items overlays item icons (Energy Tank, Screw Attack, etc.)
                     --highlight-items adds a bordered background behind item icons
  patches            List built-in patch IDs and headless support status
  schemas            List supported config patch schemas
  schema <id|type>   Show one config patch schema
  build --config <json>
                     Apply supported project/request patches and write a ROM and/or IPS

Options:
  --rom <path>       Path to Super Metroid ROM file (.smc); required except patches, schemas, or build --patch
  --compact          Output compact JSON (no indentation)
  -h, --help         Show this help

Examples:
  ... --rom rom.smc rooms
  ... --rom rom.smc rooms-metadata
  ... --rom rom.smc room 0x91F8
  ... --rom rom.smc room landingSite
  ... --rom rom.smc graph
  ... --rom rom.smc export -o /tmp/sm_export
  ... --rom rom.smc training-data -o /tmp/sm_room_training
  ... --rom rom.smc render-rooms -o rooms.zip
  ... --rom rom.smc render-rooms -o rooms.zip --items
  ... patches
  ... schema enemy_stats
  ... --rom base.smc build --config build.json --output patched.smc --patch patched.ips
  ... --rom base.smc build --config build.json --colorize psychedelic --output patched.smc
  ... build --config build.json --patch patch-only.ips
    """.trimIndent())
}
