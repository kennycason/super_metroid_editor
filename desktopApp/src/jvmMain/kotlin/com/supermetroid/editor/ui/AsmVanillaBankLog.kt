package com.supermetroid.editor.ui

/** Link from the gutter's recorded vanilla address. The site groups some data banks on one page. */
internal fun asmVanillaBankLogUrl(recordedAddress: String?): String? {
    if (recordedAddress == null || recordedAddress.length != 6) return null
    val address = recordedAddress.toIntOrNull(16) ?: return null
    val bank = address ushr 16
    val offset = address and 0xFFFF
    if (bank !in 0x80..0xDF || bank == 0xB8 || offset < 0x8000) return null

    val page = when (address) {
        in 0x958000..0x99FFFF -> 0x95
        in 0xB98000 until 0xBAC629 -> 0xB9
        in 0xBAC629 until 0xC1B6F6 -> 0xBA
        in 0xC1B6F6 until 0xC2AD7C -> 0xC1
        in 0xC2AD7C..0xCEFFFF -> 0xC2
        in 0xCF8000..0xDEFFFF -> 0xCF
        else -> bank
    }
    val url = "https://patrickjohnston.org/bank/${page.toString(16).uppercase()}"
    // Several music banks share the same four-digit HTML IDs on this page.
    return if (page == 0xCF) url else "$url#${offset.toString(16).uppercase()}"
}
