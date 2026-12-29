package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class ProjectOpenButtonTest {
    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)

    private fun ComposeScene.label(text: String) = roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
        .firstOrNull { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { label -> label.text == text } }

    private fun ComposeScene.click(at: Offset) {
        sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary)
        sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
    }

    @Test fun `hover across the toolbar and menu keeps same-named projects distinct and click still browses`() = runBlocking<Unit> {
        val current = File("Examples/First/Sandbox.smedit").absoluteFile
        val other = File("Examples/Other/Sandbox.smedit").absoluteFile
        val requests = mutableListOf<File?>()
        withHeadlessComposeScene(Constraints(maxWidth = 640, maxHeight = 420), content = {
            MaterialTheme {
                Box {
                    ProjectToolbar(Modifier.fillMaxWidth(), leadingContent = {
                        ProjectOpenButton(true, false, current.path, { listOf(current, other) }) { requests.add(it) }
                    }) {}
                }
            }
        }) { scene, render ->
            val open = assertNotNull(scene.label("OPEN")).boundsInWindow.center
            suspend fun hover() {
                scene.sendPointerEvent(PointerEventType.Move, open)
                render()
                delay(350)
                awaitComposeValue(render, "Expected the recent projects menu") { scene.label("Recent projects") }
                render()
            }
            hover()
            val active = assertNotNull(scene.label("Current")).boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Move, active)
            render()
            scene.click(active)
            assertTrue(requests.isEmpty())
            val target = assertNotNull(scene.label(other.parent)).boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Move, target)
            render()
            delay(250)
            render()
            assertNotNull(scene.label("Recent projects"))
            scene.click(target)
            render()
            assertEquals(listOf<File?>(other), requests)
            assertNull(scene.label("Recent projects"))

            hover()
            scene.click(open)
            render()
            assertEquals(listOf(other, null), requests)
            assertNull(scene.label("Recent projects"))
        }
    }

    @Test fun `moving away or starting work closes the menu without opening a file`() = runBlocking<Unit> {
        var enabled by mutableStateOf(true)
        withHeadlessComposeScene(Constraints(maxWidth = 640, maxHeight = 420), content = {
            MaterialTheme {
                Box {
                    ProjectOpenButton(enabled, false, "", { listOf(File("Example.smedit")) }) { fail("Unexpected open") }
                }
            }
        }) { scene, render ->
            val open = assertNotNull(scene.label("OPEN")).boundsInWindow.center
            for (disable in listOf(false, true)) {
                scene.sendPointerEvent(PointerEventType.Move, open)
                render()
                delay(350)
                awaitComposeValue(render, "Menu should appear on hover") { scene.label("Example") }
                if (disable) enabled = false
                else scene.sendPointerEvent(PointerEventType.Move, Offset(600f, 100f))
                render()
                delay(250)
                render()
                assertNull(scene.label("Recent projects"))
            }
        }
    }

    @Test fun `a full menu scrolls below Open in a short window`() = runBlocking<Unit> {
        val projects = (1..10).map { File("Project $it.smedit").absoluteFile }
        var selected: File? = null
        withHeadlessComposeScene(Constraints(maxWidth = 560, maxHeight = 320), content = {
            MaterialTheme {
                Box {
                    ProjectOpenButton(true, false, "", { projects }) { selected = it }
                }
            }
        }) { scene, render ->
            val open = assertNotNull(scene.label("OPEN")).boundsInWindow
            scene.sendPointerEvent(PointerEventType.Move, open.center)
            render()
            delay(350)
            val heading = awaitComposeValue(render, "Expected project list") { scene.label("Recent projects") }
            render()
            assertTrue(heading.boundsInWindow.top > open.bottom)
            val first = assertNotNull(scene.label("Project 1")).boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Move, first)
            scene.sendPointerEvent(PointerEventType.Scroll, first, scrollDelta = Offset(0f, 40f))
            val last = awaitComposeValue(render, "Last project should be reachable") {
                scene.label("Project 10")?.boundsInWindow?.takeIf { it.height > 10 }
            }
            assertNull(scene.label("Quick start guide"))
            scene.sendPointerEvent(PointerEventType.Move, last.center)
            scene.click(last.center)
            assertEquals(projects.last(), selected)
        }
    }

    @Test fun `empty history leaves Open as a file picker without a popup`() = runBlocking<Unit> {
        val requests = mutableListOf<File?>()
        withHeadlessComposeScene(Constraints(maxWidth = 680, maxHeight = 520), content = {
            MaterialTheme {
                ProjectOpenButton(true, false, "", { emptyList() }) { requests.add(it) }
            }
        }) { scene, render ->
            val open = assertNotNull(scene.label("OPEN")).boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Move, open)
            render()
            delay(350)
            render()
            assertNull(scene.label("Recent projects"))
            assertNull(scene.label("Quick start guide"))
            scene.click(open)
            assertEquals(listOf<File?>(null), requests)
        }
    }
}
