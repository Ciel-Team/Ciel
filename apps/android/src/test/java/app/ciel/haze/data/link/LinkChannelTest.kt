// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkChannelTest {
    @Test fun matchesDesktopVectorsAndRejectsReplay() {
        val script = LinkChannel.transcript("desktop", "phone", "a".repeat(32), "b".repeat(32))
        assertEquals("dc7e2d349689685d95e68b2d3bdfdd9e60b5e3d46712e92a870c91f30b27db35",
            LinkChannel.proof("key", "server", script))
        val client = LinkChannel("key", script, true)
        val server = LinkChannel("key", script, false)
        val packet = client.seal("play".toByteArray())
        assertEquals("00000000000000013a4b35ec2c2d1684362abd92349ad2b5e9201d3c", packet.joinToString("") { "%02x".format(it) })
        val damaged = packet.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        assertNull(server.open(damaged))
        assertArrayEquals("play".toByteArray(), server.open(packet))
        assertNull(server.open(packet))
        assertArrayEquals("ok".toByteArray(), client.open(server.seal("ok".toByteArray())))
    }
}
