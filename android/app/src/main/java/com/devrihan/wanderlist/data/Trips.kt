package com.devrihan.wanderlist.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import java.time.OffsetDateTime
import java.util.UUID

/** A trip plan someone kept, with what it was planned from so it can be re-planned. */
@Immutable
@Serializable
data class SavedTrip(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    /** First day of the trip, local midnight. */
    val start: Long,
    val req: TripRequest,
    val plan: TripPlan,
    val savedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Who saved it (a buddy's plans show up too); null until synced. */
    val owner: String? = null,
)

@Serializable
private data class TripRow(
    val id: String,
    val owner: String? = null,
    val name: String = "",
    @SerialName("start_ms") val startMs: Long = 0,
    val request: JsonElement? = null,
    val plan: JsonElement? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

private fun time(s: String?) = s?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L

private fun TripRow.toTrip(): SavedTrip? = runCatching {
    SavedTrip(
        id = id,
        name = name,
        start = startMs,
        req = JsonCodec.decodeFromJsonElement<TripRequest>(request ?: return null),
        plan = JsonCodec.decodeFromJsonElement<TripPlan>(plan ?: return null),
        savedAt = time(createdAt),
        updatedAt = time(updatedAt),
        owner = owner,
    )
}.getOrNull()

/**
 * Saved trip plans, newest change first: yours and your buddies', synced through Supabase
 * (table `trips`) and cached on the phone. With no [me] (private mode) they live in memory only.
 */
class Trips(private val me: String?, private val scope: CoroutineScope, private val onError: (String) -> Unit = {}) {
    private val ser = ListSerializer(SavedTrip.serializer())
    private val cacheKey = me?.let { "trips:$it" }
    private val db get() = Supa.client.postgrest

    var list by mutableStateOf(cacheKey?.let { Prefs.load(it, ser, emptyList()) } ?: emptyList())
        private set

    private var live: Job? = null

    init {
        if (me != null) {
            scope.launch { refresh() }
            live = scope.launch { liveUpdates() }
        }
    }

    fun close() {
        live?.cancel()
    }

    operator fun get(id: String?): SavedTrip? = id?.let { i -> list.firstOrNull { it.id == i } }

    private fun publish(next: List<SavedTrip>) {
        list = next.sortedByDescending { it.updatedAt }
        cacheKey?.let { k -> scope.launch(Dispatchers.IO) { Prefs.save(k, ser, list) } }
    }

    suspend fun refresh() {
        if (me == null) return
        try {
            val rows = db.from("trips").select { order("updated_at", Order.DESCENDING) }.decodeList<TripRow>()
            publish(rows.mapNotNull { it.toTrip() })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // offline: keep the cached list
        }
    }

    private fun row(t: SavedTrip) = buildMap<String, JsonElement> {
        put("name", JsonPrimitive(t.name))
        put("start_ms", JsonPrimitive(t.start))
        put("request", JsonCodec.encodeToJsonElement(t.req))
        put("plan", JsonCodec.encodeToJsonElement(t.plan))
        put("updated_by", if (me != null) JsonPrimitive(me) else JsonNull)
    }

    /** Adds [t], or saves changes to it, and moves it to the top. */
    fun put(t: SavedTrip) {
        val existing = get(t.id)
        val next = t.copy(owner = existing?.owner ?: t.owner ?: me, updatedAt = System.currentTimeMillis())
        publish(listOf(next) + list.filter { it.id != t.id })
        if (me == null) return
        scope.launch {
            try {
                if (existing == null) insert(next)
                else db.from("trips").update(JsonObject(row(next))) { filter { eq("id", next.id) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.message?.take(120) ?: "Couldnâ€™t save the plan")
            }
        }
    }

    private suspend fun insert(t: SavedTrip) {
        val r = row(t) + listOfNotNull(
            "id" to JsonPrimitive(t.id),
            t.owner?.let { "owner" to JsonPrimitive(it) },
        )
        db.from("trips").insert(JsonObject(r))
    }

    /** Removes the plan (for buddies too); returns an undo. */
    fun remove(id: String): () -> Unit {
        val gone = get(id) ?: return {}
        publish(list.filter { it.id != id })
        if (me != null) scope.launch {
            runCatching { db.from("trips").delete { filter { eq("id", id) } } }.onFailure { if (it is CancellationException) throw it }
        }
        return {
            publish(listOf(gone) + list.filter { it.id != id })
            if (me != null) scope.launch {
                try {
                    insert(gone)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    onError("Couldnâ€™t bring the plan back")
                }
            }
        }
    }

    /** A buddy saved, re-planned, renamed or deleted a plan. */
    private suspend fun liveUpdates() {
        val ch = Supa.client.channel("trips:$me")
        val flow = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "trips" }
        try {
            kotlinx.coroutines.coroutineScope {
                launch {
                    flow.collect { a ->
                        when (a) {
                            is PostgresAction.Delete -> {
                                val id = (a.oldRecord["id"] as? JsonPrimitive)?.content
                                if (id != null && get(id) != null) publish(list.filter { it.id != id })
                            }
                            is PostgresAction.Insert, is PostgresAction.Update -> {
                                val rec = (a as? PostgresAction.Insert)?.record ?: (a as PostgresAction.Update).record
                                val t = runCatching { JsonCodec.decodeFromJsonElement<TripRow>(rec) }.getOrNull()?.toTrip() ?: return@collect
                                publish(listOf(t) + list.filter { it.id != t.id })
                            }
                            else -> {}
                        }
                    }
                }
                runCatching { ch.subscribe() }
            }
        } finally {
            withContext(NonCancellable) { runCatching { Supa.client.realtime.removeChannel(ch) } }
        }
    }
}
