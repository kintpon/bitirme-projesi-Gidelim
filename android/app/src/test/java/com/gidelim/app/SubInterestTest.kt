package com.gidelim.app

import com.gidelim.app.data.Category
import com.gidelim.app.data.Event
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeData
import com.gidelim.app.data.FakeEventApi
import com.gidelim.app.data.SubInterest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Alt türler (Spor → Basketbol): etkinlikle eşleşme ve "Senin için"de öne çıkma.
class SubInterestTest {

    private fun event(id: Int) = (FakeData.events + FakeData.pastEvents).first { it.id == id }

    private fun sample(title: String, category: Category, tags: List<String> = emptyList()) =
        Event(999, title, category, "Mekan", "Kadıköy", "2030-01-01", "20:00", 0, "", tags)

    @Test
    fun eslesme_etiketVeAddan() {
        assertTrue(SubInterest.CAZ.matches(event(8)))              // etiket: caz
        assertTrue(SubInterest.BASKETBOL.matches(event(10)))       // ad: "Kampüs Basketbol Turnuvası"
        assertTrue(SubInterest.KOSU.matches(event(3)))             // ad: "Sahil Koşusu" (Türkçe harf, ek)
        assertTrue(SubInterest.FESTIVAL_YEMEK.matches(event(5)))   // etiket: yemek
        assertTrue(SubInterest.TEKNOLOJI.matches(event(12)))       // etiket: teknoloji
        assertTrue(SubInterest.ROCK.matches(sample("Rock Gecesi", Category.KONSER)))
        assertTrue(SubInterest.ESPOR.matches(sample("Turnuva", Category.SPOR, listOf("e-spor"))))
    }

    @Test
    fun eslesme_kategoriFarkliysaYok_kisaKelimeTamOlmali() {
        // Tiyatro oyununda "klasik" etiketi var ama Klasik müzik bir konser türü
        assertFalse(SubInterest.KLASIK.matches(event(2)))
        assertTrue(SubInterest.KOMEDI.matches(event(2)))
        // "pop" kısa: "Popüler Şarkılar" pop sayılmaz, "Pop Gecesi" sayılır
        assertFalse(SubInterest.POP.matches(sample("Popüler Şarkılar", Category.KONSER)))
        assertTrue(SubInterest.POP.matches(sample("Pop Gecesi", Category.KONSER)))
        assertFalse(SubInterest.BASKETBOL.matches(event(3)))
    }

    @Test
    fun herKategorininTuruVar_standupHaric() {
        Category.entries.forEach { c ->
            if (c == Category.STANDUP) assertTrue(SubInterest.of(c).isEmpty())
            else assertTrue(SubInterest.of(c).size >= 4)
        }
        SubInterest.entries.forEach { assertTrue(it.keywords.isNotEmpty()) }
    }

    @Test
    fun kategoriKaldirilinca_turleriDeGider() {
        val before = EventRepository.getInterests()
        try {
            EventRepository.setInterests(listOf(Category.SPOR, Category.KONSER))
            EventRepository.setSubInterests(listOf(SubInterest.BASKETBOL, SubInterest.CAZ, SubInterest.DRAM))
            // Tiyatro seçili değil: Dram kaydedilmez
            assertEquals(listOf(SubInterest.CAZ, SubInterest.BASKETBOL), EventRepository.getSubInterests())
            EventRepository.setInterests(listOf(Category.SPOR))
            assertEquals(listOf(SubInterest.BASKETBOL), EventRepository.getSubInterests())
        } finally {
            EventRepository.setSubInterests(emptyList())
            EventRepository.setInterests(before)
        }
    }

    @Test
    fun seninIcin_turSecilinceSunucununSirasiKorunur() {
        // Alt türe göre öne çıkarma artık sunucuda (recommend_events); telefon sırayı değiştirmiyor.
        val before = EventRepository.getInterests()
        EventRepository.api = FakeEventApi()
        try {
            EventRepository.setInterests(listOf(Category.SPOR))
            EventRepository.setSubInterests(emptyList())
            val plain = runSync { EventRepository.getRecommendedEvents() }.map { it.id }
            assertEquals(3, plain.first()) // sunucunun sırası (tarih)
            EventRepository.setSubInterests(listOf(SubInterest.BASKETBOL))
            val recs = runSync { EventRepository.getRecommendedEvents() }.map { it.id }
            assertEquals(plain, recs)      // telefonda yeniden sıralanmadı
            assertTrue(10 in recs)         // basketbol turnuvası listede
        } finally {
            EventRepository.setSubInterests(emptyList())
            EventRepository.setInterests(before)
        }
    }
}
