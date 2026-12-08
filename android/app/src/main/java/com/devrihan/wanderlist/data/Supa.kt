package com.devrihan.wanderlist.data

import com.devrihan.wanderlist.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.serializer.KotlinXSerializer

object Supa {
    val isConfigured: Boolean = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()
    val url: String = BuildConfig.SUPABASE_URL.ifBlank { "http://localhost:54321" }.trimEnd('/')
    val anonKey: String = BuildConfig.SUPABASE_ANON_KEY.ifBlank { "missing-key" }

    val client: SupabaseClient by lazy {
        createSupabaseClient(url, anonKey) {
            defaultSerializer = KotlinXSerializer(JsonCodec)
            install(Auth) {
                alwaysAutoRefresh = true
                autoLoadFromStorage = true
            }
            install(Postgrest)
            install(Realtime)
        }
    }
}
