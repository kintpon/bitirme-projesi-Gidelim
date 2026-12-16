package com.gidelim.app.ui.screens

import com.gidelim.app.data.PRICE_MAX
import com.gidelim.app.data.SettingsRepository
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

// ---- Biçimlendirme yardımcıları ----
// Tarihler Ayarlar > Tarih biçimi'ne göre Türkçe ya da İngilizce yazılır (SettingsRepository.englishDates);
// "Dile göre" seçiliyse uygulamanın diline uyar. Fiyat yazısı ("Ücretsiz" / "Free") uygulamanın dilini izler.

val TR: Locale = Locale.forLanguageTag("tr")

private val SHORT_MONTHS_TR = listOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")
private val LONG_MONTHS_TR = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
private val DAYS_TR = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
private val WEEK_DAYS_TR = listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz")

private val SHORT_MONTHS_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val LONG_MONTHS_EN = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val DAYS_EN = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val WEEK_DAYS_EN = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")

private val en: Boolean get() = SettingsRepository.englishDates

// Takvimdeki gün başlıkları (pazartesiden başlar): "Pt Sa ..." ya da "Mo Tu ..."
fun weekDayLabels(): List<String> = if (en) WEEK_DAYS_EN else WEEK_DAYS_TR

// "2026-11-29" → "Bugün", "Yarın" ya da "29 Kas"  (İngilizce: "Today", "Tomorrow", "Nov 29")
fun shortDate(date: String): String {
    val d = LocalDate.parse(date)
    val today = LocalDate.now()
    return when (d) {
        today -> if (en) "Today" else "Bugün"
        today.plusDays(1) -> if (en) "Tomorrow" else "Yarın"
        else -> dayMonth(d)
    }
}

// "2026-11-29" → "29 Kasım Pazar"  (İngilizce: "Sunday, November 29")
fun longDate(date: String): String {
    val d = LocalDate.parse(date)
    val m = d.monthValue - 1
    val w = d.dayOfWeek.value - 1
    return if (en) "${DAYS_EN[w]}, ${LONG_MONTHS_EN[m]} ${d.dayOfMonth}"
    else "${d.dayOfMonth} ${LONG_MONTHS_TR[m]} ${DAYS_TR[w]}"
}

// LocalDate → "2 Ara"  (İngilizce: "Dec 2")
fun dayMonth(d: LocalDate): String =
    if (en) "${SHORT_MONTHS_EN[d.monthValue - 1]} ${d.dayOfMonth}"
    else "${d.dayOfMonth} ${SHORT_MONTHS_TR[d.monthValue - 1]}"

// Seçilen tarih: tek günse "2 Ara", aralıksa "2 Ara – 8 Ara"
fun rangeText(from: LocalDate, to: LocalDate?): String =
    if (to == null || to == from) dayMonth(from) else "${dayMonth(from)} – ${dayMonth(to)}"

// Doğum tarihi gibi tam tarih: "14 Mayıs 2003"  (İngilizce: "May 14, 2003")
fun fullDate(d: LocalDate): String =
    if (en) "${LONG_MONTHS_EN[d.monthValue - 1]} ${d.dayOfMonth}, ${d.year}"
    else "${d.dayOfMonth} ${LONG_MONTHS_TR[d.monthValue - 1]} ${d.year}"

// Bildirim zamanı: "Az önce", "5 dk önce", "2 saat önce", "3 gün önce"; bir haftadan eskiyse "2 Ara"
// (İngilizce: "Just now", "5 min ago", "2 h ago", "3 d ago", "Dec 2")
fun relativeTime(time: java.time.Instant, now: java.time.Instant = java.time.Instant.now()): String {
    val minutes = java.time.Duration.between(time, now).toMinutes().coerceAtLeast(0)
    return when {
        minutes < 1 -> if (en) "Just now" else "Az önce"
        minutes < 60 -> if (en) "$minutes min ago" else "$minutes dk önce"
        minutes < 60 * 24 -> (minutes / 60).let { if (en) "$it h ago" else "$it saat önce" }
        minutes < 60 * 24 * 7 -> (minutes / (60 * 24)).let { if (en) "$it d ago" else "$it gün önce" }
        else -> dayMonth(time.atZone(java.time.ZoneId.systemDefault()).toLocalDate())
    }
}

// Takvim başlığı: "Aralık 2026"  (İngilizce: "December 2026")
fun monthTitle(m: YearMonth): String =
    "${(if (en) LONG_MONTHS_EN else LONG_MONTHS_TR)[m.monthValue - 1]} ${m.year}"

// Fiyat aralığı: "0 ₺ – 500 ₺"; üst uç en sondaysa "1000+ ₺"
// Üst uç en sağdaysa "Sınırsız" ("No limit") yazar.
fun priceRangeText(min: Int, max: Int): String =
    "$min ₺ – " + if (max >= PRICE_MAX) (if (SettingsRepository.uiEnglish) "No limit" else "Sınırsız") else "$max ₺"

// 0 TL ise "Ücretsiz" ("Free"), değilse "350 ₺" gibi yazar.
fun priceText(price: Int): String =
    if (price == 0) (if (SettingsRepository.uiEnglish) "Free" else "Ücretsiz") else "$price ₺"

// Büyük harfe çevirme dile göre: Türkçede "i" → "İ", İngilizcede "i" → "I"
fun upper(text: String): String = text.uppercase(if (SettingsRepository.uiEnglish) Locale.ENGLISH else TR)

// 4.66 → "4,7" (Türkçe) ya da "4.7" (İngilizce)
fun oneDecimal(value: Double): String =
    String.format(if (SettingsRepository.uiEnglish) Locale.ENGLISH else TR, "%.1f", value)
