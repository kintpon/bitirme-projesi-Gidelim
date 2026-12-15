package com.gidelim.app

import com.gidelim.app.data.AssistantRepository
import com.gidelim.app.data.DateFilter
import com.gidelim.app.data.Event
import com.gidelim.app.data.EventApi
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeEventApi
import com.gidelim.app.data.Review
import com.gidelim.app.data.SearchParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

// Sunucuyla konuşma: arama parametreleri, etkileşim kaydı, internet yokken davranış.
class ServerFlowTest {

    // Sunucuya ne gönderildiğini kaydeden sahte sunucu
    private class RecordingApi(val fake: FakeEventApi = FakeEventApi()) : EventApi by fake {
        var lastParams: SearchParams? = null
        override suspend fun search(params: SearchParams): List<Event> { lastParams = params; return fake.search(params) }
        override suspend fun getEvents(ids: List<Int>) = fake.getEvents(ids)
        override suspend fun recommendations(limit: Int) = fake.recommendations(limit)
        override suspend fun reviews(eventId: Int) = fake.reviews(eventId)
        override suspend fun logInteractions(items: List<Pair<Int, String>>) = fake.logInteractions(items)
    }

    // İnternet yokmuş gibi her çağrıda hata veren sunucu
    private class OfflineApi : EventApi by FakeEventApi() {
        override suspend fun myGoing(): List<Event> = throw java.io.IOException("offline")
        override suspend fun setGoing(eventId: Int, going: Boolean): Unit = throw java.io.IOException("offline")
        override suspend fun pendingAttendance(): List<Event> = throw java.io.IOException("offline")
        override suspend fun myAttended(): List<Event> = throw java.io.IOException("offline")
        override suspend fun myReviews(): List<Review> = throw java.io.IOException("offline")
        override suspend fun search(params: SearchParams): List<Event> = throw java.io.IOException("offline")
        override suspend fun getEvents(ids: List<Int>): List<Event> = throw java.io.IOException("offline")
        override suspend fun recommendations(limit: Int): List<Int> = throw java.io.IOException("offline")
        override suspend fun reviews(eventId: Int): List<Review> = throw java.io.IOException("offline")
        override suspend fun logInteractions(items: List<Pair<Int, String>>) = throw java.io.IOException("offline")
    }

    private fun <T> withApi(api: EventApi, block: () -> T): T {
        val old = EventRepository.api
        EventRepository.api = api
        try { return block() } finally { EventRepository.api = old }
    }

    @Test
    fun internetYokken_gidiyorumDegismez_kayitlarKalir() {
        val online = FakeEventApi()
        withApi(online) {
            preloadFakeEvents()
            EventRepository.clearUserData()
            runSync { EventRepository.setGoing(3, true) }
        }
        withApi(OfflineApi()) {
            val failed = try { runSync { EventRepository.setGoing(3, false) }; false } catch (e: java.io.IOException) { true }
            assertTrue(failed)
            assertTrue(EventRepository.isGoing(3))      // değişmedi
            runSync { EventRepository.refreshMyEventsQuietly() }
            assertTrue(EventRepository.isGoing(3))      // yenileme olmadı, eldeki kaldı
        }
        EventRepository.clearUserData()
    }

    @Test
    fun fiyatOgrenciErisim_sunucuyaGider() {
        val api = RecordingApi()
        withApi(api) {
            searchSync(minPrice = 100, maxPrice = 400, studentDiscount = true, accessible = true)
            val p = api.lastParams!!
            assertEquals(100, p.minPrice)
            assertEquals(400, p.maxPrice)
            assertEquals(true, p.studentOnly)
            assertEquals(true, p.accessibleOnly)
            searchSync() // filtre yokken hiçbiri gönderilmez
            assertEquals(null, api.lastParams!!.minPrice)
            assertEquals(null, api.lastParams!!.maxPrice)
            assertEquals(false, api.lastParams!!.studentOnly)
        }
    }

    @Test
    fun tarihFiltresi_sunucuyaAralikOlarakGider() {
        val api = RecordingApi()
        withApi(api) {
            val day = LocalDate.of(2026, 12, 2) // çarşamba
            assertEquals(day to LocalDate.of(2026, 12, 6), EventRepository.dateRange(DateFilter.THIS_WEEK, day))
            assertEquals(LocalDate.of(2026, 12, 5) to LocalDate.of(2026, 12, 6), EventRepository.dateRange(DateFilter.WEEKEND, day))
            assertEquals(day to LocalDate.of(2026, 12, 31), EventRepository.dateRange(DateFilter.THIS_MONTH, day))
            assertEquals(null to null, EventRepository.dateRange(DateFilter.ALL, day))
            searchSync(dateFilter = DateFilter.CUSTOM, from = day, to = null)
            assertEquals(day, api.lastParams!!.dateFrom)
            assertEquals(day, api.lastParams!!.dateTo) // tek gün: başlangıç = bitiş
        }
    }

    @Test
    fun mesafeFiltresi_konumYoksaGonderilmez_varsaIlceMerkeziGider() {
        val api = RecordingApi()
        withApi(api) {
            com.gidelim.app.data.LocationRepository.clearDistrict()
            searchSync(maxKm = 5.0)
            assertNull(api.lastParams!!.lat)
            assertNull(api.lastParams!!.radiusKm)
            val kadikoy = com.gidelim.app.data.DISTRICTS.first { it.name == "Kadıköy" }
            try {
                com.gidelim.app.data.LocationRepository.chooseDistrict(kadikoy)
                searchSync(maxKm = 5.0)
                assertEquals(kadikoy.lat, api.lastParams!!.lat)
                assertEquals(5.0, api.lastParams!!.radiusKm)
                searchSync() // mesafe seçili değilse konum hiç gönderilmez
                assertNull(api.lastParams!!.lat)
            } finally {
                com.gidelim.app.data.LocationRepository.clearDistrict()
            }
        }
    }

    @Test
    fun aramaMetni_bosluklarSilinir_bossaGonderilmez() {
        val api = RecordingApi()
        withApi(api) {
            searchSync(query = "  caz  ")
            assertEquals("caz", api.lastParams!!.query)
            searchSync(query = "   ")
            assertNull(api.lastParams!!.query)
        }
    }

    @Test
    fun goruntuleme_ayniEtkinlikBirKezGider_topluGonderilir() {
        val api = RecordingApi()
        withApi(api) {
            EventRepository.clearUserData()
            EventRepository.recordView(1)
            EventRepository.recordView(1)
            EventRepository.recordView(2)
            assertTrue(api.fake.loggedInteractions.isEmpty()) // henüz gönderilmedi
            runSync { EventRepository.flushViews() }
            assertEquals(listOf(1 to "VIEW", 2 to "VIEW"), api.fake.loggedInteractions)
            runSync { EventRepository.flushViews() } // yeni yoksa bir şey gitmez
            assertEquals(2, api.fake.loggedInteractions.size)
            runSync { EventRepository.recordClick(3) }
            assertEquals(3 to "CLICK", api.fake.loggedInteractions.last())
        }
    }

    @Test
    fun internetYokken_kayitlarSessizceAtlanir_aramaHataVerir() {
        withApi(OfflineApi()) {
            EventRepository.clearUserData()
            EventRepository.recordView(5)
            runSync { EventRepository.flushViews() }  // hata fırlatmamalı
            runSync { EventRepository.recordClick(5) } // hata fırlatmamalı
            var failed = false
            try { searchSync() } catch (e: java.io.IOException) { failed = true }
            assertTrue(failed) // ana sayfa bunu yakalayıp "Bağlantı yok, tekrar dene" gösterir
        }
    }

    @Test
    fun internetYokken_asistanOzurDiler() {
        withApi(OfflineApi()) {
            runSync { AssistantRepository.send("Bu hafta sonu konser") }
            val answer = AssistantRepository.messages.last()
            assertFalse(answer.fromUser)
            assertTrue(answer.text.contains("sunucuya ulaşamadım"))
            assertFalse(AssistantRepository.thinking)
        }
    }

    @Test
    fun senIcin_sunucununSirasiKorunur_gecmisEtkinlikGelmez() {
        val api = object : EventApi by FakeEventApi() {
            override suspend fun recommendations(limit: Int) = listOf(6, 13, 2) // 13 geçmiş etkinlik
        }
        withApi(api) {
            val recs = runSync { EventRepository.getRecommendedEvents() }
            assertEquals(listOf(6, 2), recs.map { it.id })
        }
    }
}
