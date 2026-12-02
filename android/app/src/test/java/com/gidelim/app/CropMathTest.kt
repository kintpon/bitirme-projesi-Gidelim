package com.gidelim.app

import com.gidelim.app.ui.screens.CropMath
import com.gidelim.app.ui.screens.CropRect
import org.junit.Assert.assertEquals
import org.junit.Test

// Kırpma hesabı: ekrandaki yakınlaştırma/kaydırma fotoğrafın doğru kısmını kesiyor mu?
// Örnek: 2000x1000 yatay fotoğraf, 500 px'lik kare kırpma alanı.
class CropMathTest {

    @Test
    fun yakinlastirmaYok_ortadakiKare() {
        assertEquals(CropRect(500, 0, 1000), CropMath.cropRect(2000, 1000, 500f, 1f, 0f, 0f))
    }

    @Test
    fun ikiKatYakinlastirma_ortadakiKucukKare() {
        assertEquals(CropRect(750, 250, 500), CropMath.cropRect(2000, 1000, 500f, 2f, 0f, 0f))
    }

    @Test
    fun kaydirmaSiniri_fotografDisinaCikilmaz() {
        val (x, y) = CropMath.clampOffset(99999f, -99999f, 2000, 1000, 500f, 1f)
        assertEquals(250f, x, 0.001f)
        assertEquals(0f, y, 0.001f) // dikeyde yer yok
        assertEquals(CropRect(0, 0, 1000), CropMath.cropRect(2000, 1000, 500f, 1f, x, y))
    }

    @Test
    fun saga_kaydirma_soldakiKismiGosterir() {
        // Ekranda fotoğraf yarı boyutunda çiziliyor: 100 px sağa kaydırmak,
        // kırpılan kareyi fotoğrafta 200 px sola kaydırır (500 → 300)
        assertEquals(CropRect(300, 0, 1000), CropMath.cropRect(2000, 1000, 500f, 1f, 100f, 0f))
    }

    @Test
    fun dikeyFotograf() {
        assertEquals(CropRect(0, 500, 1000), CropMath.cropRect(1000, 2000, 500f, 1f, 0f, 0f))
    }
}
