package app.ciel.haze.data.sources.addon

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigInteger
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey

/** Wire format shared with the Ciel pairing Worker. */
internal object AddonPairingProtocol {
    fun payload(challenge: String, publicKey: ECPublicKey, privateKey: PrivateKey, code: String?): JsonObject {
        fun coordinate(value: BigInteger): String {
            val bytes = value.toByteArray().takeLast(32).toByteArray()
            return AddonAuth.b64url(ByteArray(32 - bytes.size) + bytes)
        }
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(privateKey)
            update("ciel-pair-session/v1\n$challenge".toByteArray(Charsets.UTF_8))
            AddonAuth.b64url(AddonAuth.derToRaw(sign()))
        }
        return buildJsonObject {
            put("challenge", challenge)
            put("publicKey", buildJsonObject {
                put("kty", "EC")
                put("crv", "P-256")
                put("x", coordinate(publicKey.w.affineX))
                put("y", coordinate(publicKey.w.affineY))
            })
            put("signature", signature)
            if (code != null) put("code", code)
        }
    }
}
