package com.supermetroid.editor.ai

import com.supermetroid.editor.api.SmeditToolDefinition
import com.supermetroid.editor.api.SmeditToolResult
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.CompletionException
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

internal data class AiHttpResponse(val statusCode: Int, val body: String)

private val SMEDIT_OPENAI_EXCLUDED_MODEL_MARKERS = listOf(
    "audio", "realtime", "transcribe", "tts", "whisper", "image", "dall-e",
    "embedding", "moderation", "search-preview", "deep-research", "sora",
)

/** Models known to support the Responses API text/function-tool contract used by SMEDIT. */
internal fun isSmeditOpenAiModelId(modelId: String): Boolean {
    val normalized = modelId.trim().lowercase()
    if (SMEDIT_OPENAI_EXCLUDED_MODEL_MARKERS.any(normalized::contains)) return false
    val gptMajor = Regex("^gpt-(\\d+)").find(normalized)?.groupValues?.get(1)?.toIntOrNull()
    return normalized.startsWith("gpt-4.1") ||
        normalized.startsWith("gpt-4o") ||
        (gptMajor != null && gptMajor >= 5) ||
        Regex("^o[1-9](?:-|$)").containsMatchIn(normalized)
}

/** Prefer the newest full-size general GPT alias; retain a compatible fallback for limited accounts. */
internal fun recommendedOpenAiModelId(models: List<AiModel>): String? {
    val compatible = models.filter { isSmeditOpenAiModelId(it.id) }
    val general = compatible.filter { model ->
        val id = model.id.lowercase()
        id.startsWith("gpt-") && listOf("mini", "nano", "pro", "codex", "chat", "preview")
            .none(id::contains) && !Regex("-\\d{4}-\\d{2}-\\d{2}$").containsMatchIn(id)
    }
    return (general.ifEmpty { compatible }).maxWithOrNull(
        compareBy<AiModel> { it.createdAtEpochSeconds ?: Long.MIN_VALUE }.thenBy(AiModel::id),
    )?.id
}

internal fun interface AiHttpTransport {
    suspend fun send(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): AiHttpResponse
}

internal class JdkAiHttpTransport(
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build(),
) : AiHttpTransport {
    override suspend fun send(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): AiHttpResponse {
        val builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(90))
        headers.forEach(builder::header)
        if (body == null) builder.method(method, HttpRequest.BodyPublishers.noBody())
        else builder.method(method, HttpRequest.BodyPublishers.ofString(body))
        return suspendCancellableCoroutine { continuation ->
            val request = client.sendAsync(builder.build(), HttpResponse.BodyHandlers.ofString())
            continuation.invokeOnCancellation { request.cancel(true) }
            request.whenComplete { response, failure ->
                if (failure == null) {
                    continuation.resume(AiHttpResponse(response.statusCode(), response.body()))
                } else {
                    continuation.resumeWithException(failure.unwrapCompletionFailure())
                }
            }
        }
    }
}

private fun Throwable.unwrapCompletionFailure(): Throwable = when (this) {
    is CompletionException, is ExecutionException -> cause ?: this
    else -> this
}

class OpenAiProvider internal constructor(
    private val transport: AiHttpTransport,
    private val baseUrl: String,
) : AiProvider {
    constructor() : this(JdkAiHttpTransport(), "https://api.openai.com/v1")

    override val id: AiProviderId = AiProviderId.OPENAI
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun listModels(apiKey: String): List<AiModel> {
        val response = transport.send("GET", "$baseUrl/models", headers(apiKey), null)
        val root = parseSuccessful(response, apiKey)
        return (root["data"] as? JsonArray).orEmpty()
            .mapNotNull { element ->
                val model = element as? JsonObject ?: return@mapNotNull null
                val modelId = model["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (modelId.isEmpty()) return@mapNotNull null
                AiModel(
                    id = modelId,
                    createdAtEpochSeconds = model["created"]?.jsonPrimitive?.longOrNull,
                    ownedBy = model["owned_by"]?.jsonPrimitive?.contentOrNull,
                )
            }
            .distinctBy(AiModel::id)
            .filter { isSmeditOpenAiModelId(it.id) }
            .sortedBy(AiModel::id)
    }

    override suspend fun createResponse(
        apiKey: String,
        modelId: String,
        prompt: String,
        previousResponseId: String?,
        runtimeContext: String?,
        toolDefinitions: List<SmeditToolDefinition>,
        executeTool: (suspend (AiToolCall) -> SmeditToolResult)?,
    ): AiChatReply {
        require(modelId.isNotBlank()) { "Select a model returned by OpenAI." }
        require(prompt.isNotBlank()) { "Message cannot be blank." }
        var payload = responsePayload(
            modelId = modelId,
            input = JsonPrimitive(prompt),
            previousResponseId = previousResponseId,
            runtimeContext = runtimeContext,
            toolDefinitions = toolDefinitions,
        )
        val collectedText = mutableListOf<String>()
        var toolRound = 0
        while (true) {
            val response = transport.send(
                "POST",
                "$baseUrl/responses",
                headers(apiKey) + ("Content-Type" to "application/json"),
                payload.toString(),
            )
            val root = parseSuccessful(response, apiKey)
            val responseId = root["id"]?.jsonPrimitive?.contentOrNull
                ?: throw AiProviderException(response.statusCode, "OpenAI returned a response without an id.")
            (root["output_text"]?.jsonPrimitive?.contentOrNull
                ?: root["output"]?.let(::extractOutputText))
                ?.takeIf(String::isNotBlank)
                ?.let(collectedText::add)

            val calls = parseToolCalls(root)
            if (calls.isEmpty()) {
                val text = collectedText.joinToString("\n").takeIf(String::isNotBlank)
                    ?: throw AiProviderException(response.statusCode, "OpenAI returned no text output.")
                return AiChatReply(responseId, text)
            }
            if (toolRound >= MAX_TOOL_ROUNDS) {
                return finishAfterToolBudget(
                    apiKey = apiKey,
                    modelId = modelId,
                    responseId = responseId,
                    calls = calls,
                    runtimeContext = runtimeContext,
                    collectedText = collectedText,
                )
            }
            toolRound++
            val outputs = calls.map { call ->
                val result = if (executeTool == null) {
                    toolFailure("tools_unavailable", "SMEDIT tools are not available in this context.")
                } else executeTool(call)
                buildJsonObject {
                    put("type", "function_call_output")
                    put("call_id", call.callId)
                    put("output", result.outputJson())
                }
            }
            payload = responsePayload(
                modelId = modelId,
                input = JsonArray(outputs),
                previousResponseId = responseId,
                runtimeContext = runtimeContext,
                toolDefinitions = toolDefinitions,
            )
        }
    }

    private suspend fun finishAfterToolBudget(
        apiKey: String,
        modelId: String,
        responseId: String,
        calls: List<AiToolCall>,
        runtimeContext: String?,
        collectedText: List<String>,
    ): AiChatReply {
        val outputs = calls.map { call ->
            buildJsonObject {
                put("type", "function_call_output")
                put("call_id", call.callId)
                put(
                    "output",
                    toolFailure(
                        "tool_budget_exhausted",
                        "This SMEDIT turn reached its tool budget. Do not call another tool. Summarize completed work, " +
                            "state that no requested mutation was staged unless one already awaits approval, and " +
                            "recommend the smallest useful next request.",
                    ).outputJson(),
                )
            }
        }
        val finalResponse = transport.send(
            "POST",
            "$baseUrl/responses",
            headers(apiKey) + ("Content-Type" to "application/json"),
            responsePayload(
                modelId = modelId,
                input = JsonArray(outputs),
                previousResponseId = responseId,
                runtimeContext = runtimeContext,
                toolDefinitions = emptyList(),
                toolBudgetExhausted = true,
            ).toString(),
        )
        val root = parseSuccessful(finalResponse, apiKey)
        val finalResponseId = root["id"]?.jsonPrimitive?.contentOrNull
            ?: throw AiProviderException(finalResponse.statusCode, "OpenAI returned a response without an id.")
        val finalText = (root["output_text"]?.jsonPrimitive?.contentOrNull
            ?: root["output"]?.let(::extractOutputText))
            ?.takeIf(String::isNotBlank)
        val text = (collectedText + listOfNotNull(finalText)).joinToString("\n").takeIf(String::isNotBlank)
            ?: "SMEDIT reached its tool budget before it could finish. No additional tool action was run; " +
                "please continue with one smaller bounded step."
        return AiChatReply(finalResponseId, text, toolBudgetExhausted = true)
    }

    private fun responsePayload(
        modelId: String,
        input: kotlinx.serialization.json.JsonElement,
        previousResponseId: String?,
        runtimeContext: String?,
        toolDefinitions: List<SmeditToolDefinition>,
        toolBudgetExhausted: Boolean = false,
    ): JsonObject = buildJsonObject {
        put("model", modelId)
        put("input", input)
        put(
            "instructions",
            buildString {
                append("You are the SMEDIT assistant. Be precise, evidence-driven, and transparent. Use the provided SMEDIT tools for the current workspace. Read project-specific intent with list_project_files/search_project_files/read_project_file, especially README.md. Use search_docs/read_doc for general ROM and editor constraints. Use list_asm_files/read_asm_file/search_asm for live ASM source, including unsaved buffers; do not guess when those tools can answer. Use list_asm_modules/read_asm_module for reusable modules, copy_asm_module to install or save a copy, and write_asm_module to create or edit. Pass the exact revision from the latest read when copying or editing. Project copies start disabled and source edits appear in the ASM draft. Before broad or shared edits, inspect get_project_changes, validate_project, and find_resource_usages when relevant. Use inspect_room_runtime as the preferred first read for a room-wide request or diagnosis; follow with the targeted inspection tool required by any index-based mutation. Use explain_tile_build for layout edits and explain_room_build for doors, PLMs, enemies or FX. Compare row order when records move. Distinguish working and saved values from older or absent build evidence. For clone_room, first call get_room_state_graph and send the complete current ordered state-id list and exact typed source condition; explain that only one effective state is cloned, save stations/incoming doors are excluded, and copy_doors creates independent outgoing DoorDefs without reciprocal links. Use get_room before state-specific edits, and use set_room_state_fields instead of bulk set_room_music when the user names one exact state. Before set_room_state_condition, add_room_state, duplicate_room_state, delete_room_state, or reorder_room_states, call get_room_state_graph and copy every requested complete current condition tree and the complete ordered state-id list. New/duplicated states clone the template's effective content and retain its resource-sharing topology; deletion preserves resources still used by surviving states. Selector order is priority order, the mandatory default must stay last, and executable ASM predicates must remain ASM-authored. Use list_music_tracks and get_music_track before cloning, renaming, replacing, or editing an arrangement. For note update/delete operations, copy the exact channel-local note_index, expected_tick, and expected_note_value from the latest get_music_track result; after any music mutation, inspect again before another index-based edit. Before editing a sound's sample/noise source, ADSR/Gain envelope, tuning, or display name, call get_music_instruments and copy every exact expected_* value and expected_name into edit_music_instruments. Treat its description as derived read-only context. For envelope- or name-only changes, omit all source and tuning mutation fields. When changing a source, send source_type plus only its matching sample_source or noise_rate. For source-relative tuning, send tuning_mode=source_relative with transpose_semitones and/or fine_tune_cents, and omit native_pitch. For exact native tuning, send tuning_mode=native with native_pitch and omit source-relative fields. Instrument edits apply to the whole bank, not one note: report every affected track, require acknowledge_shared_bank when requested, and never claim a shared bank was isolated unless a separate independent-bank track was explicitly created. Cross-bank arrangement replacement is unsafe because instrument/sample numbers have bank-local meanings, so clone into an independent bank when the user needs an isolated palette. Inspect palettes and room items before proposing exact color or placement changes. Before generic PLM/object work, call list_room_objects and treat every object_index as state-local and ephemeral: copy all four expected fields and inspect again after every mutation. Never route item PLMs, save stations, or B703 scroll triggers through generic object mutation. For set_room_scroll_trigger_commands, copy the complete expected_commands list and replace the complete stream; this never changes the initial room-entry scroll grid. Before add_room_enemy or edit_room_enemy, call list_room_enemies for the target room and use its exact state id. For every enemy update or removal, copy enemy_index and all eight expected words from that latest result; the index is state-local and must be reinspected after every enemy mutation. Enemy species is immutable during edit_room_enemy, so replace a species with remove then add in separate inspected steps. Before set_room_scrolls, call list_room_scrolls and copy each exact state_id, coordinate, and expected_value. These tools edit initial room-entry Red/Blue/Green grids, not scroll-trigger PLM command streams. Before edit_room_door, call list_room_doors and copy the exact index, identity, DoorDef pointer, and every expected native field. Door field edits do not create reciprocal connections, change doorway BTS tiles, or rewrite arrival ASM bodies. Native shared DoorDefs must first be made independent in the door editor, and native elevator-routing placeholders are read-only. For rectangles use regions on set_room_tiles or create_room. Fetch donor state IDs and dimensions first. Use op copy for a rectangle, tile for repetitions, fill for solids. Give destination x,y,width,height in 16x16 blocks, layers l1/l2/both and for copy/tile source_room_id, source_state_id, source_x, source_y. Tile also takes source_width and source_height. A 5x5 screen room spans 80x80 blocks. Match the donor tileset. Use inspect_room_tiles to check hasLayer2 and reusableLibraryBackground. Only embedded L2 can be copied or tiled as blocks. For reusable library backgrounds send library_background with room_id and state_id to create_room or separately to set_room_tiles. Use graphics_only for decorative L1 copies and when copying across doorway triggers without connections. Never invent coordinates or silently clip. For lossless set_room_tiles donor copies, send only x, y, layer, block_word, and optional bts from the inspected tile; do not echo metatile_id, block_type, h_flip, or v_flip alongside block_word. For component-only tile changes, omit block_word. For every set_palette_colors call, always use palette_edits, even for one palette. Include exactly one entry per unique palette id and combine changes from every row of that palette into its one changes array; never split rows into repeated palette entries. Bosses may have related base and runtime palette tables: inspect related_palette_ids and usage from get_palette before staging a visible whole-boss recolor. For Kraid, the default assembled preview uses full-health row 8 of the health-stage BG and OAM tables. For Phantoon, it uses row 7 (indices 112–127) of sprite:boss_phantoon_health; changing only sprite:boss_phantoon is insufficient. Stage all requested related tables in one atomic approval. Omit related palettes that already have the desired colors unless you need to preserve a Ridley fade color while changing the header palette it follows. Preserve state-specific boss, event, and escape behavior unless the user explicitly asks to replace it. Read tools may inspect data. Mutation tools only stage an exact plan. Never claim a staged plan was applied. Ask for user approval unless the live SMEDIT state says Auto is enabled. Complete work within $MAX_TOOL_ROUNDS tool rounds: batch independent reads in one response, avoid rereading unchanged data, and for genuinely larger work stage one safe bounded chunk and explain the next chunk.")
                append(" For room-wide requests to revert layouts or pickups to the original, use restore_room_defaults. " +
                    "Select tiles_and_items for a room-wide reset that includes both layout and pickups. " +
                    "This computes the source-ROM diff. Identify the room, then stage the reset in one call. " +
                    "For edit_room_item remove, send only room_id, operation, state_scope, state_id for single_state, and the expected_* identity fields.")
                append(" For entire music voices, call get_music_track with note_limit=0 and command_limit=0. " +
                    "Use edit_music_track with expected_track_revision from revision and one voice_edits entry per requested voice in ONE plan, even for thousands of notes. " +
                    "Use the UI voice field (1–8), never the zero-based channel number here. " +
                    "Prefer mute for silence, adjust_volume with signed delta for balance, transpose with semitones for pitch, replace_instrument for reassignment within a bank. " +
                    "Only clear_notes when explicitly asked to delete notes. Never split these jobs into indexed note_operations. " +
                    "Report per-voice results and remaining work. For multi-step tasks maintain the user's goal, state the next concrete step after approval, and stop when complete. " +
                    "On Continue, check local approval outcomes and inspect live state before proposing only unfinished work. Never repeat rejected or undone work unless asked. " +
                    "For sound design use inspect_music_bank and get_music_instruments first. " +
                    "For a remix, prefer editing the requested track in place after checking affected rooms and bank sharing. " +
                    "Only clone when the user wants a separate version or to preserve the original. Prefer same_bank for arrangement-only copies. " +
                    "Use independent_bank only for isolation. Inspect the source bank first and explain the ROM cost of copying it. " +
                    "Report the ROM reservation change and any full bank upload. Distinguish ROM allocation failures from SPC RAM limits. " +
                    "Never shorten audio, remove tracks or expand the ROM to solve a space conflict without permission. " +
                    "Call list_sound_presets with the target track to check exact reuse, fit and compact options. " +
                    "Use apply_sound_preset with the exact preset id and revision. Only request compact=true for a lossy copy when allowed. " +
                    "Preserve project recordings by default. If the user wants to replace an exclusive project sample, check list_sound_presets with replace_sample first and use the same source number when staging. " +
                    "Use create_music_sample for original waveforms. Copy expected_bank_revision from the latest bank inspection for either tool. " +
                    "Prefer verified emptyInstruments for new voices. New sounds need note assignments in a later plan. " +
                    "Use the named existing slot for a requested replacement and report all affected tracks and notes. " +
                    "A larger ROM or independent clone cannot increase 64 KiB SPC RAM. Reuse recordings, try shorter samples, or suggest a compact copy if available. " +
                    "After staging audio, preview_music_change reports local signal checks. Never claim to hear it. " +
                    "In manual mode offer the Before and After comparison on the approval card. The track preview covers the first 15 seconds.")
                append(" For boss palettes, see the Boss palette handoffs section in graphics/sprites.md via search_docs and read_doc. Use the returned colors_per_row for flat indices. " +
                    "For Spore Spawn inspect the projectile, body/stalk health, and body death rows. " +
                    "For Draygon align tileset 28 row 5 with sprite:boss_draygon row 4 and inspect its four-color health rows. " +
                    "For Kraid include tileset 26 row 7 for the spawn BG2 body. " +
                    "For Phantoon a visible whole-fight recolor must cover the eight health rows. The second header row is unused. " +
                    "For Ridley inspect sprite:boss_ridley, sprite:boss_ridley_health, and the linked entrance fades. " +
                    "Base edits generate entrance fades unless explicit fade overrides exist. Damage rows need separate edits. " +
                    "For boss palette verification, distinguish the current project and preview from any verification of the built ROM or gameplay.")
                if (toolBudgetExhausted) {
                    append("\n\nThe tool budget for this turn is exhausted. No tools are available now. " +
                        "Summarize what completed, distinguish inspection from staged or applied changes, and suggest " +
                        "one small continuation request. Do not claim you performed the pending function calls.")
                }
                runtimeContext?.trim()?.takeIf(String::isNotEmpty)?.let { context ->
                    append("\n\nAuthoritative live SMEDIT state:\n")
                    append(context)
                }
            },
        )
        previousResponseId?.takeIf(String::isNotBlank)?.let { put("previous_response_id", it) }
        if (toolDefinitions.isNotEmpty()) {
            put("tools", JsonArray(toolDefinitions.map { definition ->
                buildJsonObject {
                    put("type", "function")
                    put("name", definition.name)
                    put("description", definition.description)
                    put("strict", false) // Preserve optional and operation-specific arguments in the tool schema.
                    put("parameters", definition.inputSchema)
                }
            }))
        }
    }

    private fun headers(apiKey: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer ${apiKey.trim()}",
        "Accept" to "application/json",
    )

    private fun parseSuccessful(response: AiHttpResponse, apiKey: String): JsonObject {
        val parsed = runCatching { json.parseToJsonElement(response.body).jsonObject }.getOrNull()
        if (response.statusCode !in 200..299) {
            val error = parsed?.get("error") as? JsonObject
            val providerMessage = error?.get("message")?.jsonPrimitive?.contentOrNull
            val message = providerMessage?.takeIf(String::isNotBlank)?.replace(apiKey, "[REDACTED]")
                ?: "OpenAI request failed with HTTP ${response.statusCode}."
            throw AiProviderException(response.statusCode, message, error?.get("code")?.jsonPrimitive?.contentOrNull)
        }
        return parsed ?: throw AiProviderException(
            response.statusCode,
            "OpenAI returned an invalid JSON response.",
        )
    }

    private fun extractOutputText(output: kotlinx.serialization.json.JsonElement): String? {
        val chunks = (output as? JsonArray).orEmpty().flatMap { item ->
            val content = (item as? JsonObject)?.get("content") as? JsonArray ?: return@flatMap emptyList()
            content.mapNotNull { part ->
                val value = part as? JsonObject ?: return@mapNotNull null
                when (value["type"]?.jsonPrimitive?.contentOrNull) {
                    "output_text" -> value["text"]?.jsonPrimitive?.contentOrNull
                    "refusal" -> value["refusal"]?.jsonPrimitive?.contentOrNull
                    else -> null
                }
            }
        }
        return chunks.takeIf(List<String>::isNotEmpty)?.joinToString("\n")
    }

    private fun parseToolCalls(root: JsonObject): List<AiToolCall> =
        (root["output"] as? JsonArray).orEmpty().mapNotNull { item ->
            val value = item as? JsonObject ?: return@mapNotNull null
            if (value["type"]?.jsonPrimitive?.contentOrNull != "function_call") return@mapNotNull null
            val callId = value["call_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = value["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val rawArguments = value["arguments"]?.jsonPrimitive?.contentOrNull ?: "{}"
            val parsed = runCatching { json.parseToJsonElement(rawArguments).jsonObject }
            AiToolCall(
                callId = callId,
                name = name,
                arguments = parsed.getOrDefault(JsonObject(emptyMap())),
                rawArguments = rawArguments,
                argumentError = parsed.exceptionOrNull()?.let { "Tool arguments were not a JSON object." },
            )
        }

    private fun toolFailure(code: String, message: String) = SmeditToolResult(
        output = buildJsonObject {
            put("ok", false)
            put("error", buildJsonObject {
                put("code", code)
                put("message", message)
            })
        },
        isError = true,
    )

    private companion object {
        const val MAX_TOOL_ROUNDS = 8
    }
}
