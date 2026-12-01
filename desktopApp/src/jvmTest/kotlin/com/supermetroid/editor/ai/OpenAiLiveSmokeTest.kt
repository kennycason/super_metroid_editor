package com.supermetroid.editor.ai

import com.supermetroid.editor.api.SmeditToolDefinition
import com.supermetroid.editor.api.SmeditToolEffect
import com.supermetroid.editor.api.SmeditToolResult
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assumptions.assumeTrue

/**
 * Opt-in provider release smoke. Ordinary test runs never use the network or incur API cost.
 * Run with: SMEDIT_REAL_OPENAI_SMOKE=1 OPENAI_API_KEY=... ./gradlew
 * :desktopApp:jvmTest --tests '*OpenAiLiveSmokeTest'
 */
class OpenAiLiveSmokeTest {
    @Test
    fun `real OpenAI response executes a SMEDIT tool round`() = runBlocking {
        assumeTrue(System.getenv("SMEDIT_REAL_OPENAI_SMOKE") == "1")
        val apiKey = System.getenv("OPENAI_API_KEY").orEmpty()
        assumeTrue(apiKey.isNotBlank())

        val provider = OpenAiProvider()
        val models = provider.listModels(apiKey)
        assertTrue(models.isNotEmpty(), "The account returned no SMEDIT-compatible OpenAI models")
        val requested = System.getenv("SMEDIT_OPENAI_SMOKE_MODEL")?.trim()?.takeIf(String::isNotEmpty)
        val model = requested?.let { id -> models.singleOrNull { it.id == id } }
            ?: models.firstOrNull { it.id.contains("mini", ignoreCase = true) }
            ?: models.single { it.id == recommendedOpenAiModelId(models) }
        val toolCalls = AtomicInteger()
        val workspaceSummary = SmeditToolDefinition(
            name = "get_workspace_summary",
            description = "Return a harmless synthetic SMEDIT workspace summary for a provider smoke test.",
            inputSchema = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {})
                put("additionalProperties", false)
            },
            effect = SmeditToolEffect.READ_ONLY,
        )

        val reply = provider.createResponse(
            apiKey = apiKey,
            modelId = model.id,
            prompt = "For the release smoke test, call get_workspace_summary. After its result, reply exactly SMEDIT_AI_SMOKE_OK.",
            toolDefinitions = listOf(workspaceSummary),
            executeTool = { call ->
                assertEquals("get_workspace_summary", call.name)
                toolCalls.incrementAndGet()
                SmeditToolResult(
                    buildJsonObject {
                        put("ok", true)
                        put("project_loaded", true)
                        put("room_count", 2)
                    },
                    isError = false,
                )
            },
        )

        assertEquals(1, toolCalls.get())
        assertTrue(reply.text.contains("SMEDIT_AI_SMOKE_OK"), reply.text)
    }
}
