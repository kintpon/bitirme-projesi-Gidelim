package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.FakeAuthApi
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

// Doğum tarihi: kayıtta zorunlu; 1900 öncesi / gelecek olamaz; en az 13 yaş (güne göre).
// Eksikse girişte sorulur, Ayarlar'dan düzeltilebilir.
class BirthDateTest {

    private val today = LocalDate.of(2026, 12, 16)

    private fun freshLogin(born: LocalDate = LocalDate.of(2000, 1, 1)): FakeAuthApi {
        val api = FakeAuthApi()
        AuthRepository.api = api
        runSync { AuthRepository.logout() }
        assertNull(runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", true, born) })
        return api
    }

    @Test
    fun onUcYas_guneGoreHesaplanir() {
        // 13. doğum günü bugün: olur; yarın: olmaz
        assertNull(ProfileRepository.validateBirthDate(LocalDate.of(2013, 12, 16), today))
        assertNotNull(ProfileRepository.validateBirthDate(LocalDate.of(2013, 12, 17), today))
        // Yıl olarak 13 ama doğum günü henüz gelmemiş
        assertNotNull(ProfileRepository.validateBirthDate(LocalDate.of(2013, 12, 31), today))
        assertNull(ProfileRepository.validateBirthDate(LocalDate.of(2013, 1, 1), today))
    }

    @Test
    fun gelecekTarih_ve_1900Oncesi_olmaz() {
        assertNotNull(ProfileRepository.validateBirthDate(today.plusDays(1), today))
        assertNotNull(ProfileRepository.validateBirthDate(LocalDate.of(1899, 12, 31), today))
        assertNull(ProfileRepository.validateBirthDate(LocalDate.of(1900, 1, 1), today))
        assertNotNull(ProfileRepository.validateBirthDate(null, today))
    }

    @Test
    fun kayitta_dogumTarihiZorunlu_veKontrolEdilir() {
        AuthRepository.api = FakeAuthApi()
        runSync { AuthRepository.logout() }
        val reg = { d: LocalDate? -> runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", true, d) } }
        assertNotNull(reg(null))
        assertNotNull(reg(LocalDate.now().plusDays(1)))
        assertNotNull(reg(LocalDate.now().minusYears(13).plusDays(1))) // 13'üne yarın giriyor
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun kayitta_dogumTarihiProfileYazilir() {
        val api = freshLogin(LocalDate.of(2003, 5, 14))
        try {
            assertEquals(LocalDate.of(2003, 5, 14), ProfileRepository.preferences.birthDate)
            assertEquals(LocalDate.of(2003, 5, 14), runSync { api.loadProfile() }!!.preferences.birthDate)
            assertFalse(ProfileRepository.needsBirthDate())
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun ayarlardan_dogumTarihiDegistirilir_veKaydedilir() {
        val api = freshLogin()
        try {
            assertNull(runSync { ProfileRepository.saveBirthDate(LocalDate.of(1998, 7, 21)) })
            assertEquals(LocalDate.of(1998, 7, 21), ProfileRepository.preferences.birthDate)
            assertEquals(LocalDate.of(1998, 7, 21), runSync { api.loadProfile() }!!.preferences.birthDate)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun ayarlardan_gecersizTarihReddedilir_eskisiKalir() {
        val api = freshLogin()
        try {
            assertNotNull(runSync { ProfileRepository.saveBirthDate(LocalDate.now().plusDays(3)) })
            assertNotNull(runSync { ProfileRepository.saveBirthDate(LocalDate.now().minusYears(5)) })
            assertNotNull(runSync { ProfileRepository.saveBirthDate(LocalDate.of(1850, 1, 1)) })
            assertNotNull(runSync { ProfileRepository.saveBirthDate(null) })
            assertEquals(LocalDate.of(2000, 1, 1), ProfileRepository.preferences.birthDate)
            assertEquals(LocalDate.of(2000, 1, 1), runSync { api.loadProfile() }!!.preferences.birthDate)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun dogumTarihiOlmayanEskiHesap_sorulur_kaydedilince_devam() {
        val api = freshLogin()
        try {
            ProfileRepository.applyPreferences(UserPreferences()) // eski hesap gibi: doğum bilgisi yok
            assertTrue(ProfileRepository.needsBirthDate())
            assertNull(runSync { ProfileRepository.saveBirthDate(LocalDate.of(1999, 1, 2)) })
            assertFalse(ProfileRepository.needsBirthDate())
            assertEquals(LocalDate.of(1999, 1, 2), runSync { api.loadProfile() }!!.preferences.birthDate)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun gecisDonemi_sadeceDogumYiliOlanHesabaTekrarSorulmaz() {
        freshLogin()
        try {
            ProfileRepository.applyPreferences(UserPreferences(legacyBirthYear = 2001)) // sunucuda sadece birth_year
            assertFalse(ProfileRepository.needsBirthDate())
            ProfileRepository.applyPreferences(UserPreferences()) // ikisi de yok
            assertTrue(ProfileRepository.needsBirthDate())
        } finally {
            runSync { AuthRepository.logout() }
        }
    }
}
