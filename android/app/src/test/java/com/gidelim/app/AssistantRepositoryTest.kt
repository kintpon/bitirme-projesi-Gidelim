package com.gidelim.app

import com.gidelim.app.data.AssistantRepository
import com.gidelim.app.data.Category
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeEventApi
import com.gidelim.app.data.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

// Asistanın telefondaki kurallı cevapları (localReply; sunucudaki model kapalıyken / ulaşılamazken).
class AssistantRepositoryTest {

    // Sunucudaki model kapalı (fallback): bu testler telefondaki yerel cevabı dener
    @Before
    fun setUp() {
        EventRepository.api = FakeEventApi()
    }

    private fun ask(q: String): List<Int> {
        val before = AssistantRepository.messages.size
        runSync { AssistantRepository.send(q) }
        assertEquals(before + 2, AssistantRepository.messages.size) // soru + cevap
        val answer = AssistantRepository.messages.last()
        assertFalse(answer.fromUser)
        assertTrue(answer.eventIds.size <= 3)
        return answer.eventIds
    }

    @Test
    fun bosMesajGonderilmez() {
        val before = AssistantRepository.messages.size
        runSync { AssistantRepository.send("   ") }
        assertEquals(before, AssistantRepository.messages.size)
    }

    @Test
    fun haftaSonu_sadeceHaftaSonuEtkinlikleri() {
        val today = LocalDate.now()
        val sunday = today.with(DayOfWeek.SUNDAY)
        val start = if (today.dayOfWeek >= DayOfWeek.SATURDAY) today else today.with(DayOfWeek.SATURDAY)
        ask("Bu hafta sonu ne var?").forEach { id ->
            val d = LocalDate.parse(EventRepository.getEvent(id)!!.date)
            assertTrue(!d.isBefore(start) && !d.isAfter(sunday))
        }
    }

    @Test
    fun ucretsiz_sadeceUcretsizler() {
        val ids = ask("Ücretsiz etkinlikler")
        assertTrue(ids.isNotEmpty())
        assertTrue(ids.all { EventRepository.getEvent(it)!!.price == 0 })
    }

    @Test
    fun tiyatro_sadeceTiyatrolar() {
        val ids = ask("Tiyatro oyunu önerir misin")
        assertTrue(ids.isNotEmpty())
        assertTrue(ids.all { EventRepository.getEvent(it)!!.category == Category.TIYATRO })
    }

    @Test
    fun bugun_sadeceBugununEtkinlikleri() {
        val today = LocalDate.now().toString()
        assertTrue(ask("Bugün ne yapsam?").all { EventRepository.getEvent(it)!!.date == today })
    }

    @Test
    fun anlasilmayanMesaj_ilgiAlaniOnerisi() {
        EventRepository.setInterests(setOf(Category.SERGI))
        val ids = ask("asdfgh")
        assertTrue(ids.all { EventRepository.getEvent(it)!!.category == Category.SERGI })
    }

    @Test
    fun turkceHarfsizYazilinca_deAnlar() {
        val a = ask("ucretsiz etkinlikler")
        assertTrue(a.isNotEmpty())
        assertTrue(a.all { EventRepository.getEvent(it)!!.price == 0 })
        val today = LocalDate.now().toString()
        assertTrue(ask("bugun ne yapsam").all { EventRepository.getEvent(it)!!.date == today })
        assertTrue(ask("atolye var mi").all { EventRepository.getEvent(it)!!.category == Category.ATOLYE })
    }

    // ---- İngilizce sorular ----

    @Test
    fun ingilizce_ucretsiz() {
        val ids = ask("Free events")
        assertTrue(ids.isNotEmpty())
        assertTrue(ids.all { EventRepository.getEvent(it)!!.price == 0 })
    }

    @Test
    fun ingilizce_tiyatro() {
        val ids = ask("Any theatre plays?")
        assertTrue(ids.isNotEmpty())
        assertTrue(ids.all { EventRepository.getEvent(it)!!.category == Category.TIYATRO })
    }

    @Test
    fun ingilizce_bugun() {
        val today = LocalDate.now().toString()
        assertTrue(ask("What should I do today?").all { EventRepository.getEvent(it)!!.date == today })
    }

    @Test
    fun ingilizce_kelimeIcindeAranmaz() {
        // "start" içindeki "art" sergi sanılmasın
        EventRepository.setInterests(setOf(Category.SPOR))
        val ids = ask("start")
        assertTrue(ids.none { EventRepository.getEvent(it)!!.category == Category.SERGI })
    }

    @Test
    fun cevapUygulamaninDilindeGorunur() {
        runSync { AssistantRepository.send("Ücretsiz etkinlikler") }
        val answer = AssistantRepository.messages.last()
        try {
            SettingsRepository.uiEnglish = false
            assertTrue(answer.shownText.contains("etkinlik buldum"))
            SettingsRepository.uiEnglish = true
            assertTrue(answer.shownText.startsWith("I found"))
            assertTrue(AssistantRepository.messages.first().shownText.startsWith("Hi!"))
        } finally {
            SettingsRepository.uiEnglish = false
        }
    }
}
