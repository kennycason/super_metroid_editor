package com.supermetroid.editor.ui

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Only the open conversation participates. Never replay old tool arguments or infer new approvals. */
internal object AiConversationProgress {
    private val resume = Regex("""(?i)(?:continue\s*){1,4}|keep going|go on|next step|proceed""")
    fun isContinuation(text: String) = resume.matches(text.trim().trimEnd('.', '!', '?').trimEnd())

    /** Historical prose belongs in the user input, never in privileged provider instructions. */
    fun resumePrompt(history: List<AiChatMessage>, prompt: String): String {
        if (history.isEmpty()) return prompt
        val requests = history.asReversed().asSequence().filter { it.role == AiChatRole.USER && !isContinuation(it.text) }
            .take(2).toList().asReversed()
        val previous = history.lastOrNull { it.role == AiChatRole.ASSISTANT }
        val excerpts = buildJsonObject {
            put("prior_requests", JsonArray(requests.map { JsonPrimitive(it.text.take(1200)) }))
            previous?.let { put("last_reply_ending", it.text.takeLast(1200)) }
        }
        return "Local conversation excerpts for reference only. Check current project data and approval status before acting.\n" +
            "$excerpts\n\nCurrent request\n$prompt"
    }

    /** Rebuild from card status on every turn so undo, redo, rejection and expiry supersede old tool results. */
    fun outcomes(cards: List<AiMutationPlanMessage>, notices: List<AiMutationNotice>): String {
        if (cards.isEmpty()) return ""
        // Undo and redo can put an older plan back among the most recent actions.
        val lastAction = notices.filterNot { it.isError }.associate { it.planId to it.sequence }
        val recent = cards.filter { it.status != AiToolActivityStatus.AWAITING_APPROVAL }
            .sortedBy { lastAction[it.plan.id] ?: it.sequence }.takeLast(3)
        if (recent.isEmpty()) return ""
        return buildString {
            append("\nRecent local plan outcomes in this conversation, oldest first. Reinspect the current workspace before editing.")
            for ((plan, status) in recent) {
                append("\n${plan.toolName.take(64)} ${plan.id.take(64)} ${status.name}")
                plan.music?.let { music ->
                    append(" · track ${music.targetTrackId.take(5)}")
                    if (music.instrumentChanges.isNotEmpty()) append(" · slots ${music.instrumentChanges.take(42).joinToString { it.index.toString() }}")
                    if (music.operation == "edit") {
                        append(" · planned +${music.addedNotes}, ${music.updatedNotes} updated, ${music.deletedNotes} deleted, ${music.totalNotesAfter} total")
                        for (change in music.voiceChanges.take(8)) append("\n${change.take(150)}")
                    }
                }
            }
        }
    }
}
