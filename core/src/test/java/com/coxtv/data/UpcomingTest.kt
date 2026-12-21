package com.coxtv.data

import com.coxtv.data.db.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpcomingTest {
    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun ch(id: String, name: String, group: String) = Channel(id, 0, 0, name, null, group, "http://x/$id", id, id, false, null)

    private val espn = ch("espn", "USA: ESPN", "USA | Sports")
    private val fs1 = ch("fs1", "USA: FS1", "USA | Sports")
    private val cbsLocal = ch("cbs", "USA: CBS 6 Richmond", "USA | LOCAL - CBS")
    private val nflTeam = ch("nfl1", "NFL: Dallas Cowboys", "USA | NFL Teams")

    private fun c(channel: Channel, title: String, inMin: Long) = Upcoming.Candidate(channel, title, now + inMin * min)

    private fun pick(
        vararg cs: Upcoming.Candidate,
        favorites: Map<String, List<DeviceLink.Team>> = emptyMap(),
        live: List<SportsGame> = emptyList(),
        locals: Set<String> = emptySet(),
    ) = Upcoming.pick(cs.toList(), now, favorites, live, locals)

    @Test fun power4Schools() {
        for (s in listOf("Ohio State Buckeyes", "Florida St.", "Texas A&M", "Ole Miss", "USC", "Miami Hurricanes", "Notre Dame", "West Virginia", "NC State")) {
            assertTrue(s, Power4.isSchool(s))
        }
        for (s in listOf("North Texas", "Kansas City", "Georgia Southern", "Florida Atlantic", "Miami RedHawks", "Colorado State", "Boise State", "Western Michigan", "Coastal Carolina")) {
            assertFalse(s, Power4.isSchool(s))
        }
        assertTrue(Power4.inGame("College Football: Akron at Ohio State"))
        assertFalse(Power4.inGame("College Football: Boise State at San Diego State"))
    }

    @Test fun onlyGamesStartingInTheNext15Minutes() {
        val out = pick(
            c(espn, "NFL Football: Bears at Packers", 5),
            c(fs1, "MLB Baseball: Cubs at Cardinals", 20),
            c(nflTeam, "NFL: Cowboys vs Eagles", -1),
        )
        assertEquals(listOf("NFL Football: Bears at Packers"), out.map { it.title })
    }

    @Test fun bigLeaguesAndPower4CollegeFootballOnly() {
        val out = pick(
            c(espn, "College Football: Boise State at San Diego State", 5),
            c(fs1, "College Football: Akron at Ohio State", 6),
            c(ch("espnu", "USA: ESPNU", "USA | Sports"), "College Basketball: Duke vs Kentucky", 7),
            c(ch("bein", "USA: beIN Sports", "USA | Sports"), "Soccer: Arsenal vs Chelsea", 8),
        )
        assertEquals(listOf("College Football: Akron at Ohio State"), out.map { it.title })
    }

    @Test fun favoriteTeamsFirstInAnySport() {
        val favorites = mapOf("soccer" to listOf(DeviceLink.Team("arsenal", "Arsenal")), "nfl" to listOf(DeviceLink.Team("packers", "Green Bay Packers")))
        val out = pick(
            c(fs1, "MLB Baseball: Cubs at Cardinals", 2),
            c(ch("bein", "USA: beIN Sports", "USA | Sports"), "Soccer: Arsenal vs Chelsea", 10),
            c(espn, "NFL Football: Bears at Packers", 12),
            favorites = favorites,
        )
        assertEquals(
            listOf("Soccer: Arsenal vs Chelsea", "NFL Football: Bears at Packers", "MLB Baseball: Cubs at Cardinals"),
            out.map { it.title },
        )
        assertEquals(listOf(true, true, false), out.map { it.mine })
    }

    private val foxLocal = ch("fox", "USA: FOX 35 Orlando", "USA | LOCAL - FOX")
    private val otherCityFox = ch("fox2", "USA: FOX 5 Atlanta", "USA | LOCAL - FOX")

    @Test fun oneEntryPerGameOnTheBestChannel() {
        // Without your local stations: a league's own channel for pro games.
        val noLocals = pick(
            c(espn, "NFL Football: Cowboys at Eagles", 5),
            c(nflTeam, "NFL: Cowboys at Eagles", 5),
            c(otherCityFox, "NFL Football: Dallas Cowboys vs. Philadelphia Eagles", 5),
        )
        assertEquals(listOf("nfl1"), noLocals.map { it.channel.id })
    }

    @Test fun yourLocalStationsComeFirstForCollegeAndPro() {
        val out = pick(
            c(foxLocal, "NFL Football: Dallas Cowboys at Philadelphia Eagles", 5),
            c(otherCityFox, "NFL Football: Dallas Cowboys at Philadelphia Eagles", 5),
            c(espn, "NFL Football: Cowboys at Eagles", 5),
            c(nflTeam, "NFL: Cowboys at Eagles", 5),
            c(fs1, "College Football: Georgia at Alabama", 10),
            c(cbsLocal, "College Football: Georgia at Alabama", 10),
            locals = setOf("cbs", "fox"),
        )
        assertEquals(listOf("fox", "cbs"), out.map { it.channel.id })
    }

    @Test fun gamesAlreadyLiveAreLeftOut() {
        val live = listOf(SportsGame(espn, "NFL Football: Bears at Packers", "NFL", now + 180 * min))
        val out = pick(c(fs1, "NFL Football: Chicago Bears at Green Bay Packers", 5), live = live)
        assertTrue(out.isEmpty())
    }

    @Test fun studioShowsAreNotGames() {
        assertTrue(pick(c(espn, "NFL Countdown", 5), c(espn, "College Football Pregame: Georgia at Alabama", 5)).isEmpty())
    }
}
