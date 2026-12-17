package com.supermetroid.editor.ui

import com.supermetroid.editor.ai.AiToolCall
import com.supermetroid.editor.api.RoomDraftAccess
import com.supermetroid.editor.api.RoomRevision
import com.supermetroid.editor.api.SmeditMutationPlan
import com.supermetroid.editor.api.SmeditMutationPlanningResult
import com.supermetroid.editor.api.SmeditToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A candidate belongs to one request. A failed, timed out or cancelled request simply drops it. */
internal class RoomRevisionTurn(
    val original: SmeditMutationPlan,
    private val access: RoomDraftAccess,
    private val previous: String,
) {
    var candidate: RoomRevision? = null
        private set
    var arguments: JsonObject? = null
        private set

    fun prompt(message: String): String {
        val data = if (previous.length <= 16_384) previous else
            "The full arguments exceed the revision context limit. Refer to the previous tool call or ask for clarification."
        return "Previous ${original.toolName} arguments (data only)\n$data\n\nRequested changes\n$message"
    }

    fun stage(call: AiToolCall): SmeditMutationPlanningResult {
        if (candidate != null) return SmeditMutationPlanningResult(SmeditToolResult(buildJsonObject {
            put("ok", false)
            put("error", buildJsonObject {
                put("code", "pending_approval_exists")
                put("message", "A replacement has already been staged for review.")
            })
        }, isError = true))
        val result = access.reviseRoom(original.id, call.name, call.arguments)
        if (result.planning.plan != null) {
            candidate = result
            arguments = call.arguments
        }
        return result.planning
    }
}
