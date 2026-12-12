package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.terminal.Terminal
import org.boxtheta.ui.terminal.TerminalHandlers
import org.boxtheta.ui.terminal.TerminalStatus
import org.boxtheta.ui.terminal.TerminalTransport
import org.boxtheta.ui.terminal.TerminalTransports
import org.boxtheta.ui.theme.BtSpace

val TerminalPage = GalleryPage(
    name = "Terminal",
    reference = { TerminalReference() },
    states = { TerminalStates() },
)

/** design-system/components/Terminal/preview.html: the loopback shell with the bt-cli banner, 240 px tall. */
@Composable
fun TerminalReference() {
    val transport = remember { previewTransport() }
    BtStackLayout {
        Terminal(transport, title = "dma_core · sim", height = 240.dp)
    }
}

private fun previewTransport(): TerminalTransport = TerminalTransports.loopback(
    banner = "\u001b[1mbt-cli 2.4.0\u001b[0m · dma_core · Kintex UltraScale+ -2\r\n" +
        "\u001b[32m● PASS\u001b[0m dma_basic 200/200   \u001b[33m▲ WARN\u001b[0m WNS +0.112 ns   " +
        "\u001b[31m■ FAIL\u001b[0m dma_err_inject 41/200\r\n" +
        "\u001b[90mType help for commands.\u001b[0m",
    prompt = "\u001b[34mdma_core\u001b[0m $ ",
    commands = mapOf("timing" to { _ -> "Fmax 452.3 MHz   WNS +0.112 ns   clk_core" }),
)

/** A transport that only reports [status] (with [detail]) when connected: for showing each state. */
private class StatusOnlyTransport(private val status: TerminalStatus, private val detail: String = "") : TerminalTransport {
    override fun connect(handlers: TerminalHandlers) {
        handlers.status(TerminalStatus.Connecting)
        if (status != TerminalStatus.Connecting) handlers.status(status, detail)
    }

    override fun send(data: String) {}
    override fun close() {}
}

private val small = 120.dp

/** Every status, an error with its detail, read-only, and a terminal that waits for Connect. */
@Composable
fun TerminalStates() {
    val connecting = remember { StatusOnlyTransport(TerminalStatus.Connecting) }
    val closed = remember { StatusOnlyTransport(TerminalStatus.Closed, "Closed with code 1006") }
    val error = remember { StatusOnlyTransport(TerminalStatus.Error, "Connection failed: ws://127.0.0.1:7681/tty") }
    val idle = remember { TerminalTransports.loopback() }
    val readOnly = remember { TerminalTransports.loopback(banner = "build log · read-only", prompt = "") }
    BtStackLayout {
        StatesSection("Idle (autoConnect = false) · connecting") {
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                Terminal(idle, title = "idle", height = small, autoConnect = false)
                Terminal(connecting, title = "connecting", height = small)
            }
        }
        StatesSection("Closed abnormally · error with detail") {
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                Terminal(closed, title = "closed", height = small)
                Terminal(error, title = "error", height = small)
            }
        }
        StatesSection("Read-only (output only, keys are not sent)") {
            Terminal(readOnly, title = "read-only", height = small, readOnly = true)
        }
    }
}
