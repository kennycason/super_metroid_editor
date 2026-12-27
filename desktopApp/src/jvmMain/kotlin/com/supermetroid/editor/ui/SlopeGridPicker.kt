package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Solid heights for the picker/overlay's reversed-column convention, derived from engine collision. */
internal val SLOPE_HEIGHTS = Array(32) { shape ->
    IntArray(16) { column -> com.supermetroid.editor.rom.SlopeCollision.solidHeight(shape, 15 - column) }
}

private data class SlopeGroup(val label: String, val entries: List<Int>)

private val SLOPE_GRID_GROUPS = listOf(
    SlopeGroup("Square", listOf(0x00, 0x01, 0x02, 0x03, 0x04, -1, 0x07, 0x13)),
    SlopeGroup("45° Floor", listOf(0x14, 0x15, -1, 0x16, 0x17)),
    SlopeGroup("Gentle Floor", listOf(0x18, 0x19, 0x1A)),
    SlopeGroup("Steep Floor", listOf(0x12, -1, 0x1B, 0x1C, -1, 0x1D, 0x1E, 0x1F)),
    SlopeGroup("Square Ceiling", listOf(0x80, 0x82, 0x83, -1, 0x87, 0x93)),
    SlopeGroup("45° Ceiling", listOf(0x94, 0x95, -1, 0x96, 0x97)),
    SlopeGroup("Gentle Ceiling", listOf(0x98, 0x99, 0x9A)),
    SlopeGroup("Steep Ceiling", listOf(0x92, -1, 0x9B, 0x9C, -1, 0x9D, 0x9E, 0x9F)),
    SlopeGroup("Other", listOf(0x05, 0x06, -1, 0x0E, 0x0F, 0x10, 0x11)),
)

private val SLOPE_BTS_NAMES: Map<Int, String> by lazy {
    btsOptionsForBlockType(0x1).associate { it.first to it.second }
}

internal fun slopeName(bts: Int): String? = SLOPE_BTS_NAMES[bts and 0x40.inv()]?.let {
    if (bts and 0x40 != 0) "$it [X-Flipped]" else it
}

@Composable
internal fun SlopePreview(bts: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawSlopeCell(bts, Color(0xFFEE7700)) }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SlopeGridPicker(
    selectedBts: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // Seven cells, a divider and gaps inside the panel's horizontal padding.
    cellSize: Dp = (tilePropertiesPanelWidth() - 48.dp) / 7,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val colors = MaterialTheme.colorScheme
    var hoveredBts by remember { mutableStateOf<Int?>(null) }
    val xFlip = selectedBts != null && (selectedBts and 0x40) != 0
    fun effectiveBts(bts: Int) = if (xFlip) bts or 0x40 else bts
    val display = hoveredBts?.let(::effectiveBts) ?: selectedBts

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Slope Shape", fontSize = font.body, modifier = Modifier.weight(1f))
            Row(
                Modifier.toggleable(xFlip, enabled = selectedBts != null, role = Role.Checkbox) {
                    if (selectedBts != null) onSelect(selectedBts xor 0x40)
                }.padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Checkbox(checked = xFlip, onCheckedChange = null, enabled = selectedBts != null,
                    modifier = Modifier.size(18.dp))
                Text("X-Flip", fontSize = font.detail)
            }
        }
        // Keep the grid still when hovering a long flipped name.
        Text(
            display?.let { "${hex8(it)} ${slopeName(it) ?: "Custom"}" } ?: "Mixed BTS values — choose one",
            fontSize = font.detail, lineHeight = font.detail * 1.25f, minLines = 2,
            color = if (hoveredBts != null) colors.primary else colors.onSurfaceVariant,
        )
        for (group in SLOPE_GRID_GROUPS) {
            Text(group.label, fontSize = font.detail, lineHeight = font.detail * 1.2f, color = colors.onSurfaceVariant)
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (bts in group.entries) {
                    if (bts == -1) {
                        Box(Modifier.width(4.dp).height(cellSize))
                        continue
                    }
                    val value = effectiveBts(bts)
                    val isSelected = value == selectedBts
                    val isHovered = bts == hoveredBts
                    Box(
                        modifier = Modifier
                            .size(cellSize)
                            .background(
                                when {
                                    isSelected -> colors.primary.copy(alpha = 0.2f)
                                    isHovered -> colors.onSurface.copy(alpha = 0.10f)
                                    else -> colors.surface
                                },
                                MaterialTheme.shapes.extraSmall
                            )
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected || isHovered) colors.primary else colors.outline,
                                shape = MaterialTheme.shapes.extraSmall
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = "${hex8(value)} ${slopeName(value) ?: "Custom"}"
                            }
                            .clickable { onSelect(value) }
                            .onPointerEvent(PointerEventType.Enter) { hoveredBts = bts }
                            .onPointerEvent(PointerEventType.Exit) {
                                if (hoveredBts == bts) hoveredBts = null
                            }
                    ) {
                        SlopePreview(value, Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(cellSize * 0.56f))
                        Text(
                            hex8(value),
                            fontSize = (cellSize.value * 0.27f).sp,
                            lineHeight = (cellSize.value * 0.32f).sp,
                            color = colors.onSurface,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSlopeCell(bts: Int, color: Color) {
    val s = size.width
    val shape = bts and 0x1F
    val isCeiling = (bts and 0x80) != 0
    val xFlip = (bts and 0x40) != 0

    val heights = SLOPE_HEIGHTS[shape]
    fun heightAt(x: Int) = heights[if (xFlip) x else 15 - x]
    val first = heights.indices.firstOrNull { heightAt(it) > 0 }
    if (first == null) {
        drawRect(color.copy(alpha = 0.5f))
        drawRect(color, style = Stroke(width = 1.5f))
        return
    }

    val path = Path()
    val scale = s / 16f

    // Outline only occupied columns so a quarter block has no line across its empty half.
    val last = heights.indices.last { heightAt(it) > 0 }
    val base = if (isCeiling) 0f else s
    path.moveTo(first * scale, base)
    for (screenX in first..last) {
        val h = heightAt(screenX) * scale
        val edge = if (isCeiling) h else s - h
        path.lineTo(screenX * scale, edge)
        path.lineTo((screenX + 1) * scale, edge)
    }
    path.lineTo((last + 1) * scale, base)
    path.close()

    drawPath(path, color.copy(alpha = 0.5f))
    drawPath(path, color, style = Stroke(width = 1.5f))
}
