package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.ProjectPaths
import com.supermetroid.editor.data.SmEditProject
import org.jetbrains.skia.Surface
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProjectBuildSettingsTest {
    @TempDir
    lateinit var temporary: File

    @Test
    fun `build version and name update observably and persist zero components`() {
        val projectFile = File(temporary, "Haunted Norfair.smedit")
        val editor = EditorState().apply {
            testMode = true
            initForProject(projectFile, SmEditProject("base.smc"))
        }
        val scene = ComposeScene()
        val surface = Surface.makeRasterN32Premul(500, 100)

        try {
            scene.constraints = Constraints.fixed(500, 100)
            scene.setContent {
                MaterialTheme {
                    Text("${editor.projectBuildName}:${editor.projectBuildVersionMajor}.${editor.projectBuildVersionMinor}")
                }
            }
            render(scene, surface)
            assertEquals(":1.0", text(scene))
            assertFalse(editor.dirty)

            editor.setProjectBuildVersion(0, 1)
            render(scene, surface)
            assertEquals(":0.1", text(scene))
            assertTrue(editor.dirty)

            editor.setProjectBuildVersion(0, 0)
            editor.setProjectBuildName("ghost")
            render(scene, surface)
            assertEquals("ghost:0.0", text(scene))
            assertEquals("Haunted Norfair-ghost-v0.0.smc", ProjectPaths(projectFile).romOutput(editor.project).name)

            assertTrue(ProjectFileService.saveProject(editor.project, projectFile.path, null, false) {})
            val reopened = ProjectFileService.loadProject(projectFile)
            assertEquals(0, reopened.versionMajor)
            assertEquals(0, reopened.versionMinor)
            assertEquals("ghost", reopened.buildName)
        } finally {
            scene.close()
            surface.close()
        }
    }

    private fun render(scene: ComposeScene, surface: Surface) {
        var frameTime = System.nanoTime()
        repeat(8) {
            frameTime += 16_666_667
            scene.render(surface.canvas, frameTime)
        }
    }

    private fun text(scene: ComposeScene): String = nodes(scene).single {
        it.config.getOrNull(SemanticsProperties.Text) != null
    }.config.getOrNull(SemanticsProperties.Text)!!.single().text

    private fun nodes(scene: ComposeScene): List<SemanticsNode> {
        fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)
        return scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
}
