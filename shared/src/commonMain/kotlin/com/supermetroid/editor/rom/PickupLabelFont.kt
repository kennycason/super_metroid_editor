package com.supermetroid.editor.rom

/** Two 3×5 glyphs per pause-menu tile, on the equipment screen's native ink and background. */
internal object PickupLabelFont {
    private val glyphs = mapOf(
        'A' to "25755", 'B' to "65656", 'C' to "34443", 'D' to "65556", 'E' to "74647",
        'F' to "74644", 'G' to "34553", 'H' to "55755", 'I' to "72227", 'J' to "11152",
        'K' to "55655", 'L' to "44447", 'M' to "57755", 'N' to "57775", 'O' to "25552",
        'P' to "65644", 'Q' to "25573", 'R' to "65655", 'S' to "34216", 'T' to "72222",
        'U' to "55557", 'V' to "55552", 'W' to "55775", 'X' to "55255", 'Y' to "55222",
        'Z' to "71247", '0' to "75557", '1' to "26227", '2' to "61247", '3' to "61216",
        '4' to "55711", '5' to "74616", '6' to "34652", '7' to "71122", '8' to "25252",
        '9' to "25316", ' ' to "00000", '.' to "00002", '-' to "00700",
    )

    fun tiles(text: String, count: Int): List<List<Int>> {
        require(text.length <= count * 2)
        val letters = text.uppercase().padEnd(count * 2)
        return List(count) { tile ->
            val bytes = MutableList(32) { 0 }
            for (y in 0..7) {
                var ink = 0
                if (y in 2..6) {
                    val left = glyphs.getValue(letters[tile * 2])[y - 2].digitToInt()
                    val right = glyphs.getValue(letters[tile * 2 + 1])[y - 2].digitToInt()
                    ink = (left shl 4) or right
                }
                // Ink $A and background $B differ in bitplane zero only.
                bytes[y * 2] = 0xFF xor ink
                bytes[y * 2 + 1] = 0xFF
                bytes[16 + y * 2 + 1] = 0xFF
            }
            bytes
        }
    }
}
