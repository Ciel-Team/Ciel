package app.ciel.haze

import app.ciel.haze.data.sources.addon.AddonPairingProtocol
import app.ciel.haze.data.sources.addon.AddonAuth
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64

class AddonPairingProtocolTest {
    @Test
    fun `only recoverable Ciel challenges refresh credentials`() {
        assertTrue(AddonAuth.refreshableChallenge("Ciel error=\"stale_proof\""))
        assertTrue(AddonAuth.refreshableChallenge("Ciel error=\"expired\""))
        assertFalse(AddonAuth.refreshableChallenge("Ciel error=\"invalid_proof\""))
        assertFalse(AddonAuth.refreshableChallenge("Bearer error=\"expired\""))
        assertFalse(AddonAuth.refreshableChallenge(null))
    }

    @Test
    fun `pair and session payloads verify using the worker wire format`() {
        val keys = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val challenge = "A".repeat(43)
        val code = "ABCDE12345ABCDE12345ABCDE"
        val decoder = Base64.getUrlDecoder()
        for (pairingCode in listOf(code, null)) {
            val body = AddonPairingProtocol.payload(challenge, keys.public as ECPublicKey, keys.private, pairingCode)
            assertEquals(challenge, body.getValue("challenge").jsonPrimitive.content)
            assertEquals(pairingCode != null, "code" in body)
            if (pairingCode != null) assertEquals(code, body.getValue("code").jsonPrimitive.content)
            val jwk = body.getValue("publicKey").jsonObject
            assertEquals("EC", jwk.getValue("kty").jsonPrimitive.content)
            assertEquals("P-256", jwk.getValue("crv").jsonPrimitive.content)
            val x = decoder.decode(jwk.getValue("x").jsonPrimitive.content)
            val y = decoder.decode(jwk.getValue("y").jsonPrimitive.content)
            assertEquals(32, x.size)
            assertEquals(32, y.size)
            val params = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            val spec = ECPublicKeySpec(ECPoint(BigInteger(1, x), BigInteger(1, y)), params.getParameterSpec(ECParameterSpec::class.java))
            val publicKey = KeyFactory.getInstance("EC").generatePublic(spec)
            val signature = decoder.decode(body.getValue("signature").jsonPrimitive.content)
            assertEquals(64, signature.size)
            fun verify(message: String) = Signature.getInstance("SHA256withECDSAinP1363Format").run {
                initVerify(publicKey); update(message.toByteArray()); verify(signature)
            }
            assertTrue(verify("ciel-pair-session/v1\n$challenge"))
            assertFalse(verify("ciel-pair-session/v1\nother"))
        }
    }
}
