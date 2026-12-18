package com.supermetroid.editor.ui

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.awaitApplication
import com.supermetroid.editor.asm.AsmBankLogRequest
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.sun.net.httpserver.HttpServer
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.web.WebView
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.jetbrains.skiko.MainUIDispatcher
import org.junit.jupiter.api.Assumptions.assumeFalse
import org.junit.jupiter.api.io.TempDir
import java.awt.Component
import java.awt.Container
import java.awt.Dialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.event.WindowEvent
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AsmBankLogWindowTest {
    @TempDir lateinit var directory: File

    @Test fun `native viewer follows anchors in one movable window and reopens after closing`() = runBlocking<Unit> {
        assumeFalse(GraphicsEnvironment.isHeadless(), "Requires a graphical desktop")
        val page = File(directory, "bank.html").apply {
            writeText("""<html><head><style>html { filter: invert(1) } body { background: white; margin: 0 }</style></head>
                <body><input id="query"><p id="8000">First</p>
                <div style="height:2000px"></div><p id="9000">Second</p><div style="height:2000px"></div></body></html>""")
        }.toURI().toASCIIString()
        val finishPage = CountDownLatch(1)
        val bankRequests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/90") { exchange ->
            bankRequests.incrementAndGet()
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.use { body ->
                body.write("<html><body style='margin:0'><div id='left'>Index</div>".toByteArray())
                body.flush()
                finishPage.await(30, TimeUnit.SECONDS)
                body.write("""<div id='81FE'>First line</div><div style='height:2000px'></div>
                    <div id='8200'>Next line</div><div style='height:2000px'></div></body></html>""".toByteArray())
            }
        }
        server.start()
        val nextBank = "http://127.0.0.1:${server.address.port}/90#81FE"
        val workspace = AsmWorkspaceState()
        val editorTitle = "SMEDIT bank log test editor"
        val app = launch {
            awaitApplication {
                Window(onCloseRequest = ::exitApplication, title = editorTitle) {
                    AsmBankLogWindow(workspace)
                }
            }
        }
        suspend fun visibleViewer() = withContext(MainUIDispatcher) {
            java.awt.Window.getWindows().filterIsInstance<Dialog>()
                .singleOrNull { it.isShowing && it.title == "P.JBoy’s Vanilla Bank Log · SMEDIT" }
        }
        suspend fun visibleAt(anchor: String): Dialog {
            val dialog = awaitValue { visibleViewer() }
            val host = awaitValue { withContext(MainUIDispatcher) { findWebPanel(dialog) } }
            awaitValue {
                onFxThread {
                    val web = host.scene?.root as? WebView ?: return@onFxThread null
                    if (!web.isVisible) return@onFxThread null
                    val engine = web.engine
                    if (engine.location?.endsWith("#$anchor") != true || engine.document == null) return@onFxThread null
                    val top = engine.executeScript("document.getElementById('$anchor')?.getBoundingClientRect().top") as? Number
                    top?.toDouble()?.takeIf { it in -1.0..40.0 }
                }
            }
            return dialog
        }
        suspend fun open(anchor: String): Dialog {
            workspace.bankLogRequest = AsmBankLogRequest("$page#$anchor")
            return visibleAt(anchor)
        }
        try {
            val first = open("8000")
            withContext(MainUIDispatcher) {
                val editor = Frame.getFrames().single { it.isShowing && it.title == editorTitle }
                assertSame(editor, first.owner)
                assertFalse(first.isModal)
                assertFalse(first.isAlwaysOnTop)
                editor.toFront()
                editor.requestFocus()
            }
            val panel = withContext(MainUIDispatcher) { checkNotNull(findWebPanel(first)) }
            val web = onFxThread { panel.scene.root as WebView }
            suspend fun script(js: String) = onFxThread { web.engine.executeScript(js) }
            // Apply the production bank stylesheet to the offline document in this fixture.
            assertNull(bankLogStyleSheetFor("https://example.org/bank/A9"))
            onFxThread { web.engine.userStyleSheetLocation = bankLogStyleSheetFor("https://patrickjohnston.org/bank/A9#8000") }
            awaitValue { true.takeIf { script("getComputedStyle(document.body).backgroundColor") == "rgb(24, 28, 32)" } }
            assertEquals("none", script("getComputedStyle(document.documentElement).filter"))
            script("document.documentElement.classList.add('invertedColours')")
            assertEquals("rgb(255, 255, 255)", script("getComputedStyle(document.body).backgroundColor"))
            assertEquals("none", script("getComputedStyle(document.documentElement).filter"))
            script("document.getElementById('query').value = 'test search'")
            val bounds = withContext(MainUIDispatcher) {
                assertTrue(first.isResizable)
                first.setBounds(first.x + 12, first.y + 12, 780, 540)
                first.bounds
            }
            assertSame(first, open("9000"))
            assertEquals(bounds, withContext(MainUIDispatcher) { first.bounds })
            assertEquals("test search", script("document.getElementById('query').value"))
            script("window.scrollTo(0, 0)")
            assertSame(first, open("9000"))

            workspace.bankLogRequest = AsmBankLogRequest(nextBank)
            awaitValue {
                onFxThread { true.takeIf { web.engine.location == nextBank && web.engine.loadWorker.isRunning } }
            }
            assertFalse(onFxThread { web.isVisible }, "A partially loaded bank should not be painted")
            workspace.bankLogRequest = AsmBankLogRequest(nextBank.substringBefore('#') + "#8200")
            withContext(MainUIDispatcher) { first.setSize(1300, 740) }
            awaitValue { onFxThread { web.width.takeIf { it > bounds.width } } }
            finishPage.countDown()
            assertSame(first, visibleAt("8200"))
            assertEquals(1, bankRequests.get())
            val width = withContext(MainUIDispatcher) { panel.width }
            awaitValue { true.takeIf { (script("window.innerWidth") as Number).toInt() == width } }
            val lastBounds = withContext(MainUIDispatcher) {
                first.bounds.also { first.dispatchEvent(WindowEvent(first, WindowEvent.WINDOW_CLOSING)) }
            }
            awaitValue { true.takeIf { visibleViewer() == null && workspace.bankLogRequest == null } }
            val reopened = open("8000")
            assertNotSame(first, reopened)
            assertEquals(lastBounds, withContext(MainUIDispatcher) { reopened.bounds })
        } finally {
            finishPage.countDown()
            server.stop(0)
            app.cancelAndJoin()
        }
    }

    private suspend fun <T : Any> awaitValue(read: suspend () -> T?): T = withTimeout(30_000) {
        var value = read()
        while (value == null) {
            delay(50)
            value = read()
        }
        value
    }

    private fun findWebPanel(component: Component): JFXPanel? = when (component) {
        is JFXPanel -> component
        is Container -> component.components.firstNotNullOfOrNull(::findWebPanel)
        else -> null
    }

    private suspend fun <T> onFxThread(read: () -> T): T = suspendCancellableCoroutine { continuation ->
        Platform.runLater { continuation.resumeWith(runCatching(read)) }
    }
}
