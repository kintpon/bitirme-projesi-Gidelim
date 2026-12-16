package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.Category
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeAuthApi
import com.gidelim.app.data.FakeData
import com.gidelim.app.data.FreeTime
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// "Tercihlerin": bütçe, sevmediğin türler, boş zaman, doğum yılı, öğrenci, erişilebilir mekân.
// Sunucudaki profile kaydedilir, girişte geri okunur, çıkışta silinir. Filtreleme / sıralama sunucuda.
// Doğum yılı zorunlu: kayıtta sorulur, sonradan değiştirilebilir ama silinemez.
class PreferencesTest {

    private val onlyYear = UserPreferences(birthYear = 2000) // kayıttan hemen sonraki hâl

    private val full = UserPreferences(
        budgetMin = 100,
        budgetMax = 500,
        disliked = setOf(Category.SPOR),
        freeTime = setOf(FreeTime.WEEKDAY_EVENING, FreeTime.WEEKEND_DAY),
        birthYear = 2003,
        isStudent = true,
        prefersAccessible = true
    )

    private fun freshLogin(interests: Set<Category> = setOf(Category.KONSER)): FakeAuthApi {
        val api = FakeAuthApi()
        AuthRepository.api = api
        runSync { AuthRepository.logout() }
        assertNull(runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", true, 2000) })
        EventRepository.setInterests(interests)
        return api
    }

    @Test
    fun tercihler_sunucuyaKaydedilir_giristeGeriOkunur() {
        val api = freshLogin()
        try {
            assertNull(runSync { ProfileRepository.savePreferences(full) })
            assertEquals(full, ProfileRepository.preferences)
            assertEquals(full, runSync { api.loadProfile() }!!.preferences)
            // Telefondaki bilgiler silinse bile girişte sunucudan geri gelir
            ProfileRepository.reset()
            assertEquals(UserPreferences(), ProfileRepository.preferences)
            runSync { AuthRepository.syncProfile() }
            assertEquals(full, ProfileRepository.preferences)
            assertTrue(ProfileRepository.isStudent)
            assertTrue(ProfileRepository.prefersAccessible)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun cikisYapinca_tercihlerSifirlanir() {
        freshLogin()
        assertNull(runSync { ProfileRepository.savePreferences(full) })
        runSync { AuthRepository.logout() }
        assertEquals(UserPreferences(), ProfileRepository.preferences)
        assertFalse(ProfileRepository.isStudent)
        assertFalse(ProfileRepository.prefersAccessible)
    }

    @Test
    fun hesapSilinince_tercihlerSifirlanir() {
        freshLogin()
        assertNull(runSync { ProfileRepository.savePreferences(full) })
        assertNull(runSync { AuthRepository.deleteAccount() })
        assertEquals(UserPreferences(), ProfileRepository.preferences)
    }

    @Test
    fun kayitta_dogumYiliProfileYazilir() {
        val api = freshLogin()
        try {
            assertEquals(onlyYear, ProfileRepository.preferences)
            assertEquals(onlyYear, runSync { api.loadProfile() }!!.preferences)
            assertFalse(ProfileRepository.needsBirthYear())
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun kayitta_dogumYiliZorunlu() {
        AuthRepository.api = FakeAuthApi()
        runSync { AuthRepository.logout() }
        assertNotNull(runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", true, null) })
        assertNotNull(runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", true, 1900) })
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun dogumYiliSilinemez() {
        val api = freshLogin()
        try {
            assertNotNull(runSync { ProfileRepository.savePreferences(UserPreferences()) })
            assertEquals(onlyYear, runSync { api.loadProfile() }!!.preferences)
            assertEquals(onlyYear, ProfileRepository.preferences)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun dogumYiliOlmayanEskiHesap_girisSorulur_kaydedilince_devam() {
        val api = freshLogin()
        try {
            ProfileRepository.applyPreferences(UserPreferences()) // eski hesap gibi: doğum yılı yok
            assertTrue(ProfileRepository.needsBirthYear())
            assertNull(runSync { ProfileRepository.savePreferences(ProfileRepository.preferences.copy(birthYear = 1999)) })
            assertFalse(ProfileRepository.needsBirthYear())
            assertEquals(1999, runSync { api.loadProfile() }!!.preferences.birthYear)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun digerTercihler_bosBirakilabilir() {
        val api = freshLogin()
        try {
            assertNull(runSync { ProfileRepository.savePreferences(full) })
            // "Sınır yok" bütçe, tür / zaman seçilmemiş: null / boş olarak gider; doğum yılı kalır
            assertNull(runSync { ProfileRepository.savePreferences(UserPreferences(birthYear = 2003)) })
            assertEquals(UserPreferences(birthYear = 2003), runSync { api.loadProfile() }!!.preferences)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun ilgiAlaniOlanTur_sevilmeyenOlamaz() {
        val api = freshLogin(interests = setOf(Category.KONSER, Category.SPOR))
        try {
            val error = runSync { ProfileRepository.savePreferences(full) } // SPOR hem ilgi alanı hem sevilmeyen
            assertNotNull(error)
            assertEquals(onlyYear, ProfileRepository.preferences) // kaydedilmedi
            assertEquals(onlyYear, runSync { api.loadProfile() }!!.preferences)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun ilgiAlaniSecilince_sevilmeyenlerdenCikar() {
        val api = freshLogin()
        try {
            assertNull(runSync { ProfileRepository.savePreferences(full.copy(disliked = setOf(Category.SPOR, Category.TIYATRO))) })
            runSync { AuthRepository.saveInterests(setOf(Category.KONSER, Category.SPOR), emptyList()) }
            assertEquals(setOf(Category.TIYATRO), ProfileRepository.preferences.disliked)
            assertEquals(setOf(Category.TIYATRO), runSync { api.loadProfile() }!!.preferences.disliked)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun butce_enDusukEnYuksektenBuyukOlamaz() {
        val interests = emptyList<Category>()
        assertNotNull(ProfileRepository.validatePreferences(onlyYear.copy(budgetMin = 600, budgetMax = 500), interests))
        assertNotNull(ProfileRepository.validatePreferences(onlyYear.copy(budgetMin = -50), interests))
        assertNull(ProfileRepository.validatePreferences(onlyYear.copy(budgetMin = 500, budgetMax = 500), interests))
        assertNull(ProfileRepository.validatePreferences(onlyYear.copy(budgetMin = 200), interests))  // üst sınır yok
        assertNull(ProfileRepository.validatePreferences(onlyYear.copy(budgetMax = 300), interests))  // alt sınır yok
    }

    @Test
    fun hataliButce_sunucuyaGitmez() {
        val api = freshLogin()
        try {
            assertNotNull(runSync { ProfileRepository.savePreferences(onlyYear.copy(budgetMin = 800, budgetMax = 200)) })
            assertEquals(onlyYear, runSync { api.loadProfile() }!!.preferences)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun dogumYili_aralikDisindaOlamaz() {
        val max = ProfileRepository.birthYearMax()
        val none = emptyList<Category>()
        assertNotNull(ProfileRepository.validatePreferences(UserPreferences(), none)) // boş olamaz
        assertNull(ProfileRepository.validatePreferences(UserPreferences(birthYear = ProfileRepository.BIRTH_YEAR_MIN), none))
        assertNull(ProfileRepository.validatePreferences(UserPreferences(birthYear = max), none))
        assertNotNull(ProfileRepository.validatePreferences(UserPreferences(birthYear = ProfileRepository.BIRTH_YEAR_MIN - 1), none))
        assertNotNull(ProfileRepository.validatePreferences(UserPreferences(birthYear = max + 1), none))
        assertEquals(java.time.LocalDate.now().year - 13, max)
    }

    // ---- Ana sayfa filtreleri (sunucuya gönderiliyor) ----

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

    // ---- "Senin için": sıralama sunucuda, telefon değiştirmiyor ----

    @Test
    fun tercihlerOneriSirasiniTelefondaDegistirmez() {
        freshLogin(interests = Category.entries.toSet())
        try {
            val before = runSync { EventRepository.getRecommendedEvents() }.map { it.id }
            assertNull(runSync { ProfileRepository.savePreferences(onlyYear.copy(isStudent = true, prefersAccessible = true)) })
            val after = runSync { EventRepository.getRecommendedEvents() }.map { it.id }
            assertEquals(before, after)
            assertEquals(searchSync().take(5).map { it.id }, after) // sahte sunucunun sırası (tarih)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }
}
