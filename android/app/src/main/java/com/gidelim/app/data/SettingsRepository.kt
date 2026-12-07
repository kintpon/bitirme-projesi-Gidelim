package com.gidelim.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Uygulamanın temaları. label ve description: Görünüm ekranında görünen yazılar.
enum class AppTheme(val label: String, private val trDescription: String, private val enDescription: String) {
    OBSIDYEN("Obsidyen", "Koyu, sıcak ve şık", "Dark, warm and elegant"),
    KADIFE("Kadife", "Krem zemin, bordo ve lila", "Cream background, burgundy and lilac"),
    MERCAN("Mercan", "Canlı ve eğlenceli", "Bright and playful"),
    GECE("Gece", "Lacivert ve mint, sakin", "Navy and mint, calm");

    val description: String get() = localized(trDescription, enDescription)
}

// Tarih biçimi: dilden ayrı seçilebilir (ör. uygulama İngilizce ama tarihler Türkçe).
enum class DateStyle { AUTO, TURKISH, ENGLISH }

// Kullanıcı ayarları (tema, tarih biçimi, tanıtımın görülüp görülmediği). Telefonun hafızasına kaydediliyor.
object SettingsRepository {

    private var prefs: SharedPreferences? = null

    // mutableStateOf: tema değişince bütün uygulama kendiliğinden yeni renklerle çizilir.
    var theme by mutableStateOf(AppTheme.OBSIDYEN)
        private set

    var dateStyle by mutableStateOf(DateStyle.AUTO)
        private set

    // Ekran yazıları İngilizce mi açıldı (MainActivity her açılışta yazar). Dil seçimi Android'de
    // (AppCompatDelegate) saklanıyor; burada sadece "Dile göre" tarih biçimi için tutuluyor.
    var uiEnglish by mutableStateOf(false)

    // Tarihler İngilizce mi yazılsın
    val englishDates: Boolean
        get() = when (dateStyle) {
            DateStyle.AUTO -> uiEnglish
            DateStyle.TURKISH -> false
            DateStyle.ENGLISH -> true
        }

    // Tanıtım ekranları (ilk açılışta, girişten önce) görüldü mü?
    var introSeen by mutableStateOf(false)
        private set

    // Uygulama açılırken bir kez çağrılır (MainActivity): kayıtlı temayı yükler.
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("gidelim", Context.MODE_PRIVATE)
        prefs = p
        val saved = p.getString("theme", null)
        theme = AppTheme.entries.find { it.name == saved } ?: AppTheme.OBSIDYEN
        introSeen = p.getBoolean("intro_seen", false)
        val savedStyle = p.getString("date_style", null)
        dateStyle = DateStyle.entries.find { it.name == savedStyle } ?: DateStyle.AUTO
    }

    fun updateDateStyle(style: DateStyle) {
        dateStyle = style
        prefs?.edit()?.putString("date_style", style.name)?.apply()
    }

    // Tanıtım bitti ya da "Atla"ya basıldı: bir daha gösterme.
    fun markIntroSeen() {
        introSeen = true
        prefs?.edit()?.putBoolean("intro_seen", true)?.apply()
    }

    // Hesap silinince tanıtım baştan gösterilsin.
    fun resetIntro() {
        introSeen = false
        prefs?.edit()?.remove("intro_seen")?.apply()
    }

    fun updateTheme(newTheme: AppTheme) {
        theme = newTheme
        prefs?.edit()?.putString("theme", newTheme.name)?.apply()
    }
}
