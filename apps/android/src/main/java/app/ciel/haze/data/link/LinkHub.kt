// SPDX-License-Identifier: GPL-3.0-or-later
// Ported from cielsource (app.daze.night.data.link), by haze.
package app.ciel.haze.data.link

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import app.ciel.haze.connect.LanConnect
import java.net.Inet4Address
import java.net.HttpURLConnection
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.SecureRandom
import java.util.UUID

data class LinkDevice(
    val id: String,
    val name: String,
    val key: String,
    val kind: String,
    val host: String?,
    val port: Int,
    val pairedAt: Long,
)

data class LinkPairing(val code: String, val host: String?, val port: Int, val id: String, val name: String) {
    val link: String get() = LinkInvite.url(this)
}

object LinkHub {
    const val PAIR_PORT = 47802
    const val LINK_PORT = 47801
    private const val PROTOCOL = 2
    private const val MAX_DEVICES = 10
    private const val MAX_WRONG = 5

    internal lateinit var prefs: SharedPreferences
    var kind = "phone"
        private set
    private var server: ServerSocket? = null

    private val _devices = MutableStateFlow<List<LinkDevice>>(emptyList())
    val devices: StateFlow<List<LinkDevice>> = _devices.asStateFlow()
    private val _pairing = MutableStateFlow<LinkPairing?>(null)
    val pairing: StateFlow<LinkPairing?> = _pairing.asStateFlow()

    lateinit var me: String
        private set
    val name: String get() = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"

    internal lateinit var appContext: Context

    fun init(context: Context, kind: String) {
        if (::prefs.isInitialized) return
        appContext = context.applicationContext
        this.kind = kind
        prefs = context.applicationContext.getSharedPreferences("ciel_link", Context.MODE_PRIVATE)
        me = prefs.getString("me", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("me", it).apply() }
        _devices.value = runCatching { parseDevices(prefs.getString("devices", "[]")!!) }.getOrDefault(emptyList())
        if (_devices.value.isNotEmpty()) LinkRemote.start()
        LinkBluetooth.sync()
    }

@Synchronized
    fun openPairing(): LinkPairing? {
        _pairing.value?.let { return it }
        val socket = runCatching { ServerSocket(PAIR_PORT) }.recoverCatching { ServerSocket(0) }.getOrNull() ?: return null
        server = socket
        val info = LinkPairing(newCode(), localAddress(), socket.localPort, me, name)
        _pairing.value = info
        LinkBluetooth.sync()
        var wrong = 0
        Thread({
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                runCatching {
                    client.soTimeout = 5000
                    wrong = serve(client, wrong)
                }
                runCatching { client.close() }
            }
        }, "ciel-link-pairing").apply { isDaemon = true }.start()
        return info
    }

    @Synchronized
    fun closePairing() {
        runCatching { server?.close() }
        server = null
        _pairing.value = null
        LinkBluetooth.sync()
    }

    private fun serve(client: Socket, wrongSoFar: Int): Int {
        val request = readLinkRequest(client, 16_384) ?: return wrongSoFar
        val method = request.method
        val path = request.path
        val body = String(request.body)
        var wrong = wrongSoFar
        val (status, payload) = when {
            path == "/pair/hello" -> 200 to JSONObject().put("id", me).put("name", name).put("kind", kind).put("protocol", PROTOCOL).toString()
            method == "POST" && path == "/pair" -> onPair(body, client.inetAddress as? Inet4Address).also { if (it.first == 403) wrong++ }
            else -> 404 to ""
        }
        if (wrong >= MAX_WRONG) {
            _pairing.value = _pairing.value?.copy(code = newCode())
            wrong = 0
        }
        writeLinkResponse(client, status, payload)
        return wrong
    }

    private fun onPair(body: String, address: Inet4Address?): Pair<Int, String> {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return 400 to ""
        val current = _pairing.value ?: return 409 to "not pairing"
        if (!constantTimeEquals(json.optString("code").trim(), current.code)) return 403 to "wrong code"
        val id = json.optString("phoneId").takeIf { it.isNotEmpty() } ?: return 400 to ""
        val other = json.optString("pub").takeIf { it.isNotEmpty() } ?: return 426 to "update Ciel on the other device"
        if (_devices.value.size >= MAX_DEVICES && _devices.value.none { it.id == id }) return 409 to "full"
        val (pair, public) = LinkCrypto.newKeyPair()
        val key = LinkCrypto.sharedKey(pair, other, current.code, listOf(id, me)) ?: return 400 to ""
        val device = LinkDevice(
            id = id,
            name = json.optString("phoneName").ifEmpty { "Device" },
            key = key,
            kind = json.optString("kind").ifEmpty { "phone" },
            host = address?.takeIf { it.isSiteLocalAddress || it.isLinkLocalAddress || it.isLoopbackAddress }?.hostAddress,
            port = json.optInt("port", LINK_PORT).takeIf { it in 1..65535 } ?: LINK_PORT,
            pairedAt = System.currentTimeMillis(),
        )
        save(device)
        joinConnect(json, device)
        _pairing.value = current.copy(code = newCode())
        return 200 to JSONObject().put("tvId", me).put("tvName", name).put("kind", kind).put("port", LinkRemote.start() ?: LINK_PORT)
            .put("pub", public).put("connect", connectIdentity()).toString()
    }

/** Over the network at [host] if it answers there, else to a Bluetooth-paired device showing the code. */
    suspend fun pairWith(host: String?, port: Int, code: String, name: String = ""): Result<LinkDevice> = withContext(Dispatchers.IO) {
        runCatching {
            if (_devices.value.size >= MAX_DEVICES) error("This device already has $MAX_DEVICES connected devices.")
            val (pair, public) = LinkCrypto.newKeyPair()
            val payload = JSONObject()
                .put("code", code.trim()).put("phoneId", me).put("phoneName", this@LinkHub.name).put("kind", kind)
                .put("port", LinkRemote.start() ?: LINK_PORT).put("pub", public).put("protocol", PROTOCOL)
                .put("connect", connectIdentity()).toString().toByteArray()
            val (status, text) = host?.let { overNetwork(it, port, payload) }
                ?: LinkBluetooth.pair(appContext, name, payload)
                ?: error("Couldn't reach the other device. Join the same network, or pair the two in Bluetooth settings.")
            when (status) {
                200 -> Unit
                403 -> error("That code didn't match. Check the other screen and try again.")
                426 -> error("The other device runs an older Ciel. Update it, then try again.")
                409 -> error("The other device isn't pairing, or has all the devices it takes.")
                else -> error("Couldn't pair (error $status).")
            }
            val reply = JSONObject(text)
            val peerId = reply.optString("tvId").ifEmpty { error("Couldn't pair with that device.") }
            val peerPublic = reply.optString("pub").ifEmpty { error("The other device runs an older Ciel. Update it, then try again.") }
            val key = LinkCrypto.sharedKey(pair, peerPublic, code, listOf(me, peerId)) ?: error("Couldn't pair with that device.")
            LinkDevice(peerId, reply.optString("tvName").ifEmpty { "Device" }, key, reply.optString("kind").ifEmpty { "desktop" },
                host, reply.optInt("port", LINK_PORT), System.currentTimeMillis()).also { save(it); joinConnect(reply, it) }
        }
    }

    /** The status and reply, or null when nothing answers at that address. */
    private fun overNetwork(host: String, port: Int, payload: ByteArray): Pair<Int, String>? = runCatching {
        val connection = (URL("http://$host:$port/pair").openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000; readTimeout = 8000; requestMethod = "POST"; doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use { it.write(payload) }
            val status = connection.responseCode
            status to if (status == 200) connection.inputStream.bufferedReader().readText() else ""
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    private var wrongOverBluetooth = 0

    /** A pairing request that came over Bluetooth while a code is showing. */
    @Synchronized
    fun pairOverBluetooth(body: String): Pair<Int, String> {
        val answer = onPair(body, null)
        if (answer.first == 403 && ++wrongOverBluetooth >= MAX_WRONG) {
            _pairing.value = _pairing.value?.copy(code = newCode())
            wrongOverBluetooth = 0
        }
        return answer
    }

    /** A paired computer just reached us from [host]. */
    fun seenAt(id: String, host: String) {
        val device = _devices.value.firstOrNull { it.id == id } ?: return
        if (device.host != host) save(device.copy(host = host))
    }

    fun unpair(id: String) {
        if (_devices.value.none { it.id == id }) return
        _devices.value = _devices.value.filterNot { it.id == id }
        persist()
        if (_devices.value.isEmpty()) LinkSocket.stop()
        LanConnect.forgetLinked(id)
    }

    /** Who this device is to a computer's Ciel Connect, told while pairing. */
    private fun connectIdentity(): JSONObject? = if (kind == "phone") LanConnect.identity() else null

    /** A computer that paired with a code is paired with Connect by the same code. */
    private fun joinConnect(body: JSONObject, device: LinkDevice) {
        if (kind == "phone" && device.kind == "desktop") {
            body.optJSONObject("connect")?.let { LanConnect.rememberLinked(it, device.id, device.key) }
        }
    }

    internal fun save(device: LinkDevice) {
        _devices.value = _devices.value.filterNot { it.id == device.id } + device
        persist()
        LinkRemote.start()
    }

    private fun persist() {
        val array = JSONArray()
        _devices.value.forEach {
            array.put(JSONObject().put("id", it.id).put("name", it.name).put("key", it.key).put("kind", it.kind)
                .put("host", it.host ?: JSONObject.NULL).put("port", it.port).put("at", it.pairedAt))
        }
        prefs.edit().putString("devices", array.toString()).apply()
    }

    private fun parseDevices(text: String): List<LinkDevice> {
        val array = JSONArray(text)
        return (0 until array.length()).map {
            val o = array.getJSONObject(it)
            LinkDevice(o.getString("id"), o.getString("name"), o.getString("key"), o.getString("kind"),
                o.optString("host").takeIf { h -> h.isNotEmpty() && h != "null" }, o.getInt("port"), o.optLong("at"))
        }
    }

    private fun newCode(): String = (SecureRandom().nextInt(900_000) + 100_000).toString()

    private fun constantTimeEquals(a: String, b: String): Boolean =
        java.security.MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    fun localAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && listOf("tun", "tap", "ppp", "wg", "docker", "veth", "dummy").none { p -> it.name.startsWith(p) } }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()
}
