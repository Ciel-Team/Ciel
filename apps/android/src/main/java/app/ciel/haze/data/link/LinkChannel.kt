// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Paired Connect sessions use fresh nonces and independent keys in each direction. */
internal class LinkChannel(key: String, script: String, client: Boolean) {
    private val sendKey = mac(key, (if (client) "c2s|" else "s2c|") + script)
    private val receiveKey = mac(key, (if (client) "s2c|" else "c2s|") + script)
    private var sent = 0L
    private var received = 0L

    @Synchronized fun seal(plain: ByteArray): ByteArray {
        val head = ByteBuffer.allocate(8).putLong(++sent).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(sendKey, "AES"), GCMParameterSpec(128, ByteArray(4) + head))
        return head + cipher.doFinal(plain)
    }
    @Synchronized fun open(frame: ByteArray): ByteArray? = runCatching {
        if (frame.size < 24) return null
        val head = frame.copyOfRange(0, 8)
        val counter = ByteBuffer.wrap(head).long
        if (counter <= received) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(receiveKey, "AES"), GCMParameterSpec(128, ByteArray(4) + head))
        val plain = cipher.doFinal(frame, 8, frame.size - 8)
        received = counter
        plain
    }.getOrNull()

    companion object {
        fun mac(key: String, value: String): ByteArray = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
            doFinal(value.toByteArray())
        }
        fun proof(key: String, role: String, script: String) = mac(key, "$role|$script").joinToString("") { "%02x".format(it) }
        fun validProof(value: String, expected: String) = value.length == 64 &&
            MessageDigest.isEqual(value.toByteArray(), expected.toByteArray())
        fun transcript(client: String, server: String, cn: String, sn: String) = "ciel-connect-v1|$client|$server|$cn|$sn"
    }
}
