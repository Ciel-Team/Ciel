// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Base64
import kotlinx.coroutines.*
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The phone listens; paired computers discover it and keep an encrypted, bidirectional session. */
object LinkSocket {
    private const val PORT = 47803
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()
    private data class Session(val peer: String, val key: String, val script: String, var channel: LinkChannel? = null)
    private data class Pending(val socket: WebSocket, val reply: CompletableDeferred<String>)
    private val sessions = ConcurrentHashMap<WebSocket, Session>()
    private val pending = ConcurrentHashMap<String, Pending>()
    private var server: WebSocketServer? = null
    private var registration: NsdManager.RegistrationListener? = null
    private fun nonce() = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) }
    private fun validNonce(s: String) = s.matches(Regex("[a-f0-9]{32}"))

    @Synchronized fun start() {
        if (server != null) return
        val listener = object : WebSocketServer(InetSocketAddress(PORT), 1) {
            override fun onStart() { setConnectionLostTimeout(30); advertise(PORT) }
            override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
                val address = conn.remoteSocketAddress?.address
                if (address == null || !(address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress) ||
                    connections.size > 16 || handshake.resourceDescriptor != "/connect") {
                    conn.close(1008, "Local paired devices only"); return
                }
                scope.launch { delay(6000); if (sessions[conn]?.channel == null) conn.close(1008, "Handshake timeout") }
            }
            override fun onMessage(conn: WebSocket, message: String) {
                if (message.length > 2048) { conn.close(1008, "Invalid hello"); return }
                runCatching {
                    val msg = JSONObject(message)
                    when (msg.optString("t")) {
                        "hello" -> {
                            require(!sessions.containsKey(conn))
                            val id = msg.getString("id")
                            val cn = msg.getString("nonce")
                            require(validNonce(cn))
                            val device = LinkHub.devices.value.firstOrNull { it.id == id } ?: error("Unpaired")
                            val sn = nonce()
                            val script = LinkChannel.transcript(id, LinkHub.me, cn, sn)
                            sessions[conn] = Session(id, device.key, script)
                            conn.send(JSONObject().put("t", "hello").put("id", LinkHub.me).put("nonce", sn)
                                .put("proof", LinkChannel.proof(device.key, "server", script)).toString())
                        }
                        "ready" -> {
                            val s = sessions[conn] ?: error("No hello")
                            require(s.channel == null && LinkChannel.validProof(msg.optString("proof"), LinkChannel.proof(s.key, "client", s.script)))
                            s.channel = LinkChannel(s.key, s.script, false)
                            // Paired over Bluetooth, the computer had no address yet.
                            conn.remoteSocketAddress?.address?.hostAddress?.let { LinkHub.seenAt(s.peer, it) }
                        }
                        else -> error("Invalid handshake")
                    }
                }.onFailure { conn.close(1008, "Pairing required") }
            }
            override fun onMessage(conn: WebSocket, bytes: ByteBuffer) {
                if (bytes.remaining() > 6_000_000) { conn.close(1009, "Frame too large"); return }
                val s = sessions[conn] ?: return
                if (LinkHub.devices.value.none { it.id == s.peer && it.key == s.key }) { conn.close(1008, "Unpaired"); return }
                val frame = ByteArray(bytes.remaining()).also { bytes.get(it) }
                val plain = s.channel?.open(frame) ?: run { conn.close(1008, "Invalid frame"); return }
                val msg = runCatching { JSONObject(String(plain)) }.getOrNull() ?: return
                when (msg.optString("t")) {
                    "res" -> {
                        val p = pending.remove(msg.optString("id")) ?: return
                        if (p.socket !== conn) { p.reply.completeExceptionally(IllegalStateException("Wrong peer")); return }
                        if (msg.optInt("status") in 200..299) p.reply.complete(msg.optString("text"))
                        else p.reply.completeExceptionally(IllegalStateException(msg.optString("text").take(200)))
                    }
                    "req" -> scope.launch {
                        val id = msg.optString("id").take(100)
                        val reply = runCatching {
                            val body = Base64.decode(msg.optString("body"), Base64.NO_WRAP)
                            require(body.size <= 4_000_000)
                            LinkRemote.handle(msg.getString("method"), msg.getString("path"), msg.optString("auth"), body)
                        }.getOrElse { 400 to "Invalid request" }
                        send(conn, s, JSONObject().put("t", "res").put("id", id).put("status", reply.first).put("text", reply.second))
                    }
                }
            }
            override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
                sessions.remove(conn)
                pending.entries.filter { it.value.socket === conn }.forEach { (id, p) ->
                    if (pending.remove(id, p)) p.reply.completeExceptionally(IllegalStateException("Device disconnected"))
                }
            }
            override fun onError(conn: WebSocket?, ex: Exception) = Unit
        }
        server = listener
        runCatching { listener.start() }.onFailure { server = null }
    }

    private fun advertise(port: Int) {
        val manager = LinkHub.appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        val info = NsdServiceInfo().apply {
            serviceName = LinkHub.name.take(40)
            serviceType = "_cielconnect._tcp."
            setPort(port)
            setAttribute("id", LinkHub.me)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) { registration = null }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
        }
        registration = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { registration = null }
    }

    @Synchronized fun stop() {
        registration?.let {
            val manager = LinkHub.appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
            runCatching { manager?.unregisterService(it) }
        }
        registration = null
        runCatching { server?.stop(1000) }
        server = null
        sessions.clear()
    }

    private fun send(socket: WebSocket, session: Session, message: JSONObject) = synchronized(socket) {
        val channel = session.channel ?: return@synchronized
        runCatching { socket.send(channel.seal(message.toString().toByteArray())) }
    }
    /** Null means there is no persistent connection. Once sent, a request is never retried on another transport. */
    suspend fun request(device: LinkDevice, method: String, path: String, body: JSONObject?): Result<String>? {
        val entry = sessions.entries.firstOrNull { it.value.peer == device.id && it.value.channel != null && it.key.isOpen } ?: return null
        val (socket, session) = entry
        val bytes = body?.toString()?.toByteArray() ?: ByteArray(0)
        val id = UUID.randomUUID().toString()
        val reply = CompletableDeferred<String>()
        pending[id] = Pending(socket, reply)
        return try {
            val auth = LinkAuth.header(LinkHub.me, device.key, method, "http://link$path", bytes)
            send(socket, session, JSONObject().put("t", "req").put("id", id).put("method", method)
                .put("path", path).put("auth", auth).put("body", Base64.encodeToString(bytes, Base64.NO_WRAP)))
            Result.success(withTimeout(if (body?.optBoolean("handoff") == true) 35_000 else 8_000) { reply.await() })
        } catch (e: Exception) { Result.failure(e) }
        finally { pending.remove(id) }
    }
}
