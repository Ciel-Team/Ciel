// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

/**
 * One Link request and its reply over any open line: a TCP socket or a Bluetooth one. Used for
 * files, which also go to a TV, where cleartext HTTP through the platform's client is off.
 */
internal object LinkWire {
    /** A call to [device], signed with the key the two made when they paired. */
    fun ask(input: InputStream, output: OutputStream, device: LinkDevice, method: String, path: String, body: ByteArray = ByteArray(0)) =
        ask(input, output, method, path, LinkAuth.header(LinkHub.me, device.key, method, "http://link$path", body), body)

    /** Whether the reply to `/hello` came from [device] and not some other one. */
    fun isFrom(reply: Pair<Int, String>, device: LinkDevice): Boolean =
        reply.first == 200 && JSONObject(reply.second).optString("id") == device.id

    fun ask(input: InputStream, output: OutputStream, method: String, path: String, auth: String, body: ByteArray): Pair<Int, String> {
        val head = "$method $path HTTP/1.1\r\nContent-Length: ${body.size}\r\n${LinkAuth.HEADER}: $auth\r\n\r\n"
        output.write(head.toByteArray())
        output.write(body)
        output.flush()
        // A reply reads as a request does: a first line, headers, a length, the body.
        val reply = readLinkRequest(input, 4_000_000) ?: error("The other device closed the connection.")
        val status = reply.target.toIntOrNull() ?: error("The other device didn't answer as Ciel does.")
        return status to String(reply.body)
    }
}
