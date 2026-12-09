package com.devrihan.wanderlist.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Sections of the Discover tab. */
@Serializable
enum class RecGroup(val label: String, val category: CategoryId) {
    cafes("Cafés", CategoryId.cafe),
    eateries("Eateries", CategoryId.food),
    dishes("Food to try", CategoryId.food),
    bars("Breweries & bars", CategoryId.food),
    attractions("Attractions", CategoryId.place),
    museums("Museums & art", CategoryId.place),
    outdoors("Parks & lakes", CategoryId.nature),
    rides("Bike rides", CategoryId.nature),
    markets("Markets & shopping", CategoryId.place),
    experiences("Things to do", CategoryId.activity),
}

/** A recommended spot (not on anyone's list until added). */
@Immutable
@Serializable
data class Rec(
    val id: String,
    val group: RecGroup,
    /** The place — or, for "Food to try", the dish. */
    val name: String,
    /** "Food to try" only: where to eat it. */
    val spot: String? = null,
    val area: String,
    val about: String,
    /** A few words: signature dish, vibe… */
    val tag: String? = null,
    /** Bike rides: road km from central Bengaluru. */
    val km: Int? = null,
    val category: CategoryId = group.category,
    /** When a refresh found it (0 = from the built-in list). */
    val foundAt: Long = 0,
) {
    /** What gets saved as the spot's name. */
    val title: String get() = spot ?: name

    /** Area for maps and the list ("Indiranagar, Bengaluru"); rides are outside the city. */
    val location: String
        get() = when {
            group == RecGroup.rides || area.contains("Bengaluru", true) || area.contains("Bangalore", true) -> area
            else -> "$area, Bengaluru"
        }

    /** A stand-in spot so the spot sheet (guide, chat, navigate) can show it. */
    fun asItem(info: SpotInfo?) = Item(
        id = id,
        title = title,
        category = category,
        note = if (spot != null) "Try the ${name.lowercase()} here. $about" else about,
        location = location,
        createdAt = 0,
        info = info,
    )
}

@Serializable
private data class DiscoverCache(
    val found: List<Rec> = emptyList(),
    val refreshedAt: Long = 0,
    /** Guides looked up for recommendations, by rec id. */
    val info: Map<String, SpotInfo> = emptyMap(),
)

@Serializable
private data class FoundSpot(
    val name: String = "",
    val spot: String? = null,
    val group: String = "",
    val category: CategoryId = CategoryId.other,
    val area: String = "",
    val about: String = "",
    val tag: String? = null,
    val km: Int? = null,
)

/** The Discover tab's recommendations: the built-in list plus what refreshes found. */
object Discover {
    const val CITY = "Bengaluru"
    private const val KEY = "discover:bengaluru"
    /** Found spots stay marked "New" this long. */
    const val NEW_MS = 30L * 24 * 60 * 60 * 1000

    private var cache by mutableStateOf(Prefs.load(KEY, DiscoverCache.serializer(), DiscoverCache()))

    val refreshedAt: Long get() = cache.refreshedAt

    /** Newest finds first, then the built-in list. */
    val all: List<Rec>
        get() {
            val found = cache.found.sortedByDescending { it.foundAt }
            val keys = found.mapTo(HashSet()) { key(it.title) }
            return (found + BengaluruSpots.all.filter { key(it.title) !in keys || it.spot != null }).distinctBy { it.id }
        }

    fun info(id: String): SpotInfo? = cache.info[id]

    fun setInfo(id: String, info: SpotInfo) {
        // Keep the cache small: the most recent 80 guides.
        val next = (cache.info - id).entries.toList().takeLast(79).associate { it.key to it.value } + (id to info)
        save(cache.copy(info = next))
    }

    /** Looks for new and trending spots ([group] = one section, null = all); returns how many were added. */
    suspend fun refresh(group: RecGroup?): Int {
        val current = all
        val have = current.filter { group == null || it.group == group }
            .sortedByDescending { it.foundAt }
            .map { if (it.spot != null) "${it.name} at ${it.spot}" else it.name }
            .take(80)
        val found = fetch(CITY, group?.name, have)
        val known = current.flatMap { listOfNotNull(key(it.name), it.spot?.let(::key)) }.toMutableSet()
        val now = System.currentTimeMillis()
        val added = found.mapNotNull { f ->
            val g = runCatching { RecGroup.valueOf(f.group) }.getOrNull() ?: group ?: return@mapNotNull null
            val k = key(f.name)
            if (f.name.isBlank() || k in known) return@mapNotNull null
            if (g == RecGroup.dishes && f.spot.isNullOrBlank()) return@mapNotNull null
            known += k
            Rec(
                id = recId(g, f.name, f.spot),
                group = g,
                name = f.name.trim(),
                spot = f.spot?.trim()?.takeIf { g == RecGroup.dishes },
                area = f.area.ifBlank { CITY },
                about = f.about,
                tag = f.tag,
                km = f.km,
                category = if (f.category == CategoryId.other) g.category else f.category,
                foundAt = now,
            )
        }
        // Keep the newest 150 finds.
        save(cache.copy(found = (added + cache.found).take(150), refreshedAt = now))
        return added.size
    }

    private fun save(next: DiscoverCache) {
        cache = next
        Prefs.save(KEY, DiscoverCache.serializer(), next)
    }

    /** Loose name match: "The Third Wave Coffee, Koramangala" ≈ "third wave coffee". */
    fun key(name: String): String =
        name.lowercase()
            .substringBefore(",")
            .substringBefore("(")
            .replace(Regex("""\b(the|cafe|café|bengaluru|bangalore)\b"""), " ")
            .replace(Regex("[^a-z0-9]+"), "")

    private suspend fun fetch(city: String, group: String?, have: List<String>): List<FoundSpot> {
        val spots = Ai.discover(
            buildJsonObject {
                put("city", city)
                if (group != null) put("group", group)
                put("have", JsonArray(have.map { JsonPrimitive(it) }))
            },
        )
        return spots?.let { runCatching { JsonCodec.decodeFromJsonElement(ListSerializer(FoundSpot.serializer()), it) }.getOrNull() }
            ?: throw AiException("The assistant sent something odd — try again")
    }
}
