package com.supermetroid.editor.rom

import com.supermetroid.editor.data.MAX_ROOM_CAMERA_SCREENS

/** $82:DED9 multiplies 8-bit block counts. Each screen spans 16 blocks.
 * The scroll buffer at $7E:CD20 and the level planes at $7F:0002 hold 50 screens. */
fun roomSizeProblem(width: Int, height: Int): String? = when {
    width !in 1..15 || height !in 1..15 ->
        "Room size ${width}×$height is invalid. Choose 1–15 screens per side."
    width * height > MAX_ROOM_CAMERA_SCREENS ->
        "Room size ${width}×$height uses ${width * height} screens. Reduce it to $MAX_ROOM_CAMERA_SCREENS or fewer."
    else -> null
}
