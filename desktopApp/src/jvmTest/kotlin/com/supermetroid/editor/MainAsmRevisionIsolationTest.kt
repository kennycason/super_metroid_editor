package com.supermetroid.editor

import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.asm.AsmProjectWorkspaceRepository
import com.supermetroid.editor.asm.AsmReferenceContract
import com.supermetroid.editor.asm.AsmReferenceMetadata
import com.supermetroid.editor.asm.AsmReferenceWorkspace
import com.supermetroid.editor.asm.AsmSourceParser
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.ui.EditorState
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Surface
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class MainAsmRevisionIsolationTest {
    @TempDir
    lateinit var directory: File

    @Test
    fun `source revisions restart visual effects without recomposing the application parent`() = runBlocking {
        val workspace = workspace()
        val editor = EditorState().apply { attachAsmWorkspaceState(workspace) }
        val scene = ComposeScene()
        val surface = Surface.makeRasterN32Premul(320, 240)
        var parentCompositions = 0
        try {
            scene.constraints = Constraints.fixed(320, 240)
            scene.setContent {
                parentCompositions++
                AsmNativeSpritePreviewEffect(editor, null)
                AsmTilesetVisualRefreshEffect(editor, workspace, null) {}
            }
            var frameTime = System.nanoTime()
            fun render() {
                repeat(4) {
                    frameTime += 16_666_667
                    scene.render(surface.canvas, frameTime)
                }
            }
            render()
            val before = parentCompositions
            val revision = workspace.sourceBufferRevision

            assertTrue(workspace.updateSourceEditText("bank_8F.asm", "LDA #2\nRTL"))
            render()

            assertEquals(revision + 1, workspace.sourceBufferRevision)
            assertEquals(before, parentCompositions)
        } finally {
            scene.close()
            surface.close()
        }
    }

    private suspend fun workspace(): AsmWorkspaceState {
        val referenceRoot = File(directory, "reference")
        val sourceDirectory = File(referenceRoot, "src").apply { mkdirs() }
        val dataDirectory = File(referenceRoot, "data").apply { mkdirs() }
        File(sourceDirectory, "main.asm").writeText("incsrc bank_8F.asm\n")
        File(sourceDirectory, "bank_8F.asm").writeText("LDA #1\nRTL")
        val reference = AsmReferenceWorkspace(
            referenceRoot,
            AsmReferenceMetadata(
                AsmReferenceContract.REPOSITORY_URL,
                AsmReferenceContract.COMMIT,
                "test",
                "test.sfc",
                "ab".repeat(32),
                0x300000,
                0,
            ),
            AsmSourceParser().parse(sourceDirectory, dataDirectory, emptyList()),
        )
        val projectFile = File(directory, "Test.smedit").apply { writeText("{}") }
        val repository = AsmProjectWorkspaceRepository(emptyList(), emptyList())
        repository.initialize(projectFile.path, reference)
        return AsmWorkspaceState(
            projectRepository = repository,
            installedReferenceLoader = { reference },
        ).also {
            it.bindProject(projectFile.path, true)
            it.loadInstalled()
        }
    }
}
