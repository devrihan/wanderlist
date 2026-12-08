package com.devrihan.wanderlist.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Small JSON key-value store on SharedPreferences (the web app used Capacitor Preferences).
 * Values written by the old app are moved over once, so an update keeps settings, the PIN and
 * the cached list.
 */
object Prefs {
    private lateinit var sp: SharedPreferences

    /** Capacitor Preferences' default group: where the web app kept everything. */
    private const val LEGACY_GROUP = "CapacitorStorage"

    fun init(context: Context) {
        sp = context.getSharedPreferences("wanderlist", Context.MODE_PRIVATE)
        migrateLegacy(context)
    }

    fun getString(key: String): String? = sp.getString(key, null)
    fun putString(key: String, value: String?) = sp.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    fun remove(key: String) = sp.edit().remove(key).apply()

    fun <T> load(key: String, serializer: KSerializer<T>, fallback: T): T {
        val raw = sp.getString(key, null) ?: return fallback
        return runCatching { JsonCodec.decodeFromString(serializer, raw) }.getOrDefault(fallback)
    }

    fun <T> save(key: String, serializer: KSerializer<T>, value: T) {
        sp.edit().putString(key, JsonCodec.encodeToString(serializer, value)).apply()
    }

    val itemList = ListSerializer(Item.serializer())
    val overridesSer = MapSerializer(String.serializer(), ListSerializer(String.serializer()))

    // ── one-time move from the Capacitor app ─────────────────────────────────

    private fun migrateLegacy(context: Context) {
        if (sp.getBoolean("migrated:v3", false)) return
        val old = context.getSharedPreferences(LEGACY_GROUP, Context.MODE_PRIVATE)
        val edit = sp.edit()
        for ((k, v) in old.all) {
            if (v !is String) continue
            when {
                k == "settings" || k == "overrides" || k == "privacy" -> edit.putString(k, v)
                k.startsWith("items:") -> edit.putString(k, legacyItems(v) ?: continue)
                k.startsWith("social:") -> edit.putString(k, v)
                // Unsynced spots from before accounts existed.
                k == "items" -> edit.putString("legacy-items", legacyItems(v) ?: continue)
                k.startsWith("sb-") && k.endsWith("-auth-token") -> {
                    val refresh = runCatching {
                        JsonCodec.parseToJsonElement(v).jsonObject["refresh_token"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    if (!refresh.isNullOrEmpty()) edit.putString("legacy-refresh-token", refresh)
                }
            }
        }
        edit.putBoolean("migrated:v3", true).apply()
    }

    /** The web app cached items in the same shape; re-encode so bad rows are dropped, not fatal. */
    private fun legacyItems(raw: String): String? = runCatching {
        val arr = JsonCodec.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonArray ?: return null
        val items = arr.mapNotNull { el -> runCatching { JsonCodec.decodeFromJsonElement(Item.serializer(), el as JsonObject) }.getOrNull() }
        JsonCodec.encodeToString(itemList, items)
    }.getOrNull()
}
