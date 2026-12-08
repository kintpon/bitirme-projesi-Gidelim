package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.Category
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeData
import com.gidelim.app.data.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Kayıtta seçilen "Öğrenciyim" / "Erişilebilir etkinlikleri öne çıkar" ve bunlara göre filtre / öneri.
class PreferencesTest {

    @Test
    fun kayitta_tercihlerKaydedilir() {
        runSync { AuthRepository.deleteAccount() }
        val error = runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", true,
            isStudent = true, prefersAccessible = false) }
        assertEquals(null, error)
        assertTrue(ProfileRepository.isStudent)
        assertFalse(ProfileRepository.prefersAccessible)
        runSync { AuthRepository.deleteAccount() }
    }

    @Test
    fun kayitHataliysa_tercihlerKaydedilmez() {
        runSync { AuthRepository.deleteAccount() }
        val error = runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "farkli26", true,
            isStudent = true, prefersAccessible = true) }
        assertTrue(error != null)
        assertFalse(ProfileRepository.isStudent)
        assertFalse(ProfileRepository.prefersAccessible)
    }

    @Test
    fun hesapSilinince_tercihlerSifirlanir() {
        ProfileRepository.setPreferences(student = true, accessible = true)
        runSync { AuthRepository.deleteAccount() }
        assertFalse(ProfileRepository.isStudent)
        assertFalse(ProfileRepository.prefersAccessible)
    }

    @Test
    fun ogrenciFiltresi_sadeceIndirimliler() {
        val events = searchSync(studentDiscount = true)
        assertEquals(FakeData.events.count { it.studentDiscount }, events.size)
        assertTrue(events.isNotEmpty() && events.all { it.studentDiscount })
    }

    @Test
    fun erisimFiltresi_sadeceErisilebilirler() {
        val events = searchSync(accessible = true)
        assertEquals(FakeData.events.count { it.accessible }, events.size)
        assertTrue(events.isNotEmpty() && events.all { it.accessible })
    }

    @Test
    fun ikiFiltreBirlikte_ikisineDeUyanlar() {
        val events = searchSync(studentDiscount = true, accessible = true)
        assertTrue(events.all { it.studentDiscount && it.accessible })
        assertEquals(FakeData.events.count { it.studentDiscount && it.accessible }, events.size)
    }

    @Test
    fun ogrenciyse_indirimliOnerilerOneGecer() {
        EventRepository.clearUserData()
        EventRepository.setInterests(Category.entries.toSet())
        try {
            ProfileRepository.setPreferences(student = false, accessible = false)
            val normal = runSync { EventRepository.getRecommendedEvents() }
            ProfileRepository.setPreferences(student = true, accessible = false)
            val student = runSync { EventRepository.getRecommendedEvents() }
            assertTrue(student.first().studentDiscount)
            // indirimliler önce, sonra diğerleri: araya indirimsiz girmez
            val firstPlain = student.indexOfFirst { !it.studentDiscount }
            if (firstPlain >= 0) assertTrue(student.drop(firstPlain).none { it.studentDiscount })
            assertEquals(normal.size, student.size)
        } finally {
            ProfileRepository.setPreferences(student = false, accessible = false)
            EventRepository.clearUserData()
        }
    }

    @Test
    fun tercihYoksa_oneriSirasiDegismez() {
        EventRepository.clearUserData()
        EventRepository.setInterests(Category.entries.toSet())
        try {
            ProfileRepository.setPreferences(student = false, accessible = false)
            val recs = runSync { EventRepository.getRecommendedEvents() }
            assertEquals(searchSync().take(5).map { it.id }, recs.map { it.id })
        } finally {
            EventRepository.clearUserData()
        }
    }
}
