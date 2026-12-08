package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.DISTRICTS
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeData
import com.gidelim.app.data.LocationRepository
import com.gidelim.app.data.searchDistricts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Konum: elle seçilen ilçe, ilçeye göre mesafe ve ilçe arama.
class LocationRepositoryTest {

    private fun district(name: String) = DISTRICTS.first { it.name == name }

    @Test
    fun istanbulun39Ilcesi_tekrarsiz() {
        assertEquals(39, DISTRICTS.size)
        assertEquals(39, DISTRICTS.map { it.name }.toSet().size)
    }

    @Test
    fun ilceArama_turkceKarakterdenBagimsiz() {
        assertEquals(listOf("Sarıyer"), searchDistricts("sariyer").map { it.name })
        assertEquals(listOf("Şişli"), searchDistricts("SISLI").map { it.name })
        assertTrue(searchDistricts("kadi").any { it.name == "Kadıköy" })
        assertEquals(DISTRICTS.size, searchDistricts("  ").size)
        assertTrue(searchDistricts("ankara").isEmpty())
    }

    @Test
    fun ilceYokken_mesafeHesaplanamaz() {
        LocationRepository.clearDistrict()
        assertFalse(LocationRepository.hasLocation)
        assertNull(LocationRepository.distanceKm(41.0, 29.0))
    }

    @Test
    fun ilceSecilince_mesafeIlceMerkezindenOlculur() {
        try {
            LocationRepository.chooseDistrict(district("Kadıköy"))
            assertTrue(LocationRepository.hasLocation)
            val km = LocationRepository.distanceKm(40.9846, 29.0251) // FakeData 1. etkinlik, Kadıköy
            assertNotNull(km)
            assertTrue(km!! < 2.0)
            val far = LocationRepository.distanceKm(41.1677, 29.0563)!! // Sarıyer tarafı
            assertTrue(far > 15.0)
        } finally {
            LocationRepository.clearDistrict()
        }
    }

    @Test
    fun mesafeHesabi_bilinenIkiSehirArasi() {
        // İstanbul (Sultanahmet) – Ankara (Kızılay): kuş uçuşu yaklaşık 350 km
        val km = LocationRepository.haversineKm(41.0054, 28.9768, 39.9208, 32.8541)
        assertTrue(km in 340.0..360.0)
        assertEquals(0.0, LocationRepository.haversineKm(41.0, 29.0, 41.0, 29.0), 0.0001)
    }

    @Test
    fun ilceyeGore_yakinimdakilerFiltresiCalisir() {
        try {
            LocationRepository.chooseDistrict(district("Kadıköy"))
            val near = searchSync(maxKm = 5.0)
            assertTrue(near.isNotEmpty())
            assertTrue(near.size < FakeData.events.size)
            assertTrue(near.all { LocationRepository.distanceKm(it.lat, it.lng)!! <= 5.0 })
        } finally {
            LocationRepository.clearDistrict()
        }
    }

    @Test
    fun hesapSilinince_ilceDeSilinir() {
        LocationRepository.chooseDistrict(district("Sarıyer"))
        runSync { AuthRepository.login("kubra@ornek.com", "gidelim26") }
        runSync { AuthRepository.deleteAccount() }
        assertNull(LocationRepository.district)
    }
}
