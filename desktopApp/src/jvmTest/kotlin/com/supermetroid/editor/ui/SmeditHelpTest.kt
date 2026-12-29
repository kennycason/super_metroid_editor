package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.runBlocking
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class SmeditHelpTest {
    private fun ComposeScene.nodes(): Sequence<SemanticsNode> {
        fun walk(node: SemanticsNode): Sequence<SemanticsNode> = sequenceOf(node) + node.children.asSequence().flatMap(::walk)
        return roots.asSequence().flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }

    private fun ComposeScene.find(label: String) = nodes().filter { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } ||
            label in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }

    private fun ComposeScene.click(label: String, last: Boolean = false) {
        val visible = find(label).filter { it.boundsInWindow.height > 0f }
        val target = if (last) visible.lastOrNull() else visible.firstOrNull()
        val point = assertNotNull(target, "Expected visible $label").boundsInWindow.center
        sendPointerEvent(PointerEventType.Move, point)
        sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
    }

    @Test fun `help is mouse first and searches instructions as well as titles`() {
        val platform = HelpTopic.PLATFORM.article.steps.joinToString { it.text }
        assertTrue("Click Select" in platform && "Click Paint" in platform && platform.contains("right-click", ignoreCase = true))
        assertTrue("Edit shared layout" in platform)
        assertFalse("press Q" in platform)
        assertTrue(HelpTopic.KEYS.matches("$commandKeyLabel+P"))
        assertTrue(HelpTopic.STATES.matches("make unique"))
        assertTrue(HelpTopic.SWITCHES.matches("hyper BEAM"))
        assertTrue(HelpTopic.SWITCHES.matches("pressure plate"))
        for (topic in HelpTopic.entries) {
            assertTrue(topic.matches(topic.label))
            assertTrue(topic.article.related.isNotEmpty())
            assertFalse(topic in topic.article.related)
        }
    }

    @Test fun `related links have independent history and return to the reading position`() = runBlocking<Unit> {
        val state = SmeditHelpState()
        var jumps = 0
        withHeadlessComposeScene(Constraints.fixed(1040, 630), content = {
            MaterialTheme { SmeditHelpView(state) { jumps++ } }
        }) { scene, render ->
            state.scroll.scrollTo(state.scroll.maxValue)
            render()
            scene.click("Your first platform", last = true)
            render()
            assertEquals(HelpTopic.PLATFORM, state.topic)
            assertEquals(0, jumps)
            scene.click("Open Landing Site")
            assertEquals(1, jumps)
            state.scroll.scrollTo(state.scroll.maxValue)
            render()
            val platformScroll = state.scroll
            assertTrue(platformScroll.value > 0)
            scene.click("Room states", last = true)
            render()
            assertEquals(HelpTopic.STATES, state.topic)
            assertEquals(0, state.scroll.value)
            scene.click("Back")
            render()
            assertEquals(HelpTopic.PLATFORM, state.topic)
            assertSame(platformScroll, state.scroll)
            assertTrue(state.scroll.value > 0)
            scene.click("Forward")
            render()
            assertEquals(HelpTopic.STATES, state.topic)
            scene.click("Select and paint")
            render()
            assertEquals(HelpTopic.PAINT, state.topic)
            assertFalse(state.history.canGoForward)
        }
    }

    @Test fun `small windows can search open a result and recover from no matches without a project`() = runBlocking<Unit> {
        val state = SmeditHelpState().apply { open(HelpTopic.PLATFORM) }
        withHeadlessComposeScene(Constraints.fixed(440, 460), content = {
            MaterialTheme { SmeditHelpView(state) }
        }) { scene, render ->
            assertTrue(scene.find("Open Landing Site").none())
            scene.click("Topics")
            render()
            suspend fun search(value: String) {
                val field = scene.nodes().first { it.config.contains(SemanticsActions.SetText) }
                assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value)))
                render()
            }
            search("unknown text here")
            scene.click("Show all topics")
            render()
            assertEquals("", state.query)
            search("Hyper Beam")
            assertTrue(scene.find("Projects and ROMs").none())
            scene.click("Switches and rewards")
            render()
            assertEquals(HelpTopic.SWITCHES, state.topic)
            assertTrue(scene.find(HelpTopic.SWITCHES.article.title).any())
            scene.click("Back")
            render()
            assertTrue(scene.find(HelpTopic.PLATFORM.article.title).any())
        }
    }

    @Test fun `the question mark resumes the last topic and a direct link can request another`() = runBlocking<Unit> {
        val state = SmeditHelpState()
        withHeadlessComposeScene(Constraints(maxWidth = 160, maxHeight = 96), content = {
            MaterialTheme { SmeditHelpButton { state.open() } }
        }) { scene, render ->
            scene.click("SMEDIT Help")
            render()
            assertTrue(state.isOpen)
            state.visit(HelpTopic.DOORS)
            state.close()
            assertFalse(state.isOpen)
            scene.click("SMEDIT Help")
            render()
            assertEquals(HelpTopic.DOORS, state.topic)
            state.open(HelpTopic.PROJECTS)
            assertEquals(HelpTopic.PROJECTS, state.topic)
        }
    }
}
