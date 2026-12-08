package com.devrihan.wanderlist.data

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.devrihan.wanderlist.logic.Overrides
import com.devrihan.wanderlist.logic.cycleAnchor
import com.devrihan.wanderlist.logic.dateKey
import com.devrihan.wanderlist.logic.pickItems
import com.devrihan.wanderlist.logic.picksFor
import com.devrihan.wanderlist.ui.ItemDraft

/**
 * A throwaway, in-memory stand-in for the real store, used while private mode is on.
 * Nothing is saved or synced; [reset] wipes it when private mode is turned off.
 */
class Decoy(private val me: String, private val now: () -> Long) : SpotStore {
    private var list by mutableStateOf<List<Item>>(emptyList())
    override var settings by mutableStateOf(DEFAULT_SETTINGS); private set
    private var overrides by mutableStateOf<Overrides>(emptyMap())

    override val items: List<Item> get() = list
    override val pool: List<Item> get() = list
    private val anchorKey get() = dateKey(cycleAnchor(settings.weekday, now()))
    private val picksState by derivedStateOf { picksFor(list, settings, anchorKey, overrides) }
    override val picks: List<Item> get() = picksState

    override fun changeSettings(s: Settings) {
        settings = s
    }

    override fun add(d: ItemDraft) {
        list = listOf(
            Item(id = newId(), title = d.title, category = d.category, note = d.note, location = d.location, lists = d.lists, createdAt = System.currentTimeMillis(), owner = me),
        ) + list
    }

    override fun update(id: String, d: ItemDraft, clearInfo: Boolean) {
        list = list.map {
            if (it.id == id) it.copy(title = d.title, category = d.category, note = d.note, location = d.location, lists = d.lists, info = if (clearInfo) null else it.info) else it
        }
    }

    override fun setInfo(id: String, info: SpotInfo?) {
        list = list.map { if (it.id == id) it.copy(info = info) else it }
    }

    override fun setGeo(id: String, geo: Geo) {
        list = list.map { if (it.id == id) it.copy(geo = geo) else it }
    }

    override fun editList(name: String, to: String?) {
        list = list.map { x ->
            val lists = x.lists
            if (lists == null || name !in lists) x
            else {
                val next = lists.filter { it != name }.toMutableList()
                if (to != null && to !in next) next += to
                x.copy(lists = next.takeIf { it.isNotEmpty() })
            }
        }
    }

    override fun toggleDone(id: String) {
        list = list.map {
            if (it.id != id) it
            else if (it.done) it.copy(done = false, doneBy = null, doneAt = null)
            else it.copy(done = true, doneBy = me, doneAt = System.currentTimeMillis())
        }
    }

    override fun remove(id: String): () -> Unit {
        val index = list.indexOfFirst { it.id == id }
        val item = list.getOrNull(index) ?: return {}
        list = list.filter { it.id != id }
        return { list = list.toMutableList().also { it.add(minOf(index, it.size), item) } }
    }

    override fun shuffle() {
        val pending = list.filter { !it.done }
        val current = picksState.map { it.id }.toSet()
        val fresh = pending.filter { it.id !in current }
        val next = pickItems(if (fresh.size >= settings.picks) fresh else pending, settings.picks, newId())
        overrides = mapOf(anchorKey to next.map { it.id })
    }

    override fun swapOne(id: String): Boolean {
        val shown = picksState.map { it.id }.toSet()
        val candidates = list.filter { !it.done && it.id !in shown }
        if (candidates.isEmpty()) return false
        val replacement = candidates.random()
        overrides = mapOf(anchorKey to picksState.map { if (it.id == id) replacement.id else it.id })
        return true
    }

    fun reset() {
        list = emptyList()
        settings = DEFAULT_SETTINGS
        overrides = emptyMap()
    }
}
