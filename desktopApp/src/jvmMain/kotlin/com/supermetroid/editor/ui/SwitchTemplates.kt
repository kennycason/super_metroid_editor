package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.ShotSwitch.Trigger
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** One hex digit per palette index. Slot zero is transparent in every room. */
@Serializable
internal data class SwitchTemplate(
    val id: String,
    val name: String,
    val trigger: Trigger,
    val rest: String,
    val pressed: String? = null,
    val palette: Int = 0,
    val sink: Boolean = false,
) {
    init {
        require(name.isNotBlank() && name.length <= 64 && palette in 0..7)
        require(!sink || trigger == Trigger.PRESSURE && pressed != null)
        require(listOfNotNull(rest, pressed).all { frame ->
            frame.length == 256 && frame.all { it in "0123456789abcdef" }
        }) { "Each frame needs 16 × 16 indexed pixels." }
    }

    val frames get() = listOfNotNull(rest, pressed)
    val builtIn get() = id.startsWith("builtin-")

    /** A lever can use the switch's own flip bits instead of a second CRE definition. */
    val pressedFlip: Int? get() {
        val image = pressed ?: return null
        if (sink || image == rest) return null
        return listOf(0x400 to 15, 0x800 to 240, 0xC00 to 255)
            .firstOrNull { (_, mask) -> rest.indices.all { image[it] == rest[it xor mask] } }?.first
    }
    val tileCount get() = if (pressed == null || pressedFlip != null) 1 else 2
    fun artIds(tiles: List<Int>) = pressedFlip?.let { listOf(tiles.single(), tiles.single() or it) } ?: tiles
    fun restingOnly() = copy(pressed = null, sink = false)

    fun sheet(): IntArray {
        val images = frames
        return IntArray(256 * images.size) { p ->
            val x = p % (images.size * 16)
            images[x / 16][p / (images.size * 16) * 16 + x % 16].digitToInt(16)
        }
    }

    fun withSheet(indices: IntArray): SwitchTemplate {
        val width = if (pressed == null) 16 else 32
        require(indices.size == width * 16)
        fun frame(start: Int) = buildString {
            repeat(16) { y -> repeat(16) { x -> append(indices[y * width + start + x].digitToChar(16).lowercaseChar()) } }
        }
        return copy(rest = frame(0), pressed = pressed?.let { frame(16) })
    }
}

internal object SwitchTemplates {
    const val BLANK = "0000000000000000"
    val emptyFrame = BLANK.repeat(16)

    private fun symmetric(rows: List<String>) = rows.joinToString("") { it + it.reversed() }

    private fun plate(down: Boolean): SwitchTemplate {
        val arrow = listOf("742677a1", "74267a11", "7427a117", "74271177")
        val top = listOf("07777777", "7aaaaaaa", "74111111", "74267777") +
            (if (down) arrow.reversed() else arrow)
        val base = listOf("74567777", "77655555", "00776666", "07777777",
            "74a44444", "75132767", "76237177", "77777777")
        val sunk = listOf("07777777", "74444444", "75666666", "77777777",
            "74a44444", "75887677", "76237177", "77777777")
        return SwitchTemplate(
            if (down) "builtin-down" else "builtin-up", if (down) "Plate ↓" else "Plate ↑",
            Trigger.PRESSURE, symmetric(top + base), "0".repeat(128) + symmetric(sunk), sink = true,
        )
    }

    private fun button(round: Boolean): SwitchTemplate {
        val quarter = if (round) listOf("00000777", "00077444", "00745777", "07457211",
            "075721aa", "74571a11", "74721a11", "74721111")
        else listOf("07777777", "74544444", "75477777", "74721111",
            "7471aaaa", "7471a111", "7471a111", "7471a111")
        val image = symmetric(quarter + quarter.reversed())
        return SwitchTemplate(
            if (round) "builtin-round" else "builtin-square", if (round) "Round" else "Square",
            Trigger.COLLISION, image, image.replace('1', '6').replace('a', '8').replace('2', '7'),
        )
    }

    private val lever = listOf("00007777", "0007a111", "00071222", "07777755",
        "74567745", "75467745", "756774aa", "74675111", "74675222", "75677555",
        "75467777", "74567677", "07777777", "00000000", "00000000", "00000000")

    val defaults = listOf(plate(false), plate(true), button(true), button(false),
        SwitchTemplate("builtin-lever", "Lever ↑", Trigger.SHOT, symmetric(lever), symmetric(lever.reversed())),
        SwitchTemplate("builtin-reverse", "Lever ↓", Trigger.SHOT, symmetric(lever.reversed()), symmetric(lever)))
}

/** Library files are independent from the CRE copies in each project. */
internal class SwitchTemplateLibrary(
    private val directory: File = File(System.getProperty("user.home"), ".smedit/switch-templates"),
) {
    private fun file(id: String): File {
        require(UUID.fromString(id).toString() == id) { "Invalid custom template ID." }
        return File(directory, "$id.json")
    }

    fun load(onError: (String) -> Unit): List<SwitchTemplate> {
        val files = if (directory.exists()) requireNotNull(directory.listFiles()) { "Cannot read the template library." }
            else emptyArray()
        return SwitchTemplates.defaults + files.filter { it.extension == "json" }.mapNotNull { entry ->
            runCatching {
                val template = Json.decodeFromString<SwitchTemplate>(entry.readText())
                require(file(template.id) == entry)
                template
            }.onFailure { onError("Could not read ${entry.name}.") }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    fun save(template: SwitchTemplate) {
        val target = file(template.id)
        Files.createDirectories(directory.toPath())
        val temp = Files.createTempFile(directory.toPath(), "switch-", ".tmp")
        try {
            Files.writeString(temp, Json.encodeToString(template))
            Files.move(temp, target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    fun delete(template: SwitchTemplate) {
        Files.delete(file(template.id).toPath())
    }
}
