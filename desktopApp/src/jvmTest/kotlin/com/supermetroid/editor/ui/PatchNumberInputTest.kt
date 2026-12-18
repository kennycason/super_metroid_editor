package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.ChargeUpgradesPatch
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.SteadyShotPatch
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class PatchNumberInputTest {
    @Test fun `steady shot and overcharge accept damage in every base without stale drafts or edits on base changes`() = runBlocking<Unit> {
        val editor = EditorState().apply { testMode = true; seedDefaultPatches(); selectPatch(SteadyShotPatch.PATCH_ID) }
        val steady = editor.getSelectedPatch()!!
        val baseline = editor.patchVersion
        val dirty = editor.dirty
        val settings = EditorThemeState().apply { fontSize.value = FontSize.LARGER }
        withHeadlessComposeScene(Constraints.fixed(950, 750), content = {
            CompositionLocalProvider(LocalEditorTheme provides settings) {
                MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme, typography = settings.fontSize.value.materialTypography()) {
                    Surface { PatchEditorCanvas(editor) }
                }
            }
        }, afterTest = { surface ->
            val output = File("build/test-output/beam-patch-overcharge-numbers.png").apply { parentFile.mkdirs() }
            surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { output.writeBytes(it.bytes) } }
        }) { scene, render ->
            scene.assertBeamSettingsRows("125% =", "Damage multiplier (%)")
            assertEquals("125", scene.number("Damage multiplier (%)"))
            for (base in listOf("HEX", "BIN", "DEC")) {
                scene.clickBase("Damage multiplier (%)", base); render()
                assertEquals(baseline, editor.patchVersion)
                assertEquals(dirty, editor.dirty)
                assertFalse(steady.configData.orEmpty().containsKey("damage_percent"))
            }
            scene.setNumber("Damage multiplier (%)", "\$ED"); render()
            assertEquals(237, steady.configData!!["damage_percent"])
            assertTrue(steady.enabled)
            val version = editor.patchVersion
            scene.setNumber("Damage multiplier (%)", "1001"); render()
            assertEquals("1001", scene.number("Damage multiplier (%)"))
            assertEquals(version, editor.patchVersion)
            assertEquals(237, steady.configData!!["damage_percent"])
            editor.selectPatch(ChargeUpgradesPatch.Upgrade.OVERCHARGE.patchId); render()
            scene.assertBeamSettingsRows("Defaults to 150%", "Damage multiplier (%)", "Beam ammo cost")
            assertEquals("150", scene.number("Damage multiplier (%)"))
            scene.setNumber("Damage multiplier (%)", "0b100010011"); render()
            assertEquals(275, editor.getSelectedPatch()!!.configData!!["damage_percent"])
            scene.setNumber("Beam ammo cost", "\$03"); render()
            assertEquals(3, editor.getSelectedPatch()!!.configData!!["ammo_cost"])
            scene.clickBase("Damage multiplier (%)", "HEX"); render()
            scene.clickBase("Damage multiplier (%)", "DEC"); render()

            val saved = SmEditProjectFormat.decode(SmEditProjectFormat.encode(editor.project.copy(romPath = "base.sfc")))
            assertEquals(237, saved.patches.single { it.id == SteadyShotPatch.PATCH_ID }.configData!!["damage_percent"])
            assertEquals(275, saved.patches.single { it.id == editor.selectedPatchId }.configData!!["damage_percent"])
            assertTrue(patchSettingsDifferFromBaseline(steady, null))
            assertFalse(patchSettingsDifferFromBaseline(steady.copy(configData = mutableMapOf("damage_percent" to 125)), null))
        }
    }

    @Test fun `charge frames and beam ammo keep their ranges and incomplete drafts without truncating input`() = runBlocking<Unit> {
        val editor = EditorState().apply {
            testMode = true; seedDefaultPatches(); selectPatch(ChargeUpgradesPatch.Upgrade.QUICK_CHARGE.patchId)
        }
        val settings = EditorThemeState().apply { fontSize.value = FontSize.LARGER }
        withHeadlessComposeScene(Constraints.fixed(520, 750), content = {
            CompositionLocalProvider(LocalEditorTheme provides settings) {
                MaterialTheme(typography = settings.fontSize.value.materialTypography()) { PatchEditorCanvas(editor) }
            }
        }) { scene, render ->
            scene.assertBeamSettingsRows("Default 40 frames.", "Frames to full charge")
            scene.setNumber("Frames to full charge", "0x"); render()
            assertEquals("0x", scene.number("Frames to full charge"))
            assertEquals(null, editor.getSelectedPatch()!!.configData?.get("charge_frames"))
            scene.setNumber("Frames to full charge", "\$258"); render()
            assertEquals(600, editor.getSelectedPatch()!!.configData!!["charge_frames"])
            scene.setNumber("Frames to full charge", "601"); render()
            assertEquals(600, editor.getSelectedPatch()!!.configData!!["charge_frames"])
            editor.selectPatch(BeamAmmoPatch.PATCH_ID); render()
            for (label in listOf("Starting ammo", "Ammo per expansion", "Ammo per small drop", "Ammo per big drop")) {
                scene.assertInlineBases(label)
            }
            scene.setNumber("Starting ammo", "%0"); render()
            assertEquals(0, editor.getSelectedPatch()!!.configData!![BeamAmmoPatch.STARTING_AMMO])
            scene.setNumber("Ammo per expansion", "0"); render()
            assertEquals(null, editor.getSelectedPatch()!!.configData?.get(BeamAmmoPatch.EXPANSION_AMMO))
            assertEquals("0", scene.number("Ammo per expansion"))
            scene.setNumber("Ammo per expansion", "\$3E7"); render()
            assertEquals(999, editor.getSelectedPatch()!!.configData!![BeamAmmoPatch.EXPANSION_AMMO])
            scene.clickBase("Ammo per expansion", "BIN"); render()
            assertEquals("%1111100111", scene.number("Ammo per expansion"))
            scene.assertInlineBases("Ammo per expansion")

            editor.selectPatch(LongBeamPatch.PATCH_ID); render()
            val mode = scene.textStartingWith("Fixed range").boundsInRoot
            assertTrue(mode.top >= scene.described("Start (px) BIN").boundsInRoot.bottom)
            assertTrue(scene.textStartingWith("Show in inventory").boundsInRoot.top >= mode.bottom)
            scene.setNumber("Start (px)", "255"); render()
            scene.clickBase("Start (px)", "BIN"); render()
            assertEquals("%11111111", scene.number("Start (px)"))
            scene.assertInlineBases("Start (px)")
        }
    }

    @Test fun `compact fixed point fields preserve fractions through base conversion and reject incomplete or excessive precision`() = runBlocking<Unit> {
        val changes = mutableListOf<Int>()
        withHeadlessComposeScene(Constraints.fixed(180, 180), content = {
            MaterialTheme {
                var rate by remember { mutableStateOf(125) }
                EditableNumberField("Rate", rate, 0..999900, decimalPlaces = 2) { rate = it; changes += it }
            }
        }) { scene, render ->
            assertEquals("1.25", scene.number("Rate"))
            for (invalid in listOf("1.", "1.234", "-0.5", "10000")) {
                scene.setNumber("Rate", invalid); render()
                assertEquals(invalid, scene.number("Rate"))
                assertTrue(changes.isEmpty())
            }
            scene.setNumber("Rate", "1.37"); render()
            assertEquals(listOf(137), changes)
            scene.clickBase("Rate", "HEX"); render()
            assertEquals("\$00089", scene.number("Rate"))
            scene.clickBase("Rate", "BIN"); render()
            assertEquals("%10001001", scene.number("Rate"))
            scene.clickBase("Rate", "DEC"); render()
            assertEquals("1.37", scene.number("Rate"))
            assertEquals(listOf(137), changes)
            scene.setNumber("Rate", "\$FA"); render()
            scene.clickBase("Rate", "HEX"); render()
            scene.clickBase("Rate", "DEC"); render()
            assertEquals("2.5", scene.number("Rate"))
            assertEquals(listOf(137, 250), changes)
        }
    }

    private fun ComposeScene.nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
    private fun ComposeScene.described(label: String) = nodes().single {
        label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }
    private fun ComposeScene.textStartingWith(prefix: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text?.startsWith(prefix) == true
    }
    private fun ComposeScene.assertBeamSettingsRows(helpPrefix: String, vararg labels: String) {
        var previousBottom = 0f
        for (label in labels) {
            val caption = textStartingWith("$label (")
            val layouts = mutableListOf<TextLayoutResult>()
            assertTrue(caption.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
            assertEquals(1, layouts.single().lineCount, "The label and range for $label should fit on one line")
            assertTrue(caption.boundsInRoot.top >= previousBottom, "$label should start a new row")
            val input = described(label).boundsInRoot
            assertTrue(input.top >= caption.boundsInRoot.bottom)
            assertInlineBases(label)
            previousBottom = maxOf(input.bottom, described("$label BIN").boundsInRoot.bottom)
        }
        val inventory = textStartingWith("Show in inventory").boundsInRoot
        assertTrue(inventory.top >= previousBottom, "Show in inventory should follow the numeric settings")
        assertTrue(textStartingWith(helpPrefix).boundsInRoot.top >= inventory.bottom)
    }
    private fun ComposeScene.number(label: String) = described(label).config[SemanticsProperties.EditableText].text
    private fun ComposeScene.assertInlineBases(label: String) {
        val input = described(label)
        val bounds = input.boundsInRoot
        val layouts = mutableListOf<TextLayoutResult>()
        assertTrue(input.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
        val textWidth = layouts.single().getLineRight(0)
        assertTrue(textWidth <= bounds.width,
            "$label needs ${textWidth}px for '${number(label)}' but has ${bounds.width}px")
        var right = bounds.right
        for (base in NumberRadix.entries) {
            val button = described("$label ${base.name}").boundsInRoot
            assertTrue(button.width > 0 && button.left >= right && bounds.center.y in button.top..button.bottom,
                "$base should be beside $label")
            right = button.right
        }
    }
    private fun ComposeScene.setNumber(label: String, value: String) {
        assertTrue(described(label).config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value)))
    }
    private fun ComposeScene.clickBase(label: String, base: String) {
        assertTrue(described("$label $base").config[SemanticsActions.OnClick].action!!.invoke())
    }
}
