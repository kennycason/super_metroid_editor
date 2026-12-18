package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.WindowScope
import com.supermetroid.editor.asm.AsmWorkspaceState
import javafx.application.Platform
import javafx.concurrent.Worker
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.paint.Color
import javafx.scene.text.FontSmoothingType
import javafx.scene.web.WebEngine
import javafx.scene.web.WebView
import netscape.javascript.JSObject
import java.awt.BorderLayout
import java.awt.Dialog.ModalityType
import java.awt.Rectangle
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.net.URI
import javax.swing.JDialog
import javax.swing.JPanel
import javax.swing.SwingUtilities

@Composable
internal fun WindowScope.AsmBankLogWindow(workspace: AsmWorkspaceState) {
    var lastBounds by remember { mutableStateOf<Rectangle?>(null) }
    val request = workspace.bankLogRequest ?: return
    val editor = window
    DialogWindow(
        create = {
            ComposeDialog(editor, ModalityType.MODELESS, editor.graphicsConfiguration).apply {
                title = "P.JBoy’s Vanilla Bank Log · SMEDIT"
                defaultCloseOperation = JDialog.DO_NOTHING_ON_CLOSE
                addWindowListener(object : WindowAdapter() {
                    override fun windowClosing(event: WindowEvent) { workspace.bankLogRequest = null }
                })
                val previous = lastBounds
                if (previous == null) {
                    setSize(1000, 720)
                    setLocationRelativeTo(editor)
                } else {
                    bounds = previous
                }
            }
        },
        dispose = { dialog ->
            lastBounds = dialog.bounds
            dialog.dispose()
        },
    ) {
        val browser = remember { BankLogBrowser() }
        val external = LocalUriHandler.current
        var externalError by remember(request) { mutableStateOf<String?>(null) }
        DisposableEffect(browser) { onDispose { browser.close() } }
        LaunchedEffect(request) {
            window.toFront()
            window.requestFocus()
            browser.load(request.url)
        }
        val url = browser.location ?: request.url
        val font = LocalEditorTheme.current.fontSize.value
        Surface {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        externalError ?: browser.error ?: if (browser.loading) "Loading $url" else url,
                        modifier = Modifier.weight(1f), fontSize = font.detail, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (browser.error != null) TextButton(onClick = { browser.load(url) }) { Text("Retry", fontSize = font.detail) }
                    TextButton(onClick = {
                        try {
                            external.openUri(url)
                            externalError = null
                        } catch (e: Exception) {
                            externalError = "Could not open the system browser. ${e.message.orEmpty()}"
                        }
                    }) { Text("Open in browser", fontSize = font.detail) }
                }
                SwingPanel(factory = { browser.panel }, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/** Swing owns the native host. Only the JavaFX thread touches the WebView and its document. */
private class BankLogBrowser {
    val panel = JPanel(BorderLayout()).apply { background = java.awt.Color.decode(BANK_LOG_BACKGROUND) }
    private var host: JFXPanel? = null
    private var pendingUrl: String? = null // FX thread. A later click can retarget a bank still loading.
    var location by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    fun load(url: String) {
        location = url
        error = null
        withWebView {
            val target = host ?: JFXPanel().also {
                Platform.setImplicitExit(false) // Closing the last viewer must allow another one to open.
                host = it
                it.background = panel.background
            }
            Platform.runLater {
                withWebView {
                    val view = target.scene?.root as? WebView ?: createView(target)
                    navigate(view.engine, url)
                }
            }
        }
    }

    private fun createView(target: JFXPanel): WebView {
        val web = WebView()
        val background = Color.web(BANK_LOG_BACKGROUND)
        web.isVisible = false
        web.fontSmoothingType = FontSmoothingType.GRAY
        web.engine.locationProperty().addListener { _, _, address ->
            val styleSheet = bankLogStyleSheetFor(address)
            web.engine.userStyleSheetLocation = styleSheet
            web.pageFill = if (styleSheet != null) background else Color.WHITE
            if (address.startsWith("https://") || address.startsWith("http://")) location = address
        }
        val worker = web.engine.loadWorker
        worker.stateProperty().addListener { _, _, state ->
            loading = state == Worker.State.SCHEDULED || state == Worker.State.RUNNING
            if (state == Worker.State.SUCCEEDED) {
                val latest = pendingUrl
                pendingUrl = null
                val current = web.engine.location
                if (latest != null && latest != current && sameDocument(current, latest)) {
                    jumpToAnchor(web.engine, latest)
                }
            }
            // A bank can stream its entire left-hand index before its disassembly arrives.
            // An invisible WebView still lays out at the host's full size.
            web.isVisible = state == Worker.State.SUCCEEDED
            error = if (state == Worker.State.FAILED) {
                pendingUrl = null
                "Could not load the bank log. ${worker.exception?.message.orEmpty()}"
            } else null
        }
        target.scene = Scene(web, background)
        // JFXPanel's first native layout reads the scene's pixel format.
        SwingUtilities.invokeLater {
            if (host === target) {
                panel.add(target, BorderLayout.CENTER)
                panel.revalidate()
                panel.repaint()
            }
        }
        return web
    }

    private fun navigate(engine: WebEngine, url: String) {
        val worker = engine.loadWorker
        val inFlight = pendingUrl ?: engine.location.takeIf { worker.isRunning }
        if (inFlight != null && worker.state != Worker.State.CANCELLED && sameDocument(inFlight, url)) {
            pendingUrl = url
        } else if (worker.state == Worker.State.SUCCEEDED && sameDocument(engine.location, url)) {
            jumpToAnchor(engine, url)
        } else {
            pendingUrl = url
            engine.load(url)
        }
    }

    private fun sameDocument(first: String, second: String) =
        URI(first.substringBefore('#')) == URI(second.substringBefore('#'))

    private fun jumpToAnchor(engine: WebEngine, url: String) {
        val anchor = URI(url).rawFragment
        if (URI(engine.location).rawFragment != anchor) {
            (engine.executeScript("window.location") as JSObject).setMember("hash", anchor.orEmpty())
        } else if (anchor != null) {
            // WebKit ignores a repeated hash after the reader has scrolled away from it.
            engine.executeScript("document.getElementById(location.hash.slice(1))?.scrollIntoView()")
        }
    }

    fun close() {
        val target = host ?: return
        host = null
        panel.remove(target)
        Platform.runLater {
            pendingUrl = null
            val web = target.scene?.root as? WebView
            web?.engine?.loadWorker?.cancel()
            web?.engine?.load(null)
            target.scene = null
        }
    }

    private inline fun withWebView(action: () -> Unit) {
        try {
            action()
        } catch (e: LinkageError) {
            showWebViewError(e)
        } catch (e: Exception) {
            showWebViewError(e)
        }
    }

    private fun showWebViewError(cause: Throwable) {
        loading = false
        error = "The embedded browser is unavailable. ${cause.message.orEmpty()}"
    }
}

private const val BANK_LOG_BACKGROUND = "#181c20"
private val bankLogStyleSheet by lazy {
    checkNotNull(BankLogBrowser::class.java.getResource("/asm-reference/bank-log.css")).toExternalForm()
}

internal fun bankLogStyleSheetFor(url: String): String? =
    if (url.startsWith("https://patrickjohnston.org/bank/")) bankLogStyleSheet else null
