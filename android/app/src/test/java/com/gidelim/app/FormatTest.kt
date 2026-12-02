package com.gidelim.app

import com.gidelim.app.data.LocationRepository
import com.gidelim.app.ui.screens.longDate
import com.gidelim.app.ui.screens.priceText
import com.gidelim.app.ui.screens.shortDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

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
}
