package com.devrihan.wanderlist.data

import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** One-off Supabase calls that aren't part of the store. */
object Backend {
    /** `username_available` RPC; throws when it can't be checked. */
    suspend fun usernameAvailable(name: String): Boolean {
        val r = Supa.client.postgrest.rpc("username_available", buildJsonObject { put("p_name", name) })
        return r.data.trim() == "true"
    }
}
