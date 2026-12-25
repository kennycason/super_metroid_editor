package com.supermetroid.editor.ui

import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*

/** A music change and all direct room references travel through history as one operation. */
internal object MusicTrackRemoval {
    data class Target(val roomId: Int, val stateId: String)
    data class Assignment(
        val target: Target,
        val name: String,
        val projectRoomId: String?,
        val condition: String,
        val area: Int,
        val managed: Boolean,
        val common: StateDataChange?,
        val fields: StateDataChange?,
        val trackId: Int,
    ) {
        fun inheritsFrom(track: SpcData.TrackInfo) = common?.musicData == track.songSet && common.musicTrack == track.playIndex

        fun redirect(track: SpcData.TrackInfo, replacement: SpcData.TrackInfo?): Assignment {
            // Retire a room-wide default too. A state which overrode only one byte
            // must keep the other byte it used to inherit from that default.
            val clearDefault = inheritsFrom(track)
            val id = replacement?.id ?: trackId
            return copy(
                common = if (clearDefault) common?.copy(musicData = null, musicTrack = null)?.takeUnless { it == StateDataChange() } else common,
                fields = (fields ?: StateDataChange()).copy(musicData = id ushr 8, musicTrack = id and 255),
                trackId = id,
            )
        }
    }

    data class Review(
        val parser: RomParser,
        val before: SmEditProject,
        val after: SmEditProject,
        val track: SpcData.TrackInfo,
        val enabling: Boolean,
        val originals: List<Assignment>,
    ) {
        val uses = originals.filter { it.trackId == track.id }
        val sensitive get() = !enabling && (track.area == "Tourian" || uses.any { it.area == 5 })
        val choices get() = MusicCatalog.tracks(after).filter { it.id != track.id }
        val changesImport get() = (if (enabling) after else before)
            .musicEdits[MusicTrackEdit.key(track.songSet, track.playIndex)]?.nativePayload != null

        /** Run against the detached music model on a worker before allowing confirmation. */
        fun checkCapacity(): Capacity {
            // Removing an oversized arrangement may itself be the fix for a bank that cannot fit.
            val old = try {
                MusicBankResolver.resolve(parser, before, track.songSet).largestSequenceGap
            } catch (_: IllegalArgumentException) { null }
            catch (_: IllegalStateException) { null }
            val new = MusicBankResolver.resolve(parser, after, track.songSet)
            MusicRomExporter(after, {}).applyMusicEditsToRom(parser.copyRomData())
            return Capacity(this, old, new.largestSequenceGap)
        }
    }

    data class Capacity(val review: Review, val beforeBytes: Int?, val afterBytes: Int) {
        fun plan(replacements: Map<Target, Int>, acknowledgeTourian: Boolean = false): Action {
            require(!review.sensitive || acknowledgeTourian) { "Review the Tourian sound warning before continuing." }
            val choices = review.choices.associateBy { it.id }
            require(replacements.size == review.uses.size && review.uses.all { it.target in replacements }) {
                "Choose a replacement for every affected state."
            }
            return Action(review, review.originals.map { use ->
                val replacement = replacements[use.target]?.let { requireNotNull(choices[it]) { "Choose an available replacement track." } }
                use.redirect(review.track, replacement)
            })
        }
    }

    fun review(editor: EditorState, parser: RomParser, track: SpcData.TrackInfo, enabling: Boolean = false): Review {
        val before = MusicBankTransitions.snapshot(editor.project)
        val after = MusicBankTransitions.snapshot(before)
        val key = MusicTrackEdit.key(track.songSet, track.playIndex)
        val active = MusicCatalog.tracks(before)
        if (enabling) {
            val archived = requireNotNull(after.archivedMusicTracks.singleOrNull { it.key == key && it.definition == null }) {
                "This original track is no longer disabled."
            }
            after.archivedMusicTracks.remove(archived)
            archived.edit?.let { after.musicEdits[key] = it }
        } else {
            require(active.any { it.id == track.id && it.name == track.name }) { "The selected track has changed." }
            after.archivedMusicTracks += ArchivedMusicTrack(track.songSet, track.playIndex,
                after.musicTracks.remove(key), after.musicEdits.remove(key))
        }
        MusicCatalog.validate(after)
        val originals = if (enabling) emptyList() else assignments(editor, parser).filter { it.trackId == track.id || it.inheritsFrom(track) }
        return Review(parser, before, after, track, enabling, originals)
    }

    private fun assignments(editor: EditorState, parser: RomParser): List<Assignment> = buildList {
        val project = editor.project
        require(parser.roomCatalog.readable && parser.roomCatalog.editable) { "Open an editable room catalog to review music." }
        val catalog = parser.roomCatalog.rooms.associateBy { it.getRoomIdAsInt() }
        val roomIds = catalog.keys + project.rooms.values.map { it.roomId } + project.newRooms.map { it.previewRoomId }
        val bridge = editor.asmPlmSourceBridge
        val document by lazy {
            val properties = requireNotNull(bridge) { "Wait for the room-property source to load." }.properties
            properties.document(properties.sourceText())
        }
        for (id in roomIds.sorted()) {
            val key = project.roomKey(id)
            val seed = project.newRoomForPreviewId(id)
            val name = project.roomNameOverrides[key] ?: seed?.name ?: catalog[id]?.name ?: "Room $key"
            val inspection = parser.inspectRoomStates(id)
            require(inspection.isComplete) { "Cannot verify every music assignment in $name ($key)." }
            val saved = project.rooms[key]
            if (saved != null && (saved.asmStateSelectorsSourceVersion != 0 || saved.asmRoomPropertiesSourceVersion != 0)) {
                require(saved.states.isNotEmpty()) { "Missing source state identities in $name ($key)." }
            }
            // Never attach a manifest or change source projections during review.
            val room = saved?.takeIf { it.states.isNotEmpty() } ?: RoomEdits(id).also { it.ensureStateManifest(parser) }
            val selectors = if (room.asmStateSelectorsSourceVersion == 0) null else {
                val view = requireNotNull(bridge) { "Wait for the state selector source to load." }.selectors.view(id)
                require(view.problem == null) { "$name · ${view.problem}" }
                requireNotNull(view.resource)
            }
            val properties = if (room.asmRoomPropertiesSourceVersion == 0) null else document.resource(room)
            val common = saved?.stateDataChange
            val area = properties?.header?.area ?: saved?.roomHeaderChange?.area ?: inspection.area ?: 0
            val states = selectors?.order?.map { stateId -> room.states.single { it.id == stateId } } ?: room.states
            require(states.isNotEmpty() && states.distinctBy { it.id }.size == states.size) {
                "Cannot identify each state in $name ($key)."
            }
            for (state in states) {
                val native = state.baseSourceStateIndex()?.let(inspection.states::getOrNull)?.stateDataPcOffset
                    ?.let(parser::readStateData)
                requireNotNull(native) { "Cannot read $name · ${state.id}." }
                val fields = properties?.states?.getValue(state.id) ?: state.stateDataChange
                val set = fields?.musicData ?: common?.musicData ?: native.getValue("musicData")
                val play = fields?.musicTrack ?: common?.musicTrack ?: native.getValue("musicTrack")
                val condition = selectors?.conditions?.get(state.id) ?: state.condition
                add(Assignment(Target(id, state.id), name, seed?.id, condition.displaySummary(area), area,
                    properties != null, common, fields, (set shl 8) or play))
            }
        }
    }

    data class Action(val review: Review, val redirected: List<Assignment>) {
        /** Validate the complete input before publishing either source or project changes. */
        fun applyRooms(editor: EditorState, undo: Boolean) {
            val parser = review.parser
            require(editor.musicRoomParser?.let { it === parser } != false) { "The room workspace changed. Reopen the track review." }
            if (review.enabling && !undo) return
            val current = assignments(editor, parser)
            val byTarget = current.associateBy { it.target }
            val expected = if (undo) redirected else review.originals
            val desired = if (undo) review.originals else redirected
            val referenced = current.filter { it.trackId == review.track.id || it.inheritsFrom(review.track) }
            require(expected.all { byTarget[it.target] == it } &&
                referenced == (if (undo) emptyList() else review.originals)) {
                "Room music changed. Review the assignments again before changing this track."
            }
            val properties = editor.asmPlmSourceBridge?.properties
            val source = if (desired.any { it.managed }) requireNotNull(properties).sourceText() else null
            var updated = source
            val project = editor.project
            val changes = mutableListOf<() -> Unit>()
            for ((id, assignments) in desired.groupBy { it.target.roomId }) {
                val key = project.roomKey(id)
                val live = project.rooms[key]
                if (assignments.first().managed) {
                    updated = requireNotNull(properties).document(requireNotNull(updated)).editStates(requireNotNull(live),
                        assignments.associate { it.target.stateId to requireNotNull(it.fields) })
                } else {
                    val states = live?.states?.takeIf { it.isNotEmpty() } ?: RoomEdits(id).ensureStateManifest(parser)
                    val edits = assignments.map { assignment ->
                        states.single { it.id == assignment.target.stateId } to assignment.fields
                    }
                    changes += {
                        val room = project.getOrCreateRoom(id)
                        if (room.states.isEmpty()) room.states.addAll(states)
                        room.stateDataChange = assignments.first().common
                        for ((state, fields) in edits) state.stateDataChange = fields
                        if (undo && !room.hasEdits && id in initiallyAbsent) project.rooms.remove(key)
                    }
                }
            }
            if (source != null) requireNotNull(properties).applyPlannedStateEdit(source, requireNotNull(updated))
            changes.forEach { it() }
            if (desired.isNotEmpty()) editor.recordExternalRoomMutation(desired.map { it.target.roomId }.distinct())
        }

        private val initiallyAbsent = review.uses.map { it.target.roomId }.filter { review.before.roomKey(it) !in review.before.rooms }.toSet()
    }
}
