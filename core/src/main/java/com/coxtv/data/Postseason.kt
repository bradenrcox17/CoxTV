package com.coxtv.data

/*
 * Playoff and championship games, which sort right after your teams' games in Live sports and
 * Upcoming. Two sources:
 *  - tv.thecoxhome.com's /postseason list (from ESPN's schedules), when the device is linked
 *    and the server has it: exact, even when the guide just says "NFL Football: Bills at Chiefs";
 *  - the guide's own words ("Wild Card", "Stanley Cup Playoffs", "SEC Championship"...).
 *
 * Which games count: NFL, NBA, WNBA, MLB, NHL and MLS playoffs; college football conference
 * championships and the College Football Playoff (not other bowl games); the NCAA basketball
 * tournament and conference tournaments; the NCAA baseball tournament (regionals through the
 * College World Series). Same rules as the Roku app (Groups.brs).
 */
object Postseason {
    /** Leagues whose postseason games are flagged. */
    private val LEAGUES = setOf(
        "NFL", "NBA", "WNBA", "MLB", "NHL", "Soccer",
        "College Football", "College Basketball", "College Baseball", "College Sports",
        "Football", "Basketball", "Baseball", "Hockey",
    )

    /** Unmistakable: count in the title or the guide's description. */
    private val STRONG = Regex(
        listOf(
            // NFL
            """wild[ -]card""", """divisional round""", """(?:afc|nfc) championship""", """super bowl""", """nfl playoffs?""",
            // NBA / WNBA
            """(?:nba|wnba) (?:playoffs?|finals|play-in)""", """play-in tournament""", """conference (?:semi)?finals""",
            // MLB
            """world series""", """\b(?:al|nl)(?:ds|cs|wc)\b""", """division series""", """championship series""", """mlb postseason""",
            // NHL
            """stanley cup""",
            // MLS
            """mls cup""",
            // College football
            """college football playoff""", """\bcfp\b""", """(?:sec|acc|big ten|big 12|big xii|pac-12|american|mountain west|sun belt|mac|c-usa|conference usa) (?:football )?championship""",
            """conference championship""",
            // College basketball
            """ncaa (?:men's |women's )?(?:basketball )?tournament""", """march madness""", """first four""", """sweet (?:16|sixteen)""",
            """elite (?:8|eight)""", """final four""", """conference tournament""",
            """(?:sec|acc|big ten|big 12|big east|pac-12|american|atlantic 10|a-10|mountain west|wcc|west coast|missouri valley|mvc|sun belt|mac|c-usa|conference usa|ivy league|big west|big sky|southland|horizon|summit|patriot|colonial|caa) (?:men's |women's )?tournament""",
            // College baseball
            """college world series""", """\bm?cws\b""", """super regional""", """ncaa (?:baseball )?regional""",
        ).joinToString("|", "(?:", ")"),
    )

    /** Count only in the title: descriptions say "in the playoff hunt", "last year's championship". */
    private val WEAK = Regex("""\b(?:playoffs?|postseason|championship|tournament|national title|regional|semifinals?|quarterfinals?|finals)\b""")

    /** Not the postseason, whatever else the text says. */
    private val NOT = Regex("""little league|pro bowl|all-star|all star|preseason|spring training|exhibition|\bnit\b|\bcbi\b|classic|invitational""")

    /** Whether a game in [league] is a playoff or championship game, by the guide's words. */
    fun fromGuide(title: String, description: String?, league: String): Boolean {
        if (league !in LEAGUES) return false
        val t = title.lowercase()
        val all = if (description.isNullOrBlank()) t else t + " " + description.lowercase()
        if (NOT.containsMatchIn(t)) return false
        // Soccer: MLS only (not every cup and league "final" around the world).
        if (league == "Soccer") return t.contains("mls") && (STRONG.containsMatchIn(all) || WEAK.containsMatchIn(t))
        return STRONG.containsMatchIn(all) || WEAK.containsMatchIn(t)
    }

    /** A game on the server's postseason list ("AFC Divisional Round"), when one matches. */
    fun fromServer(title: String, startMs: Long, list: List<DeviceLink.PostseasonGame>): DeviceLink.PostseasonGame? =
        list.firstOrNull { g ->
            (g.startMs == 0L || startMs == 0L || kotlin.math.abs(g.startMs - startMs) < 8 * 3_600_000L) && sameGame(g.matchup, title)
        }

    /**
     * The label for a postseason game ("AFC Divisional Round" from the server, else "Postseason"),
     * or null when it isn't one.
     */
    fun label(title: String, description: String?, league: String, startMs: Long, list: List<DeviceLink.PostseasonGame>): String? =
        fromServer(title, startMs, list)?.round?.ifBlank { "Postseason" } ?: if (fromGuide(title, description, league)) "Postseason" else null
}

/** Sort order for games: your teams' first (0), then playoff and championship games (1), then the rest (2). */
fun gameRank(mine: Boolean, postseason: Boolean): Int = when {
    mine -> 0
    postseason -> 1
    else -> 2
}
