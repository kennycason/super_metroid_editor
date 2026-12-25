package com.supermetroid.editor.ai

import com.supermetroid.editor.api.SmeditPlacedEnemy
import com.supermetroid.editor.api.SmeditAsmModuleMutationPreview
import com.supermetroid.editor.api.SmeditRoomDoor
import com.supermetroid.editor.api.SmeditRoomObject
import com.supermetroid.editor.api.SmeditRoomRestoreMutationPlan
import com.supermetroid.editor.data.ProjectRoomStateCondition
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class StoredAiPatchValueChange(
    val key: String,
    val label: String,
    val before: Int? = null,
    val after: Int? = null,
)

@Serializable
data class StoredAiPatchMutationPlan(
    val patchId: String,
    val patchName: String,
    val configType: String? = null,
    val beforeEnabled: Boolean,
    val afterEnabled: Boolean,
    val valueChanges: List<StoredAiPatchValueChange> = emptyList(),
    val automaticallyDisabledPatches: List<String> = emptyList(),
)

@Serializable
data class StoredAiRoomFxMutationPlan(
    val requestedChanges: List<String> = emptyList(),
    val affectedStatePreview: List<String> = emptyList(),
)

@Serializable
data class StoredAiRoomStateFieldChange(
    val field: String,
    val label: String,
    val before: Int,
    val after: Int,
)

@Serializable
data class StoredAiRoomStateFieldsMutationPlan(
    val roomId: String,
    val roomName: String,
    val stateId: String,
    val stateCondition: String,
    val sourceManaged: Boolean,
    val changes: List<StoredAiRoomStateFieldChange> = emptyList(),
)

@Serializable
data class StoredAiRoomStateGraphMutationPlan(
    val operation: String,
    val roomId: String,
    val roomName: String,
    val stateId: String? = null,
    val templateStateId: String? = null,
    val sourceManaged: Boolean,
    val beforeOrder: List<String> = emptyList(),
    val afterOrder: List<String> = emptyList(),
    val beforeCondition: ProjectRoomStateCondition? = null,
    val afterCondition: ProjectRoomStateCondition? = null,
    val resourceBehavior: List<String> = emptyList(),
)

@Serializable
data class StoredAiRoomCreationMutationPlan(
    val operation: String,
    val projectRoomId: String,
    val roomName: String,
    val areaIndex: Int,
    val areaName: String,
    val mapX: Int,
    val mapY: Int,
    val widthScreens: Int,
    val heightScreens: Int,
    val tileset: Int,
    val sourceRoomId: String? = null,
    val sourceRoomName: String? = null,
    val sourceStateId: String? = null,
    val sourceStateCondition: String? = null,
    val copyDoors: Boolean = false,
    val copiedDoorCount: Int = 0,
    val resourceBehavior: List<String> = emptyList(),
)

@Serializable
data class StoredAiPaletteColorChange(
    val index: Int,
    val row: Int,
    val column: Int,
    val beforeRgb: String,
    val afterRgb: String,
)

@Serializable
data class StoredAiPaletteTargetMutationPlan(
    val paletteId: String,
    val paletteName: String,
    val paletteKind: String,
    val sourceManaged: Boolean,
    val affectedPaletteIds: List<String> = emptyList(),
    val colorChanges: List<StoredAiPaletteColorChange> = emptyList(),
)

@Serializable
data class StoredAiPaletteMutationPlan(
    val paletteId: String,
    val paletteName: String,
    val paletteKind: String,
    val sourceManaged: Boolean,
    val affectedPaletteIds: List<String> = emptyList(),
    val colorChanges: List<StoredAiPaletteColorChange> = emptyList(),
    val additionalTargets: List<StoredAiPaletteTargetMutationPlan> = emptyList(),
)

@Serializable
data class StoredAiItemMutationPlan(
    val roomId: String,
    val roomName: String,
    val itemName: String,
    val plmIdHex: String,
    val x: Int,
    val y: Int,
    val parameterHex: String,
    val stateScope: String,
    val stateIds: List<String> = emptyList(),
    val sourceManaged: Boolean,
)

@Serializable
data class StoredAiRoomObjectMutationPlan(
    val operation: String,
    val roomId: String,
    val roomName: String,
    val stateId: String,
    val stateCondition: String,
    val sourceManaged: Boolean,
    val before: SmeditRoomObject? = null,
    val after: SmeditRoomObject? = null,
)

@Serializable
data class StoredAiEnemyMutationPlan(
    val operation: String,
    val roomId: String,
    val roomName: String,
    val stateId: String,
    val stateCondition: String,
    val enemyIndex: Int,
    val before: SmeditPlacedEnemy? = null,
    val after: SmeditPlacedEnemy? = null,
    val sourceManaged: Boolean,
)

@Serializable
data class StoredAiRoomScrollChangePlan(
    val stateId: String,
    val stateCondition: String,
    val x: Int,
    val y: Int,
    val beforeValue: Int,
    val beforeName: String,
    val afterValue: Int,
    val afterName: String,
)

@Serializable
data class StoredAiRoomScrollsMutationPlan(
    val roomId: String,
    val roomName: String,
    val widthScreens: Int,
    val heightScreens: Int,
    val sourceManaged: Boolean,
    val changes: List<StoredAiRoomScrollChangePlan> = emptyList(),
)

@Serializable
data class StoredAiDoorMutationPlan(
    val roomId: String,
    val roomName: String,
    val sourceManaged: Boolean,
    val before: SmeditRoomDoor,
    val after: SmeditRoomDoor,
)

@Serializable
data class StoredAiRoomTileChangePlan(
    val stateId: String,
    val layoutResourceId: String,
    val x: Int,
    val y: Int,
    val layer: Int,
    val beforeWordHex: String,
    val afterWordHex: String,
    val beforeBtsHex: String? = null,
    val afterBtsHex: String? = null,
)

@Serializable
data class StoredAiRoomTilesMutationPlan(
    val roomId: String,
    val roomName: String,
    val stateScope: String,
    val stateIds: List<String> = emptyList(),
    val forkedStateIds: List<String> = emptyList(),
    val changes: List<StoredAiRoomTileChangePlan> = emptyList(),
)

@Serializable
data class StoredAiMusicInstrumentMutationChange(
    val index: Int,
    val beforeName: String? = null,
    val afterName: String? = null,
    val beforeDescription: String,
    val afterDescription: String,
    val changes: List<String> = emptyList(),
)

@Serializable
data class StoredAiMusicMutationPlan(
    val operation: String,
    val sourceTrackId: String? = null,
    val sourceTrackName: String? = null,
    val targetTrackId: String,
    val targetTrackName: String,
    val bankName: String,
    val beforeTempo: Int? = null,
    val afterTempo: Int,
    val addedNotes: Int = 0,
    val updatedNotes: Int = 0,
    val deletedNotes: Int = 0,
    val totalNotesAfter: Int,
    val projectTrackCreated: Boolean = false,
    val independentBankCreated: Boolean = false,
    val instrumentChanges: List<StoredAiMusicInstrumentMutationChange> = emptyList(),
    val affectedTrackNames: List<String> = emptyList(),
    val beforeMasterVolumeLevels: List<Int> = emptyList(),
    val afterMasterVolume: Int? = null,
    val voiceChanges: List<String> = emptyList(),
)

@Serializable
data class StoredAiMutationPlan(
    val id: String,
    val toolName: String,
    val title: String,
    val musicData: Int,
    val musicTrack: Int,
    val affectedRoomCount: Int,
    val affectedStateCount: Int,
    val affectedRoomPreview: List<String> = emptyList(),
    val excludedRoomIds: List<String> = emptyList(),
    val excludedAreas: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val protectedRoomIds: List<String> = emptyList(),
    val protectedRoomPreview: List<String> = emptyList(),
    val kind: String = "ROOM_MUSIC",
    val roomStateFields: StoredAiRoomStateFieldsMutationPlan? = null,
    val stateGraph: StoredAiRoomStateGraphMutationPlan? = null,
    val roomCreation: StoredAiRoomCreationMutationPlan? = null,
    val patch: StoredAiPatchMutationPlan? = null,
    val fx: StoredAiRoomFxMutationPlan? = null,
    val palette: StoredAiPaletteMutationPlan? = null,
    val item: StoredAiItemMutationPlan? = null,
    val objectMutation: StoredAiRoomObjectMutationPlan? = null,
    val enemy: StoredAiEnemyMutationPlan? = null,
    val roomScrolls: StoredAiRoomScrollsMutationPlan? = null,
    val door: StoredAiDoorMutationPlan? = null,
    val roomTiles: StoredAiRoomTilesMutationPlan? = null,
    val roomRestore: SmeditRoomRestoreMutationPlan? = null,
    val music: StoredAiMusicMutationPlan? = null,
    val asmModule: SmeditAsmModuleMutationPreview? = null,
)

@Serializable
data class StoredAiConversationItem(
    val sequence: Long,
    val kind: String,
    val role: String? = null,
    val text: String? = null,
    val title: String? = null,
    val planId: String? = null,
    val plan: StoredAiMutationPlan? = null,
    val status: String? = null,
    val isError: Boolean = false,
    val toolBudgetExhausted: Boolean = false,
)

@Serializable
data class StoredAiConversation(
    val id: String,
    val providerId: String,
    val customTitle: String? = null,
    val modelId: String? = null,
    val previousResponseId: String? = null,
    val updatedAtEpochMillis: Long,
    val nextSequence: Long,
    val items: List<StoredAiConversationItem> = emptyList(),
    val formatVersion: Int = 1,
)

@Serializable
private data class ActiveAiConversations(
    val providers: Map<String, String> = emptyMap(),
)

/** Owner-only global conversation history, deliberately separate from projects and credentials. */
class AiConversationStore(
    configDirectory: File = File(System.getProperty("user.home"), ".smedit"),
) {
    private val configDirectory = configDirectory
    private val aiDirectory = File(configDirectory, "ai")
    private val conversationsDirectory = File(aiDirectory, "conversations")
    private val activeFile = File(aiDirectory, "active.json")
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    @Synchronized
    fun loadActive(provider: AiProviderId): StoredAiConversation? {
        val id = readActive().providers[provider.configId]?.takeIf(::safeConversationId) ?: return null
        return load(provider, id)
    }

    @Synchronized
    fun load(provider: AiProviderId, id: String): StoredAiConversation? {
        if (!safeConversationId(id)) return null
        return readConversation(File(conversationsDirectory, "$id.json"))
            ?.takeIf { it.id == id && it.providerId == provider.configId }
    }

    @Synchronized
    fun conversations(provider: AiProviderId): List<StoredAiConversation> =
        conversationsDirectory.listFiles { file -> file.isFile && file.extension == "json" }
            .orEmpty()
            .mapNotNull(::readConversation)
            .filter { it.providerId == provider.configId }
            .sortedByDescending(StoredAiConversation::updatedAtEpochMillis)

    @Synchronized
    fun save(conversation: StoredAiConversation) {
        require(safeConversationId(conversation.id)) { "Invalid AI conversation id." }
        require(AiProviderId.fromConfigId(conversation.providerId) != null) { "Unknown AI provider." }
        ensureDirectories()
        writeOwnerOnly(
            File(conversationsDirectory, "${conversation.id}.json"),
            json.encodeToString(conversation),
        )
        val active = readActive().providers + (conversation.providerId to conversation.id)
        writeOwnerOnly(activeFile, json.encodeToString(ActiveAiConversations(active)))
    }

    @Synchronized
    fun setActive(provider: AiProviderId, id: String): Boolean {
        if (load(provider, id) == null) return false
        ensureDirectories()
        val active = readActive().providers + (provider.configId to id)
        writeOwnerOnly(activeFile, json.encodeToString(ActiveAiConversations(active)))
        return true
    }

    @Synchronized
    fun rename(provider: AiProviderId, id: String, customTitle: String?): Boolean {
        val conversation = load(provider, id) ?: return false
        val normalized = customTitle?.trim()?.takeIf(String::isNotEmpty)
        require(normalized == null || normalized.length <= MAX_CONVERSATION_TITLE_LENGTH) {
            "Conversation names may contain at most $MAX_CONVERSATION_TITLE_LENGTH characters."
        }
        ensureDirectories()
        writeOwnerOnly(
            File(conversationsDirectory, "$id.json"),
            json.encodeToString(
                conversation.copy(
                    customTitle = normalized,
                    updatedAtEpochMillis = System.currentTimeMillis(),
                ),
            ),
        )
        return true
    }

    private fun readConversation(file: File): StoredAiConversation? {
        if (!file.isFile) return null
        return runCatching { json.decodeFromString<StoredAiConversation>(file.readText()) }.getOrNull()
            ?.takeIf { it.formatVersion == 1 && safeConversationId(it.id) }
    }

    private fun readActive(): ActiveAiConversations {
        if (!activeFile.isFile) return ActiveAiConversations()
        return runCatching { json.decodeFromString<ActiveAiConversations>(activeFile.readText()) }
            .getOrDefault(ActiveAiConversations())
    }

    private fun ensureDirectories() {
        conversationsDirectory.mkdirs()
        restrictToOwner(configDirectory, directory = true)
        restrictToOwner(aiDirectory, directory = true)
        restrictToOwner(conversationsDirectory, directory = true)
    }

    private fun writeOwnerOnly(file: File, text: String) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.tmp")
        try {
            temporary.writeText(text)
            restrictToOwner(temporary, directory = false)
            runCatching {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }.getOrElse {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            restrictToOwner(file, directory = false)
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun restrictToOwner(file: File, directory: Boolean) {
        runCatching {
            val permissions = if (directory) {
                setOf(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE,
                )
            } else {
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
            }
            Files.setPosixFilePermissions(file.toPath(), permissions)
        }
    }

    private fun safeConversationId(value: String): Boolean =
        value.length in 1..100 && value.all { it.isLetterOrDigit() || it == '-' || it == '_' }

    companion object {
        const val MAX_CONVERSATION_TITLE_LENGTH = 80
    }
}
