package app.ciel.haze.data.links

import kotlin.test.Test
import kotlin.test.assertEquals

class CielShareLinksTest {
    @Test fun canonicalLinksEncodeTheirValues() {
        assertEquals("https://ciel.party/watch?v=abc_123", CielShareLinks.watch("abc_123"))
        assertEquals("https://ciel.party/playlist?list=PL123", CielShareLinks.playlist("VLPL123"))
        assertEquals("https://ciel.party/channel/UC123", CielShareLinks.channel("UC123"))
        assertEquals("https://ciel.party/browse/MPRE%3A123", CielShareLinks.browse("MPRE:123"))
        assertEquals("https://ciel.party/search?q=night%20%26%20day", CielShareLinks.search("night & day"))
    }
}
