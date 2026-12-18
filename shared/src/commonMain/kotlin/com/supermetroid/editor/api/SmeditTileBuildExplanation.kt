package com.supermetroid.editor.api

import kotlinx.serialization.Serializable

@Serializable
data class SmeditLayoutTile(val blockWord: Int, val bts: Int?)

/** The address is the start of a compressed level stream, never a writable tile address. */
@Serializable
data class SmeditBuiltLayout(
    val physicalRoomId: String,
    val stateIndex: Int,
    val snesAddress: String,
    val headerlessPcOffset: Int,
    val writeOwners: List<String>,
    val tile: SmeditLayoutTile?,
)

/** Shared by the desktop inspector and the read-only assistant tool. No local paths or raw source. */
@Serializable
data class SmeditTileBuildExplanation(
    val roomId: String,
    val projectRoomId: String?,
    val stateId: String,
    val x: Int,
    val y: Int,
    val layer: Int,
    val layoutResourceId: String,
    val sharingStateIds: List<String>,
    val owner: String,
    val sourceFile: String?,
    val sourceLine: Int?,
    val projectDirty: Boolean,
    val sourceDirty: Boolean,
    val working: SmeditLayoutTile?,
    val saved: SmeditLayoutTile?,
    val target: String,
    val targetProblem: String?,
    val headlessProblem: String?,
    val patchOnlyProblem: String,
    val buildStatus: String,
    val builtTarget: String?,
    val built: SmeditBuiltLayout?,
    val problems: List<String>,
)
