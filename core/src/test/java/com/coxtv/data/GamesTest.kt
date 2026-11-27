package com.coxtv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesTest {
    @Test fun scoresShowJustTheNumbersInLogoOrder() {
        val s = LiveScore("Florida 10 - Florida St. 3", "2nd 01:10")
        assertEquals("10–3", s.forSides(listOf("Florida", "Florida State")))
        assertEquals("3–10", s.forSides(listOf("Florida State", "Florida")))
        assertEquals("24–17", LiveScore("24-17", "").forSides(listOf("Tennessee", "Vanderbilt")))
        assertNull(LiveScore("Halftime", "").forSides(listOf("A", "B")))
    }

    @Test fun sameGameAcrossTitleFormats() {
        assertTrue(sameGame("Broncos @ Steelers", "NFL Football: Denver Broncos at Pittsburgh Steelers"))
        assertTrue(sameGame("College Football - Florida at Florida State", "College Football : Florida at Florida State"))
        assertTrue(sameGame("Florida St. at Miami", "Florida State at Miami"))
        assertFalse(sameGame("Florida at Georgia", "Florida State at Georgia"))
    }

    @Test fun gameKeyIgnoresOrderAndAbbreviations() {
        assertEquals(gameKey("Florida at Florida State"), gameKey("Florida State vs Florida"))
        assertEquals(gameKey("Michigan St. at Iowa"), gameKey("Michigan State at Iowa"))
    }
}
