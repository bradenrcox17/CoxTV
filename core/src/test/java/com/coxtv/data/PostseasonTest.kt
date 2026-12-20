package com.coxtv.data

import com.coxtv.data.db.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostseasonTest {
    private fun post(title: String, league: String, desc: String? = null) = Postseason.fromGuide(title, desc, league)

    @Test fun proPlayoffsFromTheGuide() {
        assertTrue(post("NFL Wild Card: Bills at Chiefs", "NFL"))
        assertTrue(post("NFL Football: Bills at Chiefs", "NFL", "AFC Divisional Round. Buffalo visits Kansas City."))
        assertTrue(post("Super Bowl LXI: Eagles vs. Ravens", "NFL"))
        assertTrue(post("NBA Playoffs: Celtics at Knicks", "NBA"))
        assertTrue(post("NBA Basketball: Lakers at Nuggets", "NBA", "Western Conference Finals, Game 3."))
        assertTrue(post("2026 World Series: Dodgers vs. Yankees", "MLB"))
        assertTrue(post("ALCS Game 4: Yankees at Astros", "MLB"))
        assertTrue(post("Stanley Cup Playoffs: Bruins at Panthers", "NHL"))
        assertTrue(post("MLS Cup Playoffs: LAFC vs. Seattle Sounders", "Soccer"))
        assertTrue(post("WNBA Finals: Liberty at Aces", "WNBA"))
    }

    @Test fun collegePostseason() {
        assertTrue(post("SEC Championship: Georgia vs. Alabama", "College Football"))
        assertTrue(post("College Football Playoff Quarterfinal: Rose Bowl: Ohio State vs. Oregon", "College Football"))
        assertTrue(post("NCAA Tournament: Duke vs. Kentucky", "College Basketball"))
        assertTrue(post("SEC Tournament: Tennessee vs. Auburn", "College Basketball"))
        assertTrue(post("Men's College World Series: LSU vs. Florida", "College Baseball"))
        assertTrue(post("NCAA Baseball Super Regional: Texas vs. Stanford", "College Baseball"))
    }

    @Test fun regularSeasonIsNot() {
        assertFalse(post("NFL Football: Bills at Chiefs", "NFL", "A playoff rematch with the AFC East in the playoff hunt."))
        assertFalse(post("College Football: Georgia at Alabama", "College Football"))
        assertFalse(post("Gasparilla Bowl: UCF vs. Tulane", "College Football"))
        assertFalse(post("Little League World Series: Japan vs. Texas", "Baseball"))
        assertFalse(post("Pro Bowl Games", "NFL"))
        assertFalse(post("Maui Invitational: Duke vs. Kansas", "College Basketball"))
        assertFalse(post("Champions League Final: Arsenal vs. Real Madrid", "Soccer"))
        assertFalse(post("PGA Championship: Final Round", "Golf"))
    }

    @Test fun serverListGivesTheRound() {
        val list = listOf(DeviceLink.PostseasonGame("NFL", "Buffalo Bills at Kansas City Chiefs", "AFC Divisional Round", 1_000_000_000_000))
        assertEquals("AFC Divisional Round", Postseason.label("NFL Football: Bills at Chiefs", null, "NFL", 1_000_000_000_000, list))
        // A regular-season meeting weeks earlier isn't the playoff game.
        assertNull(Postseason.label("NFL Football: Bills at Chiefs", null, "NFL", 1_000_000_000_000 - 30L * 86_400_000, list))
        assertEquals("Postseason", Postseason.label("Stanley Cup Final: Oilers at Panthers", null, "NHL", 0, emptyList()))
    }

    @Test fun collegeBaseballIsItsOwnLeagueAndUsesYourSchools() {
        assertEquals("College Baseball", Sports.league("NCAA Baseball: LSU vs. Florida", "USA: SEC Network"))
        assertEquals("College Baseball", Sports.league("LSU Tigers at Arkansas Razorbacks (Baseball)", "USA: SEC Network+ 3"))
        assertEquals("College Baseball", Sports.league("Baseball: Oregon State at UCLA", "USA: Big Ten Network"))
        assertEquals("College Sports", Sports.league("Louisville Cardinals vs. Miami Hurricanes", "USA: ACC Network"))
        assertEquals("MLB", Sports.league("MLB Baseball: Detroit Tigers at Cleveland Guardians", "USA: Bally Sports Detroit"))
        assertEquals("MLB", Sports.league("Tigers at Guardians", "USA: Bally Sports Detroit"))
        assertEquals("ncaaf", Teams.sportFor("College Baseball"))
        val fav = mapOf("ncaaf" to listOf(DeviceLink.Team("lsu", "LSU")))
        assertTrue(Teams.isMine("NCAA Baseball: LSU vs. Florida", "College Baseball", fav))
    }

    @Test fun upcomingOrderIsYourTeamsThenPostseasonThenTheRest() {
        val now = 1_800_000_000_000L
        fun ch(id: String) = Channel(id, 0, 0, "USA: $id", null, "USA | Sports", "http://x/$id", id, id, false, null)
        fun c(id: String, title: String, inMin: Long, desc: String? = null) = Upcoming.Candidate(ch(id), title, now + inMin * 60_000, desc)
        val fav = mapOf("ncaaf" to listOf(DeviceLink.Team("lsu", "LSU")))
        val out = Upcoming.pick(
            listOf(
                c("espn", "NFL Football: Bears at Packers", 1),
                c("espnu", "NCAA Tournament: Duke vs. Kentucky", 5),
                c("secn", "NCAA Baseball: LSU vs. Florida", 10),
                c("fs1", "College Basketball: Duke vs. Kentucky", 2), // regular season, not yours: left out
                c("abc", "NFL Football: Bills at Chiefs", 12, "AFC Divisional Round."),
            ),
            now, fav, emptyList(), emptySet(),
        )
        assertEquals(
            listOf("NCAA Baseball: LSU vs. Florida", "NCAA Tournament: Duke vs. Kentucky", "NFL Football: Bills at Chiefs", "NFL Football: Bears at Packers"),
            out.map { it.title },
        )
        assertEquals(listOf(null, "Postseason", "Postseason", null), out.map { it.postseason })
    }
}
