package com.supermetroid.editor.api

import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomSegmentFailure
import com.supermetroid.editor.ui.MusicRomExporter
import com.supermetroid.editor.ui.ProjectFileService
import com.supermetroid.editor.ui.RomExporter
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// A standalone editable ROM can have an empty project path. The detached build takes its bytes
// from the parser and never opens, saves or publishes this logical input name.
internal fun SmEditProject.musicTrialInput() = if (romPath.isBlank()) copy(romPath = "in-memory.sfc") else this

/** A sound bank can fit the SPC and still take the last contiguous slot needed by a room or tileset. */
internal data class MusicRomReview(
    val beforeBytes: Int?,
    val afterBytes: Int,
    val bank: MusicRomExporter.BankCost?,
    val otherUploads: List<MusicRomExporter.BankCost>,
    val projectCheck: String,
) {
    private val delta get() = beforeBytes?.let { afterBytes - it }

    fun summary() = buildString {
        append("Sound ROM · ")
        if (beforeBytes == null) append("$afterBytes B reserved (previous cost unavailable)")
        else append("$beforeBytes → $afterBytes B reserved (${if (afterBytes > beforeBytes) "+" else ""}$delta B)")
        bank?.let { append("\n${it.summary()}") }
        for (copy in otherUploads) append("\nAlso affected · ${copy.summary()}")
        append("\n$projectCheck")
    }

    fun json() = buildJsonObject {
        beforeBytes?.let { put("before_bytes", it) }
        put("after_bytes", afterBytes)
        delta?.let { put("delta_bytes", it) }
        put("bank_reserved_bytes", bank?.reservedBytes ?: 0)
        put("bank_full_upload_bytes", bank?.uploadBytes ?: 0)
        put("project_check", projectCheck)
    }
}

private data class TrialFailure(val status: String, val allocation: RomSegmentFailure?)

/** No save, artifact publication or ASM compilation. Exporter metadata hydration stays in this copy. */
private fun trialBuild(parser: RomParser, project: SmEditProject): TrialFailure? {
    var status = ""
    var allocation: RomSegmentFailure? = null
    val built = RomExporter(
        ProjectFileService.snapshotProject(project.musicTrialInput()), RomParser(parser.copyRomData(), parser.roomCatalog),
        onStatus = { status = it }, logWritePlanDetails = false,
        onRomSpaceSnapshot = { allocation = it.allocationFailure },
    ).build()
    return if (built != null) null else TrialFailure(status, allocation)
}

internal fun reviewMusicRom(
    parser: RomParser,
    before: SmEditProject,
    after: SmEditProject,
    target: Int,
    footprint: MusicRomExporter.Footprint? = null,
): MusicRomReview {
    val proposed = footprint ?: MusicRomExporter(after, {}).preview(parser)
    // An existing invalid arrangement must still be repairable. Unknown is different from zero.
    val previous = try {
        MusicRomExporter(before, {}).preview(parser)
    } catch (_: IllegalArgumentException) { null }
      catch (_: IllegalStateException) { null }
    val cost = proposed.bankCosts[target]
    // A source-bank change can force a previously identical copied palette to detach.
    val otherUploads = proposed.bankCosts.filter { (set, bank) ->
        set != target && bank.uploadBytes > 0 && previous != null && previous.bankCosts[set]?.uploadBytes != bank.uploadBytes
    }.values.sortedByDescending { it.reservedBytes }.take(3)
    val check = if (after.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
        "Checked sound only. Build from ASM to verify space with compiled sources."
    } else {
        val failure = trialBuild(parser, after)
        val allocation = failure?.allocation
        when {
            failure == null -> "Project trial build passed."
            allocation != null -> error(
                "Music change blocked before approval. Sound would reserve ${proposed.reservedBytes} B of ROM. " +
                    (cost?.let { it.summary() + ". " } ?: "") +
                    otherUploads.joinToString("") { it.summary() + ". " } +
                    "${allocation.request.label} needs ${allocation.request.size} contiguous bytes, " +
                    "largest compatible block ${allocation.largestCompatibleBytes} B. " +
                    "Check ROM Space Planner. For a remix, prefer the existing track when sharing is safe."
            )
            // An unrelated pre-existing build error should not prevent corrections to a song.
            trialBuild(parser, before)?.status == failure.status ->
                "Checked sound only. The project already fails its trial build. See Build for details."
            else -> error("Music change blocked because the project trial build failed. Review the build log and ROM Space Planner.")
        }
    }
    return MusicRomReview(previous?.reservedBytes, proposed.reservedBytes, cost, otherUploads, check)
}
