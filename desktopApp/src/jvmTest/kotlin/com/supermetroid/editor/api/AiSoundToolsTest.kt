package com.supermetroid.editor.api

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.ai.AiConversationStore
import com.supermetroid.editor.ai.AiCredentialStore
import com.supermetroid.editor.ai.AiHttpResponse
import com.supermetroid.editor.ai.AiHttpTransport
import com.supermetroid.editor.ai.AiProviderId
import com.supermetroid.editor.ai.AiToolCall
import com.supermetroid.editor.ai.OpenAiProvider
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.rom.*
import com.supermetroid.editor.ui.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.Base64
import java.util.UUID
import kotlin.test.*

class AiSoundToolsTest {
    @TempDir lateinit var directory: File
    private val library by lazy { SoundPresetLibrary(File(directory, "library")) }
    private val editor by lazy { EditorState().apply {
        testMode = true
        installDetachedAiPlanningProject(SmEditProject(romPath = "private.sfc"))
    } }
    private val parser by lazy { TestRomHelper.requireRomParser() }
    private fun workspaceFor(rom: RomParser?) =
        DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { rom }, { emptyList() }, { null }, presetLibrary = library)

    // Resolve the fixture before tool handlers can turn JUnit's missing-ROM abort into a tool error.
    private val workspace by lazy { workspaceFor(parser) }
    private val controller by lazy { DesktopSmeditMutationController(editor, workspace, parser = { parser }) }
    private val registry by lazy { SmeditToolRegistry(workspace) { id, slot, note -> controller.musicPreview(id).compare(slot, note) } }
    private val ai by lazy { AiWorkspaceState(AiCredentialStore(directory) { null }, AiConversationStore(directory),
        emptyList(), registry, controller) }

    private fun call(tool: String, args: JsonObject) =
        ai.executeToolCall(registry, AiToolCall(UUID.randomUUID().toString(), tool, args, args.toString()))
    private fun SmeditToolResult.data(): JsonObject {
        assertFalse(isError, outputJson())
        return output.getValue("data").jsonObject
    }
    private fun SmeditToolResult.code(): String {
        assertTrue(isError, outputJson())
        return output.getValue("error").jsonObject.getValue("code").jsonPrimitive.content
    }
    private fun inspect(track: String) = registry.execute("inspect_music_bank", buildJsonObject { put("track", track) }).data()
    private fun summary(track: String) = call("get_music_track", buildJsonObject {
        put("track", track); put("note_limit", 0); put("command_limit", 0)
    }).data()
    private fun voices(track: String, edits: String) = buildJsonObject {
        put("track", track); put("expected_track_revision", summary(track).getValue("revision"))
        put("voice_edits", Json.parseToJsonElement(edits))
    }
    private fun clone(): String {
        val result = controller.plan("clone_music_track", buildJsonObject {
            put("source_track", "0C:05"); put("bank_mode", "independent_bank"); put("name", "Chill")
        })
        val plan = assertNotNull(result.plan, result.result.outputJson())
        controller.approve(plan.id)
        return plan.music!!.targetTrackId
    }

    @Test fun `clone shows ROM cost apart from SPC space and rechecks the project before approval and redo`() {
        val before = inspect("0C:05")
        assertEquals(0, before.getValue("musicRomReservedBytes").jsonPrimitive.int)
        val result = controller.plan("clone_music_track", buildJsonObject {
            put("source_track", "0C:05"); put("bank_mode", "independent_bank"); put("name", "Chill")
        })
        val plan = assertNotNull(result.plan, result.result.outputJson())
        val cost = result.result.output.getValue("sound_rom").jsonObject
        assertEquals(0, cost.getValue("before_bytes").jsonPrimitive.int)
        assertEquals(cost.getValue("after_bytes"), cost.getValue("delta_bytes"))
        assertTrue(cost.getValue("bank_full_upload_bytes").jsonPrimitive.int > 10000)
        assertContains(plan.warnings.last(), "full bank upload")
        assertContains(plan.warnings.last(), "trial build passed")
        editor.project.asmWorkspace.expandRomTo4MiB = true
        assertContains(assertFails { controller.approve(plan.id) }.message!!, "ROM space check")
        assertTrue(editor.project.musicTracks.isEmpty())
        editor.project.asmWorkspace.expandRomTo4MiB = false
        controller.approve(plan.id)
        val bank = inspect(plan.music!!.targetTrackId)
        assertEquals(cost["after_bytes"], bank["musicRomReservedBytes"])
        assertEquals(cost["bank_full_upload_bytes"], bank["bankRomUploadBytes"])
        controller.undo()
        editor.project.asmWorkspace.expandRomTo4MiB = true
        assertContains(assertFails { controller.redo() }.message!!, "ROM space check")
        assertTrue(editor.project.musicTracks.isEmpty())
    }

    @Test fun `music proposal cannot silently displace an existing tileset allocation`() {
        val source = MusicAiSupport.resolveTrackInfo(editor.project, "0C:05")!!
        editor.applyMusicCreation(MusicCreation.plan(parser, editor.project, "First", 12, "First bank", source))
        editor.applyMusicCreation(MusicCreation.plan(parser, editor.project, "Second", 12, "Second bank", source))
        val tiles = kotlin.random.Random(7).nextBytes(TileGraphics.STANDARD_VAR_GFX_MAX_BYTES)
        editor.project.customGfx.varGfx["0"] = Base64.getEncoder().encodeToString(tiles)
        assertNotNull(RomExporter(ProjectFileService.snapshotProject(editor.project), parser).build())
        val before = SmEditProjectFormat.encode(editor.project)
        val result = controller.plan("clone_music_track", buildJsonObject {
            put("source_track", "0C:05"); put("bank_mode", "independent_bank"); put("name", "Chill")
        })
        assertNull(result.plan)
        assertContains(result.result.outputJson(), "tileset 0 variable graphics")
        assertContains(result.result.outputJson(), "largest compatible block")
        assertEquals(before, SmEditProjectFormat.encode(editor.project))
        assertFalse(controller.canUndo)
    }

    @Test fun `review flags a copied palette that would need a separate upload when the original changes`() {
        val original = editor.project
        val source = MusicBankResolver.sourceRam(parser, original, 12)
        val instrument = NspcRenderer.readInstrumentTable(source)[24]
        val entry = MusicInstrumentBanks.entry(instrument.copy(gain = instrument.gain xor 1))
        original.musicInstrumentBanks["0C"] = com.supermetroid.editor.data.MusicInstrumentBankEdit(mutableMapOf(24 to entry))
        val before = MusicCreation.plan(parser, original, "Version", 12, "Saved palette", null).after
        before.musicTracks.clear()
        before.asmWorkspace.buildMode = com.supermetroid.editor.data.ProjectRomBuildMode.ASM_SOURCE
        val after = MusicBankTransitions.snapshot(before)
        after.musicInstrumentBanks.getValue("0C").instruments[24] = entry.copy(gain = entry.gain xor 2)
        val review = reviewMusicRom(parser, before, after, 12)
        assertTrue(review.otherUploads.single().uploadBytes > 10000)
        assertContains(review.summary(), "Also affected · 4B · Saved palette")
        assertContains(review.summary(), "Build from ASM")
    }

    private fun generate(track: String, slot: Int, extra: JsonObjectBuilder.() -> Unit = {}) = buildJsonObject {
        put("track", track); put("instrument", slot); put("expected_bank_revision", inspect(track).getValue("revision"))
        put("name", "Chill triangle"); put("waveform", "triangle"); put("period_frames", 48); put("native_pitch", 756)
        extra()
    }
    private fun preset(period: Int = 512): SoundPreset {
        val sample = SampleAuthoring.encode(SampleAuthoring.generate(SampleAuthoring.Shape.TRIANGLE, period).copy(loopStart = period))
        return SoundPreset(UUID.randomUUID().toString(), "Soft keys", 184, 166, 184, 44292,
            Base64.getEncoder().encodeToString(sample.brr), sample.loopByteOffset)
    }

    @Test fun `Auto follows up with fresh music revisions and both mix changes undo separately`() = runBlocking<Unit> {
        val track = clone()
        val before = MusicBankTransitions.snapshot(editor.project)
        var step = 0
        val revisions = mutableListOf<String>()
        val transport = AiHttpTransport { method, _, _, body ->
            if (method == "GET") return@AiHttpTransport AiHttpResponse(200, """{"data":[{"id":"gpt-5.2"}]}""")
            val request = Json.parseToJsonElement(body!!).jsonObject
            step++
            fun tool(name: String, args: String) =
                """{"id":"r$step","output":[{"type":"function_call","call_id":"c$step","name":"$name","arguments":${JsonPrimitive(args)}}]}"""
            val reply = when (step) {
                1, 4, 7 -> {
                    if (step > 1) assertContains(request["instructions"]!!.jsonPrimitive.content, "APPLIED · track $track")
                    tool("get_music_track", """{"track":"$track","note_limit":0,"command_limit":0}""")
                }
                2, 5, 8 -> {
                    val output = request.getValue("input").jsonArray.single().jsonObject.getValue("output").jsonPrimitive.content
                    val revision = Json.parseToJsonElement(output).jsonObject.getValue("data").jsonObject.getValue("revision")
                    revisions += revision.jsonPrimitive.content
                    if (step == 8) """{"id":"done","output_text":"Mix checked."}"""
                    else tool("edit_music_track", """{"track":"$track","expected_track_revision":$revision,"voice_edits":[{"voice":${if (step == 2) 5 else 6},"operation":"mute"}]}""")
                }
                3, 6 -> """{"id":"r$step","output_text":"One voice staged."}"""
                else -> error("Unexpected extra follow-up")
            }
            AiHttpResponse(200, reply)
        }
        val state = AiWorkspaceState(
            AiCredentialStore(directory) { null }.also { it.save(AiProviderId.OPENAI, "test-key") },
            AiConversationStore(directory), listOf(OpenAiProvider(transport, "https://example.invalid/v1")), registry, controller,
        )
        state.refreshModels()
        state.selectModel("gpt-5.2")
        state.setAutoEnabled(true)
        state.send("Mute voice 5 then voice 6 on $track and check the mix.")
        assertEquals("Mix checked.", state.messages.last().text)
        assertEquals(3, revisions.distinct().size)
        fun volume(channel: Int) = PianoRollVoiceVolume.state(MusicAiSupport.track(parser, editor.project, track)!!.song.channels[channel]).maximum
        assertEquals(0, volume(4))
        assertEquals(0, volume(5))
        state.undoAiMutation()
        assertEquals(0, volume(4))
        assertTrue(volume(5) > 0)
        state.undoAiMutation()
        assertTrue(MusicCreation.sameMusic(before, editor.project))
    }

    @Test fun `Crateria voices five through eight clear in one approval with exact counts and one undo`() = runBlocking<Unit> {
        val track = clone()
        val before = MusicBankTransitions.snapshot(editor.project)
        val original = requireNotNull(MusicAiSupport.track(parser, editor.project, track)).song
        val overview = summary(track)
        val channels = overview.getValue("channels").jsonArray.map { it.jsonObject }
        assertTrue(overview.toString().length < 5000)
        assertEquals((1..8).toList(), channels.map { it.getValue("voice").jsonPrimitive.int })
        assertTrue(channels.all { it.getValue("notes").jsonArray.isEmpty() && it.getValue("commands").jsonArray.isEmpty() })
        assertEquals(442, channels[5].getValue("instrumentNoteCounts").jsonObject.values.sumOf { it.jsonPrimitive.int })
        assertEquals(original.channels[5].notes.minBy { it.noteValue }.name, channels[5].getValue("lowestNote").jsonPrimitive.content)
        assertEquals(original.channels[5].notes.maxBy { it.noteValue }.name, channels[5].getValue("highestNote").jsonPrimitive.content)
        assertTrue(channels[5].getValue("notesTruncated").jsonPrimitive.boolean)
        val request = voices(track, (5..8).joinToString(",", "[", "]") { """{"voice":$it,"operation":"clear_notes"}""" })
        val result = call("edit_music_track", request)
        assertFalse(result.isError, result.outputJson())
        assertEquals(761, result.output.getValue("notes_deleted").jsonPrimitive.int)
        assertEquals(939, result.output.getValue("total_notes_after").jsonPrimitive.int)
        val changes = requireNotNull(ai.pendingMutation?.music).voiceChanges
        assertEquals(4, changes.size)
        assertContains(changes[1], "Voice 6 · 442 → 0")
        assertContains(changes.last(), "Already empty")
        assertTrue(MusicCreation.sameMusic(before, editor.project))
        assertFalse(ai.canContinue)
        assertTrue(controller.musicPreview(ai.pendingMutation!!.id).compare(null, 164).audioChanged)
        assertEquals("pending_approval_exists", controller.plan("edit_music_track", request).result.code())
        ai.approvePendingMutation()
        assertTrue(ai.canContinue)
        val after = requireNotNull(MusicAiSupport.track(parser, editor.project, track)).song
        assertEquals(original.channels.take(4), after.channels.take(4))
        assertTrue(after.channels.drop(4).all { it.notes.isEmpty() })
        assertEquals(original.channels.map { it.commands }, after.channels.map { it.commands })
        assertEquals(original, MusicAiSupport.track(parser, editor.project, "0C:05")!!.song)
        val restored = AiWorkspaceState(AiCredentialStore(directory) { null }, AiConversationStore(directory), emptyList())
        val cards = restored.conversationItems.filterIsInstance<AiMutationPlanMessage>()
        assertEquals(changes, cards.single().plan.music!!.voiceChanges)
        val context = AiConversationProgress.outcomes(cards, restored.conversationItems.filterIsInstance<AiMutationNotice>())
        assertContains(context, "APPLIED · track $track")
        assertContains(context, "761 deleted")
        assertContains(context, changes[1])
        assertEquals("stale_music_track", controller.plan("edit_music_track", request).result.code())
        ai.undoAiMutation()
        assertFalse(ai.canContinue)
        assertContains(AiConversationProgress.outcomes(ai.conversationItems.filterIsInstance<AiMutationPlanMessage>(),
            ai.conversationItems.filterIsInstance<AiMutationNotice>()), "UNDONE")
        assertTrue(MusicCreation.sameMusic(before, editor.project))
        ai.redoAiMutation()
        assertTrue(ai.canContinue)
        assertEquals(after, MusicAiSupport.track(parser, editor.project, track)!!.song)
        assertEquals("no_changes", controller.plan("edit_music_track", voices(track, """[{"voice":6,"operation":"clear_notes"}]""")).result.code())
    }

    @Test fun `whole voice mix edits preserve notes and reject stale or ambiguous requests`() {
        val track = clone()
        val before = MusicBankTransitions.snapshot(editor.project)
        val original = requireNotNull(MusicAiSupport.track(parser, editor.project, track)).song
        val request = voices(track, """[{"voice":5,"operation":"mute"},{"voice":6,"operation":"adjust_volume","delta":-32}]""")
        for (bad in listOf("""[]""", """[{"voice":0,"operation":"mute"}]""",
            """[{"voice":1,"operation":"clear_notes","start_tick":100}]""",
            """[{"voice":5,"operation":"mute"},{"voice":5,"operation":"clear_notes"}]""",
            """[{"voice":1,"operation":"transpose","semitones":70}]""",
            """[{"voice":1,"operation":"adjust_volume","delta":"-20"}]""",
            """[{"voice":1,"operation":"replace_instrument","from_instrument":24,"to_instrument":99}]""")) {
            assertEquals("invalid_arguments", controller.plan("edit_music_track", voices(track, bad)).result.code(), bad)
        }
        assertEquals("stale_music_track", controller.plan("edit_music_track", JsonObject(request - "expected_track_revision")).result.code())
        assertEquals("invalid_arguments", controller.plan("edit_music_track",
            JsonObject(request + ("end_tick" to JsonPrimitive(36)))).result.code())
        assertTrue(MusicCreation.sameMusic(before, editor.project))
        val result = controller.plan("edit_music_track", request)
        val plan = assertNotNull(result.plan, result.result.outputJson())
        assertTrue(plan.music!!.voiceChanges.first().contains("Mute"))
        controller.approve(plan.id)
        val after = requireNotNull(MusicAiSupport.track(parser, editor.project, track)).song
        assertEquals(original.channels.map { it.notes }, after.channels.map { it.notes })
        assertEquals(0, PianoRollVoiceVolume.state(after.channels[4]).maximum)
        assertEquals(PianoRollVoiceVolume.offset(original.channels[5].commands, -32), after.channels[5].commands)
        assertEquals("stale_music_track", controller.plan("edit_music_track", request).result.code())
        controller.undo()
        val shifted = controller.plan("edit_music_track", voices(track, """[{"voice":2,"operation":"transpose","semitones":-1}]"""))
        controller.approve(assertNotNull(shifted.plan, shifted.result.outputJson()).id)
        val notes = MusicAiSupport.track(parser, editor.project, track)!!.song.channels[1].notes
        assertEquals(original.channels[1].notes.map { it.copy(noteValue = it.noteValue - 1) }, notes)
        controller.undo()
        val replace = voices(track, """[{"voice":2,"operation":"replace_instrument","from_instrument":24,"to_instrument":25}]""")
        val swapped = controller.plan("edit_music_track", replace)
        assertEquals(159, assertNotNull(swapped.plan, swapped.result.outputJson()).music!!.updatedNotes)
        editor.project.musicTracks.getValue(track).baseline.channels[1].notes.removeLast()
        assertFails { controller.approve(swapped.plan!!.id) }
        controller.reject(swapped.plan!!.id)
        assertEquals("stale_music_track", controller.plan("edit_music_track", replace).result.code())
    }

    @Test fun `listing is bounded metadata only and ignores broken files without requiring a ROM`() {
        val registry = SmeditToolRegistry(workspaceFor(null))
        assertEquals(0, registry.execute("list_sound_presets", buildJsonObject {}).data()["matchingCount"]!!.jsonPrimitive.int)
        val folder = File(directory, "library")
        assertFalse(folder.exists())
        library.save(preset())
        library.save(preset().copy(name = "Unrelated"))
        File(folder, "bad.smedit-sound").writeText("{bad")
        val result = registry.execute("list_sound_presets", buildJsonObject { put("query", "KEYS"); put("limit", 1) })
        val data = result.data()
        assertEquals(1, data["matchingCount"]!!.jsonPrimitive.int)
        assertEquals(1, data["unreadableCount"]!!.jsonPrimitive.int)
        assertEquals(1, data["presets"]!!.jsonArray.size)
        assertFalse(result.outputJson().contains("Base64"))
        assertFalse(result.outputJson().contains(directory.path))
        assertFalse(result.outputJson().contains("bad.smedit-sound"))
        assertEquals("invalid_arguments", registry.execute("list_sound_presets", buildJsonObject { put("limit", 51) }).code())
        for (tool in listOf("apply_sound_preset", "create_music_sample")) {
            assertEquals("approval_required", registry.execute(tool, buildJsonObject {}).code())
        }
    }

    @Test fun `AI card previews generated sound with native playback and refreshes piano roll through undo redo`() = runBlocking<Unit> {
        val track = clone()
        val bank = inspect(track)
        val info = requireNotNull(MusicAiSupport.resolveTrackInfo(editor.project, track))
        assertFalse(bank["sharedBank"]!!.jsonPrimitive.boolean)
        assertTrue(bank["freeSampleSlots"]!!.jsonArray.isNotEmpty())
        val sound = SoundEditorState().apply { selectTrack(info); openPianoRoll(parser, editor); pianoRollChannel = 2 }
        val before = MusicBankTransitions.snapshot(editor.project)
        val request = generate(track, 24)
        val result = call("create_music_sample", request)
        assertFalse(result.isError, result.outputJson())
        val card = assertNotNull(ai.pendingMutation)
        assertEquals(listOf("Chill"), card.music!!.affectedTrackNames)
        assertTrue(card.music!!.instrumentChanges.single().changes.any { "+108 B" in it })
        val preview = controller.musicPreview(card.id)
        val proposed = preview.render(true, 24, 166)
        val compare = call("preview_music_change", buildJsonObject { put("plan_id", card.id); put("instrument", 24); put("note_value", 166) }).data()
        assertTrue(compare["audioChanged"]!!.jsonPrimitive.boolean)
        assertTrue(compare["afterPeak"]!!.jsonPrimitive.int > 0)
        assertTrue(preview.compare(null, 164).audioChanged)
        assertFails { preview.render(true, 25, 166) }
        assertTrue(MusicCreation.sameMusic(before, editor.project))
        ai.approvePendingMutation()
        assertNull(ai.pendingMutation)
        assertFails { controller.musicPreview(card.id) }
        sound.refreshExternalMusic(parser, editor)
        assertEquals(2, sound.pianoRollChannel)
        assertEquals(756, sound.pianoRollInstruments[24].nativePitch)
        val source = sound.pianoRollInstruments[24].srcn
        assertTrue(source in 40..63)
        assertEquals("Chill triangle", editor.project.musicInstrumentNames["4B:18"])
        assertEquals(before.musicEdits, editor.project.musicEdits)
        val reopened = SmEditProjectFormat.decode(SmEditProjectFormat.encode(editor.project))
        val ram = MusicBankResolver.resolve(parser, reopened, info.songSet).ram
        val actual = InstrumentAudition.render(InstrumentAudition.build(ram, NspcRenderer.readInstrumentTable(ram)[24],
            NspcSequence.Note(0, 96, 166, instrument = 24)))
        assertContentEquals(proposed, actual)
        val bytes = parser.copyRomData()
        MusicRomExporter(reopened, {}).applyMusicEditsToRom(bytes)
        val output = RomParser(bytes)
        val uploaded = SpcData.buildInitialSpcRam(output)
        SpcData.applyTransferBlocks(uploaded, SpcData.findSongSetTransferData(output, info.songSet))
        assertContentEquals(ram, uploaded)
        assertEquals("stale_music_bank", controller.plan("create_music_sample", request).result.code())
        ai.undoAiMutation()
        sound.refreshExternalMusic(parser, editor)
        assertEquals(24, sound.pianoRollInstruments[24].srcn)
        assertTrue(MusicCreation.sameMusic(before, editor.project))
        ai.redoAiMutation()
        sound.refreshExternalMusic(parser, editor)
        assertEquals(source, sound.pianoRollInstruments[24].srcn)
        assertEquals("no_changes", controller.plan("create_music_sample", generate(track, 24)).result.code())
        val other = controller.plan("create_music_sample", generate(track, 39))
        assertFalse(other.result.isError, other.result.outputJson())
        controller.approve(other.plan!!.id)
        assertEquals(1, editor.project.musicInstrumentBanks.getValue("4B").samples.size)
        assertEquals(source, editor.project.musicInstrumentBanks.getValue("4B").instruments.getValue(39).srcn)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun `narrow AI tab shows pending pitch and comparison controls until rejection`() = runBlocking<Unit> {
        val track = clone()
        val before = MusicBankTransitions.snapshot(editor.project)
        val result = call("create_music_sample", generate(track, 24))
        assertFalse(result.isError, result.outputJson())
        val scroll = LazyListState()
        val theme = EditorThemeState()
        withHeadlessComposeScene(Constraints.fixed(410, 820), content = {
            CompositionLocalProvider(LocalEditorTheme provides theme) {
                MaterialTheme { AiWorkspaceCanvas(ai, Modifier.fillMaxSize(), scroll) }
            }
        }) { scene, render ->
            fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
            fun find(tag: String) = scene.roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
                .singleOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "ai-music-$tag" }
            render()
            for (tag in listOf("source", "pitch-154", "pitch-166", "pitch-188", "before", "after", "stop")) {
                val bounds = assertNotNull(find(tag), tag).boundsInRoot
                assertTrue(bounds.width > 0 && bounds.height > 0 && bounds.left >= 0 && bounds.right <= 410, "$tag $bounds")
            }
            assertTrue(find("pitch-188")!!.config[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertTrue(find("pitch-188")!!.config[SemanticsProperties.Selected])
            ai.rejectPendingMutation()
            render()
            assertNull(find("preview"))
            assertTrue(MusicCreation.sameMusic(before, editor.project))
        }
    }

    @Test fun `oversized preset needs explicit compact copy and frozen approval while redo is self contained`() {
        val track = clone()
        val source = preset()
        library.save(source)
        val original = SoundPresets.encode(source)
        val listing = registry.execute("list_sound_presets", buildJsonObject { put("track", track) }).data()
        val entry = listing["presets"]!!.jsonArray.single().jsonObject
        assertEquals("too_large", entry["fit"]!!.jsonPrimitive.content)
        val compactBytes = entry["compactBytes"]!!.jsonPrimitive.int
        val snapshot = MusicBankTransitions.snapshot(editor.project)
        val revision = inspect(track).getValue("revision")
        fun request(compact: Boolean) = buildJsonObject {
            put("track", track); put("instrument", 24); put("expected_bank_revision", revision)
            put("preset_id", entry.getValue("id")); put("expected_preset_revision", entry.getValue("revision"))
            put("compact", compact)
        }
        assertEquals("sample_too_large", controller.plan("apply_sound_preset", request(false)).result.code())
        val plan = controller.plan("apply_sound_preset", request(true))
        assertFalse(plan.result.isError, plan.result.outputJson())
        assertTrue(plan.plan!!.warnings.any { "Lossy" in it })
        val id = plan.plan!!.id
        assertTrue(controller.musicPreview(id).compare(24, 164).afterPeak > 0)
        library.save(source.copy(name = "Changed"))
        assertFails { controller.approve(id) }
        assertFails { controller.musicPreview(id) }
        controller.reject(id)
        assertEquals("stale_sound_preset", controller.plan("apply_sound_preset", request(true)).result.code())
        assertTrue(MusicCreation.sameMusic(snapshot, editor.project))
        library.save(source)
        val ready = controller.plan("apply_sound_preset", request(true))
        controller.approve(ready.plan!!.id)
        assertEquals(original, SoundPresets.encode(library.load().presets.single()))
        val bank = editor.project.musicInstrumentBanks.getValue("4B")
        val sample = bank.samples.values.single()
        assertEquals(compactBytes, MusicSampleBanks.decode(sample).size)
        assertTrue(sample.loopByteOffset!! in 9 until compactBytes)
        library.delete(source)
        controller.undo()
        assertTrue(MusicCreation.sameMusic(snapshot, editor.project))
        controller.redo()
        assertEquals(bank, editor.project.musicInstrumentBanks.getValue("4B"))
    }

    @Test fun `an explicit single user replacement frees the old slot for fitting and is reversible`() {
        val track = clone()
        val first = controller.plan("create_music_sample", generate(track, 24) { put("period_frames", 400) })
        assertTrue(assertNotNull(first.plan).warnings.contains(MusicSamplePlacement.EFFECT_WARNING))
        controller.approve(assertNotNull(first.plan, first.result.outputJson()).id)
        val before = MusicBankTransitions.snapshot(editor.project)
        val slot = before.musicInstrumentBanks.getValue("4B").samples.keys.single()
        val source = preset()
        library.save(source)
        fun list(replace: Boolean) = registry.execute("list_sound_presets", buildJsonObject {
            put("track", track)
            if (replace) put("replace_sample", slot)
        })
        assertEquals(JsonNull, list(false).data()["presets"]!!.jsonArray.single().jsonObject["compactBytes"] ?: JsonNull)
        val entry = list(true).data()["presets"]!!.jsonArray.single().jsonObject
        val bytes = entry.getValue("compactBytes").jsonPrimitive.int
        fun request() = buildJsonObject {
            put("track", track); put("instrument", 24); put("expected_bank_revision", inspect(track).getValue("revision"))
            put("preset_id", source.id); put("expected_preset_revision", source.revision())
            put("compact", true); put("replace_sample", slot)
        }
        val plan = controller.plan("apply_sound_preset", request())
        val card = assertNotNull(plan.plan, plan.result.outputJson())
        assertFalse(card.warnings.contains(MusicSamplePlacement.EFFECT_WARNING))
        assertTrue(card.music!!.instrumentChanges.single().changes.any { "Removes project sample #$slot" in it })
        assertTrue(MusicCreation.sameMusic(before, editor.project))
        controller.approve(card.id)
        val applied = editor.project.musicInstrumentBanks.getValue("4B")
        assertEquals(bytes, MusicSampleBanks.decode(applied.samples.getValue(slot)).size)
        assertEquals(1, applied.samples.size)
        controller.undo()
        assertTrue(MusicCreation.sameMusic(before, editor.project))
        val second = controller.plan("create_music_sample", generate(track, 39) { put("period_frames", 400) })
        controller.approve(assertNotNull(second.plan, second.result.outputJson()).id)
        assertTrue(list(true).isError)
        assertEquals("invalid_arguments", controller.plan("apply_sound_preset", request()).result.code())
        assertEquals(before.musicInstrumentBanks.getValue("4B").samples, editor.project.musicInstrumentBanks.getValue("4B").samples)
    }

    @Test fun `default tuning plays distinct pitches across the lead range and detects DSP wrap`() {
        val track = clone()
        val request = buildJsonObject {
            put("track", track); put("instrument", 24); put("expected_bank_revision", inspect(track).getValue("revision"))
            put("name", "Sine lead"); put("waveform", "sine")
        }
        val proposal = controller.plan("create_music_sample", request)
        val card = assertNotNull(proposal.plan, proposal.result.outputJson())
        assertFalse(card.warnings.any { "DSP range" in it })
        val preview = controller.musicPreview(card.id)
        for ((note, hz) in mapOf("D3" to 147, "C4" to 262, "D4" to 294, "C6" to 1047)) {
            val audio = preview.render(true, 24, NspcSequence.nameToNote(note))
            val crossings = (6001..22000).count { audio[it - 1] < 0 && audio[it] >= 0 }
            assertEquals(hz.toDouble(), 2.0 * crossings, 5.0, note)
        }
        controller.reject(card.id)
        val tooHigh = controller.plan("create_music_sample", generate(track, 24) { put("native_pitch", 6500) })
        assertTrue(assertNotNull(tooHigh.plan).warnings.any { "DSP range" in it })
        controller.reject(tooHigh.plan!!.id)
    }

    @Test fun `a new sample still leaves room for a longer encoded phrase in the same bank`() {
        val track = clone()
        val created = controller.plan("create_music_sample", generate(track, 39))
        controller.approve(assertNotNull(created.plan, created.result.outputJson()).id)
        val sample = editor.project.musicInstrumentBanks.getValue("4B").samples.values.single()
        val phrase = assertNotNull(workspace.musicTrack(track, 2, 768, 1489, 24, 10)).channels.single().notes
        assertEquals(14, phrase.size)
        val edit = controller.plan("edit_music_track", buildJsonObject {
            put("track", track)
            putJsonArray("note_operations") {
                phrase.forEach { note -> addJsonObject {
                    put("channel", 2); put("operation", "update"); put("note_index", note.index)
                    put("expected_tick", note.tick); put("expected_note_value", note.noteValue); put("instrument", 39)
                } }
            }
        })
        controller.approve(assertNotNull(edit.plan, edit.result.outputJson()).id)
        val ram = MusicBankResolver.resolve(parser, editor.project, 0x4B).ram
        assertContentEquals(MusicSampleBanks.decode(sample), ram.copyOfRange(sample.startAddr, sample.startAddr + 108))
        assertEquals(14, NspcSequence.parse(ram, 5).channels[2].notes.count { it.instrument == 39 })
    }

    @Test fun `shared bank and protected slots fail closed and newer edits invalidate approval`() {
        val request = generate("03:05", 24)
        assertEquals("shared_bank_acknowledgement_required", controller.plan("create_music_sample", request).result.code())
        val shared = generate("03:05", 24) { put("acknowledge_shared_bank", true) }
        val proposal = controller.plan("create_music_sample", shared)
        assertFalse(proposal.result.isError, proposal.result.outputJson())
        assertTrue(proposal.plan!!.music!!.affectedTrackNames.size >= 2)
        editor.renameMusicInstrument(3, 24, "Manual edit")
        assertFails { controller.approve(proposal.plan!!.id) }
        controller.reject(proposal.plan!!.id)
        assertEquals("stale_music_bank", controller.plan("create_music_sample", shared).result.code())
        val track = clone()
        assertEquals("reserved_instrument", controller.plan("create_music_sample", generate(track, 38)).result.code())
        for (invalid in listOf<JsonObjectBuilder.() -> Unit>(
            { put("period_frames", 33) }, { put("level_percent", 0) }, { put("loop_start", 1) },
            { put("frames", 193) }, { put("frames", 176) }, { put("crossfade_frames", 112) }, { put("native_pitch", 0) },
            { put("waveform", "sine"); putJsonArray("harmonics") { add(0) } },
        )) {
            assertEquals("invalid_arguments", controller.plan("create_music_sample", generate(track, 24, invalid)).result.code())
        }
        val harmonic = controller.plan("create_music_sample", generate(track, 39) {
            put("waveform", "sine"); putJsonArray("harmonics") { add(100); add(35); add(15) }
        })
        assertFalse(harmonic.result.isError, harmonic.result.outputJson())
        controller.reject(harmonic.plan!!.id)
        assertFalse("4B" in editor.project.musicInstrumentBanks)
    }
}
