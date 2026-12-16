package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.rom.BeamAmmoPatch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class EnemyDropRateEditorTest {
    @TempDir lateinit var directory: File

    @Test fun `drop totals fit on one line at the largest editor font size`() = runBlocking {
        val normal = SmPatch("config_enemy_drops", "Enemy Drops", configType = "enemy_drops", configData = buildMap {
            val bombTorizo = ENEMY_DROP_KEYS.getValue(0xEEFF)
            val goldenTorizo = ENEMY_DROP_KEYS.getValue(0xEF7F)
            put("${bombTorizo}_drop0", 255)
            for (slot in DROP_SLOTS) put("${goldenTorizo}_drop${slot.index}", 255)
        }.toMutableMap())
        val beam = SmPatch(BeamAmmoPatch.PATCH_ID, "Beam Ammo", enabled = true, configType = BeamAmmoPatch.CONFIG_TYPE)
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "Drops.smedit"), SmEditProject("base.smc", patches = mutableListOf(beam, normal)))
        }
        val theme = EditorThemeState().apply { fontSize.value = FontSize.LARGER }
        withHeadlessComposeScene(Constraints.fixed(960, 820), content = {
            CompositionLocalProvider(LocalEditorTheme provides theme) {
                MaterialTheme(typography = FontSize.LARGER.materialTypography()) { EnemyDropRateEditor(normal, editor, null) }
            }
        }) { scene, _ ->
            fun SemanticsNode.tree(): List<SemanticsNode> = listOf(this) + children.flatMap { it.tree() }
            val nodes = scene.roots.flatMap { it.semanticsOwner.unmergedRootSemanticsNode.tree() }
            for (total in listOf("255/255", "1530/255")) {
                val node = nodes.first { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == total }
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                val layout = layouts.single()
                assertEquals(1, layout.lineCount, "$total wraps in the Sum column")
                assertTrue(!layout.hasVisualOverflow, "$total is clipped in the Sum column")
            }
        }
    }

    @Test fun `drop list renders escape rewards and actors with no pickup roll when beam ammo is disabled`() = runBlocking {
        val drops = SmPatch("config_enemy_drops", "Enemy Drops", configType = "enemy_drops")
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "Drops.smedit"), SmEditProject("base.smc", patches = mutableListOf(drops)))
        }
        withHeadlessComposeScene(Constraints.fixed(960, 820), content = {
            MaterialTheme { EnemyDropRateEditor(drops, editor, null) }
        }) { scene, render ->
            fun SemanticsNode.tree(): List<SemanticsNode> = listOf(this) + children.flatMap { it.tree() }
            fun nodes() = scene.roots.flatMap { it.semanticsOwner.unmergedRootSemanticsNode.tree() }
            val search = selectComposeText(TextRange(0), render) {
                nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == "enemy-drop-search" }
            }
            assertTrue(search.config[SemanticsActions.InsertTextAtCursor].action!!.invoke(AnnotatedString("Mother Brain")))
            render()

            val labels = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map(AnnotatedString::text) }
            assertTrue("Enable Beam Ammo for this reward." in labels)
            assertTrue("This actor has no pickup roll." in labels)
        }
    }

    @Test fun `boss search and ammo budget work independently from normal drops`() = runBlocking {
        val big = BeamAmmoPatch.dropKey(0xEF7F, 2)
        val beam = SmPatch(BeamAmmoPatch.PATCH_ID, "Beam Ammo", enabled = true, configType = BeamAmmoPatch.CONFIG_TYPE,
            configData = mutableMapOf(BeamAmmoPatch.dropKey(0xEF7F, 1) to 48, big to 16))
        val normal = SmPatch("config_enemy_drops", "Enemy Drops", configType = "enemy_drops")
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "Drops.smedit"), SmEditProject("base.smc", patches = mutableListOf(beam, normal)))
        }
        withHeadlessComposeScene(Constraints.fixed(960, 660), content = {
            MaterialTheme { EnemyDropRateEditor(normal, editor, null) }
        }) { scene, render ->
            fun SemanticsNode.tree(): List<SemanticsNode> = listOf(this) + children.flatMap { it.tree() }
            fun nodes() = scene.roots.flatMap { it.semanticsOwner.unmergedRootSemanticsNode.tree() }
            fun field(tag: String) = nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map(AnnotatedString::text) }
            suspend fun type(tag: String, selection: TextRange, input: String) {
                val focused = selectComposeText(selection, render) { field(tag) }
                assertTrue(focused.config[SemanticsActions.InsertTextAtCursor].action!!.invoke(AnnotatedString(input)))
                render()
            }

            type("enemy-drop-search", TextRange(0), "Golden Torizo")
            assertTrue(texts().containsAll(listOf("Normal drops", "Beam ammo roll", "Golden Torizo", "191/255", "25.1%")))

            type("beam-drop-EF7F-2", TextRange(0, 2), "255")
            assertEquals(207, beam.configData?.get(big))
            assertTrue(texts().containsAll(listOf("0/255", "100.0%")))
            assertTrue(normal.configData.isNullOrEmpty())
        }
    }
}
