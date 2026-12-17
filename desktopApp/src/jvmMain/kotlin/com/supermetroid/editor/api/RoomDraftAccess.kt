package com.supermetroid.editor.api

import com.supermetroid.editor.ui.AiRoomDraft
import kotlinx.serialization.json.JsonObject

/** Desktop-only, ephemeral access. Neither layouts nor render buffers belong in the chat DTOs. */
internal interface RoomDraftAccess {
    fun roomDraft(planId: String, stateId: String): AiRoomDraft
    fun reviseRoom(planId: String, tool: String, arguments: JsonObject, selection: DraftSelection? = null): RoomRevision
}

/** Publish only after the entire provider turn succeeds, including the reply after the tool call. */
internal class RoomRevision(
    val planning: SmeditMutationPlanningResult,
    val publish: () -> Unit = { error("There is no replacement room plan.") },
)

internal val SmeditMutationPlan.previewStates: List<String>
    get() = when {
        roomCreation != null -> listOf("state-1")
        roomTiles != null -> roomTiles.stateIds
        roomRestore != null && roomRestore.content != "items" -> roomRestore.states.map { it.stateId }
        else -> emptyList()
    }
