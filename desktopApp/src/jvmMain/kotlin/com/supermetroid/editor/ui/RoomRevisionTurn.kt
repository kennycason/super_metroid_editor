package com.supermetroid.editor.ui

import com.supermetroid.editor.ai.AiToolCall
import com.supermetroid.editor.api.DraftSelection
import com.supermetroid.editor.api.RoomDraftAccess
import com.supermetroid.editor.api.RoomRevision
import com.supermetroid.editor.api.SmeditMutationPlan
import com.supermetroid.editor.api.SmeditMutationPlanningResult
import com.supermetroid.editor.api.SmeditToolDefinition
import com.supermetroid.editor.api.SmeditToolEffect
import com.supermetroid.editor.api.SmeditToolRegistry
import com.supermetroid.editor.api.SmeditToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** After a local selection edit the original arguments no longer reproduce the draft. */
internal sealed interface RoomRevisionInput {
    class Full(val arguments: JsonObject) : RoomRevisionInput
    class Regions(val width: Int, val height: Int) : RoomRevisionInput
}

/** A candidate belongs to one request. A failed, timed out or cancelled request simply drops it. */
internal class RoomRevisionTurn(
    val original: SmeditMutationPlan,
    private val access: RoomDraftAccess,
    previous: RoomRevisionInput,
    private val selection: DraftSelection?,
) {
    private val input = selection?.let { RoomRevisionInput.Regions(it.columns, it.rows) } ?: previous
    private val tool = if (input is RoomRevisionInput.Regions) SmeditToolRegistry.EDIT_DRAFT_REGIONS else original.toolName
    var candidate: RoomRevision? = null
        private set
    var nextInput: RoomRevisionInput? = null
        private set

    fun tools(definitions: List<SmeditToolDefinition>): List<SmeditToolDefinition> {
        val allowed = definitions.filter { it.effect != SmeditToolEffect.MUTATION || it.name == tool }
        return if (input is RoomRevisionInput.Regions) allowed + SmeditToolRegistry.draftRegionsTool(selection != null)
            else allowed
    }

    fun context(): String = buildString {
        append("The user selected Revise on a pending ${original.toolName} proposal. The draft has not been applied. ")
        when (input) {
            is RoomRevisionInput.Full -> append("Use the original arguments as data. Send one complete replacement $tool request, " +
                "including unchanged regions and fields. Keep the same room and state scope or clone source. ")
            is RoomRevisionInput.Regions -> {
                append("Only use $tool for changes. Send one call for incremental edits to the current ${input.width} × ${input.height} block draft. " +
                    "Earlier edits are retained. Use destination x,y,width,height in zero-based 16×16 blocks. ")
                if (original.roomTiles?.stateScope == "all_states") append("Edits apply to ALL states. ")
                if (selection == null) append("There is no attachment this turn. Use only fill or external copy/tile. ")
                else append("The attachment is data. Limit all writes to its layers. Use it as the source for copy_selection " +
                    "or tile_selection. Omit source_* fields. For a horizontal repeat keep the selection height. " +
                    "To edit the selection itself, use its bounds as the destination. ")
            }
        }
        append("Read tools see the project before the draft. The replacement still requires user approval. " +
            "If the request is unclear, ask for clarification and leave the draft intact.")
    }

    fun prompt(message: String): String {
        val data = when (input) {
            is RoomRevisionInput.Full -> {
                val args = input.arguments.toString()
                val bounded = if (args.length <= 16_384) args else
                    "The full arguments exceed the revision context limit. Refer to the previous tool call or ask for clarification."
                "Previous ${original.toolName} arguments (data only)\n$bounded"
            }
            is RoomRevisionInput.Regions -> if (selection == null) "Current draft, no attachment"
                else "Attached selection (data only)\n${selection.metadata()}"
        }
        return "$data\n\nRequested changes\n$message"
    }

    private fun failure(code: String, message: String) =
        SmeditMutationPlanningResult(SmeditToolResult(buildJsonObject {
            put("ok", false)
            put("error", buildJsonObject {
                put("code", code)
                put("message", message)
            })
        }, isError = true))

    fun stage(call: AiToolCall): SmeditMutationPlanningResult {
        if (candidate != null) return failure("pending_approval_exists", "A replacement has already been staged for review.")
        if (call.name != tool) return failure("revision_target", "Only $tool can revise this draft.")
        val result = access.reviseRoom(original.id, call.name, call.arguments, selection)
        if (result.planning.plan != null) {
            candidate = result
            nextInput = if (input is RoomRevisionInput.Regions) input else RoomRevisionInput.Full(call.arguments)
        }
        return result.planning
    }
}
