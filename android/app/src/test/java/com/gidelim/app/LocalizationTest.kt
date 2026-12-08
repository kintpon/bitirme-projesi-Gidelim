package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.Category
import com.gidelim.app.data.DateFilter
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.LocationRepository
import com.gidelim.app.data.ME
import com.gidelim.app.data.SettingsRepository
import com.gidelim.app.ui.screens.oneDecimal
import com.gidelim.app.ui.screens.upper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Veri katmanındaki yazılar uygulamanın diline göre değişiyor mu (kategori adları, hata mesajları...)
class LocalizationTest {

    private fun inEnglish(block: () -> Unit) {
        try {
            SettingsRepository.uiEnglish = true
            block()
        } finally {
            SettingsRepository.uiEnglish = false
        }
    }

    @Test
    fun turkceVarsayilan() {
        assertEquals("Sergi", Category.SERGI.label)
        assertEquals("Bu hafta sonu", DateFilter.WEEKEND.label)
        assertEquals("Sen", GroupRepository.nameOf(ME))
        assertEquals("E-posta gerekli.", AuthRepository.validateEmail(""))
    }

    @Test
    fun ingilizceYazilar() = inEnglish {
        assertEquals("Exhibition", Category.SERGI.label)
        assertEquals("This weekend", DateFilter.WEEKEND.label)
        assertEquals("You", GroupRepository.nameOf(ME))
        assertEquals("Email is required.", AuthRepository.validateEmail(""))
        assertEquals("2.3 km", LocationRepository.distanceText(2.34))
        assertEquals("4.7", oneDecimal(4.66))
        assertEquals("EXHIBITION", upper(Category.SERGI.label)) // Türkçe büyük harf olsaydı "EXHİBİTİON"
    }

    @Test
    fun ingilizcedeDeTurkceKategoriyleArama() = inEnglish {
        val tr = searchSync(query = "konser")
        val en = searchSync(query = "concert")
        assertTrue(tr.isNotEmpty())
        assertEquals(tr.map { it.id }, en.map { it.id })
    }
}
