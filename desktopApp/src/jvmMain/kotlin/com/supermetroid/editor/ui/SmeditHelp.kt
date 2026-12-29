package com.supermetroid.editor.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.supermetroid.editor.EditorNavigationHistory
import java.awt.Dimension

/** Help has its own history so following a guide never replaces the editor's Back destination. */
internal class SmeditHelpState {
    var topic by mutableStateOf(HelpTopic.PROJECTS)
        private set
    var query by mutableStateOf("")
    val history = EditorNavigationHistory<HelpTopic>()
    private val positions = mutableMapOf<HelpTopic, ScrollState>()
    val scroll get() = positions.getOrPut(topic) { ScrollState(0) }

    var openRequest by mutableIntStateOf(0)
        private set
    val isOpen get() = openRequest != 0

    fun open(destination: HelpTopic? = null) {
        if (destination != null) visit(destination)
        openRequest++
    }

    fun close() { openRequest = 0 }

    fun visit(destination: HelpTopic) {
        query = ""
        if (destination != topic) {
            history.recordDeparture(topic)
            topic = destination
        }
    }

    fun back() {
        topic = history.goBack(topic) ?: return
        query = ""
    }

    fun forward() {
        topic = history.goForward(topic) ?: return
        query = ""
    }
}

@Composable
internal fun SmeditHelpButton(onClick: () -> Unit) {
    TooltipIconButton("SMEDIT Help", onClick) {
        Icon(Icons.Outlined.HelpOutline, "SMEDIT Help", Modifier.size(20.dp))
    }
}

/** A separate, non-modal window keeps the guide readable while tools on the main canvas are in use. */
@Composable
internal fun SmeditHelpWindow(state: SmeditHelpState, onOpenLandingSite: (() -> Unit)?) {
    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center), width = 1040.dp, height = 740.dp,
    )
    Window(
        title = "SMEDIT Help", icon = painterResource("app_icon.png"),
        state = windowState, onCloseRequest = state::close,
        onPreviewKeyEvent = { event ->
            when {
                event.type != KeyEventType.KeyDown -> false
                event.key == Key.W && (event.isMetaPressed || event.isCtrlPressed) -> {
                    state.close()
                    true
                }
                event.key == Key.Escape && state.query.isNotEmpty() -> {
                    state.query = ""
                    true
                }
                else -> false
            }
        },
    ) {
        LaunchedEffect(state.openRequest) {
            window.minimumSize = Dimension(380, 320)
            windowState.isMinimized = false
            window.toFront()
            window.requestFocus()
        }
        SmeditHelpView(state, onOpenLandingSite)
    }
}

@Composable
internal fun SmeditHelpView(state: SmeditHelpState, onOpenLandingSite: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        BoxWithConstraints {
            val compact = maxWidth < 700.dp
            var browsing by remember(compact, state.openRequest) { mutableStateOf(false) }
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.HelpOutline, null, Modifier.size(22.dp), tint = colors.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("SMEDIT Help", fontWeight = FontWeight.Bold, fontSize = fs.heading, modifier = Modifier.weight(1f))
                    if (compact) {
                        TextButton(onClick = { browsing = !browsing }) { Text(if (browsing) "Article" else "Topics") }
                    }
                    TooltipIconButton("Back", { state.back(); browsing = false }, enabled = state.history.canGoBack) {
                        Icon(Icons.Default.ArrowBack, "Back", Modifier.size(20.dp))
                    }
                    TooltipIconButton("Forward", { state.forward(); browsing = false }, enabled = state.history.canGoForward) {
                        Icon(Icons.Default.ArrowForward, "Forward", Modifier.size(20.dp))
                    }
                }
                Divider()
                Row(Modifier.fillMaxSize()) {
                    if (!compact || browsing) {
                        HelpContents(state, if (compact) Modifier.fillMaxSize() else Modifier.width(248.dp).fillMaxHeight()) {
                            state.visit(it)
                            browsing = false
                        }
                    }
                    if (!compact) Spacer(Modifier.fillMaxHeight().width(1.dp).background(colors.outlineVariant))
                    if (!compact || !browsing) {
                        key(state.topic) { HelpReader(state, onOpenLandingSite) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HelpContents(state: SmeditHelpState, modifier: Modifier, onSelect: (HelpTopic) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val topics = remember(state.query) { HelpTopic.entries.filter { it.matches(state.query.trim()) } }
    val scroll = rememberScrollState()
    LaunchedEffect(state.query) { if (state.query.isNotBlank()) scroll.scrollTo(0) }
    Column(modifier.background(colors.surface)) {
        OutlinedTextField(
            value = state.query, onValueChange = { state.query = it },
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            singleLine = true, placeholder = { Text("Search help") },
            leadingIcon = { Icon(Icons.Default.Search, "Search help", Modifier.size(18.dp)) },
            trailingIcon = if (state.query.isNotEmpty()) ({
                IconButton({ state.query = "" }) { Icon(Icons.Default.Clear, "Clear search", Modifier.size(18.dp)) }
            }) else null,
        )
        HelpScrollPane(scroll) {
            Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 14.dp, bottom = 14.dp)) {
                if (topics.isEmpty()) {
                    Text("No matching topics", Modifier.padding(8.dp), color = colors.onSurfaceVariant)
                    TextButton({ state.query = "" }) { Text("Show all topics") }
                }
                for ((section, entries) in topics.groupBy { it.section }) {
                    Text(section, Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp),
                        color = colors.onSurfaceVariant, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    for (entry in entries) key(entry) {
                        val selected = state.topic == entry
                        val target = remember { BringIntoViewRequester() }
                        if (selected && state.query.isBlank()) LaunchedEffect(entry) { target.bringIntoView() }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (selected) colors.primaryContainer else colors.surface,
                            modifier = Modifier.fillMaxWidth().bringIntoViewRequester(target)
                                .selectable(selected, role = Role.Tab, onClick = { onSelect(entry) }),
                        ) {
                            Text(entry.label, Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpScrollPane(scroll: ScrollState, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) { content() }
        VerticalScrollbar(
            rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            style = ScrollbarStyle(
                minimalHeight = 28.dp, thickness = 7.dp, shape = RoundedCornerShape(4.dp), hoverDurationMillis = 120,
                unhoverColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                hoverColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HelpReader(state: SmeditHelpState, onOpenLandingSite: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val fs = LocalEditorTheme.current.fontSize.value
    val topic = state.topic
    val article = topic.article
    HelpScrollPane(state.scroll) {
        Column(Modifier.widthIn(max = 840.dp).fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(topic.section, color = colors.primary, fontWeight = FontWeight.SemiBold)
                    Text(article.title, fontSize = fs.display, lineHeight = fs.display * 1.25f, fontWeight = FontWeight.Bold)
                    Text(article.introduction, color = colors.onSurfaceVariant, fontSize = fs.heading, lineHeight = fs.heading * 1.45f)
                }
            }
            if (topic == HelpTopic.PLATFORM) {
                if (onOpenLandingSite != null) {
                    OutlinedButton(onClick = onOpenLandingSite) {
                        Text("Open Landing Site")
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.OpenInNew, null, Modifier.size(16.dp))
                    }
                }
                PlatformExample()
            }
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    article.steps.forEachIndexed { index, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                            Surface(shape = MaterialTheme.shapes.small, color = colors.primaryContainer) {
                                Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                    if (step.tool != null) Icon(step.tool, null, Modifier.size(19.dp))
                                    else Text((index + 1).toString(), fontWeight = FontWeight.Bold)
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(step.title, fontWeight = FontWeight.SemiBold, fontSize = fs.heading, lineHeight = fs.heading * 1.3f)
                                Text(step.text, lineHeight = fs.body * 1.6f, fontSize = fs.body * 1.08f, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Divider()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Related topics", fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (link in article.related) {
                        OutlinedButton({ state.visit(link) }, shape = MaterialTheme.shapes.small) {
                            Text(link.label)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Default.ArrowForward, null, Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

/** The same two blocks move up four rows, then repeat to the right. No ROM is needed. */
@Composable
private fun PlatformExample() {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceVariant, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Select two", "Paint once", "Extend").forEachIndexed { stage, label ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Canvas(Modifier.widthIn(max = 128.dp).fillMaxWidth().aspectRatio(8f / 6f)) {
                        val tile = size.width / 8f
                        for (y in 0..5) for (x in 0..7) {
                            val filled = y == 5 || (y == 1 && x in 2 until 2 + stage * 2)
                            val color = when {
                                y == 1 && filled -> colors.primary
                                filled -> colors.onSurfaceVariant.copy(alpha = 0.6f)
                                else -> colors.onSurfaceVariant.copy(alpha = 0.08f)
                            }
                            drawRect(color, Offset(tile * x + 1f, tile * y + 1f), Size(tile - 2f, tile - 2f))
                        }
                        val startX = if (stage == 2) 4 else 2
                        val startY = if (stage == 0) 5 else 1
                        drawRect(colors.secondary, Offset(tile * startX, tile * startY),
                            Size(tile * 2, tile), style = Stroke(2.dp.toPx()))
                    }
                    Text(label, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
