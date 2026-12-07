package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.SettingsRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Tanıtım ekranları: bir kez görülünce bir daha çıkmaz, hesap silinince yeniden çıkar.
class IntroTest {

    @Test
    fun tanitimBitince_tekrarGosterilmez() {
        SettingsRepository.resetIntro()
        assertFalse(SettingsRepository.introSeen)
        SettingsRepository.markIntroSeen()
        assertTrue(SettingsRepository.introSeen)
    }

    @Test
    fun hesapSilinince_tanitimYenidenGosterilir() {
        SettingsRepository.markIntroSeen()
        runSync { AuthRepository.login("kubra@ornek.com", "gidelim26") }
        runSync { AuthRepository.deleteAccount() }
        assertFalse(SettingsRepository.introSeen)
    }

    @Test
    fun cikisYapinca_tanitimTekrarCikmaz() {
        SettingsRepository.markIntroSeen()
        runSync { AuthRepository.login("kubra@ornek.com", "gidelim26") }
        runSync { AuthRepository.logout() }
        assertTrue(SettingsRepository.introSeen)
    }
}
