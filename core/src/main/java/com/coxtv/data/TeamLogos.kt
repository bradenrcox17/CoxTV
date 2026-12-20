package com.coxtv.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

/** A team as ESPN describes it: short name, colors (hex, no '#') and logo links. */
data class TeamInfo(
    val abbr: String,
    val name: String,
    val color: String?,
    val altColor: String?,
    val logo: String?,
    /** The version of the logo made for dark backgrounds, when ESPN has one. */
    val logoDark: String?,
)

/**
 * Team logos and colors for every league the app finds games in, from ESPN's public team lists
 * (site.api.espn.com). Each league's list is downloaded once and kept on disk for a week, so
 * looking a team up is a map lookup after the first time.
 */
class TeamLogos(context: Context, private val http: OkHttpClient) {
    private val dir = File(context.filesDir, "team-logos").apply { mkdirs() }
    private val mutex = Mutex()
    private val loaded = HashMap<String, Index>()

    private class Index(val byKey: Map<String, TeamInfo>)

    /** ESPN sport/league paths for each of the app's leagues (Sports.LEAGUES). */
    private fun slugsFor(league: String): List<String> = when (league) {
        "NFL" -> listOf("football/nfl")
        "College Football" -> listOf("football/college-football")
        "NBA" -> listOf("basketball/nba")
        "WNBA" -> listOf("basketball/wnba")
        "College Basketball" -> listOf("basketball/mens-college-basketball", "basketball/womens-college-basketball")
        "MLB" -> listOf("baseball/mlb")
        // Schools have the same logos in every sport.
        "College Baseball" -> listOf("football/college-football", "basketball/mens-college-basketball")
        "NHL" -> listOf("hockey/nhl")
        "Soccer" -> SOCCER
        "College Sports" -> listOf("football/college-football", "basketball/mens-college-basketball")
        "Football" -> listOf("football/nfl", "football/college-football")
        "Basketball" -> listOf("basketball/nba", "basketball/mens-college-basketball")
        "Baseball" -> listOf("baseball/mlb")
        "Hockey" -> listOf("hockey/nhl")
        else -> emptyList()
    }

    /** The team named in a game title's side ("Tennessee", "Atlanta Braves"), or null. */
    suspend fun find(league: String, side: String): TeamInfo? {
        val slugs = slugsFor(league)
        if (slugs.isEmpty() || side.isBlank()) return null
        val keys = keysFor(side)
        for (slug in slugs) {
            val index = index(slug) ?: continue
            for (k in keys) index.byKey[k]?.let { return it }
        }
        return null
    }

    /** Lookup keys for a name as titles write it: "Michigan St." also tries "Michigan State". */
    private fun keysFor(side: String): List<String> {
        val name = side.replace(Regex("""^#\d+\s+"""), "")
        // Favorites are often saved as "University of Tennessee" or "Auburn University".
        val short = name.split(Regex("""\s+""")).filterNot { it.lowercase() in FILLER }.joinToString(" ")
        val out = LinkedHashSet<String>()
        for (n in listOf(name, short)) {
            val base = Teams.key(n)
            if (base.isEmpty()) continue
            out += base
            if (base.endsWith("st")) out += base + "ate"
            if (base.startsWith("st") && !base.startsWith("state")) out += "saint" + base.removePrefix("st")
        }
        return out.toList()
    }

    private suspend fun index(slug: String): Index? = mutex.withLock {
        loaded[slug]?.let { return@withLock it }
        val json = withContext(Dispatchers.IO) { cachedOrFetch(slug) } ?: return@withLock null
        val index = runCatching { parse(json, pro = !slug.contains("college")) }
            .onFailure { Log.w(TAG, "team list $slug: ${it.message}") }
            .getOrNull() ?: return@withLock null
        loaded[slug] = index
        index
    }

    private fun cachedOrFetch(slug: String): String? {
        val file = File(dir, slug.replace('/', '_') + ".json")
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < WEEK
        if (fresh) return runCatching { file.readText() }.getOrNull()
        val url = "https://site.api.espn.com/apis/site/v2/sports/$slug/teams?limit=1000"
        val body = runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body.string() else null
            }
        }.onFailure { Log.w(TAG, "team list $slug: ${it.message}") }.getOrNull()
        if (body != null) {
            runCatching { file.writeText(body) }
            return body
        }
        // Offline: an old copy is better than none.
        return if (file.exists()) runCatching { file.readText() }.getOrNull() else null
    }

    private fun parse(json: String, pro: Boolean): Index {
        val teams = JSONObject(json).getJSONArray("sports").getJSONObject(0)
            .getJSONArray("leagues").getJSONObject(0).getJSONArray("teams")
        val byKey = HashMap<String, TeamInfo>(teams.length() * 4)
        // First team wins a key, except a full name always beats a shorter one.
        val weak = HashSet<String>()
        fun put(key: String, info: TeamInfo, strong: Boolean) {
            if (key.length < 2) return
            val existing = byKey[key]
            if (existing == null || (strong && key in weak)) {
                byKey[key] = info
                if (strong) weak.remove(key) else weak.add(key)
            }
        }
        for (i in 0 until teams.length()) {
            val t = teams.getJSONObject(i).optJSONObject("team") ?: continue
            var logo: String? = null
            var dark: String? = null
            val logos = t.optJSONArray("logos")
            if (logos != null) {
                for (j in 0 until logos.length()) {
                    val l = logos.getJSONObject(j)
                    val href = l.optString("href").takeIf { it.isNotBlank() } ?: continue
                    val rel = l.optJSONArray("rel")
                    val rels = if (rel == null) emptyList() else List(rel.length()) { rel.optString(it) }
                    if ("dark" in rels) { if (dark == null) dark = href } else if (logo == null) logo = href
                }
            }
            val display = t.optString("displayName")
            val location = t.optString("location")
            val nickname = t.optString("name")
            val info = TeamInfo(
                abbr = t.optString("abbreviation").ifBlank { display.take(4).uppercase() },
                name = t.optString("shortDisplayName").ifBlank { display },
                color = t.optString("color").takeIf { it.length == 6 },
                altColor = t.optString("alternateColor").takeIf { it.length == 6 },
                logo = logo,
                logoDark = dark,
            )
            put(Teams.key(display), info, strong = true)
            put(Teams.key("$location $nickname"), info, strong = true)
            put(Teams.key(location), info, strong = false)
            put(Teams.key(t.optString("shortDisplayName")), info, strong = false)
            put(Teams.key(t.optString("nickname")), info, strong = false)
            // Pro titles often use just the nickname ("Braves") or abbreviation; in college
            // those repeat across schools (dozens of "Tigers"), so only pro leagues get them.
            if (pro) {
                put(Teams.key(nickname), info, strong = false)
                put(Teams.key(t.optString("abbreviation")), info, strong = false)
            }
        }
        return Index(byKey)
    }

    private companion object {
        const val TAG = "CoxTV"
        const val WEEK = 7 * 24 * 3_600_000L
        val FILLER = setOf("university", "college", "of", "the")
        val SOCCER = listOf(
            "soccer/usa.1", "soccer/eng.1", "soccer/esp.1", "soccer/ita.1", "soccer/ger.1",
            "soccer/fra.1", "soccer/mex.1", "soccer/uefa.champions",
        )
    }
}
