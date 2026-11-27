package com.coxtv.data

import android.content.Context
import android.util.Log
import com.coxtv.data.db.Channel
import java.util.zip.GZIPInputStream
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Your station for one network, chosen by your ZIP code. */
data class LocalStation(val network: String, val channel: Channel, val city: String?, val miles: Int?)

/**
 * Picks your local stations from the playlist's local channels ("USA | LOCAL - CBS", ...):
 * for each network, the station whose city is nearest your ZIP code. Uses a bundled table of
 * US ZIP codes with their coordinates and city (assets/zips.bin), so it works anywhere in
 * the US without a lookup service.
 */
class LocalStations(private val context: Context) {
    private class Place(val lat: Double, val lon: Double, val city: String, val state: String)

    /** ZIP -> place, and city name key -> every place with that name (one per ZIP). */
    @Volatile private var loaded: Pair<Map<String, Place>, Map<String, List<Place>>>? = null
    private val table: Pair<Map<String, Place>, Map<String, List<Place>>>
        get() = loaded ?: synchronized(this) { loaded ?: load().also { if (it.first.isNotEmpty()) loaded = it } }

    private fun load(): Pair<Map<String, Place>, Map<String, List<Place>>> {
        val zips = HashMap<String, Place>(48_000)
        val cities = HashMap<String, MutableList<Place>>(32_000)
        runCatching {
            // Named .bin so the build doesn't treat it as a .gz asset; read it gzipped or plain.
            context.assets.open("zips.bin").use { raw ->
                val input = java.io.BufferedInputStream(raw)
                input.mark(2)
                val gzipped = input.read() == 0x1f && input.read() == 0x8b
                input.reset()
                val stream = if (gzipped) GZIPInputStream(input) else input
                stream.bufferedReader().forEachLine { line ->
                    val f = line.split(',')
                    if (f.size < 5) return@forEachLine
                    val lat = f[1].toDoubleOrNull() ?: return@forEachLine
                    val lon = f[2].toDoubleOrNull() ?: return@forEachLine
                    val p = Place(lat, lon, f[3], f[4])
                    zips[f[0]] = p
                    cities.getOrPut(Teams.key(f[3])) { ArrayList(2) }.add(p)
                }
            }
        }.onFailure { Log.w("CoxTV", "ZIP table: ${it.message}") }
        return zips to cities
    }

    /** "Greeneville, TN" for a ZIP code, or null if it isn't a US ZIP code we know. */
    fun placeName(zip: String): String? = table.first[zip.trim()]?.let { "${it.city}, ${it.state}" }

    /** Your station for each network, nearest first within the network; empty without a ZIP code. */
    fun pick(zip: String, channels: List<Channel>): List<LocalStation> {
        val home = table.first[zip.trim()] ?: return emptyList()
        val best = LinkedHashMap<String, LocalStation>()
        for (ch in channels) {
            if (!Sports.isLocal(ch.groupName)) continue
            val network = networkOf(ch) ?: continue
            // Only stations we can place, within a TV market's reach of you: a network with no
            // station nearby (Univision in Knoxville) gets none rather than one from Atlanta.
            val place = cityOf(ch.name, home) ?: continue
            val miles = distanceMiles(home, place).roundToInt()
            if (miles > MAX_MILES) continue
            val current = best[network]
            if (current == null || miles < (current.miles ?: Int.MAX_VALUE)) {
                best[network] = LocalStation(network, ch, "${place.city}, ${place.state}", miles)
            }
        }
        return NETWORKS.mapNotNull { (name, _) -> best[name] }
    }

    /** The network a local channel carries: from its group ("USA | LOCAL - CBS") or its name. */
    fun networkOf(ch: Channel): String? {
        val text = (ch.groupName + " " + ch.name).uppercase()
        return NETWORKS.firstOrNull { (_, pattern) -> pattern.containsMatchIn(text) }?.first
    }

    /** The city in a channel name ("CBS 8 WVLT KNOXVILLE"), nearest you when a name is shared. */
    private fun cityOf(name: String, home: Place): Place? {
        val words = name.replace(Regex("""\([^)]*\)"""), " ").split(Regex("""[^\p{L}\p{N}.']+"""))
            .filter { it.isNotBlank() && it.uppercase() !in NOISE && !CALL_SIGN.matches(it.uppercase()) && it.any(Char::isLetter) }
        val state = words.lastOrNull { it.length == 2 && it.uppercase() in STATES }?.uppercase()
        var found: Place? = null
        // Longest run of words that names a city ("Johnson City", "Salt Lake City").
        loop@ for (len in 3 downTo 1) {
            for (i in 0..words.size - len) {
                val key = Teams.key(words.subList(i, i + len).joinToString(" "))
                val places = table.second[key] ?: continue
                val inState = if (state != null) places.filter { it.state == state }.ifEmpty { places } else places
                found = inState.minByOrNull { distanceMiles(home, it) }
                break@loop
            }
        }
        return found
    }

    private fun distanceMiles(a: Place, b: Place): Double {
        val r = 3958.8
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(h))
    }

    companion object {
        /** Farthest a station can be and still count as yours (roughly a TV market's reach). */
        const val MAX_MILES = 100

        /** Networks in the order they're listed, with how channel names and groups spell them. */
        val NETWORKS: List<Pair<String, Regex>> = listOf(
            "ABC" to Regex("""\bABC\b"""),
            "CBS" to Regex("""\bCBS\b"""),
            "NBC" to Regex("""\bNBC\b"""),
            "FOX" to Regex("""\bFOX\b"""),
            "CW" to Regex("""\bCW\b"""),
            "PBS" to Regex("""\bPBS\b"""),
            "MyNetworkTV" to Regex("""\b(MY\s?NETWORK|MYNET|MNT)\b"""),
            "ION" to Regex("""\bION\b"""),
            "Univision" to Regex("""\bUNIVISION\b"""),
            "Telemundo" to Regex("""\bTELEMUNDO\b"""),
        )

        private val CALL_SIGN = Regex("""^[KW][A-Z]{2,3}(-?(TV|DT|CD|LD|HD))?$""")
        private val NOISE = setOf(
            "USA", "US", "LOCAL", "HD", "FHD", "UHD", "SD", "4K", "TV", "DT", "CHANNEL", "NEWS", "THE",
            "ABC", "CBS", "NBC", "FOX", "CW", "PBS", "ION", "MNT", "MYNET", "MY", "NETWORK", "UNIVISION", "TELEMUNDO",
            "EAST", "WEST", "BACKUP", "RAW",
        )
        private val STATES = setOf(
            "AL", "AK", "AZ", "AR", "CA", "CO", "CT", "DE", "DC", "FL", "GA", "HI", "ID", "IL", "IN", "IA", "KS",
            "KY", "LA", "ME", "MD", "MA", "MI", "MN", "MS", "MO", "MT", "NE", "NV", "NH", "NJ", "NM", "NY", "NC",
            "ND", "OH", "OK", "OR", "PA", "RI", "SC", "SD", "TN", "TX", "UT", "VT", "VA", "WA", "WV", "WI", "WY",
        )
    }
}
