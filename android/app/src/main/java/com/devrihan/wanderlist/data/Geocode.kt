package com.devrihan.wanderlist.data

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.devrihan.wanderlist.logic.geoQuery
import com.devrihan.wanderlist.logic.needsGeo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.cos

/**
 * Finds spots on the map with OpenStreetMap's free lookup services, straight from the phone.
 * Nominatim asks for at most one request a second, so requests are spaced out.
 */
object Geocode {
    class Unavailable(msg: String) : Exception(msg)

    private data class Hit(val lat: Double, val lng: Double, val name: String)

    private const val NOMINATIM = "https://nominatim.openstreetmap.org/search"
    private const val PHOTON = "https://photon.komoot.io/api/"
    private const val UA = "Wanderlist Android app"

    private val cache = HashMap<String, Hit?>()
    private val gate = Mutex()
    private var last = 0L

    private suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val conn = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("User-Agent", UA)
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
        } catch (e: IOException) {
            throw Unavailable("offline")
        }
        try {
            val code = try { conn.responseCode } catch (e: IOException) { throw Unavailable("offline") }
            if (code !in 200..299) throw Unavailable("http $code")
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: IOException) {
            throw Unavailable("offline")
        } finally {
            conn.disconnect()
        }
    }

    /** Nominatim, one at a time, ≥1.1 s apart. */
    private suspend fun nominatim(q: String): Hit? {
        val k = "n|${q.lowercase()}"
        if (cache.containsKey(k)) return cache[k]
        val hit = gate.withLock {
            val wait = last + 1100 - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            last = System.currentTimeMillis()
            val body = get("$NOMINATIM?format=jsonv2&limit=1&q=${Uri.encode(q)}", mapOf("Accept-Language" to "en"))
            val arr = runCatching { JsonCodec.parseToJsonElement(body).jsonArray }.getOrNull() ?: JsonArray(emptyList())
            val h = arr.firstOrNull()?.jsonObject
            h?.let {
                val lat = it["lat"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                val lon = it["lon"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                if (lat == null || lon == null) null
                else Hit(lat, lon, it["name"]?.jsonPrimitive?.contentOrNull?.takeIf { n -> n.isNotEmpty() } ?: it["display_name"]?.jsonPrimitive?.contentOrNull ?: "")
            }
        }
        cache[k] = hit
        return hit
    }

    private suspend fun photon(q: String, near: Hit?): Hit? {
        val bias = if (near != null) "&lat=${near.lat}&lon=${near.lng}" else ""
        val body = get("$PHOTON?limit=3&lang=en&q=${Uri.encode(q)}$bias")
        val features = runCatching { JsonCodec.parseToJsonElement(body).jsonObject["features"]?.jsonArray }.getOrNull() ?: return null
        for (f in features) {
            val o = f as? JsonObject ?: continue
            val c = o["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: continue
            if (c.size != 2) continue
            val lng = c[0].jsonPrimitive.doubleOrNull ?: continue
            val lat = c[1].jsonPrimitive.doubleOrNull ?: continue
            return Hit(lat, lng, o["properties"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull ?: "")
        }
        return null
    }

    // ── matching ────────────────────────────────────────────────────────────

    private val GENERIC = setOf(
        "the", "cafe", "café", "coffee", "restaurant", "bar", "kitchen", "house", "and", "museum", "park", "lake",
        "hotel", "bistro", "eatery", "center", "centre", "gallery", "of", "art", "temple", "garden", "gardens", "club",
    )

    private val NON_WORD = Regex("""[^\p{L}\p{N} ]+""")
    private fun words(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFKD)
        .replace(NON_WORD, " ")
        .split(Regex("""\s+"""))
        .filter { it.length >= 3 }

    /** The found place's name shares a distinctive word with the spot's name. */
    private fun sameName(title: String, found: String): Boolean {
        val want = words(title).filter { it !in GENERIC }
        val got = words(found).toSet()
        if (want.isEmpty()) return words(title).all { it in got }
        return want.any { it in got }
    }

    private val PIN = Regex("""\b\d{6}\b""")
    private val INDIA = Regex("""\bindia\b""", RegexOption.IGNORE_CASE)
    private val HOUSE_NO = Regex("""^[\d/ -]+[a-z]?$""", RegexOption.IGNORE_CASE)

    /** "98/a, 30th Cross Rd, 7th Block, Jayanagar, Bengaluru, Karnataka 560070" → ["Jayanagar, Bengaluru, Karnataka", "Bengaluru, Karnataka"] */
    private fun areas(where: String): List<String> {
        val parts = where.split(",")
            .map { it.replace(PIN, "").replace(INDIA, "").trim() }
            .filter { it.isNotEmpty() && !HOUSE_NO.matches(it) }
        val out = mutableListOf(parts.takeLast(3).joinToString(", "), parts.takeLast(2).joinToString(", "))
        if (parts.size <= 2) out.add(0, parts.joinToString(", "))
        return out.filter { it.isNotEmpty() }.distinct()
    }

    private fun within(a: Hit, b: Hit, km: Double) =
        abs(a.lat - b.lat) < km / 111 && abs(a.lng - b.lng) < km / (111 * cos(a.lat * Math.PI / 180))

    data class Found(val lat: Double, val lng: Double, val approx: Boolean)

    /**
     * The spot itself when we can find it (with a matching name, near its area), else just its
     * area (approx), else null. Throws [Unavailable] when the services can't be reached.
     */
    suspend fun locate(title: String, where: String): Found? {
        val cands = areas(where)
        var area: Hit? = null
        for (a in cands) {
            area = nominatim(a)
            if (area != null) break
        }
        val short = cands.lastOrNull() ?: where
        fun ok(h: Hit?): Boolean = h != null && sameName(title, h.name) && (area == null || within(h, area, 40.0))

        var exact = nominatim("$title, $short")
        if (!ok(exact)) exact = photon("$title $short", area)
        if (ok(exact)) return Found(exact!!.lat, exact.lng, false)
        return area?.let { Found(it.lat, it.lng, true) }
    }
}

/**
 * Looks up map positions for spots that don't have one yet (or whose name/location changed),
 * one at a time, and saves them on the spot so buddies don't redo it.
 */
class Geocoder(private val items: () -> List<Item>, private val onGeo: (String, Geo) -> Unit) {
    var pending by mutableIntStateOf(0); private set
    private var busy = false
    // Failed requests (offline, service down) are retried next session, not in a loop.
    private val tried = HashSet<String>()

    private fun key(i: Item) = "${i.id}|${geoQuery(i)}"
    private fun todo() = items().filter { needsGeo(it) && key(it) !in tried }

    /** Call when items change; runs the lookup loop if there's work and it isn't running. */
    suspend fun run(enabled: Boolean) {
        val work = todo()
        pending = work.size
        if (!enabled || busy || work.isEmpty()) return
        busy = true
        try {
            while (true) {
                val it = todo().firstOrNull() ?: break
                val q = geoQuery(it)
                tried += key(it)
                val r = try {
                    Geocode.locate(it.title.trim(), it.location?.trim()?.takeIf { s -> s.isNotEmpty() } ?: it.info?.address?.trim() ?: "")
                } catch (e: Geocode.Unavailable) {
                    break // offline or the service is down: try again next session
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    continue
                }
                val cur = items().firstOrNull { x -> x.id == it.id }
                if (cur != null && geoQuery(cur) == q) {
                    onGeo(it.id, if (r != null) Geo(q, r.lat, r.lng, approx = if (r.approx) true else null) else Geo(q, failed = true, at = System.currentTimeMillis()))
                }
                pending = maxOf(0, pending - 1)
            }
        } finally {
            busy = false
            pending = todo().size
        }
    }
}
