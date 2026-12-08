package com.devrihan.wanderlist.data

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.devrihan.wanderlist.logic.Overrides
import com.devrihan.wanderlist.logic.cycleAnchor
import com.devrihan.wanderlist.logic.dateKey
import com.devrihan.wanderlist.logic.pickItems
import com.devrihan.wanderlist.logic.picksFor
import com.devrihan.wanderlist.notify.Notify
import com.devrihan.wanderlist.ui.ItemDraft
import com.devrihan.wanderlist.ui.ProfileUpdate
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.Instant
import java.time.OffsetDateTime

/** What the screens need from a list of spots: the real store, or the private-mode decoy. */
interface SpotStore {
    val items: List<Item>
    val settings: Settings
    val picks: List<Item>
    val pool: List<Item>
    fun changeSettings(s: Settings)
    fun add(d: ItemDraft)
    /** Saves the edit form; [clearInfo] drops the cached guide (name/place/type changed). */
    fun update(id: String, d: ItemDraft, clearInfo: Boolean)
    fun setInfo(id: String, info: SpotInfo?)
    fun setGeo(id: String, geo: Geo)
    /** Rename (to a name) or delete (to null) a collection on every spot in it. */
    fun editList(name: String, to: String?)
    fun toggleDone(id: String)
    /** Removes the spot; returns an undo. */
    fun remove(id: String): () -> Unit
    fun shuffle()
    fun swapOne(id: String): Boolean
}

@Serializable
private data class ItemRow(
    val id: String,
    val owner: String? = null,
    val title: String = "",
    val category: String = "other",
    val note: String? = null,
    val location: String? = null,
    val done: Boolean = false,
    @SerialName("done_by") val doneBy: String? = null,
    @SerialName("done_at") val doneAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val info: JsonElement? = null,
    val geo: JsonElement? = null,
    val lists: List<String>? = null,
)

private fun parseTime(s: String?): Long? = s?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
private fun iso(ms: Long) = Instant.ofEpochMilli(ms).toString()

private inline fun <reified T> JsonElement?.decodeOrNull(): T? =
    if (this == null || this is JsonNull) null else runCatching { JsonCodec.decodeFromJsonElement<T>(this) }.getOrNull()

private fun fromRow(r: ItemRow) = Item(
    id = r.id,
    owner = r.owner,
    title = r.title,
    category = runCatching { CategoryId.valueOf(r.category) }.getOrDefault(CategoryId.other),
    note = r.note,
    location = r.location,
    done = r.done,
    doneBy = r.doneBy,
    doneAt = parseTime(r.doneAt),
    createdAt = parseTime(r.createdAt) ?: System.currentTimeMillis(),
    info = r.info.decodeOrNull<SpotInfo>(),
    geo = r.geo.decodeOrNull<Geo>(),
    lists = r.lists?.takeIf { it.isNotEmpty() },
)

private fun toRow(i: Item): JsonObject = buildJsonObject {
    put("id", i.id)
    put("owner", i.owner)
    put("title", i.title)
    put("category", i.category.name)
    put("note", i.note)
    put("location", i.location)
    put("done", i.done)
    put("done_by", i.doneBy)
    put("done_at", i.doneAt?.let(::iso))
    put("created_at", iso(i.createdAt))
    put("info", i.info?.let { JsonCodec.encodeToJsonElement(it) } ?: JsonNull)
    put("geo", i.geo?.let { JsonCodec.encodeToJsonElement(it) } ?: JsonNull)
    put("lists", JsonArray(i.lists.orEmpty().map(::JsonPrimitive)))
}

@Serializable
private data class Social(val profiles: Map<String, Profile> = emptyMap(), val buddyRows: List<BuddyRow> = emptyList())

/**
 * The signed-in user's spots, buddies and settings, kept in sync with Supabase.
 * Cached data shows instantly; changes are applied optimistically and rolled back on failure.
 * [paused]: private mode is on — reminders are cancelled (their text names real plans).
 */
class Store(
    val me: String,
    private val myEmail: String,
    private val scope: CoroutineScope,
    private val onError: (String) -> Unit,
) : SpotStore {
    private val db get() = Supa.client.postgrest
    private val cacheKey = "items:$me"

    var ready by mutableStateOf(false); private set
    var loaded by mutableStateOf(false); private set
    var syncing by mutableStateOf(false); private set
    private var allItems by mutableStateOf<List<Item>>(emptyList())
    var profiles by mutableStateOf<Map<String, Profile>>(emptyMap()); private set
    private var buddyRows by mutableStateOf<List<BuddyRow>>(emptyList())
    override var settings by mutableStateOf(DEFAULT_SETTINGS); private set
    private var overrides by mutableStateOf<Overrides>(emptyMap())
    var now by mutableLongStateOf(System.currentTimeMillis()); private set
    var paused by mutableStateOf(false)
    private var rescheduleTick by mutableLongStateOf(0L)

    val myProfile: Profile? get() = profiles[me]

    private data class Social3(val buddies: List<Buddy>, val incoming: List<Invite>, val outgoing: List<Invite>)

    private val social by derivedStateOf {
        val buddies = mutableListOf<Buddy>()
        val incoming = mutableListOf<Invite>()
        val outgoing = mutableListOf<Invite>()
        for (r in buddyRows) {
            val mineSent = r.inviter == me
            if (r.status == "accepted") {
                val other = if (mineSent) r.invitee else r.inviter
                other?.let { profiles[it] }?.let { buddies += Buddy(r.id, it) }
            } else if (r.status == "pending") {
                if (mineSent) outgoing += Invite(r.id, r.inviteeEmail, r.invitee?.let { profiles[it] })
                else if (r.invitee == me || r.inviteeEmail.equals(myEmail, ignoreCase = true))
                    incoming += Invite(r.id, r.inviteeEmail, profiles[r.inviter])
            }
        }
        Social3(buddies, incoming, outgoing)
    }
    val buddies: List<Buddy> get() = social.buddies
    val incoming: List<Invite> get() = social.incoming
    val outgoing: List<Invite> get() = social.outgoing

    private val buddyIds by derivedStateOf { social.buddies.map { it.profile.id }.toSet() }

    /** Only spots from me and current buddies (a removed buddy's spots disappear). */
    private val visible by derivedStateOf { allItems.filter { it.owner == null || it.owner == me || it.owner in buddyIds } }
    override val items: List<Item> get() = visible

    private val poolState by derivedStateOf {
        if (settings.includeBuddies) visible else visible.filter { it.owner == null || it.owner == me }
    }
    override val pool: List<Item> get() = poolState

    val anchor: Long get() = cycleAnchor(settings.weekday, now)
    private val anchorKey by derivedStateOf { dateKey(cycleAnchor(settings.weekday, now)) }
    private val picksState by derivedStateOf { picksFor(poolState, settings, anchorKey, overrides) }
    override val picks: List<Item> get() = picksState

    private var lastSoftRefresh = System.currentTimeMillis()

    private fun fail(e: Throwable) {
        val msg = when (e) {
            is HttpRequestException, is IOException -> "You're offline — changes will need a connection"
            is RestException -> e.error
            else -> e.message ?: "Something went wrong"
        }
        onError(msg)
    }

    // ── loading ───────────────────────────────────────────────────────────────

    fun start(): Job = scope.launch {
        // Cached data first for an instant UI, then the server.
        val cached = withContext(Dispatchers.IO) {
            listOf(
                Prefs.load(cacheKey, Prefs.itemList, emptyList()),
                Prefs.load("social:$me", Social.serializer(), Social()),
                Prefs.load("settings", Settings.serializer(), DEFAULT_SETTINGS),
                Prefs.load("overrides", Prefs.overridesSer, emptyMap()),
                Prefs.load("legacy-items", Prefs.itemList, emptyList()),
            )
        }
        @Suppress("UNCHECKED_CAST")
        allItems = cached[0] as List<Item>
        val soc = cached[1] as Social
        profiles = soc.profiles
        buddyRows = soc.buddyRows
        if (soc.profiles[me] != null) loaded = true
        settings = cached[2] as Settings
        @Suppress("UNCHECKED_CAST")
        overrides = cached[3] as Overrides
        ready = true

        // One-time upload of spots saved before accounts existed.
        @Suppress("UNCHECKED_CAST")
        val legacy = cached[4] as List<Item>
        if (legacy.isNotEmpty()) {
            runCatching {
                db.from("items").upsert(legacy.map { toRow(it.copy(owner = me)) }) {
                    onConflict = "id"
                    ignoreDuplicates = true
                }
                Prefs.remove("legacy-items")
            }
        }
        refresh()
        loaded = true

        launch { liveUpdates() }
        launch { persistAndReschedule() }
        launch {
            while (isActive) {
                delay(60_000)
                now = System.currentTimeMillis()
            }
        }
    }

    suspend fun refresh() {
        syncing = true
        try {
            coroutineScopeAll()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            fail(e)
        } finally {
            syncing = false
        }
    }

    private suspend fun coroutineScopeAll() = kotlinx.coroutines.coroutineScope {
        val it = async { db.from("items").select { order("created_at", Order.DESCENDING) }.decodeList<ItemRow>() }
        val pr = async { db.from("profiles").select(io.github.jan.supabase.postgrest.query.Columns.list("id", "email", "username", "display_name", "avatar_style", "avatar_seed")).decodeList<Profile>() }
        val bu = async { db.from("buddies").select().decodeList<BuddyRow>() }
        val rows = it.await()
        val profs = pr.await().associateBy { p -> p.id }
        val bud = bu.await()
        allItems = rows.map(::fromRow)
        profiles = profs
        buddyRows = bud
        loaded = true
        withContext(Dispatchers.IO) { Prefs.save("social:$me", Social.serializer(), Social(profs, bud)) }
    }

    /** Coming back to the app: one refetch at most every 20 s. */
    fun softRefresh() {
        if (System.currentTimeMillis() - lastSoftRefresh < 20_000) return
        lastSoftRefresh = System.currentTimeMillis()
        now = System.currentTimeMillis()
        scope.launch { refresh() }
    }

    fun retry() {
        scope.launch { refresh() }
    }

    /** Live updates from buddies. */
    private suspend fun liveUpdates() {
        val ch = Supa.client.channel("sync:$me")
        val itemsFlow = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "items" }
        val buddiesFlow = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "buddies" }
        val profilesFlow = ch.postgresChangeFlow<PostgresAction.Update>(schema = "public") { table = "profiles" }
        try {
            kotlinx.coroutines.coroutineScope {
                launch {
                    itemsFlow.collect { a ->
                        when (a) {
                            is PostgresAction.Delete -> {
                                val id = (a.oldRecord["id"] as? JsonPrimitive)?.content
                                if (id != null) allItems = allItems.filter { it.id != id }
                            }
                            is PostgresAction.Insert -> upsertLocal(a.record)
                            is PostgresAction.Update -> upsertLocal(a.record)
                            else -> {}
                        }
                    }
                }
                launch { buddiesFlow.collect { refresh() } }
                launch {
                    profilesFlow.collect { a ->
                        val p = a.record.decodeOrNull<Profile>() ?: return@collect
                        if (profiles[p.id] != null) profiles = profiles + (p.id to p)
                    }
                }
                runCatching { ch.subscribe() }
            }
        } finally {
            withContext(kotlinx.coroutines.NonCancellable) { runCatching { Supa.client.realtime.removeChannel(ch) } }
        }
    }

    private fun upsertLocal(record: JsonObject) {
        val next = record.decodeOrNull<ItemRow>()?.let(::fromRow) ?: return
        val i = allItems.indexOfFirst { it.id == next.id }
        allItems = if (i == -1) listOf(next) + allItems else allItems.toMutableList().also { it[i] = next }
    }

    /** One batched write + reschedule after things settle, instead of on every change. */
    private suspend fun persistAndReschedule() {
        data class Snap(val items: List<Item>, val pool: List<Item>, val settings: Settings, val overrides: Overrides, val paused: Boolean, val tick: Long)
        snapshotFlow { Snap(allItems, poolState, settings, overrides, paused, rescheduleTick) }.collectLatest { s ->
            delay(if (s.paused) 0 else 600)
            withContext(Dispatchers.IO) {
                Prefs.save(cacheKey, Prefs.itemList, s.items)
                Prefs.save("settings", Settings.serializer(), s.settings)
                Prefs.save("overrides", Prefs.overridesSer, s.overrides)
                runCatching { Notify.reschedule(s.pool, if (s.paused) s.settings.copy(enabled = false) else s.settings, s.overrides) }
            }
        }
    }

    /** Reschedules reminders now (e.g. after notification permission was granted). */
    fun requestReschedule() {
        rescheduleTick++
    }

    // ── item mutations (optimistic) ───────────────────────────────────────────

    override fun changeSettings(s: Settings) {
        settings = s
    }

    override fun add(d: ItemDraft) {
        val item = Item(
            id = newId(), title = d.title, category = d.category, note = d.note, location = d.location, lists = d.lists,
            done = false, createdAt = System.currentTimeMillis(), owner = me,
        )
        allItems = listOf(item) + allItems
        scope.launch {
            try {
                db.from("items").insert(toRow(item))
            } catch (e: Exception) {
                allItems = allItems.filter { it.id != item.id }
                fail(e)
            }
        }
    }

    private fun patchItem(id: String, change: (Item) -> Item, row: JsonObject) {
        val before = allItems.firstOrNull { it.id == id } ?: return
        allItems = allItems.map { if (it.id == id) change(it) else it }
        scope.launch {
            try {
                db.from("items").update(row) { filter { eq("id", id) } }
            } catch (e: Exception) {
                allItems = allItems.map { if (it.id == id) before else it }
                fail(e)
            }
        }
    }

    override fun update(id: String, d: ItemDraft, clearInfo: Boolean) {
        patchItem(
            id,
            { it.copy(title = d.title, category = d.category, note = d.note, location = d.location, lists = d.lists, info = if (clearInfo) null else it.info) },
            buildJsonObject {
                put("title", d.title)
                put("category", d.category.name)
                put("note", d.note)
                put("location", d.location)
                put("lists", JsonArray(d.lists.orEmpty().map(::JsonPrimitive)))
                if (clearInfo) put("info", JsonNull)
            },
        )
    }

    override fun setInfo(id: String, info: SpotInfo?) {
        patchItem(id, { it.copy(info = info) }, buildJsonObject { put("info", info?.let { JsonCodec.encodeToJsonElement(it) } ?: JsonNull) })
    }

    override fun setGeo(id: String, geo: Geo) {
        patchItem(id, { it.copy(geo = geo) }, buildJsonObject { put("geo", JsonCodec.encodeToJsonElement(geo)) })
    }

    override fun editList(name: String, to: String?) {
        for (x in allItems) {
            val lists = x.lists ?: continue
            if (name !in lists) continue
            val next = lists.filter { it != name }.toMutableList()
            if (to != null && to !in next) next += to
            val v = next.takeIf { it.isNotEmpty() }
            patchItem(x.id, { it.copy(lists = v) }, buildJsonObject { put("lists", JsonArray(next.map(::JsonPrimitive))) })
        }
    }

    override fun toggleDone(id: String) {
        val x = allItems.firstOrNull { it.id == id } ?: return
        if (x.done) {
            patchItem(id, { it.copy(done = false, doneBy = null, doneAt = null) }, buildJsonObject {
                put("done", false); put("done_by", null as String?); put("done_at", null as String?)
            })
        } else {
            val at = System.currentTimeMillis()
            patchItem(id, { it.copy(done = true, doneBy = me, doneAt = at) }, buildJsonObject {
                put("done", true); put("done_by", me); put("done_at", iso(at))
            })
        }
    }

    override fun remove(id: String): () -> Unit {
        val index = allItems.indexOfFirst { it.id == id }
        val item = allItems.getOrNull(index) ?: return {}
        allItems = allItems.filter { it.id != id }
        scope.launch {
            try {
                db.from("items").delete { filter { eq("id", id) } }
            } catch (e: Exception) {
                allItems = listOf(item) + allItems
                fail(e)
            }
        }
        return {
            allItems = allItems.toMutableList().also { it.add(minOf(index, it.size), item) }
            scope.launch {
                try {
                    db.from("items").upsert(toRow(item))
                } catch (e: Exception) {
                    fail(e)
                }
            }
        }
    }

    // ── weekend picks ─────────────────────────────────────────────────────────

    private fun setOverride(ids: List<String>) {
        val cutoff = dateKey(System.currentTimeMillis() - 14 * 86_400_000L)
        overrides = overrides.filterKeys { it >= cutoff } + (anchorKey to ids)
    }

    override fun shuffle() {
        val pending = poolState.filter { !it.done }
        val current = picksState.map { it.id }.toSet()
        val fresh = pending.filter { it.id !in current }
        val next = pickItems(if (fresh.size >= settings.picks) fresh else pending, settings.picks, newId())
        setOverride(next.map { it.id })
    }

    override fun swapOne(id: String): Boolean {
        val shown = picksState.map { it.id }.toSet()
        val candidates = poolState.filter { !it.done && it.id !in shown }
        if (candidates.isEmpty()) return false
        val replacement = candidates.random()
        setOverride(picksState.map { if (it.id == id) replacement.id else it.id })
        return true
    }

    // ── buddies & profile ─────────────────────────────────────────────────────

    /** Returns "invited" or "accepted"; throws with a message to show. */
    suspend fun sendInvite(email: String): String {
        val r = try {
            db.rpc("send_invite", buildJsonObject { put("p_email", email) })
        } catch (e: RestException) {
            throw IllegalStateException(e.error)
        } catch (e: HttpRequestException) {
            throw IllegalStateException("You're offline — changes will need a connection")
        }
        refresh()
        return runCatching { JsonCodec.decodeFromString(String.serializer(), r.data) }.getOrDefault(r.data.trim('"', ' '))
    }

    fun respond(rowId: String, accept: Boolean) {
        buddyRows = buddyRows.map { if (it.id == rowId) it.copy(status = if (accept) "accepted" else "declined", invitee = me) else it }
        scope.launch {
            try {
                db.rpc("respond_invite", buildJsonObject { put("p_id", rowId); put("p_accept", accept) })
            } catch (e: Exception) {
                fail(e)
            }
            refresh()
        }
    }

    fun removeBuddy(rowId: String) {
        buddyRows = buddyRows.filter { it.id != rowId }
        scope.launch {
            try {
                db.from("buddies").delete { filter { eq("id", rowId) } }
            } catch (e: Exception) {
                fail(e)
            }
            refresh()
        }
    }

    suspend fun updateProfile(p: ProfileUpdate) {
        try {
            db.from("profiles").update(buildJsonObject {
                put("username", p.username)
                put("avatar_style", p.avatarStyle)
                put("avatar_seed", p.avatarSeed)
            }) { filter { eq("id", me) } }
        } catch (e: PostgrestRestException) {
            throw IllegalStateException(if (e.code == "23505") "That username is taken" else e.error)
        } catch (e: HttpRequestException) {
            throw IllegalStateException("You're offline — changes will need a connection")
        }
        val cur = profiles[me] ?: return
        profiles = profiles + (me to cur.copy(username = p.username, avatarStyle = p.avatarStyle, avatarSeed = p.avatarSeed))
    }
}

