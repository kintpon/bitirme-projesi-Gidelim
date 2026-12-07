package com.gidelim.app.ui.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

// Uygulamanın dili. Seçim Android'in kendi sisteminde saklanıyor (AppCompatDelegate):
// Android 13+ telefon ayarlarındaki "Uygulama dili" ile aynı yer; eski sürümlerde appcompat saklıyor.
enum class AppLanguage(val tag: String) { SYSTEM(""), TURKISH("tr"), ENGLISH("en") }

object AppLanguageSetting {

    fun current(): AppLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return AppLanguage.SYSTEM
        return if (locales[0]?.language == "en") AppLanguage.ENGLISH else AppLanguage.TURKISH
    }

    // Seçilince ekran yeni dille yeniden çizilir (Android etkinliği kendisi yeniler).
    fun set(language: AppLanguage) {
        val locales = if (language == AppLanguage.SYSTEM) LocaleListCompat.getEmptyLocaleList()
        else LocaleListCompat.forLanguageTags(language.tag)
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
