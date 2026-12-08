package com.devrihan.wanderlist.logic

import android.net.Uri
import com.devrihan.wanderlist.data.BookingPlatform
import com.devrihan.wanderlist.data.CategoryId
import com.devrihan.wanderlist.data.Item

private fun q(item: Item) = if (!item.location.isNullOrEmpty()) "${item.title} ${item.location}" else item.title

fun mapsUrl(item: Item): String {
    val address = item.info?.address
    val target = if (!address.isNullOrEmpty() && item.location.isNullOrEmpty()) "${item.title}, $address" else q(item)
    return "https://www.google.com/maps/search/?api=1&query=${Uri.encode(target)}"
}

data class PlatformMeta(val label: String, val host: String, val color: Long, val hint: String)

val PLATFORMS: Map<BookingPlatform, PlatformMeta> = mapOf(
    BookingPlatform.district to PlatformMeta("District", "district.in", 0xFF6C2BD9, "by Zomato"),
    BookingPlatform.swiggy to PlatformMeta("Swiggy Dineout", "swiggy.com", 0xFFFC8019, "Dineout"),
    BookingPlatform.eazydiner to PlatformMeta("EazyDiner", "eazydiner.com", 0xFFE23744, "Deals & tables"),
    BookingPlatform.bookmyshow to PlatformMeta("BookMyShow", "bookmyshow.com", 0xFFF84464, "Tickets"),
    BookingPlatform.official to PlatformMeta("Official site", "", 0xFF1C1917, "Tickets & info"),
)

data class Booking(val label: String, val platforms: List<BookingPlatform>)

/** Which booking options a category gets. */
fun bookingFor(kind: CategoryId): Booking? = when (kind) {
    CategoryId.cafe, CategoryId.food -> Booking("Book a table", listOf(BookingPlatform.district, BookingPlatform.swiggy, BookingPlatform.eazydiner))
    CategoryId.activity -> Booking("Book", listOf(BookingPlatform.district, BookingPlatform.bookmyshow, BookingPlatform.official))
    CategoryId.place, CategoryId.nature -> Booking("Tickets", listOf(BookingPlatform.official, BookingPlatform.district, BookingPlatform.bookmyshow))
    else -> null
}

/** The spot's page on a platform if the assistant found one, else a search scoped to that site. */
fun bookingUrl(item: Item, p: BookingPlatform): String {
    val found = item.info?.links?.get(p.name)
    val meta = PLATFORMS.getValue(p)
    if (!found.isNullOrEmpty()) {
        val u = runCatching { Uri.parse(found) }.getOrNull()
        val host = u?.host
        if (u != null && u.scheme == "https" && host != null && (meta.host.isEmpty() || host.endsWith(meta.host))) return found
    }
    val query = if (meta.host.isNotEmpty()) "${q(item)} site:${meta.host}" else "${q(item)} tickets official"
    return "https://www.google.com/search?q=${Uri.encode(query)}"
}

data class Copy(val highlights: String, val suggestions: List<String>)

fun copyFor(kind: CategoryId): Copy = when (kind) {
    CategoryId.cafe -> Copy("Must-try", listOf("Best picks under ₹1000 for 2", "Good for working?", "Veg options?", "When is it less crowded?"))
    CategoryId.food -> Copy("Best dishes", listOf("Food under ₹1000 for 2", "What should a first-timer order?", "Veg options?", "Do I need a reservation?"))
    CategoryId.place -> Copy("Don’t miss", listOf("Is there an entry fee?", "How much time do I need?", "Best time to visit?", "Good food nearby?"))
    CategoryId.nature -> Copy("Highlights", listOf("How difficult is it?", "What should I carry?", "Best season to go?", "Any entry fee or permit?"))
    CategoryId.activity -> Copy("What to expect", listOf("How much does it cost?", "Do I need to book ahead?", "Good for beginners?", "Plan a day around it"))
    else -> Copy("Highlights", listOf("Tell me more about it", "How much will it cost?", "Best time to go?", "What’s nearby?"))
}

private val LINK = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
fun hasLink(text: String) = LINK.containsMatchIn(text)
