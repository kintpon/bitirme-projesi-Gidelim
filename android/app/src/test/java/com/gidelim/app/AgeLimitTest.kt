package com.gidelim.app

import com.gidelim.app.data.FakeData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Yaş sınırı (age_limit): sunucudan modele taşınır, "18+" etiketi buna göre gösterilir.
// 18 yaş altına 18+ etkinlikleri hiç göstermemek sunucunun işi (search_events / recommend_events).
class AgeLimitTest {

    @Test
    fun yasSiniri_etkinligeTasinir() {
        assertEquals(18, eventSync(7)?.ageLimit)  // Stand-up
        assertEquals(18, eventSync(8)?.ageLimit)  // Caz Pazartesileri
        assertEquals(16, eventSync(11)?.ageLimit)
        assertNull(eventSync(1)?.ageLimit)        // sınırı olmayan
    }

    @Test
    fun sahteVeride_birkacYasSinirliEtkinlikVar() {
        assertEquals(setOf(7, 8, 11), FakeData.events.filter { it.ageLimit != null }.map { it.id }.toSet())
    }

    @Test
    fun aramada_yasSiniriKaybolmaz() {
        val limited = searchSync().filter { it.id in setOf(7, 8, 11) }
        assertTrue(limited.isNotEmpty())
        limited.forEach { e -> assertEquals(FakeData.events.first { it.id == e.id }.ageLimit, e.ageLimit) }
    }
}
