package com.devrihan.wanderlist.logic

import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.Settings
import java.util.Calendar
import kotlin.math.floor
import kotlin.math.roundToLong

private const val DAY = 86_400_000L

/** Manual shuffles, keyed by cycle anchor date. Values are item ids. */
typealias Overrides = Map<String, List<String>>

fun cal(ms: Long = System.currentTimeMillis()): Calendar = Calendar.getInstance().apply { timeInMillis = ms }

fun Calendar.dayOfWeek0(): Int = get(Calendar.DAY_OF_WEEK) - 1 // 0 = Sunday

fun startOfDay(ms: Long): Long = cal(ms).apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun addDays(ms: Long, days: Int): Long = cal(ms).apply { add(Calendar.DAY_OF_MONTH, days) }.timeInMillis

fun weekdayOf(ms: Long): Int = cal(ms).dayOfWeek0()

/** Local YYYY-MM-DD for a date. */
fun dateKey(ms: Long): String {
    val c = cal(ms)
    return "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

/**
 * The reminder day that belongs to the current "weekend cycle".
 * A cycle ends on Sunday night, so on Sat/Sun you still see the picks
 * that were sent on Friday.
 */
fun cycleAnchor(weekday: Int, now: Long = System.currentTimeMillis()): Long {
    val today = startOfDay(now)
    val sunday = addDays(today, (7 - weekdayOf(today)) % 7)
    val back = (7 - weekday) % 7
    return addDays(sunday, -back)
}

/** Upcoming reminder moments (strictly in the future). */
fun reminderDates(s: Settings, count: Int, now: Long = System.currentTimeMillis()): List<Long> {
    val first = cycleAnchor(s.weekday, now)
    val out = mutableListOf<Long>()
    var k = 0
    while (out.size < count && k < count + 2) {
        val d = cal(addDays(first, 7 * k)).apply {
            set(Calendar.HOUR_OF_DAY, s.hour); set(Calendar.MINUTE, s.minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        if (d > now + 5_000) out += d
        k++
    }
    return out
}

/** Same 32-bit string hash as the web app, so picks stay the same after the update. */
private fun hash(str: String): Long {
    var h = 1779033703 xor str.length
    for (ch in str) {
        h = (h xor ch.code) * -862048943 // Math.imul(…, 3432918353)
        h = (h shl 13) or (h ushr 19)
    }
    return h.toLong() and 0xffffffffL
}

/** mulberry32 */
private fun rng(seed: Long): () -> Double {
    var s = seed.toInt()
    return {
        s += 0x6d2b79f5
        var t = (s xor (s ushr 15)) * (1 or s)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        ((t xor (t ushr 14)).toLong() and 0xffffffffL) / 4294967296.0
    }
}

/** Pick n items, preferring a mix of categories. Deterministic per seed. */
fun pickItems(pool: List<Item>, n: Int, seed: String): List<Item> {
    val rand = rng(hash(seed))
    val shuffled = pool.sortedWith { a, b -> a.id.compareTo(b.id) }.toMutableList()
    for (i in shuffled.size - 1 downTo 1) {
        val j = floor(rand() * (i + 1)).toInt()
        val t = shuffled[i]
        shuffled[i] = shuffled[j]
        shuffled[j] = t
    }
    val picked = mutableListOf<Item>()
    val seen = mutableSetOf<String>()
    for (it in shuffled) {
        if (picked.size >= n) break
        if (seen.add(it.category.name)) picked += it
    }
    for (it in shuffled) {
        if (picked.size >= n) break
        if (it !in picked) picked += it
    }
    return picked
}

fun picksFor(items: List<Item>, s: Settings, anchorKey: String, overrides: Overrides): List<Item> {
    val pending = items.filter { !it.done }
    val ov = overrides[anchorKey]
    if (ov != null) {
        val chosen = ov.mapNotNull { id -> pending.firstOrNull { it.id == id } }.take(s.picks)
        if (chosen.isNotEmpty()) return chosen
    }
    return pickItems(pending, s.picks, anchorKey)
}

fun daysUntil(d: Long, now: Long = System.currentTimeMillis()): Int =
    ((startOfDay(d) - startOfDay(now)).toDouble() / DAY).roundToLong().toInt()

fun joinNames(names: List<String>): String {
    if (names.size <= 1) return names.joinToString("")
    return "${names.dropLast(1).joinToString(", ")} & ${names.last()}"
}

fun formatTime(h: Int, m: Int): String {
    val ampm = if (h >= 12) "PM" else "AM"
    val hh = if (h % 12 == 0) 12 else h % 12
    return "$hh:${m.toString().padStart(2, '0')} $ampm"
}

fun weekendLabel(now: Long): String {
    val d = weekdayOf(now)
    if (d == 6 || d == 0) return "It's the weekend 🎉"
    if (d == 5) return "Weekend starts tonight"
    val n = 6 - d
    return "Weekend in $n day${if (n == 1) "" else "s"}"
}
