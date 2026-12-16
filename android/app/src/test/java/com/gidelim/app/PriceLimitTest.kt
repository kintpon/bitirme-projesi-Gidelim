package com.gidelim.app

import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.Category
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FakeAuthApi
import com.gidelim.app.data.PRICE_MAX
import com.gidelim.app.data.PRICE_STEP
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.UserPreferences
import com.gidelim.app.data.priceLimitOrNull
import com.gidelim.app.ui.screens.priceRangeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Bütçe / fiyat kaydırıcısı 0–5000 TL; en üst uç "Sınırsız" demek ve sunucuya null gider.
class PriceLimitTest {

    @Test
    fun ustSinir5000_adim100() {
        assertEquals(5000, PRICE_MAX)
        assertEquals(100, PRICE_STEP)
        assertEquals(0, PRICE_MAX % PRICE_STEP)
    }

    @Test
    fun enUstUc_sinirsizYazilir() {
        assertTrue(priceRangeText(0, PRICE_MAX).endsWith("Sınırsız") || priceRangeText(0, PRICE_MAX).endsWith("No limit"))
        assertTrue(priceRangeText(100, 2500).endsWith("2500 ₺"))
    }

    @Test
    fun butceSinirsiz_nullOlarakKaydedilir() {
        val api = FakeAuthApi()
        AuthRepository.api = api
        runSync { AuthRepository.logout() }
        assertNull(runSync { AuthRepository.register("Kübra A.", "kubra", "kubra@ornek.com", "gidelim26", "gidelim26", true, java.time.LocalDate.of(2000, 1, 1)) })
        EventRepository.setInterests(setOf(Category.KONSER))
        try {
            // Tercihler ekranı: kaydırıcı en sağdaysa budgetMax = null gönderir (PreferencesScreen)
            assertNull(priceLimitOrNull(PRICE_MAX))
            assertEquals(4900, priceLimitOrNull(4900))
            val prefs = UserPreferences(budgetMin = 200, budgetMax = priceLimitOrNull(PRICE_MAX))
            assertNull(runSync { ProfileRepository.savePreferences(prefs) })
            assertNull(runSync { api.loadProfile() }!!.preferences.budgetMax)
            assertEquals(200, runSync { api.loadProfile() }!!.preferences.budgetMin)
        } finally {
            runSync { AuthRepository.logout() }
        }
    }

    @Test
    fun aramada_sinirsiz_ustSinirsizArar() {
        // Arama: maxPrice = null → pahalı etkinlikler de gelir; 5000'in altı bir değer süzer
        val all = searchSync(maxPrice = null)
        val cheap = searchSync(maxPrice = 100)
        assertTrue(all.size >= cheap.size)
        assertTrue(cheap.all { it.price <= 100 })
        assertEquals(searchSync().size, all.size)
    }
}
