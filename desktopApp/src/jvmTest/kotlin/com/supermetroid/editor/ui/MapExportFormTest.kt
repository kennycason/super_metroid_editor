package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class MapExportFormTest {
    @Test fun `export starts at full world resolution and submits the selected scale`() = runBlocking<Unit> {
        val options = mutableStateOf(MapPngOptions())
        val submitted = mutableListOf<MapPngOptions>()
        withHeadlessComposeScene(Constraints.fixed(560, 450), content = {
            MaterialTheme {
                MapExportForm(options.value, "CRATERIA", busy = false, problem = null,
                    onChange = { options.value = it }, onClose = {}, onExport = { submitted += options.value })
            }
        }) { scene, render ->
            fun walk(node: SemanticsNode): Sequence<SemanticsNode> = sequence {
                yield(node)
                for (child in node.children) yieldAll(walk(child))
            }
            fun nodes() = scene.roots.asSequence().flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
            fun tagged(tag: String) = nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            fun hasText(text: String) = nodes().any { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            }

            assertEquals(MapExportScope.WORLD, options.value.scope)
            assertTrue(options.value.artwork)
            assertEquals("Full resolution", tagged("map-export-resolution").config[SemanticsProperties.StateDescription])
            assertTrue(hasText("16 × 16 px per tile · 256 × 256 px per screen"))
            assertTrue(tagged("map-export-resolution").config[SemanticsActions.SetProgress].action!!.invoke(1f))
            render()
            assertTrue(hasText("4 × 4 px per tile · 64 × 64 px per screen"))
            assertTrue(tagged("map-export-submit").config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(listOf(MapPngOptions(resolution = MapArtworkResolution.QUARTER)), submitted)
        }
    }
}
