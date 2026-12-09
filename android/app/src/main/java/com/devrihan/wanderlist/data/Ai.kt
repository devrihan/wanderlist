package com.devrihan.wanderlist.data

import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/** The assistant failed; [message] is ready to show. */
class AiException(message: String) : Exception(message)

@Serializable
data class ChatMsg(val role: String, val content: String)

@Serializable
data class LinkSpot(
    val title: String = "",
    val category: CategoryId = CategoryId.place,
    val location: String = "",
    val note: String = "",
)

enum class Transport { cab, transit, own }

@Serializable
data class PlanFrom(val label: String, val lat: Double, val lng: Double)

@Serializable
data class PlanSpot(
    val id: String,
    val title: String,
    val category: String,
    val where: String,
    val hours: String? = null,
    val closedToday: Boolean? = null,
    val bestTime: String? = null,
    val price: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
)

@Serializable
data class PlanRequest(
    val day: String,
    val start: String,
    val transport: String,
    val from: PlanFrom? = null,
    val spots: List<PlanSpot>,
    /** Straight-line km between spots (and from the start), when positions are known. */
    val distances: Map<String, Double>? = null,
)

@Serializable
data class PlanStop(val id: String, val time: String = "", val stay: String = "", val travel: String? = null, val note: String = "")

@Serializable
data class PlanSkip(val id: String, val reason: String = "")

@Serializable
data class DayPlan(
    val title: String = "",
    val summary: String = "",
    val stops: List<PlanStop> = emptyList(),
    val skipped: List<PlanSkip> = emptyList(),
    val tips: List<String> = emptyList(),
)

@Serializable
data class TripRequest(
    val to: String,
    val from: String? = null,
    /** One label per day, e.g. "Sat 13 Dec". */
    val dates: List<String>,
    val people: Int,
    /** Total ₹ for the whole group, travel and hotel included; null asks for an estimate. */
    val budget: Int? = null,
    /** What getting there and back costs, ₹ for the group; not planned. */
    val travel: Int? = null,
    /** What the stay costs, ₹ for the group; not planned. */
    val hotel: Int? = null,
    val style: String? = null,
)

@Serializable
data class TripStop(
    val time: String = "",
    val name: String = "",
    /** food, cafe, sight, activity, shopping or local. */
    val kind: String = "sight",
    val address: String = "",
    /** ₹ for the whole group. */
    val cost: Int = 0,
    /** Road km from the previous stop. */
    val km: Double = 0.0,
    val go: String? = null,
    val stay: String? = null,
    val note: String = "",
    /** Set when the place was found on the map near the destination. */
    val lat: Double? = null,
    val lng: Double? = null,
)

@Serializable
data class TripDay(val date: String = "", val theme: String = "", val stops: List<TripStop> = emptyList())

@Serializable
data class TripPlan(
    val title: String = "",
    val summary: String = "",
    val people: Int = 1,
    val budget: Int? = null,
    val travel: Int = 0,
    val hotel: Int = 0,
    /** Kept aside for emergencies (tight budgets only). */
    val buffer: Int = 0,
    /** What the plan itself may spend: budget − travel − hotel − buffer. */
    val planBudget: Int? = null,
    /** Whole-trip estimate when no budget was given. */
    val estimate: Int? = null,
    /** What the planned stops cost. */
    val spent: Int = 0,
    /** ₹ by bucket: food, fun, local. */
    val split: Map<String, Int> = emptyMap(),
    val km: Int = 0,
    val days: List<TripDay> = emptyList(),
    val tips: List<String> = emptyList(),
)

/** The `spot-ai` edge function: spot guides, chat, reading shared links, day plans. */
object Ai {
    private val http = HttpClient(OkHttp) {
        // Web-search answers can take a minute or two when Groq is rate-limiting (the server
        // waits and retries); stay just under the edge function's 150 s limit.
        install(HttpTimeout) { requestTimeoutMillis = 140_000; socketTimeoutMillis = 140_000; connectTimeoutMillis = 15_000 }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * One web-search lookup at a time: Groq's free tier allows ~8k tokens a minute and a single
     * search uses most of it, so parallel lookups just rate-limit each other into timeouts.
     */
    private val searchGate = Semaphore(1)

    private suspend fun call(body: JsonObject): JsonObject {
        val token = runCatching { Supa.client.auth.currentAccessTokenOrNull() }.getOrNull() ?: Supa.anonKey
        val res = try {
            http.post("${Supa.url}/functions/v1/spot-ai") {
                header("apikey", Supa.anonKey)
                header("Authorization", "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(JsonCodec.encodeToString(body))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw AiException("The assistant is taking too long — try again in a minute")
        } catch (e: SocketTimeoutException) {
            throw AiException("The assistant is taking too long — try again in a minute")
        } catch (e: java.net.SocketTimeoutException) {
            throw AiException("The assistant is taking too long — try again in a minute")
        } catch (e: UnknownHostException) {
            throw AiException("You’re offline")
        } catch (e: java.net.ConnectException) {
            throw AiException("You’re offline")
        } catch (e: ConnectTimeoutException) {
            throw AiException("You’re offline")
        } catch (e: IOException) {
            throw AiException("Couldn’t reach the assistant — try again")
        } catch (e: Exception) {
            throw AiException("Couldn’t reach the assistant")
        }
        val text = res.bodyAsText()
        val json = runCatching { JsonCodec.parseToJsonElement(text).jsonObject }.getOrNull()
        if (!res.status.isSuccess()) {
            val msg = json?.get("error")?.jsonPrimitive?.contentOrNull
            throw AiException(msg ?: "Couldn’t reach the assistant")
        }
        return json ?: throw AiException("Couldn’t reach the assistant")
    }

    private fun spotOf(item: Item) = buildJsonObject {
        put("title", item.title)
        put("category", catOf(item.category).label)
        put("location", item.location ?: "")
        put("note", item.note ?: "")
    }

    private inline fun <reified T> JsonElement?.decode(): T =
        this?.let { runCatching { JsonCodec.decodeFromJsonElement<T>(it) }.getOrNull() } ?: throw AiException("The assistant sent something odd — try again")

    suspend fun fetchInfo(item: Item): SpotInfo {
        val r = call(buildJsonObject {
            put("action", "info")
            put("spot", spotOf(item))
            put("kind", item.category.name)
        })
        return r["info"].decode<SpotInfo>().copy(updatedAt = System.currentTimeMillis())
    }

    /** Guide lookups in progress, by spot id, shared by the spot sheet and weekend prefetch. */
    val infoInflight = ConcurrentHashMap<String, Deferred<SpotInfo>>()

    /** Starts (or joins) a guide lookup for [item]; [force] starts a fresh one. */
    fun infoAsync(item: Item, force: Boolean = false): Deferred<SpotInfo> {
        if (!force) infoInflight[item.id]?.let { return it }
        val d = scope.async { searchGate.withPermit { fetchInfo(item) } }
        infoInflight[item.id] = d
        d.invokeOnCompletion { infoInflight.remove(item.id, d) }
        return d
    }

    suspend fun askSpot(item: Item, messages: List<ChatMsg>): String {
        val r = call(buildJsonObject {
            put("action", "chat")
            put("spot", spotOf(item))
            put("kind", item.category.name)
            item.info?.let { put("info", JsonCodec.encodeToJsonElement(it.copy(links = emptyMap())).jsonObject.let { o -> JsonObject(o - "links") }) }
            put("messages", JsonCodec.encodeToJsonElement(messages.takeLast(10)))
        })
        return r["reply"]?.jsonPrimitive?.contentOrNull ?: throw AiException("The assistant sent something odd — try again")
    }

    /** Reads a shared link (reel, Maps place, Zomato page…) into a spot draft. */
    suspend fun spotFromLink(text: String): LinkSpot {
        val r = call(buildJsonObject {
            put("action", "link")
            put("text", text.take(2000))
        })
        return r["spot"].decode()
    }

    suspend fun planDay(req: PlanRequest): DayPlan {
        val body = JsonCodec.encodeToJsonElement(req).jsonObject
        val r = call(JsonObject(mapOf("action" to kotlinx.serialization.json.JsonPrimitive("plan")) + body))
        return r["plan"].decode()
    }

    /** New and trending spots in a city; see [Discover.refresh]. Returns the raw `spots` array. */
    suspend fun discover(body: JsonObject): JsonElement? = searchGate.withPermit {
        call(JsonObject(mapOf("action" to kotlinx.serialization.json.JsonPrimitive("discover")) + body))["spots"]
    }

    suspend fun planTrip(req: TripRequest): TripPlan {
        val body = JsonCodec.encodeToJsonElement(req).jsonObject
        val r = call(JsonObject(mapOf("action" to kotlinx.serialization.json.JsonPrimitive("trip")) + body))
        return r["trip"].decode()
    }
}
