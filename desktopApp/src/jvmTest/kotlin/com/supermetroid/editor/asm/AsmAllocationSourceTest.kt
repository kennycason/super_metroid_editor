package com.supermetroid.editor.asm

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.rom.*
import com.supermetroid.editor.ui.AllocationSourceLink
import com.supermetroid.editor.ui.withHeadlessComposeScene
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import kotlin.test.*

class AsmAllocationSourceTest {
    @TempDir lateinit var directory: File

    @Test fun `helper asset and macro lookups require one exact declaration`() {
        val module = "project/test.asm"
        val text = mutableMapOf(module to "; Helper:\nSomeHelper:\nHelper: ; valid\n",
            "bank_83.asm" to "; smedit:managed-asset-v1 begin id\nmacro SmeditFx_91F8_Data_31()\nendmacro")
        fun targets(id: String, macro: String? = null) = allocationSources(id, macro,
            { "bank_83.asm".takeIf { _ -> it == "id" } }, text::get)
        val id = "checked-hook-helper:$module:Helper"
        assertEquals(AllocationSource(module, 2, "Helper"), targets(id).single())
        assertEquals(0, targets("asm-managed-asset:id").single().lineIndex)
        assertEquals(1, targets("room-graph:project/data", "SmeditFx_91F8_Data_31").single().lineIndex)
        assertTrue(targets("room-graph:project/data").isEmpty())
        assertTrue(targets("asm-managed-asset:other").isEmpty())
        text[module] = "Helper:\nHelper:\n"
        assertTrue(targets(id).isEmpty())
        text[PLM_SOURCE_FILE] = AsmDoorArrivalsSource.render(0x91F8, 1, null) + "\n" +
            AsmDoorArrivalsSource.render(0x91F8, 2, null)
        assertEquals(2, targets("asm-managed-code:room-bank8f").size)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun `a failed request opens the current resource line and never jumps to a deleted macro`() = runBlocking<Unit> {
        val fixture = AsmProjectTestFixture.synthetic(directory, ByteArray(0x300000))
        val state = AsmWorkspaceState().apply { bindProject(fixture.projectFile.path, true) }
        val macro = AsmRoomLayoutSource.dataName(0x91F8, "test")
        val body = "macro $macro()\n    dw $1234\nendmacro\n"
        val file = PLM_SOURCE_FILE
        assertTrue(state.updateSourceEditText(file, "; header\n$body"))
        val request = RomSegmentRequest("room-graph:project/sample", "room-graph:project", RomSegmentKind.ROOM_DATA,
            "unrelated label", 32, allowedBanks = listOf(0x8F), sourceMacro = macro)
        val failed = RomSegmentFailure(request, emptyList())
        state.buildRomPreview { AsmRomPreviewBuild(null, null, "No space", allocationFailure = failed) }
        assertSame(failed, state.allocationFailure)
        val target = state.allocationSources(request.id, macro).single()
        assertEquals(1, target.lineIndex)
        assertTrue(state.updateSourceEditText(file, "; new\n; header\n$body"))
        withHeadlessComposeScene(Constraints.fixed(660, 110), content = {
            MaterialTheme { AllocationSourceLink(state, request, explain = true) }
        }) { scene, _ ->
            fun collect(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::collect)
            val node = scene.roots.flatMap { collect(it.semanticsOwner.unmergedRootSemanticsNode) }.single { n ->
                n.config.contains(SemanticsActions.OnClick) &&
                    n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "$file:3" in it.text }
            }
            assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
        }
        assertEquals(file, state.selectedFileId)
        assertEquals(2, state.selectedLineIndex)
        assertTrue(state.updateSourceEditText(file, "; removed"))
        state.openAllocationSource(request.id, macro, target)
        assertContains(state.error.orEmpty(), "source changed")
        state.buildRomPreview { AsmRomPreviewBuild(null, null, "Another failure") }
        assertNull(state.allocationFailure)
    }
}
