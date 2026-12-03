package com.supermetroid.editor.rom

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SamusCommunityLivePoseMapperTest {
    @Test
    fun representativeLivePosesUseCommunityGroupsAndAimVariants() {
        assertEquals(
            SamusCommunityLivePose("Stand", "right_aim_diag_up", 2),
            SamusCommunityLivePoseMapper.map(0x05, 2),
        )
        assertEquals(
            SamusCommunityLivePose("Run", "left_aim_diag_down", 5),
            SamusCommunityLivePoseMapper.map(0x12, 5),
        )
        assertEquals(
            SamusCommunityLivePose("Morphball Moving", "left", 3, physicsAnchorOffsetY = -14),
            SamusCommunityLivePoseMapper.map(0x1F, 3),
        )
        assertEquals(
            SamusCommunityLivePose("Screw Attack", "right", 1),
            SamusCommunityLivePoseMapper.map(0x81, 1),
        )
    }

    @Test
    fun lowHealthFramesSelectTheirDedicatedCommunityArt() {
        assertEquals(
            SamusCommunityLivePose("Stand", "left", 3),
            SamusCommunityLivePoseMapper.map(0x02, 3),
        )
        assertEquals(
            SamusCommunityLivePose("Low Health Stand", "left", 0),
            SamusCommunityLivePoseMapper.map(0x02, 4),
        )
        assertEquals(
            SamusCommunityLivePose("Low Health Crouch", "right_aim_up", 3, physicsAnchorOffsetY = -5),
            SamusCommunityLivePoseMapper.map(0x85, 7),
        )
    }

    @Test
    fun unsupportedOrInvalidRuntimeValuesFallBackToNativeArt() {
        assertNull(SamusCommunityLivePoseMapper.map(0x20, 0))
        assertNull(SamusCommunityLivePoseMapper.map(0x01, -1))
    }
}
