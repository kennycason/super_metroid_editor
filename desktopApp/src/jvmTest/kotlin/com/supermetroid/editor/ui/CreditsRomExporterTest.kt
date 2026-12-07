package com.supermetroid.editor.ui

import com.supermetroid.editor.data.ProjectCreditsGroup
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.CreditsData
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class CreditsRomExporterTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `desktop export relocates credits transactionally and reparses them`() {
        val rom = TestRomHelper.requireRomBytes()
        val project = SmEditProject("fixture.sfc").apply {
            creditsGroups += ProjectCreditsGroup("SMEDIT TEAM", mutableListOf("SAMUS ARAN", "BABY METROID"))
        }
        val built = assertNotNull(RomExporter(project, RomParser(rom)).build())
        val parsed = assertNotNull(CreditsData.parseCredits(RomParser(built.resultRom)))

        assertEquals("SMEDIT TEAM", parsed.sections.last().header)
        assertEquals(listOf("SAMUS ARAN", "BABY METROID"), parsed.sections.last().names)
        assertEquals(CreditsData.TOTAL_ROWS, parsed.tilemapRows.size)
        assertTrue(parsed.instListSnesAddr ushr 16 == CreditsData.INST_LIST_BANK)
        assertTrue(built.writeReport.writes.any { it.label == "Credits tilemap (recompressed)" })
        assertTrue(built.writeReport.writes.any { it.label == "Credits instruction list pointer" })
    }

    @Test
    fun `seventh beta tester exports as two rows after the original credits`() {
        val parser = RomParser(TestRomHelper.requireRomBytes())
        val native = assertNotNull(CreditsData.parseCredits(parser))
        val project = SmEditProject("fixture.sfc").apply {
            creditsGroups += ProjectCreditsGroup("ROM HACK DEV", mutableListOf("SAMUS ARAN"))
            creditsGroups += ProjectCreditsGroup(
                "BETA TESTERS",
                mutableListOf("ADAM", "ANTHONY", "DAVID", "EMILY", "JOHN", "KARA"),
            )
        }
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "credits.smedit"), project)
        }
        val name = "NEW TESTER"
        assertTrue(editor.addCreditsName(1, native.availableCustomRows), editor.statusMessage)
        assertTrue(editor.updateCreditsGroupName(1, 6, name), editor.statusMessage)

        val built = assertNotNull(RomExporter(project, parser).build())
        val parsed = assertNotNull(CreditsData.parseCredits(RomParser(built.resultRom)))
        assertEquals(native.sections.map { it.header to it.names }, parsed.sections.dropLast(2).map { it.header to it.names })
        assertEquals(project.creditsGroups.map { it.header to it.names }, parsed.sections.takeLast(2).map { it.header to it.names })
        assertEquals(CreditsData.TOTAL_ROWS + 1, parsed.tilemapRows.size)
        val topRow = native.freeRowIndices.last()
        val bottomRow = CreditsData.TOTAL_ROWS
        assertTrue(topRow in parsed.usedRowIndices && bottomRow in parsed.usedRowIndices)
        assertContentEquals(CreditsData.encodeNameTopRow(name), parsed.tilemapRows[topRow])
        assertContentEquals(CreditsData.encodeNameBottomRow(name), parsed.tilemapRows[bottomRow])
    }

    @Test
    fun `invalid persisted credits and uncompiled source ownership fail closed`() {
        val rom = TestRomHelper.requireRomBytes()
        val statuses = mutableListOf<String>()
        val invalid = SmEditProject("fixture.sfc").apply {
            creditsGroups += ProjectCreditsGroup("INVALID 123", mutableListOf("SAMUS"))
        }
        assertNull(RomExporter(invalid, RomParser(rom), onStatus = statuses::add).build())
        assertTrue(statuses.any { it.contains("Credits export failed") })

        val sourceOwned = SmEditProject("fixture.sfc").apply {
            creditsGroups += ProjectCreditsGroup("TEAM", mutableListOf("SAMUS"))
            asmWorkspace.creditsSourceVersion = 1
        }
        statuses.clear()
        assertNull(RomExporter(sourceOwned, RomParser(rom), onStatus = statuses::add).build())
        assertTrue(statuses.any { it.contains("validated ASM build") })
    }
}
