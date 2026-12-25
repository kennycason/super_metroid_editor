package com.supermetroid.editor.ui

import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import com.supermetroid.editor.asm.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.*

class MusicTrackRemovalTest {
    @TempDir lateinit var directory: File
    private val surface = SpcData.KNOWN_TRACKS.single { it.songSet == 0x0C }
    private val replacement = SpcData.KNOWN_TRACKS.single { it.songSet == 0x15 }
    private val title = SpcData.KNOWN_TRACKS.first()

    private fun context(): Pair<RomParser, EditorState> {
        val file = File(directory, "base.sfc").apply { writeBytes(TestRomHelper.requireRomBytes()) }
        return RomParser(file.readBytes()) to EditorState().apply { testMode = true; initForRom(file.path) }
    }

    @Test fun `disable repoints conditional assignments and undo redo restore exact overrides and original edit`() {
        val (parser, editor) = context()
        val room = editor.project.getOrCreateRoom(0x91F8)
        val states = room.ensureStateManifest(parser)
        assertTrue(states.size >= 3)
        room.stateDataChange = StateDataChange(musicData = surface.songSet, musicTrack = surface.playIndex)
        states[0].stateDataChange = StateDataChange(musicData = 0, musicTrack = 0)
        states[1].stateDataChange = StateDataChange(bgScrolling = 0x0101)
        val original = states.map { it.stateDataChange }
        val key = MusicTrackEdit.key(surface.songSet, surface.playIndex)
        val edit = MusicEditConversion.toProjectEdit(surface, NspcSequence.Song(looping = true))
        editor.setMusicEdit(key, edit)
        val review = MusicTrackRemoval.review(editor, parser, surface)
        assertEquals(1, editor.project.rooms.size)
        assertTrue(review.uses.any { it.target.roomId != room.roomId })
        val local = review.uses.filter { it.target.roomId == room.roomId }
        assertEquals(states.drop(1).map { it.id }, local.map { it.target.stateId })
        val check = review.checkCapacity()
        assertFailsWith<IllegalArgumentException> { check.plan(emptyMap()) }
        assertFailsWith<IllegalArgumentException> { check.plan(review.uses.associate { it.target to surface.id }) }
        val action = check.plan(review.uses.associate { it.target to if (it == local.first()) title.id else replacement.id })
        editor.applyMusicTrackRemoval(action)
        assertNull(room.stateDataChange)
        assertEquals(original[0], states[0].stateDataChange)
        assertEquals(original[1]!!.copy(musicData = title.songSet, musicTrack = title.playIndex), states[1].stateDataChange)
        assertEquals(replacement.songSet, states.last().stateDataChange?.musicData)
        assertFalse(surface in MusicCatalog.tracks(editor.project))
        assertEquals(edit, editor.project.archivedMusicTracks.single().edit)
        assertNull(editor.project.musicEdits[key])
        assertTrue(editor.undo())
        assertEquals(original, states.map { it.stateDataChange })
        assertEquals(edit, editor.project.musicEdits[key])
        assertEquals(1, editor.project.rooms.size)
        assertTrue(editor.redo())
        val file = File(directory, "disabled.smedit")
        assertTrue(ProjectFileService.saveProject(editor.project, file.path, null, false, {}))
        val loaded = ProjectFileService.loadProject(file)
        assertEquals(editor.project.archivedMusicTracks, loaded.archivedMusicTracks)
        assertFalse(surface in MusicCatalog.tracks(loaded))
        val logs = mutableListOf<String>()
        val result = assertNotNull(ProjectFileService.buildRom(loaded, parser, logs::add, logs::add, ""), logs.takeLast(12).joinToString("\n"))
        val built = RomParser(result.resultRom)
        val written = built.parseRoomStatesWithData(room.roomId)
        assertEquals(0, written[0].musicData)
        assertEquals(title.songSet, written[1].musicData)
        assertEquals(replacement.songSet, written.last().musicData)
        loaded.rooms.getValue("91F8").states[1].stateDataChange = StateDataChange(musicData = surface.songSet, musicTrack = surface.playIndex)
        assertNull(ProjectFileService.buildRom(loaded, parser, logs::add, logs::add, ""))
        assertTrue(logs.any { "uses removed music" in it })
        editor.applyMusicTrackRemoval(MusicTrackRemoval.review(editor, parser, surface, true).checkCapacity().plan(emptyMap()))
        assertTrue(surface in MusicCatalog.tracks(editor.project))
        assertEquals(edit, editor.project.musicEdits[key])
        assertEquals(title.songSet, states[1].stateDataChange?.musicData)
        assertTrue(editor.undo())
        assertFalse(surface in MusicCatalog.tracks(editor.project))
        assertTrue(editor.redo())
    }

    @Test fun `authored arrangement survives save hidden while its slot and memory can be reused`() {
        val (parser, editor) = context()
        val created = MusicCreation.plan(parser, editor.project, "New theme", 3, "Independent", title)
        editor.applyMusicCreation(created)
        val track = created.track
        val key = MusicTrackEdit.key(track.songSet, track.playIndex)
        val edit = MusicEditConversion.toProjectEdit(track, MusicCatalog.baseline(editor.project, track.songSet, track.playIndex)!!)
        editor.setMusicEdit(key, edit)
        val room = editor.project.getOrCreateRoom(0x91F8)
        room.stateDataChange = StateDataChange(musicData = track.songSet, musicTrack = track.playIndex)
        val review = MusicTrackRemoval.review(editor, parser, track)
        val check = review.checkCapacity()
        assertTrue(check.afterBytes > assertNotNull(check.beforeBytes))
        editor.applyMusicTrackRemoval(check.plan(review.uses.associate { it.target to replacement.id }))
        assertFalse(track in MusicCatalog.tracks(editor.project))
        assertTrue(editor.project.musicTracks.isEmpty())
        assertTrue(editor.undo())
        assertEquals(edit, editor.project.musicEdits[key])
        assertTrue(editor.redo())
        val file = File(directory, "archived.smedit")
        assertTrue(ProjectFileService.saveProject(editor.project, file.path, null, false, {}))
        val loaded = ProjectFileService.loadProject(file)
        assertEquals(created.after.musicTracks[key], loaded.archivedMusicTracks.single().definition)
        assertEquals(edit, loaded.archivedMusicTracks.single().edit)
        val next = MusicCreation.plan(parser, loaded, "Replacement", track.songSet, null, null)
        assertEquals(track.id, next.track.id)
        assertFalse(MusicCatalog.removed(next.after, track.songSet, track.playIndex))
        assertEquals(next.track, MusicCatalog.tracks(next.after).last())
        assertEquals(edit, next.after.archivedMusicTracks.single().edit)
    }

    @Test fun `new dependencies and stale room fields prevent destructive transitions`() {
        val (parser, editor) = context()
        val review = MusicTrackRemoval.review(editor, parser, title)
        val action = review.checkCapacity().plan(review.uses.associate { it.target to replacement.id })
        val room = editor.project.getOrCreateRoom(0x91F8)
        room.stateDataChange = StateDataChange(musicData = title.songSet, musicTrack = title.playIndex)
        assertFailsWith<IllegalArgumentException> { editor.applyMusicTrackRemoval(action) }
        assertTrue(editor.project.archivedMusicTracks.isEmpty())
        val updated = MusicTrackRemoval.review(editor, parser, title)
        editor.applyMusicTrackRemoval(updated.checkCapacity().plan(updated.uses.associate { it.target to replacement.id }))
        val state = room.states.first()
        state.stateDataChange = StateDataChange(musicData = surface.songSet, musicTrack = surface.playIndex)
        assertFalse(editor.undo())
        assertEquals(surface.songSet, state.stateDataChange?.musicData)
        assertTrue(MusicCatalog.removed(editor.project, title.songSet, title.playIndex))
    }

    @Test fun `a room default can be retired without changing a partial state override or a bank only command`() {
        val (parser, editor) = context()
        val room = editor.project.getOrCreateRoom(0x91F8)
        val states = room.ensureStateManifest(parser)
        val common = StateDataChange(tileset = 1, musicData = title.songSet, musicTrack = title.playIndex)
        room.stateDataChange = common
        states[0].stateDataChange = StateDataChange(musicData = 0)
        states[1].stateDataChange = StateDataChange(musicTrack = 0)
        val review = MusicTrackRemoval.review(editor, parser, title)
        assertTrue(review.uses.none { it.target.stateId in listOf(states[0].id, states[1].id) && it.target.roomId == room.roomId })
        editor.applyMusicTrackRemoval(review.checkCapacity().plan(review.uses.associate { it.target to replacement.id }))
        assertEquals(StateDataChange(tileset = 1), room.stateDataChange)
        assertEquals(StateDataChange(musicData = 0, musicTrack = title.playIndex), states[0].stateDataChange)
        assertEquals(StateDataChange(musicData = title.songSet, musicTrack = 0), states[1].stateDataChange)
        assertTrue(editor.undo())
        assertEquals(common, room.stateDataChange)
        assertEquals(StateDataChange(musicData = 0), states[0].stateDataChange)
        assertEquals(StateDataChange(musicTrack = 0), states[1].stateDataChange)
    }

    @Test fun `a disabled pointer stays silent and sibling playback survives reallocation`() {
        val (parser, editor) = context()
        val old = MusicBankResolver.resolve(parser, editor.project, 3).ram
        val review = MusicTrackRemoval.review(editor, parser, title)
        editor.applyMusicTrackRemoval(review.checkCapacity().plan(review.uses.associate { it.target to replacement.id }))
        val next = MusicCreation.plan(parser, editor.project, "New theme", 3, null, null)
        assertNotEquals(title.playIndex, next.track.playIndex)
        val song = MusicBankResolver.resolve(parser, next.after, 3).ram
        assertEquals(NspcSequence.parse(old, 6), NspcSequence.parse(song, 6))
        val rom = parser.copyRomData()
        MusicRomExporter(next.after, {}).applyMusicEditsToRom(rom)
        NativeMusicUploadFixture(File(directory, "native"), rom).use { runtime ->
            runtime.queueBank(3)
            runtime.play(5)
            assertTrue(runtime.frames(120).all { it == 0.toShort() })
            runtime.play(6)
            assertTrue(runtime.frames(180).any { it != 0.toShort() })
        }
    }

    @Test fun `disabling a clone source keeps its existing upload while the authored bank remains independent`() {
        val (parser, editor) = context()
        val clone = MusicCreation.plan(parser, editor.project, "New music", surface.songSet, "Frozen palette", null)
        editor.applyMusicCreation(clone)
        val review = MusicTrackRemoval.review(editor, parser, surface)
        val check = review.checkCapacity()
        assertTrue(check.afterBytes > assertNotNull(check.beforeBytes))
        editor.applyMusicTrackRemoval(check.plan(review.uses.associate { it.target to clone.track.id }))
        val rom = parser.copyRomData()
        MusicRomExporter(editor.project, {}).applyMusicEditsToRom(rom)
        val built = RomParser(rom)
        assertEquals(SpcData.readSongSetPointer(parser, surface.songSet), SpcData.readSongSetPointer(built, surface.songSet))
        assertNotEquals(SpcData.readSongSetPointer(built, surface.songSet), SpcData.readSongSetPointer(built, clone.track.songSet))
        for (set in listOf(surface.songSet, clone.track.songSet)) {
            val actual = SpcData.buildInitialSpcRam(built).also { SpcData.applyTransferBlocks(it, SpcData.findSongSetTransferData(built, set)) }
            assertContentEquals(MusicBankResolver.resolve(parser, editor.project, set).ram, actual)
        }
    }

    @Test fun `restore refuses to overwrite a new song table cell and Tourian requires review`() {
        val (parser, editor) = context()
        val sensitive = MusicTrackRemoval.review(editor, parser, SpcData.KNOWN_TRACKS.first { it.songSet == 0x1E })
        val choices = sensitive.uses.associate { it.target to replacement.id }
        val capacity = sensitive.checkCapacity()
        assertFailsWith<IllegalArgumentException> { capacity.plan(choices) }
        capacity.plan(choices, acknowledgeTourian = true)
        val brinstar = SpcData.KNOWN_TRACKS.single { it.songSet == 0x0F }
        val review = MusicTrackRemoval.review(editor, parser, brinstar)
        editor.applyMusicTrackRemoval(review.checkCapacity().plan(review.uses.associate { it.target to replacement.id }))
        val new = MusicCreation.plan(parser, editor.project, "Now in slot six", 0x0F, null, null)
        assertEquals(6, new.track.playIndex)
        editor.applyMusicCreation(new)
        val saved = MusicBankTransitions.snapshot(editor.project)
        assertFailsWith<IllegalArgumentException> { MusicTrackRemoval.review(editor, parser, brinstar, true).checkCapacity() }
        assertTrue(MusicCreation.sameMusic(saved, editor.project))
    }

    @Test fun `source managed and project rooms participate in one checked transition`() = runBlocking<Unit> {
        val fixture = AsmProjectTestFixture.synthetic(directory, TestRomHelper.requireRomBytes())
        val base = RomParser(fixture.rom)
        val owner = SmEditProject(fixture.romFile.path).apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        }
        val editor = EditorState().apply { testMode = true; initForProject(fixture.projectFile, owner) }
        val workspace = AsmWorkspaceState().apply { bindProject(fixture.projectFile.path, true) }
        val bridge = editor.bindRoomSources(AsmPlmSourceCatalog("", "", emptyMap(), base, emptyMap()), workspace)
        val seed = editor.createNewRoom(NewRoomCreationRequest("New room", false, area = 1, mapX = 40, mapY = 20,
            width = 1, height = 1, tileset = 0), base)
        val parser = editor.prepareWorkspaceParser(base)
        val music = StateDataChange(musicData = title.songSet, musicTrack = title.playIndex)
        val room = owner.getOrCreateRoom(0x91F8)
        room.stateDataChange = music
        owner.getOrCreateRoom(seed.previewRoomId).stateDataChange = music
        bridge.properties.migrate(room.roomId, "Landing Site")
        val original = bridge.sourceText()
        val review = MusicTrackRemoval.review(editor, parser, title)
        assertTrue(review.uses.any { it.managed })
        assertTrue(review.uses.any { it.projectRoomId == seed.id })
        val action = review.checkCapacity().plan(review.uses.associate { it.target to replacement.id })
        assertEquals(original, bridge.sourceText())
        editor.applyMusicTrackRemoval(action)
        assertTrue(room.states.all { it.stateDataChange == null })
        assertTrue(bridge.properties.document(bridge.sourceText()).resource(room).states.values.all { it.musicData == replacement.songSet })
        assertTrue(editor.undo(), editor.statusMessage)
        assertEquals(original, bridge.sourceText())
        assertTrue(editor.redo(), editor.statusMessage)
        val good = bridge.sourceText()
        workspace.replaceProjectSource(PLM_SOURCE_FILE, good, good.replace("db $" + "05 ; Music track", "db missing ; Music track"))
        assertFalse(editor.undo())
        assertTrue(MusicCatalog.removed(owner, title.songSet, title.playIndex))
    }
}
