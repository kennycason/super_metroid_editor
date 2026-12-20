package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.BEAM_COLLECTED
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.EVENT_SET
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.MORPH_BALL_COLLECTED
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.POWER_BOMBS_COLLECTED
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.WRAM_EQUALS
import com.supermetroid.editor.data.WramComparison
import com.supermetroid.editor.data.WramReadWidth
import com.supermetroid.editor.rom.projectRoomStateCondition
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class RoomStateNumberInputTest {
    @Test
    fun `HEX and BIN prefixes are automatic while replacing digits and pasting literals`() = runBlocking<Unit> {
        val changes = mutableListOf<Int>()
        withHeadlessComposeScene(Constraints.fixed(320, 120), content = {
            MaterialTheme {
                var value by remember { mutableStateOf(11) }
                EditableNumberField("Byte", value, 0..255) {
                    value = it
                    changes += it
                }
            }
        }) { scene, render ->
            scene.clickRadix("Byte HEX"); render()
            assertEquals("\$0B", scene.numberText("Byte"))
            assertTrue(changes.isEmpty())
            selectComposeText(TextRange(0), render) { scene.described("Byte") }
            suspend fun insert(digits: String) {
                assertTrue(scene.described("Byte").config[SemanticsActions.InsertTextAtCursor].action!!.invoke(AnnotatedString(digits)))
                render()
            }
            scene.setNumber("Byte", ""); render()
            assertEquals("$", scene.numberText("Byte"))
            scene.clickRadix("Byte BIN"); render()
            assertEquals("%", scene.numberText("Byte"))
            scene.clickRadix("Byte HEX"); render()
            assertEquals("$", scene.numberText("Byte"))
            insert("F")
            assertEquals("\$F", scene.numberText("Byte"))
            insert("F")
            assertEquals("\$FF", scene.numberText("Byte"))
            assertEquals(listOf(15, 255), changes)

            scene.clickRadix("Byte BIN"); render()
            assertEquals("%11111111", scene.numberText("Byte"))
            scene.setNumber("Byte", ""); render()
            assertEquals("%", scene.numberText("Byte"))
            insert("1")
            insert("0")
            assertEquals("%10", scene.numberText("Byte"))
            insert("2")
            assertTrue(scene.hasText("Enter a number from %0 to %11111111."))
            assertEquals(listOf(15, 255, 1, 2), changes)
            for (literal in listOf("%101", "0b101", "\$05", "0x05")) {
                scene.setNumber("Byte", literal); render()
                assertEquals(literal, scene.numberText("Byte"))
            }
            scene.clickRadix("Byte DEC"); render()
            assertEquals("5", scene.numberText("Byte"))
            assertEquals(listOf(15, 255, 1, 2, 5), changes)
        }
    }

    @Test
    fun `padded hex words keep their B digit and pasted binary literals still override HEX`() = runBlocking<Unit> {
        val changes = mutableListOf<Int>()
        withHeadlessComposeScene(Constraints.fixed(500, 120), content = {
            MaterialTheme { EditableHexRow("Word", 0x0B10, byteCount = 2) { changes += it } }
        }) { scene, render ->
            scene.button("\$0B10").click(); render()
            scene.clickRadix("Word DEC"); render()
            assertEquals(0x0B10.toString(), scene.numberText("Word"))
            scene.clickRadix("Word HEX"); render()
            fun field() = scene.described("Word")
            assertTrue(field().config[SemanticsActions.SetSelection].action!!.invoke(3, 4, true)); render()
            assertTrue(field().config[SemanticsActions.InsertTextAtCursor].action!!.invoke(AnnotatedString("1"))); render()
            assertEquals("\$0B11", scene.numberText("Word"))
            assertTrue(field().config[SemanticsActions.SetSelection].action!!.invoke(0, 4, true)); render()
            assertTrue(field().config[SemanticsActions.InsertTextAtCursor].action!!.invoke(AnnotatedString("0B1010"))); render()
            assertEquals("0B1010", scene.numberText("Word"))
            assertTrue(changes.isEmpty())
            scene.button("OK").click(); render()
            assertEquals(listOf(10), changes)
        }
    }

    @Test
    fun `signed digits keep the sign before the automatic prefix until OK`() = runBlocking<Unit> {
        val changes = mutableListOf<Int>()
        withHeadlessComposeScene(Constraints.fixed(500, 120), content = {
            MaterialTheme { EditableIntRow("Offset", 0, -128, 127) { changes += it } }
        }) { scene, render ->
            scene.clickRadix("Offset HEX"); render()
            scene.button("\$00").click(); render()
            scene.setNumber("Offset", "-1f"); render()
            assertEquals("-\$1f", scene.numberText("Offset"))
            scene.clickRadix("Offset BIN"); render()
            assertEquals("-%11111", scene.numberText("Offset"))
            scene.setNumber("Offset", "-10"); render()
            assertEquals("-%10", scene.numberText("Offset"))
            assertTrue(changes.isEmpty())
            scene.button("OK").click(); render()
            assertEquals(listOf(-2), changes)
        }
    }

    @Test
    fun `shared property row converts an edited draft without committing it`() = runBlocking {
        val changes = mutableListOf<Int>()
        withHeadlessComposeScene(Constraints.fixed(500, 120), content = {
            MaterialTheme {
                var value by remember { mutableStateOf(20) }
                EditableIntRow("Amount", value, 0, 255) {
                    value = it
                    changes += it
                }
            }
        }) { scene, render ->
            scene.button("20").click()
            render()
            scene.setNumber("Amount", "\$7f")
            render()
            scene.clickRadix("Amount HEX")
            render()
            assertEquals("\$7F", scene.numberText("Amount"))
            scene.clickRadix("Amount BIN")
            render()
            assertEquals("%1111111", scene.numberText("Amount"))
            assertTrue(changes.isEmpty())
            scene.button("OK").click()
            render()
            assertEquals(listOf(127), changes)
            scene.clickRadix("Amount DEC")
            render()
            assertTrue(scene.hasText("127"))
            assertEquals(listOf(127), changes)
        }
    }

    @Test
    fun `grey door event ID updates its name and preview before Apply`() = runBlocking {
        var applied: ProjectRoomStateCondition? = null
        withHeadlessComposeScene(Constraints(maxWidth = 850, maxHeight = 750), content = {
            MaterialTheme {
                ConditionBuilderDialog(projectRoomStateCondition(EVENT_SET, 0), 0, emptyList(), emptyList(),
                    onDismiss = {}, forGreyDoor = true, onApply = { applied = it })
            }
        }) { scene, render ->
            assertTrue(scene.hasText("Preview: Zebes is awake"))
            scene.setNumber("Event ID", "20")
            render()
            assertTrue(scene.hasText("Event \$14"))
            assertTrue(scene.hasText("Preview: Event \$14 set"))
            assertFalse(scene.hasText("Zebes is awake"))

            scene.setNumber("Event ID", "\$01")
            render()
            assertTrue(scene.hasText("Giant metroid ate sidehopper"))
            scene.setNumber("Event ID", "0x14")
            render()
            assertTrue(scene.hasText("Preview: Event \$14 set"))

            scene.clickRadix("Event ID HEX")
            render()
            assertEquals("\$14", scene.numberText("Event ID"))
            scene.clickRadix("Event ID BIN")
            render()
            assertEquals("%10100", scene.numberText("Event ID"))
            scene.setNumber("Event ID", "11000")
            render()
            assertTrue(scene.button("Apply logic").config.contains(SemanticsProperties.Disabled))
            scene.clickRadix("Event ID DEC")
            render()
            assertEquals("24", scene.numberText("Event ID"))
            assertTrue(scene.button("Apply logic").config.contains(SemanticsProperties.Disabled))

            scene.setNumber("Event ID", "%10100")
            render()
            assertTrue(scene.hasText("Not set instead"))
            scene.nodes().single { it.config.contains(SemanticsProperties.ToggleableState) }.click()
            render()
            assertTrue(scene.hasText("Event is set"))
            assertTrue(scene.hasText("Event \$14"))
            assertTrue(scene.hasText("Preview: Event \$14 not set"))
            scene.button("Apply logic").click()
            assertEquals(projectRoomStateCondition(EVENT_SET, 20, negated = true), applied)
        }
    }

    @Test
    fun `grey door choices have a flat menu and one equipment picker`() = runBlocking {
        var applied: ProjectRoomStateCondition? = null
        val original = projectRoomStateCondition(MORPH_BALL_COLLECTED, negated = true)
        withHeadlessComposeScene(Constraints(maxWidth = 850, maxHeight = 750), content = {
            MaterialTheme {
                ConditionBuilderDialog(original, 0, emptyList(), emptyList(),
                    onDismiss = {}, forGreyDoor = true, onApply = { applied = it })
            }
        }) { scene, render ->
            assertTrue(scene.hasText("Equipment collected"))
            assertTrue(scene.hasText("Morph Ball"))
            scene.button("Apply logic").click()
            assertEquals(original, applied)

            scene.button("Equipment collected").click()
            render()
            for (label in listOf("Room", "Bosses", "Collected gear", "Advanced", "Memory", "Event is not set",
                "Morph Ball collected", "Speed Booster collected", "Power Bombs collected", "Beam collected")) {
                assertFalse(scene.hasText(label), label)
            }
            for (label in listOf("Event is set", "Boss defeated (any area)", "Room enemy quota met", "WRAM comparison")) {
                assertTrue(scene.hasText(label), label)
            }
            scene.buttons("Equipment collected").last().click()
            render()
            scene.button("Morph Ball").click()
            render()
            assertTrue(scene.hasText("Speed Booster"))
            scene.button("Ice Beam").click()
            render()
            assertTrue(scene.hasText("Equipment collected"))
            scene.button("Apply logic").click()
            assertEquals(projectRoomStateCondition(BEAM_COLLECTED, 2, negated = true), applied)

            scene.button("Ice Beam").click()
            render()
            scene.button("Power Bombs").click()
            render()
            scene.button("Apply logic").click()
            assertEquals(projectRoomStateCondition(POWER_BOMBS_COLLECTED, negated = true), applied)
        }
    }

    @Test
    fun `WRAM radix changes preserve the address mask and value`() = runBlocking {
        var applied: ProjectRoomStateCondition? = null
        val initial = projectRoomStateCondition(WRAM_EQUALS,
            wramComparison = WramComparison(0x7E0000, WramReadWidth.BYTE, 0))
        withHeadlessComposeScene(Constraints(maxWidth = 850, maxHeight = 750), content = {
            MaterialTheme {
                ConditionBuilderDialog(initial, 0, emptyList(), emptyList(),
                    onDismiss = {}, forGreyDoor = true, onApply = { applied = it })
            }
        }) { scene, render ->
            scene.setNumber("WRAM address", "\$7ED822")
            render()
            scene.setNumber("Mask", "\$10")
            render()
            scene.clickRadix("WRAM address DEC")
            scene.clickRadix("Value DEC")
            render()
            assertEquals(0x7ED822.toString(), scene.numberText("WRAM address"))
            scene.setNumber("Value", "0b10000")
            render()
            scene.clickRadix("Value HEX")
            render()
            assertEquals("\$10", scene.numberText("Value"))
            scene.button("Apply logic").click()
            assertEquals(WramComparison(0x7ED822, WramReadWidth.BYTE, value = 16, mask = 16), applied?.wramComparison)
        }
    }

    private fun ComposeScene.nodes(): List<SemanticsNode> = roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
    private fun SemanticsNode.hasText(label: String) = config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
    private fun ComposeScene.hasText(label: String) = nodes().any { it.hasText(label) }
    private fun ComposeScene.button(label: String) = buttons(label).first()
    private fun ComposeScene.buttons(label: String) = nodes().filter {
        it.config.contains(SemanticsActions.OnClick) && walk(it).any { node -> node.hasText(label) }
    }
    private fun ComposeScene.described(label: String) = nodes().single {
        label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }
    private fun ComposeScene.setNumber(label: String, text: String) {
        assertTrue(described(label).config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(text)))
    }
    private fun ComposeScene.numberText(label: String) = described(label).config[SemanticsProperties.EditableText].text
    private fun ComposeScene.clickRadix(label: String) = described(label).click()
    private fun SemanticsNode.click() { assertTrue(config[SemanticsActions.OnClick].action!!.invoke()) }
}
