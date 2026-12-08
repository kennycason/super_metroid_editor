package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.TemperaturePresetSetting
import com.supermetroid.editor.rom.EnvironmentalDamagePatch
import com.supermetroid.editor.rom.EnvironmentalTemperatureMenuPatch
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class EnvironmentalDamageEditorTest {
    @TempDir
    lateinit var tempDir: File

    @Test
    fun `fixed point conversion preserves vanilla rates`() {
        assertEquals(0x00004000, EnvironmentalDamagePatch.encodeEnergyPerSecond(15).raw)
        assertEquals(0x00008000, EnvironmentalDamagePatch.encodeEnergyPerSecond(30).raw)
        assertEquals(0x00018000, EnvironmentalDamagePatch.encodeEnergyPerSecond(90).raw)
        assertEquals(15, EnvironmentalDamagePatch.decodeEnergyPerSecond(0x4000, 0x0000))
        assertEquals(30, EnvironmentalDamagePatch.decodeEnergyPerSecond(0x8000, 0x0000))
        assertEquals(90, EnvironmentalDamagePatch.decodeEnergyPerSecond(0x8000, 0x0001))
        assertEquals(
            375,
            EnvironmentalDamagePatch.encodeScaledEnergyPerSecond(375).let {
                EnvironmentalDamagePatch.decodeScaledEnergyPerSecond(it.lowWord, it.highWord)
            },
        )
    }

    @Test
    fun `temperature presets preserve HOT scale fixed point and default early areas to HOT`() {
        val heat = EnvironmentalDamagePatch.FIELDS.single { it.key == EnvironmentalDamagePatch.HEAT_KEY }
        val crateria = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "crateria" }
        val brinstar = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "brinstar" }
        val greenBrinstar = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "green_brinstar" }
        val pinkBrinstar = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "pink_brinstar" }
        val redBrinstar = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "red_brinstar" }
        val kraid = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "kraid" }
        val norfair = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "norfair" }
        val config = mapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey(crateria, heat) to 1,
            EnvironmentalDamagePatch.areaRateKey(brinstar, heat) to 1,
            EnvironmentalDamagePatch.areaRateKey(greenBrinstar, heat) to 2,
            EnvironmentalDamagePatch.areaRateKey(pinkBrinstar, heat) to 3,
            EnvironmentalDamagePatch.areaRateKey(redBrinstar, heat) to 4,
            EnvironmentalDamagePatch.areaRateKey(kraid, heat) to 5,
            EnvironmentalDamagePatch.areaRateKey(norfair, heat) to 6,
        )

        val tables = EnvironmentalTemperatureMenuPatch.presetTables(config)

        assertEquals(0, tables.rate(EnvironmentalTemperatureMenuPatch.Preset.ZERO, heat.key, norfair.index).raw)
        assertEquals(
            EnvironmentalDamagePatch.encodeEnergyPerSecond(heat.defaultEnergyPerSecond),
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.VANILLA, heat.key, norfair.index),
        )
        assertEquals(
            EnvironmentalDamagePatch.encodeEnergyPerSecond(6),
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HOT, heat.key, norfair.index),
            "HOT must preserve the authored table exactly",
        )
        assertEquals(
            EnvironmentalDamagePatch.encodeEnergyPerSecond(1).raw / 2,
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.WARM, heat.key, crateria.index).raw,
            "Scaling happens on fixed-point increments, so 1/sec can become 0.5/sec",
        )
        assertEquals(
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HOT, heat.key, crateria.index),
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HELL, heat.key, crateria.index),
        )
        assertEquals(
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HOT, heat.key, brinstar.index),
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HOTTEST, heat.key, brinstar.index),
        )
        assertEquals(
            EnvironmentalDamagePatch.encodeEnergyPerSecond(2).raw * 2,
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HELL, heat.key, greenBrinstar.index).raw,
            "Green Brinstar scales above HOT independently of the early Brinstar safety cap",
        )
        assertEquals(
            EnvironmentalDamagePatch.encodeEnergyPerSecond(3).raw * 2,
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HELL, heat.key, pinkBrinstar.index).raw,
        )
        assertEquals(
            EnvironmentalDamagePatch.encodeEnergyPerSecond(4).raw * 2,
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HELL, heat.key, redBrinstar.index).raw,
        )
        assertEquals(
            (tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HOT, heat.key, kraid.index).raw * 3 + 1) / 2,
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HOTTEST, heat.key, kraid.index).raw,
            "Kraid is a distinct post-Brinstar region and is not capped above HOT",
        )
        assertEquals(
            EnvironmentalDamagePatch.encodeEnergyPerSecond(6).raw * 2,
            tables.rate(EnvironmentalTemperatureMenuPatch.Preset.HELL, heat.key, norfair.index).raw,
        )
    }

    @Test
    fun `temperature preset overrides author exact displayed rates including early areas`() {
        val heat = EnvironmentalDamagePatch.FIELDS.single { it.key == EnvironmentalDamagePatch.HEAT_KEY }
        val crateria = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "crateria" }
        val brinstar = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "brinstar" }
        val greenBrinstar = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "green_brinstar" }
        val pinkBrinstar = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "pink_brinstar" }
        val redBrinstar = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "red_brinstar" }
        val kraid = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "kraid" }
        val norfair = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "norfair" }
        val config = mapOf(
            EnvironmentalDamagePatch.areaRateKey(brinstar, heat) to 1,
            EnvironmentalDamagePatch.areaRateKey(greenBrinstar, heat) to 2,
            EnvironmentalDamagePatch.areaRateKey(pinkBrinstar, heat) to 3,
            EnvironmentalDamagePatch.areaRateKey(redBrinstar, heat) to 4,
            EnvironmentalDamagePatch.areaRateKey(kraid, heat) to 2,
            EnvironmentalDamagePatch.areaRateKey(norfair, heat) to 3,
            EnvironmentalDamagePatch.temperatureRateKey("hot", norfair, heat) to 350,
            EnvironmentalDamagePatch.temperatureRateKey("hotter", crateria, heat) to 225,
            EnvironmentalDamagePatch.temperatureRateKey("hotter", greenBrinstar, heat) to 525,
            EnvironmentalDamagePatch.temperatureRateKey("hottest", kraid, heat) to 275,
            EnvironmentalDamagePatch.temperatureRateKey("hottest", brinstar, heat) to 425,
        )

        val tables = EnvironmentalTemperatureMenuPatch.presetTables(config)
        fun displayed(preset: EnvironmentalTemperatureMenuPatch.Preset, region: EnvironmentalDamagePatch.RateRegion): Int =
            tables.rate(preset, heat.key, region.index).let {
                EnvironmentalDamagePatch.decodeScaledEnergyPerSecond(it.lowWord, it.highWord)
            }

        assertEquals(350, displayed(EnvironmentalTemperatureMenuPatch.Preset.HOT, norfair))
        assertEquals(700, displayed(EnvironmentalTemperatureMenuPatch.Preset.HELL, norfair),
            "Uncustomized presets scale the customized HOT table")
        assertEquals(225, displayed(EnvironmentalTemperatureMenuPatch.Preset.HOTTER, crateria),
            "Crateria can explicitly override its HOT safety default")
        assertEquals(525, displayed(EnvironmentalTemperatureMenuPatch.Preset.HOTTER, greenBrinstar))
        assertEquals(300, displayed(EnvironmentalTemperatureMenuPatch.Preset.HOTTEST, greenBrinstar),
            "A Blue Brinstar override must not leak into Green Brinstar")
        assertEquals(450, displayed(EnvironmentalTemperatureMenuPatch.Preset.HOTTEST, pinkBrinstar))
        assertEquals(600, displayed(EnvironmentalTemperatureMenuPatch.Preset.HOTTEST, redBrinstar))
        assertEquals(275, displayed(EnvironmentalTemperatureMenuPatch.Preset.HOTTEST, kraid))
        assertEquals(425, displayed(EnvironmentalTemperatureMenuPatch.Preset.HOTTEST, brinstar),
            "Brinstar can explicitly override its HOT safety default")
        val materialized = EnvironmentalTemperatureMenuPatch.missingBrinstarPresetRates(
            config,
            EnvironmentalTemperatureMenuPatch.Preset.HOTTEST,
            tables,
        )
        assertEquals(300, materialized[EnvironmentalDamagePatch.temperatureRateKey("hottest", greenBrinstar, heat)])
        assertEquals(450, materialized[EnvironmentalDamagePatch.temperatureRateKey("hottest", pinkBrinstar, heat)])
        assertEquals(600, materialized[EnvironmentalDamagePatch.temperatureRateKey("hottest", redBrinstar, heat)])
        val afterBlueEdit = EnvironmentalTemperatureMenuPatch.presetTables(
            config + materialized +
                (EnvironmentalDamagePatch.temperatureRateKey("hottest", brinstar, heat) to 900),
        )
        assertEquals(
            300,
            afterBlueEdit.rate(EnvironmentalTemperatureMenuPatch.Preset.HOTTEST, heat.key, greenBrinstar.index).let {
                EnvironmentalDamagePatch.decodeScaledEnergyPerSecond(it.lowWord, it.highWord)
            },
            "First-edit materialization keeps Green fixed when Blue changes",
        )
        assertEquals("3.75", formatEnvironmentalTemperatureRate(375))
        assertEquals(375, parseEnvironmentalTemperatureRate("3.75"))
        assertEquals(50, parseEnvironmentalTemperatureRate(".5"))
        assertEquals(null, parseEnvironmentalTemperatureRate("10000"))
    }

    @Test
    fun `unconfigured Brinstar rows linearly interpolate existing Blue and Kraid difficulty`() {
        val heat = EnvironmentalDamagePatch.FIELDS.single { it.key == EnvironmentalDamagePatch.HEAT_KEY }
        val blue = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "brinstar" }
        val green = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "green_brinstar" }
        val pink = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "pink_brinstar" }
        val red = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "red_brinstar" }
        val kraid = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "kraid" }
        val config = mapOf(
            EnvironmentalDamagePatch.areaRateKey(blue, heat) to 1,
            EnvironmentalDamagePatch.areaRateKey(kraid, heat) to 2,
            EnvironmentalDamagePatch.temperatureRateKey("hotter", blue, heat) to 110,
            EnvironmentalDamagePatch.temperatureRateKey("hotter", kraid, heat) to 300,
            EnvironmentalDamagePatch.temperatureRateKey("hottest", blue, heat) to 120,
            EnvironmentalDamagePatch.temperatureRateKey("hottest", kraid, heat) to 400,
            EnvironmentalDamagePatch.temperatureRateKey("hell", blue, heat) to 130,
            EnvironmentalDamagePatch.temperatureRateKey("hell", kraid, heat) to 600,
        )
        val tables = EnvironmentalTemperatureMenuPatch.presetTables(config)
        fun displayed(preset: EnvironmentalTemperatureMenuPatch.Preset, region: EnvironmentalDamagePatch.RateRegion): Int =
            tables.rate(preset, heat.key, region.index).let {
                EnvironmentalDamagePatch.decodeScaledEnergyPerSecond(it.lowWord, it.highWord)
            }

        assertEquals(listOf(100, 125, 150, 175, 200),
            listOf(blue, green, pink, red, kraid).map { displayed(EnvironmentalTemperatureMenuPatch.Preset.HOT, it) })
        assertEquals(listOf(110, 158, 205, 253, 300),
            listOf(blue, green, pink, red, kraid).map { displayed(EnvironmentalTemperatureMenuPatch.Preset.HOTTER, it) })
        assertEquals(listOf(120, 190, 260, 330, 400),
            listOf(blue, green, pink, red, kraid).map { displayed(EnvironmentalTemperatureMenuPatch.Preset.HOTTEST, it) })
        assertEquals(listOf(130, 248, 365, 483, 600),
            listOf(blue, green, pink, red, kraid).map { displayed(EnvironmentalTemperatureMenuPatch.Preset.HELL, it) })
    }

    @Test
    fun `all authored temperature presets are editable in every region`() {
        assertFalse(isEnvironmentalTemperaturePresetEditable(EnvironmentalTemperatureMenuPatch.Preset.ZERO))
        assertFalse(isEnvironmentalTemperaturePresetEditable(EnvironmentalTemperatureMenuPatch.Preset.VANILLA))
        listOf(
            EnvironmentalTemperatureMenuPatch.Preset.WARM,
            EnvironmentalTemperatureMenuPatch.Preset.WARMER,
            EnvironmentalTemperatureMenuPatch.Preset.HOT,
            EnvironmentalTemperatureMenuPatch.Preset.HOTTER,
            EnvironmentalTemperatureMenuPatch.Preset.HOTTEST,
            EnvironmentalTemperatureMenuPatch.Preset.HELL,
        ).forEach { preset ->
            assertTrue(isEnvironmentalTemperaturePresetEditable(preset), "${preset.name} must remain editable")
        }
    }

    @Test
    @OptIn(ExperimentalComposeUiApi::class)
    fun `menu label shows HEAT before focus and after clearing`() = runBlocking {
        val editor = EditorState()
        val patch = ENVIRONMENTAL_DAMAGE_PATCH.copy(
            enabled = true,
            configData = mutableMapOf(
                EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
                EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY to 1,
            ),
        )
        editor.project.patches += patch
        lateinit var focusManager: FocusManager
        withHeadlessComposeScene(Constraints.fixed(1000, 850), content = {
            focusManager = LocalFocusManager.current
            CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) {
                    EnvironmentalDamageEditor(patch, editor, null)
                }
            }
        }) { scene, render ->
            fun descendants(node: SemanticsNode): Sequence<SemanticsNode> =
                sequenceOf(node) + node.children.asSequence().flatMap(::descendants)
            fun field() = scene.roots.asSequence().flatMap {
                descendants(it.semanticsOwner.unmergedRootSemanticsNode)
            }.single { it.config.getOrNull(SemanticsProperties.TestTag) == "environmental-temperature-menu-label" }
            fun text() = field().config[SemanticsProperties.EditableText].text
            suspend fun setText(value: String) {
                assertTrue(field().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value)))
                render()
            }

            assertFalse(field().config[SemanticsProperties.Focused])
            assertEquals("HEAT", text())
            assertTrue(field().config[SemanticsActions.RequestFocus].action!!.invoke())
            render()
            setText("Temp")
            assertEquals("TEMP", text())
            setText("")
            assertEquals("", text())
            focusManager.clearFocus()
            render()
            assertEquals("HEAT", text())
            assertEquals(null, patch.temperatureMenuLabel)
        }
    }

    @Test
    @OptIn(ExperimentalComposeUiApi::class)
    fun `preset controls show the current name before focus and support rename hide and reset`() = runBlocking {
        val editor = EditorState()
        val patch = ENVIRONMENTAL_DAMAGE_PATCH.copy(
            enabled = true,
            configData = mutableMapOf(
                EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
                EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY to 1,
            ),
            temperaturePresets = mapOf("HELL" to TemperaturePresetSetting(label = "HEAT")),
        )
        editor.project.patches += patch
        lateinit var focusManager: FocusManager
        withHeadlessComposeScene(Constraints.fixed(1000, 1000), content = {
            focusManager = LocalFocusManager.current
            CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) {
                    EnvironmentalDamageEditor(patch, editor, null)
                }
            }
        }) { scene, render ->
            fun descendants(node: SemanticsNode): Sequence<SemanticsNode> =
                sequenceOf(node) + node.children.asSequence().flatMap(::descendants)
            fun node(tag: String) = scene.roots.asSequence().flatMap {
                descendants(it.semanticsOwner.unmergedRootSemanticsNode)
            }.single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            fun control(tag: String) = node(tag).config
            fun nameField() = control("environmental-preset-name")
            fun name() = nameField()[SemanticsProperties.EditableText].text
            suspend fun selectPreset(tag: String) {
                assertTrue(control("environmental-preset-$tag")[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            suspend fun setName(value: String) {
                assertTrue(nameField()[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value)))
                render()
            }

            assertFalse(nameField()[SemanticsProperties.Focused])
            assertEquals("HOT", name())
            assertTrue(control("environmental-preset-default")[SemanticsProperties.Selected])
            val defaultOrder = listOf("WARM", "WARMER", "HOT", "HOTTER", "HOTTEST", "HELL", "ZERO", "VANILLA")
            fun tab(preset: String) = node("environmental-preset-${preset.lowercase()}")
            fun visualOrder() = defaultOrder.sortedBy { tab(it).boundsInRoot.left }
            assertEquals(defaultOrder, visualOrder())
            selectPreset("hell")
            assertFalse(nameField()[SemanticsProperties.Focused])
            assertEquals("HEAT", name())
            selectPreset("warmer")
            assertEquals("WARMER", name())
            setName("Mild")
            assertEquals("MILD", name())
            assertTrue(control("environmental-preset-enabled")[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertEquals(TemperaturePresetSetting(enabled = false, label = "MILD"), patch.temperaturePresets["WARMER"])
            assertTrue(control("environmental-preset-enabled")[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertEquals(TemperaturePresetSetting(label = "MILD"), patch.temperaturePresets["WARMER"])

            assertTrue(nameField()[SemanticsActions.RequestFocus].action!!.invoke())
            render()
            setName("")
            assertEquals("", name())
            focusManager.clearFocus()
            render()
            assertEquals("WARMER", name())
            assertEquals(null, patch.temperaturePresets["WARMER"])

            val from = tab("ZERO").boundsInRoot.center
            val to = tab("WARM").boundsInRoot.center
            scene.sendPointerEvent(PointerEventType.Press, from, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, to)
            scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary)
            render()
            val reordered = listOf("ZERO") + defaultOrder.filter { it != "ZERO" }
            assertEquals(reordered, patch.temperaturePresetOrder)
            assertEquals(reordered, visualOrder())
            assertEquals("WARMER", name(), "Dragging keeps the selected preset editor open")

            assertTrue(control("environmental-preset-default")[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertEquals("WARMER", patch.temperatureDefaultPreset)
            assertTrue(control("environmental-preset-default")[SemanticsProperties.Selected])
            assertTrue(control("environmental-preset-enabled")[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertEquals("WARM", patch.temperatureDefaultPreset)
            assertTrue(control("environmental-preset-default").contains(SemanticsProperties.Disabled))
            selectPreset("warm")
            assertTrue(control("environmental-preset-default")[SemanticsProperties.Selected])
        }
    }

    @Test
    fun `temperature menu requires an enabled preset and a label that fits the file card`() {
        val config = mapOf(EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1)
        val allDisabled = EnvironmentalTemperatureMenuPatch.PRESETS.associate {
            it.name to TemperaturePresetSetting(enabled = false)
        }
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            EnvironmentalTemperatureMenuPatch.build(config, presetSettings = allDisabled)
        }
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            EnvironmentalTemperatureMenuPatch.build(
                config,
                presetSettings = mapOf("HOT" to TemperaturePresetSetting(label = "VERY HOT")),
            )
        }
        EnvironmentalTemperatureMenuPatch.build(config, presetSettings = allDisabled - "HOT")
    }

    @Test
    fun `menu label defaults to HEAT and custom text replaces only its tiles`() {
        val config = mapOf(EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1)
        val default = EnvironmentalTemperatureMenuPatch.build(config)
        val custom = EnvironmentalTemperatureMenuPatch.build(config, menuLabel = "Temp")
        val heatTiles = listOf(0x21, 0x31, 0x0E, 0x1E, 0x0A, 0x1A, 0x2C, 0x11) + List(42) { 0x0F }
        val tempTiles = listOf(0x2C, 0x11, 0x0E, 0x1E, 0x26, 0x36, 0x0D, 0x38) + List(42) { 0x0F }
        val code = default.writes.last()
        val labelOffset = code.bytes.windowed(heatTiles.size).indexOf(heatTiles)

        assertTrue(labelOffset >= 0, "The default menu must contain the HEAT row")
        val expectedCode = code.bytes.toMutableList().apply {
            tempTiles.forEachIndexed { index, tile -> this[labelOffset + index] = tile }
        }
        assertEquals(default.writes.dropLast(1) + code.copy(bytes = expectedCode), custom.writes)
        assertEquals(default.writes, EnvironmentalTemperatureMenuPatch.build(config, menuLabel = " ").writes)
        assertTrue(EnvironmentalTemperatureMenuPatch.isValidMenuLabel("Temperature"))
        assertTrue(EnvironmentalTemperatureMenuPatch.isValidMenuLabel("Ambient Heat"))
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            EnvironmentalTemperatureMenuPatch.build(config, menuLabel = "Heat Settings")
        }
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            EnvironmentalTemperatureMenuPatch.build(config, menuLabel = "Heat!")
        }
    }

    @Test
    fun `temperature menu installs checked hooks persistence and runtime tables`() {
        val config = mapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 3,
        )
        val installation = EnvironmentalTemperatureMenuPatch.build(config)
        val runtime = EnvironmentalDamagePatch.temperatureRuntime(
            installation.tableSnesByHazard,
            installation.temperatureIndexRoutineSnes,
        )
        val damageWrites = EnvironmentalDamagePatch.perAreaCheckedWrites(
            config = config,
            temperatureRuntime = runtime,
        )
        val heatWrites = EnvironmentalDamagePatch.perAreaHeatCheckedWrites(
            heatedRegionIndexes = emptySet(),
            temperatureRuntime = runtime,
        )

        assertEquals(
            EnvironmentalTemperatureMenuPatch.DEFAULT_PRESET_INDEX,
            EnvironmentalTemperatureMenuPatch.validatedPresetIndex(0, 0),
            "An old zero-filled save must migrate to HOT rather than ZERO",
        )
        assertEquals(
            EnvironmentalTemperatureMenuPatch.DEFAULT_PRESET_INDEX,
            EnvironmentalTemperatureMenuPatch.validatedPresetIndex(
                EnvironmentalTemperatureMenuPatch.MAGIC_VALUE,
                99,
            ),
        )
        assertTrue(!EnvironmentalTemperatureMenuPatch.addsRegionalHeat(
            EnvironmentalTemperatureMenuPatch.MAGIC_VALUE,
            EnvironmentalTemperatureMenuPatch.Preset.VANILLA.ordinal,
        ))
        assertTrue(EnvironmentalTemperatureMenuPatch.addsRegionalHeat(
            EnvironmentalTemperatureMenuPatch.MAGIC_VALUE,
            EnvironmentalTemperatureMenuPatch.Preset.WARM.ordinal,
        ))
        assertEquals(6 + EnvironmentalTemperatureMenuPatch.OPTIONS_CURSOR_SPACING_WRITES.size, installation.writes.size)
        assertTrue(installation.payloadSize <=
            EnvironmentalTemperatureMenuPatch.CODE_END_EXCLUSIVE_PC - EnvironmentalTemperatureMenuPatch.CODE_PC)
        assertEquals(listOf(0x5C), installation.writes[0].bytes.take(1), "Options handler uses a checked JML")
        assertEquals(listOf(0x5C), installation.writes[1].bytes.take(1), "Display hook uses a checked JML")
        assertEquals(
            listOf(0x22),
            installation.writes[2].bytes.take(1),
            "New-game initialization preserves the original loop registers through a checked JSL",
        )
        assertEquals(
            listOf(0x22),
            installation.writes[3].bytes.take(1),
            "File-select temperature labels use a checked JSL",
        )
        assertEquals(EnvironmentalDamagePatch.PER_AREA_TABLES_PC, installation.writes[4].pcOffset)
        assertEquals(
            EnvironmentalTemperatureMenuPatch.PRESETS.size * EnvironmentalDamagePatch.RATE_REGIONS.size * 4 *
                EnvironmentalDamagePatch.FIELDS.size,
            installation.tablePayloadSize,
        )
        val payload = installation.writes.last().bytes
        val next = temperatureCycleTables(installation).second
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 0), next, "The in-game order is WARM through HELL, then NO HEAT and VANILLA")
        assertTrue(payload.windowed(18).any {
            it == listOf(
                0xA2, 0x00, 0x00,
                0xA9, EnvironmentalTemperatureMenuPatch.DEFAULT_PRESET_INDEX, 0x00, 0x8D, 0xEC, 0x09,
                0xA9, 0x4D, 0x54, 0x8D, 0xEE, 0x09,
                0xA9, 0x00, 0x00,
            )
        }, "New games must initialize HOT with the version magic and restore the native zero accumulator")
        assertTrue(payload.windowed(7).any {
            it == listOf(0xAD, 0x52, 0x09, 0x22, 0x00, 0x80, 0x81)
        }, "Changing the preset must immediately save the selected slot with the native checksum routine")
        assertTrue(payload.windowed(14).any {
            it == listOf(
                0x7F, 0x20, 0x6A, 0x20, 0x77, 0x20, 0x72, 0x20,
                0x75, 0x20, 0x75, 0x20, 0x6A, 0x20,
            )
        }, "The title-screen table must contain the full seven-character VANILLA label")
        assertTrue(payload.windowed(14).any {
            it == listOf(
                0x2D, 0x3E, 0x0A, 0x1A, 0x27, 0x37, 0x22, 0x11,
                0x25, 0x35, 0x25, 0x35, 0x0A, 0x1A,
            )
        }, "The options-screen VANILLA label must use the full-height uppercase V")
        assertTrue(payload.windowed(3).any {
            it == listOf(
                0xA2,
                EnvironmentalTemperatureMenuPatch.TEMPERATURE_ROW_TILEMAP_OFFSET and 0xFF,
                EnvironmentalTemperatureMenuPatch.TEMPERATURE_ROW_TILEMAP_OFFSET ushr 8 and 0xFF,
            )
        })
        assertTrue(payload.windowed(3).any {
            it == listOf(
                0xA2,
                EnvironmentalTemperatureMenuPatch.LANGUAGE_ROW_TILEMAP_OFFSET and 0xFF,
                EnvironmentalTemperatureMenuPatch.LANGUAGE_ROW_TILEMAP_OFFSET ushr 8 and 0xFF,
            )
        }, "LANGUAGE must move down to an evenly spaced row")
        assertTrue(payload.windowed(3).any {
            it == listOf(
                0xA2,
                EnvironmentalTemperatureMenuPatch.LANGUAGE_VALUE_TILEMAP_OFFSET and 0xFF,
                EnvironmentalTemperatureMenuPatch.LANGUAGE_VALUE_TILEMAP_OFFSET ushr 8 and 0xFF,
            )
        }, "The language value must render on the relocated LANGUAGE row")
        assertTrue(payload.windowed(3).any {
            it == listOf(
                0xA2,
                EnvironmentalTemperatureMenuPatch.CONTROLLER_ROW_TILEMAP_OFFSET and 0xFF,
                EnvironmentalTemperatureMenuPatch.CONTROLLER_ROW_TILEMAP_OFFSET ushr 8 and 0xFF,
            )
        })
        assertTrue(payload.windowed(3).any {
            it == listOf(
                0xA2,
                EnvironmentalTemperatureMenuPatch.SPECIAL_ROW_TILEMAP_OFFSET and 0xFF,
                EnvironmentalTemperatureMenuPatch.SPECIAL_ROW_TILEMAP_OFFSET ushr 8 and 0xFF,
            )
        })
        assertEquals(
            listOf(listOf(0x78, 0x00), listOf(0x98, 0x00), listOf(0xB8, 0x00)),
            EnvironmentalTemperatureMenuPatch.OPTIONS_CURSOR_SPACING_WRITES.map { it.bytes },
        )
        assertEquals(
            listOf(0x100, 0x100, 0x100),
            listOf(
                EnvironmentalTemperatureMenuPatch.LANGUAGE_ROW_TILEMAP_OFFSET -
                    EnvironmentalTemperatureMenuPatch.TEMPERATURE_ROW_TILEMAP_OFFSET,
                EnvironmentalTemperatureMenuPatch.CONTROLLER_ROW_TILEMAP_OFFSET -
                    EnvironmentalTemperatureMenuPatch.LANGUAGE_ROW_TILEMAP_OFFSET,
                EnvironmentalTemperatureMenuPatch.SPECIAL_ROW_TILEMAP_OFFSET -
                    EnvironmentalTemperatureMenuPatch.CONTROLLER_ROW_TILEMAP_OFFSET,
            ),
            "Every option label must begin four tilemap rows below the previous one",
        )
        assertEquals(
            0x1A,
            EnvironmentalTemperatureMenuPatch.TEMPERATURE_VALUE_TILEMAP_OFFSET -
                EnvironmentalTemperatureMenuPatch.TEMPERATURE_ROW_TILEMAP_OFFSET,
            "The temperature label and value must share a tilemap row",
        )
        assertEquals(
            0x1A,
            EnvironmentalTemperatureMenuPatch.LANGUAGE_VALUE_TILEMAP_OFFSET -
                EnvironmentalTemperatureMenuPatch.LANGUAGE_ROW_TILEMAP_OFFSET,
            "The language label and value must share a tilemap row",
        )
        assertEquals(List(installation.payloadSize) { 0xFF }, installation.writes.last().expectedBytes)
        assertTrue(damageWrites.take(3).all { it.bytes.take(1) == listOf(0x22) })
        assertTrue(
            heatWrites.last().bytes.windowed(7).any {
                it == listOf(
                    0x22,
                    installation.temperatureIndexRoutineSnes and 0xFF,
                    installation.temperatureIndexRoutineSnes ushr 8 and 0xFF,
                    installation.temperatureIndexRoutineSnes ushr 16 and 0xFF,
                    0xC9,
                    EnvironmentalTemperatureMenuPatch.FIRST_HEATED_PRESET_INDEX,
                    0x00,
                )
            },
            "ZERO and VANILLA must retain native heat scope; WARM+ may add regional heat",
        )
    }

    @Test
    fun `per-area payload installs three checked hooks and encodes area tables`() {
        val config = mutableMapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey("brinstar", EnvironmentalDamagePatch.HEAT_KEY) to 2,
            EnvironmentalDamagePatch.areaRateKey("green_brinstar", EnvironmentalDamagePatch.HEAT_KEY) to 45,
            EnvironmentalDamagePatch.areaRateKey("pink_brinstar", EnvironmentalDamagePatch.HEAT_KEY) to 46,
            EnvironmentalDamagePatch.areaRateKey("red_brinstar", EnvironmentalDamagePatch.HEAT_KEY) to 47,
            EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 60,
            EnvironmentalDamagePatch.areaRateKey("lower_norfair", EnvironmentalDamagePatch.HEAT_KEY) to 120,
            EnvironmentalDamagePatch.areaRateKey("kraid", EnvironmentalDamagePatch.HEAT_KEY) to 2,
            EnvironmentalDamagePatch.areaRateKey("maridia", EnvironmentalDamagePatch.LAVA_KEY) to 12,
            EnvironmentalDamagePatch.areaRateKey("tourian", EnvironmentalDamagePatch.ACID_KEY) to 0,
        )

        val writes = EnvironmentalDamagePatch.perAreaCheckedWrites(config)

        assertEquals(5, writes.size)
        fun jsl(address: Int) = listOf(0x22, address and 0xFF, address ushr 8 and 0xFF, address ushr 16 and 0xFF)
        assertEquals(jsl(EnvironmentalDamagePatch.PER_AREA_CODE_SNES), writes[0].bytes.take(4))
        assertEquals(jsl(EnvironmentalDamagePatch.PER_AREA_CODE_SNES + 0x1E), writes[1].bytes.take(4))
        assertEquals(jsl(EnvironmentalDamagePatch.PER_AREA_CODE_SNES + 0x3C), writes[2].bytes.take(4))
        assertTrue(writes.take(3).all { it.bytes.size == 19 && it.bytes.drop(4).all { byte -> byte == 0xEA } })
        val payload = writes.last()
        assertEquals(EnvironmentalDamagePatch.PER_AREA_CODE_PC, payload.pcOffset)
        assertTrue(payload.bytes.size < EnvironmentalDamagePatch.PER_AREA_HEAT_HELPER_PC - EnvironmentalDamagePatch.PER_AREA_CODE_PC)
        assertEquals(List(payload.bytes.size) { 0xFF }, payload.expectedBytes)
        val tables = writes.single { it.pcOffset == EnvironmentalDamagePatch.PER_AREA_TABLES_PC }
        assertEquals(
            EnvironmentalDamagePatch.RATE_REGIONS.size * 4 * EnvironmentalDamagePatch.FIELDS.size,
            tables.bytes.size,
        )

        val tableStart = 0
        val norfairHeat = tableStart + 2 * 4
        assertEquals(listOf(0x00, 0x00, 0x01, 0x00), tables.bytes.subList(norfairHeat, norfairHeat + 4))
        val lowerNorfairHeat = tableStart + EnvironmentalDamagePatch.LOWER_NORFAIR_REGION_INDEX * 4
        assertEquals(listOf(0x00, 0x00, 0x02, 0x00),
            tables.bytes.subList(lowerNorfairHeat, lowerNorfairHeat + 4))
        val kraidHeat = tableStart + EnvironmentalDamagePatch.KRAID_REGION_INDEX * 4
        assertEquals(listOf(0x89, 0x08, 0x00, 0x00), tables.bytes.subList(kraidHeat, kraidHeat + 4))
        val greenBrinstarHeat = tableStart + EnvironmentalDamagePatch.GREEN_BRINSTAR_REGION_INDEX * 4
        assertEquals(listOf(0x00, 0xC0, 0x00, 0x00),
            tables.bytes.subList(greenBrinstarHeat, greenBrinstarHeat + 4))
        val tableSize = EnvironmentalDamagePatch.RATE_REGIONS.size * 4
        val maridiaLava = tableStart + tableSize + 4 * 4
        assertEquals(listOf(0x33, 0x33, 0x00, 0x00), tables.bytes.subList(maridiaLava, maridiaLava + 4))
        val tourianAcid = tableStart + tableSize * 2 + 5 * 4
        assertEquals(listOf(0, 0, 0, 0), tables.bytes.subList(tourianAcid, tourianAcid + 4))
        assertEquals(39, EnvironmentalDamagePatch.AREA_RATE_FIELDS.map { it.key }.distinct().size)
        assertEquals(
            listOf("crateria", "brinstar", "green_brinstar", "pink_brinstar", "red_brinstar", "kraid", "norfair", "lower_norfair", "wrecked_ship", "maridia", "tourian", "ceres", "debug"),
            EnvironmentalDamagePatch.DISPLAY_RATE_REGIONS.map { it.key },
        )

        val exactFallback = EnvironmentalDamagePatch.perAreaCheckedWrites(
            config = mapOf(EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1),
            fallbackFixedRates = mapOf(
                EnvironmentalDamagePatch.HEAT_KEY to EnvironmentalDamagePatch.FixedRate(0x1234, 0x0002),
            ),
        ).single { it.pcOffset == EnvironmentalDamagePatch.PER_AREA_TABLES_PC }.bytes
        EnvironmentalDamagePatch.RATE_REGIONS.indices.forEach { areaIndex ->
            val at = tableStart + areaIndex * 4
            assertEquals(listOf(0x34, 0x12, 0x02, 0x00), exactFallback.subList(at, at + 4))
        }

        val independentLowerNorfair = EnvironmentalDamagePatch.perAreaCheckedWrites(
            config = mapOf(
                EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
                EnvironmentalDamagePatch.HEAT_KEY to 30,
                EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 60,
            ),
        ).single { it.pcOffset == EnvironmentalDamagePatch.PER_AREA_TABLES_PC }.bytes
        assertEquals(listOf(0x00, 0x80, 0x00, 0x00),
            independentLowerNorfair.subList(lowerNorfairHeat, lowerNorfairHeat + 4),
            "Lower Norfair inherits only the global heat rate, not Upper Norfair")
        assertEquals(30, EnvironmentalDamagePatch.resolvedAreaRate(
            config = mapOf(
                EnvironmentalDamagePatch.HEAT_KEY to 30,
                EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 60,
            ),
            area = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "lower_norfair" },
            hazard = EnvironmentalDamagePatch.FIELDS.single { it.key == EnvironmentalDamagePatch.HEAT_KEY },
        ))
        val greenBrinstar = EnvironmentalDamagePatch.RATE_REGIONS.single { it.key == "green_brinstar" }
        val heat = EnvironmentalDamagePatch.FIELDS.single { it.key == EnvironmentalDamagePatch.HEAT_KEY }
        assertEquals(3, EnvironmentalDamagePatch.resolvedAreaRate(
            config = mapOf(
                heat.key to 3,
                EnvironmentalDamagePatch.areaRateKey("brinstar", heat.key) to 7,
            ),
            area = greenBrinstar,
            hazard = heat,
        ), "Green Brinstar inherits the global rate, never Blue Brinstar")
        assertEquals(9, EnvironmentalDamagePatch.resolvedAreaRate(
            config = mapOf(
                EnvironmentalDamagePatch.areaRateKey("brinstar", heat.key) to 7,
                EnvironmentalDamagePatch.areaRateKey("green_brinstar", heat.key) to 9,
            ),
            area = greenBrinstar,
            hazard = heat,
        ))
        val legacyConfig = mapOf(
            heat.key to 3,
            EnvironmentalDamagePatch.areaRateKey("brinstar", heat.key) to 7,
        )
        val materialized = EnvironmentalDamagePatch.missingBrinstarAreaRates(legacyConfig)
        assertEquals(3, materialized[EnvironmentalDamagePatch.areaRateKey("green_brinstar", heat.key)])
        assertEquals(3, materialized[EnvironmentalDamagePatch.areaRateKey("pink_brinstar", heat.key)])
        assertEquals(3, materialized[EnvironmentalDamagePatch.areaRateKey("red_brinstar", heat.key)])
        assertEquals(
            3,
            EnvironmentalDamagePatch.resolvedAreaRate(
                config = legacyConfig + materialized +
                    (EnvironmentalDamagePatch.areaRateKey("brinstar", heat.key) to 11),
                area = greenBrinstar,
                hazard = heat,
            ),
            "Materializing the legacy display before editing Blue keeps Green independent",
        )
        assertEquals(
            setOf(0, 1, 2, 4, 8, 9, 10, 11, 12),
            EnvironmentalDamagePatch.heatedRateRegionIndexes(mapOf(
                EnvironmentalDamagePatch.HEAT_KEY to 0,
                EnvironmentalDamagePatch.areaRateKey("crateria", EnvironmentalDamagePatch.HEAT_KEY) to 1,
                EnvironmentalDamagePatch.areaRateKey("brinstar", EnvironmentalDamagePatch.HEAT_KEY) to 2,
                EnvironmentalDamagePatch.areaRateKey("green_brinstar", EnvironmentalDamagePatch.HEAT_KEY) to 2,
                EnvironmentalDamagePatch.areaRateKey("pink_brinstar", EnvironmentalDamagePatch.HEAT_KEY) to 3,
                EnvironmentalDamagePatch.areaRateKey("red_brinstar", EnvironmentalDamagePatch.HEAT_KEY) to 4,
                EnvironmentalDamagePatch.areaRateKey("kraid", EnvironmentalDamagePatch.HEAT_KEY) to 2,
                EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 3,
                EnvironmentalDamagePatch.areaRateKey("lower_norfair", EnvironmentalDamagePatch.HEAT_KEY) to 6,
                EnvironmentalDamagePatch.areaRateKey("maridia", EnvironmentalDamagePatch.HEAT_KEY) to 5,
                EnvironmentalDamagePatch.areaRateKey("tourian", EnvironmentalDamagePatch.HEAT_KEY) to 0,
            )),
            "Every positive regional heat rate must install room-wide heat independently",
        )
    }

    @Test
    fun `per-area region lookup separates all Brinstar Kraid and Lower Norfair room clusters`() {
        (listOf(0x00, 0x0D, 0x11) + (0x02..0x07) + (0x12..0x14) + (0x1E..0x1F)).forEach { roomIndex ->
            assertEquals(
                EnvironmentalDamagePatch.GREEN_BRINSTAR_REGION_INDEX,
                EnvironmentalDamagePatch.rateRegionIndex(EnvironmentalDamagePatch.BRINSTAR_AREA_INDEX, roomIndex),
                "Brinstar room ${roomIndex.toString(16)} belongs to Green Brinstar",
            )
        }
        (listOf(0x01) + (0x08..0x0C) + (0x15..0x17) + (0x19..0x1B)).forEach { roomIndex ->
            assertEquals(
                EnvironmentalDamagePatch.PINK_BRINSTAR_REGION_INDEX,
                EnvironmentalDamagePatch.rateRegionIndex(EnvironmentalDamagePatch.BRINSTAR_AREA_INDEX, roomIndex),
                "Brinstar room ${roomIndex.toString(16)} belongs to Pink Brinstar",
            )
        }
        ((0x20..0x29) + listOf(0x31, 0x37)).forEach { roomIndex ->
            assertEquals(
                EnvironmentalDamagePatch.RED_BRINSTAR_REGION_INDEX,
                EnvironmentalDamagePatch.rateRegionIndex(EnvironmentalDamagePatch.BRINSTAR_AREA_INDEX, roomIndex),
                "Brinstar room ${roomIndex.toString(16)} belongs to Red Brinstar",
            )
        }
        (0x2A..0x2F).plus(0x32).plus(0x34..0x36).forEach { roomIndex ->
            assertEquals(
                EnvironmentalDamagePatch.KRAID_REGION_INDEX,
                EnvironmentalDamagePatch.rateRegionIndex(EnvironmentalDamagePatch.BRINSTAR_AREA_INDEX, roomIndex),
                "Brinstar room ${roomIndex.toString(16)} belongs to Kraid's Lair",
            )
        }
        listOf(0x0E, 0x0F, 0x10, 0x18, 0x1C, 0x1D, 0x30, 0x33, 0x38).forEach { roomIndex ->
            assertEquals(
                EnvironmentalDamagePatch.BRINSTAR_AREA_INDEX,
                EnvironmentalDamagePatch.rateRegionIndex(EnvironmentalDamagePatch.BRINSTAR_AREA_INDEX, roomIndex),
                "Brinstar room ${roomIndex.toString(16)} stays on the stable Blue row",
            )
        }
        assertEquals(EnvironmentalDamagePatch.NORFAIR_AREA_INDEX,
            EnvironmentalDamagePatch.rateRegionIndex(2, 0x25), "Lava Dive remains Upper Norfair")
        assertEquals(EnvironmentalDamagePatch.LOWER_NORFAIR_REGION_INDEX,
            EnvironmentalDamagePatch.rateRegionIndex(2, 0x26), "Lower Norfair elevator starts the split")
        assertEquals(EnvironmentalDamagePatch.NORFAIR_AREA_INDEX,
            EnvironmentalDamagePatch.rateRegionIndex(2, 0x27))
        assertEquals(EnvironmentalDamagePatch.NORFAIR_AREA_INDEX,
            EnvironmentalDamagePatch.rateRegionIndex(2, 0x33))
        assertEquals(EnvironmentalDamagePatch.LOWER_NORFAIR_REGION_INDEX,
            EnvironmentalDamagePatch.rateRegionIndex(2, 0x34))
        assertEquals(EnvironmentalDamagePatch.LOWER_NORFAIR_REGION_INDEX,
            EnvironmentalDamagePatch.rateRegionIndex(2, 0x4C))
        assertEquals(4, EnvironmentalDamagePatch.rateRegionIndex(4, 0x40))
        assertEquals(0, EnvironmentalDamagePatch.rateRegionIndex(8, 0x40))
    }

    @Test
    fun `per-area heat helper selects configured regions and skips Tourian safety ranges`() {
        val writes = EnvironmentalDamagePatch.perAreaHeatCheckedWrites(setOf(5))
        val helper = writes.last()

        assertEquals(EnvironmentalDamagePatch.TOURIAN_AREA_INDEX,
            EnvironmentalDamagePatch.AREAS.single { it.key == "tourian" }.index)
        assertEquals(EnvironmentalDamagePatch.NATIVE_ROOM_LOAD_HOOKS.map { it.pcOffset },
            writes.take(2).map { it.pcOffset })
        assertEquals(60, helper.bytes.size)
        assertEquals(listOf(0x22, 0x82, 0xAB, 0x89), helper.bytes.take(4),
            "The native FX loader must run before any filtering")
        assertEquals(
            listOf(
                0x20, 0x1A, 0xFE, 0xC9, 0x05, 0x00, 0xF0, 0x02, 0x80, 0x23,
                0xAD, 0x9D, 0x07, 0xC9, 0x07, 0x00, 0x90, 0x05,
                0xC9, 0x0D, 0x00, 0x90, 0x16,
            ),
            helper.bytes.subList(10, 33),
            "The shared region classifier must select Tourian and bypass heat only in rooms 07-0C",
        )
        assertEquals(20, 18 + helper.bytes[17].toByte(), "Tourian reaches its safety checks")
        assertEquals(55, 20 + helper.bytes[19].toByte(), "Unconfigured regions return without heat")
        assertEquals(33, 28 + helper.bytes[27].toByte(), "Early Tourian reaches the scan")
        val unsafeTourianBranchTarget = 33 + helper.bytes[32].toByte()
        assertEquals(55, unsafeTourianBranchTarget)
        assertEquals(listOf(0x7A, 0xFA, 0x68, 0x28, 0x6B), helper.bytes.drop(unsafeTourianBranchTarget),
            "Unsafe Tourian rooms must only restore native state and return")
        assertEquals(listOf(0x22, 0xE9, 0xC4, 0x8D), helper.bytes.subList(51, 55),
            "Safe Tourian and escape rooms may reach the native heat-object spawn")
        assertEquals(List(helper.bytes.size) { 0xFF }, helper.expectedBytes)

        (0x07..0x0C).forEach { room ->
            assertTrue(EnvironmentalDamagePatch.isTourianHeatExcluded(5, room))
        }
        assertTrue(!EnvironmentalDamagePatch.isTourianHeatExcluded(5, 0x06), "Dust Torizo remains heated")
        assertTrue(!EnvironmentalDamagePatch.isTourianHeatExcluded(5, 0x0D), "Lower Tourian save remains heated")
        (0x0E..0x11).forEach { room ->
            assertTrue(!EnvironmentalDamagePatch.isTourianHeatExcluded(5, room), "Escape room $room remains heated")
            assertTrue(EnvironmentalDamagePatch.isTourianHeatExcluded(
                areaIndex = 5,
                roomIndex = room,
                noHeatDuringEscape = true,
            ), "Escape room $room obeys the optional escape exclusion")
        }
        assertTrue(!EnvironmentalDamagePatch.isTourianHeatExcluded(4, 0x08), "The exclusions are Tourian-only")

        val fullyHeated = EnvironmentalDamagePatch.perAreaHeatCheckedWrites(
            heatedRegionIndexes = setOf(5),
            noHeatBabyToMotherBrain = false,
            noHeatDuringEscape = false,
        ).last().bytes
        assertTrue(fullyHeated.size < helper.bytes.size)
        assertEquals(listOf(0x20, 0x1A, 0xFE, 0xC9, 0x05, 0x00), fullyHeated.subList(10, 16))

        val regional = EnvironmentalDamagePatch.perAreaHeatCheckedWrites(setOf(0, 1, 2, 4, 5, 8)).last().bytes
        listOf(0, 1, 2, 4, 5, 8).forEachIndexed { selection, regionIndex ->
            val compareAt = 13 + selection * 5
            assertEquals(listOf(0xC9, regionIndex, 0x00), regional.subList(compareAt, compareAt + 3))
        }
    }

    @Test
    fun `Baby Metroid Heat leaves Mother Brain and optional escape exclusions in place`() {
        val patch = EnvironmentalDamagePatch
        assertFalse(patch.tourianBabyMetroidHeat(emptyMap()))
        assertTrue(patch.tourianBabyMetroidHeat(mapOf(patch.TOURIAN_BABY_METROID_HEAT_KEY to 1)))

        val rooms = 0x06..0x12
        for (legacyExclusion in listOf(false, true)) {
            val excluded = rooms.filter { room ->
                patch.isTourianHeatExcluded(
                    areaIndex = patch.TOURIAN_AREA_INDEX,
                    roomIndex = room,
                    noHeatBabyToMotherBrain = legacyExclusion,
                    babyMetroidHeat = true,
                )
            }
            assertEquals(listOf(0x0A), excluded)
        }
        val excludedDuringEscape = rooms.filter { room ->
            patch.isTourianHeatExcluded(
                areaIndex = patch.TOURIAN_AREA_INDEX,
                roomIndex = room,
                noHeatDuringEscape = true,
                babyMetroidHeat = true,
            )
        }
        assertEquals(listOf(0x0A, 0x0E, 0x0F, 0x10, 0x11), excludedDuringEscape)
        assertFalse(patch.isTourianHeatExcluded(4, 0x0A, babyMetroidHeat = true))

        val helper = patch.perAreaHeatCheckedWrites(setOf(5), babyMetroidHeat = true).last().bytes
        assertEquals(listOf(0xAD, 0x9D, 0x07, 0xC9, 0x0A, 0x00, 0xF0), helper.subList(20, 27))
        val branchTarget = 28 + helper[27].toByte()
        assertEquals(listOf(0x7A, 0xFA, 0x68, 0x28, 0x6B), helper.drop(branchTarget))
    }

    @Test
    fun `editor reads all three vanilla rates from ROM`() {
        val parser = TestRomHelper.loadRomParser() ?: return

        val rates = readEnvironmentalDamageRomRates(parser)

        assertEquals(15, rates[EnvironmentalDamagePatch.HEAT_KEY])
        assertEquals(30, rates[EnvironmentalDamagePatch.LAVA_KEY])
        assertEquals(90, rates[EnvironmentalDamagePatch.ACID_KEY])
        assertEquals(rates, readEnvironmentalDamageRomRates(RomParser(ByteArray(512) { 0x5A } + parser.getRomData())))
    }

    @Test
    fun `ROM environmental export preserves copier header and targets header adjusted pairs`() {
        val original = TestRomHelper.requireRomBytes()
        val header = ByteArray(512) { 0x5A }
        val input = File(tempDir, "headered-hazards.smc").apply { writeBytes(header + original) }
        val project = SmEditProject(input.path).apply { patches.add(ENVIRONMENTAL_DAMAGE_PATCH.copy(enabled = true,
            configData = mutableMapOf(EnvironmentalDamagePatch.LAVA_KEY to 40))) }
        val result = kotlin.test.assertNotNull(RomExporter(project, RomParser(header + original)).build())
        kotlin.test.assertContentEquals(header, result.resultRom.copyOfRange(0, 512))
        val fixed = EnvironmentalDamagePatch.encodeEnergyPerSecond(40)
        assertEquals(fixed.lowWord, result.resultRom.readWord(512 + 0x81E8B))
        assertEquals(fixed.highWord, result.resultRom.readWord(512 + 0x81E8D))
        kotlin.test.assertContentEquals(original, input.readBytes().copyOfRange(512, input.length().toInt()))
    }

    @Test
    fun `desktop export writes configured environmental rates`() {
        val original = TestRomHelper.loadRomBytes()
        assumeTrue(original != null, "Test ROM not found")
        val input = File(tempDir, "environmental-damage.smc")
        input.writeBytes(original!!)
        val project = SmEditProject(romPath = input.absolutePath).also { project ->
            project.patches.add(
                ENVIRONMENTAL_DAMAGE_PATCH.copy(
                    enabled = true,
                    configData = mutableMapOf(
                        EnvironmentalDamagePatch.HEAT_KEY to 0,
                        EnvironmentalDamagePatch.LAVA_KEY to 45,
                        EnvironmentalDamagePatch.ACID_KEY to 120,
                        EnvironmentalDamagePatch.LEGACY_ALL_ROOMS_HEATED_KEY to 1,
                    ),
                )
            )
        }

        val outputPath = RomExporter(project, RomParser(original)).export()

        assertNotNull(outputPath)
        val exported = File(outputPath!!).readBytes()
        val heat = EnvironmentalDamagePatch.FIELDS.first { it.key == EnvironmentalDamagePatch.HEAT_KEY }
        val lava = EnvironmentalDamagePatch.FIELDS.first { it.key == EnvironmentalDamagePatch.LAVA_KEY }
        val acid = EnvironmentalDamagePatch.FIELDS.first { it.key == EnvironmentalDamagePatch.ACID_KEY }
        assertEquals(0x0000, exported.readWord(heat.lowWordPc))
        assertEquals(0x0000, exported.readWord(heat.highWordPc))
        assertEquals(0xC000, exported.readWord(lava.lowWordPc))
        assertEquals(0x0000, exported.readWord(lava.highWordPc))
        assertEquals(0x0000, exported.readWord(acid.lowWordPc))
        assertEquals(0x0002, exported.readWord(acid.highWordPc))
        EnvironmentalDamagePatch.NATIVE_ROOM_LOAD_HOOKS.forEach { hook ->
            assertEquals(hook.expectedBytes,
                exported.copyOfRange(hook.pcOffset, hook.pcOffset + hook.expectedBytes.size)
                    .map { it.toInt() and 0xFF }, "Global scalar rates must not create room-wide heat")
        }
    }

    @Test
    fun `desktop export installs per-area damage tables without replacing suit checks`() {
        val original = TestRomHelper.loadRomBytes()
        assumeTrue(original != null, "Test ROM not found")
        val input = File(tempDir, "environmental-damage-areas.smc").apply { writeBytes(original!!) }
        val config = mutableMapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 60,
        )
        val project = SmEditProject(input.absolutePath).apply {
            patches += ENVIRONMENTAL_DAMAGE_PATCH.copy(enabled = true, configData = config)
            patches += SmPatch(
                id = "test_enable_moonwalk",
                name = "Enable Moonwalk",
                enabled = true,
                writes = mutableListOf(
                    PatchWrite(
                        offset = 0x00B35D,
                        bytes = listOf(0x9C, 0xEA, 0x09, 0xA9, 0x01, 0x00, 0x8D, 0xE4, 0x09),
                    ),
                ),
            )
        }

        val built = kotlin.test.assertNotNull(RomExporter(project, RomParser(original!!)).build()).resultRom
        val expected = EnvironmentalDamagePatch.perAreaCheckedWrites(config)
        val expectedHeat = EnvironmentalDamagePatch.perAreaHeatCheckedWrites(
            EnvironmentalDamagePatch.heatedRateRegionIndexes(config),
        )

        (expected + expectedHeat).forEach { write ->
            assertEquals(
                write.bytes,
                built.copyOfRange(write.pcOffset, write.pcOffset + write.bytes.size).map { it.toInt() and 0xFF },
            )
        }
        assertEquals(0x21, built[0x06E37D].toInt() and 0xFF, "The native Varia/Gravity heat check remains outside the hook")
    }

    @Test
    fun `desktop export installs the managed temperature menu without ASM conversion`() {
        val original = TestRomHelper.loadRomBytes()
        assumeTrue(original != null, "Test ROM not found")
        val input = File(tempDir, "environmental-temperature-menu.smc").apply { writeBytes(original!!) }
        val config = mutableMapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY to 1,
            EnvironmentalDamagePatch.TOURIAN_BABY_METROID_HEAT_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey("crateria", EnvironmentalDamagePatch.HEAT_KEY) to 1,
            EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 3,
            EnvironmentalDamagePatch.areaRateKey("lower_norfair", EnvironmentalDamagePatch.LAVA_KEY) to 60,
        )
        val project = SmEditProject(input.absolutePath).apply {
            patches += ENVIRONMENTAL_DAMAGE_PATCH.copy(enabled = true, configData = config)
            patches += SmPatch(
                id = "test_enable_moonwalk_with_temperature",
                name = "Enable Moonwalk",
                enabled = true,
                writes = mutableListOf(
                    PatchWrite(
                        offset = 0x00B35D,
                        bytes = listOf(0x9C, 0xEA, 0x09, 0xA9, 0x01, 0x00, 0x8D, 0xE4, 0x09),
                    ),
                ),
            )
        }
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(tempDir, "environmental-temperature-menu.smedit"), project)
        }
        val environmentalPatch = project.patches.single { it.configType == EnvironmentalDamagePatch.CONFIG_TYPE }
        editor.setEnvironmentalTemperatureMenuLabel(environmentalPatch, "Temp")
        val presets = mapOf(
            "WARMER" to TemperaturePresetSetting(enabled = false),
            "HOT" to TemperaturePresetSetting(label = "BLAZE"),
        )
        assertTrue(editor.setEnvironmentalTemperaturePreset(environmentalPatch, EnvironmentalTemperatureMenuPatch.Preset.WARMER, presets.getValue("WARMER")))
        assertTrue(editor.setEnvironmentalTemperaturePreset(environmentalPatch, EnvironmentalTemperatureMenuPatch.Preset.HOT, presets.getValue("HOT")))
        val presetOrder = EnvironmentalTemperatureMenuPatch.menuOrder(listOf("HELL", "WARMER", "ZERO"))
        editor.setEnvironmentalTemperaturePresetOrder(environmentalPatch, presetOrder)
        editor.setEnvironmentalTemperatureDefaultPreset(environmentalPatch, EnvironmentalTemperatureMenuPatch.Preset.HELL)
        assertTrue(editor.dirty)
        val savedProject = SmEditProjectFormat.encode(project)
        val reopened = SmEditProjectFormat.decode(savedProject)
        val reopenedPatch = reopened.patches.single { it.id == environmentalPatch.id }
        assertEquals("TEMP", reopenedPatch.temperatureMenuLabel)
        assertEquals(presets, reopenedPatch.temperaturePresets)
        assertEquals(presetOrder.map { it.name }, reopenedPatch.temperaturePresetOrder)
        assertEquals("HELL", reopenedPatch.temperatureDefaultPreset)

        val built = kotlin.test.assertNotNull(RomExporter(reopened, RomParser(original!!)).build()).resultRom
        val installation = EnvironmentalTemperatureMenuPatch.build(
            config, menuLabel = "TEMP", presetSettings = presets,
            presetOrder = presetOrder.map { it.name }, defaultPreset = "HELL",
        )
        val (previous, next) = temperatureCycleTables(installation)
        assertEquals(0, next[7], "HELL goes to NO HEAT when WARMER is hidden")
        assertEquals(7, previous[0], "NO HEAT goes back to HELL")
        val defaultsOffset = installation.newGameDefaultsSnes - EnvironmentalTemperatureMenuPatch.CODE_SNES
        assertEquals(listOf(0xA9, 7, 0), installation.writes.last().bytes.subList(defaultsOffset + 3, defaultsOffset + 6))
        val heatWrites = EnvironmentalDamagePatch.perAreaHeatCheckedWrites(
            heatedRegionIndexes = EnvironmentalDamagePatch.heatedRateRegionIndexes(config),
            temperatureRuntime = EnvironmentalDamagePatch.temperatureRuntime(
                installation.tableSnesByHazard, installation.temperatureIndexRoutineSnes,
            ),
            babyMetroidHeat = true,
        )

        (installation.writes + heatWrites).forEach { write ->
            assertEquals(
                write.bytes,
                built.copyOfRange(write.pcOffset, write.pcOffset + write.bytes.size)
                    .map { it.toInt() and 0xFF },
            )
        }
        assertEquals(
            listOf(0x22),
            built.copyOfRange(
                EnvironmentalDamagePatch.NATIVE_DAMAGE_HOOKS.first().pcOffset,
                EnvironmentalDamagePatch.NATIVE_DAMAGE_HOOKS.first().pcOffset + 1,
            ).map { it.toInt() and 0xFF },
            "The generated menu drives the existing managed per-area damage hook",
        )
        assertEquals(
            listOf(0x9C, 0xEA, 0x09, 0xA9, 0x01, 0x00, 0x8D, 0xE4, 0x09),
            built.copyOfRange(0x00B35D, 0x00B366).map { it.toInt() and 0xFF },
            "Temperature defaults must compose with the bundled Enable Moonwalk new-save patch",
        )
        val header = ByteArray(512) { 0x5A }
        val headeredInput = File(tempDir, "environmental-temperature-menu-headered.smc")
            .apply { writeBytes(header + original) }
        val headeredProject = SmEditProjectFormat.decode(savedProject).copy(romPath = headeredInput.absolutePath)
        val headeredBuilt = kotlin.test.assertNotNull(
            RomExporter(headeredProject, RomParser(header + original)).build(),
        ).resultRom
        kotlin.test.assertContentEquals(header, headeredBuilt.copyOfRange(0, 512))
        assertTrue(built.contentEquals(headeredBuilt.copyOfRange(512, headeredBuilt.size)),
            "The headered ROM body must match the headerless export")
        kotlin.test.assertContentEquals(
            original,
            input.readBytes(),
            "Export must not convert or overwrite the project source ROM",
        )
    }

    private fun temperatureCycleTables(installation: EnvironmentalTemperatureMenuPatch.Installation): Pair<List<Int>, List<Int>> {
        val code = installation.writes.last().bytes
        val routine = installation.temperatureIndexRoutineSnes
        val prefix = listOf(0x22, routine and 0xFF, routine ushr 8 and 0xFF, routine ushr 16, 0x0A, 0xAA, 0xBF)
        val tables = code.windowed(prefix.size + 3).filter { it.take(prefix.size) == prefix }.map { instruction ->
            val (lo, hi, bank) = instruction.takeLast(3)
            val start = (lo or (hi shl 8) or (bank shl 16)) - EnvironmentalTemperatureMenuPatch.CODE_SNES
            List(8) { index -> code[start + index * 2] }
        }
        assertEquals(2, tables.size)
        return tables[0] to tables[1]
    }

    private fun ByteArray.readWord(offset: Int): Int =
        (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)
}
