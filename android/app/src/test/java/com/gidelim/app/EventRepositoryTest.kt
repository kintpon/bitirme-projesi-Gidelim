package com.gidelim.app

import com.gidelim.app.data.Category
import com.gidelim.app.data.DateFilter
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

// Etkinlik listesi, filtreler, yorumlar, "Gidiyorum" ve ilgi alanları testleri.
class EventRepositoryTest {

    private val today = LocalDate.now()
    private fun dateOf(s: String) = LocalDate.parse(s)

    @Test
    fun tumEtkinlikler_tariheVeSaateGoreSirali() {
        val events = EventRepository.getEvents()
        assertEquals(FakeData.events.size, events.size)
        val keys = events.map { it.date + " " + it.time }
        assertEquals(keys.sorted(), keys)
    }

    @Test
    fun kategoriFiltresi_sadeceSecilenKategoriler() {
        val selected = setOf(Category.KONSER, Category.TIYATRO)
        val events = EventRepository.getEvents(categories = selected)
        assertTrue(events.isNotEmpty())
        assertTrue(events.all { it.category in selected })
    }

    @Test
    fun ucretsizFiltresi_sadeceUcretsizler() {
        val events = EventRepository.getEvents(onlyFree = true)
        assertTrue(events.all { it.price == 0 })
        assertEquals(FakeData.events.count { it.price == 0 }, events.size)
    }

    @Test
    fun buHafta_bugundenPazaraKadar() {
        val sunday = today.with(DayOfWeek.SUNDAY)
        val events = EventRepository.getEvents(dateFilter = DateFilter.THIS_WEEK)
        assertTrue(events.all { !dateOf(it.date).isBefore(today) && !dateOf(it.date).isAfter(sunday) })
        // Bu aralıktaki hiçbir etkinlik dışarıda kalmamalı
        val expected = FakeData.events.count { !dateOf(it.date).isBefore(today) && !dateOf(it.date).isAfter(sunday) }
        assertEquals(expected, events.size)
    }

    @Test
    fun haftaSonu_cumartesiPazar() {
        val sunday = today.with(DayOfWeek.SUNDAY)
        val start = if (today.dayOfWeek >= DayOfWeek.SATURDAY) today else today.with(DayOfWeek.SATURDAY)
        val events = EventRepository.getEvents(dateFilter = DateFilter.WEEKEND)
        assertTrue(events.all { !dateOf(it.date).isBefore(start) && !dateOf(it.date).isAfter(sunday) })
    }

    @Test
    fun buAy_ayniAyVeGecmisDegil() {
        val events = EventRepository.getEvents(dateFilter = DateFilter.THIS_MONTH)
        assertTrue(events.all { dateOf(it.date).month == today.month && !dateOf(it.date).isBefore(today) })
    }

    @Test
    fun filtrelerBirlikte_hepsineUyar() {
        val events = EventRepository.getEvents(
            categories = setOf(Category.SPOR), onlyFree = true, dateFilter = DateFilter.THIS_MONTH
        )
        assertTrue(events.all { it.category == Category.SPOR && it.price == 0 })
    }

    @Test
    fun olmayanEtkinlik_null() {
        assertNull(EventRepository.getEvent(9999))
    }

    @Test
    fun ortalamaPuan_dogruHesaplanir() {
        // Etkinlik 1'in yorumları: 5, 4, 5 → 4,67
        assertEquals(14.0 / 3, EventRepository.getAverageRating(1)!!, 0.001)
        // Etkinlik 4'ün yorumu yok
        assertNull(EventRepository.getAverageRating(4))
    }

    @Test
    fun yorumlar_enYenidenEskiye() {
        val dates = EventRepository.getReviews(1).map { it.date }
        assertEquals(dates.sortedDescending(), dates)
    }

    @Test
    fun gidiyorum_ekleVeCikar() {
        EventRepository.setGoing(2, true)
        assertTrue(EventRepository.isGoing(2))
        assertTrue(EventRepository.getGoingEvents().any { it.id == 2 })
        EventRepository.setGoing(2, true) // iki kez eklemek çift kayıt yapmamalı
        assertEquals(1, EventRepository.getGoingEvents().count { it.id == 2 })
        EventRepository.setGoing(2, false)
        assertFalse(EventRepository.isGoing(2))
    }

    @Test
    fun ilgiAlanlari_ve_senIcinOnerileri() {
        EventRepository.setInterests(setOf(Category.TIYATRO, Category.KONSER))
        assertTrue(EventRepository.hasInterests())
        // Kategori sırası korunur
        assertEquals(listOf(Category.KONSER, Category.TIYATRO), EventRepository.getInterests())
        val recs = EventRepository.getRecommendedEvents()
        assertTrue(recs.size <= 5)
        assertTrue(recs.all { it.category in setOf(Category.TIYATRO, Category.KONSER) })
    }

    // ---- Arama ----

    @Test
    fun arama_buyukKucukHarfFarketmez() {
        val events = EventRepository.getEvents(query = "KADIKÖY")
        assertTrue(events.isNotEmpty())
        assertTrue(events.all { it.district == "Kadıköy" || "kadıköy" in it.title.lowercase() || "kadıköy" in it.venue.lowercase() })
    }

    @Test
    fun arama_mekanAdiylaBulur() {
        assertEquals(listOf(8), EventRepository.getEvents(query = "mavi kulüp").map { it.id })
    }

    @Test
    fun etiketArama_sadeceOEtiket() {
        val events = EventRepository.getEvents(query = "#komedi")
        assertEquals(setOf(2, 7, 11), events.map { it.id }.toSet())
        assertTrue(EventRepository.getEvents(query = "#yokboyleetiket").isEmpty())
    }

    @Test
    fun arama_filtrelerleBirlikte() {
        val events = EventRepository.getEvents(query = "#ücretsiz", categories = setOf(Category.SPOR))
        assertEquals(setOf(3, 10), events.map { it.id }.toSet())
    }

    // ---- Geçmiş etkinlikler, "Katıldın mı?" ve yorumlar ----

    @Test
    fun gecmisEtkinlikler_listedeGorunmez() {
        val ids = EventRepository.getEvents().map { it.id }
        assertFalse(13 in ids || 14 in ids)
        assertNotNull(EventRepository.getEvent(13))
        assertTrue(EventRepository.isPast(EventRepository.getEvent(13)!!))
        assertFalse(EventRepository.getGoingEvents().any { it.id == 13 || it.id == 14 })
    }

    @Test
    fun katilmadim_soruKaybolurYorumYazilamaz() {
        EventRepository.clearUserData() // diğer testlerden bağımsız başla
        EventRepository.setGoing(13, true)
        assertTrue(EventRepository.isPendingAttendance(13))
        EventRepository.answerAttendance(13, false)
        assertFalse(EventRepository.isPendingAttendance(13))
        assertFalse(EventRepository.canReview(13))
        EventRepository.addReview(13, 5, "olmamalı")
        assertFalse(EventRepository.hasReviewed(13))
    }

    @Test
    fun katildim_birKezYorumYazilir() {
        EventRepository.clearUserData()
        EventRepository.setGoing(14, true)
        val before = EventRepository.getReviews(14).size
        EventRepository.answerAttendance(14, true)
        assertTrue(EventRepository.canReview(14))
        assertTrue(EventRepository.getMyReviews().isEmpty())
        EventRepository.addReview(14, 0, "puansız olmaz") // geçersiz puan
        assertFalse(EventRepository.hasReviewed(14))
        EventRepository.addReview(14, 5, "  Harikaydı  ")
        assertTrue(EventRepository.hasReviewed(14))
        assertFalse(EventRepository.canReview(14))
        val reviews = EventRepository.getReviews(14)
        assertEquals(before + 1, reviews.size)
        assertEquals("Harikaydı", reviews.first().text) // en yeni en üstte, boşluklar silinir
        assertEquals((4 + 5) / 2.0, EventRepository.getAverageRating(14)!!, 0.001)
        EventRepository.addReview(14, 1, "ikinci kez") // ikinci yorum eklenmez
        assertEquals(before + 1, EventRepository.getReviews(14).size)
        // Profil > Yorumların
        assertTrue(EventRepository.getMyReviews().any { it.eventId == 14 && it.rating == 5 })
        assertFalse(EventRepository.getMyReviews().any { it.eventId == 13 })
    }

    // ---- Katıldıklarım ve geçmiş etkinlik araması ----

    @Test
    fun katildiklarim_sadeceKatildimDenenler() {
        EventRepository.clearUserData()
        EventRepository.answerAttendance(14, true)
        EventRepository.answerAttendance(13, false)
        val ids = EventRepository.getAttendedEvents().map { it.id }
        assertTrue(14 in ids)
        assertFalse(13 in ids)
        assertEquals(ids.size, EventRepository.attendedCount())
    }

    @Test
    fun arama_gecmisEtkinlikleriDeBulur() {
        assertEquals(listOf(13), EventRepository.searchPastEvents("gün batımı").map { it.id })
        assertTrue(EventRepository.searchPastEvents("").isEmpty())
        // Yaklaşan etkinlik listesine karışmaz
        assertTrue(EventRepository.getEvents(query = "gün batımı").isEmpty())
    }

    @Test
    fun arama_turkceHarfFarkiOnemsiz() {
        assertEquals(EventRepository.getEvents(query = "ücretsiz").map { it.id },
            EventRepository.getEvents(query = "ucretsiz").map { it.id })
        assertTrue(EventRepository.getEvents(query = "ucretsiz").isNotEmpty())
        assertEquals(EventRepository.getEvents(query = "#açıkhava").map { it.id },
            EventRepository.getEvents(query = "#acikhava").map { it.id })
        assertEquals(listOf(4), EventRepository.getEvents(query = "isik ve golge").map { it.id })
    }
}
