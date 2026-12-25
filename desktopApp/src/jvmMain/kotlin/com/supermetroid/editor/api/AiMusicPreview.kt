package com.supermetroid.editor.api

import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.NativeSpcEmulator
import com.supermetroid.editor.rom.NspcRenderer
import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.ui.InstrumentAudition
import com.supermetroid.editor.ui.MusicAiSupport
import com.supermetroid.editor.ui.MusicBankResolver
import kotlin.math.abs

internal interface MusicPreviewAccess {
    fun musicPreview(planId: String): AiMusicPreview
}

/** Frozen inputs only. No speaker access, project writes or fallback to an unedited song. */
internal class AiMusicPreview(
    private val parser: RomParser,
    private val music: SmeditMusicMutationPlan,
    private val before: SmEditProject,
    private val after: SmEditProject,
) {
    fun render(proposed: Boolean, instrument: Int?, noteValue: Int): ShortArray {
        check(NativeSpcEmulator.isAvailable()) { "Native SPC playback is unavailable." }
        val project = if (proposed) after else before
        val id = if (!proposed && music.projectTrackCreated) requireNotNull(music.sourceTrackId) else music.targetTrackId
        val track = requireNotNull(MusicAiSupport.resolveTrackInfo(project, id)) { "This track is unavailable." }
        val ram = MusicBankResolver.resolve(parser, project, track.songSet).ram
        if (instrument == null) {
            return NativeSpcEmulator().use { engine ->
                engine.loadFromRam(ram, emptyList(), track.playIndex, playbackWarmupSeconds = 0)
                engine.renderMono(TRACK_SECONDS)
            }
        }
        require(music.instrumentChanges.any { it.index == instrument }) { "Choose a changed sound on the approval card." }
        require(noteValue in NspcSequence.NOTE_MIN..NspcSequence.NOTE_MAX) { "Choose a pitch from C1 to B6." }
        val entry = NspcRenderer.readInstrumentTable(ram).single { it.index == instrument }
        val note = NspcSequence.Note(0, 96, noteValue, instrument = instrument)
        return InstrumentAudition.render(InstrumentAudition.build(ram, entry, note))
    }

    fun compare(instrument: Int?, noteValue: Int): SmeditMusicPreview {
        val original = render(false, instrument, noteValue)
        val proposed = render(true, instrument, noteValue)
        return SmeditMusicPreview(music.targetTrackId, instrument, instrument?.let { NspcSequence.noteToName(noteValue) },
            proposed.size / NativeSpcEmulator.SAMPLE_RATE, original.maxOf { abs(it.toInt()) },
            proposed.maxOf { abs(it.toInt()) }, !original.contentEquals(proposed))
    }

    companion object { const val TRACK_SECONDS = 15 }
}
