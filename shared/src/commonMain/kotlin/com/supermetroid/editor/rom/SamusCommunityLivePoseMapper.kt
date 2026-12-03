package com.supermetroid.editor.rom

/** A live SM pose resolved to SpriteSomething's community-sheet vocabulary. */
data class SamusCommunityLivePose(
    val groupName: String,
    val variantName: String,
    val frameIndex: Int,
    /** Converts the live pose's collision center back to the community sheet's standing reference. */
    val physicsAnchorOffsetY: Int = 0,
)

/**
 * Translates the pose/frame values at WRAM $0A1C/$0A96 into the named
 * animations used by community Samus sheets.
 *
 * Community sheets split the low-health standing and crouching art into
 * separate groups, while the ROM stores both sets in one eight-frame pose.
 */
object SamusCommunityLivePoseMapper {
    fun map(poseId: Int, animationFrame: Int): SamusCommunityLivePose? {
        if (animationFrame < 0) return null
        val (group, variant) = when (poseId) {
            0x00 -> "Elevator" to "neutral"
            0x9B -> "Elevator (Varia)" to "neutral"

            0x01 -> "Stand" to "right"
            0x02 -> "Stand" to "left"
            0x03 -> "Stand" to "right_aim_up"
            0x04 -> "Stand" to "left_aim_up"
            0x05 -> "Stand" to "right_aim_diag_up"
            0x06 -> "Stand" to "left_aim_diag_up"
            0x07 -> "Stand" to "right_aim_diag_down"
            0x08 -> "Stand" to "left_aim_diag_down"

            0x09 -> "Run" to "right"
            0x0A -> "Run" to "left"
            0x0B -> "Run" to "right_aim_shoot"
            0x0C -> "Run" to "left_aim_shoot"
            0x0F -> "Run" to "right_aim_diag_up"
            0x10 -> "Run" to "left_aim_diag_up"
            0x11 -> "Run" to "right_aim_diag_down"
            0x12 -> "Run" to "left_aim_diag_down"

            0x49 -> "Moonwalk" to "left"
            0x4A -> "Moonwalk" to "right"
            0x75 -> "Moonwalk" to "left_aim_diag_up"
            0x76 -> "Moonwalk" to "right_aim_diag_up"
            0x77 -> "Moonwalk" to "left_aim_diag_down"
            0x78 -> "Moonwalk" to "right_aim_diag_down"

            0x25, 0xBF -> "Turning" to "right"
            0x26, 0xC0 -> "Turning" to "left"
            0x8B -> "Turning" to "right_aim_up"
            0x8C -> "Turning" to "left_aim_up"
            0x8D, 0xC3 -> "Turning" to "right_aim_diag_down"
            0x8E, 0xC4 -> "Turning" to "left_aim_diag_down"
            0x9C, 0xC1 -> "Turning" to "right_aim_diag_up"
            0x9D, 0xC2 -> "Turning" to "left_aim_diag_up"

            0x27 -> "Crouch" to "right"
            0x28 -> "Crouch" to "left"
            0x71 -> "Crouch" to "right_aim_diag_up"
            0x72 -> "Crouch" to "left_aim_diag_up"
            0x73 -> "Crouch" to "right_aim_diag_down"
            0x74 -> "Crouch" to "left_aim_diag_down"
            0x85 -> "Crouch" to "right_aim_up"
            0x86 -> "Crouch" to "left_aim_up"

            0x43 -> "Crouch Turning" to "right"
            0x44 -> "Crouch Turning" to "left"
            0x97 -> "Crouch Turning" to "right_aim_up"
            0x98 -> "Crouch Turning" to "left_aim_up"
            0x99 -> "Crouch Turning" to "right_aim_diag_down"
            0x9A -> "Crouch Turning" to "left_aim_diag_down"
            0xA2 -> "Crouch Turning" to "right_aim_diag_up"
            0xA3 -> "Crouch Turning" to "left_aim_diag_up"

            0x35, 0x3B -> "Crouch Transition" to "right"
            0x36, 0x3C -> "Crouch Transition" to "left"
            0xF1, 0xF7 -> "Crouch Transition" to "right_aim_up"
            0xF2, 0xF8 -> "Crouch Transition" to "left_aim_up"
            0xF3, 0xF9 -> "Crouch Transition" to "right_aim_diag_up"
            0xF4, 0xFA -> "Crouch Transition" to "left_aim_diag_up"
            0xF5, 0xFB -> "Crouch Transition" to "right_aim_diag_down"
            0xF6, 0xFC -> "Crouch Transition" to "left_aim_diag_down"

            0x13 -> "Jump" to "right_aim_shoot"
            0x14 -> "Jump" to "left_aim_shoot"
            0x15 -> "Jump" to "right_aim_up"
            0x16 -> "Jump" to "left_aim_up"
            0x17 -> "Jump" to "right_aim_down"
            0x18 -> "Jump" to "left_aim_down"
            0x4D, 0x51 -> "Jump" to "right"
            0x4E, 0x52 -> "Jump" to "left"
            0x69 -> "Jump" to "right_aim_diag_up"
            0x6A -> "Jump" to "left_aim_diag_up"
            0x6B -> "Jump" to "right_aim_diag_down"
            0x6C -> "Jump" to "left_aim_diag_down"
            0x2F -> "Jump Turning" to "right"
            0x30 -> "Jump Turning" to "left"
            0x8F -> "Jump Turning" to "right_aim_up"
            0x90 -> "Jump Turning" to "left_aim_up"
            0x91 -> "Jump Turning" to "right_aim_diag_down"
            0x92 -> "Jump Turning" to "left_aim_diag_down"
            0x9E -> "Jump Turning" to "right_aim_diag_up"
            0x9F -> "Jump Turning" to "left_aim_diag_up"
            0x4B -> "Spin Jump Launch" to "right"
            0x4C -> "Spin Jump Launch" to "left"
            0x19 -> "Spin Jump" to "right"
            0x1A -> "Spin Jump" to "left"
            0x1B -> "Space Jump" to "right"
            0x1C -> "Space Jump" to "left"
            0x81 -> "Screw Attack" to "right"
            0x82 -> "Screw Attack" to "left"
            0x83 -> "Wall Jump" to "right"
            0x84 -> "Wall Jump" to "left"

            0x29 -> "Fall" to "right"
            0x2A -> "Fall" to "left"
            0x2B -> "Fall" to "right_aim_up"
            0x2C -> "Fall" to "left_aim_up"
            0x2D -> "Fall" to "right_aim_down"
            0x2E -> "Fall" to "left_aim_down"
            0x67 -> "Fall" to "right_aim_shoot"
            0x68 -> "Fall" to "left_aim_shoot"
            0x6D -> "Fall" to "right_aim_diag_up"
            0x6E -> "Fall" to "left_aim_diag_up"
            0x6F -> "Fall" to "right_aim_diag_down"
            0x70 -> "Fall" to "left_aim_diag_down"
            0x87 -> "Fall Turning" to "right"
            0x88 -> "Fall Turning" to "left"
            0x93 -> "Fall Turning" to "right_aim_up"
            0x94 -> "Fall Turning" to "left_aim_up"
            0x95 -> "Fall Turning" to "right_aim_diag_down"
            0x96 -> "Fall Turning" to "left_aim_diag_down"
            0xA0 -> "Fall Turning" to "right_aim_diag_up"
            0xA1 -> "Fall Turning" to "left_aim_diag_up"

            0x89, 0xCF, 0xD1 -> "Bonk" to "right"
            0x8A, 0xD0, 0xD2 -> "Bonk" to "left"
            0x4F -> "Damage Boost" to "left"
            0x50 -> "Damage Boost" to "right"
            0x53 -> "Supplication" to "right"
            0x54 -> "Supplication" to "left"

            0x37, 0x3D -> "Morph Transition" to "right"
            0x38, 0x3E -> "Morph Transition" to "left"
            0x1D, 0x79 -> "Morphball Stationary" to "right"
            0x41, 0x7A -> "Morphball Stationary" to "left"
            0x1E, 0x7B -> "Morphball Moving" to "right"
            0x1F, 0x7C -> "Morphball Moving" to "left"
            0x31, 0x7D -> "Morphball Falling" to "right"
            0x32, 0x7E -> "Morphball Falling" to "left"
            0x7F -> "Morphball IBJ from Ground" to "right"
            0x80 -> "Morphball IBJ from Ground" to "left"

            0xA8, 0xB2, 0xB9 -> "Grapple" to "right"
            0xA9, 0xB3, 0xB8 -> "Grapple" to "left"
            0xAC -> "Grapple" to "right_aim_shoot"
            0xAD -> "Grapple" to "left_aim_shoot"
            0xC7, 0xCB -> "Shinespark" to "right_aim_up"
            0xC8, 0xCC -> "Shinespark" to "left_aim_up"
            0xC9 -> "Shinespark" to "right_aim_shoot"
            0xCA -> "Shinespark" to "left_aim_shoot"
            0xCD -> "Shinespark" to "right_aim_diag_up"
            0xCE -> "Shinespark" to "left_aim_diag_up"

            0xD3, 0xD7 -> "Crystal Flash" to "right"
            0xD4, 0xD8 -> "Crystal Flash" to "left"
            0xD5 -> "X-Ray" to "right"
            0xD6 -> "X-Ray" to "left"
            0xD9 -> "X-Ray Crouched" to "right"
            0xDA -> "X-Ray Crouched" to "left"

            0xBA -> "Grabbed By Draygon" to "left"
            0xBB -> "Grabbed By Draygon" to "left_aim_diag_up"
            0xBC -> "Grabbed By Draygon" to "left_aim_shoot"
            0xBD -> "Grabbed By Draygon" to "left_aim_diag_down"
            0xBE -> "Grabbed By Draygon" to "left_aim_down"
            0xEC -> "Grabbed By Draygon" to "right"
            0xED -> "Grabbed By Draygon" to "right_aim_diag_up"
            0xEE -> "Grabbed By Draygon" to "right_aim_shoot"
            0xEF -> "Grabbed By Draygon" to "right_aim_diag_down"
            0xF0 -> "Grabbed By Draygon" to "right_aim_down"
            0xE8, 0xEA -> "Supplication" to "right"
            0xE9, 0xEB -> "Supplication" to "left"
            else -> return null
        }

        val lowHealthSplit = group == "Stand" || group == "Crouch"
        val resolvedGroup = if (lowHealthSplit && animationFrame >= LOW_HEALTH_FRAME) {
            if (group == "Stand") "Low Health Stand" else "Low Health Crouch"
        } else {
            group
        }
        val resolvedFrame = if (lowHealthSplit && animationFrame >= LOW_HEALTH_FRAME) {
            animationFrame - LOW_HEALTH_FRAME
        } else {
            animationFrame
        }
        return SamusCommunityLivePose(
            groupName = resolvedGroup,
            variantName = variant,
            frameIndex = resolvedFrame,
            physicsAnchorOffsetY = physicsAnchorOffsetY(poseId),
        )
    }

    private fun physicsAnchorOffsetY(poseId: Int): Int = when (poseId) {
        // Standing radius is 21px; crouching moves the live center down to a 16px radius.
        0x27, 0x28, 0x43, 0x44,
        in 0x71..0x74, 0x85, 0x86,
        in 0x97..0x9A, 0xA2, 0xA3,
        0xD9, 0xDA -> -5

        // Ball radius is 7px, so its live center is 14px lower than standing.
        in 0x1D..0x1F, 0x31, 0x32, 0x41,
        in 0x79..0x80 -> -14

        else -> 0
    }

    private const val LOW_HEALTH_FRAME = 4
}
