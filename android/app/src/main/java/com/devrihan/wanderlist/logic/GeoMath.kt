package com.devrihan.wanderlist.logic

import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.LatLng
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

fun km(a: LatLng, b: LatLng): Double {
    val r = 6371.0
    fun rad(d: Double) = d * Math.PI / 180
    val dLat = rad(b.lat - a.lat)
    val dLng = rad(b.lng - a.lng)
    val h = sin(dLat / 2).pow(2) + cos(rad(a.lat)) * cos(rad(b.lat)) * sin(dLng / 2).pow(2)
    return 2 * r * asin(sqrt(h))
}

fun formatKm(d: Double): String = when {
    d < 1 -> "${max(50, ((d * 1000) / 50).roundToInt() * 50)} m"
    d < 10 -> String.format(Locale.US, "%.1f km", d)
    else -> "${d.roundToInt()} km"
}

/** What we look up for a spot; '' when there's nothing to go on but the name. */
fun geoQuery(item: Item): String {
    val where = item.location?.trim()?.takeIf { it.isNotEmpty() } ?: item.info?.address?.trim()?.takeIf { it.isNotEmpty() }
    return if (where != null) "${item.title.trim()}, $where" else ""
}

/** The spot's position, if it has been found. */
fun posOf(item: Item): LatLng? {
    val g = item.geo ?: return null
    val lat = g.lat
    val lng = g.lng
    return if (g.failed != true && lat != null && lng != null && g.q == geoQuery(item)) LatLng(lat, lng) else null
}

fun distanceTo(item: Item, here: LatLng?): Double? {
    val p = posOf(item) ?: return null
    return if (here != null) km(here, p) else null
}

private const val RETRY_FAILED = 7 * 86_400_000L

fun needsGeo(item: Item): Boolean {
    val q = geoQuery(item)
    if (q.isEmpty()) return false
    val g = item.geo
    if (g == null || g.q != q) return true
    // "Not found" is retried after a week (and older ones, saved before misses were dated).
    return g.failed == true && (g.at == null || System.currentTimeMillis() - g.at > RETRY_FAILED)
}
