package com.supermetroid.editor.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

/** Keep the catalog against its button, flipping above it when the room below is too short. */
internal object PickerMenuPosition : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.left else anchorBounds.right - popupContentSize.width
        val y = if (anchorBounds.bottom + popupContentSize.height <= windowSize.height) anchorBounds.bottom
            else anchorBounds.top - popupContentSize.height
        return IntOffset(x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)))
    }
}

/** Keep the thumb visible on both light and dark surfaces, without forcing short lists to fill the popup. */
@Composable
internal fun BoxScope.PickerScrollbar(adapter: androidx.compose.foundation.v2.ScrollbarAdapter) {
    Box(Modifier.matchParentSize()) {
        val ink = MaterialTheme.colorScheme.onSurface
        VerticalScrollbar(adapter, Modifier.align(Alignment.CenterEnd).fillMaxHeight().testTag("picker-scrollbar"),
            style = LocalScrollbarStyle.current.copy(thickness = 9.dp, unhoverColor = ink.copy(alpha = .46f), hoverColor = ink.copy(alpha = .82f)))
    }
}

@Composable
internal fun ScrollablePickerList(modifier: Modifier, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    Box(modifier) {
        LazyColumn(Modifier.fillMaxWidth().padding(end = 12.dp)
            .middleCanvasDrag(state, Unit) { state.dispatchRawDelta(-it.y) }, state = state, content = content)
        if (state.canScrollBackward || state.canScrollForward) PickerScrollbar(rememberScrollbarAdapter(state))
    }
}

internal fun matchesPickerText(text: String, query: String): Boolean {
    val term = query.trim()
    if (text.contains(term, ignoreCase = true)) return true
    val hex = term.lowercase().removePrefix("0x").removePrefix("$")
    return hex.length < term.length && hex.isNotEmpty() && hex.all { it.isDigit() || it in 'a'..'f' } &&
        text.contains(hex, ignoreCase = true)
}

/** Filtering and keyboard movement are local. Only a click or Enter commits the original option. */
@Composable
internal fun <T> SearchableMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    selected: (T) -> Boolean = { false },
    placeholder: String = "Search…",
    width: Dp = 360.dp,
    searchable: Boolean = options.size > 8,
    detail: (T) -> String = { "" },
    group: (T) -> String? = { null },
    tag: (T) -> String? = { null },
    header: @Composable () -> Unit = {},
    content: (@Composable (T) -> Unit)? = null,
) {
    if (!expanded) return
    val font = LocalEditorTheme.current.fontSize.value
    var query by remember { mutableStateOf("") }
    val matches = if (query.isBlank()) options else options.filter {
        matchesPickerText(label(it), query) || matchesPickerText(detail(it), query) || matchesPickerText(group(it).orEmpty(), query)
    }
    var active by remember(query, matches) {
        mutableStateOf(if (query.isBlank()) matches.indexOfFirst(selected).coerceAtLeast(0) else 0)
    }
    fun pick(option: T) {
        onDismiss()
        onSelect(option)
    }

    Popup(PickerMenuPosition, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val focus = remember { FocusRequester() }
        val scroll = rememberScrollState()
        var navigating by remember { mutableStateOf(true) }
        val inputFocus = Modifier.onFocusChanged { navigating = it.isFocused }.focusRequester(focus)
        Surface(Modifier.width(width).heightIn(max = 420.dp), shape = MaterialTheme.shapes.small,
            tonalElevation = 4.dp, shadowElevation = 5.dp, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(vertical = 6.dp).onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (event.key == Key.Escape) {
                    onDismiss()
                    return@onPreviewKeyEvent true
                }
                // Leave Enter to any buttons, chips or other interactive controls in the header.
                if (!navigating) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> if (active < matches.lastIndex) active++
                    Key.DirectionUp -> if (active > 0) active--
                    Key.Enter, Key.NumPadEnter -> if (active in matches.indices) pick(matches[active])
                    else -> return@onPreviewKeyEvent false
                }
                true
            }.then(if (searchable) Modifier else inputFocus.focusable())) {
                if (searchable) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppTextInput(query, { query = it }, Modifier.weight(1f).then(inputFocus),
                            placeholder = placeholder, fontSize = font.body)
                        Text("${matches.size} / ${options.size}", modifier = Modifier.padding(start = 8.dp),
                            fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                header()
                if (matches.isEmpty()) {
                    if (options.isNotEmpty()) Text("No matches", fontSize = font.body, modifier = Modifier.padding(12.dp))
                } else Box(Modifier.weight(1f, fill = false)) {
                    // Measure the highlighted row itself so wrapped names and secondary lines scroll correctly.
                    var target by remember(query, active) { mutableStateOf<IntRange?>(null) }
                    var viewport by remember { mutableStateOf(0) }
                    Column(Modifier.fillMaxWidth().onSizeChanged { viewport = it.height }
                        .roomListScroll(scroll, query).padding(end = 12.dp)) {
                        matches.forEachIndexed { index, option ->
                            val heading = group(option)
                            if (heading != null && (index == 0 || group(matches[index - 1]) != heading)) {
                                Text(heading, fontSize = font.detail, fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp))
                            }
                            val current = selected(option)
                            val highlight = index == active
                            val tint = when {
                                highlight -> MaterialTheme.colorScheme.primaryContainer
                                current -> MaterialTheme.colorScheme.secondaryContainer
                                else -> Color.Transparent
                            }
                            Row(Modifier.fillMaxWidth().heightIn(min = 32.dp)
                                .then(tag(option)?.let { Modifier.testTag(it) } ?: Modifier)
                                .then(if (!highlight) Modifier else Modifier.onPlaced {
                                    val top = it.positionInParent().y.roundToInt()
                                    target = top..top + it.size.height
                                })
                                .background(tint, MaterialTheme.shapes.extraSmall)
                                .onFocusChanged { if (it.isFocused) active = index }
                                .selectable(current) { pick(option) }
                                .padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (content != null) content(option)
                                else Column {
                                    Text(label(option), fontSize = font.body, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
                                    val subtitle = detail(option)
                                    if (subtitle.isNotEmpty()) Text(subtitle, fontSize = font.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    LaunchedEffect(target, viewport) {
                        val row = target ?: return@LaunchedEffect
                        if (viewport > 0) {
                            if (active == 0) scroll.scrollTo(0)
                            else if (row.first < scroll.value) scroll.scrollTo(row.first)
                            else if (row.last > scroll.value + viewport) scroll.scrollTo(row.last - viewport)
                        }
                    }
                    if (scroll.canScrollBackward || scroll.canScrollForward) PickerScrollbar(rememberScrollbarAdapter(scroll))
                }
            }
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
