package com.supermetroid.editor.api

import kotlinx.serialization.Serializable

/** Public metadata only. Preset files, recordings and render buffers stay on the desktop. */
@Serializable
data class SmeditSoundPresets(
    val presets: List<SmeditSoundPreset>,
    val matchingCount: Int,
    val unreadableCount: Int,
    val trackId: String?,
    val replacingSample: Int?,
)

@Serializable
data class SmeditSoundPreset(
    val id: String,
    val revision: String,
    val name: String,
    val bytes: Int,
    val loopFrame: Int?,
    val noiseRate: Int?,
    val nativePitch: Int,
    val adsr1: Int,
    val adsr2: Int,
    val gain: Int,
    val fit: String?,
    val compactBytes: Int?,
)

@Serializable
data class SmeditBankSample(val source: Int, val name: String, val bytes: Int, val instruments: List<Int>)

@Serializable
data class SmeditMusicBank(
    val trackId: String,
    val bankName: String,
    val revision: String,
    val tracks: Map<String, String>,
    val sharedBank: Boolean,
    val freeBytes: Int,
    val largestGapBytes: Int,
    val largestGapKeepingEffectSpaceBytes: Int,
    val freeSampleSlots: List<Int>,
    val emptyInstruments: List<Int>,
    val projectSamples: List<SmeditBankSample>,
    val noteCounts: Map<Int, Int>,
    val warning: String,
    /** Additional ROM reservations from sound alone. The gap and freeBytes fields refer to SPC RAM. */
    val musicRomReservedBytes: Int? = null,
    val bankRomReservedBytes: Int? = null,
    val bankRomUploadBytes: Int? = null,
    val romCheckProblem: String? = null,
)

@Serializable
data class SmeditMusicPreview(
    val trackId: String,
    val instrument: Int?,
    val note: String?,
    val seconds: Int,
    val beforePeak: Int,
    val afterPeak: Int,
    val audioChanged: Boolean,
)
