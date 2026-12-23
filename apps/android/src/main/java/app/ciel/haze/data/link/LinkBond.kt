// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * One pairing for Ciel Connect and Ciel Link: whichever way a phone and a computer pair,
 * the other half's key is made from the one they made. The computer does the same.
 */
object LinkBond {
    private fun hmac(key: String, text: String): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
        doFinal(text.toByteArray())
    }

    /** The Connect key, in base64, from a Link key. */
    fun connectKey(link: String): String = Base64.getEncoder().encodeToString(hmac(link, "ciel-connect-v1"))

    /** The Link key from a Connect key in base64. */
    fun linkKey(connect: String): String = hmac(connect, "ciel-link-v1").joinToString("") { "%02x".format(it) }
}
