package com.gidelim.app

import com.gidelim.app.data.DateStyle
import com.gidelim.app.data.LocationRepository
import com.gidelim.app.data.SettingsRepository
import com.gidelim.app.ui.screens.dayMonth
import com.gidelim.app.ui.screens.monthTitle
import com.gidelim.app.ui.screens.weekDayLabels
import com.gidelim.app.ui.screens.longDate
import com.gidelim.app.ui.screens.priceText
import com.gidelim.app.ui.screens.shortDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

// Ekranda görünen yazıların biçimi: fiyat, tarih, mesafe.
class FormatTest {

    @Test
    fun fiyat() {
        assertEquals("Ücretsiz", priceText(0))
        assertEquals("350 ₺", priceText(350))
    }

    @Test
    fun kisaTarih() {
        val today = LocalDate.now()
        assertEquals("Bugün", shortDate(today.toString()))
        assertEquals("Yarın", shortDate(today.plusDays(1).toString()))
        val months = listOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")
        val d = today.plusDays(10)
        assertEquals("${d.dayOfMonth} ${months[d.monthValue - 1]}", shortDate(d.toString()))
    }

    @Test
    fun uzunTarih() {
        assertEquals("29 Kasım Pazar", longDate("2026-11-29"))
        assertEquals("1 Ocak Cuma", longDate("2027-01-01"))
    }

    @Test
    fun mesafe() {
        assertEquals("850 m", LocationRepository.distanceText(0.85))
        assertEquals("2,3 km", LocationRepository.distanceText(2.34))
        assertEquals("12,0 km", LocationRepository.distanceText(12.0))
    }

    // ---- Tarih biçimi (Ayarlar > Tarih biçimi) ----

    private fun withStyle(style: DateStyle, uiEnglish: Boolean, block: () -> Unit) {
        try {
            SettingsRepository.updateDateStyle(style)
            SettingsRepository.uiEnglish = uiEnglish
            block()
        } finally {
            SettingsRepository.updateDateStyle(DateStyle.AUTO)
            SettingsRepository.uiEnglish = false
        }
    }

    @Test
    fun ingilizceTarih() = withStyle(DateStyle.ENGLISH, uiEnglish = false) {
        assertEquals("Sunday, November 29", longDate("2026-11-29"))
        assertEquals("Dec 2", dayMonth(LocalDate.of(2026, 12, 2)))
        assertEquals("December 2026", monthTitle(YearMonth.of(2026, 12)))
        assertEquals("Today", shortDate(LocalDate.now().toString()))
        assertEquals("Mo", weekDayLabels().first())
    }

    @Test
    fun dileGore_uygulamaIngilizceyseTarihIngilizce() = withStyle(DateStyle.AUTO, uiEnglish = true) {
        assertEquals("Sunday, November 29", longDate("2026-11-29"))
        assertEquals("Free", priceText(0))
    }

    @Test
    fun uygulamaIngilizceAmaTarihTurkce() = withStyle(DateStyle.TURKISH, uiEnglish = true) {
        assertEquals("29 Kasım Pazar", longDate("2026-11-29"))
        assertEquals("Pt", weekDayLabels().first())
        assertEquals("Free", priceText(0)) // fiyat yazısı uygulamanın dilini izler
    }
}
