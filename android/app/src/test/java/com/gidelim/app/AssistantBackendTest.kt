package com.gidelim.app

import com.gidelim.app.data.AssistantAnswer
import com.gidelim.app.data.AssistantRepository
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeEventApi
import com.gidelim.app.data.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// Asistanın sunucudaki "assistant" fonksiyonuna bağlanması:
// model cevap verirse (llm) onun metni ve etkinlikleri; yedek (fallback) ya da hata olursa telefondaki yerel cevap.
class AssistantBackendTest {

    private lateinit var server: FakeEventApi

    @Before
    fun setUp() {
        server = FakeEventApi()
        EventRepository.api = server
    }

    private fun lastAnswer() = AssistantRepository.messages.last().also { assertFalse(it.fromUser) }

    @Test
    fun llmCevabi_metinVeEtkinlikSirasiKorunur() {
        server.assistantAnswer = AssistantAnswer("Hafta sonu için şunları seçtim:", listOf(8, 3, 5), "llm")
        runSync { AssistantRepository.send("hafta sonu ne yapsam") }
        val answer = lastAnswer()
        assertEquals("Hafta sonu için şunları seçtim:", answer.text)
        assertEquals(listOf(8, 3, 5), answer.eventIds)              // sunucunun sırası
        assertTrue(answer.eventIds.all { EventRepository.getEvent(it) != null }) // kartlar için yüklendi
        assertNull(answer.textEn)                                    // mesajın dilinde, çevrilmez
    }

    @Test
    fun llmCevabi_uygulamaDiliDegisinceCevrilmez() {
        server.assistantAnswer = AssistantAnswer("Bunlara bakabilirsin.", listOf(1), "llm")
        runSync { AssistantRepository.send("bir şey öner") }
        val before = SettingsRepository.uiEnglish
        try {
            SettingsRepository.uiEnglish = true
            assertEquals("Bunlara bakabilirsin.", lastAnswer().shownText)
        } finally {
            SettingsRepository.uiEnglish = before
        }
    }

    @Test
    fun llmCevabi_bulunamayanEtkinlikAtlanir_enFazla3() {
        server.assistantAnswer = AssistantAnswer("Öneriler:", listOf(9999, 2, 1, 4, 6), "llm")
        runSync { AssistantRepository.send("öner") }
        assertEquals(listOf(2, 1), lastAnswer().eventIds) // ilk 3 id'den var olanlar, sırasıyla
    }

    @Test
    fun fallback_yerelCevapKullanilir() {
        server.assistantAnswer = AssistantAnswer("SUNUCU YEDEĞİ", listOf(1), "fallback")
        runSync { AssistantRepository.send("Ücretsiz etkinlikler") }
        val answer = lastAnswer()
        assertFalse(answer.text == "SUNUCU YEDEĞİ")
        assertTrue(answer.eventIds.isNotEmpty())
        assertTrue(answer.eventIds.all { EventRepository.getEvent(it)!!.price == 0 }) // yerel kural: ücretsiz
        assertTrue(answer.textEn != null) // yerel cevap iki dilli
    }

    @Test
    fun bosLlmCevabi_yerelCevapKullanilir() {
        server.assistantAnswer = AssistantAnswer("   ", listOf(1), "llm")
        runSync { AssistantRepository.send("Ücretsiz etkinlikler") }
        assertTrue(lastAnswer().eventIds.all { EventRepository.getEvent(it)!!.price == 0 })
    }

    @Test
    fun agHatasi_yerelCevapKullanilir_hataGosterilmez() {
        server.assistantError = java.io.IOException("timeout")
        runSync { AssistantRepository.send("Tiyatro oyunu önerir misin") }
        val answer = lastAnswer()
        assertTrue(answer.eventIds.isNotEmpty())
        assertFalse(answer.text.contains("ulaşamadım"))
        assertFalse(AssistantRepository.thinking)
    }

    @Test
    fun gecmis_enFazla10Mesaj_rolVeMetinle() {
        repeat(7) { runSync { AssistantRepository.send("mesaj $it") } } // en az 14 mesaj birikir
        runSync { AssistantRepository.send("son soru") }
        val history = server.lastAssistantHistory!!
        assertEquals(10, history.size)
        // Geçmiş, yeni mesajdan önceki son 10 mesaj; son eleman asistanın önceki cevabı
        val shownBefore = AssistantRepository.messages.dropLast(2).takeLast(10)
        assertEquals(shownBefore.map { if (it.fromUser) "user" else "assistant" }, history.map { it.role })
        assertEquals(shownBefore.map { it.shownText }, history.map { it.text })
        assertEquals("assistant", history.last().role)
        assertTrue(history.none { it.text == "son soru" }) // yeni mesaj ayrıca "message" olarak gider
    }
}
