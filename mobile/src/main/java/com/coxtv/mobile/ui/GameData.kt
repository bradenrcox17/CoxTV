package com.coxtv.mobile.ui

import com.coxtv.data.SportsGame
import com.coxtv.data.Teams
import com.coxtv.data.TvRepository

/** "Florida St." and "Florida State" are the same school. */
private fun normKey(name: String): String {
    val k = Teams.key(name)
    return if (k.endsWith("st") && k.length > 4) k + "ate" else k
}

/** The same game whatever channel it's on or how its title is written; null if no two teams. */
fun gameKey(title: String): String? {
    val sides = Teams.sides(title)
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

/**
 * One entry per game: the same game on several channels, or titled differently, shows once, on the
 * channel the server chose for it when there is one. Keeps the incoming order (your teams first).
 */
fun distinctGames(games: List<SportsGame>, preferred: Set<String>): List<SportsGame> {
    val out = LinkedHashMap<String, SportsGame>()
    for (g in games) {
        val key = gameKey(g.title) ?: ("ch:" + g.channel.id)
        val existing = out[key]
        when {
            existing == null -> out[key] = g
            existing.channel.id !in preferred && g.channel.id in preferred -> out[key] = g.copy(mine = existing.mine || g.mine)
        }
    }
    return out.values.toList()
}
