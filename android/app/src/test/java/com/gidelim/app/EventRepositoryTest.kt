package com.gidelim.app

import com.gidelim.app.data.Category
import com.gidelim.app.data.DateFilter
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeEventApi
import com.gidelim.app.data.FakeData
import com.gidelim.app.data.PRICE_MAX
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

    init {
        preloadFakeEvents() // sahte etkinlikler sunucudan gelmiş gibi telefonda olsun
    }

    private val today = LocalDate.now()
    private fun dateOf(s: String) = LocalDate.parse(s)

    @Test
    fun tumEtkinlikler_tariheVeSaateGoreSirali() {
        val events = searchSync()
        assertEquals(FakeData.events.size, events.size)
        val keys = events.map { it.date + " " + it.time }
        assertEquals(keys.sorted(), keys)
    }

    @Test
    fun kategoriFiltresi_sadeceSecilenKategoriler() {
        val selected = setOf(Category.KONSER, Category.TIYATRO)
        val events = searchSync(categories = selected)
        assertTrue(events.isNotEmpty())
        assertTrue(events.all { it.category in selected })
    }

    @Test
    fun ucretsizFiltresi_sadeceUcretsizler() {
        val events = searchSync(onlyFree = true)
        assertTrue(events.all { it.price == 0 })
        assertEquals(FakeData.events.count { it.price == 0 }, events.size)
    }

    @Test
    fun buHafta_bugundenPazaraKadar() {
        val sunday = today.with(DayOfWeek.SUNDAY)
        val events = searchSync(dateFilter = DateFilter.THIS_WEEK)
        assertTrue(events.all { !dateOf(it.date).isBefore(today) && !dateOf(it.date).isAfter(sunday) })
        // Bu aralıktaki hiçbir etkinlik dışarıda kalmamalı
        val expected = FakeData.events.count { !dateOf(it.date).isBefore(today) && !dateOf(it.date).isAfter(sunday) }
        assertEquals(expected, events.size)
    }

    @Test
    fun haftaSonu_cumartesiPazar() {
        val sunday = today.with(DayOfWeek.SUNDAY)
        val start = if (today.dayOfWeek >= DayOfWeek.SATURDAY) today else today.with(DayOfWeek.SATURDAY)
        val events = searchSync(dateFilter = DateFilter.WEEKEND)
        assertTrue(events.all { !dateOf(it.date).isBefore(start) && !dateOf(it.date).isAfter(sunday) })
    }

    @Test
    fun buAy_ayniAyVeGecmisDegil() {
        val events = searchSync(dateFilter = DateFilter.THIS_MONTH)
        assertTrue(events.all { dateOf(it.date).month == today.month && !dateOf(it.date).isBefore(today) })
    }

    @Test
    fun filtrelerBirlikte_hepsineUyar() {
        val events = searchSync(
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

    // Kullanıcı kayıtları için temiz bir sahte sunucu (Gidiyorum, Katıldın mı, yorumlar)
    private fun freshServer(): FakeEventApi {
        val fake = FakeEventApi()
        EventRepository.api = fake
        EventRepository.clearUserData()
        preloadFakeEvents()
        return fake
    }

    @Test
    fun gidiyorum_ekleVeCikar_sunucudaKalir() {
        val fake = freshServer()
        runSync { EventRepository.setGoing(2, true) }
        assertTrue(EventRepository.isGoing(2))
        assertTrue(EventRepository.getGoingEvents().any { it.id == 2 })
        runSync { EventRepository.setGoing(2, true) } // iki kez eklemek çift kayıt yapmamalı
        assertEquals(1, EventRepository.getGoingEvents().count { it.id == 2 })
        // Telefondaki kopya silinse de sunucudan geri gelir
        EventRepository.clearUserData()
        runSync { EventRepository.refreshMyEvents() }
        assertTrue(EventRepository.isGoing(2))
        runSync { EventRepository.setGoing(2, false) }
        assertFalse(EventRepository.isGoing(2))
        assertTrue(runSync { fake.myGoing() }.none { it.id == 2 })
    }

    @Test
    fun gidiyorum_gecmisEtkinligeEklenemez() {
        freshServer()
        val failed = try { runSync { EventRepository.setGoing(13, true) }; false } catch (e: IllegalStateException) { true }
        assertTrue(failed)                      // sunucu reddeder, ekran "yapılamadı" der
        assertFalse(EventRepository.isGoing(13)) // telefonda da eklenmez
    }

    @Test
    fun ilgiAlanlari_ve_senIcinOnerileri() {
        EventRepository.setInterests(setOf(Category.TIYATRO, Category.KONSER))
        assertTrue(EventRepository.hasInterests())
        // Kategori sırası korunur
        assertEquals(listOf(Category.KONSER, Category.TIYATRO), EventRepository.getInterests())
        val recs = runSync { EventRepository.getRecommendedEvents() }
        assertTrue(recs.size <= 5)
        assertTrue(recs.all { it.category in setOf(Category.TIYATRO, Category.KONSER) })
    }

    // ---- Arama ----

    @Test
    fun arama_buyukKucukHarfFarketmez() {
        val events = searchSync(query = "KADIKÖY")
        assertTrue(events.isNotEmpty())
        assertTrue(events.all { it.district == "Kadıköy" || "kadıköy" in it.title.lowercase() || "kadıköy" in it.venue.lowercase() })
    }

    @Test
    fun arama_mekanAdiylaBulur() {
        assertEquals(listOf(8), searchSync(query = "mavi kulüp").map { it.id })
    }

    @Test
    fun etiketArama_sadeceOEtiket() {
        val events = searchSync(query = "#komedi")
        assertEquals(setOf(2, 7, 11), events.map { it.id }.toSet())
        assertTrue(searchSync(query = "#yokboyleetiket").isEmpty())
    }

    @Test
    fun arama_filtrelerleBirlikte() {
        val events = searchSync(query = "#ücretsiz", categories = setOf(Category.SPOR))
        assertEquals(setOf(3, 10), events.map { it.id }.toSet())
    }

    // ---- Geçmiş etkinlikler, "Katıldın mı?" ve yorumlar ----

    @Test
    fun gecmisEtkinlikler_listedeGorunmez() {
        val ids = searchSync().map { it.id }
        assertFalse(13 in ids || 14 in ids)
        assertNotNull(EventRepository.getEvent(13))
        assertTrue(EventRepository.isPast(EventRepository.getEvent(13)!!))
        assertFalse(EventRepository.getGoingEvents().any { it.id == 13 || it.id == 14 })
    }

    @Test
    fun katilmadim_soruKaybolurYorumYazilamaz() {
        val fake = freshServer()
        fake.wentTo(13) // zamanında "Gidiyorum" demiş
        runSync { EventRepository.refreshMyEvents() }
        assertTrue(EventRepository.isPendingAttendance(13))
        runSync { EventRepository.answerAttendance(13, false) }
        assertFalse(EventRepository.isPendingAttendance(13))
        assertFalse(EventRepository.canReview(13))
        runSync { EventRepository.addReview(13, 5, "olmamalı") }
        assertFalse(EventRepository.hasReviewed(13))
        // Sunucuda da cevaplandı: yeniden yüklenince soru gelmez
        runSync { EventRepository.refreshMyEvents() }
        assertFalse(EventRepository.isPendingAttendance(13))
    }

    @Test
    fun katildim_birKezYorumYazilir() {
        val fake = freshServer()
        fake.wentTo(14)
        runSync { EventRepository.refreshMyEvents() }
        val before = EventRepository.getReviews(14).size
        runSync { EventRepository.answerAttendance(14, true) }
        assertTrue(EventRepository.canReview(14))
        assertTrue(EventRepository.getMyReviews().isEmpty())
        runSync { EventRepository.addReview(14, 0, "puansız olmaz") } // geçersiz puan
        assertFalse(EventRepository.hasReviewed(14))
        runSync { EventRepository.addReview(14, 5, "  Harikaydı  ") }
        assertTrue(EventRepository.hasReviewed(14))
        assertFalse(EventRepository.canReview(14))
        val reviews = EventRepository.getReviews(14)
        assertEquals(before + 1, reviews.size)
        assertEquals("Harikaydı", reviews.first().text) // en yeni en üstte, boşluklar silinir
        assertEquals((4 + 5) / 2.0, EventRepository.getAverageRating(14)!!, 0.001)
        runSync { EventRepository.addReview(14, 1, "ikinci kez") } // ikinci yorum eklenmez
        assertEquals(before + 1, EventRepository.getReviews(14).size)
        // Profil > Yorumların
        assertTrue(EventRepository.getMyReviews().any { it.eventId == 14 && it.rating == 5 })
        assertFalse(EventRepository.getMyReviews().any { it.eventId == 13 })
    }

    // ---- Katıldıklarım ve geçmiş etkinlik araması ----

    @Test
    fun katildiklarim_sadeceKatildimDenenler() {
        val fake = freshServer()
        fake.wentTo(13); fake.wentTo(14)
        runSync { EventRepository.refreshMyEvents() }
        runSync { EventRepository.answerAttendance(14, true) }
        runSync { EventRepository.answerAttendance(13, false) }
        var ids = EventRepository.getAttendedEvents().map { it.id }
        assertTrue(14 in ids)
        assertFalse(13 in ids)
        assertEquals(ids.size, EventRepository.attendedCount())
        // Başka telefondan girince de sunucudan aynısı gelir
        EventRepository.clearUserData()
        runSync { EventRepository.refreshMyEvents() }
        ids = EventRepository.getAttendedEvents().map { it.id }
        assertEquals(listOf(14), ids)
    }

    @Test
    fun arama_gecmisEtkinlikleriDeBulur() {
        assertEquals(listOf(13), runSync { EventRepository.searchPastEvents("gün batımı") }.map { it.id })
        assertTrue(runSync { EventRepository.searchPastEvents("") }.isEmpty())
        // Yaklaşan etkinlik listesine karışmaz
        assertTrue(searchSync(query = "gün batımı").isEmpty())
    }

    @Test
    fun arama_turkceHarfFarkiOnemsiz() {
        assertEquals(searchSync(query = "ücretsiz").map { it.id },
            searchSync(query = "ucretsiz").map { it.id })
        assertTrue(searchSync(query = "ucretsiz").isNotEmpty())
        assertEquals(searchSync(query = "#açıkhava").map { it.id },
            searchSync(query = "#acikhava").map { it.id })
        assertEquals(listOf(4), searchSync(query = "isik ve golge").map { it.id })
    }

    @Test
    fun yorumDuzenleme_puanVeMetinDegisir_yeniYorumEklenmez() {
        val fake = freshServer()
        fake.wentTo(14)
        runSync { EventRepository.refreshMyEvents() }
        runSync { EventRepository.answerAttendance(14, true) }
        runSync { EventRepository.addReview(14, 2, "fena değil") }
        val count = EventRepository.getReviews(14).size
        runSync { EventRepository.updateReview(14, 5, "  Tekrar düşündüm, harikaydı  ") }
        val mine = EventRepository.getMyReview(14)!!
        assertEquals(5, mine.rating)
        assertEquals("Tekrar düşündüm, harikaydı", mine.text)
        assertEquals(count, EventRepository.getReviews(14).size)        // yorum sayısı aynı
        assertEquals((4 + 5) / 2.0, EventRepository.getAverageRating(14)!!, 0.001) // ortalama güncellendi
        runSync { EventRepository.updateReview(14, 0, "geçersiz") }     // geçersiz puan değiştirmez
        assertEquals(5, EventRepository.getMyReview(14)!!.rating)
        runSync { EventRepository.updateReview(13, 4, "yorumu yok") }   // yorum yoksa bir şey olmaz
        assertNull(EventRepository.getMyReview(13))
    }

    @Test
    fun yorumSilme_sonraYenidenYazilabilir() {
        val fake = freshServer()
        fake.wentTo(14)
        runSync { EventRepository.refreshMyEvents() }
        runSync { EventRepository.answerAttendance(14, true) }
        val before = EventRepository.getReviews(14).size
        runSync { EventRepository.addReview(14, 1, "silinecek") }
        runSync { EventRepository.deleteReview(14) }
        assertNull(EventRepository.getMyReview(14))
        assertEquals(before, EventRepository.getReviews(14).size)
        assertEquals(4.0, EventRepository.getAverageRating(14)!!, 0.001) // sadece örnek yorum kaldı
        assertTrue(EventRepository.canReview(14))                         // yeniden yazabilir
        assertFalse(EventRepository.getMyReviews().any { it.eventId == 14 })
    }

    // ---- Tarih seç (tek gün / aralık) ----

    @Test
    fun tarihSec_tekGun_sadeceOGunkuEtkinlikler() {
        val day = dateOf(FakeData.events.first().date)
        val events = searchSync(dateFilter = DateFilter.CUSTOM, from = day, to = day)
        assertTrue(events.isNotEmpty())
        assertTrue(events.all { dateOf(it.date) == day })
    }

    @Test
    fun tarihSec_aralik_uclarDahil() {
        val from = today
        val to = today.plusDays(7)
        val events = searchSync(dateFilter = DateFilter.CUSTOM, from = from, to = to)
        val expected = FakeData.events.count { val d = dateOf(it.date); !d.isBefore(from) && !d.isAfter(to) }
        assertEquals(expected, events.size)
    }

    @Test
    fun tarihSec_tarihYoksaHicbirSeyGostermez() {
        assertTrue(searchSync(dateFilter = DateFilter.CUSTOM).isEmpty())
    }

    // ---- Fiyat aralığı ----

    @Test
    fun fiyatAraligi_sinirlarDahil() {
        val events = searchSync(minPrice = 100, maxPrice = 400)
        val expected = FakeData.events.count { it.price in 100..400 }
        assertEquals(expected, events.size)
        assertTrue(events.all { it.price in 100..400 })
    }

    @Test
    fun fiyatAraligi_ustSinirYoksaPahalilarDaGelir() {
        val events = searchSync(minPrice = 0, maxPrice = null)
        assertEquals(FakeData.events.size, events.size)
        assertTrue(PRICE_MAX > 0)
    }
}
