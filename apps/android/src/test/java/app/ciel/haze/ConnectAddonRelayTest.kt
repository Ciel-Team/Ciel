package app.ciel.haze

import app.ciel.haze.connect.ConnectAddonRelay
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectAddonRelayTest {
    @Test fun onlyConfiguredHttpsEndpointsAreAllowed() {
        val base = "https://example.com/addon?token=secret"
        assertTrue(ConnectAddonRelay.matches("https://example.com/addon/stream/a%2Fb?token=secret", base))
        assertFalse(ConnectAddonRelay.matches("https://evil.example/addon/search?token=secret", base))
        assertFalse(ConnectAddonRelay.matches("https://example.com/addon/admin?token=secret", base))
        assertFalse(ConnectAddonRelay.matches("https://example.com/addon/search", base))
        assertFalse(ConnectAddonRelay.matches("http://example.com/addon/search?token=secret", base))
        assertTrue(ConnectAddonRelay.matches("https://signature.ciel.party/v1/signatures?artist=A", "https://signature.ciel.party"))
    }
}
