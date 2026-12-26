package com.supermetroid.editor.api

import com.supermetroid.editor.data.MusicTrackEdit
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.ui.*
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

private fun revision(vararg parts: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256")
    for (bytes in parts) {
        digest.update("${bytes.size}:".encodeToByteArray())
        digest.update(bytes)
    }
    return digest.digest().take(16).joinToString("") { "%02x".format(it) }
}

internal fun SoundPreset.revision() = revision(SoundPresets.encode(this).encodeToByteArray())

/** Covers the complete effective arrangement, independent of the event window returned to the model. */
internal fun MusicAiSupport.Track.revision(project: SmEditProject): String {
    val bank = MusicInstrumentBanks.key(info.songSet)
    return revision(
        project.projectId.encodeToByteArray(),
        Json.encodeToString(MusicEditConversion.toProjectEdit(info, song)).encodeToByteArray(),
        Json.encodeToString(project.musicBanks[bank]).encodeToByteArray(),
        Json.encodeToString(project.musicInstrumentBanks[bank]).encodeToByteArray(),
        Json.encodeToString(project.musicEdits.filterValues { it.songSet == info.songSet && it.nativePayload != null }).encodeToByteArray(),
    )
}

/** Inspect the same resolved bank, sample directory and verified empty slots as the sound editor. */
internal class AiSoundBank(private val parser: RomParser, private val project: SmEditProject, val track: MusicAiSupport.Track) {
    val set = track.info.songSet
    val key = MusicInstrumentBanks.key(set)
    val id = MusicAiSupport.trackId(set, track.info.playIndex)
    private val name = MusicCatalog.bankName(project, set)
    val ram = MusicBankResolver.sourceRam(parser, project, set)
    private val tracks = MusicCatalog.tracks(project).filter { it.songSet == set }
        .associate { MusicAiSupport.trackId(it.songSet, it.playIndex) to it.name }
    private val recordings by lazy { SoundPresets.recordings(ram) }
    val overview = SoundBankManagement.inspect(parser, target(24))
    val details by lazy {
        val state = revision(
            project.projectId.encodeToByteArray(), id.encodeToByteArray(), ram,
            Json.encodeToString(tracks).encodeToByteArray(),
            Json.encodeToString(project.musicBanks[key]).encodeToByteArray(),
            Json.encodeToString(project.musicInstrumentBanks[key]).encodeToByteArray(),
            Json.encodeToString(project.musicInstrumentNames.filterKeys { it.startsWith("$key:") }).encodeToByteArray(),
            Json.encodeToString(project.musicTracks.filterValues { it.songSet == set }).encodeToByteArray(),
            Json.encodeToString(project.musicEdits.filterValues { it.songSet == set }).encodeToByteArray(),
        )
        SmeditMusicBank(id, name, state, tracks, tracks.size > 1, overview.freeBytes, overview.largestGap, overview.preferredGap,
            overview.freeSampleSlots, overview.emptySounds,
            overview.samples.map { SmeditBankSample(it.srcn, it.name, it.bytes, it.users) },
            track.song.channels.flatMap { it.notes }.groupingBy { it.instrument }.eachCount(),
            listOfNotNull(overview.creationProblem,
                "Sound changes affect this bank and may change game effects. A new recording needs one sample slot and one contiguous gap. ROM expansion cannot increase the 64 KiB of SPC RAM.",
                if (overview.samples.any { it.users.size == 1 }) "To free a single-user project sample, preview with replace_sample set to its source number." else null
            ).joinToString(" "))
    }

    fun inspectStorage(): SmeditMusicBank {
        val footprint = try {
            MusicRomExporter(project, {}).preview(parser)
        } catch (problem: Exception) {
            return details.copy(romCheckProblem = problem.message ?: "Unable to measure sound ROM usage.")
        }
        val cost = footprint.bankCosts[set]
        return details.copy(
            musicRomReservedBytes = footprint.reservedBytes,
            bankRomReservedBytes = cost?.reservedBytes ?: 0,
            bankRomUploadBytes = cost?.uploadBytes ?: 0,
        )
    }

    fun target(index: Int) = SampleBankPreview.Target(set, NspcSequence.Note(0, 96, 164, instrument = index),
        name, project.musicInstrumentNames[MusicTrackEdit.key(set, index)] ?: "Sound #$index", project, track.info.id)

    fun replacing(source: Int, instrument: Int? = null): AiSoundBank {
        val index = overview.samples.singleOrNull { it.srcn == source }?.users?.singleOrNull()
        require(index != null && (instrument == null || index == instrument)) {
            "Only a project sample used exclusively by the destination instrument can be replaced."
        }
        val copy = requireNotNull(SoundPresets.replacement(parser, target(index))) { "Cannot release sample #$source." }
        require(copy.sample.srcn == source) { "The recording changed. Inspect the bank again." }
        return AiSoundBank(parser, copy.destination.project, track)
    }

    fun fit(preset: SoundPreset) = when {
        preset.noiseSource != null -> "noise"
        SoundPresets.matchingSource(recordings, preset) != null -> "reuse"
        overview.freeSampleSlots.isEmpty() -> "no_sample_slot"
        preset.byteCount <= overview.largestGap -> "fits"
        else -> "too_large"
    }

    fun pitchWarning(index: Int, preset: SoundPreset): String? {
        if (preset.noiseSource != null) return null
        val pitch = preset.instrument(index).nativePitch
        val outOfRange = track.song.channels.flatMap { it.notes }
            .filter { it.instrument == index && it.noteValue in NspcSequence.NOTE_MIN..NspcSequence.NOTE_MAX }
            .map { it.noteValue }.distinct().sorted().firstOrNull {
                SampleAuthoring.basePitch(ram, it).toLong() * pitch / 256 !in 1L..0x3FFFL
            } ?: return null
        return "The written pitch ${NspcSequence.noteToName(outOfRange)} exceeds the DSP range with this tuning. Check high notes or choose a shorter waveform period."
    }
}

internal fun SoundPresetLibrary.describe(bank: AiSoundBank?, query: String, offset: Int, limit: Int, replaceSample: Int?): SmeditSoundPresets {
    val library = load()
    val matches = library.presets.filter { it.name.contains(query, ignoreCase = true) }
    return SmeditSoundPresets(matches.drop(offset).take(limit).map { preset ->
        val fit = bank?.fit(preset)
        val compact = if (fit == "too_large") CompactSoundPreset.size(preset, bank.overview.largestGap, bank.overview.preferredGap) else null
        SmeditSoundPreset(preset.id, preset.revision(), preset.name, preset.byteCount, preset.loopByteOffset?.let { it / 9 * 16 },
            preset.noiseSource?.and(31), preset.instrument(0).nativePitch, preset.adsr1, preset.adsr2, preset.gain, fit, compact?.bytes)
    }, matches.size, library.problems.size, bank?.id, replaceSample)
}

/** Generate PCM through the normal workbench and import via the checked preset path. */
internal fun AiSoundBank.generate(args: JsonObject, index: Int): SoundPreset {
    fun number(field: String, default: Int, range: IntRange): Int {
        val value = args[field] ?: return default
        return (value as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.takeIf { it in range }
            ?: throw IllegalArgumentException("$field must be an integer in $range.")
    }
    val name = (args["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
    require(name.length in 1..64) { "Name the sound using 1–64 characters." }
    val shape = SampleAuthoring.Shape.entries.singleOrNull { it.name.lowercase() == (args["waveform"] as? JsonPrimitive)?.content }
        ?: throw IllegalArgumentException("Choose sine, triangle, pulse, saw or noise.")
    val period = number("period_frames", 48, 32..512)
    val original = SampleAuthoring.generate(shape, period)
    val frames = number("frames", original.pcm.size, 16..original.pcm.size)
    val loop = number("loop_start", original.loopStart ?: -1, -1 until frames).takeIf { it >= 0 }
    require(shape == SampleAuthoring.Shape.NOISE || loop == null || (frames - loop) % period == 0) {
        "Choose a loop length that holds whole waveform periods to keep the pitch stable."
    }
    val crossfade = number("crossfade_frames", 0, 0..256)
    require(loop != null || crossfade == 0) { "Crossfade requires a loop." }
    val pcm = args["harmonics"]?.let { raw ->
        require(shape == SampleAuthoring.Shape.SINE && raw is JsonArray && raw.size in 1..8) {
            "Use 1–8 harmonic levels with a sine waveform."
        }
        val levels = raw.map { value ->
            (value as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.takeIf { it in 0..100 }
                ?: throw IllegalArgumentException("Harmonic levels must be integers from 0 through 100.")
        }
        require(levels.first() > 0) { "The fundamental must be audible." }
        val scale = 24000.0 / levels.sum()
        List(original.pcm.size) { frame ->
            (scale * levels.indices.sumOf { levels[it] * sin(2 * PI * (it + 1) * frame / period) }).roundToInt()
        }
    } ?: original.pcm
    val draft = original.copy(name = name, pcm = pcm, trimEnd = frames, loopStart = loop,
        gainPercent = number("level_percent", 45, 1..100), crossfadeFrames = crossfade)
    require(crossfade <= SampleLoopPolish.maxCrossfade(draft)) { "Crossfade exceeds half the loop." }
    val encoded = SampleAuthoring.encode(draft)
    require(encoded.pcm.any { it.toInt() != 0 }) { "Generated recording is silent." }
    val current = overview.instruments.single { it.index == index }
    val empty = InstrumentDescriptions.empty(current)
    val native = number("native_pitch", if (shape == SampleAuthoring.Shape.NOISE) {
        current.nativePitch.takeIf { it > 0 } ?: 256
    } else SampleAuthoring.periodTuning(ram, period), 1..65535)
    return SoundPreset(UUID.randomUUID().toString(), name,
        if (empty) 0xB8 else current.adsr1, if (empty) 0xA6 else current.adsr2, if (empty) 0xB8 else current.gain,
        SoundPresets.packPitch(native), Base64.getEncoder().encodeToString(encoded.brr), encoded.loopByteOffset)
}
