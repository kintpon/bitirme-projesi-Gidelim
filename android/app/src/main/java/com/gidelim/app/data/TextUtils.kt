package com.gidelim.app.data

import java.util.Locale

private val TR = Locale.forLanguageTag("tr")

// Arama ve asistan için: küçük harfe çevirir ve Türkçe harfleri sade hâline getirir.
// Böylece "ucretsiz" de "ücretsiz"i, "ozge" de "Özge"yi bulur.
fun normalizeText(text: String): String =
    text.lowercase(TR).map {
        when (it) {
            'ç' -> 'c'; 'ğ' -> 'g'; 'ı' -> 'i'; 'ö' -> 'o'; 'ş' -> 's'; 'ü' -> 'u'
            'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'
            else -> it
        }
    }.joinToString("")

// Veri katmanındaki kısa yazılar için (kategori adı, hata mesajı gibi): uygulamanın diline göre
// Türkçesini ya da İngilizcesini döndürür. Ekranlardaki yazılar ise res/values*/strings.xml'de.
fun localized(tr: String, en: String): String = if (SettingsRepository.uiEnglish) en else tr
