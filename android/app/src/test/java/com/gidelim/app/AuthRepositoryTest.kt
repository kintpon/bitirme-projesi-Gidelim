package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Giriş / kayıt kuralları (şimdilik sahte giriş; sadece biçim kontrolü).
class AuthRepositoryTest {

    @Test
    fun eposta_bicimi() {
        assertNull(AuthRepository.validateEmail("kubra@ornek.com"))
        assertNotNull(AuthRepository.validateEmail(""))
        assertNotNull(AuthRepository.validateEmail("kubra"))
        assertNotNull(AuthRepository.validateEmail("kubra@ornek"))
        assertNotNull(AuthRepository.validateEmail("ku bra@ornek.com"))
    }

    @Test
    fun sifre_kurallari() {
        assertNull(AuthRepository.validatePassword("gidelim26"))
        assertNotNull(AuthRepository.validatePassword("kisa1"))      // 8'den kısa
        assertNotNull(AuthRepository.validatePassword("sadeceharf")) // rakam yok
        assertNotNull(AuthRepository.validatePassword("12345678"))   // harf yok
        assertNotNull(AuthRepository.validatePasswordRepeat("gidelim26", "gidelim27"))
        assertNull(AuthRepository.validatePasswordRepeat("gidelim26", "gidelim26"))
    }

    @Test
    fun giris_hataliBilgiyleOlmaz_dogruBilgiyleOlur() {
        AuthRepository.logout()
        assertNotNull(AuthRepository.login("yanlis", "gidelim26"))
        assertNotNull(AuthRepository.login("kubra@ornek.com", ""))
        assertFalse(AuthRepository.isLoggedIn)
        assertNull(AuthRepository.login(" kubra@ornek.com ", "herhangi"))
        assertTrue(AuthRepository.isLoggedIn)
        assertEquals("kubra@ornek.com", AuthRepository.email)
        AuthRepository.logout()
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun kayit_kvkkOnayiOlmadanOlmaz() {
        AuthRepository.logout()
        assertNotNull(AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", false))
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun kayit_sifrelerAyniDegilseOlmaz() {
        AuthRepository.logout()
        assertNotNull(AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim62", true))
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun kayit_basarili_profilOlusur() {
        AuthRepository.logout()
        assertNull(AuthRepository.register("Kübra A.", "kubra.a", "kubra@ornek.com", "gidelim26", "gidelim26", true))
        assertTrue(AuthRepository.isLoggedIn)
        assertEquals("Kübra A.", ProfileRepository.name)
        assertEquals("kubra.a", ProfileRepository.username)
        AuthRepository.logout()
    }

    @Test
    fun google_ileGiris() {
        AuthRepository.logout()
        AuthRepository.loginWithGoogle()
        assertTrue(AuthRepository.isLoggedIn)
        AuthRepository.logout()
    }
}
