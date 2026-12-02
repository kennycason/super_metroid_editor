package com.supermetroid.editor.ui

import com.supermetroid.editor.data.ScrollCommand
import com.supermetroid.editor.rom.DoorAsmScrollAnalysis
import com.supermetroid.editor.rom.DoorScrollWrite
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ScrollRuntimeDiagnosticsTest {

    @Test
    fun `vanilla Parlor exposes all competing camera outcomes without setup errors`() {
        val parser = TestRomHelper.loadRomParser() ?: return
        val room = parser.readRoomHeader(0x92FD)!!
        val plms = parser.parsePlmSet(room.plmSetPtr)
        val diagnostics = buildScrollRuntimeDiagnostics(plms, room.width, room.height) { trigger ->
            RomParser.decodeScrollCommands(parser, trigger.param, room.width)
                .map { (screenIndex, _, scrollValue) -> ScrollCommand(screenIndex, scrollValue) }
        }

        assertEquals(10, diagnostics.triggerCount)
        assertEquals(5, diagnostics.affectedScreenCount)
        assertEquals(5, diagnostics.competingScreenCount)
        assertEquals(0, diagnostics.issueCount)
    }

    @Test
    fun `summarizes runtime overrides and competing outcomes`() {
        val first = RomParser.PlmEntry(0xB703, 4, 4, 0x9000)
        val second = RomParser.PlmEntry(0xB703, 8, 4, 0x9010)

        val diagnostics = buildScrollRuntimeDiagnostics(
            plms = listOf(first, second),
            roomWidth = 3,
            roomHeight = 2,
        ) { trigger ->
            when (trigger.param) {
                0x9000 -> listOf(ScrollCommand(1, 0), ScrollCommand(4, 2))
                else -> listOf(ScrollCommand(1, 1))
            }
        }

        assertEquals(2, diagnostics.triggerCount)
        assertEquals(setOf(0, 1), diagnostics.valuesByScreen[1])
        assertEquals(setOf(2), diagnostics.valuesByScreen[4])
        assertEquals(1, diagnostics.competingScreenCount)
        assertEquals(0, diagnostics.issueCount)
    }

    @Test
    fun `reports invalid command entries without presenting them as screen overrides`() {
        val trigger = RomParser.PlmEntry(0xB703, 4, 4, 0x9000)
        val diagnostics = buildScrollRuntimeDiagnostics(
            plms = listOf(trigger),
            roomWidth = 2,
            roomHeight = 2,
        ) {
            listOf(ScrollCommand(4, 1), ScrollCommand(2, 9))
        }

        assertEquals(1, diagnostics.invalidTargetCount)
        assertEquals(1, diagnostics.invalidValueCount)
        assertEquals(2, diagnostics.issueCount)
        assertEquals(emptyMap<Int, Set<Int>>(), diagnostics.valuesByScreen)
    }

    @Test
    fun `extension chain must lead back to a trigger`() {
        val trigger = RomParser.PlmEntry(0xB703, 10, 8, 0x9000)
        val connectedA = RomParser.PlmEntry(0xB63B, 11, 8, 0x8000)
        val connectedB = RomParser.PlmEntry(0xB63B, 12, 8, 0x8000)
        val orphan = RomParser.PlmEntry(0xB647, 20, 5, 0x8000)

        val diagnostics = buildScrollRuntimeDiagnostics(
            plms = listOf(trigger, connectedA, connectedB, orphan),
            roomWidth = 2,
            roomHeight = 2,
        ) { listOf(ScrollCommand(0, 1)) }

        assertEquals(3, diagnostics.extensionCount)
        assertEquals(1, diagnostics.orphanExtensionCount)
    }

    @Test
    fun `extension placement is enabled only when it continues a valid direction`() {
        val trigger = RomParser.PlmEntry(0xB703, 10, 8, 0x9000)
        val firstRight = RomParser.PlmEntry(0xB63B, 11, 8, 0x8000)
        val plms = listOf(trigger, firstRight)

        assertEquals(true, canPlaceScrollExtension(0xB63B, 12, 8, plms))
        assertEquals(false, canPlaceScrollExtension(0xB63B, 12, 9, plms))
        assertEquals(false, canPlaceScrollExtension(0xB63F, 12, 8, plms))
    }

    @Test
    fun `extension chain may turn through another extension direction`() {
        val trigger = RomParser.PlmEntry(0xB703, 10, 8, 0x9000)
        val right = RomParser.PlmEntry(0xB63B, 11, 8, 0x8000)
        val down = RomParser.PlmEntry(0xB643, 11, 9, 0x8000)

        val diagnostics = buildScrollRuntimeDiagnostics(
            plms = listOf(trigger, right, down),
            roomWidth = 2,
            roomHeight = 2,
        ) { listOf(ScrollCommand(0, 1)) }

        assertEquals(0, diagnostics.orphanExtensionCount)
    }

    @Test
    fun `placement permits interior triggers and turning extension chains`() {
        val interior = assessScrollPlmPlacement(
            plmId = 0xB703,
            x = 5,
            y = 7,
            roomBlocksWide = 32,
            roomBlocksTall = 32,
            plms = emptyList(),
            commands = listOf(ScrollCommand(0, 1)),
        )
        assertNull(interior.error)

        val sharedTile = assessScrollPlmPlacement(
            plmId = 0xB703,
            x = 5,
            y = 7,
            roomBlocksWide = 32,
            roomBlocksTall = 32,
            plms = listOf(RomParser.PlmEntry(0xEEDB, 5, 7, 0x60)),
            commands = listOf(ScrollCommand(0, 1)),
        )
        assertNull(sharedTile.error)
        assertEquals(1, sharedTile.warnings.size)

        val trigger = RomParser.PlmEntry(0xB703, 10, 8, 0x9000)
        val right = RomParser.PlmEntry(0xB63B, 11, 8, 0x8000)
        val turn = assessScrollPlmPlacement(
            plmId = 0xB643,
            x = 11,
            y = 9,
            roomBlocksWide = 32,
            roomBlocksTall = 32,
            plms = listOf(trigger, right),
        )
        assertNull(turn.error)
    }

    @Test
    fun `placement rejects command terminators duplicate writes and topology overlap`() {
        val terminator = assessScrollPlmPlacement(
            plmId = 0xB703,
            x = 4,
            y = 4,
            roomBlocksWide = 16 * 129,
            roomBlocksTall = 16,
            plms = emptyList(),
            commands = listOf(ScrollCommand(0x80, 1)),
        )
        assertNotNull(terminator.error)

        val duplicate = assessScrollPlmPlacement(
            plmId = 0xB703,
            x = 4,
            y = 4,
            roomBlocksWide = 32,
            roomBlocksTall = 32,
            plms = emptyList(),
            commands = listOf(ScrollCommand(1, 0), ScrollCommand(1, 2)),
        )
        assertNotNull(duplicate.error)

        val extension = RomParser.PlmEntry(0xB63B, 4, 4, 0x8000)
        val overlap = assessScrollPlmPlacement(
            plmId = 0xB703,
            x = 4,
            y = 4,
            roomBlocksWide = 32,
            roomBlocksTall = 32,
            plms = listOf(extension),
            commands = listOf(ScrollCommand(0, 1)),
        )
        assertNotNull(overlap.error)
    }

    @Test
    fun `diagnostics distinguish hard conflicts from initial grid advisory`() {
        val trigger = RomParser.PlmEntry(0xB703, 4, 4, 0x9000)
        val overlap = RomParser.PlmEntry(0xB63B, 4, 4, 0x8000)
        val diagnostics = buildScrollRuntimeDiagnostics(
            plms = listOf(trigger, overlap),
            roomWidth = 2,
            roomHeight = 2,
            initialScrolls = listOf(1, 0, 1, 1),
        ) {
            listOf(ScrollCommand(1, 0), ScrollCommand(1, 0))
        }

        assertEquals(1, diagnostics.duplicateCommandTargetCount)
        assertEquals(1, diagnostics.overlappingScrollPlmTileCount)
        assertEquals(1, diagnostics.initialNoOpTriggerCount)
    }

    @Test
    fun `screen 128 is diagnosed as a command terminator even in a large room`() {
        val trigger = RomParser.PlmEntry(0xB703, 4, 4, 0x9000)
        val diagnostics = buildScrollRuntimeDiagnostics(
            plms = listOf(trigger),
            roomWidth = 129,
            roomHeight = 1,
        ) { listOf(ScrollCommand(0x80, 1)) }

        assertEquals(1, diagnostics.invalidTargetCount)
        assertEquals(emptyMap<Int, Set<Int>>(), diagnostics.valuesByScreen)
    }

    @Test
    fun `incoming door ASM outcomes remain distinct from touch triggers`() {
        val trigger = RomParser.PlmEntry(0xB703, 4, 4, 0x9000)
        val door = DoorAsmScrollAnalysis(
            writes = listOf(DoorScrollWrite(scrollValue = 2, addressLowByte = 0x21)),
            terminatedWithRts = true,
            decodedCompletely = true,
            hasOtherEffects = false,
        )

        val diagnostics = buildScrollRuntimeDiagnostics(
            plms = listOf(trigger),
            roomWidth = 2,
            roomHeight = 2,
            doorAnalyses = listOf(door),
        ) { listOf(ScrollCommand(1, 0)) }

        assertEquals(setOf(0), diagnostics.valuesByScreen[1])
        assertEquals(setOf(2), diagnostics.doorValuesByScreen[1])
        assertEquals(1, diagnostics.doorRoutineCount)
        assertEquals(1, diagnostics.doorAffectedScreenCount)
        assertEquals(0, diagnostics.issueCount)
    }
}
