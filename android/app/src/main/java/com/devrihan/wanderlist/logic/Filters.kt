package com.devrihan.wanderlist.logic

import androidx.compose.runtime.Immutable
import com.devrihan.wanderlist.data.CATEGORIES
import com.devrihan.wanderlist.data.CategoryId
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.LatLng
import com.devrihan.wanderlist.data.catOf
import java.text.Collator

enum class Sort { newest, oldest, az, category, nearest }
enum class ListTab { todo, done }

@Immutable
data class Filters(
    val query: String = "",
    val categories: List<CategoryId> = emptyList(),
    val sort: Sort = Sort.newest,
    val withLocation: Boolean = false,
    /** profile ids of who added the spot; empty = everyone */
    val owners: List<String> = emptyList(),
    /** Collection name; null = all spots. */
    val list: String? = null,
)

val DEFAULT_FILTERS = Filters()

data class SortOption(val id: Sort, val label: String, val hint: String)

val SORTS = listOf(
    SortOption(Sort.newest, "Newest first", "Recently added on top"),
    SortOption(Sort.oldest, "Oldest first", "Been on your list the longest"),
    SortOption(Sort.az, "A → Z", "Alphabetical by name"),
    SortOption(Sort.category, "By category", "Grouped by type"),
    SortOption(Sort.nearest, "Nearest first", "Closest to where you are now"),
)

/** Number of filters in effect beyond the defaults (search not counted). */
fun activeCount(f: Filters) =
    (if (f.categories.isNotEmpty()) 1 else 0) + (if (f.owners.isNotEmpty()) 1 else 0) + (if (f.withLocation) 1 else 0) +
        (if (f.sort != Sort.newest) 1 else 0) + (if (f.list != null) 1 else 0)

private val baseCollator: Collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
private val collator: Collator = Collator.getInstance()

fun applyFilters(items: List<Item>, f: Filters, tab: ListTab, me: String = "", here: LatLng? = null): List<Item> {
    val q = f.query.trim().lowercase()
    fun stamp(i: Item) = if (tab == ListTab.done) (i.doneAt ?: i.createdAt) else i.createdAt
    fun order(id: CategoryId) = CATEGORIES.indexOfFirst { it.id == id }

    val out = items.filter { i ->
        if (i.done != (tab == ListTab.done)) return@filter false
        if (f.categories.isNotEmpty() && i.category !in f.categories) return@filter false
        if (f.withLocation && i.location.isNullOrEmpty()) return@filter false
        if (f.list != null && i.lists?.contains(f.list) != true) return@filter false
        if (f.owners.isNotEmpty() && (i.owner ?: me) !in f.owners) return@filter false
        if (q.isNotEmpty()) {
            val hay = "${i.title} ${i.note ?: ""} ${i.location ?: ""} ${catOf(i.category).label}".lowercase()
            if (!hay.contains(q)) return@filter false
        }
        true
    }

    return when (f.sort) {
        Sort.oldest -> out.sortedBy { stamp(it) }
        Sort.az -> out.sortedWith { a, b -> baseCollator.compare(a.title, b.title) }
        Sort.nearest -> {
            // Spots without a map position go last, newest first.
            val d = out.associate { it.id to (distanceTo(it, here) ?: Double.POSITIVE_INFINITY) }
            out.sortedWith(compareBy<Item> { d[it.id] }.thenByDescending { stamp(it) })
        }
        Sort.category -> out.sortedWith(compareBy<Item> { order(it.category) }.thenByDescending { stamp(it) })
        Sort.newest -> out.sortedByDescending { stamp(it) }
    }
}

data class ListCount(val name: String, val count: Int)

/** All collection names in use, most used first. */
fun listsOf(items: List<Item>): List<ListCount> {
    val n = linkedMapOf<String, Int>()
    for (i in items) for (l in i.lists.orEmpty()) n[l] = (n[l] ?: 0) + 1
    return n.entries
        .sortedWith { a, b -> if (b.value != a.value) b.value - a.value else collator.compare(a.key, b.key) }
        .map { ListCount(it.key, it.value) }
}
