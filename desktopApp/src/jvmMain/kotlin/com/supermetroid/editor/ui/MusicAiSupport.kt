package com.supermetroid.editor.ui

import com.supermetroid.editor.data.MusicTrackEdit
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SpcData

/** Small, deterministic bridge between the sound editor's project model and semantic AI tools. */
internal object MusicAiSupport {
    data class Track(
        val info: SpcData.TrackInfo,
        val song: NspcSequence.Song,
        val edited: Boolean,
        val projectOwned: Boolean,
        val imported: Boolean,
    )

    fun trackId(songSet: Int, playIndex: Int): String = MusicTrackEdit.key(songSet, playIndex)

    fun resolveTrackInfo(project: SmEditProject, identifier: String): SpcData.TrackInfo? {
        val tracks = MusicCatalog.tracks(project)
        parseTrackId(identifier)?.let { (songSet, playIndex) ->
            return tracks.singleOrNull { it.songSet == songSet && it.playIndex == playIndex }
        }
        // A native arrangement may have an authored title. Keep its original name as a lookup alias.
        val name = identifier.trim()
        val nativeIds = SpcData.KNOWN_TRACKS.filter { it.name.equals(name, ignoreCase = true) }.map { it.id }
        return tracks.singleOrNull { it.name.equals(name, ignoreCase = true) || it.id in nativeIds }
    }

    fun tracks(parser: RomParser, project: SmEditProject): List<Track> {
        val resolvedRams = mutableMapOf<Int, ByteArray>()
        return MusicCatalog.tracks(project).map { info ->
            resolve(parser, project, info, resolvedRams)
        }
    }

    fun track(parser: RomParser, project: SmEditProject, identifier: String): Track? {
        val info = resolveTrackInfo(project, identifier) ?: return null
        return resolve(parser, project, info, mutableMapOf())
    }

    fun copySong(song: NspcSequence.Song): NspcSequence.Song = NspcSequence.Song(
        tempo = song.tempo,
        title = song.title,
        isModified = song.isModified,
        looping = song.looping,
    ).also { copy ->
        song.channels.forEachIndexed { channelIndex, channel ->
            copy.channels[channelIndex].notes += channel.notes.map { note ->
                NspcSequence.Note(
                    tick = note.tick,
                    duration = note.duration,
                    noteValue = note.noteValue,
                    velocity = note.velocity,
                    quantize = note.quantize,
                    instrument = note.instrument,
                )
            }
            copy.channels[channelIndex].commands += channel.commands.map { command ->
                NspcSequence.ControlCommand(
                    tick = command.tick,
                    command = command.command,
                    params = command.params.copyOf(),
                    sourceAddress = command.sourceAddress,
                )
            }
        }
    }

    private fun resolve(
        parser: RomParser,
        project: SmEditProject,
        info: SpcData.TrackInfo,
        resolvedRams: MutableMap<Int, ByteArray>,
    ): Track {
        val key = trackId(info.songSet, info.playIndex)
        val edit = project.musicEdits[key]
        val baseline = MusicCatalog.baseline(project, info.songSet, info.playIndex)
        fun nativeSong(): NspcSequence.Song = NspcSequence.parse(
            resolvedRams.getOrPut(info.songSet) { MusicBankResolver.resolve(parser, project, info.songSet).ram },
            info.playIndex,
        )
        val song = when {
            edit != null -> MusicEditConversion.toSong(
                edit,
                fallbackLooping = baseline?.looping ?: nativeSong().looping,
            )
            baseline != null -> baseline
            else -> nativeSong()
        }
        song.title = info.name
        return Track(
            info = info,
            song = song,
            edited = edit != null,
            projectOwned = key in project.musicTracks,
            imported = edit?.nativePayload != null,
        )
    }

    private fun parseTrackId(raw: String): Pair<Int, Int>? {
        val normalized = raw.trim().uppercase().removePrefix("0X").removePrefix("$")
        val match = Regex("^([0-9A-F]{1,2}):([0-9A-F]{1,2})$").matchEntire(normalized) ?: return null
        return match.groupValues[1].toInt(16) to match.groupValues[2].toInt(16)
    }
}
