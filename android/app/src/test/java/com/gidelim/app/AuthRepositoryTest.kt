package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Giriş / kayıt kuralları (sahte sunucuyla: FakeAuthApi).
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
        runSync { AuthRepository.logout() }
        assertNotNull(runSync { AuthRepository.login("yanlis", "gidelim26") })
        assertNotNull(runSync { AuthRepository.login("kubra@ornek.com", "") })
        assertFalse(AuthRepository.isLoggedIn)
        assertNull(runSync { AuthRepository.login(" kubra@ornek.com ", "herhangi") })
        assertTrue(AuthRepository.isLoggedIn)
        assertEquals("kubra@ornek.com", AuthRepository.email)
        runSync { AuthRepository.logout() }
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun kayit_kvkkOnayiOlmadanOlmaz() {
        runSync { AuthRepository.logout() }
        assertNotNull(runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", false, 2000) })
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun kayit_sifrelerAyniDegilseOlmaz() {
        runSync { AuthRepository.logout() }
        assertNotNull(runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim62", true, 2000) })
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun kayit_basarili_profilOlusur() {
        runSync { AuthRepository.logout() }
        assertNull(runSync { AuthRepository.register("Kübra A.", "kubra.a", "kubra@ornek.com", "gidelim26", "gidelim26", true, 2000) })
        assertTrue(AuthRepository.isLoggedIn)
        assertEquals("Kübra A.", ProfileRepository.name)
        assertEquals("kubra.a", ProfileRepository.username)
        runSync { AuthRepository.logout() }
    }

    @Test
    fun google_ileGiris_henuzHazirDegil() {
        runSync { AuthRepository.logout() }
        val message = AuthRepository.loginWithGoogle()
        assertTrue(message.isNotBlank())
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun kayit_alinmisKullaniciAdiylaOlmaz() {
        runSync { AuthRepository.logout() }
        val error = runSync { AuthRepository.register("Ali", "alinmis", "ali@ornek.com", "gidelim26", "gidelim26", true, 2000) }
        assertEquals("Bu kullanıcı adı alınmış.", error)
        assertFalse(AuthRepository.isLoggedIn)
    }

    @Test
    fun cikisYapinca_profilTelefondanSilinir() {
        runSync { AuthRepository.register("Kübra A.", "kubra.a", "kubra@ornek.com", "gidelim26", "gidelim26", true, 2000) }
        runSync { AuthRepository.logout() }
        assertEquals("ornekkullanici", ProfileRepository.username)
        assertEquals("", AuthRepository.email)
    }
}
