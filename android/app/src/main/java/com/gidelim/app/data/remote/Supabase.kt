package com.gidelim.app.data.remote

import com.gidelim.app.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import kotlinx.serialization.json.Json

// Supabase istemcisi (tek tane). Adres ve anahtar local.properties → BuildConfig'ten gelir.
// Oturum telefonda saklanır ve kendiliğinden yenilenir (Auth eklentisi).
object Supabase {

    // Sunucu yeni bir alan eklerse uygulama çökmesin: bilinmeyen alanlar yok sayılır.
    val json = Json { ignoreUnknownKeys = true }

    val client: SupabaseClient by lazy {
        createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY) {
            defaultSerializer = KotlinXSerializer(json)
            install(Auth)
            install(Postgrest)
            install(Functions)
            install(Storage) // profil fotoğrafları (avatars)
        }
    }

    // İnternet yok / sunucuya ulaşılamadı mı?
    fun isNetworkError(e: Throwable): Boolean {
        var t: Throwable? = e
        while (t != null) {
            if (t is HttpRequestException || t is java.io.IOException) return true
            if (t::class.simpleName?.contains("Timeout") == true) return true
            t = t.cause
        }
        return false
    }
}
