package com.supermetroid.editor.asm

import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.EnemyFormation
import com.supermetroid.editor.ui.EyeWatcher
import com.supermetroid.editor.ui.KraidEncounter
import com.supermetroid.editor.ui.KzanMotion
import com.supermetroid.editor.ui.PuromiArc
import com.supermetroid.editor.ui.BangChase
import com.supermetroid.editor.ui.TurtleFamily
import com.supermetroid.editor.ui.RomExporter
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.*

class AsmEnemySourceTest {
    @TempDir lateinit var directory: File
    private val actor = RomParser.EnemyEntry(0xD13F, 40, 56, 0x1234, 0x2800, 0x5678, 0x9ABC, 0xDEF0)
    private data class Fixture(val workspace: AsmWorkspaceState, val bridge: AsmPlmSourceBridge, val project: SmEditProject, val path: File)
    private suspend fun fixture(): Fixture {
        val root = File(directory, "reference")
        val src = File(root, "src").apply { mkdirs() }
        val data = File(root, "data").apply { mkdirs() }
        File(src, "main.asm").writeText("incsrc macros.asm\nincsrc bank_8F.asm\nincsrc bank_83.asm\nincsrc bank_A1.asm\n")
        File(src, PLM_SOURCE_FILE).writeText("; objects\n")
        File(src, FX_SOURCE_FILE).writeText("; effects\n")
        File(src, ENEMY_SOURCE_FILE).writeText("; immutable original population context\r\n")
        File(src, "macros.asm").writeText("macro PLMPopEntry(ID,X,Y,Param)\n dw <ID>\n db <X>,<Y>\n dw <Param>\nendmacro\n")
        val reference = AsmReferenceWorkspace(root,
            AsmReferenceMetadata(AsmReferenceContract.REPOSITORY_URL, AsmReferenceContract.COMMIT, "test", "test.sfc", "ab".repeat(32), 0x300000, 0),
            AsmSourceParser().parse(src, data, emptyList()))
        val path = File(directory, "Test.smedit").apply { writeText("{}") }
        val repository = AsmProjectWorkspaceRepository(emptyList(), emptyList())
        repository.initialize(path.path, reference)
        val workspace = AsmWorkspaceState(projectRepository = repository)
        workspace.bindProject(path.path, true, progressive = true)
        val rom = objectSourceTestRom()
        fun word(pc: Int, value: Int) { rom[pc] = value.toByte(); rom[pc + 1] = (value ushr 8).toByte() }
        rom.fill(-1, 0x10F000, 0x110000); rom.fill(-1, 0x1A7000, 0x1A8000); rom.fill(-1, 0x7F000, 0x80000)
        val level = ByteArray(2 + 32 * 32 * 3).also { it[1] = 8 }
        LZ5Compressor.compress(level).copyInto(rom, 0x200000)
        for (pc in listOf(0x791F8 + 18, 0x79300)) {
            rom[pc + 1] = 0x80.toByte(); rom[pc + 2] = 0xC0.toByte()
            word(pc + 8, 0x8800); word(pc + 10, 0x8800)
        }
        SourceEnemyPopulation("original", listOf(actor, actor.copy(x = 80)), 7).bytes().copyInto(rom, 0x108800)
        SourceEnemyGraphics("original", listOf(RomParser.EnemyGfxEntry(actor.id, 1))).bytes().copyInto(rom, 0x1A0800)
        for (id in listOf(actor.id, 0xD17F, 0xD1BF, 0xD1FF, 0xD23F, 0xD73F, 0xD47F, 0xD6FF, 0xF213, 0xD4BF, 0xD2FF, 0xE07F)) {
            val pc = 0x100000 + (id and 0x7FFF)
            word(pc, if (id == 0xD73F) 0 else 32); word(pc + 4, 100)
            rom[pc + 12] = 0xA2.toByte(); word(pc + 54, id); rom[pc + 56] = 0xAD.toByte()
        }
        for (id in listOf(0xEABF, 0xEB3F, 0xEBBF)) for (part in 0..1) {
            val pc = 0x100000 + ((id + part * 0x40) and 0x7FFF)
            word(pc, if (part == 0) 32 else 16); word(pc + 4, 60)
            rom[pc + 12] = 0xA8.toByte(); word(pc + 0x12, if (part == 0) 0xF188 else 0xF214)
            word(pc + 54, id); rom[pc + 56] = 0xAD.toByte()
        }
        for (id in listOf(0xE63F, 0xE67F, 0xE8BF, EyeWatcher.SPECIES)) {
            val pc = 0x100000 + (id and 0x7FFF)
            word(pc, 32); word(pc + 4, 300)
            rom[pc + 12] = 0xA8.toByte(); word(pc + 0x12, when (id) { 0xE63F -> 0x87E0; 0xE67F -> 0x88B0; EyeWatcher.SPECIES -> 0x9058; else -> 0xC1C9 })
            word(pc + 54, if (id in listOf(0xE8BF, EyeWatcher.SPECIES)) id else 0xE63F); rom[pc + 56] = 0xAD.toByte()
        }
        for (id in listOf(KzanMotion.TOP, KzanMotion.BOTTOM, PuromiArc.SPECIES)) {
            val pc = 0x100000 + (id and 0x7FFF)
            word(pc, 32); word(pc + 4, 500)
            rom[pc + 12] = 0xA6.toByte(); word(pc + 0x12, when (id) { KzanMotion.TOP -> 0x8B2F; KzanMotion.BOTTOM -> 0x8B85; else -> 0x94C4 })
            word(pc + 54, if (id == PuromiArc.SPECIES) id else KzanMotion.TOP); rom[pc + 56] = 0xAD.toByte()
        }
        run {
            val pc = 0x100000 + (BangChase.SPECIES and 0x7FFF)
            word(pc, 32); word(pc + 4, 10); rom[pc + 12] = 0xA3.toByte()
            word(pc + 0x12, 0xBAB3); word(pc + 54, BangChase.SPECIES); rom[pc + 56] = 0xAD.toByte()
        }
        for ((id, init) in mapOf(0xD07F to 0xA2A644, 0xD0BF to 0xA2A6D2, 0xE5FF to 0xA7F4DD, 0xF07F to 0xAADE43)) {
            val pc = 0x100000 + (id and 0x7FFF)
            word(pc, 32); word(pc + 4, 100); rom[pc + 12] = (init ushr 16).toByte()
            word(pc + 0x12, init); word(pc + 54, id); rom[pc + 56] = 0xAD.toByte()
        }
        for (id in listOf(TurtleFamily.MOTHER, TurtleFamily.BABY)) {
            val pc = 0x100000 + (id and 0x7FFF)
            word(pc, 32); word(pc + 4, 20000); rom[pc + 12] = 0xA2.toByte()
            word(pc + 0x12, if (id == TurtleFamily.MOTHER) 0x8D6C else 0x8D9D)
            word(pc + 54, TurtleFamily.MOTHER); rom[pc + 56] = 0xAD.toByte()
        }
        val parser = RomParser(rom)
        val project = SmEditProject(File(directory, "base.sfc").apply { writeBytes(rom) }.path)
        project.asmWorkspace.enabled = true; project.asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        val catalog = AsmPlmSourceCatalog(File(src, PLM_SOURCE_FILE).readText(), File(src, "macros.asm").readText(), emptyMap(), parser, emptyMap())
        return Fixture(workspace, AsmPlmSourceBridge(catalog, workspace) { project }, project, path)
    }
    private fun Fixture.editor() = EditorState().apply {
        testMode = true; initForProject(path, this@editor.project)
        asmPlmSourceBridge = bridge
        loadRoom(0x91F8, bridge.catalog.parser, requireNotNull(bridge.catalog.parser.readRoomHeader(0x91F8)))
    }

    @Test fun `adoption preserves eight words order quota and independent shared resources with metadata undo`() = runBlocking {
        val f = fixture()
        val room = f.project.getOrCreateRoom(0x91F8)
        room.ensureStateManifest(f.bridge.catalog.parser)
        room.enemyChanges += EnemyChange("add", actor.id, 12, 16)
        room.states.last().enemyChanges += EnemyChange("remove", actor.id, 12, 16, origX = 12, origY = 16)
        val before = f.bridge.enemies.sourceText()
        f.bridge.enemies.migrate(room.roomId, "Test")
        val sources = AsmEnemySource(f.bridge.enemies.sourceText()).resources(room)
        assertEquals(3, sources.getValue(room.states.first().id).population.entries.size)
        assertEquals(2, sources.getValue(room.states.last().id).population.entries.size)
        sources.values.forEach { assertEquals(actor, it.population.entries.first()); assertEquals(7, it.population.killCount) }
        assertEquals(1, sources.values.map { it.graphics.identity }.distinct().size)
        assertTrue(room.enemyChanges.isEmpty() && room.states.all { it.enemyChanges.isEmpty() })
        assertTrue(f.workspace.undoSourceEdit(ENEMY_SOURCE_FILE))
        assertEquals(0, room.asmEnemySourceVersion); assertEquals(before, f.bridge.enemies.sourceText())
        assertEquals(1, room.enemyChanges.size); assertEquals(1, room.states.last().enemyChanges.size)
        assertTrue(f.workspace.redoSourceEdit(ENEMY_SOURCE_FILE)); assertEquals(1, room.asmEnemySourceVersion)
    }

    @Test fun `GUI update and raw source edits are reciprocal state local and undoable`() = runBlocking {
        val f = fixture(); val editor = f.editor()
        val changed = actor.copy(x = 64, extra2 = 0x1111)
        editor.updateEnemy(actor, changed)
        assertEquals(changed, editor.workingEnemies.first())
        val room = f.project.rooms.getValue("91F8")
        val state = editor.currentPlmStateId()!!
        val other = room.states.single { it.id != state }.id
        assertEquals(actor, f.bridge.enemies.view(room.roomId, other).resource!!.population.entries.first())
        assertTrue(editor.undo()); assertEquals(actor, editor.workingEnemies.first())
        assertTrue(editor.redo()); assertEquals(changed, editor.workingEnemies.first())
        val before = f.bridge.enemies.sourceText()
        f.workspace.replaceProjectSource(ENEMY_SOURCE_FILE, before, before.replace("\$0040, \$0038", "\$0044, \$0038"))
        editor.refreshLinkedPlms(); assertEquals(68, editor.workingEnemies.first().x)
        assertEquals(actor, f.bridge.enemies.view(room.roomId, other).resource!!.population.entries.first())
        assertTrue(f.workspace.saveAllSources())
        val json = Json { encodeDefaults = true }
        val saved = json.encodeToString(SmEditProject.serializer(), f.project)
        assertFalse(saved.contains("SmeditEnemies_"), "JSON stores ownership, not duplicate population values")
        val reopened = json.decodeFromString(SmEditProject.serializer(), saved)
        val workspace = AsmWorkspaceState(projectRepository = AsmProjectWorkspaceRepository(emptyList(), emptyList()))
        workspace.bindProject(f.path.path, true, progressive = true)
        val bridge = AsmPlmSourceBridge(f.bridge.catalog, workspace) { reopened }
        assertEquals(68, bridge.enemies.view(room.roomId, state).resource!!.population.entries.first().x)
    }

    @Test fun `add pairs GFX atomically remove preserves transfer owners and fifth GFX fails without source mutation`() = runBlocking<Unit> {
        val f = fixture(); val editor = f.editor()
        for (id in listOf(0xD17F, 0xD1BF, 0xD1FF)) editor.addEnemy(id, 120, 140)
        assertNull(editor.enemyPreviewProblem)
        assertEquals(4, editor.workingEnemyGraphics.size)
        val before = f.bridge.enemies.sourceText()
        val slots = assertNotNull(editor.enemyGraphicsSlots())
        assertTrue(slots.blocks(0xD23F))
        assertFalse(slots.blocks(0xD73F))
        editor.addEnemy(0xD23F, 150, 140)
        assertEquals(before, f.bridge.enemies.sourceText())
        assertContains(editor.statusMessage, "All four slots are used by")
        val count = editor.workingEnemies.size
        editor.addEnemy(0xD73F, 160, 140)
        assertEquals(count + 1, editor.workingEnemies.size, "Zero-transfer shared actors need no fifth GFX entry")
        editor.removeEnemy(editor.workingEnemies.last())
        assertEquals(count, editor.workingEnemies.size)
        assertEquals(4, editor.workingEnemyGraphics.size, "Do not prune transfer-only or shared owners")
    }

    @Test fun `ship Shaktool and Dachora write complete state-local source groups with the right transfer owners`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.workingEnemies.toList().forEach(editor::removeEnemy)
        val empty = f.bridge.enemies.sourceText()
        for (group in listOf(EnemyFormation.SHIP, EnemyFormation.SHAKTOOL, EnemyFormation.DACHORA)) {
            editor.addEnemy(group.id, 128, 120)
            assertEquals(group.size, editor.workingEnemies.size, editor.statusMessage)
            val row = editor.enemyPlacementsNear(if (group == EnemyFormation.SHIP) 200 else 128, 120).single()
            assertEquals(group, row.formation)
            val placed = f.bridge.enemies.sourceText()
            val changed = row.enemy.copy(x = 144, y = 128, extra2 = if (group == EnemyFormation.SHAKTOOL) 0x8000 else 0)
            editor.editEnemyPlacement(row, changed)
            val moved = f.bridge.enemies.sourceText()
            val states = AsmEnemySource(moved).resources(f.project.rooms.getValue("91F8"))
            val stateId = assertNotNull(editor.currentPlmStateId())
            val selected = states.getValue(stateId)
            assertEquals(group.members(changed), selected.population.entries)
            val owners = if (group == EnemyFormation.SHIP) listOf(0xD07F, 0xD0BF) else listOf(group.id)
            assertEquals(owners, selected.graphics.entries.map { it.speciesId }.filter { it in owners })
            assertTrue(states.filterKeys { it != stateId }.values.all { it.population.entries.none { e -> e.id in owners } })
            editor.editEnemyPlacement(editor.enemyPlacementsNear(144, 128).single(), null)
            assertTrue(editor.workingEnemies.isEmpty())
            assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
            assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
            assertTrue(editor.undo()); assertEquals(empty, f.bridge.enemies.sourceText())
        }
    }

    @Test fun `Kraid repair keeps the single transfer and leaves the defeated source state untouched`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val f = fixture()
        File(f.project.romPath).writeBytes(parser.getRomData())
        val catalog = AsmPlmSourceCatalog(f.bridge.catalog.originalText, "", emptyMap(), parser, emptyMap())
        val bridge = AsmPlmSourceBridge(catalog, f.workspace) { f.project }
        val editor = EditorState().apply {
            testMode = true
            initForProject(f.path, f.project)
            asmPlmSourceBridge = bridge
            loadRoom(KraidEncounter.ROOM, parser, assertNotNull(parser.readRoomHeader(KraidEncounter.ROOM)))
            switchRoomState(1, parser)
        }
        val native = editor.workingEnemies.toList()
        val before = bridge.enemies.sourceText()
        assertTrue(KraidEncounter.inspect(editor, parser).issues.isEmpty())
        assertEquals(before, bridge.enemies.sourceText())
        editor.removeEnemy(native.last())
        assertEquals(native.dropLast(1), editor.workingEnemies, editor.statusMessage)
        val damaged = bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("A59F")
        val peer = room.states.single { it.sourceStateIndex == 0 }.id
        val previous = AsmEnemySource(damaged).resources(room).getValue(peer)
        val plan = KraidEncounter.inspect(editor, parser)
        assertEquals(listOf(native.last()), plan.missingTail, plan.issues.toString())
        editor.restoreKraidParts(plan)
        val repaired = bridge.enemies.sourceText()
        val states = AsmEnemySource(repaired).resources(room)
        val fight = states.getValue(assertNotNull(editor.currentPlmStateId()))
        assertEquals(native, fight.population.entries)
        assertEquals(0, fight.population.killCount)
        assertEquals(listOf(RomParser.EnemyGfxEntry(KraidEncounter.BODY, 7)), fight.graphics.entries)
        assertEquals(previous, states.getValue(peer))
        assertTrue(editor.undo()); assertEquals(damaged, bridge.enemies.sourceText())
        assertTrue(editor.redo()); assertEquals(repaired, bridge.enemies.sourceText())
    }

    @Test fun `source-owned Turtle family retains custom child words and one graphics transfer through group movement and history`() = runBlocking<Unit> {
        val f = fixture(); val editor = f.editor()
        editor.workingEnemies.toList().forEach(editor::removeEnemy)
        editor.addEnemy(TurtleFamily.MOTHER, 128, 400)
        val original = editor.workingEnemies.toList()
        val imported = original[1].copy(initParam = 0x1234, extra1 = 0x80, extra3 = 0xBEEF)
        editor.updateEnemy(original[1], imported)
        val placed = f.bridge.enemies.sourceText()
        val family = editor.enemyPlacementsNear(128, 400).single()
        val mother = family.enemy.copy(x = 144, y = 416, extra2 = 0xBEEF, properties = 0xA000)
        val babies = requireNotNull(family.babies).map { it.copy(x = it.x + 16, y = it.y + 16) }.toMutableList()
        babies[1] = babies[1].copy(extra2 = 0)
        editor.editEnemyPlacement(family, mother, babies = babies)
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val states = AsmEnemySource(moved).resources(room)
        val stateId = assertNotNull(editor.currentPlmStateId())
        val state = states.getValue(stateId)
        assertEquals(listOf(mother) + babies.map { it.copy(properties = it.properties and 0xF7FF) }, state.population.entries)
        assertEquals(1, state.graphics.entries.count { it.speciesId == TurtleFamily.MOTHER })
        assertTrue(state.graphics.entries.none { it.speciesId == TurtleFamily.BABY })
        assertTrue(states.filterKeys { it != stateId }.values.all { it.population.entries.none { e -> e.id == TurtleFamily.MOTHER } })
        assertTrue(editor.saveProject(f.bridge.catalog.parser))
        editor.editEnemyPlacement(editor.enemyPlacementsNear(144, 416).single(), null)
        assertTrue(editor.workingEnemies.isEmpty())
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
        assertTrue(editor.redo()); assertEquals(moved, f.bridge.enemies.sourceText())
    }

    @Test fun `source-owned Bang edits its middle core while keeping all three ordered records and one graphics transfer`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.addEnemy(BangChase.SPECIES, 128, 120)
        val placed = f.bridge.enemies.sourceText()
        val row = editor.enemyPlacementsNear(128, 120).single()
        assertEquals(2, row.index)
        assertEquals(BangChase.CORE, row.enemy.extra2)
        val changed = row.enemy.copy(x = 144, y = 128, initParam = 0x5678, extra1 = 0x80, extra3 = 0x0404, properties = 0xA180)
        editor.editEnemyPlacement(row, changed)
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val states = AsmEnemySource(moved).resources(room)
        val stateId = assertNotNull(editor.currentPlmStateId())
        val state = states.getValue(stateId)
        assertEquals(listOf(RomParser.EnemyEntry(BangChase.SPECIES, 144, 128, 0, 0x2000, extra2 = BangChase.ELECTRICITY), changed,
            RomParser.EnemyEntry(BangChase.SPECIES, 144, 128, 0, 0x2000, extra2 = BangChase.SHELL)), state.population.entries.takeLast(3))
        assertEquals(1, state.graphics.entries.count { it.speciesId == BangChase.SPECIES })
        assertTrue(states.filterKeys { it != stateId }.values.all { it.population.entries.none { e -> e.id == BangChase.SPECIES } })
        assertTrue(editor.saveProject(f.bridge.catalog.parser))
        editor.editEnemyPlacement(editor.enemyPlacementsNear(144, 128).single(), null)
        assertTrue(editor.workingEnemies.none { it.id == BangChase.SPECIES })
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
        assertTrue(editor.redo()); assertEquals(moved, f.bridge.enemies.sourceText())
    }

    @Test fun `source-owned Puromi saves its arc as one record and keeps other states and history intact`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.addEnemy(PuromiArc.SPECIES, 128, 160)
        val placed = f.bridge.enemies.sourceText()
        val row = editor.enemyPlacementsNear(128, 160).single()
        assertEquals(RomParser.EnemyEntry(PuromiArc.SPECIES, 128, 160, 0, 0x2000, extra2 = 0x4010, extra3 = 0x2001), row.enemy)
        val changed = row.enemy.copy(x = 144, y = 176, initParam = 0x5678, extra1 = 0x80, extra2 = 0x5030, extra3 = 0x7F00)
        editor.editEnemyPlacement(row, changed)
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val states = AsmEnemySource(moved).resources(room)
        val stateId = assertNotNull(editor.currentPlmStateId())
        val state = states.getValue(stateId)
        assertEquals(changed, state.population.entries.last())
        assertEquals(1, state.population.entries.count { it.id == PuromiArc.SPECIES })
        assertEquals(1, state.graphics.entries.count { it.speciesId == PuromiArc.SPECIES })
        assertTrue(states.filterKeys { it != stateId }.values.all { it.population.entries.none { e -> e.id == PuromiArc.SPECIES } })
        assertTrue(editor.saveProject(f.bridge.catalog.parser))
        editor.editEnemyPlacement(editor.enemyPlacementsNear(144, 176).single(), null)
        assertTrue(editor.workingEnemies.none { it.id == PuromiArc.SPECIES })
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
        assertTrue(editor.redo()); assertEquals(moved, f.bridge.enemies.sourceText())
    }

    @Test fun `source-owned Kzan keeps its collision follower and one graphics transfer through edits and history`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.addEnemy(KzanMotion.TOP, 128, 80)
        val placed = f.bridge.enemies.sourceText()
        val row = editor.enemyPlacementsNear(128, 80).single()
        editor.editEnemyPlacement(row, row.enemy.copy(x = 144, y = 96, extra2 = 0xAB20, extra3 = 0x5030))
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val states = AsmEnemySource(moved).resources(room)
        val stateId = assertNotNull(editor.currentPlmStateId())
        val selected = states.getValue(stateId)
        assertEquals(listOf(RomParser.EnemyEntry(KzanMotion.TOP, 144, 96, 0, 0xA800, extra2 = 0xAB20, extra3 = 0x5030),
            RomParser.EnemyEntry(KzanMotion.BOTTOM, 144, 104, 0, 0x0100)), selected.population.entries.takeLast(2))
        assertEquals(1, selected.graphics.entries.count { it.speciesId == KzanMotion.TOP })
        assertTrue(selected.graphics.entries.none { it.speciesId == KzanMotion.BOTTOM })
        assertTrue(states.filterKeys { it != stateId }.values.all { it.population.entries.none { e -> e.id == KzanMotion.TOP } })
        assertTrue(editor.saveProject(f.bridge.catalog.parser))
        editor.editEnemyPlacement(editor.enemyPlacementsNear(144, 96).single(), null)
        assertTrue(editor.workingEnemies.none { it.id == KzanMotion.TOP || it.id == KzanMotion.BOTTOM })
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
        assertTrue(editor.redo()); assertEquals(moved, f.bridge.enemies.sourceText())
    }

    @Test fun `source-owned Eye keeps its two fixed slots and independent watcher words through save and history`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.workingEnemies.toList().forEach(editor::removeEnemy)
        editor.addEnemy(EyeWatcher.SPECIES, 128, 120)
        val row = editor.enemyPlacementsNear(128, 120).single()
        assertEquals(0, row.index)
        val placed = f.bridge.enemies.sourceText()
        val mount = row.enemy.copy(x = 144, y = 112, extra3 = 0x8003)
        val watcher = requireNotNull(row.eye).copy(initParam = 0x1234, extra1 = 0x80, extra2 = 0xBEEF, extra3 = 0x5678)
        editor.editEnemyPlacement(row, mount, watcher)
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val states = AsmEnemySource(moved).resources(room)
        val stateId = assertNotNull(editor.currentPlmStateId())
        assertEquals(listOf(mount, watcher.copy(x = 144, y = 112)), states.getValue(stateId).population.entries)
        assertEquals(1, states.getValue(stateId).graphics.entries.count { it.speciesId == EyeWatcher.SPECIES })
        assertTrue(states.filterKeys { it != stateId }.values.all { it.population.entries.none { e -> e.id == EyeWatcher.SPECIES } })
        assertTrue(editor.saveProject(f.bridge.catalog.parser))
        editor.editEnemyPlacement(editor.enemyPlacementsNear(144, 112).single(), null)
        assertTrue(editor.workingEnemies.isEmpty())
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
        assertTrue(editor.redo()); assertEquals(moved, f.bridge.enemies.sourceText())
    }

    @Test fun `source-owned Dragon edits keep both records together and use one graphics entry`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.addEnemy(0xD4BF, 128, 144)
        val placed = f.bridge.enemies.sourceText()
        val pair = editor.enemyPlacementsNear(128, 144).single()
        editor.editEnemyPlacement(pair, pair.enemy.copy(y = 152))
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val states = AsmEnemySource(moved).resources(room)
        val stateId = assertNotNull(editor.currentPlmStateId())
        val state = states.getValue(stateId)
        assertEquals(listOf(RomParser.EnemyEntry(0xD4BF, 128, 152, 0, 0x2000),
            RomParser.EnemyEntry(0xD4BF, 128, 152, 2, 0x2400, extra2 = 1)), state.population.entries.takeLast(2))
        assertEquals(1, state.graphics.entries.count { it.speciesId == 0xD4BF })
        assertTrue(states.filterKeys { it != stateId }.values.all { s -> s.population.entries.none { it.id == 0xD4BF } })
        editor.editEnemyPlacement(editor.enemyPlacementsNear(128, 152).single(), null)
        assertTrue(editor.workingEnemies.none { it.id == 0xD4BF })
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
    }

    @Test fun `source-owned Geruta edits synchronize flames and undo the whole pair`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.addEnemy(0xD2FF, 128, 64)
        val placed = f.bridge.enemies.sourceText()
        val pair = editor.enemyPlacementsNear(128, 64).single()
        editor.editEnemyPlacement(pair, pair.enemy.copy(y = 80, properties = 0x2800))
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val states = AsmEnemySource(moved).resources(room)
        val stateId = assertNotNull(editor.currentPlmStateId())
        val state = states.getValue(stateId)
        assertEquals(listOf(RomParser.EnemyEntry(0xD2FF, 128, 80, 0, 0x2800),
            RomParser.EnemyEntry(0xD2FF, 128, 80, 5, 0x2C00, extra2 = 0x8000)), state.population.entries.takeLast(2))
        assertEquals(1, state.graphics.entries.count { it.speciesId == 0xD2FF })
        assertTrue(states.filterKeys { it != stateId }.values.all { s -> s.population.entries.none { it.id == 0xD2FF } })
        editor.editEnemyPlacement(editor.enemyPlacementsNear(128, 80).single(), null)
        assertTrue(editor.workingEnemies.none { it.id == 0xD2FF })
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
    }

    @Test fun `source-owned Hibashi edits synchronize the damage hitbox and preserve one graphics entry`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.addEnemy(0xE07F, 128, 176)
        val placed = f.bridge.enemies.sourceText()
        val pair = editor.enemyPlacementsNear(128, 176).single()
        editor.editEnemyPlacement(pair, pair.enemy.copy(y = 192, extra2 = 32))
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val stateId = assertNotNull(editor.currentPlmStateId())
        val states = AsmEnemySource(moved).resources(room)
        val state = states.getValue(stateId)
        assertEquals(listOf(RomParser.EnemyEntry(0xE07F, 128, 192, 0, 0x2500, extra2 = 32),
            RomParser.EnemyEntry(0xE07F, 128, 192, 0, 0x2100, extra3 = 1)), state.population.entries.takeLast(2))
        assertEquals(1, state.graphics.entries.count { it.speciesId == 0xE07F })
        assertTrue(states.filterKeys { it != stateId }.values.all { s -> s.population.entries.none { it.id == 0xE07F } })
        editor.editEnemyPlacement(editor.enemyPlacementsNear(128, 192).single(), null)
        assertTrue(editor.workingEnemies.none { it.id == 0xE07F })
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
    }

    @Test fun `source-owned Kihunter edits keep the matching wing species and one graphics transfer per color`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        for ((color, id) in listOf(0xEABF, 0xEB3F, 0xEBBF).withIndex()) {
            val x = 128 + color * 64
            editor.addEnemy(id, x, 80)
            val placed = f.bridge.enemies.sourceText()
            assertTrue(editor.workingEnemies.any { it.id == id }, editor.statusMessage)
            val pair = editor.enemyPlacementsNear(x, 80).single()
            editor.editEnemyPlacement(pair, pair.enemy.copy(y = 96, extra2 = 0xFFFF))
            val moved = f.bridge.enemies.sourceText()
            val room = f.project.rooms.getValue("91F8")
            val stateId = assertNotNull(editor.currentPlmStateId())
            val states = AsmEnemySource(moved).resources(room)
            val state = states.getValue(stateId)
            assertEquals(listOf(RomParser.EnemyEntry(id, x, 96, 0, 0x2800, extra2 = 0xFFFF),
                RomParser.EnemyEntry(id + 0x40, x, 96, 0, 0x2C00, extra2 = 0x20)), state.population.entries.takeLast(2))
            assertEquals(1, state.graphics.entries.count { it.speciesId == id })
            assertTrue(state.graphics.entries.none { it.speciesId == id + 0x40 })
            assertTrue(states.filterKeys { it != stateId }.values.all { s -> s.population.entries.none { it.id == id } })
            editor.editEnemyPlacement(editor.enemyPlacementsNear(x, 96).single(), null)
            assertTrue(editor.workingEnemies.none { it.id == id || it.id == id + 0x40 })
            assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
            assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
        }
    }

    @Test fun `source-owned Evir placement keeps three distinct parts and one graphics transfer through history`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.addEnemy(0xE63F, 128, 96)
        val placed = f.bridge.enemies.sourceText()
        val triple = editor.workingEnemies.takeLast(3)
        assertEquals(listOf(0xE63F, 0xE63F, 0xE67F), triple.map { it.id })
        val row = editor.enemyPlacementsNear(128, 96).single()
        editor.editEnemyPlacement(row, row.enemy.copy(x = 144, y = 112, extra3 = 0x180C))
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val stateId = assertNotNull(editor.currentPlmStateId())
        val states = AsmEnemySource(moved).resources(room)
        val state = states.getValue(stateId)
        assertEquals(triple.mapIndexed { index, entry -> entry.copy(x = 144, y = 112, extra3 = if (index == 0) 0x180C else 0) },
            state.population.entries.takeLast(3))
        assertEquals(1, state.graphics.entries.count { it.speciesId == 0xE63F })
        assertTrue(state.graphics.entries.none { it.speciesId == 0xE67F })
        assertTrue(states.filterKeys { it != stateId }.values.all { s -> s.population.entries.none { it.id in setOf(0xE63F, 0xE67F) } })
        editor.editEnemyPlacement(editor.enemyPlacementsNear(144, 112).single(), null)
        assertTrue(editor.workingEnemies.none { it.id in setOf(0xE63F, 0xE67F) })
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
        assertTrue(editor.redo()); assertEquals(moved, f.bridge.enemies.sourceText())
    }

    @Test fun `source-owned Puu placement keeps balloon before body and shares one graphics transfer through history`() = runBlocking<Unit> {
        val f = fixture()
        val editor = f.editor()
        editor.addEnemy(0xE8BF, 128, 176)
        assertEquals(listOf(1, 0), editor.workingEnemies.takeLast(2).map { it.extra2 })
        val placed = f.bridge.enemies.sourceText()
        val row = editor.enemyPlacementsNear(128, 176).single()
        editor.editEnemyPlacement(row, row.enemy.copy(x = 144, y = 192, properties = 0x2400, extra3 = 80))
        val moved = f.bridge.enemies.sourceText()
        val room = f.project.rooms.getValue("91F8")
        val stateId = assertNotNull(editor.currentPlmStateId())
        val states = AsmEnemySource(moved).resources(room)
        val state = states.getValue(stateId)
        assertEquals(listOf(RomParser.EnemyEntry(0xE8BF, 144, 192, 0, 0x2400, extra2 = 1, extra3 = 80),
            RomParser.EnemyEntry(0xE8BF, 144, 192, 0, 0x2000)), state.population.entries.takeLast(2))
        assertEquals(1, state.graphics.entries.count { it.speciesId == 0xE8BF })
        assertTrue(states.filterKeys { it != stateId }.values.all { s -> s.population.entries.none { it.id == 0xE8BF } })
        editor.editEnemyPlacement(editor.enemyPlacementsNear(144, 192).single(), null)
        assertTrue(editor.workingEnemies.none { it.id == 0xE8BF })
        assertTrue(editor.undo()); assertEquals(moved, f.bridge.enemies.sourceText())
        assertTrue(editor.undo()); assertEquals(placed, f.bridge.enemies.sourceText())
        assertTrue(editor.redo()); assertEquals(moved, f.bridge.enemies.sourceText())
    }

    @Test fun `invalid draft retains last valid preview stays saveable and blocks stale GUI overwrite`() = runBlocking<Unit> {
        val f = fixture(); val editor = f.editor()
        assertTrue(editor.ensureEnemySource("Test"))
        val before = f.bridge.enemies.sourceText()
        val invalid = before.replace("db \$07 ; Required kills", "db \$100 ; Required kills")
        f.workspace.replaceProjectSource(ENEMY_SOURCE_FILE, before, invalid)
        editor.refreshLinkedPlms()
        assertNotNull(editor.enemyPreviewProblem); assertEquals(actor, editor.workingEnemies.first())
        assertNull(editor.enemyGraphicsSlots(), "Last-valid source cannot establish placement capacity")
        editor.updateEnemy(actor, actor.copy(x = 60))
        assertEquals(invalid, f.bridge.enemies.sourceText())
        assertTrue(f.workspace.saveAllSources()); assertEquals(invalid, f.bridge.enemies.sourceText())
    }

    @Test fun `typed placement emits both banks complete pointers and protects native data edits`() = runBlocking<Unit> {
        val f = fixture(); val editor = f.editor()
        editor.addEnemy(0xD47F, 64, 72)
        editor.addEnemy(0xD6FF, 112, 80)
        val beforeSwarm = f.bridge.enemies.sourceText()
        editor.addEnemy(0xF213, 200, 120)
        val originalSwarm = f.bridge.enemies.sourceText()
        assertTrue(editor.undo()); assertEquals(beforeSwarm, f.bridge.enemies.sourceText())
        assertTrue(editor.redo()); assertEquals(originalSwarm, f.bridge.enemies.sourceText())
        val swarm = editor.enemyPlacementsNear(200, 120).single()
        editor.editEnemyPlacement(swarm, swarm.enemy.copy(x = 184, extra3 = 0x2020))
        val movedSwarm = f.bridge.enemies.sourceText()
        editor.editEnemyPlacement(editor.enemyPlacementsNear(184, 120).single(), null)
        assertEquals(4, editor.workingEnemies.size)
        assertTrue(editor.undo()); assertEquals(movedSwarm, f.bridge.enemies.sourceText())
        val room = f.project.rooms.getValue("91F8")
        val inputs = mapOf(room.roomId to AsmEnemySource(f.bridge.enemies.sourceText()).resources(room))
        val stateId = requireNotNull(editor.currentPlmStateId())
        val expected = listOf(
            RomParser.EnemyEntry(0xD47F, 64, 72, 0, 0x2000, extra2 = 16),
            RomParser.EnemyEntry(0xD6FF, 112, 80, 0, 0x2000, extra2 = 16, extra3 = 0x0210),
        ) + List(5) { i -> RomParser.EnemyEntry(0xF213, 184, 120, 0, 0x6800, extra3 = if (i == 0) 0x2020 else 0x2000) }
        val selected = inputs.getValue(room.roomId).getValue(stateId)
        assertEquals(expected, selected.population.entries.drop(2))
        assertEquals(1, selected.graphics.entries.count { it.speciesId == 0xF213 })
        assertTrue(inputs.getValue(room.roomId).filterKeys { it != stateId }.values.all { it.population.entries.none { e -> e.id == 0xF213 } })
        val parser = f.bridge.catalog.parser
        val planned = requireNotNull(RomExporter(f.project, parser, {}, {}, sourceEnemies = inputs).build())
        val materialized = AsmSourceRoomMaterializer().materialize(f.project, planned.writeReport, planned.resultRom, sourceEnemies = inputs)
        assertEquals(4, materialized.enemyTables.size)
        assertEquals(4, materialized.enemyTables.sumOf { it.pointerOffsets.size })
        assertContains(materialized.source, "%${inputs.getValue(room.roomId).getValue(editor.currentPlmStateId()!!).population.identity}()")
        for (table in materialized.enemyTables) {
            assertEquals(table.bank, pcToSnesLoRom(table.pcOffset)!! ushr 16)
            table.claims().forEach { assertContentEquals(it.bytes, planned.resultRom.copyOfRange(it.pcOffset, it.endExclusive)) }
        }
        protectEnemyBaseline(f.project, parser, parser)
        val corrupt = parser.copyRomData().also { it[0x108800 + 2]++ }
        assertFailsWith<IllegalArgumentException> { protectEnemyBaseline(f.project, parser, RomParser(corrupt)) }
        assertNull(RomExporter(f.project, parser, {}, {}).build(), "ROM-only export cannot ignore source ownership")
    }

    @Test fun `strict readers reject missing stops and malformed records before adoption`() {
        val rom = ByteArray(0x300000)
        assertFails { readSourceEnemyPopulation(RomParser(rom), 0xFFF8, "truncated") }
        assertFails { readSourceEnemyGraphics(RomParser(rom), 0xFFFE, "truncated") }
        assertFails { SourceEnemyPopulation("bad", listOf(actor.copy(extra3 = 0x10000)), 0) }
        assertFails { SourceEnemyPopulation("too many", List(33) { actor }, 0) }
        assertEquals(32 * 16 + 3, SourceEnemyPopulation("full", List(32) { actor }, 0).bytes().size)
        assertFails { SourceEnemyGraphics("bad", List(5) { RomParser.EnemyGfxEntry(actor.id, 1) }) }
        assertFails { SourceEnemyGraphics("bad", listOf(RomParser.EnemyGfxEntry(actor.id, 8))) }
    }

    @Test fun `native GFX tables satisfy the checked engine transfer contract`() {
        val parser = TestRomHelper.requireRomParser()
        val pointers = parser.roomCatalog.rooms.flatMap { info -> parser.parseRoomStatesWithData(info.getRoomIdAsInt()).map { it.enemyGfxPtr } }.distinct()
        for (pointer in pointers) {
            val graphics = readSourceEnemyGraphics(parser, pointer, "GFX ${pointer.toString(16)}")
            validateEnemyGraphicsTransfers(parser, graphics)
        }
        val populations = parser.roomCatalog.rooms.flatMap { info -> parser.parseRoomStatesWithData(info.getRoomIdAsInt()).map { it.enemySetPtr } }.distinct()
        populations.forEach { readSourceEnemyPopulation(parser, it, "Population ${it.toString(16)}") }
    }

    @Test fun `shared raw edits affect every alias while GUI detach retains notes literals and original text`() = runBlocking {
        val f = fixture(); f.bridge.enemies.migrate(0x91F8, "Test")
        val room = f.project.rooms.getValue("91F8")
        val before = f.bridge.enemies.sourceText()
        val styled = before.replace("\$0028, \$0038", "40, \$0038")
            .replace(Regex("(; Actor 0:[^\\r\\n]*)"), "${'$'}1 | my first actor")
        f.workspace.replaceProjectSource(ENEMY_SOURCE_FILE, before, styled)
        val edit = styled.replace("40, \$0038", "44, \$0038")
        f.workspace.replaceProjectSource(ENEMY_SOURCE_FILE, styled, edit)
        room.states.forEach { assertEquals(44, f.bridge.enemies.view(room.roomId, it.id).resource!!.population.entries.first().x) }
        val state = room.states.last().id
        f.bridge.enemies.edit(room.roomId, state) { entries -> entries.toMutableList().also { it[0] = it[0].copy(extra2 = 3) } }
        val result = f.bridge.enemies.sourceText()
        assertContains(result, "dw \$D13F, 44, \$0038", message = "Unchanged authored literal spelling must survive GUI edits")
        assertTrue(result.startsWith("; immutable original population context\r\n"))
        assertContains(result, "my first actor")
        assertEquals(0x9ABC, f.bridge.enemies.view(room.roomId, room.states.first().id).resource!!.population.entries.first().extra2)
        assertEquals(3, f.bridge.enemies.view(room.roomId, state).resource!!.population.entries.first().extra2)
    }

    @Test fun `raw missing GFX and zero or overflowing transfers fail instead of inferring pixel aliases`() = runBlocking<Unit> {
        val f = fixture(); f.bridge.enemies.migrate(0x91F8, "Test")
        val room = f.project.rooms.getValue("91F8")
        val state = room.states.last().id
        assertNull(f.bridge.enemies.view(room.roomId, state).problem)
        val before = f.bridge.enemies.sourceText()
        val missing = before.lineSequence().filterNot { it.startsWith("    dw \$D13F, \$0001 ; GFX:") }.joinToString("\n")
        assertNotEquals(before, missing)
        f.workspace.replaceProjectSource(ENEMY_SOURCE_FILE, before, missing)
        assertNotNull(f.bridge.enemies.view(room.roomId, state).problem)
        val parser = f.bridge.catalog.parser
        assertFails { validateEnemyGraphicsTransfers(parser, SourceEnemyGraphics("zero", listOf(RomParser.EnemyGfxEntry(0xD73F, 1)))) }
        val rom = parser.copyRomData()
        val oldPc = parser.snesToPc(0xA0D13F); val newPc = parser.snesToPc(0xA0D17F)
        rom.copyInto(rom, newPc + 54, oldPc + 54, oldPc + 57)
        val baseline = SourceEnemyGraphics("gfx", listOf(RomParser.EnemyGfxEntry(actor.id, 1)))
        val aliased = completeEnemyGraphics(RomParser(rom), listOf(actor, actor.copy(id = 0xD17F)), listOf(actor), baseline, baseline)
        assertEquals(listOf(actor.id, 0xD17F), aliased.entries.map { it.speciesId }, "Runtime species lookup does not resolve GRAPHADR aliases")
        rom[oldPc] = 8; rom[oldPc + 1] = 0x20
        assertFails { validateEnemyGraphicsTransfers(RomParser(rom), baseline) }
    }

    @Test fun `declared custom GFX completes against an empty base ROM header`() = runBlocking {
        val f = fixture()
        val parser = f.bridge.catalog.parser
        val customId = 0xF7D3
        val custom = actor.copy(id = customId)
        val baseline = SourceEnemyGraphics("gfx", listOf(RomParser.EnemyGfxEntry(actor.id, 1)))
        assertFails {
            completeEnemyGraphics(parser, listOf(actor, custom), listOf(actor), baseline, baseline)
        }
        val completed = completeEnemyGraphics(
            parser,
            listOf(actor, custom),
            listOf(actor),
            baseline,
            baseline,
            mapOf(customId to 0x1000),
        )
        assertEquals(listOf(actor.id, customId), completed.entries.map(RomParser.EnemyGfxEntry::speciesId))
        validateEnemyGraphicsTransfers(parser, completed, mapOf(customId to 0x1000))
    }

    @Test fun `new states inherit paired tables and source cleanup removes unreferenced wrappers`() = runBlocking {
        val f = fixture(); val editor = f.editor(); assertTrue(editor.ensureEnemySource("Test"))
        val room = f.project.rooms.getValue("91F8")
        val template = editor.currentPlmStateId()!!
        val added = editor.addRoomState(template, projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0x0B), f.bridge.catalog.parser)
        assertEquals(f.bridge.enemies.view(room.roomId, template).resource, f.bridge.enemies.view(room.roomId, added).resource)
        editor.switchRoomState(added, f.bridge.catalog.parser)
        editor.updateEnemy(actor, actor.copy(x = 70))
        assertEquals(actor, f.bridge.enemies.view(room.roomId, template).resource!!.population.entries.first())
        editor.deleteRoomState(added, f.bridge.catalog.parser)
        assertTrue(f.workspace.saveAllSources())
        assertFalse(AsmEnemySource(f.bridge.enemies.sourceText()).hasState(room.roomId, added))
        assertEquals(1, Regex("(?m)^macro SmeditEnemies_91F8_Population_").findAll(f.bridge.enemies.sourceText()).count())
    }

    @Test fun `headered allocation claims use body offsets and missing or competing inputs fail closed`() = runBlocking<Unit> {
        val f = fixture(); f.bridge.enemies.migrate(0x91F8, "Test")
        val room = f.project.rooms.getValue("91F8")
        val inputs = mapOf(room.roomId to AsmEnemySource(f.bridge.enemies.sourceText()).resources(room))
        val headered = ByteArray(512) + f.bridge.catalog.parser.copyRomData()
        val file = File(directory, "headered.smc").apply { writeBytes(headered) }
        val project = f.project.copy(romPath = file.path)
        val result = requireNotNull(RomExporter(project, RomParser(headered), {}, {}, sourceEnemies = inputs).build())
        val materialization = AsmSourceRoomMaterializer().materialize(project, result.writeReport, result.resultRom, sourceEnemies = inputs)
        materialization.enemyTables.forEach { table -> table.claims().forEach { claim ->
            assertContentEquals(claim.bytes, result.resultRom.copyOfRange(512 + claim.pcOffset, 512 + claim.endExclusive))
        } }
        val data = headered.copyOf()
        assertFails { ProjectRoomExporter(project, RomParser(headered), data).exportRooms() }
        assertContentEquals(headered, data)
        room.enemyChanges += EnemyChange("add", actor.id, 100, 120)
        assertFails { AsmEnemySource(f.bridge.enemies.sourceText()).resources(room) }
    }

    @Test fun `custom record macros block ownership without discarding a draft or changing GUI values`() = runBlocking {
        val f = fixture(); val editor = f.editor(); assertTrue(editor.ensureEnemySource("Test"))
        val original = f.workspace.projectSourceText("macros.asm")
        val changed = original + "\nmacro EnemyHeader(Value)\n    db <Value>\nendmacro\n"
        f.workspace.replaceProjectSource("macros.asm", original, changed)
        editor.refreshLinkedPlms()
        assertContains(editor.enemyPreviewProblem.orEmpty(), "custom record layout")
        val before = f.bridge.enemies.sourceText()
        editor.updateEnemy(actor, actor.copy(x = 90))
        assertEquals(before, f.bridge.enemies.sourceText())
        assertEquals(actor, editor.workingEnemies.first())
        assertTrue(f.workspace.saveAllSources())
        assertEquals(changed, f.workspace.projectSourceText("macros.asm"))
    }

    @Test fun `ROM only editing retains its delta exporter and cannot overwrite a malformed source owned project`() = runBlocking {
        val f = fixture()
        f.project.asmWorkspace.enabled = false; f.project.asmWorkspace.buildMode = ProjectRomBuildMode.PATCHED_ROM
        val editor = f.editor()
        val before = f.bridge.enemies.sourceText()
        val changed = actor.copy(x = 72, extra1 = 0x0101)
        editor.updateEnemy(actor, changed)
        assertEquals(before, f.bridge.enemies.sourceText())
        assertFalse(editor.hasManagedEnemies())
        val result = requireNotNull(RomExporter(f.project, f.bridge.catalog.parser, {}, {}).build())
        val built = RomParser(result.resultRom)
        val room = built.readRoomHeader(0x91F8)!!
        assertEquals(changed, built.parseEnemyPopulation(room.enemySetPtr).first())
        f.project.asmWorkspace.enabled = true; f.project.asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        assertTrue(editor.ensureEnemySource("Test"))
        val source = f.bridge.enemies.sourceText()
        f.project.asmWorkspace.buildMode = ProjectRomBuildMode.PATCHED_ROM // Malformed external metadata, not a permitted mode switch.
        editor.addEnemy(actor.id, 10, 10)
        assertEquals(source, f.bridge.enemies.sourceText())
        assertTrue(f.project.rooms.getValue("91F8").enemyChanges.isEmpty())
        assertContains(editor.statusMessage, "requires ASM mode")
    }

    @Test fun `identical overlapping actors retain slot identity and revision projections are reused`() = runBlocking {
        val f = fixture(); val editor = f.editor(); assertTrue(editor.ensureEnemySource("Test"))
        editor.addEnemy(actor.id, actor.x, actor.y, actor.initParam, actor.properties)
        editor.updateEnemy(editor.workingEnemies.last(), actor)
        assertEquals(actor, editor.workingEnemies.first())
        assertEquals(actor, editor.workingEnemies.last())
        editor.updateEnemy(editor.workingEnemies.last(), actor.copy(extra3 = 3))
        assertEquals(actor, editor.workingEnemies.first())
        assertEquals(3, editor.workingEnemies.last().extra3)
        editor.updateEnemy(editor.workingEnemies.last(), actor)
        editor.removeEnemy(editor.workingEnemies.last())
        assertEquals(listOf(actor, actor.copy(x = 80)), editor.workingEnemies)
        val room = f.project.rooms.getValue("91F8")
        val source = AsmEnemySource(f.bridge.enemies.sourceText())
        val state = editor.currentPlmStateId()!!
        assertSame(source.resources(room).getValue(state), source.resources(room).getValue(state))
    }
}
