package com.gidelim.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.gidelim.app.R
import com.gidelim.app.data.Category
import com.gidelim.app.data.Event

// ŞİMDİLİK: geçici fotoğraflar (res/drawable-nodpi). Her kategoriye birkaç fotoğraf var,
// etkinliğe id'sine göre bunlardan biri sabit olarak düşer (her açılışta aynı fotoğraf).
// Backend gelince her etkinliğin kendi görseli sunucudan gelecek; sadece bu dosya değişecek.
private val PHOTOS: Map<Category, List<Int>> = mapOf(
    Category.KONSER to listOf(R.drawable.konser_1, R.drawable.konser_2, R.drawable.konser_3, R.drawable.konser_4),
    Category.FESTIVAL to listOf(R.drawable.festival_1, R.drawable.festival_2, R.drawable.festival_3, R.drawable.festival_4)
)

// Etkinliğin fotoğrafı; o kategoride fotoğraf yoksa null.
fun eventPhoto(event: Event): Int? {
    val list = PHOTOS[event.category] ?: return null
    return list[event.id % list.size]
}

// Fotoğraf alanı: fotoğraf varsa kırparak doldurur, yoksa renk bandı kalır.
// content: üstüne binecek şeyler (ör. detay sayfasındaki geri butonu).
@Composable
fun EventImage(event: Event, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.secondaryContainer)) {
        eventPhoto(event)?.let {
            Image(
                painter = painterResource(it),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
        content()
    }
}
