// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals

class SongNameTest {
    @Test fun aLongNameKeepsItsEndingForASmallLine() {
        assertEquals("Lean" to "PUBG MOBILE 2026 THEME SONG", shortName("Lean (PUBG MOBILE 2026 THEME SONG)"))
        assertEquals("Get Lucky" to "Radio Edit [feat. Pharrell]", shortName("Get Lucky (Radio Edit [feat. Pharrell])"))
    }

    @Test fun shortNamesAndPlainOnesStayWhole() {
        assertEquals("Stay (Remix)" to null, shortName("Stay (Remix)"))
        assertEquals("A Very Long Song Name Without Brackets" to null, shortName("A Very Long Song Name Without Brackets"))
        assertEquals("(Everything I Do I Do It For You)" to null, shortName("(Everything I Do I Do It For You)"))
    }
}
