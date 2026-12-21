package com.coxtv.data

import com.coxtv.data.db.Channel

/*
 * Home's "Upcoming" row: games that start in the next 15 minutes. Your teams' games come first
 * (any sport), then playoff and championship games ([Postseason]), then NFL, NBA, MLB and NHL
 * games and college football games with a Power 4 team. Same rules as the Roku app (HomeData.brs).
 */

/** A game that hasn't started yet, for Home's "Upcoming" row. */
data class UpcomingGame(
    val channel: Channel, val title: String, val league: String, val startMs: Long, val mine: Boolean = false,
    /** "AFC Divisional Round" / "Postseason" for a playoff or championship game, else null. */
    val postseason: String? = null,
)

object Upcoming {
    /** How far ahead the row looks. */
    const val WINDOW_MS = 15 * 60_000L

    /** At most this many cards. */
    const val LIMIT = 20

    /** "In 6 min" ("Starting now" in its last minute). */
    fun startsIn(startMs: Long, nowMs: Long): String {
        val mins = (startMs - nowMs + 59_999) / 60_000
        return if (mins <= 1) "Starting now" else "In $mins min"
    }

    /** A programme in the guide that starts soon, on the channel that shows it. */
    data class Candidate(val channel: Channel, val title: String, val startMs: Long, val description: String? = null)

    /**
     * Whether a game belongs in the row: your teams, playoff and championship games, the big pro
     * leagues, Power 4 college football. (College basketball and baseball: your teams and the
     * postseason only.)
     */
    fun isOfInterest(title: String, league: String, mine: Boolean, postseason: Boolean = false): Boolean =
        mine || postseason || league in Sports.PRO_LEAGUES || (league == "College Football" && Power4.inGame(title))

    /**
     * The games for the row, one per game: your teams first, then by start time. Uses the same
     * channel rules as "Sports on now" (US channels, NFL/NBA/MLB/NHL on their own channels rather
     * than a local station's copy) and prefers your local stations for everything else. Games
     * already live (in [live]) are left out.
     */
    fun pick(
        candidates: List<Candidate>,
        nowMs: Long,
        favorites: Map<String, List<DeviceLink.Team>>,
        live: List<SportsGame>,
        localIds: Set<String>,
        postseasonList: List<DeviceLink.PostseasonGame> = emptyList(),
    ): List<UpcomingGame> {
        val found = ArrayList<Pair<Int, UpcomingGame>>()
        for (c in candidates) {
            if (c.startMs < nowMs || c.startMs >= nowMs + WINDOW_MS) continue
            val ch = c.channel
            if (!ChannelGroups.isUs(ch.name, ch.groupName)) continue
            val chText = ch.name + " " + ch.groupName
            if (!Sports.isGame(c.title, chText) || Sports.isMultiGame(c.title)) continue
            val league = Sports.league(c.title, chText)
            val mine = Teams.isMine(c.title, league, favorites)
            val post = Postseason.label(c.title, c.description, league, c.startMs, postseasonList)
            if (!isOfInterest(c.title, league, mine, post != null)) continue
            // Which copy of a game to list: your local station (as Live sports does), then a
            // league's own channel, then any. Other cities' locals never list a pro game.
            val rank = when {
                league in Sports.PRO_LEAGUES && Sports.isLocal(ch.groupName) && ch.id !in localIds -> continue
                ch.id in localIds -> 0
                league in Sports.PRO_LEAGUES && Sports.isDedicated(ch.name, ch.groupName) -> 1
                else -> 2
            }
            found += rank to UpcomingGame(ch, c.title, league, c.startMs, mine, post)
        }
        // Your local station showing one of these games, college or pro ("College Football: Georgia
        // at Alabama" on CBS isn't a game by the title alone, as CBS isn't a sports channel): list it
        // there, as Live sports does (localizeGames).
        if (localIds.isNotEmpty()) {
            for (c in candidates) {
                if (c.channel.id !in localIds || found.any { it.second.channel.id == c.channel.id }) continue
                if (c.startMs < nowMs || c.startMs >= nowMs + WINDOW_MS) continue
                val match = found.firstOrNull { sameGame(it.second.title, c.title) }?.second ?: continue
                found += 0 to match.copy(channel = c.channel, title = c.title, startMs = c.startMs)
            }
        }
        val out = ArrayList<UpcomingGame>()
        // Stable sort: channel order within a rank.
        for ((_, g) in found.sortedBy { it.first }) {
            if (live.any { sameGame(it.title, g.title) || Sports.gameKey(it.title) == Sports.gameKey(g.title) }) continue
            val i = out.indexOfFirst {
                (it.channel.id == g.channel.id && it.startMs == g.startMs) || sameGame(it.title, g.title) || Sports.gameKey(it.title) == Sports.gameKey(g.title)
            }
            if (i < 0) {
                out += g
            } else {
                // Another channel's copy: keep what either one knows (your team, the playoff round).
                val o = out[i]
                out[i] = o.copy(mine = o.mine || g.mine, postseason = if (o.postseason == null || o.postseason == "Postseason") g.postseason ?: o.postseason else o.postseason)
            }
        }
        return out.sortedWith(
            compareBy<UpcomingGame>({ gameRank(it.mine, it.postseason != null) }, { it.startMs }, { Sports.LEAGUES.indexOf(it.league) }, { it.title.lowercase() }),
        ).take(LIMIT)
    }
}

/**
 * The Power 4 conferences' football schools (SEC, Big Ten, Big 12, ACC; 2026 membership) and
 * Notre Dame, under the names game titles use for them.
 */
object Power4 {
    private val SCHOOLS = listOf(
        // SEC
        "Alabama", "Arkansas", "Auburn", "Florida", "Georgia", "Kentucky", "LSU", "Louisiana State",
        "Mississippi State", "Missouri", "Oklahoma", "Ole Miss", "Mississippi", "South Carolina", "Tennessee",
        "Texas", "Texas A&M", "Vanderbilt",
        // Big Ten
        "Illinois", "Indiana", "Iowa", "Maryland", "Michigan", "Michigan State", "Minnesota", "Nebraska",
        "Northwestern", "Ohio State", "Oregon", "Penn State", "Purdue", "Rutgers", "UCLA", "USC",
        "Southern California", "Washington", "Wisconsin",
        // Big 12
        "Arizona", "Arizona State", "Baylor", "BYU", "Brigham Young", "Cincinnati", "Colorado", "Houston",
        "Iowa State", "Kansas", "Kansas State", "Oklahoma State", "TCU", "Texas Christian", "Texas Tech",
        "UCF", "Central Florida", "Utah", "West Virginia",
        // ACC
        "Boston College", "California", "Cal", "Clemson", "Duke", "Florida State", "Georgia Tech",
        "Louisville", "Miami", "NC State", "North Carolina State", "North Carolina", "Pittsburgh", "Pitt",
        "SMU", "Southern Methodist", "Stanford", "Syracuse", "Virginia", "Virginia Tech", "Wake Forest",
        // Independent, but plays a Power 4 schedule
        "Notre Dame",
    )

    /**
     * Words that make a different school when a title adds them: "Kansas State" isn't Kansas,
     * "North Texas" isn't Texas, "Miami RedHawks" (Ohio) isn't Miami.
     */
    private val OTHER_SCHOOL = setOf(
        "state", "tech", "a&m", "am", "international", "southern", "northern", "eastern", "western", "central",
        "christian", "poly", "atlantic", "north", "south", "east", "west", "coastal", "george", "pine", "city",
        "methodist", "redhawks", "valley", "upstate",
    )

    private val SPLIT = Regex("""[^\p{L}\p{N}&]+""")

    /** "St." means State. */
    private fun words(s: String): Set<String> =
        s.lowercase().split(SPLIT).filter { it.isNotBlank() }.map { if (it == "st") "state" else it }.toSet()

    private val NAMES: List<Set<String>> = SCHOOLS.map(::words)

    /** Whether a title's team name is a Power 4 school ("Ohio State Buckeyes", "Florida St."). */
    fun isSchool(side: String): Boolean {
        val s = words(side)
        if (s.isEmpty()) return false
        return NAMES.any { t -> s.containsAll(t) && (s - t).none { it in OTHER_SCHOOL } }
    }

    /** Whether a game has at least one Power 4 school in it. */
    fun inGame(title: String): Boolean = Teams.sides(title).any(::isSchool)
}
