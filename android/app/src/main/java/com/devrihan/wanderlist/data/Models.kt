package com.devrihan.wanderlist.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Lenient JSON shared by the cache, Supabase rows and the assistant's replies. */
val JsonCodec = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = true
}

@Serializable
enum class CategoryId { place, cafe, food, activity, nature, other }

@Immutable
@Serializable
data class Item(
    val id: String,
    val title: String,
    val category: CategoryId,
    val note: String? = null,
    val location: String? = null,
    val done: Boolean = false,
    val createdAt: Long,
    val doneAt: Long? = null,
    val owner: String? = null,
    val doneBy: String? = null,
    /** AI-generated details (dishes, tickets, tips…), cached on the spot. */
    val info: SpotInfo? = null,
    /** Where it is on the map, looked up from the name + location. */
    val geo: Geo? = null,
    /** Collections it belongs to ("Goa trip", "Date ideas"…). */
    val lists: List<String>? = null,
)

@Immutable
@Serializable
data class Geo(
    /** The text that was looked up; when the spot's name/location changes it's looked up again. */
    val q: String,
    val lat: Double? = null,
    val lng: Double? = null,
    /** Only the area was found, not the exact place. */
    val approx: Boolean? = null,
    /** Nothing found for `q`. */
    val failed: Boolean? = null,
    /** When it was looked up (ms), for retrying misses. */
    val at: Long? = null,
)

@Immutable
@Serializable
data class LatLng(val lat: Double, val lng: Double)

enum class BookingPlatform { district, swiggy, eazydiner, bookmyshow, official }

@Immutable
@Serializable
data class Highlight(val name: String = "", val note: String? = null, val price: String? = null)

@Immutable
@Serializable
data class SpotInfo(
    val summary: String = "",
    /** Best-known full address, used for navigation. */
    val address: String? = null,
    /** "₹1,200 for two", "Free entry", "₹50 per person"… */
    val price: String? = null,
    val free: Boolean? = null,
    val hours: String? = null,
    /** Days it's open, 0 = Sunday … 6 = Saturday. Missing = unknown. */
    val openDays: List<Int>? = null,
    /** 1 = cheap … 4 = splurge. */
    val priceLevel: Int? = null,
    val rating: String? = null,
    val bestTime: String? = null,
    /** Best dishes for food spots, must-sees / things to do elsewhere. */
    val highlights: List<Highlight> = emptyList(),
    val tips: List<String> = emptyList(),
    /** Direct pages found on booking platforms, keyed by [BookingPlatform] name. */
    val links: Map<String, String> = emptyMap(),
    val updatedAt: Long = 0,
)

@Immutable
@Serializable
data class Profile(
    val id: String,
    val email: String = "",
    val username: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_style") val avatarStyle: String = "notionists",
    @SerialName("avatar_seed") val avatarSeed: String = "",
)

@Immutable
@Serializable
data class BuddyRow(
    val id: String,
    val inviter: String,
    @SerialName("invitee_email") val inviteeEmail: String,
    val invitee: String? = null,
    /** pending | accepted | declined */
    val status: String,
    @SerialName("created_at") val createdAt: String = "",
)

@Immutable
@Serializable
data class Settings(
    val enabled: Boolean = true,
    /** 0 = Sunday … 6 = Saturday */
    val weekday: Int = 5,
    val hour: Int = 18,
    val minute: Int = 0,
    /** 1, 2 or 3 */
    val picks: Int = 3,
    val includeBuddies: Boolean = true,
)

@Immutable
data class Buddy(val rowId: String, val profile: Profile)

@Immutable
data class Invite(val rowId: String, val email: String, val profile: Profile? = null)

@Immutable
data class Category(
    val id: CategoryId,
    val label: String,
    /** notification text only; the UI draws CatArt */
    val emoji: String,
)

val CATEGORIES = listOf(
    Category(CategoryId.place, "Place", "📍"),
    Category(CategoryId.cafe, "Café", "☕"),
    Category(CategoryId.food, "Food", "🍜"),
    Category(CategoryId.activity, "Activity", "🎨"),
    Category(CategoryId.nature, "Outdoors", "🌿"),
    Category(CategoryId.other, "Other", "✨"),
)

fun catOf(id: CategoryId): Category = CATEGORIES.firstOrNull { it.id == id } ?: CATEGORIES[5]

val DEFAULT_SETTINGS = Settings()

val WEEKDAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
val WEEKDAYS_LONG = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

fun newId(): String {
    val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
    val rand = (1..8).map { chars.random() }.joinToString("")
    return rand + System.currentTimeMillis().toString(36)
}
