package com.supermetroid.editor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield

/**
 * Run synchronous build work on a worker thread while delivering ordered
 * progress messages on the caller's coroutine context. Compose Desktop uses
 * its own AWT dispatcher and does not necessarily install Dispatchers.Main.
 */
internal suspend fun <T> runBackgroundBuildWithProgress(
    onProgress: (String) -> Unit,
    work: ((String) -> Unit) -> T,
): T = coroutineScope {
    val updates = Channel<String>(Channel.UNLIMITED)
    val reporter = launch {
        for (message in updates) onProgress(message)
    }
    try {
        val result = withContext(Dispatchers.Default) {
            work { message -> updates.trySend(message).getOrThrow() }
        }
        updates.close()
        reporter.join()
        result
    } finally {
        updates.close()
    }
}

/** Owns write ordering for one editor, including project switches during suspension. */
internal class ProjectSaveCoordinator(private val editor: EditorState) {
    private val project get() = editor.project
    private val projectFilePath get() = editor.projectFilePath
    private val asmSourceWorkspace get() = editor.sourceWorkspace
    private fun postStatus(message: String) = editor.postStatus(message)
    private val projectSaveMutex = Mutex()

    var lastBuild by mutableStateOf<RoomBuildEvidence?>(null)
        private set
    private var buildSerial = 0L
    private var buildRevision by mutableStateOf(0L)
    val buildStamp get() = BuildStamp(buildRevision, asmSourceWorkspace?.sourceBufferRevision, project.asmWorkspace.buildMode)

    @Synchronized fun resetBuildHistory() {
        buildSerial++
        lastBuild = null
        romBuildStatus = ""
    }

    var revisionNumber by mutableStateOf(0L)
        private set
    var dirty by mutableStateOf(false)
        private set
    var projectSaveInProgress by mutableStateOf(false)
        private set
    var romBuildInProgress by mutableStateOf(false)
        private set
    var romBuildStatus by mutableStateOf("")
        private set

    fun recordDirty(value: Boolean, affectsBuild: Boolean = true) {
        if (value) revisionNumber++
        if (value && affectsBuild) buildRevision++
        dirty = value
        if (affectsBuild) asmSourceWorkspace?.observeProjectRevision(revisionNumber)
    }

    /** Synchronous callers cannot wait on the UI coroutine that owns an in-flight save.
     * UI actions use saveProjectAsync to queue behind it. */
    fun saveProject(romParser: RomParser? = null): Boolean {
        if (!projectSaveMutex.tryLock()) {
            postStatus("Save in progress. Retry when it completes.")
            return false
        }
        return try {
            saveProjectNow(romParser)
        } finally {
            projectSaveMutex.unlock()
        }
    }

    private fun saveProjectNow(romParser: RomParser?): Boolean {
        // Saving must capture the same deterministic patch catalog hydration
        // that a following Build/preview/export will use. Otherwise Save can
        // clear dirty state and the next build can immediately mutate the live
        // project back to Save*.
        editor.seedDefaultPatches(forceRefreshBundled = true)
        val saved = ProjectFileService.saveProject(
            project = project,
            projectFilePath = projectFilePath,
            romParser = romParser,
            savePatternLibrary = !editor.testMode,
            onLog = editor.logHistory::log,
        )
        if (saved) {
            recordDirty(false)
            postStatus("Project saved: $projectFilePath")
        } else {
            postStatus("Save failed")
        }
        return saved
    }

    /** Save a detached project snapshot without blocking the editor. Source auto-save skips optional
     * PNG/pattern exports; explicit Project Save supplies those options to preserve its workflow. */
    internal suspend fun saveProjectAsync(
        romParser: RomParser? = null,
        savePatternLibrary: Boolean = false,
        persist: (suspend (String, String) -> Boolean)? = null,
    ): Boolean {
        val owner = project
        val path = projectFilePath
        if (path.isBlank()) return false
        return projectSaveMutex.withLock {
            if (project !== owner || projectFilePath != path) return@withLock false
            projectSaveInProgress = true
            try {
                // Project load already hydrates the catalog. An ASM text save does not require a
                // forced ZIP reload/hash comparison of every bundled patch.
                editor.seedDefaultPatches(forceRefreshBundled = savePatternLibrary)
                val revision = revisionNumber
                val text = ProjectFileService.serializeProject(owner)
                val history = editor.logHistory
                val saved = if (persist != null) persist(text, path) else withContext(Dispatchers.IO) {
                    ProjectFileService.saveSerializedProject(text, path, history::log, romParser, savePatternLibrary && !editor.testMode)
                }
                if (project === owner && projectFilePath == path) {
                    val current = revisionNumber == revision
                    if (saved && current) recordDirty(false)
                    postStatus(when {
                        !saved -> "Save failed"
                        !current -> "Snapshot saved. Newer edits are still unsaved."
                        else -> "Project saved: $path"
                    })
                }
                saved && project === owner && projectFilePath == path
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (problem: Exception) {
                if (project === owner && projectFilePath == path) postStatus("Save failed: ${problem.message}")
                false
            } finally {
                projectSaveInProgress = false
            }
        }
    }

    // ─── Export: patch ROM ──────────────────────────────────────

    private fun sourcesReadyToExport(): Boolean {
        if (asmSourceWorkspace?.unsavedSourceFileIds.isNullOrEmpty()) return true
        postStatus("Save pending ASM source changes before building.")
        return false
    }

    /** Non-ASM previews do not force a project save. */
    internal suspend fun saveForExecution(): Boolean =
        if (project.asmWorkspace.enabled) saveProjectWithSources() else sourcesReadyToExport()

    /** Explicit Save and Export include project sidecars. Build and Run use
     * the same source and revision checks without exporting sidecars. */
    internal suspend fun saveProjectWithSources(romParser: RomParser? = null): Boolean {
        val owner = project
        val path = projectFilePath
        val workspace = asmSourceWorkspace
        val useAsm = owner.asmWorkspace.enabled
        fun current() = project === owner && projectFilePath == path && asmSourceWorkspace === workspace &&
            owner.asmWorkspace.enabled == useAsm && (!useAsm || workspace == null || workspace.isBoundToProject(path))

        if (useAsm && workspace != null) {
            if (!current()) {
                postStatus("Wait for ASM sources to load for this project before saving.")
                return false
            }
            if (workspace.unsavedSourceFileIds.isNotEmpty()) editor.setProjectRomBuildMode(ProjectRomBuildMode.ASM_SOURCE)
            val saved = workspace.saveAllSources()
            if (project !== owner || projectFilePath != path) return false
            if (!saved || !current()) {
                val detail = workspace.error?.takeIf { !saved && current() }?.let { " $it" }.orEmpty()
                postStatus("Could not save the current ASM sources.$detail")
                return false
            }
        }
        if (!sourcesReadyToExport()) return false
        val sourceRevision = workspace?.sourceBufferRevision
        if (!saveProjectAsync(romParser, savePatternLibrary = romParser != null)) return false
        if (!current() || dirty || workspace?.sourceBufferRevision != sourceRevision || !sourcesReadyToExport()) {
            postStatus("Project changed during save. Retry to include the latest edits.")
            return false
        }
        return true
    }

    private data class BuildRequest(
        val serial: Long,
        val stamp: BuildStamp,
        val owner: SmEditProject,
        val path: String,
        val snapshot: SmEditProject,
        val parser: RomParser,
        val history: EditorLogHistory,
    )

    @Synchronized
    private fun prepareBuild(parser: RomParser): BuildRequest {
        val owner = project
        val path = projectFilePath
        return BuildRequest(++buildSerial, buildStamp, owner, path,
            ProjectFileService.snapshotProject(owner), editor.buildSourceParser(parser), editor.logHistory)
    }

    private fun finishBuild(request: BuildRequest, result: RomBuildResult?, message: String) {
        val evidence = RoomBuildEvidence.capture(request.stamp, request.snapshot, result, message)
        synchronized(this) {
            if (buildSerial == request.serial && project === request.owner && projectFilePath == request.path) {
                lastBuild = evidence
            }
        }
    }

    fun exportProject(romParser: RomParser, ips: Boolean): String? {
        if (romBuildInProgress || project.romPath.isEmpty() || !sourcesReadyToExport() || !saveProject(romParser)) return null
        return export(prepareBuild(romParser), ips, ::postStatus)
    }

    suspend fun exportProjectAsync(romParser: RomParser, ips: Boolean, onProgress: (String) -> Unit = {}): String? {
        if (romBuildInProgress || project.romPath.isEmpty()) return null
        val owner = project
        val path = projectFilePath
        fun report(message: String) {
            if (project !== owner || projectFilePath != path) return
            romBuildStatus = message
            postStatus(message)
            onProgress(message)
        }
        romBuildInProgress = true
        return try {
            report("Preparing ${if (ips) "IPS" else "ROM"} build…")
            yield()
            if (project !== owner || projectFilePath != path || !saveProjectWithSources(romParser)) return null
            val request = prepareBuild(romParser)
            runBackgroundBuildWithProgress(::report) { progress -> export(request, ips, progress) }
        } finally {
            romBuildInProgress = false
        }
    }

    private fun export(request: BuildRequest, ips: Boolean, report: (String) -> Unit): String? {
        var latest = ""
        var result: RomBuildResult? = null
        val path = ProjectFileService.export(
            request.snapshot, request.parser, request.history::log,
            { latest = it; report(it) }, request.path, ips,
        ) { result = it }
        finishBuild(request, result, latest)
        return path
    }

    internal fun buildRomPreview(
        romParser: RomParser,
        onBuildOutput: (String) -> Unit = {},
    ): com.supermetroid.editor.asm.AsmRomPreviewBuild {
        editor.seedDefaultPatches(forceRefreshBundled = true)
        if (project.romPath.isEmpty()) return com.supermetroid.editor.asm.AsmRomPreviewBuild(
            preview = null,
            spacePlan = null,
            error = "Open a ROM before building the space plan.",
        )
        val request = prepareBuild(romParser)
        val projectSnapshot = request.snapshot
        var latestStatus = ""
        var latestSpace: RomSpaceBuildSnapshot? = null
        var compilerFailure: com.supermetroid.editor.rom.RomSegmentFailure? = null
        val buildOutput = mutableListOf<String>()
        fun recordBuildOutput(message: String) {
            val line = message.trimEnd()
            if (line.isBlank() || buildOutput.lastOrNull() == line) return
            buildOutput += line
            onBuildOutput(line)
        }
        val result = ProjectFileService.buildRom(
            projectSnapshot,
            request.parser,
            { message ->
                recordBuildOutput(message)
                request.history.log(message)
            },
            { message ->
                latestStatus = message
                recordBuildOutput(message)
                if (editor.logHistory === request.history) postStatus(message)
            },
            request.path,
            onCompilerAllocationFailure = { compilerFailure = it },
            onRomSpaceSnapshot = { latestSpace = it },
        )
        finishBuild(request, result, latestStatus)
        val preview = result?.let { built -> com.supermetroid.editor.asm.AsmRomPreview.create(
            loadedRom = built.loadedRom,
            baselineRom = built.baselineRom,
            resultRom = built.resultRom,
            headerSize = built.headerSize,
            writeReport = built.writeReport,
            romSpaceBefore = built.romSpaceBefore,
            romSpaceAfter = built.romSpaceAfter,
        ) }
        val failedSpacePlan = if (preview != null) null else latestSpace?.let { snapshot ->
            com.supermetroid.editor.asm.AsmRomSpacePlan.create(
                bodySize = snapshot.romBodySize,
                headerSize = snapshot.headerSize,
                report = snapshot.writeReport,
                before = snapshot.before,
                after = snapshot.current,
                allocationFailure = snapshot.allocationFailure,
            )
        }
        return com.supermetroid.editor.asm.AsmRomPreviewBuild(
            preview = preview,
            spacePlan = preview?.spacePlan ?: failedSpacePlan,
            error = if (preview == null) latestStatus.ifBlank { "SMEDIT Result could not be built. No ROM was written." } else null,
            output = buildOutput,
            allocationFailure = failedSpacePlan?.allocationFailure ?: compilerFailure,
        )
    }

}
