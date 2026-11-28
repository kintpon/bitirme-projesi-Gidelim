package com.gidelim.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Uygulamanın temaları. label ve description: Görünüm ekranında görünen yazılar.
enum class AppTheme(val label: String, val description: String) {
    OBSIDYEN("Obsidyen", "Koyu, sıcak ve şık"),
    KADIFE("Kadife", "Krem zemin, bordo ve lila"),
    MERCAN("Mercan", "Canlı ve eğlenceli"),
    GECE("Gece", "Lacivert ve mint, sakin")
}

// Kullanıcı ayarları (şimdilik sadece tema). Telefonun hafızasına kaydediliyor.
object SettingsRepository {

    private var prefs: SharedPreferences? = null

    // mutableStateOf: tema değişince bütün uygulama kendiliğinden yeni renklerle çizilir.
    var theme by mutableStateOf(AppTheme.OBSIDYEN)
        private set

    // Uygulama açılırken bir kez çağrılır (MainActivity): kayıtlı temayı yükler.
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("gidelim", Context.MODE_PRIVATE)
        prefs = p
        val saved = p.getString("theme", null)
        theme = AppTheme.entries.find { it.name == saved } ?: AppTheme.OBSIDYEN
    }

    fun updateTheme(newTheme: AppTheme) {
        theme = newTheme
        prefs?.edit()?.putString("theme", newTheme.name)?.apply()
    }
}
