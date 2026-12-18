package com.supermetroid.editor.api

import kotlinx.serialization.Serializable

/** One ordered record. Missing tables, empty tables and a missing row have distinct meanings. */
@Serializable
data class SmeditRoomBuildRecord(
    val count: Int,
    val fields: Map<String, String>?,
)

@Serializable
data class SmeditRoomBuildExplanation(
    val roomId: String,
    val projectRoomId: String?,
    val stateId: String,
    val resource: String,
    val index: Int,
    val owner: String,
    val sharingStateIds: List<String>,
    val sourceFile: String?,
    val sourceLine: Int?,
    val projectDirty: Boolean,
    val sourceDirty: Boolean,
    val target: String,
    val targetProblem: String?,
    val working: SmeditRoomBuildRecord?,
    val saved: SmeditRoomBuildRecord?,
    val built: SmeditRoomBuildRecord?,
    val buildStatus: String,
    val builtTarget: String?,
    val physicalRoomId: String?,
    val builtStateIndex: Int?,
    val snesAddress: String?,
    val headerlessPcOffset: Int?,
    val writeOwners: List<String>,
    val problems: List<String>,
)
