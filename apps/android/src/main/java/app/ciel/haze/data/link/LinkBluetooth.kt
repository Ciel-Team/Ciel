// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.util.UUID

/**
 * Link over Bluetooth (RFCOMM), to a device paired in the system's Bluetooth settings, so that
 * pairing and sending files work with no network at all. Calls are signed, as over Wi-Fi.
 */
@SuppressLint("MissingPermission") // Every use is behind allowed().
object LinkBluetooth {
    private val SERVICE: UUID = UUID.fromString("594d2b9d-86fe-478f-8f35-7d087eecfbdd")
    private var server: BluetoothServerSocket? = null

    /** The permission to ask for, on the versions that have one. */
    val permission: String? = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else null

    fun allowed(context: Context): Boolean = permission?.let {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    } ?: true

    private fun adapter(context: Context) =
        context.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled }

    /** Listens while files may arrive or a code is showing, and stops otherwise. Safe to repeat. */
    @Synchronized
    fun sync() {
        val context = LinkHub.appContext
        if ((!LinkFiles.enabled && LinkHub.pairing.value == null) || !allowed(context)) {
            runCatching { server?.close() }
            server = null
            return
        }
        if (server != null) return
        val socket = runCatching { adapter(context)?.listenUsingRfcommWithServiceRecord("Ciel Link", SERVICE) }.getOrNull() ?: return
        server = socket
        Thread({
            while (true) {
                val line = runCatching { socket.accept() }.getOrNull() ?: break
                Thread({ runCatching { serve(line) }; runCatching { line.close() } }, "ciel-link-bt-call")
                    .apply { isDaemon = true }.start()
            }
            // Bluetooth was turned off, say: the next sync() listens again.
            synchronized(this) { if (server === socket) server = null }
        }, "ciel-link-bt").apply { isDaemon = true }.start()
    }

    /** One request after another until the other side hangs up. */
    private fun serve(line: BluetoothSocket) {
        val input = line.inputStream.buffered()
        while (true) {
            val request = readLinkRequest(input, 4_000_000) ?: return
            // Pairing has the code in place of a signature.
            val (status, text) = if (request.path == "/pair") LinkHub.pairOverBluetooth(String(request.body))
            else LinkRemote.handle(request.method, request.target, request.headers[LinkAuth.HEADER], request.body)
            writeLinkResponse(line.outputStream, status, text)
        }
    }

    /** A line to each paired Bluetooth device that has Ciel open, until [use] keeps something. */
    private fun <T> eachNear(context: Context, name: String, use: (BluetoothSocket) -> T?): T? {
        if (!allowed(context)) return null
        val bonded = runCatching { adapter(context)?.bondedDevices }.getOrNull().orEmpty()
        // The one with the device's name first: each miss costs seconds.
        for (other in bonded.sortedByDescending { it.name == name }) {
            val socket = runCatching { other.createRfcommSocketToServiceRecord(SERVICE) }.getOrNull() ?: continue
            val kept = runCatching { socket.connect(); use(socket) }.getOrNull()
            if (kept != null) return kept
            runCatching { socket.close() }
        }
        return null
    }

    /** A line to [device], if it is one of the paired Bluetooth devices. */
    fun connect(context: Context, device: LinkDevice): BluetoothSocket? = eachNear(context, device.name) { socket ->
        val reply = LinkWire.ask(socket.inputStream.buffered(), socket.outputStream, device, "GET", "/hello")
        socket.takeIf { LinkWire.isFrom(reply, device) }
    }

    /** Sends a pairing request to whichever paired device is showing that code: its status and reply. */
    fun pair(context: Context, name: String, body: ByteArray): Pair<Int, String>? {
        var refused: Pair<Int, String>? = null
        val accepted = eachNear(context, name) { socket ->
            val reply = LinkWire.ask(socket.inputStream.buffered(), socket.outputStream, "POST", "/pair", "", body)
            if (reply.first == 403) refused = reply
            reply.takeIf { it.first == 200 }?.also { socket.close() }
        }
        return accepted ?: refused
    }
}

/** Asks for Bluetooth where it has to be asked for, then runs [then]. */
@Composable
fun rememberBluetoothAsk(then: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { then() }
    return { LinkBluetooth.permission?.takeIf { !LinkBluetooth.allowed(context) }?.let(ask::launch) ?: then() }
}
