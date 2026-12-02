package com.gidelim.app.ui.screens

import kotlin.math.roundToInt

// Kırpma ekranının hesapları: ekrandaki yakınlaştırma/kaydırmayı fotoğrafın piksellerine çevirir.
// Android'e bağlı değil, bu yüzden testle kontrol edilebiliyor (CropMathTest).
//
// view: ekrandaki kare kırpma alanının kenarı (px)
// w, h: fotoğrafın genişliği ve yüksekliği (px)
// zoom: 1 = fotoğrafın kısa kenarı kareyi tam doldurur; en fazla MAX_ZOOM
// offsetX, offsetY: fotoğrafın ortadan ne kadar kaydırıldığı (ekran px)
object CropMath {

    const val MAX_ZOOM = 5f

    // Fotoğraf ekranda kaç katına çizilir
    fun scale(w: Int, h: Int, view: Float, zoom: Float): Float = view / minOf(w, h) * zoom

    // Kaydırma sınırı: fotoğraf kareden dışarı taşamaz, kenarda boşluk kalmaz
    fun clampOffset(x: Float, y: Float, w: Int, h: Int, view: Float, zoom: Float): Pair<Float, Float> {
        val s = scale(w, h, view, zoom)
        val maxX = (w * s - view) / 2
        val maxY = (h * s - view) / 2
        return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
    }

    // Fotoğrafın ekrandaki sol üst köşesi
    fun topLeft(w: Int, h: Int, view: Float, zoom: Float, offsetX: Float, offsetY: Float): Pair<Float, Float> {
        val s = scale(w, h, view, zoom)
        return ((view - w * s) / 2 + offsetX) to ((view - h * s) / 2 + offsetY)
    }

    // Karenin içinde kalan kısım, fotoğrafın pikselleri cinsinden
    fun cropRect(w: Int, h: Int, view: Float, zoom: Float, offsetX: Float, offsetY: Float): CropRect {
        val s = scale(w, h, view, zoom)
        val (x, y) = topLeft(w, h, view, zoom, offsetX, offsetY)
        val size = (view / s).roundToInt().coerceIn(1, minOf(w, h))
        val left = (-x / s).roundToInt().coerceIn(0, w - size)
        val top = (-y / s).roundToInt().coerceIn(0, h - size)
        return CropRect(left, top, size)
    }
}

data class CropRect(val left: Int, val top: Int, val size: Int)
