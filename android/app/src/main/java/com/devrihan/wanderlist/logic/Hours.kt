package com.devrihan.wanderlist.logic

import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.SpotInfo
import com.devrihan.wanderlist.data.WEEKDAYS_LONG

private val DAY_WORDS: List<Pair<Regex, Int>> = listOf(
    Regex("""\bsun(day)?s?\b""", RegexOption.IGNORE_CASE) to 0,
    Regex("""\bmon(day)?s?\b""", RegexOption.IGNORE_CASE) to 1,
    Regex("""\btue(s|sday)?s?\b""", RegexOption.IGNORE_CASE) to 2,
    Regex("""\bwed(nesday)?s?\b""", RegexOption.IGNORE_CASE) to 3,
    Regex("""\bthu(r|rs|rsday)?s?\b""", RegexOption.IGNORE_CASE) to 4,
    Regex("""\bfri(day)?s?\b""", RegexOption.IGNORE_CASE) to 5,
    Regex("""\bsat(urday)?s?\b""", RegexOption.IGNORE_CASE) to 6,
)

private val CLOSED_AFTER = Regex("""closed\s+(?:on\s+)?((?:\w+[\s,&/and]*){1,4})""", RegexOption.IGNORE_CASE)
private val CLOSED_BEFORE = Regex("""((?:\w+[\s,&/]*){1,3})[:\s-]+closed""", RegexOption.IGNORE_CASE)

/**
 * Days the spot is closed. Uses the guide's `openDays` when it has them, else reads
 * phrases like "Closed on Mondays" / "Mon closed" from the hours and tips.
 */
fun closedDays(info: SpotInfo?): List<Int> {
    if (info == null) return emptyList()
    val open = info.openDays
    if (!open.isNullOrEmpty()) return (0..6).filter { it !in open }
    val text = (listOf(info.hours) + info.tips).filter { !it.isNullOrEmpty() }.joinToString(" . ")
    val out = sortedSetOf<Int>()
    // "closed on Mondays", "closed Mon & Tue", "Mon: closed", "Monday closed"
    val phrases = CLOSED_AFTER.findAll(text).map { it.groupValues[1] } + CLOSED_BEFORE.findAll(text).map { it.groupValues[1] }
    for (m in phrases) for ((re, d) in DAY_WORDS) if (re.containsMatchIn(m)) out += d
    if (out.isNotEmpty()) return out.toList()
    return closedFromListedDays(info.hours ?: "")
}

private fun dayOf(w: String): Int? = DAY_WORDS.firstOrNull { it.first.containsMatchIn(w) }?.second

private val UNKNOWN_DAYS = Regex("""daily|every ?day|all days|7 days|24\s*/\s*7|weekends?|weekdays?""", RegexOption.IGNORE_CASE)
private val DAY_RANGE = Regex("""\b(sun|mon|tue|wed|thu|fri|sat)[a-z]*\s*(?:-|–|—|to)\s*(sun|mon|tue|wed|thu|fri|sat)[a-z]*\b""", RegexOption.IGNORE_CASE)
private val DAY_NAME = Regex("""\b(sun|mon|tue|wed|thu|fri|sat)[a-z]*\b""", RegexOption.IGNORE_CASE)

/**
 * "Wed 2:30–4:30 PM, Sat 10:30 AM–12:30 PM" or "Mon–Sat 9 AM–6 PM": when the hours name
 * days, the days not named are closed. Unknown when it says daily / every day.
 */
private fun closedFromListedDays(hours: String): List<Int> {
    if (hours.isEmpty() || UNKNOWN_DAYS.containsMatchIn(hours)) return emptyList()
    val open = mutableSetOf<Int>()
    for (r in DAY_RANGE.findAll(hours)) {
        val a = dayOf(r.groupValues[1]) ?: continue
        val b = dayOf(r.groupValues[2]) ?: continue
        var d = a
        while (true) {
            open += d
            if (d == b) break
            d = (d + 1) % 7
        }
    }
    for (m in DAY_NAME.findAll(hours)) dayOf(m.groupValues[1])?.let { open += it }
    if (open.isEmpty() || open.size == 7) return emptyList()
    return (0..6).filter { it !in open }
}

fun isClosedOn(item: Item, day: Int) = day in closedDays(item.info)

/** "Closed on Sundays" / "Closed on weekends" when the spot shuts on Sat or Sun. */
fun weekendWarning(item: Item): String? {
    val c = closedDays(item.info)
    val sat = 6 in c
    val sun = 0 in c
    return when {
        sat && sun -> "Closed on weekends"
        sat -> "Closed on Saturdays"
        sun -> "Closed on Sundays"
        else -> null
    }
}

fun closedLabel(item: Item): String? {
    val c = closedDays(item.info)
    if (c.isEmpty() || c.size == 7) return null
    return "Closed ${c.joinToString(", ") { WEEKDAYS_LONG[it].take(3) }}"
}

fun priceTag(info: SpotInfo?): String? = when {
    info?.free == true -> "Free"
    (info?.priceLevel ?: 0) > 0 -> "₹".repeat(info!!.priceLevel!!.coerceAtMost(4))
    else -> null
}
