package com.supermetroid.editor.api

import com.supermetroid.editor.ai.AiCredentialStore
import com.supermetroid.editor.ai.AiCredentialSource
import com.supermetroid.editor.ai.AiProviderId
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.asm.findAsmSourceText
import com.supermetroid.editor.data.AppConfig
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.MusicTrackEdit
import com.supermetroid.editor.headless.SmeditPatchCatalog
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.NativeLiquidOptions
import com.supermetroid.editor.rom.DraygonSpritemap
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.displaySummary
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.emptyDefaultFxEntry
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.withFxChange
import com.supermetroid.editor.asm.snapshotRoomForResize
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.MusicAiSupport
import com.supermetroid.editor.ui.MusicCatalog
import com.supermetroid.editor.ui.InstrumentDescriptions
import com.supermetroid.editor.ui.MusicBankResolver
import com.supermetroid.editor.ui.MusicInstrumentBanks
import com.supermetroid.editor.ui.MusicSampleBanks
import com.supermetroid.editor.ui.MusicSampleCatalog
import com.supermetroid.editor.ui.NativeInstrumentSound
import java.io.File
import kotlin.math.roundToInt

internal class DesktopSmeditWorkspaceAccess(
    private val editorState: EditorState,
    private val asmWorkspaceState: AsmWorkspaceState,
    private val parser: () -> RomParser?,
    private val roomInfos: () -> List<RoomInfo>,
    private val selectedRoom: () -> RoomInfo?,
    private val credentialStore: AiCredentialStore = AiCredentialStore(),
) : SmeditWorkspaceAccess {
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
        val matchingNotes = selectedChannels.flatMap { channelIndex ->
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
        val matchingCommands = selectedChannels.flatMap { channelIndex ->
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
                notesTruncated = notes.size < matchingNoteCounts.getOrDefault(channelIndex, 0),
                commandsTruncated = commands.size < matchingCommandCounts.getOrDefault(channelIndex, 0),
                notes = notes,
                commands = commands,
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
        )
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
                backgroundPointer = sourceFields["bgDataPtr"],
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
                else -> emptyList()
            }
            val usage = when (region.id) {
                "boss_kraid" -> "Initial Kraid OBJ rows. Row 0 (indices 0–15) colors the linked hand/foot parts before the first hit."
                "boss_kraid_bg" -> "Kraid room background environment colors; this is not Kraid's body palette."
                "boss_kraid_health_bg" -> "Kraid BG2 body runtime stages. Row 8 (indices 128–143) is full health and should match tileset 26 row 7 for a seamless spawn state."
                "boss_kraid_health_oam" -> "Kraid arm, foot, lint, and nail runtime stages. Row 8 (indices 128–143) is the full-health post-hit OBJ state."
                "boss_draygon" -> "Rows 0–3 are OBJ palettes; row 4 (indices 64–79) is runtime BG row 5 and should match tileset 28 (\$1C) row 5 at spawn; row 5 is hurt flash."
                "boss_draygon_health" -> "Eight four-color health stages. Each row replaces BG row 5 columns 9–12 after Draygon's palette handler runs."
                "boss_phantoon" -> "Phantoon's initial/base rows. The fight's health handler replaces these with the separate runtime health-stage table."
                "boss_phantoon_health" -> "Phantoon's eight runtime health stages. Row 7 (indices 112–127) drives the default full-health assembled preview."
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
                applyPlmChanges(applyPlmChanges(base, room.plmChanges), state.plmChanges)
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
        val graphics: TileGraphics,
    )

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
        val root = documentationRoot() ?: return emptyList()
        val phrase = query.trim().lowercase()
        val tokens = phrase.split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 }
            .distinct()
        if (phrase.isEmpty()) return emptyList()
        data class ScoredMatch(val score: Int, val match: SmeditDocumentationMatch)

        return root.walkTopDown()
            .filter { file ->
                file.isFile && file.length() <= MAX_DOCUMENTATION_BYTES &&
                    file.extension.lowercase() in DOCUMENTATION_EXTENSIONS
            }
            .flatMap { file ->
                val relativePath = file.relativeTo(root).invariantSeparatorsPath
                val pathText = relativePath.lowercase()
                runCatching { file.readLines() }.getOrDefault(emptyList()).asSequence().mapIndexedNotNull { index, line ->
                    val text = line.trim()
                    if (text.isEmpty()) return@mapIndexedNotNull null
                    val lower = text.lowercase()
                    val tokenHits = tokens.count { it in lower }
                    val pathHits = tokens.count { it in pathText }
                    val exactPhrase = phrase.length >= 3 && phrase in lower
                    if (!exactPhrase && tokenHits == 0 && pathHits == 0) return@mapIndexedNotNull null
                    ScoredMatch(
                        score = (if (exactPhrase) 1000 else 0) + tokenHits * 20 + pathHits * 3,
                        match = SmeditDocumentationMatch(relativePath, index + 1, text.take(MAX_DOCUMENTATION_SNIPPET)),
                    )
                }
            }
            .sortedWith(compareByDescending<ScoredMatch> { it.score }.thenBy { it.match.path }.thenBy { it.match.line })
            .take(limit.coerceIn(1, 100))
            .map(ScoredMatch::match)
            .toList()
    }

    override fun readDoc(path: String, startLine: Int, maxLines: Int): SmeditDocumentationExcerpt? {
        val root = documentationRoot() ?: return null
        val normalized = path.trim().replace('\\', '/')
        if (normalized.startsWith('/') || normalized.split('/').any { it == ".." }) return null
        val file = runCatching { File(root, normalized).canonicalFile }.getOrNull() ?: return null
        val rootPath = root.canonicalFile.path + File.separator
        if (!file.path.startsWith(rootPath) || !file.isFile || file.length() > MAX_DOCUMENTATION_BYTES ||
            file.extension.lowercase() !in DOCUMENTATION_EXTENSIONS
        ) return null
        val lines = runCatching { file.readLines() }.getOrNull() ?: return null
        val from = (startLine - 1).coerceAtLeast(0)
        if (from >= lines.size) return null
        val selected = lines.subList(from, minOf(lines.size, from + maxLines.coerceIn(1, 200)))
        return SmeditDocumentationExcerpt(
            path = file.relativeTo(root).invariantSeparatorsPath,
            startLine = from + 1,
            endLine = from + selected.size,
            text = selected.joinToString("\n").take(MAX_DOCUMENTATION_EXCERPT),
        )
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

    private fun documentationRoot(): File? {
        val seeds = buildList {
            add(File(System.getProperty("user.dir")))
            editorState.projectFilePath.takeIf(String::isNotBlank)?.let { add(File(it).absoluteFile.parentFile) }
        }
        return seeds.asSequence().flatMap { seed ->
            generateSequence(runCatching { seed.canonicalFile }.getOrNull()) { it.parentFile }.take(12)
        }.map { File(it, "docs") }
            .firstOrNull { it.isDirectory && File(it, "CONTEXT.md").isFile }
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

    private fun applyPlmChanges(
        source: List<RomParser.PlmEntry>,
        changes: List<com.supermetroid.editor.data.PlmChange>,
    ): List<RomParser.PlmEntry> = source.toMutableList().also { result ->
        changes.forEach { change ->
            when (change.action) {
                "add" -> result += RomParser.PlmEntry(change.plmId, change.x, change.y, change.param)
                "remove" -> result.removeAll { it.id == change.plmId && it.x == change.x && it.y == change.y }
            }
        }
    }

    private fun bgr555ToRgbHex(color: Int): String {
        val red = color and 0x1F
        val green = (color ushr 5) and 0x1F
        val blue = (color ushr 10) and 0x1F
        fun expand(value: Int) = (value * 255 + 15) / 31
        return "#%02X%02X%02X".format(expand(red), expand(green), expand(blue))
    }

    private companion object {
        val CONFIG_VALUE_ALIASES = setOf("seconds", "total_seconds", "totalSeconds")
        val DOCUMENTATION_EXTENSIONS = setOf("md", "txt")
        const val MAX_DOCUMENTATION_BYTES = 2L * 1024L * 1024L
        const val MAX_DOCUMENTATION_SNIPPET = 700
        const val MAX_DOCUMENTATION_EXCERPT = 30_000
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
