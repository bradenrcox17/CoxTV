package com.coxtv.data

import com.coxtv.data.db.ProgramEntity

/*
 * Live games as the apps show them (phone and Fire TV; the Roku has the same rules in HomeData.brs):
 * the same game across channels and title formats, scores as numbers, your local stations.
 */

/** Team names per title, remembered: the same titles are split over and over when matching games. */
private val sidesMemo = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

private fun sidesOf(title: String): List<String> {
    if (sidesMemo.size > 5000) sidesMemo.clear()
    return sidesMemo.getOrPut(title) { Teams.sides(title) }
}

/** "Florida St." and "Florida State" are the same school. */
private fun normKey(name: String): String {
    val k = Teams.key(name)
    return if (k.endsWith("st") && k.length > 4) k + "ate" else k
}

/** The same game whatever channel it's on or how its title is written; null if no two teams. */
fun gameKey(title: String): String? {
    val sides = sidesOf(title)
    return if (sides.size == 2) sides.map(::normKey).sorted().joinToString("|") else null
}

private val SCORE = Regex("""^(.*?)\s+(\d+)\s*[-–]\s*(.*?)\s+(\d+)$""")
private val BARE_SCORE = Regex("""^(\d+)\s*[-–]\s*(\d+)$""")

/** Score and clock of a live game, when tv.thecoxhome.com has them (college football today). */
data class LiveScore(val raw: String, val status: String) {
    /**
     * Just the numbers, in the order of [sides]: "Florida 10 - Florida St. 3" with sides
     * [Florida State, Florida] gives "3–10". Null when the score can't be read.
     */
    fun forSides(sides: List<String>): String? {
        val text = raw.trim()
        BARE_SCORE.matchEntire(text)?.let { m -> return "${m.groupValues[1]}–${m.groupValues[2]}" }
        val m = SCORE.matchEntire(text) ?: return null
        val (n1, s1, n2, s2) = m.destructured
        if (sides.size == 2) {
            val first = normKey(sides[0])
            if (closeness(first, normKey(n2)) > closeness(first, normKey(n1))) return "$s2–$s1"
        }
        return "$s1–$s2"
    }

    private fun closeness(a: String, b: String): Double {
        var p = 0
        while (p < a.length && p < b.length && a[p] == b[p]) p++
        return p - 0.1 * kotlin.math.abs(a.length - b.length)
    }
}

/** Live scores keyed by [gameKey], so every channel showing a game gets its score. */
fun scoresByGame(guide: TvRepository.CfbGuide?): Map<String, LiveScore> =
    guide?.rows.orEmpty().filter { it.game.live }.mapNotNull { r ->
        val key = gameKey(r.game.matchup) ?: return@mapNotNull null
        key to LiveScore(r.game.score, listOf(r.game.period, r.game.clock).filter { it.isNotBlank() }.joinToString(" "))
    }.toMap()

fun Map<String, LiveScore>.forGame(game: SportsGame): LiveScore? = gameKey(game.title)?.let { this[it] }

/** Channels tv.thecoxhome.com picked for its games: the best copy when a game is on several. */
fun preferredChannels(guide: TvRepository.CfbGuide?): Set<String> =
    guide?.rows.orEmpty().mapNotNullTo(HashSet()) { it.channel?.id }

/** Whether a title's team name means the same team as another's ("Broncos" = "Denver Broncos", "Florida" isn't "Florida State"). */
private fun sameTeam(a: String, b: String): Boolean =
    normKey(a) == normKey(b) || Teams.matches(DeviceLink.Team(Teams.key(a), a), b)

/** Whether two titles are the same game, however each channel writes it. */
fun sameGame(a: String, b: String): Boolean {
    val x = sidesOf(a)
    val y = sidesOf(b)
    if (x.size != 2 || y.size != 2) return false
    return (sameTeam(x[0], y[0]) && sameTeam(x[1], y[1])) || (sameTeam(x[0], y[1]) && sameTeam(x[1], y[0]))
}

/**
 * Moves each game to your local station when that station's guide shows the same game right
 * now (ABC/CBS/NBC/FOX games, college or pro). Regional games your station isn't carrying stay put.
 */
fun localizeGames(games: List<SportsGame>, locals: List<LocalStation>, nowPlaying: Map<String, ProgramEntity>): List<SportsGame> {
    if (locals.isEmpty()) return games
    val airing = locals.mapNotNull { s -> s.channel.epgId?.let { nowPlaying[it] }?.let { s.channel to it.title } }
    if (airing.isEmpty()) return games
    return games.map { g ->
        airing.firstOrNull { (_, title) -> sameGame(title, g.title) }?.let { (ch, _) -> g.copy(channel = ch) } ?: g
    }
}

/**
 * One entry per game: the same game on several channels, or titled differently, shows once, on
 * your local station or the channel the server chose when there is one. Keeps the incoming order
 * (your teams first, then playoff and championship games).
 */
fun distinctGames(games: List<SportsGame>, preferred: Set<String>): List<SportsGame> {
    val out = ArrayList<SportsGame>()
    for (g in games) {
        val i = out.indexOfFirst { it.channel.id == g.channel.id || sameGame(it.title, g.title) }
        when {
            i < 0 -> out += g
            out[i].channel.id !in preferred && g.channel.id in preferred ->
                out[i] = g.copy(mine = out[i].mine || g.mine, postseason = g.postseason ?: out[i].postseason)
            else -> out[i] = out[i].copy(mine = out[i].mine || g.mine, postseason = out[i].postseason ?: g.postseason)
        }
    }
    return out
}

/** Live games as the app shows them: on your local stations where possible, each game once. */
fun shownGames(
    games: List<SportsGame>,
    guide: TvRepository.CfbGuide?,
    locals: List<LocalStation>,
    nowPlaying: Map<String, ProgramEntity>,
): List<SportsGame> {
    val localIds = locals.mapTo(HashSet()) { it.channel.id }
    return distinctGames(localizeGames(games, locals, nowPlaying), localIds + preferredChannels(guide))
}
