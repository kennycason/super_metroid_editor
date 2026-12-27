package com.supermetroid.editor.api

import com.supermetroid.editor.ai.AiCredentialStore
import com.supermetroid.editor.ai.AiCredentialSource
import com.supermetroid.editor.ai.AiProviderId
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.asm.AsmSemanticBridge
import com.supermetroid.editor.asm.AsmModuleSource
import com.supermetroid.editor.asm.findAsmSourceText
import com.supermetroid.editor.data.AppConfig
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.ScrollCommand
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.MusicTrackEdit
import com.supermetroid.editor.headless.SmeditPatchCatalog
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomValidator
import com.supermetroid.editor.rom.NativeLiquidOptions
import com.supermetroid.editor.rom.DraygonSpritemap
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.displaySummary
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.readEditableLibraryBackground
import com.supermetroid.editor.rom.emptyDefaultFxEntry
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.withFxChange
import com.supermetroid.editor.rom.applyEnemyChanges
import com.supermetroid.editor.rom.completeEnemyGraphics
import com.supermetroid.editor.rom.readSourceEnemyGraphics
import com.supermetroid.editor.rom.readSourceEnemyPopulation
import com.supermetroid.editor.rom.nativeDoorConsumers
import com.supermetroid.editor.asm.snapshotRoomForResize
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.captureRoomConnections
import com.supermetroid.editor.ui.previewDoorCamera
import com.supermetroid.editor.ui.doorCameraSetup
import com.supermetroid.editor.ui.doorCameraOverride
import com.supermetroid.editor.ui.RoomBuildInspection
import com.supermetroid.editor.ui.RoomBuildResource
import com.supermetroid.editor.ui.explainResource
import com.supermetroid.editor.ui.replayPlmChanges
import com.supermetroid.editor.ui.MusicAiSupport
import com.supermetroid.editor.ui.PianoRollVoiceVolume
import com.supermetroid.editor.ui.MusicCatalog
import com.supermetroid.editor.ui.MusicExpression
import com.supermetroid.editor.ui.InstrumentDescriptions
import com.supermetroid.editor.ui.MusicBankResolver
import com.supermetroid.editor.ui.MusicInstrumentBanks
import com.supermetroid.editor.ui.MusicSampleBanks
import com.supermetroid.editor.ui.MusicSampleCatalog
import com.supermetroid.editor.ui.NativeInstrumentSound
import com.supermetroid.editor.ui.resizeScrollGrid
import java.io.File
import java.security.MessageDigest
import kotlin.math.roundToInt

internal class DesktopSmeditWorkspaceAccess(
    private val editorState: EditorState,
    private val asmWorkspaceState: AsmWorkspaceState,
    private val parser: () -> RomParser?,
    private val roomInfos: () -> List<RoomInfo>,
    private val selectedRoom: () -> RoomInfo?,
    private val credentialStore: AiCredentialStore = AiCredentialStore(),
    internal val presetLibrary: com.supermetroid.editor.ui.SoundPresetLibrary = com.supermetroid.editor.ui.SoundPresetLibrary(),
) : SmeditWorkspaceAccess {
    override fun mutationRevision(): String? {
        val sources = asmWorkspaceState.sourceTexts().takeIf { it.isNotEmpty() } ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
        fun update(value: String) {
            val bytes = value.encodeToByteArray()
            digest.update((bytes.size ushr 24).toByte())
            digest.update((bytes.size ushr 16).toByte())
            digest.update((bytes.size ushr 8).toByte())
            digest.update(bytes.size.toByte())
            digest.update(bytes)
        }
        sources.sortedBy { it.fileId }.forEach { source ->
            update(source.fileId)
            update(source.text)
        }
        return digest.digest().joinToString("") { byte ->
            (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
    }

    override fun workspaceSummary(): SmeditWorkspaceSummary {
        val currentParser = parser()
        val project = editorState.project
        val projectPath = editorState.projectFilePath.takeIf(String::isNotBlank)
        val selected = selectedRoom()
        return SmeditWorkspaceSummary(
            projectLoaded = currentParser != null,
            projectName = projectPath?.let { File(it).nameWithoutExtension }
                ?: project.romPath.takeIf(String::isNotBlank)?.let { File(it).nameWithoutExtension },
            romFileName = project.romPath.takeIf(String::isNotBlank)?.let { File(it).name },
            projectFilePath = projectPath,
            readOnly = currentParser?.roomCatalog?.readOnly == true,
            dirty = editorState.dirty,
            roomCount = roomInfos().size,
            editedRoomCount = (
                project.rooms.values.filter { it.hasEdits }.map { it.roomId } +
                    project.newRooms.map { it.previewRoomId }
                ).distinct().size,
            patchCount = project.patches.size,
            enabledPatchCount = project.patches.count { it.enabled },
            asmWorkspaceEnabled = project.asmWorkspace.enabled,
            asmSourceAvailable = asmWorkspaceState.workspace != null,
            asmUnsavedFileCount = asmWorkspaceState.unsavedSourceFileIds.size,
            selectedRoomId = selected?.id,
            selectedRoomName = selected?.name,
        )
    }

    override fun rooms(): List<SmeditRoomSummary> {
        val currentParser = parser()
        return roomInfos().map { info ->
            val roomId = info.getRoomIdAsInt()
            val room = currentParser?.readRoomHeader(roomId)?.let { effectiveRoom(it, currentParser) }
            val edits = editorState.project.rooms[editorState.project.roomKey(roomId)]
            SmeditRoomSummary(
                id = formatRoomId(roomId),
                name = info.name,
                handle = info.handle,
                area = room?.areaName,
                widthScreens = room?.width,
                heightScreens = room?.height,
                musicData = room?.musicData,
                musicTrack = room?.musicTrack,
                edited = edits?.hasEdits == true,
                projectOwned = editorState.project.newRooms.any { it.previewRoomId == roomId },
            )
        }
    }

    override fun room(roomId: Int): SmeditRoomDetails? {
        val currentParser = parser() ?: return null
        val info = roomInfos().firstOrNull { it.getRoomIdAsInt() == roomId }
        val room = currentParser.readRoomHeader(roomId)?.let { effectiveRoom(it, currentParser) } ?: return null
        val edits = editorState.project.rooms[editorState.project.roomKey(roomId)]
        val sourceStateMusic = runCatching {
            currentParser.parseRoomStatesWithData(roomId).mapIndexed { index, state ->
                SmeditRoomMusicState(
                    index = index,
                    condition = state.stateInfo.conditionName,
                    musicData = state.musicData,
                    musicTrack = state.musicTrack,
                )
            }
        }.getOrDefault(emptyList())
        val hasStateMusicEdits = edits?.effectiveStates.orEmpty().any { state ->
            state.effectiveStateDataChange?.let { it.musicData != null || it.musicTrack != null } == true
        }
        val states = effectiveRoomStates(roomId, currentParser, edits)
        return SmeditRoomDetails(
            id = formatRoomId(roomId),
            name = info?.name ?: room.name,
            handle = info?.handle ?: room.handle,
            comment = info?.comment,
            area = room.areaName,
            areaIndex = room.area,
            mapX = room.mapX,
            mapY = room.mapY,
            widthScreens = room.width,
            heightScreens = room.height,
            tileset = room.tileset,
            musicData = room.musicData,
            musicTrack = room.musicTrack,
            stateCount = maxOf(sourceStateMusic.size, edits?.effectiveStates?.size ?: 0),
            projectStateEditCount = edits?.effectiveStates?.count { it.hasEdits } ?: 0,
            edited = edits?.hasEdits == true,
            projectOwned = editorState.project.newRooms.any { it.previewRoomId == roomId },
            sourceStateMusic = sourceStateMusic,
            hasDistinctSourceMusic = sourceStateMusic.map { it.musicData to it.musicTrack }.distinct().size > 1,
            hasStateMusicEdits = hasStateMusicEdits,
            states = states,
        )
    }

    override fun roomRuntime(roomId: Int): SmeditRoomRuntimeDetails? {
        val currentParser = parser() ?: return null
        val room = room(roomId) ?: return null
        val graph = roomStateGraph(roomId)
        val objects = roomObjects(roomId)
        val enemies = roomEnemies(roomId)
        val scrolls = roomScrolls(roomId)
        val doors = roomDoors(roomId)
        val problems = mutableListOf<SmeditRoomRuntimeProblem>()

        fun unavailable(component: String, tool: String) {
            problems += SmeditRoomRuntimeProblem(
                severity = "ERROR",
                category = "Runtime inspection",
                code = "${component}_unavailable",
                message = "The room's $component component could not be decoded safely.",
                suggestedTool = tool,
            )
        }
        if (graph == null) unavailable("state_graph", "get_room_state_graph")
        if (objects == null) unavailable("objects", "list_room_objects")
        if (enemies == null) unavailable("enemies", "list_room_enemies")
        if (scrolls == null) unavailable("initial_scrolls", "list_room_scrolls")
        if (doors == null) unavailable("doors", "list_room_doors")

        val expectedStateIds = room.states.map { it.id }
        fun reportStateMismatch(component: String, actual: List<String>, tool: String) {
            if (actual == expectedStateIds) return
            problems += SmeditRoomRuntimeProblem(
                severity = "ERROR",
                category = "Runtime inspection",
                code = "${component}_state_mismatch",
                message = "$component states ${actual.joinToString()} do not match runtime order ${expectedStateIds.joinToString()}.",
                suggestedTool = tool,
            )
        }
        graph?.let { reportStateMismatch("state_graph", it.states.map { state -> state.id }, "get_room_state_graph") }
        objects?.let { reportStateMismatch("objects", it.states.map { state -> state.id }, "list_room_objects") }
        enemies?.let { reportStateMismatch("enemies", it.states.map { state -> state.id }, "list_room_enemies") }
        scrolls?.let { reportStateMismatch("initial_scrolls", it.states.map { state -> state.id }, "list_room_scrolls") }

        val graphById = graph?.states.orEmpty().associateBy { it.id }
        val objectsById = objects?.states.orEmpty().associateBy { it.id }
        val enemiesById = enemies?.states.orEmpty().associateBy { it.id }
        val scrollsById = scrolls?.states.orEmpty().associateBy { it.id }
        val runtimeStates = room.states.map { state ->
            val selector = graphById[state.id]
            if (!state.readable) {
                problems += SmeditRoomRuntimeProblem(
                    "ERROR", "Room state", "state_unreadable",
                    "State '${state.id}' is not safely readable.", state.id, "get_room",
                )
            }
            selector?.executablePredicate?.let { predicate ->
                problems += SmeditRoomRuntimeProblem(
                    "INFO", "Room state", "executable_asm_predicate",
                    "State '${state.id}' is selected by executable ASM predicate '$predicate'; typed selector mutation is intentionally unavailable.",
                    state.id, "read_asm_file",
                )
            }
            val stateObjects = objectsById[state.id]?.objects.orEmpty()
            stateObjects.filter { it.category == "scroll_trigger" && it.scrollCommands == null }.forEach { trigger ->
                problems += SmeditRoomRuntimeProblem(
                    "WARNING", "Room objects", "scroll_trigger_stream_unreadable",
                    "Scroll trigger [${trigger.index}] at (${trigger.x},${trigger.y}) has no safely decoded command stream.",
                    state.id, "list_room_objects",
                )
            }
            val stateEnemies = enemiesById[state.id]
            val stateScrolls = scrollsById[state.id]
            SmeditRoomRuntimeState(
                id = state.id,
                index = state.index,
                details = state,
                selector = selector,
                sharedResources = graph?.sharedResources.orEmpty().filter { state.id in it.stateIds },
                objects = stateObjects,
                killCount = stateEnemies?.killCount,
                enemies = stateEnemies?.enemies.orEmpty(),
                enemyGraphics = stateEnemies?.graphics.orEmpty(),
                initialScrollResourceId = stateScrolls?.resourceId,
                initialScrollCells = stateScrolls?.cells.orEmpty(),
            )
        }

        val validation = runCatching {
            RomValidator.validate(currentParser, roomInfos().map(RoomInfo::getRoomIdAsInt), editorState.project)
        }
        validation.exceptionOrNull()?.let { problem ->
            problems += SmeditRoomRuntimeProblem(
                "WARNING", "Project validation", "validation_unavailable",
                "Room-specific project validation could not complete: ${problem.message ?: "unknown validation failure"}.",
                suggestedTool = "validate_project",
            )
        }
        validation.getOrDefault(emptyList()).filter { issue -> issue.roomId == roomId }.forEach { issue ->
            problems += SmeditRoomRuntimeProblem(
                severity = issue.severity.name,
                category = issue.category,
                code = "project_validation",
                message = issue.message,
                suggestedTool = "validate_project",
            )
        }
        val orderedProblems = problems.sortedWith(
            compareBy<SmeditRoomRuntimeProblem> {
                when (it.severity) {
                    "ERROR" -> 0
                    "WARNING" -> 1
                    else -> 2
                }
            }.thenBy { it.stateId ?: "" }.thenBy { it.code },
        )
        val boundedProblems = orderedProblems.take(100)
        return SmeditRoomRuntimeDetails(
            roomId = room.id,
            roomName = room.name,
            area = room.area,
            widthScreens = room.widthScreens,
            heightScreens = room.heightScreens,
            stateCount = room.states.size,
            sources = SmeditRoomRuntimeSources(
                selectors = graph?.selectorSourceManaged == true,
                structural = graph?.structuralSourceManaged == true,
                effects = room.states.any { it.fxSourceManaged },
                objects = objects?.sourceManaged == true,
                enemies = enemies?.sourceManaged == true,
                initialScrolls = scrolls?.sourceManaged == true,
                doors = doors?.sourceManaged == true,
            ),
            states = runtimeStates,
            doors = doors?.doors.orEmpty(),
            totalProblemCount = orderedProblems.size,
            problemsTruncated = boundedProblems.size < orderedProblems.size,
            problems = boundedProblems,
        )
    }

    override fun roomStateGraph(roomId: Int): SmeditRoomStateGraphDetails? {
        val currentParser = parser() ?: return null
        val nativeHeader = currentParser.readRoomHeader(roomId) ?: return null
        val header = effectiveRoom(nativeHeader, currentParser)
        val live = editorState.project.rooms[editorState.project.roomKey(roomId)]
        val room = snapshotRoomForResize(live ?: RoomEdits(roomId))
        if (room.states.isEmpty()) {
            if (!currentParser.inspectRoomStates(roomId).isComplete) return null
            runCatching { room.ensureStateManifest(currentParser) }.getOrElse { return null }
        }
        val selectorSourceManaged = room.asmStateSelectorsSourceVersion != 0
        val order: List<String>
        val conditions: Map<String, com.supermetroid.editor.data.ProjectRoomStateCondition>
        val routines: Map<String, com.supermetroid.editor.rom.SourceRoomSelectorRoutine>
        if (selectorSourceManaged) {
            val view = editorState.asmPlmSourceBridge?.selectors?.view(roomId) ?: return null
            if (view.problem != null) return null
            val resource = view.resource ?: return null
            order = resource.order
            conditions = resource.conditions
            routines = resource.routines
        } else {
            order = room.effectiveStates.map { it.id }
            conditions = room.effectiveStates.associate { it.id to it.effectiveCondition }
            routines = emptyMap()
        }
        if (order.size != room.states.size || order.toSet() != room.states.map { it.id }.toSet()) return null
        val states = order.mapIndexed { index, id ->
            val state = room.states.single { it.id == id }
            val condition = conditions[id]
            val predicate = routines[id]
            SmeditRoomStateGraphState(
                id = id,
                index = index,
                sourceIndex = state.sourceStateIndex,
                summary = condition?.displaySummary(header.area) ?: "ASM predicate ${predicate?.label ?: "unavailable"}",
                defaultState = condition?.kind == com.supermetroid.editor.data.ProjectRoomStateConditionKind.DEFAULT,
                editable = condition != null && condition.kind != com.supermetroid.editor.data.ProjectRoomStateConditionKind.DEFAULT,
                condition = condition?.toSmeditRoomStateCondition(),
                executablePredicate = predicate?.label,
                resources = SmeditRoomStateResourceLinks(
                    level = state.resources.level,
                    effects = state.resources.effects,
                    enemies = state.resources.enemies,
                    enemyGraphics = state.resources.enemyGraphics,
                    scrolling = state.resources.scrolling,
                    placedObjects = state.resources.placedObjects,
                    background = state.resources.background,
                    specialXray = state.resources.specialXray,
                ),
            )
        }
        if (states.count(SmeditRoomStateGraphState::defaultState) != 1 || !states.last().defaultState) return null
        val resources = buildList {
            fun addGroups(kind: String, identity: (SmeditRoomStateGraphState) -> String) {
                states.groupBy(identity).filterValues { it.size > 1 }.forEach { (resourceId, consumers) ->
                    add(SmeditRoomStateResourceGroup(kind, resourceId, consumers.map { it.id }))
                }
            }
            addGroups("level") { it.resources.level }
            addGroups("effects") { it.resources.effects }
            addGroups("enemies") { it.resources.enemies }
            addGroups("enemy_graphics") { it.resources.enemyGraphics }
            addGroups("scrolling") { it.resources.scrolling }
            addGroups("placed_objects") { it.resources.placedObjects }
            addGroups("background") { it.resources.background }
            addGroups("special_xray") { it.resources.specialXray }
        }
        return SmeditRoomStateGraphDetails(
            roomId = formatRoomId(roomId),
            roomName = roomInfos().firstOrNull { it.getRoomIdAsInt() == roomId }?.name ?: header.name,
            area = header.areaName,
            selectorSourceManaged = selectorSourceManaged,
            structuralSourceManaged = listOf(
                room.asmStateSelectorsSourceVersion,
                room.asmRoomPropertiesSourceVersion,
                room.asmLayoutSourceVersion,
                room.asmPlmSourceVersion,
                room.asmInitialScrollSourceVersion,
                room.asmFxSourceVersion,
                room.asmEnemySourceVersion,
                room.asmDoorSourceVersion,
            ).any { it != 0 },
            states = states,
            sharedResources = resources,
        )
    }

    override fun musicTracks(): List<SmeditMusicTrackSummary> {
        val currentParser = parser() ?: return emptyList()
        val project = editorState.project
        return MusicAiSupport.tracks(currentParser, project).map { resolved ->
            val song = resolved.song
            SmeditMusicTrackSummary(
                id = MusicAiSupport.trackId(resolved.info.songSet, resolved.info.playIndex),
                name = resolved.info.name,
                songSet = resolved.info.songSet,
                playIndex = resolved.info.playIndex,
                bankName = MusicCatalog.bankName(project, resolved.info.songSet),
                category = resolved.info.area.takeIf(String::isNotBlank),
                tempo = song.tempo,
                durationTicks = song.totalTicks,
                noteCount = song.channels.sumOf { it.notes.size },
                commandCount = song.channels.sumOf { it.commands.size },
                activeChannels = song.channels.indices.filter { channel ->
                    song.channels[channel].notes.isNotEmpty() || song.channels[channel].commands.isNotEmpty()
                },
                edited = resolved.edited,
                projectOwned = resolved.projectOwned,
                imported = resolved.imported,
            )
        }
    }

    override fun musicTrack(
        identifier: String,
        channel: Int?,
        startTick: Int,
        endTickExclusive: Int,
        noteLimit: Int,
        commandLimit: Int,
    ): SmeditMusicTrackDetails? {
        val currentParser = parser() ?: return null
        val project = editorState.project
        val resolved = MusicAiSupport.track(currentParser, project, identifier) ?: return null
        val song = resolved.song
        val selectedChannels = channel?.let(::listOf) ?: song.channels.indices.toList()
        data class NoteRef(val channel: Int, val detail: SmeditMusicNoteDetails)
        data class CommandRef(val channel: Int, val detail: SmeditMusicCommandDetails)
        val matchingNotes = if (noteLimit == 0) emptyList() else selectedChannels.flatMap { channelIndex ->
            song.channels[channelIndex].notes.mapIndexedNotNull { index, note ->
                if (note.tick !in startTick until endTickExclusive) return@mapIndexedNotNull null
                val instrumentName = project.musicInstrumentNames[
                    MusicTrackEdit.key(resolved.info.songSet, note.instrument)
                ]
                NoteRef(
                    channelIndex,
                    SmeditMusicNoteDetails(
                        index = index,
                        tick = note.tick,
                        duration = note.duration,
                        noteValue = note.noteValue,
                        noteName = com.supermetroid.editor.rom.NspcSequence.noteToName(note.noteValue),
                        velocity = note.velocity,
                        quantize = note.quantize,
                        instrument = note.instrument,
                        instrumentName = instrumentName,
                    ),
                )
            }
        }.sortedWith(compareBy<NoteRef> { it.detail.tick }.thenBy { it.channel }.thenBy { it.detail.index })
        val matchingCommands = if (commandLimit == 0) emptyList() else selectedChannels.flatMap { channelIndex ->
            song.channels[channelIndex].commands.mapIndexedNotNull { index, command ->
                if (command.tick !in startTick until endTickExclusive) return@mapIndexedNotNull null
                CommandRef(
                    channelIndex,
                    SmeditMusicCommandDetails(
                        index = index,
                        tick = command.tick,
                        command = command.command,
                        commandHex = formatByte(command.command),
                        params = command.params.toList(),
                    ),
                )
            }
        }.sortedWith(compareBy<CommandRef> { it.detail.tick }.thenBy { it.channel }.thenBy { it.detail.index })
        val returnedNotes = matchingNotes.take(noteLimit).groupBy(NoteRef::channel)
        val returnedCommands = matchingCommands.take(commandLimit).groupBy(CommandRef::channel)
        val matchingNoteCounts = matchingNotes.groupingBy(NoteRef::channel).eachCount()
        val matchingCommandCounts = matchingCommands.groupingBy(CommandRef::channel).eachCount()
        val channels = selectedChannels.map { channelIndex ->
            val source = song.channels[channelIndex]
            val notes = returnedNotes[channelIndex].orEmpty().map(NoteRef::detail)
            val commands = returnedCommands[channelIndex].orEmpty().map(CommandRef::detail)
            SmeditMusicChannelDetails(
                channel = channelIndex,
                durationTicks = maxOf(source.totalTicks, source.commands.maxOfOrNull { it.tick } ?: 0),
                noteCount = source.notes.size,
                commandCount = source.commands.size,
                instruments = source.notes.map { it.instrument }.distinct().sorted(),
                returnedNoteCount = notes.size,
                returnedCommandCount = commands.size,
                notesTruncated = if (noteLimit == 0) source.notes.any { it.tick in startTick until endTickExclusive }
                    else notes.size < matchingNoteCounts.getOrDefault(channelIndex, 0),
                commandsTruncated = if (commandLimit == 0) source.commands.any { it.tick in startTick until endTickExclusive }
                    else commands.size < matchingCommandCounts.getOrDefault(channelIndex, 0),
                notes = notes,
                commands = commands,
                volumeRange = PianoRollVoiceVolume.state(source).readout,
                instrumentNoteCounts = source.notes.groupingBy { it.instrument }.eachCount(),
                lowestNote = source.notes.minByOrNull { it.noteValue }?.name,
                highestNote = source.notes.maxByOrNull { it.noteValue }?.name,
            )
        }
        return SmeditMusicTrackDetails(
            id = MusicAiSupport.trackId(resolved.info.songSet, resolved.info.playIndex),
            name = resolved.info.name,
            songSet = resolved.info.songSet,
            playIndex = resolved.info.playIndex,
            bankName = MusicCatalog.bankName(project, resolved.info.songSet),
            category = resolved.info.area.takeIf(String::isNotBlank),
            tempo = song.tempo,
            durationTicks = song.totalTicks,
            noteCount = song.channels.sumOf { it.notes.size },
            commandCount = song.channels.sumOf { it.commands.size },
            edited = resolved.edited,
            projectOwned = resolved.projectOwned,
            imported = resolved.imported,
            tickRangeStart = startTick,
            tickRangeEndExclusive = endTickExclusive,
            channels = channels,
            startingMasterVolumeLevels = MusicExpression.startingMasterVolumeLevels(song),
            hasMasterVolumeAutomation = MusicExpression.hasMasterVolumeAutomation(song),
            revision = resolved.revision(project),
        )
    }

    private fun inspectBank(identifier: String): AiSoundBank? {
        val rom = parser() ?: return null
        val project = editorState.project
        return MusicAiSupport.track(rom, project, identifier)?.let { AiSoundBank(rom, project, it) }
    }

    override fun musicBank(track: String) = inspectBank(track)?.inspectStorage()

    override fun soundPresets(track: String?, query: String, offset: Int, limit: Int, replaceSample: Int?): SmeditSoundPresets? {
        val bank = track?.let { inspectBank(it) ?: return null }
        val destination = if (replaceSample == null) bank else requireNotNull(bank).replacing(replaceSample)
        return presetLibrary.describe(destination, query, offset, limit, replaceSample)
    }

    override fun musicInstruments(
        identifier: String,
        instrumentIndices: Set<Int>,
    ): SmeditMusicInstrumentBankDetails? {
        val currentParser = parser() ?: return null
        val project = editorState.project
        val target = MusicAiSupport.track(currentParser, project, identifier) ?: return null
        val songSet = target.info.songSet
        val bankKey = MusicInstrumentBanks.key(songSet)
        val sourceRam = MusicBankResolver.sourceRam(currentParser, project, songSet, includeOverrides = false)
        val effectiveRam = MusicBankResolver.sourceRam(currentParser, project, songSet)
        val baseline = com.supermetroid.editor.rom.NspcRenderer.readInstrumentTable(sourceRam)
        val effective = com.supermetroid.editor.rom.NspcRenderer.readInstrumentTable(effectiveRam)
        val samples = MusicSampleCatalog.read(effectiveRam)
        val customSampleNames = project.musicInstrumentBanks[bankKey]?.samples.orEmpty().values.associate { sample ->
            MusicSampleBanks.resourceId(sample) to sample.name
        }
        val storedSampleNames = project.musicSampleNames.asSequence()
            .filter { (key, _) -> key.startsWith("$bankKey:") }
            .associate { (key, value) -> key.removePrefix("$bankKey:") to value }
        val sampleNames = customSampleNames + storedSampleNames
        val sampleSources = samples.map { sample ->
            val displayName = sampleNames[sample.resourceId] ?: sample.title
            SmeditMusicSampleSourceDetails(
                srcn = sample.srcn,
                sourceType = if (sample.isNoise) "noise" else "sample",
                noiseRate = (sample.srcn and 31).takeIf { sample.isNoise },
                resourceId = sample.resourceId,
                name = displayName,
                description = if (sample.isNoise) {
                    "Generated DSP noise at rate ${sample.srcn and 31}"
                } else {
                    "${sample.title} · ${sample.brrBytes} BRR bytes" +
                        (sample.loopFrame?.let { " · loop at frame $it" } ?: "")
                },
                origin = sample.origin,
            )
        }
        val sampleBySrcn = sampleSources.associateBy(SmeditMusicSampleSourceDetails::srcn)
        val sampleNamesBySrcn = sampleSources.associate { it.srcn to it.name }
        val bankTracks = MusicAiSupport.tracks(currentParser, project).filter { it.info.songSet == songSet }
        val targetId = MusicAiSupport.trackId(target.info.songSet, target.info.playIndex)
        val requested = (instrumentIndices.ifEmpty { effective.indices.toSet() }).sorted()
        val customNames = project.musicInstrumentNames
        val bankOverrides = project.musicInstrumentBanks[bankKey]?.instruments.orEmpty()
        val sharedTracks = bankTracks.map { track ->
            val notes = track.song.channels.sumOf { it.notes.size }
            SmeditMusicInstrumentTrackUsage(
                trackId = MusicAiSupport.trackId(track.info.songSet, track.info.playIndex),
                trackName = track.info.name,
                noteCount = notes,
                usesInstrument = notes > 0,
            )
        }
        val instruments = requested.mapNotNull { index ->
            val entry = effective.getOrNull(index) ?: return@mapNotNull null
            val source = baseline.getOrNull(index) ?: entry
            val name = customNames[MusicTrackEdit.key(songSet, index)]
            val targetNoteCount = target.song.channels.sumOf { channel -> channel.notes.count { it.instrument == index } }
            val usage = bankTracks.map { track ->
                val noteCount = track.song.channels.sumOf { channel -> channel.notes.count { it.instrument == index } }
                SmeditMusicInstrumentTrackUsage(
                    trackId = MusicAiSupport.trackId(track.info.songSet, track.info.playIndex),
                    trackName = track.info.name,
                    noteCount = noteCount,
                    usesInstrument = noteCount > 0,
                )
            }
            val cents = NativeInstrumentSound.tuningCents(entry, source.nativePitch)
            val semitones = cents?.div(100.0)?.roundToInt()
            val fine = cents?.let { (it - requireNotNull(semitones) * 100).roundToInt() }
            val gainMode = when (NativeInstrumentSound.gainMode(entry)) {
                NativeInstrumentSound.GainMode.FIXED -> "fixed"
                NativeInstrumentSound.GainMode.FALL -> "linear_fall"
                NativeInstrumentSound.GainMode.EXPONENTIAL_FALL -> "exponential_fall"
                NativeInstrumentSound.GainMode.RISE -> "linear_rise"
                NativeInstrumentSound.GainMode.BENT_RISE -> "bent_rise"
            }
            SmeditMusicInstrumentDetails(
                index = index,
                name = name,
                description = InstrumentDescriptions.detail(entry, sampleNamesBySrcn),
                projectEdited = index in bankOverrides,
                nameEdited = name != null,
                usedInTargetTrack = targetNoteCount > 0,
                targetNoteCount = targetNoteCount,
                srcn = entry.srcn,
                sourceType = if (entry.srcn >= 0x80) "noise" else "sample",
                sampleSource = entry.srcn.takeIf { it < 0x80 },
                noiseRate = (entry.srcn and 31).takeIf { entry.srcn >= 0x80 },
                sourceAvailable = entry.srcn in sampleBySrcn,
                sourceName = sampleBySrcn[entry.srcn]?.name,
                adsr1 = entry.adsr1,
                adsr2 = entry.adsr2,
                gain = entry.gain,
                pitchAdj = entry.pitchAdj,
                nativePitch = entry.nativePitch,
                baselineNativePitch = source.nativePitch,
                envelopeMode = if (NativeInstrumentSound.usesEnvelope(entry)) "adsr" else "gain",
                attackRate = NativeInstrumentSound.attack(entry),
                decayRate = NativeInstrumentSound.decay(entry),
                sustainLevel = NativeInstrumentSound.sustain(entry),
                sustainRate = NativeInstrumentSound.fade(entry),
                gainMode = gainMode,
                gainValue = NativeInstrumentSound.gainValue(entry),
                transposeSemitones = semitones,
                fineTuneCents = fine,
                trackUsage = usage,
            )
        }
        val sharedBank = bankTracks.size > 1
        return SmeditMusicInstrumentBankDetails(
            trackId = targetId,
            trackName = target.info.name,
            songSet = songSet,
            bankName = MusicCatalog.bankName(project, songSet),
            bankKey = bankKey,
            sharedBank = sharedBank,
            sharedTrackCount = bankTracks.size,
            sharedTracks = sharedTracks,
            requestedInstrumentIndices = requested,
            instruments = instruments,
            availableSampleSources = sampleSources,
            warning = if (sharedBank) {
                "Instrument edits affect every track that loads bank $bankKey, and sound effects may also use common slots. No independent bank will be created automatically."
            } else {
                "Instrument edits affect this entire bank, and sound effects may also use common slots."
            },
        )
    }

    private fun effectiveRoomStates(
        roomId: Int,
        currentParser: RomParser,
        liveEdits: RoomEdits?,
    ): List<SmeditRoomStateDetails> {
        val inspection = currentParser.inspectRoomStates(roomId)
        val room = snapshotRoomForResize(liveEdits ?: RoomEdits(roomId))
        if (room.states.isEmpty()) {
            if (!inspection.isComplete) return inspection.states.mapIndexed { index, inspected ->
                SmeditRoomStateDetails(
                    id = "source-state-${index + 1}",
                    index = index,
                    sourceIndex = index,
                    condition = inspected.condition.shortSummary(inspection.area ?: 0),
                    conditionKind = inspected.condition.kind.name,
                    defaultState = inspected.condition.isDefault,
                    readable = false,
                    projectEdited = false,
                    projectFxEdited = false,
                    fxSourceManaged = false,
                    fxReadable = false,
                )
            }
            room.ensureStateManifest(currentParser)
        }
        val sourceManaged = room.asmFxSourceVersion != 0
        return room.effectiveStates.mapIndexed { index, state ->
            val sourceIndex = state.baseSourceStateIndex()
            val inspected = sourceIndex?.let(inspection.states::getOrNull)
            val sourceFields = inspected?.stateDataPcOffset?.let(currentParser::readStateData).orEmpty()
            val commonChange = room.effectiveStateDataChange
            val stateChange = state.effectiveStateDataChange
            fun effectiveField(name: String, common: Int?, specific: Int?): Int? =
                specific ?: common ?: sourceFields[name]
            val managedFxResource = if (sourceManaged) {
                editorState.asmPlmSourceBridge?.fx?.view(roomId, state.id)?.resource
            } else null
            val nativeEntries = if (sourceManaged) {
                managedFxResource?.entries.orEmpty()
            } else {
                sourceFields["fxPtr"]?.let(currentParser::parseFxEntries).orEmpty()
            }
            var effectiveEntries = nativeEntries
            val synthesizedDefault = effectiveEntries.none(RomParser.FxEntry::isDefault)
            if (synthesizedDefault) {
                effectiveEntries = effectiveEntries + emptyDefaultFxEntry()
            }
            if (!sourceManaged) {
                effectiveEntries = effectiveEntries.map { entry ->
                    if (entry.isDefault) {
                        entry.withFxChange(room.fxChange).withFxChange(state.fxChange)
                    } else {
                        val key = entry.doorSelect.toString(16).uppercase().padStart(4, '0')
                        entry.withFxChange(state.doorFxChanges[key])
                    }
                }
            }
            SmeditRoomStateDetails(
                id = state.id,
                index = index,
                sourceIndex = sourceIndex,
                condition = state.effectiveCondition.displaySummary(inspection.area ?: 0),
                conditionKind = state.effectiveCondition.kind.name,
                defaultState = state.effectiveCondition.kind.name == "DEFAULT",
                readable = sourceFields.isNotEmpty() || state.templateSourceStateIndex != null,
                projectEdited = state.hasEdits,
                projectFxEdited = state.fxChange != null || state.doorFxChanges.isNotEmpty() || room.fxChange != null,
                fxSourceManaged = sourceManaged,
                fxReadable = !sourceManaged || managedFxResource != null,
                runtimeIndexedFx = sourceFields["fxPtr"] == 0xA0A4,
                tileset = effectiveField("tileset", commonChange?.tileset, stateChange?.tileset),
                musicData = effectiveField("musicData", commonChange?.musicData, stateChange?.musicData),
                musicTrack = effectiveField("musicTrack", commonChange?.musicTrack, stateChange?.musicTrack),
                bgScrolling = effectiveField("bgScrolling", commonChange?.bgScrolling, stateChange?.bgScrolling),
                levelDataPointer = sourceFields["levelDataPtr"],
                fxPointer = sourceFields["fxPtr"],
                enemySetPointer = sourceFields["enemySetPtr"],
                enemyGraphicsPointer = sourceFields["enemyGfxPtr"],
                roomScrollsPointer = sourceFields["roomScrollsPtr"],
                xraySpecialCasingPointer = sourceFields["xraySpecialCasingPtr"],
                mainAsmPointer = sourceFields["mainAsmPtr"],
                plmSetPointer = sourceFields["plmSetPtr"],
                backgroundPointer = state.libraryBackgroundPointer ?: sourceFields["bgDataPtr"],
                setupAsmPointer = sourceFields["setupAsmPtr"],
                fxEntries = effectiveEntries.map { entry -> fxDetails(entry, synthesizedDefault && entry.isDefault) },
            )
        }
    }

    private fun fxDetails(entry: RomParser.FxEntry, synthesized: Boolean): SmeditFxEntryDetails = SmeditFxEntryDetails(
        selector = if (entry.isDefault) "default" else "door_specific",
        synthesized = synthesized,
        doorSelect = entry.doorSelect,
        doorSelectHex = formatWord(entry.doorSelect),
        sourceDoor = entry.sourceDoor?.caption,
        liquidSurfaceStart = entry.liquidSurfaceStart,
        liquidSurfaceNew = entry.liquidSurfaceNew,
        liquidSpeed = entry.liquidSpeed,
        liquidDelay = entry.liquidDelay,
        fxType = entry.fxType,
        fxTypeName = entry.fxTypeName,
        fxBitA = entry.fxBitA,
        fxBitB = entry.fxBitB,
        fxBitC = entry.fxBitC,
        liquidOptions = NativeLiquidOptions.decodedNames(entry.fxBitC),
        unknownLiquidOptionMask = entry.fxBitC and NativeLiquidOptions.knownMask.inv() and 0xFF,
        paletteFxBitflags = entry.paletteFxBitflags,
        tileAnimBitflags = entry.tileAnimBitflags,
        paletteBlend = entry.paletteBlend,
    )

    override fun patches(): List<SmeditPatchSummary> = editorState.project.patches.map { patch ->
        SmeditPatchSummary(
            id = patch.id,
            name = patch.name,
            description = patch.description,
            enabled = patch.enabled,
            configType = patch.configType,
            configurable = patch.configType != null || patch.configValue != null || !patch.configData.isNullOrEmpty(),
        )
    }

    override fun patch(identifier: String): SmeditPatchDetails? {
        val patch = resolveProjectPatch(editorState.project, identifier) ?: return null
        val schema = patch.configType?.let(SmeditPatchCatalog::configSchema)
            ?: SmeditPatchCatalog.configSchema(patch.id)
        val fields = schema?.fields.orEmpty().map { field ->
            val configured = patch.configData.orEmpty()[field.key]
                ?: patch.configValue.takeIf { field.key in CONFIG_VALUE_ALIASES }
            SmeditPatchConfigField(
                key = field.key,
                label = field.label,
                type = field.type,
                min = field.logicalMin ?: field.min,
                max = field.logicalMax ?: field.max,
                currentValue = configured ?: field.defaultValue,
                defaultValue = field.defaultValue,
                description = field.description,
                category = field.category,
                unit = field.unit,
                choices = field.choices.map { SmeditPatchConfigChoice(it.label, it.value) },
            )
        }
        return SmeditPatchDetails(
            id = patch.id,
            name = patch.name,
            description = patch.description,
            enabled = patch.enabled,
            configType = patch.configType,
            configValue = patch.configValue,
            configData = patch.configData.orEmpty(),
            configurable = schema != null || patch.configValue != null || !patch.configData.isNullOrEmpty(),
            configFieldCount = fields.size,
            configFields = fields,
        )
    }

    override fun palettes(): List<SmeditPaletteSummary> {
        val currentParser = parser() ?: return emptyList()
        val tilesets = (0 until TileGraphics.NUM_TILESETS).map { tilesetId ->
            val status = editorState.tilesetPaletteEditingStatus(tilesetId)
            SmeditPaletteSummary(
                id = "tileset:$tilesetId",
                name = SpritePalettes.tilesetName(tilesetId),
                kind = "tileset",
                category = "rooms",
                description = "Tileset $tilesetId palette (8 rows × 16 colors).",
                colorCount = 128,
                rowCount = 8,
                colorsPerRow = 16,
                editable = status.editable && editorState.readTilesetPalette(tilesetId, currentParser) != null,
                sourceManaged = status.sourceManaged,
                modified = editorState.hasCustomPalette(tilesetId),
                affectedPaletteIds = status.affectedTilesetIds.filterNot { it == tilesetId }.map { "tileset:$it" },
                relatedPaletteIds = when (tilesetId) {
                    TileGraphics.KRAID_TILESET -> listOf(
                        "sprite:boss_kraid",
                        "sprite:boss_kraid_health_bg",
                        "sprite:boss_kraid_health_oam",
                    )
                    DraygonSpritemap.TILESET_ID -> listOf(
                        "sprite:boss_draygon",
                        "sprite:boss_draygon_health",
                    )
                    else -> emptyList()
                },
                usage = when (tilesetId) {
                    TileGraphics.KRAID_TILESET ->
                        "Kraid's spawn-state BG2 body uses row 7 (indices 112–127); keep it aligned with Kraid health-BG row 8."
                    DraygonSpritemap.TILESET_ID ->
                        "Draygon's spawn-state BG2 body uses tileset 28 (\$1C) row 5 (indices 80–95); keep it aligned with Draygon's runtime BG row 5."
                    else -> null
                },
                message = status.message,
            )
        }
        val sprites = SpritePalettes.REGIONS.map { region ->
            val related = when (region.id) {
                "boss_kraid" -> listOf(
                    "sprite:boss_kraid_health_bg",
                    "sprite:boss_kraid_health_oam",
                    "tileset:${TileGraphics.KRAID_TILESET}",
                )
                "boss_kraid_health_bg" -> listOf(
                    "sprite:boss_kraid",
                    "sprite:boss_kraid_health_oam",
                    "tileset:${TileGraphics.KRAID_TILESET}",
                )
                "boss_kraid_health_oam" -> listOf(
                    "sprite:boss_kraid",
                    "sprite:boss_kraid_health_bg",
                    "tileset:${TileGraphics.KRAID_TILESET}",
                )
                "boss_draygon" -> listOf(
                    "sprite:boss_draygon_health",
                    "tileset:${DraygonSpritemap.TILESET_ID}",
                )
                "boss_draygon_health" -> listOf(
                    "sprite:boss_draygon",
                    "tileset:${DraygonSpritemap.TILESET_ID}",
                )
                "boss_phantoon" -> listOf("sprite:boss_phantoon_health")
                "boss_phantoon_health" -> listOf("sprite:boss_phantoon")
                in SpritePalettes.RIDLEY_PALETTE_IDS ->
                    SpritePalettes.RIDLEY_PALETTE_IDS.filterNot { it == region.id }.map { "sprite:$it" }
                else -> emptyList()
            }
            val usage = when (region.id) {
                "boss_kraid" -> "Initial Kraid OBJ rows. Row 0 (indices 0–15) colors the linked hand/foot parts before the first hit."
                "boss_kraid_bg" -> "Kraid room background environment colors; this is not Kraid's body palette."
                "boss_kraid_health_bg" -> "Kraid BG2 body runtime stages. Row 8 (indices 128–143) is full health and should match tileset 26 row 7 for a seamless spawn state."
                "boss_kraid_health_oam" -> "Kraid arm, foot, lint, and nail runtime stages. Row 8 (indices 128–143) is the full-health post-hit OBJ state."
                "boss_draygon" -> "Rows 0–3 are OBJ palettes; row 4 (indices 64–79) is runtime BG row 5 and should match tileset 28 (\$1C) row 5 at spawn; row 5 is hurt flash."
                "boss_draygon_health" -> "Eight four-color health stages. Each row replaces BG row 5 columns 9–12 after Draygon's palette handler runs."
                "boss_phantoon" -> "Row 0 is Phantoon's initial enemy-header palette. Row 1 is an unused copy. The fight fades to and updates the separate health-stage table."
                "boss_phantoon_health" -> "Phantoon's eight runtime health stages drive the BG2 fade-in and combat. Row 7 (indices 112–127) also drives the default full-health assembled preview."
                "boss_spore_spawn" -> "Row 0 colors spore projectiles. Rows 1–4 color the body/stalk from full health through critical. Rows 5–12 color the hardening and defeated body. Room death effects use separate ASM tables."
                SpritePalettes.RIDLEY_BASE_ID -> "Both encounters share this 16-color header palette. SMEDIT uses changed colors 1–14 to generate matching entrance fades unless those tables have explicit overrides. Recolor the separate health table for all combat stages."
                SpritePalettes.RIDLEY_EYE_FADE_ID -> "16 rows of 3 colors for OBJ columns 12–14. Row 0 is fully lit. An explicit project override supplies this entire table."
                SpritePalettes.RIDLEY_BODY_FADE_ID -> "16 rows of 11 colors for OBJ columns 1–11. Row 15 is fully lit. An explicit project override supplies this entire table."
                SpritePalettes.RIDLEY_HEALTH_ID -> "Three rows of 14 colors for OBJ columns 1–14. Norfair uses the rows below 9000, 5400, and 1800 HP. Ceres uses the same palette table with hit-count thresholds."
                else -> null
            }
            SmeditPaletteSummary(
                id = "sprite:${region.id}",
                name = region.name,
                kind = "sprite",
                category = region.category,
                description = region.description,
                colorCount = region.colorCount,
                rowCount = region.rowCount,
                colorsPerRow = region.colorsPerRow,
                editable = editorState.readSpritePalette(region.id, currentParser) != null,
                sourceManaged = false,
                modified = editorState.hasSpritePaletteOverride(region.id),
                relatedPaletteIds = related,
                usage = usage,
                message = if (region.id in SpritePalettes.RIDLEY_ENTRANCE_IDS &&
                    !editorState.hasSpritePaletteOverride(region.id) &&
                    editorState.hasSpritePaletteOverride(SpritePalettes.RIDLEY_BASE_ID)
                ) {
                    "This table follows Ridley's header palette until an explicit override is saved."
                } else null,
            )
        }
        return tilesets + sprites
    }

    override fun palette(identifier: String): SmeditPaletteDetails? {
        val currentParser = parser() ?: return null
        val raw = identifier.trim()
        val summaries = palettes()
        val summary = summaries.singleOrNull { it.id.equals(raw, ignoreCase = true) }
            ?: summaries.singleOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: return null
        val colors = when (summary.kind) {
            "tileset" -> summary.id.substringAfter(':').toIntOrNull()
                ?.let { editorState.readTilesetPalette(it, currentParser) }
            "sprite" -> editorState.readSpritePalette(summary.id.substringAfter(':'), currentParser)
            else -> null
        } ?: return null
        return SmeditPaletteDetails(
            id = summary.id,
            name = summary.name,
            kind = summary.kind,
            category = summary.category,
            description = summary.description,
            colorCount = summary.colorCount,
            rowCount = summary.rowCount,
            colorsPerRow = summary.colorsPerRow,
            editable = summary.editable,
            sourceManaged = summary.sourceManaged,
            modified = summary.modified,
            affectedPaletteIds = summary.affectedPaletteIds,
            relatedPaletteIds = summary.relatedPaletteIds,
            usage = summary.usage,
            message = summary.message,
            colorsBgr555 = colors.toList(),
            colorsRgbHex = colors.map(::bgr555ToRgbHex),
        )
    }

    override fun itemTypes(): List<SmeditItemType> = buildList {
        RomParser.ITEM_DEFS.forEach { item ->
            add(SmeditItemType(item.name, "Visible", item.visibleId, formatWord(item.visibleId)))
            add(SmeditItemType(item.name, "Chozo", item.chozoId, formatWord(item.chozoId)))
            add(SmeditItemType(item.name, "Hidden", item.hiddenId, formatWord(item.hiddenId)))
        }
        editorState.enabledCustomItemPlms().forEach { item ->
            add(SmeditItemType(item.item.name, item.variant, item.plmId, formatWord(item.plmId), custom = true))
        }
    }

    override fun roomItems(roomId: Int): SmeditRoomItemsDetails? {
        val currentParser = parser() ?: return null
        val header = currentParser.readRoomHeader(roomId)?.let { effectiveRoom(it, currentParser) } ?: return null
        val live = editorState.project.rooms[editorState.project.roomKey(roomId)]
        val room = snapshotRoomForResize(live ?: RoomEdits(roomId))
        if (room.states.isEmpty()) {
            if (!currentParser.inspectRoomStates(roomId).isComplete) return null
            room.ensureStateManifest(currentParser)
        }
        val runtimeStates = currentParser.parseRoomStatesWithData(roomId)
        val sourceManaged = room.asmPlmSourceVersion != 0
        val states = room.effectiveStates.mapIndexedNotNull { index, state ->
            val entries = if (sourceManaged) {
                val view = editorState.asmPlmSourceBridge?.managedView(roomId, state.id) ?: return@mapIndexedNotNull null
                if (view.problem != null) return@mapIndexedNotNull null
                view.document?.entries.orEmpty()
            } else {
                val sourceIndex = state.baseSourceStateIndex() ?: return@mapIndexedNotNull null
                val base = runtimeStates.getOrNull(sourceIndex)?.plmSetPtr?.let(currentParser::parsePlmSet).orEmpty()
                base.toMutableList().apply {
                    replayPlmChanges(room.plmChanges)
                    replayPlmChanges(state.plmChanges)
                }
            }
            SmeditRoomItemState(
                id = state.id,
                index = index,
                condition = state.effectiveCondition.displaySummary(header.area),
                items = entries.filter { editorState.isEditorItemPlm(it.id) }.map { entry ->
                    SmeditPlacedItem(
                        name = editorState.customItemNameForPlm(entry.id)
                            ?: RomParser.itemNameForPlm(entry.id)
                            ?: RomParser.plmDisplayName(entry.id, entry.param),
                        plmId = entry.id,
                        plmIdHex = formatWord(entry.id),
                        x = entry.x,
                        y = entry.y,
                        parameter = entry.param,
                        parameterHex = formatWord(entry.param),
                    )
                },
            )
        }
        if (states.size != room.effectiveStates.size) return null
        return SmeditRoomItemsDetails(
            roomId = formatRoomId(roomId),
            roomName = roomInfos().firstOrNull { it.getRoomIdAsInt() == roomId }?.name ?: header.name,
            widthBlocks = header.width * 16,
            heightBlocks = header.height * 16,
            sourceManaged = sourceManaged,
            states = states,
        )
    }

    override fun roomObjects(roomId: Int): SmeditRoomObjectsDetails? {
        val currentParser = parser() ?: return null
        val nativeHeader = currentParser.readRoomHeader(roomId) ?: return null
        val header = effectiveRoom(nativeHeader, currentParser)
        val live = editorState.project.rooms[editorState.project.roomKey(roomId)]
        val room = snapshotRoomForResize(live ?: RoomEdits(roomId))
        if (room.states.isEmpty()) {
            if (!currentParser.inspectRoomStates(roomId).isComplete) return null
            room.ensureStateManifest(currentParser)
        }
        val runtimeStates = currentParser.parseRoomStatesWithData(roomId)
        val sourceManaged = room.asmPlmSourceVersion != 0
        val widthScreens = header.width
        val heightScreens = header.height
        val screenCount = widthScreens * heightScreens

        fun commandsFor(
            state: com.supermetroid.editor.data.RoomStateEdits,
            entry: RomParser.PlmEntry,
        ): List<ScrollCommand>? {
            if (entry.id != 0xB703) return null
            return runCatching {
                if (sourceManaged) {
                    requireNotNull(editorState.asmPlmSourceBridge).scrollCommands(roomId, state.id, entry)
                } else if ((entry.param and 0xFF00) == 0xCC00) {
                    val key = "cmd_${entry.param and 0xFF}"
                    requireNotNull(state.customScrollCommands[key] ?: room.customScrollCommands[key]).toList()
                } else {
                    RomParser.decodeScrollCommands(currentParser, entry.param, widthScreens)
                        .map { (screenIndex, _, value) -> ScrollCommand(screenIndex, value) }
                }
            }.getOrNull()?.takeIf { commands ->
                commands.all { it.screenIndex in 0 until screenCount && it.scrollValue in 0..2 }
            }
        }

        val states = room.effectiveStates.mapIndexedNotNull { stateIndex, state ->
            val entries = if (sourceManaged) {
                val view = editorState.asmPlmSourceBridge?.managedView(roomId, state.id)
                    ?: return@mapIndexedNotNull null
                if (view.problem != null) return@mapIndexedNotNull null
                view.document?.entries ?: return@mapIndexedNotNull null
            } else {
                val sourceIndex = state.baseSourceStateIndex() ?: return@mapIndexedNotNull null
                val base = runtimeStates.getOrNull(sourceIndex)?.plmSetPtr?.let(currentParser::parsePlmSet)
                    ?: return@mapIndexedNotNull null
                base.toMutableList().apply {
                    replayPlmChanges(room.plmChanges)
                    replayPlmChanges(state.plmChanges)
                }
            }
            SmeditRoomObjectState(
                id = state.id,
                index = stateIndex,
                condition = state.effectiveCondition.displaySummary(header.area),
                objects = entries.mapIndexed { objectIndex, entry ->
                    val item = editorState.isEditorItemPlm(entry.id)
                    val saveStation = entry.id == 0xB76F
                    val scrollTrigger = entry.id == 0xB703
                    val category = when {
                        item -> "item"
                        saveStation -> "save_station"
                        scrollTrigger -> "scroll_trigger"
                        RomParser.isStationPlm(entry.id) -> "station"
                        RomParser.isGatePlm(entry.id) -> "gate"
                        RomParser.isDoorCapPlm(entry.id) -> "door_cap"
                        RomParser.isScrollPlm(entry.id) -> "scroll_control"
                        else -> "generic"
                    }
                    val commandStream = commandsFor(state, entry)
                    SmeditRoomObject(
                        index = objectIndex,
                        plmId = entry.id,
                        plmIdHex = formatWord(entry.id),
                        name = editorState.customItemNameForPlm(entry.id)
                            ?: RomParser.plmDisplayName(entry.id, entry.param),
                        category = category,
                        x = entry.x,
                        y = entry.y,
                        parameter = entry.param,
                        parameterHex = formatWord(entry.param),
                        genericEditable = !item && !saveStation && !scrollTrigger,
                        mutationTool = when {
                            item -> "edit_room_item"
                            saveStation -> "room_editor_save_station"
                            scrollTrigger -> "set_room_scroll_trigger_commands"
                            else -> "edit_room_object"
                        },
                        scrollCommands = if (scrollTrigger) commandStream?.map { command ->
                            SmeditScrollTriggerCommand(
                                screenIndex = command.screenIndex,
                                screenX = command.screenIndex % widthScreens,
                                screenY = command.screenIndex / widthScreens,
                                value = command.scrollValue,
                                valueName = SCROLL_VALUE_NAMES.getOrElse(command.scrollValue) { "Unknown" },
                            )
                        } else null,
                        greyDoorUnlock = entry.greyDoorUnlock,
                        switchOptions = entry.switchOptions,
                    )
                },
            )
        }
        if (states.size != room.effectiveStates.size) return null
        return SmeditRoomObjectsDetails(
            roomId = formatRoomId(roomId),
            roomName = roomInfos().firstOrNull { it.getRoomIdAsInt() == roomId }?.name ?: header.name,
            widthBlocks = widthScreens * 16,
            heightBlocks = heightScreens * 16,
            widthScreens = widthScreens,
            heightScreens = heightScreens,
            sourceManaged = sourceManaged,
            states = states,
        )
    }

    override fun roomEnemies(roomId: Int): SmeditRoomEnemiesDetails? {
        val currentParser = parser() ?: return null
        val header = currentParser.readRoomHeader(roomId)?.let { effectiveRoom(it, currentParser) } ?: return null
        val live = editorState.project.rooms[editorState.project.roomKey(roomId)]
        val room = snapshotRoomForResize(live ?: RoomEdits(roomId))
        if (room.states.isEmpty()) {
            if (!currentParser.inspectRoomStates(roomId).isComplete) return null
            room.ensureStateManifest(currentParser)
        }
        val runtimeStates = currentParser.parseRoomStatesWithData(roomId)
        val sourceManaged = room.asmEnemySourceVersion != 0
        val states = room.effectiveStates.mapIndexedNotNull { stateIndex, state ->
            val resource = if (sourceManaged) {
                val view = editorState.asmPlmSourceBridge?.enemies?.view(roomId, state.id)
                    ?: return@mapIndexedNotNull null
                if (view.problem != null) return@mapIndexedNotNull null
                view.resource ?: return@mapIndexedNotNull null
            } else {
                val sourceIndex = state.baseSourceStateIndex() ?: return@mapIndexedNotNull null
                val runtime = runtimeStates.getOrNull(sourceIndex) ?: return@mapIndexedNotNull null
                val originalPopulation = runCatching {
                    readSourceEnemyPopulation(currentParser, runtime.enemySetPtr, "${state.id} population")
                }.getOrNull() ?: return@mapIndexedNotNull null
                val originalGraphics = runCatching {
                    readSourceEnemyGraphics(currentParser, runtime.enemyGfxPtr, "${state.id} graphics")
                }.getOrNull() ?: return@mapIndexedNotNull null
                val entries = runCatching {
                    applyEnemyChanges(originalPopulation.entries, room.enemyChanges + state.enemyChanges)
                }.getOrNull() ?: return@mapIndexedNotNull null
                val graphics = runCatching {
                    completeEnemyGraphics(
                        currentParser,
                        entries,
                        originalPopulation.entries,
                        originalGraphics,
                        originalGraphics,
                    )
                }.getOrNull() ?: return@mapIndexedNotNull null
                com.supermetroid.editor.rom.SourceEnemyResources(
                    originalPopulation.copy(entries = entries),
                    graphics,
                )
            }
            SmeditRoomEnemyState(
                id = state.id,
                index = stateIndex,
                condition = state.effectiveCondition.displaySummary(header.area),
                killCount = resource.population.killCount,
                enemies = resource.population.entries.mapIndexed { index, enemy ->
                    SmeditPlacedEnemy(
                        index = index,
                        enemyId = enemy.id,
                        enemyIdHex = formatWord(enemy.id),
                        name = RomParser.enemyName(enemy.id),
                        x = enemy.x,
                        y = enemy.y,
                        initParam = enemy.initParam,
                        initParamHex = formatWord(enemy.initParam),
                        properties = enemy.properties,
                        propertiesHex = formatWord(enemy.properties),
                        extra1 = enemy.extra1,
                        extra1Hex = formatWord(enemy.extra1),
                        extra2 = enemy.extra2,
                        extra2Hex = formatWord(enemy.extra2),
                        extra3 = enemy.extra3,
                        extra3Hex = formatWord(enemy.extra3),
                    )
                },
                graphics = resource.graphics.entries.map { gfx ->
                    SmeditEnemyGraphicsEntry(
                        enemyId = gfx.speciesId,
                        enemyIdHex = formatWord(gfx.speciesId),
                        name = RomParser.enemyName(gfx.speciesId),
                        vramDestination = gfx.paletteIndex,
                        vramDestinationHex = formatWord(gfx.paletteIndex),
                        paletteOffset = gfx.paletteIndex and 0xFF,
                    )
                },
            )
        }
        if (states.size != room.effectiveStates.size) return null
        return SmeditRoomEnemiesDetails(
            roomId = formatRoomId(roomId),
            roomName = roomInfos().firstOrNull { it.getRoomIdAsInt() == roomId }?.name ?: header.name,
            widthPixels = header.width * 256,
            heightPixels = header.height * 256,
            sourceManaged = sourceManaged,
            states = states,
        )
    }

    override fun roomScrolls(roomId: Int): SmeditRoomScrollsDetails? {
        val currentParser = parser() ?: return null
        val nativeHeader = currentParser.readRoomHeader(roomId) ?: return null
        val header = effectiveRoom(nativeHeader, currentParser)
        val live = editorState.project.rooms[editorState.project.roomKey(roomId)]
        val room = snapshotRoomForResize(live ?: RoomEdits(roomId))
        if (room.states.isEmpty()) {
            if (!currentParser.inspectRoomStates(roomId).isComplete) return null
            room.ensureStateManifest(currentParser)
        }
        val runtimeStates = currentParser.parseRoomStatesWithData(roomId)
        val sourceManaged = room.asmInitialScrollSourceVersion != 0
        val width = header.width
        val height = header.height
        val states = room.effectiveStates.mapIndexedNotNull { stateIndex, state ->
            val resourceId: String
            val values: List<Int>
            if (sourceManaged) {
                val view = editorState.asmPlmSourceBridge?.initialScrolls?.view(roomId, state.id)
                    ?: return@mapIndexedNotNull null
                if (view.problem != null) return@mapIndexedNotNull null
                val resource = view.resource ?: return@mapIndexedNotNull null
                resourceId = resource.identity
                values = resource.values
            } else {
                val sourceIndex = state.baseSourceStateIndex() ?: return@mapIndexedNotNull null
                val runtime = runtimeStates.getOrNull(sourceIndex) ?: return@mapIndexedNotNull null
                val native = currentParser.parseScrollData(runtime.scrollPtr, nativeHeader.width, nativeHeader.height)
                val effective = if (width != nativeHeader.width || height != nativeHeader.height) {
                    resizeScrollGrid(native, nativeHeader.width, nativeHeader.height, width, height)
                } else native.copyOf()
                (room.scrollChanges + state.scrollChanges).forEach { change ->
                    if (change.screenX in 0 until width && change.screenY in 0 until height) {
                        effective[change.screenY * width + change.screenX] = change.newValue
                    }
                }
                resourceId = state.resources.scrolling
                values = effective.toList()
            }
            if (values.size != width * height || values.any { it !in 0..2 }) return@mapIndexedNotNull null
            SmeditRoomScrollState(
                id = state.id,
                index = stateIndex,
                condition = state.effectiveCondition.displaySummary(header.area),
                resourceId = resourceId,
                cells = values.mapIndexed { index, value ->
                    SmeditRoomScrollCell(
                        x = index % width,
                        y = index / width,
                        value = value,
                        valueName = SCROLL_VALUE_NAMES[value],
                    )
                },
            )
        }
        if (states.size != room.effectiveStates.size) return null
        return SmeditRoomScrollsDetails(
            roomId = formatRoomId(roomId),
            roomName = roomInfos().firstOrNull { it.getRoomIdAsInt() == roomId }?.name ?: header.name,
            widthScreens = width,
            heightScreens = height,
            sourceManaged = sourceManaged,
            states = states,
            cameraPresets = room.cameraPresets.toList(),
            cameraTriggers = room.cameraTriggers.toList(),
        )
    }

    override fun roomConnections(roomId: Int, destinationRoomId: Int?, limit: Int): SmeditRoomConnectionsDetails? {
        val currentParser = parser() ?: return null
        return editorState.captureRoomConnections(currentParser, roomInfos()).describeRoomConnections(roomId, destinationRoomId, limit)
    }

    override fun roomDoors(roomId: Int): SmeditRoomDoorsDetails? {
        val currentParser = parser() ?: return null
        val header = currentParser.readRoomHeader(roomId) ?: return null
        val roomNameById = roomInfos().associate { it.getRoomIdAsInt() to it.name }
        val room = editorState.project.rooms[editorState.project.roomKey(roomId)]
        val sourceManaged = (room?.asmDoorSourceVersion ?: 0) != 0
        val sourceEntries = if (sourceManaged) {
            val view = editorState.asmPlmSourceBridge?.doors?.view(roomId) ?: return null
            if (view.problem != null) return null
            view.resource?.entries ?: return null
        } else emptyList()
        val effective = if (sourceManaged) sourceEntries.map { it.entry() }
            else editorState.effectiveDoorsForRoom(roomId, currentParser)
        val consumers = nativeDoorConsumers(currentParser)
        val doors = effective.mapIndexed { index, door ->
            val source = sourceEntries.getOrNull(index)
            val pointerConsumers = if (door.doorDefPtr == 0) emptyList() else consumers[door.doorDefPtr].orEmpty()
            val shared = source?.shared == true || pointerConsumers.map { it.first }.distinct().size > 1
            val sharedConsumers = if (!shared) emptyList() else pointerConsumers.map { (consumerRoomId, consumerIndex) ->
                SmeditDoorConsumer(
                    roomId = formatRoomId(consumerRoomId),
                    roomName = roomNameById[consumerRoomId]
                        ?: currentParser.readRoomHeader(consumerRoomId)?.name
                        ?: "Room ${formatRoomId(consumerRoomId)}",
                    doorIndex = consumerIndex,
                )
            }
            val direction = door.direction.takeIf { door.isConnection }
            val closure = direction?.ushr(2)
            SmeditRoomDoor(
                index = index,
                identity = source?.identity ?: index,
                kind = if (door.isConnection) "connection" else "elevator_placeholder",
                editable = door.isConnection && !shared,
                doorDefPointer = door.doorDefPtr,
                doorDefPointerHex = formatWord(door.doorDefPtr),
                destinationRoomId = door.destRoomPtr.takeIf { door.isConnection }?.let(::formatRoomId),
                destinationRoomName = door.destRoomPtr.takeIf { door.isConnection }?.let { destination ->
                    roomNameById[destination] ?: currentParser.readRoomHeader(destination)?.name
                },
                bitflag = door.bitflag,
                bitflagHex = formatWord(door.bitflag),
                direction = direction?.and(3),
                directionName = door.directionName,
                closure = closure,
                closureName = closure?.let { DOOR_CLOSURE_NAMES.getOrElse(it) { "Custom" } },
                elevator = door.isElevator,
                crossArea = door.isConnection && door.bitflag and 0x40 != 0,
                doorCapCode = door.doorCapCode,
                doorCapCodeHex = formatWord(door.doorCapCode),
                doorCapX = door.doorCapCode and 0xFF,
                doorCapY = door.doorCapCode ushr 8,
                screenX = door.screenX,
                screenY = door.screenY,
                distanceFromDoor = door.distFromDoor,
                distanceFromDoorHex = formatWord(door.distFromDoor),
                entryCode = door.entryCode,
                entryCodeHex = formatWord(door.entryCode),
                arrivalLabel = source?.arrival?.label,
                shared = shared,
                sharedConsumers = sharedConsumers,
                camera = if (!door.isConnection) null else editorState.previewDoorCamera(roomId, index, door, currentParser).let { plan ->
                    SmeditDoorCameraDetails(editorState.doorCameraSetup(roomId, index, door, currentParser), plan.explanation, plan.problem, plan.grids,
                        usesDefault = editorState.doorCameraOverride(roomId, index, door) == null)
                },
            )
        }
        return SmeditRoomDoorsDetails(
            roomId = formatRoomId(roomId),
            roomName = roomNameById[roomId] ?: header.name,
            sourceManaged = sourceManaged,
            doors = doors,
        )
    }

    private data class RoomTileContext(
        val roomId: Int,
        val roomName: String,
        val stateId: String,
        val stateCondition: String,
        val layoutResourceId: String,
        val sourceManaged: Boolean,
        val widthBlocks: Int,
        val heightBlocks: Int,
        val tileset: Int,
        val data: ByteArray,
        val layer2Start: Int?,
        val reusableLibraryBackground: Boolean,
        val graphics: TileGraphics,
    )

    override fun explainRoomBuild(roomId: Int, stateId: String?, resource: String, index: Int): SmeditRoomBuildExplanation? {
        val kind = RoomBuildResource.entries.singleOrNull { it.key == resource } ?: return null
        return RoomBuildInspection.capture(editorState, parser() ?: return null, roomId, stateId).explainResource(kind, index)
    }

    override fun explainTileBuild(roomId: Int, stateId: String?, x: Int, y: Int, layer: Int): SmeditTileBuildExplanation? {
        val currentParser = parser() ?: return null
        return RoomBuildInspection.capture(editorState, currentParser, roomId, stateId)
            .explain(x, y, layer)
    }

    override fun roomTiles(
        roomId: Int,
        stateId: String?,
        coordinates: List<SmeditRoomTileCoordinate>,
    ): SmeditRoomTilesDetails? {
        val context = roomTileContext(roomId, stateId) ?: return null
        val tiles = coordinates.map { coordinate ->
            decodeRoomTile(context, coordinate) ?: return null
        }
        return context.details(tiles)
    }

    override fun findRoomTiles(
        roomId: Int,
        stateId: String?,
        layer: Int,
        metatileIds: Set<Int>,
        paletteRows: Set<Int>,
        colorIndices: Set<Int>,
        colorsBgr555: Set<Int>,
        blockTypes: Set<Int>,
        btsValues: Set<Int>,
        limit: Int,
    ): SmeditRoomTileSearchDetails? {
        val context = roomTileContext(roomId, stateId) ?: return null
        if (layer == 2 && context.layer2Start == null) return null
        if (layer == 2 && (blockTypes.isNotEmpty() || btsValues.isNotEmpty())) return null
        val metatileCache = mutableMapOf<Int, SmeditMetatileDetails>()
        val matches = mutableListOf<SmeditRoomTileSearchMatch>()
        var totalMatches = 0
        for (y in 0 until context.heightBlocks) for (x in 0 until context.widthBlocks) {
            val word = roomBlockWord(context, x, y, layer) ?: continue
            val metatileId = word and 0x3FF
            if (metatileIds.isNotEmpty() && metatileId !in metatileIds) continue
            val blockType = if (layer == 1) (word ushr 12) and 0xF else null
            if (blockTypes.isNotEmpty() && blockType !in blockTypes) continue
            val bts = if (layer == 1) roomBts(context, x, y) else null
            if (btsValues.isNotEmpty() && bts !in btsValues) continue
            val metatile = metatileCache.getOrPut(metatileId) {
                metatileDetails(context.graphics, context.tileset, metatileId) ?: return null
            }
            val rows = metatile.subtiles.map(SmeditMetatileSubtileDetails::paletteRow).distinct().sorted()
            if (paletteRows.isNotEmpty() && rows.none { it in paletteRows }) continue
            val colors = metatile.subtiles.flatMap(SmeditMetatileSubtileDetails::usedColors)
                .distinctBy(SmeditTilePaletteColor::paletteIndex)
            if (colorIndices.isNotEmpty() && colors.none { it.colorIndex in colorIndices }) continue
            if (colorsBgr555.isNotEmpty() && colors.none { it.bgr555 in colorsBgr555 }) continue
            totalMatches++
            if (matches.size >= limit) continue
            matches += SmeditRoomTileSearchMatch(
                x = x,
                y = y,
                layer = layer,
                blockWord = word,
                blockWordHex = formatWord(word),
                metatileId = metatileId,
                metatileIdHex = formatMetatile(metatileId),
                blockType = blockType,
                bts = bts,
                hFlip = word and 0x400 != 0,
                vFlip = word and 0x800 != 0,
                paletteRows = rows,
                usedPaletteIndices = colors.map(SmeditTilePaletteColor::paletteIndex).sorted(),
                usedColorsBgr555 = colors.map(SmeditTilePaletteColor::bgr555).distinct().sorted(),
            )
        }
        return SmeditRoomTileSearchDetails(
            roomId = formatRoomId(context.roomId),
            roomName = context.roomName,
            stateId = context.stateId,
            stateCondition = context.stateCondition,
            layoutResourceId = context.layoutResourceId,
            sourceManaged = context.sourceManaged,
            widthBlocks = context.widthBlocks,
            heightBlocks = context.heightBlocks,
            tileset = context.tileset,
            tilesetPaletteId = "tileset:${context.tileset}",
            hasLayer2 = context.layer2Start != null,
            totalMatches = totalMatches,
            truncated = totalMatches > matches.size,
            matches = matches,
        )
    }

    override fun tilesetMetatile(tileset: Int, metatileId: Int): SmeditMetatileDetails? {
        val currentParser = parser() ?: return null
        val graphics = TileGraphics(currentParser)
        if (!graphics.loadTileset(tileset)) return null
        editorState.applyCustomGfxToTileGraphics(graphics, tileset)
        return metatileDetails(graphics, tileset, metatileId)
    }

    private fun roomTileContext(roomId: Int, requestedStateId: String?): RoomTileContext? {
        val currentParser = parser() ?: return null
        val header = currentParser.readRoomHeader(roomId) ?: return null
        val details = room(roomId) ?: return null
        val live = editorState.project.rooms[editorState.project.roomKey(roomId)]
        val room = snapshotRoomForResize(live ?: RoomEdits(roomId))
        if (room.states.isEmpty()) room.ensureStateManifest(currentParser)
        val state = if (requestedStateId != null) {
            room.states.singleOrNull { it.id == requestedStateId } ?: return null
        } else {
            room.states.singleOrNull {
                it.effectiveCondition.kind == com.supermetroid.editor.data.ProjectRoomStateConditionKind.DEFAULT
            } ?: return null
        }
        val stateDetails = details.states.singleOrNull { it.id == state.id } ?: return null
        val tileset = stateDetails.tileset ?: details.tileset
        val data = runCatching { editorState.effectiveLevelDataForAi(room, state, currentParser) }.getOrNull() ?: return null
        val widthBlocks = details.widthScreens * 16
        val heightBlocks = details.heightScreens * 16
        val layer2Start = embeddedLayer2StartOffset(data, widthBlocks * heightBlocks)
        val graphics = TileGraphics(currentParser)
        if (!graphics.loadTileset(tileset)) return null
        editorState.applyCustomGfxToTileGraphics(graphics, tileset)
        return RoomTileContext(
            roomId = roomId,
            roomName = details.name.ifBlank { header.name },
            stateId = state.id,
            stateCondition = stateDetails.condition,
            layoutResourceId = state.resources.level,
            sourceManaged = room.asmLayoutSourceVersion != 0,
            widthBlocks = widthBlocks,
            heightBlocks = heightBlocks,
            tileset = tileset,
            data = data,
            layer2Start = layer2Start,
            reusableLibraryBackground = state.libraryBackgroundEdits == null &&
                stateDetails.backgroundPointer?.takeIf { it != 0 }?.let(currentParser::readEditableLibraryBackground) != null,
            graphics = graphics,
        )
    }

    private fun RoomTileContext.details(tiles: List<SmeditRoomTileDetails>) = SmeditRoomTilesDetails(
        roomId = formatRoomId(roomId),
        roomName = roomName,
        stateId = stateId,
        stateCondition = stateCondition,
        layoutResourceId = layoutResourceId,
        sourceManaged = sourceManaged,
        widthBlocks = widthBlocks,
        heightBlocks = heightBlocks,
        tileset = tileset,
        tilesetPaletteId = "tileset:$tileset",
        hasLayer2 = layer2Start != null,
        reusableLibraryBackground = reusableLibraryBackground,
        tiles = tiles,
    )

    private fun decodeRoomTile(
        context: RoomTileContext,
        coordinate: SmeditRoomTileCoordinate,
    ): SmeditRoomTileDetails? {
        val word = roomBlockWord(context, coordinate.x, coordinate.y, coordinate.layer) ?: return null
        val metatileId = word and 0x3FF
        val metatile = metatileDetails(context.graphics, context.tileset, metatileId) ?: return null
        val sampled = coordinate.pixelX?.let { requestedX ->
            val requestedY = coordinate.pixelY ?: return null
            val sourceX = if (word and 0x400 != 0) 15 - requestedX else requestedX
            val sourceY = if (word and 0x800 != 0) 15 - requestedY else requestedY
            val quadrantIndex = sourceX / 8 + 2 * (sourceY / 8)
            val subtile = metatile.subtiles[quadrantIndex]
            val colorIndex = context.graphics.readMetatilePixel(metatileId, sourceX, sourceY)
            SmeditSampledTilePixel(
                requestedPixelX = requestedX,
                requestedPixelY = requestedY,
                sourcePixelX = sourceX,
                sourcePixelY = sourceY,
                quadrant = subtile.quadrant,
                tileNumber = subtile.tileNumber,
                paletteRow = subtile.paletteRow,
                color = paletteColor(context.graphics, subtile.paletteRow, colorIndex),
            )
        }
        val bts = if (coordinate.layer == 1) roomBts(context, coordinate.x, coordinate.y) else null
        return SmeditRoomTileDetails(
            x = coordinate.x,
            y = coordinate.y,
            layer = coordinate.layer,
            blockWord = word,
            blockWordHex = formatWord(word),
            metatileId = metatileId,
            metatileIdHex = formatMetatile(metatileId),
            blockType = if (coordinate.layer == 1) (word ushr 12) and 0xF else null,
            bts = bts,
            btsHex = bts?.let(::formatByte),
            hFlip = word and 0x400 != 0,
            vFlip = word and 0x800 != 0,
            metatile = metatile,
            sampledPixel = sampled,
        )
    }

    private fun metatileDetails(
        graphics: TileGraphics,
        tileset: Int,
        metatileId: Int,
    ): SmeditMetatileDetails? {
        val words = graphics.getMetatileWords(metatileId) ?: return null
        val quadrants = listOf("top_left", "top_right", "bottom_left", "bottom_right")
        return SmeditMetatileDetails(
            tileset = tileset,
            metatileId = metatileId,
            metatileIdHex = formatMetatile(metatileId),
            tableSource = graphics.metatileTableSourceLabel(metatileId),
            placeholder = graphics.isPlaceholderMetatile(metatileId),
            subtiles = words.mapIndexed { index, word ->
                val decoded = TileGraphics.decodeMetatileWord(word)
                val usedIndices = graphics.readTileIndices(decoded.tileNum)?.toSet()?.sorted().orEmpty()
                SmeditMetatileSubtileDetails(
                    quadrant = quadrants[index],
                    word = word,
                    wordHex = formatWord(word),
                    tileNumber = decoded.tileNum,
                    tileNumberHex = formatMetatile(decoded.tileNum),
                    tileSource = graphics.tileSourceLabel(decoded.tileNum),
                    paletteRow = decoded.palette,
                    priority = decoded.priority,
                    hFlip = decoded.hFlip,
                    vFlip = decoded.vFlip,
                    usedColorIndices = usedIndices,
                    usedColors = usedIndices.map { paletteColor(graphics, decoded.palette, it) },
                )
            },
        )
    }

    private fun paletteColor(graphics: TileGraphics, row: Int, colorIndex: Int): SmeditTilePaletteColor {
        val bgr555 = graphics.getSnesBgr555(row, colorIndex)
        return SmeditTilePaletteColor(
            colorIndex = colorIndex,
            paletteIndex = row * 16 + colorIndex,
            bgr555 = bgr555,
            bgr555Hex = formatWord(bgr555),
            rgbHex = bgr555ToRgbHex(bgr555),
        )
    }

    private fun roomBlockWord(context: RoomTileContext, x: Int, y: Int, layer: Int): Int? {
        if (x !in 0 until context.widthBlocks || y !in 0 until context.heightBlocks) return null
        val index = y * context.widthBlocks + x
        val offset = if (layer == 1) 2 + index * 2 else (context.layer2Start ?: return null) + index * 2
        if (offset + 1 !in context.data.indices) return null
        return (context.data[offset].toInt() and 0xFF) or ((context.data[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun roomBts(context: RoomTileContext, x: Int, y: Int): Int? {
        if (x !in 0 until context.widthBlocks || y !in 0 until context.heightBlocks || context.data.size < 2) return null
        val layer1Size = (context.data[0].toInt() and 0xFF) or ((context.data[1].toInt() and 0xFF) shl 8)
        val offset = 2 + layer1Size + y * context.widthBlocks + x
        return context.data.getOrNull(offset)?.toInt()?.and(0xFF)
    }

    override fun editorSettings(): SmeditEditorSettingsSummary {
        val settings = AppConfig.load()
        val selectedProvider = AiProviderId.fromConfigId(settings.aiSelectedProvider)
        val configuredSource = selectedProvider?.let { provider ->
            AiCredentialSource.fromConfigId(settings.aiCredentialSources[provider.configId])
                ?: if (credentialStore.hasCredential(provider, AiCredentialSource.ENVIRONMENT)) {
                    AiCredentialSource.ENVIRONMENT
                } else AiCredentialSource.SMEDIT_STORE
        }
        val configuredProvider = selectedProvider?.takeIf { provider ->
            configuredSource != null && credentialStore.hasCredential(provider, configuredSource)
        }
        return SmeditEditorSettingsSummary(
            theme = settings.theme,
            fontSize = settings.fontSize,
            emulatorBackend = settings.emulatorBackend,
            emulatorFollowLiveRoom = settings.emulatorFollowLiveRoom,
            roomSidebarTab = settings.roomSidebarTab,
            roomItemNamesVisible = settings.roomEditorShowItemNames,
            roomMetaNamesVisible = settings.roomEditorShowMetaNames,
            roomEnemyNamesVisible = settings.roomEditorShowEnemyNames,
            aiSelectedProvider = configuredProvider?.configId,
            aiSelectedModel = configuredProvider?.let { settings.aiSelectedModels[it.configId] },
        )
    }

    override fun searchDocs(query: String, limit: Int): List<SmeditDocumentationMatch> {
        return SmeditDocumentation.search(query, limit)
    }

    override fun readDoc(path: String, startLine: Int, maxLines: Int): SmeditDocumentationExcerpt? =
        SmeditDocumentation.read(path, startLine, maxLines)

    override fun projectFiles(): List<SmeditProjectFileSummary> = readableProjectFiles().map { file ->
        val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
        SmeditProjectFileSummary(
            path = file.relativeTo(requireNotNull(projectRoot())).invariantSeparatorsPath,
            kind = file.extension.lowercase().ifBlank { "text" },
            sizeBytes = file.length(),
            lineCount = lines.size,
        )
    }

    override fun searchProjectFiles(query: String, limit: Int): List<SmeditProjectFileMatch> {
        val root = projectRoot() ?: return emptyList()
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val matches = mutableListOf<SmeditProjectFileMatch>()
        for (file in readableProjectFiles()) {
            val path = file.relativeTo(root).invariantSeparatorsPath
            val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
            for ((lineIndex, line) in lines.withIndex()) {
                var start = 0
                while (start <= line.length - needle.length) {
                    val column = line.indexOf(needle, startIndex = start, ignoreCase = true)
                    if (column < 0) break
                    matches += SmeditProjectFileMatch(
                        path = path,
                        line = lineIndex + 1,
                        column = column + 1,
                        text = line.trimEnd().take(MAX_DOCUMENTATION_SNIPPET),
                    )
                    if (matches.size >= limit.coerceIn(1, 100)) return matches
                    start = column + needle.length.coerceAtLeast(1)
                }
            }
        }
        return matches
    }

    override fun readProjectFile(path: String, startLine: Int, maxLines: Int): SmeditProjectFileExcerpt? {
        val root = projectRoot() ?: return null
        val file = resolveProjectTextFile(root, path) ?: return null
        val lines = runCatching { file.readLines() }.getOrNull() ?: return null
        val from = (startLine - 1).coerceAtLeast(0)
        if (from >= lines.size) return null
        val selected = lines.subList(from, minOf(lines.size, from + maxLines.coerceIn(1, 200)))
        return SmeditProjectFileExcerpt(
            path = file.relativeTo(root).invariantSeparatorsPath,
            startLine = from + 1,
            endLine = from + selected.size,
            text = selected.joinToString("\n").take(MAX_DOCUMENTATION_EXCERPT),
        )
    }

    override fun asmFiles(): List<SmeditAsmFileSummary> = asmWorkspaceState.searchSourceTexts().map { source ->
        SmeditAsmFileSummary(
            fileId = source.fileId,
            displayName = source.displayName,
            unsaved = source.fileId in asmWorkspaceState.unsavedSourceFileIds,
            lineCount = source.text.lineSequence().count(),
            characterCount = source.text.length,
        )
    }

    override fun readAsmFile(fileId: String, startLine: Int, maxLines: Int): SmeditAsmFileExcerpt? {
        val source = asmWorkspaceState.searchSourceTexts().singleOrNull { it.fileId == fileId } ?: return null
        val lines = source.text.lines()
        val from = (startLine - 1).coerceAtLeast(0)
        if (from >= lines.size) return null
        val selected = lines.subList(from, minOf(lines.size, from + maxLines.coerceIn(1, 200)))
        return SmeditAsmFileExcerpt(
            fileId = source.fileId,
            displayName = source.displayName,
            unsaved = source.fileId in asmWorkspaceState.unsavedSourceFileIds,
            startLine = from + 1,
            endLine = from + selected.size,
            text = selected.joinToString("\n").take(MAX_ASM_EXCERPT),
        )
    }

    override fun asmModules(): List<SmeditAsmModuleSummary> =
        (asmWorkspaceState.moduleLibrary.entries() + asmWorkspaceState.projectModuleFileIds.mapNotNull(asmWorkspaceState::moduleSource))
            .map { module ->
                val draft = if (asmWorkspaceState.isLibraryModule(module.id) && asmWorkspaceState.hasUnsavedSourceChanges(module.id)) {
                    asmWorkspaceState.moduleSource(module.id)
                } else null
                moduleSummary(draft ?: module)
            }

    override fun readAsmModule(id: String, startLine: Int, maxLines: Int): SmeditAsmModuleExcerpt? {
        val module = asmWorkspaceState.moduleSource(id) ?: return null
        val lines = module.text.lineSequence().drop(startLine - 1).take(maxLines).toList()
        if (lines.isEmpty()) return null
        return SmeditAsmModuleExcerpt(moduleSummary(module), startLine, startLine + lines.lastIndex,
            lines.joinToString("\n").take(MAX_ASM_EXCERPT))
    }

    private fun moduleSummary(module: AsmModuleSource): SmeditAsmModuleSummary = SmeditAsmModuleSummary(
        module.id, module.title, module.description, module.revision, module.text.lineSequence().count(),
        enabled = if (asmWorkspaceState.isProjectModule(module.id)) asmWorkspaceState.isProjectModuleEnabled(module.id) else null,
        unsaved = asmWorkspaceState.hasUnsavedSourceChanges(module.id),
    )

    override fun projectChanges(): SmeditProjectChanges {
        val project = editorState.project
        val categories = mutableListOf<SmeditProjectChangeCategory>()
        fun add(category: String, count: Int, details: Iterable<String> = emptyList()) {
            if (count > 0) categories += SmeditProjectChangeCategory(category, count, details.take(25))
        }
        val roomNames = roomInfos().associate { it.getRoomIdAsInt() to it.name }
        val editedRooms = project.rooms.values.filter { it.hasEdits }
        add("edited_rooms", editedRooms.size, editedRooms.map { "${formatRoomId(it.roomId)} · ${roomNames[it.roomId] ?: "Room"}" })
        add("new_rooms", project.newRooms.size, project.newRooms.map { "${it.id} · ${it.name}" })
        val enabledPatches = project.patches.filter { it.enabled }
        add("enabled_patches", enabledPatches.size, enabledPatches.map { "${it.id} · ${it.name}" })
        add("tile_defaults", project.tileDefaults.size, project.tileDefaults.keys.sorted())
        val graphics = buildList {
            addAll(project.customGfx.varGfx.keys.map { "tileset $it variable graphics" })
            if (project.customGfx.creGfx != null) add("shared CRE graphics")
            addAll(project.customGfx.tileTables.keys.map { "tileset $it metatiles" })
            if (project.customGfx.creTileTable != null) add("shared CRE metatiles")
            addAll(project.customGfx.enemyGfx.keys.map { "enemy $it graphics" })
            addAll(project.customGfx.spriteTileBlocks.keys.map { "$it sprite tiles" })
            addAll(project.customGfx.palettes.keys.map { "tileset $it palette" })
            addAll(project.customGfx.spritePalettes.keys.map { "$it sprite palette" })
            addAll(project.customGfx.visualTileBlocks.keys.map { "$it visual tiles" })
            addAll(project.customGfx.visualPalettes.keys.map { "$it visual palette" })
            addAll(project.customGfx.paletteEffects.keys.map { "$it palette effect" })
            if (project.customGfx.samusCommunitySource != null) add("Samus community sprite source")
        }
        add("graphics_and_palettes", graphics.size, graphics)
        add("tile_patterns", project.patterns.size, project.patterns.map { "${it.id} · ${it.name}" })
        val minimapCount = project.minimapEdits.values.sumOf { it.size } + project.mapStationEdits.values.sumOf { it.size }
        add("minimap", minimapCount, (project.minimapEdits.keys + project.mapStationEdits.keys).distinct().sorted().map { "area $it" })
        add("text", project.textEdits.size, project.textEdits.keys.sorted())
        add("credits", project.creditsGroups.size, project.creditsGroups.mapIndexed { index, group -> group.header.ifBlank { "group ${index + 1}" } })
        add("room_names", project.roomNameOverrides.size, project.roomNameOverrides.keys.sorted())
        add("custom_asm", project.customAsm.size, project.customAsm.keys.sorted())
        val musicCount = project.musicEdits.size + project.musicBanks.size + project.musicTracks.size +
            project.musicInstrumentBanks.size + project.musicInstrumentNames.size + project.musicSampleNames.size
        add("music", musicCount, (project.musicEdits.keys + project.musicTracks.keys + project.musicInstrumentBanks.keys).distinct().sorted())
        add("sound_effects", project.soundEffectEdits.size + project.soundEffectPrograms.size,
            (project.soundEffectEdits.keys + project.soundEffectPrograms.keys).distinct().sorted())
        add("source_images", project.sourceImages.size, project.sourceImages.values.map { it.relativePath }.sorted())

        val warnings = mutableListOf<String>()
        val semanticIndex = parser()?.let { currentParser ->
            runCatching { AsmSemanticBridge.buildIndex(currentParser) }.getOrElse {
                warnings += "ASM semantic ownership index was unavailable: ${it.message ?: "unknown error"}"
                null
            }
        }
        val asmSources = runCatching { asmWorkspaceState.projectSourceChangesSnapshot(semanticIndex) }
            .getOrElse {
                warnings += "ASM source change inventory was unavailable: ${it.message ?: "unknown error"}"
                emptyList()
            }.map { change ->
                SmeditAsmSourceChangeSummary(
                    fileId = change.fileId,
                    kind = change.semantic.kind.label,
                    title = change.semantic.title,
                    detail = change.semantic.detail,
                    origin = change.semantic.origin.label,
                    projectModule = change.projectModule,
                    enabled = change.enabled,
                    savedOverride = change.savedBankOverride,
                    unsaved = change.unsavedBuffer,
                )
            }
        val asmAssets = runCatching { asmWorkspaceState.projectAssetChangesSnapshot(semanticIndex) }
            .getOrElse {
                warnings += "ASM asset change inventory was unavailable: ${it.message ?: "unknown error"}"
                emptyList()
            }.map { change ->
                SmeditAsmAssetChangeSummary(
                    path = change.assetPath,
                    kind = change.semantic.kind.label,
                    title = change.semantic.title,
                    detail = change.semantic.detail,
                    origin = change.semantic.origin.label,
                    sizeBytes = change.size,
                    changedBytes = change.changedBytes,
                    managed = change.managed,
                )
            }
        return SmeditProjectChanges(
            dirty = editorState.dirty,
            projectCategoryCount = categories.size,
            projectChangeCount = categories.sumOf { it.count },
            categories = categories,
            asmSources = asmSources,
            asmAssets = asmAssets,
            warnings = warnings,
        )
    }

    override fun validateProject(limit: Int): SmeditValidationReport {
        val currentParser = parser()
        if (currentParser == null) {
            val issue = SmeditValidationIssue("ERROR", "Workspace", null, "Project", "No ROM is loaded for validation.")
            return SmeditValidationReport(0, 1, 0, 0, false, listOf(issue))
        }
        val roomIds = roomInfos().map(RoomInfo::getRoomIdAsInt)
        val issues = RomValidator.validate(currentParser, roomIds, editorState.project)
        val bounded = issues.take(limit.coerceIn(1, 100)).map { issue ->
            SmeditValidationIssue(
                severity = issue.severity.name,
                category = issue.category,
                roomId = issue.roomId?.let(::formatRoomId),
                roomName = issue.roomName,
                message = issue.message,
            )
        }
        return SmeditValidationReport(
            roomCount = roomIds.size,
            errorCount = issues.count { it.severity == RomValidator.Severity.ERROR },
            warningCount = issues.count { it.severity == RomValidator.Severity.WARNING },
            infoCount = issues.count { it.severity == RomValidator.Severity.INFO },
            truncated = bounded.size < issues.size,
            issues = bounded,
        )
    }

    override fun findResourceUsages(resourceType: String, identifier: String, limit: Int): List<SmeditResourceUsage> {
        val currentParser = parser()
        val project = editorState.project
        val maxResults = limit.coerceIn(1, 100)
        val results = mutableListOf<SmeditResourceUsage>()
        fun add(usage: SmeditResourceUsage) {
            if (results.size < maxResults) results += usage
        }
        fun roomId(raw: String): Int? = raw.trim().removePrefix("0x").removePrefix("0X").removePrefix("\$")
            .toIntOrNull(16)?.takeIf { it in 0..0xFFFF }
        val inferredType = when {
            resourceType != "auto" -> resourceType
            roomId(identifier)?.let { id -> roomInfos().any { it.getRoomIdAsInt() == id } } == true -> "room"
            Regex("(?i)[0-9a-f]{2}:[0-9a-f]{2}").matches(identifier.trim()) -> "music_track"
            identifier.startsWith("tileset:", true) || identifier.startsWith("sprite:", true) -> "palette"
            resolveProjectPatch(project, identifier) != null -> "patch"
            else -> "asm_text"
        }

        when (inferredType) {
            "room" -> {
                val targetId = roomId(identifier) ?: roomInfos().singleOrNull {
                    it.name.equals(identifier, true) || it.handle.equals(identifier, true)
                }?.getRoomIdAsInt()
                if (targetId != null && currentParser != null) {
                    for (sourceInfo in roomInfos()) {
                        val sourceId = sourceInfo.getRoomIdAsInt()
                        val header = currentParser.readRoomHeader(sourceId) ?: continue
                        val nativeDoors = currentParser.parseDoorList(header.doorOut)
                        val editedDoors = project.rooms[project.roomKey(sourceId)]?.effectiveDoorChanges.orEmpty()
                            .associateBy { it.doorIndex }
                        val doorIndices = (nativeDoors.indices + editedDoors.keys).distinct().sorted()
                        doorIndices.forEach { index ->
                            val edited = editedDoors[index]
                            val native = nativeDoors.getOrNull(index)
                            val destination = edited?.destRoomPtr ?: native?.takeIf { it.isConnection }?.destRoomPtr
                            if (destination == targetId) add(SmeditResourceUsage(
                                "room", formatRoomId(targetId), "incoming_door", "room", formatRoomId(sourceId),
                                sourceInfo.name,
                                "${if (edited != null) "Edited door" else "Door"} ${index + 1} leads to ${formatRoomId(targetId)}.",
                            ))
                        }
                    }
                    project.newRooms.forEach { source ->
                        source.doors.forEachIndexed { index, door ->
                            if (door.destination.equals(project.romRoomDestination(targetId), true)) add(SmeditResourceUsage(
                                "room", formatRoomId(targetId), "project_room_door", "project_room", source.id,
                                source.name, "Door ${index + 1} leads to ${formatRoomId(targetId)}.",
                            ))
                        }
                    }
                }
            }
            "music_track" -> if (currentParser != null) {
                val track = MusicAiSupport.track(currentParser, project, identifier)
                if (track != null) for (info in roomInfos()) {
                    val details = room(info.getRoomIdAsInt()) ?: continue
                    details.states.filter {
                        it.musicData == track.info.songSet && it.musicTrack == track.info.playIndex
                    }.forEach { state -> add(SmeditResourceUsage(
                        "music_track", MusicAiSupport.trackId(track.info.songSet, track.info.playIndex), "room_state_music",
                        "room_state", "${details.id}:${state.id}", details.name,
                        "State ${state.index + 1} (${state.condition}) uses ${track.info.name}.",
                    )) }
                }
            }
            "palette" -> {
                val target = palette(identifier)
                val tileset = target?.id?.removePrefix("tileset:")?.toIntOrNull()
                if (tileset != null) for (info in roomInfos()) {
                    val details = room(info.getRoomIdAsInt()) ?: continue
                    details.states.filter { it.tileset == tileset }.forEach { state -> add(SmeditResourceUsage(
                        "palette", target.id, "room_state_tileset", "room_state", "${details.id}:${state.id}",
                        details.name, "State ${state.index + 1} (${state.condition}) uses tileset $tileset.",
                    )) }
                }
                target?.relatedPaletteIds.orEmpty().forEach { related -> add(SmeditResourceUsage(
                    "palette", target?.id ?: identifier, "related_palette", "palette", related, related,
                    "Semantically related palette; it is not changed implicitly.",
                )) }
            }
            "patch" -> {
                val patch = resolveProjectPatch(project, identifier)
                if (patch != null) {
                    val itemIds = patch.customItems.flatMap { listOfNotNull(it.visiblePlmId, it.chozoPlmId, it.hiddenPlmId) }.toSet()
                    if (itemIds.isNotEmpty()) for (info in roomInfos()) {
                        val items = roomItems(info.getRoomIdAsInt()) ?: continue
                        items.states.forEach { state -> state.items.filter { it.plmId in itemIds }.forEach { item -> add(
                            SmeditResourceUsage(
                                "patch", patch.id, "custom_item", "room_state", "${items.roomId}:${state.id}",
                                items.roomName, "${item.name} at (${item.x}, ${item.y}) depends on ${patch.name}.",
                            ),
                        ) } }
                    }
                }
            }
        }
        if (results.size < maxResults) {
            findAsmSourceText(asmWorkspaceState.searchSourceTexts(), identifier, limit = maxResults - results.size).forEach { match ->
                add(SmeditResourceUsage(
                    inferredType, identifier, "asm_reference", "asm_file", match.fileId, match.displayName,
                    "Line ${match.lineIndex + 1}, column ${match.columnIndex + 1}: ${match.line.trim().take(300)}",
                ))
            }
        }
        return results
    }

    override fun searchAsm(query: String, limit: Int): List<SmeditAsmSearchMatch> =
        findAsmSourceText(asmWorkspaceState.searchSourceTexts(), query, limit = limit).map { match ->
            SmeditAsmSearchMatch(
                fileId = match.fileId,
                displayName = match.displayName,
                line = match.lineIndex + 1,
                column = match.columnIndex + 1,
                text = match.line.trimEnd().take(500),
            )
        }

    private fun projectRoot(): File? = editorState.projectFilePath.takeIf(String::isNotBlank)
        ?.let { runCatching { File(it).canonicalFile.parentFile }.getOrNull() }

    private fun readableProjectFiles(): List<File> {
        val root = projectRoot() ?: return emptyList()
        val rootPrefix = root.canonicalFile.path + File.separator
        return root.walkTopDown().onEnter { directory ->
            directory == root || directory.name !in PROJECT_IGNORED_DIRECTORIES && !directory.name.startsWith('.') &&
                runCatching { directory.canonicalFile.path.startsWith(rootPrefix) }.getOrDefault(false)
        }.filter { file ->
            file.isFile && !file.name.startsWith('.') && file.length() <= MAX_PROJECT_TEXT_BYTES &&
                file.extension.lowercase() in PROJECT_TEXT_EXTENSIONS &&
                runCatching { file.canonicalFile.path.startsWith(rootPrefix) }.getOrDefault(false)
        }.sortedBy { it.relativeTo(root).invariantSeparatorsPath }.toList()
    }

    private fun resolveProjectTextFile(root: File, path: String): File? {
        val normalized = path.trim().replace('\\', '/')
        if (normalized.startsWith('/') || normalized.split('/').any { it == ".." || it.startsWith('.') }) return null
        val file = runCatching { File(root, normalized).canonicalFile }.getOrNull() ?: return null
        val rootPrefix = root.canonicalFile.path + File.separator
        return file.takeIf {
            it.path.startsWith(rootPrefix) && it.isFile && it.length() <= MAX_PROJECT_TEXT_BYTES &&
                it.extension.lowercase() in PROJECT_TEXT_EXTENSIONS &&
                it.relativeTo(root).invariantSeparatorsPath.split('/').none(PROJECT_IGNORED_DIRECTORIES::contains)
        }
    }

    private fun effectiveRoom(base: Room, currentParser: RomParser): Room {
        val edits = editorState.project.rooms[editorState.project.roomKey(base.roomId)] ?: return base
        val header = edits.effectiveHeaderChange
        val selectedState = if (editorState.currentRoomId == base.roomId) {
            edits.effectiveStates.firstOrNull { it.id == editorState.currentStateId }
        } else null
        val state = selectedState?.effectiveStateDataChange ?: edits.effectiveStateDataChange
        val runtime = if (editorState.currentRoomId == base.roomId) {
            runCatching { editorState.applyCurrentStateData(base, currentParser) }.getOrDefault(base)
        } else base
        return runtime.copy(
            index = header?.index ?: runtime.index,
            area = header?.area ?: runtime.area,
            mapX = header?.mapX ?: runtime.mapX,
            mapY = header?.mapY ?: runtime.mapY,
            width = header?.width ?: runtime.width,
            height = header?.height ?: runtime.height,
            upScroller = header?.upScroller ?: runtime.upScroller,
            downScroller = header?.downScroller ?: runtime.downScroller,
            creBitflag = header?.creBitflag ?: runtime.creBitflag,
            doorOut = header?.doorOut ?: runtime.doorOut,
            tileset = state?.tileset ?: runtime.tileset,
            musicData = state?.musicData ?: runtime.musicData,
            musicTrack = state?.musicTrack ?: runtime.musicTrack,
            bgScrolling = state?.bgScrolling ?: runtime.bgScrolling,
        )
    }

    private fun formatRoomId(roomId: Int): String = "0x" + roomId.toString(16).uppercase().padStart(4, '0')
    private fun formatWord(value: Int): String = "0x" + value.toString(16).uppercase().padStart(4, '0')
    private fun formatMetatile(value: Int): String = "0x" + value.toString(16).uppercase().padStart(3, '0')
    private fun formatByte(value: Int): String = "0x" + value.toString(16).uppercase().padStart(2, '0')

    private fun bgr555ToRgbHex(color: Int): String {
        val red = color and 0x1F
        val green = (color ushr 5) and 0x1F
        val blue = (color ushr 10) and 0x1F
        fun expand(value: Int) = (value * 255 + 15) / 31
        return "#%02X%02X%02X".format(expand(red), expand(green), expand(blue))
    }

    private companion object {
        val SCROLL_VALUE_NAMES = listOf("Red", "Blue", "Green")
        val DOOR_CLOSURE_NAMES = listOf("None", "Blue door", "Escape gate")
        val CONFIG_VALUE_ALIASES = setOf("seconds", "total_seconds", "totalSeconds")
        val PROJECT_TEXT_EXTENSIONS = setOf("md", "txt", "rst", "adoc", "json", "toml", "yaml", "yml", "cfg", "ini", "csv")
        val PROJECT_IGNORED_DIRECTORIES = setOf("states", "saves", "save-states", "build", "out")
        const val MAX_PROJECT_TEXT_BYTES = 2L * 1024L * 1024L
        const val MAX_DOCUMENTATION_SNIPPET = 700
        const val MAX_DOCUMENTATION_EXCERPT = 30_000
        const val MAX_ASM_EXCERPT = 40_000
    }
}

internal fun resolveProjectPatch(project: SmEditProject, identifier: String): SmPatch? {
    val raw = identifier.trim()
    if (raw.isEmpty()) return null
    val resolved = SmeditPatchCatalog.resolvePatchKey(raw)
    fun unique(predicate: (SmPatch) -> Boolean) = project.patches.filter(predicate).singleOrNull()
    unique { it.id.equals(raw, ignoreCase = true) }?.let { return it }
    unique { it.configType?.equals(raw, ignoreCase = true) == true }?.let { return it }
    unique { it.id.equals(resolved, ignoreCase = true) }?.let { return it }
    unique { it.name.equals(raw, ignoreCase = true) }?.let { return it }
    val normalized = raw.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
    return unique { patch ->
        patch.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_') == normalized
    }
}
