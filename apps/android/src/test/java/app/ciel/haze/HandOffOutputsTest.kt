// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze

import app.ciel.haze.connect.PairedDevice
import app.ciel.haze.data.link.LinkDevice
import app.ciel.haze.ui.player.handOffOutputs
import org.junit.Assert.assertEquals
import org.junit.Test

class HandOffOutputsTest {
    @Test
    fun aComputerAlreadyListedAsASpeakerIsNotListedTwice() {
        val devices = listOf(
            LinkDevice("l1", "PC", "k", "desktop", null, 0, 0),
            LinkDevice("l2", "TV", "k", "tv", null, 0, 0),
        )
        val paired = listOf(PairedDevice("c1", "PC", "windows", "desktop", "k", 0, link = "l1"))
        assertEquals(listOf("link:l2"), handOffOutputs(devices, paired, setOf("c1")).map { it.id })
        assertEquals(listOf("link:l1", "link:l2"), handOffOutputs(devices, paired, emptySet()).map { it.id })
    }
}
