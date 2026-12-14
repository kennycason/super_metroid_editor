package com.supermetroid.editor.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.jetbrains.skia.Surface
import org.jetbrains.skiko.MainUIDispatcher
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val DEFAULT_FRAMES_PER_RENDER = 12

@OptIn(ExperimentalComposeUiApi::class)
internal suspend fun withHeadlessComposeScene(
    constraints: Constraints,
    content: @Composable () -> Unit,
    afterTest: (Surface) -> Unit = {},
    framesPerRender: Int = DEFAULT_FRAMES_PER_RENDER,
    test: suspend (ComposeScene, suspend () -> Unit) -> Unit,
) = withContext(MainUIDispatcher) {
    // Compose Desktop delivers global snapshot notifications on this dispatcher.
    // Keep scene input, frame rendering and semantics reads on the same thread.
    val surface = Surface.makeRasterN32Premul(constraints.maxWidth, constraints.maxHeight)
    val scene = ComposeScene(coroutineContext = coroutineContext)
    try {
        scene.constraints = constraints
        scene.setContent(content)
        var frameTime = System.nanoTime()
        suspend fun render(frames: Int) {
            repeat(frames) {
                frameTime += 16_666_667
                scene.render(surface.canvas, frameTime)
                yield()
            }
        }
        render(DEFAULT_FRAMES_PER_RENDER)
        test(scene) { render(framesPerRender) }
        afterTest(surface)
    } finally {
        scene.close()
        surface.close()
    }
}

internal suspend fun <T : Any> awaitComposeValue(
    render: suspend () -> Unit,
    message: String,
    read: () -> T?,
): T = assertNotNull(withTimeoutOrNull(5_000) {
    var value = read()
    while (value == null) {
        render()
        value = read()
    }
    value
}, message)

private suspend fun focusComposeTextField(
    render: suspend () -> Unit,
    field: () -> SemanticsNode,
): SemanticsNode {
    val node = field()
    if (node.config.getOrNull(SemanticsProperties.Focused) == true) return node
    assertTrue(node.config[SemanticsActions.RequestFocus].action!!.invoke(), "Text field rejected focus")
    return awaitComposeValue(render, "Text field did not receive focus") {
        field().takeIf { it.config.getOrNull(SemanticsProperties.Focused) == true }
    }
}

internal suspend fun selectComposeText(
    selection: TextRange,
    render: suspend () -> Unit,
    field: () -> SemanticsNode,
): SemanticsNode {
    val node = focusComposeTextField(render, field)
    if (node.config[SemanticsProperties.TextSelectionRange] == selection) return node
    assertTrue(
        node.config[SemanticsActions.SetSelection].action!!.invoke(selection.start, selection.end, false),
        "Text field rejected selection $selection",
    )
    return awaitComposeValue(render, "Text field did not expose selection $selection") {
        field().takeIf { it.config.getOrNull(SemanticsProperties.TextSelectionRange) == selection }
    }
}
