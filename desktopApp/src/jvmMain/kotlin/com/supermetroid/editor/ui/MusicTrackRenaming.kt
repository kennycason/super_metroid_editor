package com.supermetroid.editor.ui

import com.supermetroid.editor.data.MusicTrackEdit
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.SpcData

/** Identity-preserving rename for project-authored tracks. */
internal object MusicTrackRenaming {
    data class Plan(
        val before: SmEditProject,
        val after: SmEditProject,
        val track: SpcData.TrackInfo,
        val previousName: String,
    )

    fun plan(input: SmEditProject, track: SpcData.TrackInfo, requestedName: String): Plan {
        val key = MusicTrackEdit.key(track.songSet, track.playIndex)
        val definition = input.musicTracks[key]
            ?: error("Only project-created tracks can be renamed. Clone this track first.")
        val name = requestedName.trim()
        require(name.isNotEmpty() && name.length <= 80) { "Name the track using 1–80 characters" }
        require(name != definition.name) { "The track is already named $name" }

        val before = MusicBankTransitions.snapshot(input)
        val after = MusicBankTransitions.snapshot(input)
        after.musicTracks[key] = requireNotNull(after.musicTracks[key]).copy(name = name)
        after.musicEdits[key]?.let { edit -> after.musicEdits[key] = edit.copy(trackName = name) }
        MusicCatalog.validate(after)

        return Plan(
            before = before,
            after = after,
            track = track.copy(name = name),
            previousName = definition.name,
        )
    }
}
