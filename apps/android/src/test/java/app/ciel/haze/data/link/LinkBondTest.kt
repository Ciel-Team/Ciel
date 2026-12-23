package app.ciel.haze.data.link

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkBondTest {
    /** The same values as the desktop's test: the two must agree. */
    @Test
    fun oneKeyMakesTheOtherAsTheComputerDoes() {
        val key = "5fe606f852e508c27f03b085df0f260426e74408543e9121f9886b9ea8e4a408"
        val connect = LinkBond.connectKey(key)
        assertEquals("U7z2+toleyJgtWPVLVVK99nctVco4wdt1qzxl5vFAOA=", connect)
        assertEquals("bee5e59000cd9e11c7be852af2d569a83d7b9393f4cdbd4f196f318ce9a5e520", LinkBond.linkKey(connect))
    }
}
