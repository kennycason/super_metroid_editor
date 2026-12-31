package com.supermetroid.editor.ui

import com.supermetroid.editor.data.Room
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RoomConnection
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.Line2D
import java.awt.geom.Point2D
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.roundToInt

/** Coordinates are in screens on the source area's grid, independent of export resolution. */
internal data class MapExit(val area: Int, val x: Float, val y: Float, val edge: Int, val destination: String, val elevator: Boolean) {
    val text: String get() {
        val arrow = when (edge) { 0 -> "←"; 1 -> "→"; 2 -> "↑"; else -> "↓" }
        return if (elevator) "$arrow  Elevator · $destination" else "$arrow $destination"
    }
}

internal data class MapLink(val source: MapExit, val targetArea: Int, val target: Point2D.Float, val exact: Boolean, val targetEdge: Int? = null)

internal data class MapExits(
    val exits: List<MapExit>,
    val incomplete: Boolean,
    val links: List<MapLink> = emptyList(),
)

private fun DoorwayOpening.exit(room: Room, destination: String, elevator: Boolean): MapExit {
    val x = when (direction) { 0 -> 0f; 1 -> 1f; else -> tileCount / 2f }
    val y = when (direction) { 2 -> 0f; 3 -> 1f; else -> tileCount / 2f }
    return MapExit(room.area, room.mapX + (blockX + x) / 16f, room.mapY + (blockY + y) / 16f,
        direction, destination, elevator)
}

private fun RoomConnection.arrivalEdge(): Int? = when (direction) {
    "Right" -> 0
    "Left" -> 1
    "Down" -> 2
    "Up" -> 3
    else -> null
}

/** A connection's screen fields describe the arrival. Its slot identifies the actual departure
 * triggers, including elevator exits. The graph excludes elevator routing placeholders. */
internal fun EditorState.captureMapExits(
    parser: RomParser,
    areas: IntRange,
    names: List<String> = MinimapData.AREA_NAMES,
    includeLinks: Boolean = false,
): MapExits {
    val graph = captureRoomConnections(parser, emptyList())
    val exits = mutableListOf<MapExit>()
    val links = mutableListOf<MapLink>()
    var incomplete = !graph.complete
    val headers = mutableMapOf<Int, Room?>()
    val openings = mutableMapOf<Int, List<DoorwayOpening>?>()
    fun header(id: Int) = headers.getOrPut(id) { parser.readRoomHeader(id)?.let(::applyHeaderChanges) }
    fun openings(id: Int) = openings.getOrPut(id) {
        if (id == currentRoomId && layoutPreviewProblem != null) null
        else runCatching { effectiveRoomGridsForRoom(id, parser) }.getOrNull()?.let { grids ->
            (0..3).flatMap { doorwayOpenings(id, grids, it) }
        }
    }

    for (node in graph.rooms) {
        if (MinimapData.AREA_NAMES.indexOf(node.area) !in areas) continue
        val room = header(node.roomId) ?: continue
        for (link in graph.outgoing(room.roomId)) {
            val targetRoom = header(link.destinationRoomId) ?: continue
            if (targetRoom.area == room.area) continue
            val destination = names.getOrNull(targetRoom.area) ?: targetRoom.areaName
            val sourceOpenings = openings(room.roomId).orEmpty()
            val triggers = sourceOpenings.filter { it.connectionIndex == link.doorIndex }
            if (triggers.isEmpty()) {
                incomplete = true
                continue
            }
            exits += triggers.map { it.exit(room, destination, link.elevator) }
            if (!includeLinks || targetRoom.area !in areas ||
                link.screenX !in 0 until targetRoom.width || link.screenY !in 0 until targetRoom.height) continue
            val edge = link.arrivalEdge() ?: continue
            val candidates = openings(targetRoom.roomId).orEmpty().filter {
                it.direction == edge && it.screenX == link.screenX && it.screenY == link.screenY
            }
            val returns = graph.outgoing(targetRoom.roomId).filter { it.destinationRoomId == room.roomId }
            val singleArrival = candidates.singleOrNull()
            val arrival = singleArrival ?: candidates.singleOrNull { candidate ->
                returns.any { it.doorIndex == candidate.connectionIndex }
            }
            val point = if (arrival != null) arrival.exit(targetRoom, "", link.elevator).let { Point2D.Float(it.x, it.y) }
            else Point2D.Float(targetRoom.mapX + link.screenX + .5f, targetRoom.mapY + link.screenY + .5f)

            // A unique doorway at each end lets a return identify which trigger to draw for a shared slot.
            val returnedOpening = if (triggers.size > 1 && singleArrival != null && !link.elevator) {
                returns.singleOrNull { it.doorIndex == singleArrival.connectionIndex && !it.elevator }?.let { back ->
                    val returnEdge = back.arrivalEdge()
                    sourceOpenings.singleOrNull {
                        it.direction == returnEdge && it.screenX == back.screenX && it.screenY == back.screenY
                    }?.takeIf { it.connectionIndex == link.doorIndex }
                }
            } else null
            val departures = if (returnedOpening == null) triggers else listOf(returnedOpening)
            for (opening in departures) {
                links += MapLink(opening.exit(room, destination, link.elevator), targetRoom.area, point, arrival != null, arrival?.direction)
            }
        }
    }
    return MapExits(exits.distinct(), incomplete, links.distinct())
}

internal data class MapExitLabel(val exits: List<MapExit>, val box: Rectangle, val leaders: List<Line2D.Float>)

internal class MapExitLabels(val labels: List<MapExitLabel>, val incomplete: Boolean, private val font: Font) {
    fun draw(g: Graphics2D) {
        g.font = font
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val ink = Color(0x101727)
        val stroke = (font.size / 10f).coerceAtLeast(1.5f)
        val radius = (stroke * 1.8f).roundToInt()
        for ((exits, box, lines) in labels) {
            val exit = exits.first()
            val accent = if (exit.elevator) Color(0xFFCA66) else Color(0x64E7DD)
            g.color = ink
            g.stroke = BasicStroke(stroke * 2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            lines.forEach(g::draw)
            g.color = accent
            g.stroke = BasicStroke(stroke)
            for (line in lines) {
                g.draw(line)
                g.fillOval(line.x1.toInt() - radius, line.y1.toInt() - radius, radius * 2, radius * 2)
            }
            val arc = font.size
            g.color = ink
            g.fillRoundRect(box.x, box.y, box.width, box.height, arc, arc)
            g.color = accent
            g.drawRoundRect(box.x, box.y, box.width, box.height, arc, arc)
            g.drawString(exit.text, box.x + font.size / 2, box.y + (box.height - g.fontMetrics.height) / 2 + g.fontMetrics.ascent)
        }
    }
}

/** Lay out once in area coordinates, before the sheet is trimmed or native artwork split into strips.
 * Reserve the actual artwork and earlier callouts. Never cover an exit to force a label to fit. */
internal fun layoutMapExits(
    exits: MapExits, area: Int?, cell: Int, occupied: List<Rectangle>,
    screenBounds: Rectangle = Rectangle(0, 0, MinimapData.MAP_WIDTH, MinimapData.MAP_HEIGHT),
): MapExitLabels {
    val font = Font(Font.SANS_SERIF, Font.BOLD, maxOf(12, cell / 5))
    val graphics = BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics()
    val metrics = try { graphics.getFontMetrics(font) } finally { graphics.dispose() }
    val gap = maxOf(3, font.size / 4)
    val grid = Rectangle(screenBounds.x * cell, screenBounds.y * cell, screenBounds.width * cell, screenBounds.height * cell)
    val reserved = occupied.map { Rectangle(it.x * cell, it.y * cell, it.width * cell, it.height * cell) }.toMutableList()
    val labels = mutableListOf<MapExitLabel>()
    val local = if (area == null) exits.exits else exits.exits.filter { it.area == area }
    fun anchor(exit: MapExit) = Point((exit.x * cell).roundToInt(), (exit.y * cell).roundToInt())
    for (exit in local) {
        val p = anchor(exit)
        reserved += Rectangle(p.x - gap, p.y - gap, gap * 2, gap * 2)
    }
    // Nearby openings facing the same way can share a name. Keep a leader for every trigger.
    val groups = mutableListOf<MutableList<MapExit>>()
    for (exit in local) {
        val group = groups.firstOrNull { group ->
            group.all { it.area == exit.area && it.text == exit.text && abs(it.x - exit.x) <= 2 && abs(it.y - exit.y) <= 2 }
        }
        if (group == null) groups += mutableListOf(exit) else group += exit
    }
    for (group in groups.sortedByDescending { it.size }) {
        val points = group.map(::anchor)
        if (points.any { it.x !in grid.x..grid.x + grid.width || it.y !in grid.y..grid.y + grid.height }) continue
        val exit = group.first()
        val width = metrics.stringWidth(exit.text) + font.size
        val height = metrics.height + gap * 2
        var best: MapExitLabel? = null
        var bestScore = Double.POSITIVE_INFINITY
        // Prefer short, straight leaders pointing out of the room, avoiding earlier labels and lines.
        val step = cell / 4
        val cx = points.map { it.x }.average().roundToInt()
        val cy = points.map { it.y }.average().roundToInt()
        for (dy in -32..32) for (dx in -32..32) {
            val box = Rectangle(cx + dx * step - width / 2, cy + dy * step - height / 2, width, height)
            val aligned = when (exit.edge) {
                0 -> dx < 0 && dy == 0
                1 -> dx > 0 && dy == 0
                2 -> dy < 0 && dx == 0
                else -> dy > 0 && dx == 0
            }
            val score = points.maxOf { it.distance(box.centerX, box.centerY) } + (if (aligned) 0.0 else cell * .55)
            if (score >= bestScore) continue
            val padded = Rectangle(box).apply { grow(gap, gap) }
            if (!grid.contains(padded) || reserved.any { it.intersects(padded) }) continue
            val lines = points.map { p ->
                val endX = p.x.coerceIn(box.x + gap, box.x + width - gap)
                val endY = p.y.coerceIn(box.y + gap, box.y + height - gap)
                Line2D.Float(p.x.toFloat(), p.y.toFloat(), endX.toFloat(), endY.toFloat())
            }
            if (labels.any { label -> lines.any(label.box::intersectsLine) || label.leaders.any(padded::intersectsLine) }) continue
            val cost = score + labels.count { label -> label.leaders.any { line -> lines.any(line::intersectsLine) } } * cell * 2
            if (cost < bestScore) {
                bestScore = cost
                best = MapExitLabel(group, box, lines)
            }
        }
        if (best != null) {
            labels += best
            reserved += best.box
        }
    }
    return MapExitLabels(labels, exits.incomplete || labels.size != groups.size, font)
}
