package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.Category
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeAuthApi
import com.gidelim.app.data.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Google ile giriş: jeton sunucuya verilir, hesap yoksa sunucu açar.
// Google'dan doğum yılı gelmez; uygulama girişten sonra onu sorar.
class GoogleSignInTest {

    private fun fresh(): FakeAuthApi {
        val api = FakeAuthApi()
        AuthRepository.api = api
        runSync { AuthRepository.logout() }
        return api
    }

    @Test
    fun ilkGoogleGirisi_hesapAcilir_dogumYiliSorulur() {
        fresh()
        try {
            assertNull(runSync { AuthRepository.loginWithGoogle("mehmet.k@gmail.com", "nonce") })
            assertTrue(AuthRepository.isLoggedIn)
            assertEquals("mehmet.k@gmail.com", AuthRepository.email)
            assertEquals("mehmet.k", ProfileRepository.username)
            assertTrue(ProfileRepository.needsBirthDate())
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun tekrarGoogleGirisi_kayitliBilgilerGelir() {
        val api = fresh()
        try {
            assertNull(runSync { AuthRepository.loginWithGoogle("mehmet.k@gmail.com", "n1") })
            assertNull(runSync { ProfileRepository.saveBirthDate(java.time.LocalDate.of(1999, 3, 4)) })
            runSync { AuthRepository.saveInterests(setOf(Category.KONSER), emptyList()) }
            runSync { AuthRepository.logout() }
            AuthRepository.api = api // aynı sunucu
            assertNull(runSync { AuthRepository.loginWithGoogle("mehmet.k@gmail.com", "n2") })
            assertFalse(ProfileRepository.needsBirthDate())
            assertEquals(java.time.LocalDate.of(1999, 3, 4), ProfileRepository.preferences.birthDate)
            assertEquals(listOf(Category.KONSER), EventRepository.getInterests().toList())
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun sunucuJetonuReddederse_hataGosterilir_girisYapilmaz() {
        fresh()
        assertNotNull(runSync { AuthRepository.loginWithGoogle("", "nonce") })
        assertFalse(AuthRepository.isLoggedIn)
    }
}
