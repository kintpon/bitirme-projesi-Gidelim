package com.gidelim.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import kotlinx.coroutines.launch

// Bir tanıtım sayfası: üstte üst üste duran 3 fotoğraf kartı, öndeki kartın üstünde küçük bir etiket.
// ŞİMDİLİK: fotoğraflar geçici (res/drawable-nodpi), gerçek görseller gelince sadece buradaki listeler değişir.
private class IntroPage(
    val photos: List<Int>,      // arka-sol, arka-sağ, ön
    val badge: Int,             // öndeki kartın üstündeki etiket (yazı kaynağı)
    val badgeStar: Boolean,     // etiketin başında yıldız olsun mu
    val title: Int,
    val text: Int
)

private val PAGES = listOf(
    IntroPage(
        photos = listOf(R.drawable.festival_2, R.drawable.konser_4, R.drawable.konser_1),
        badge = R.string.intro1_badge,
        badgeStar = false,
        title = R.string.intro1_title,
        text = R.string.intro1_text
    ),
    IntroPage(
        photos = listOf(R.drawable.konser_2, R.drawable.festival_3, R.drawable.festival_1),
        badge = R.string.intro2_badge,
        badgeStar = false,
        title = R.string.intro2_title,
        text = R.string.intro2_text
    ),
    IntroPage(
        photos = listOf(R.drawable.festival_4, R.drawable.konser_3, R.drawable.festival_2),
        badge = R.string.intro3_badge,
        badgeStar = true,
        title = R.string.intro3_title,
        text = R.string.intro3_text
    )
)

// İlk açılışta, girişten önce görünen 3 sayfalık tanıtım. Kaydırarak ya da "İleri" ile geçilir.
// "Atla" ya da son sayfadaki "Başla" onFinish'i çağırır (giriş ekranına geçilir, bir daha görünmez).
@Composable
fun OnboardingScreen(onFinish: () -> Unit, modifier: Modifier = Modifier) {
    val pagerState = rememberPagerState(pageCount = { PAGES.size })
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == PAGES.lastIndex
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Atla (son sayfada gerek yok, yerini koruyalım ki sayfa zıplamasın)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (!isLast) TextButton(onClick = onFinish) { Text(stringResource(R.string.intro_skip)) }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { index ->
            IntroPageContent(PAGES[index])
        }

        // Alt kısım: sayfa noktaları + İleri / Başla
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                PAGES.indices.forEach { i -> PageDot(selected = i == pagerState.currentPage) }
            }
            Button(onClick = {
                if (isLast) onFinish()
                else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            }) {
                Text(if (isLast) stringResource(R.string.intro_start) else stringResource(R.string.intro_next))
            }
        }
    }
}

@Composable
private fun IntroPageContent(page: IntroPage) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PhotoStack(page, modifier = Modifier.weight(1f).fillMaxWidth())
        Spacer(Modifier.height(32.dp))
        Text(
            text = stringResource(page.title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(page.text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
    }
}

// Üç fotoğraf kartı: ikisi arkada hafif yana yatık, biri önde düz.
@Composable
private fun PhotoStack(page: IntroPage, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        PhotoCard(page.photos[0], rotation = -9f, offsetX = -52, scale = 0.86f)
        PhotoCard(page.photos[1], rotation = 9f, offsetX = 52, scale = 0.86f)
        Box {
            PhotoCard(page.photos[2], rotation = 0f, offsetX = 0, scale = 1f)
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (page.badgeStar) {
                        Icon(
                            painter = painterResource(R.drawable.ic_star),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = stringResource(page.badge),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoCard(photo: Int, rotation: Float, offsetX: Int, scale: Float) {
    val shape = RoundedCornerShape(24.dp)
    Image(
        painter = painterResource(photo),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .offset(x = offsetX.dp)
            .graphicsLayer {
                rotationZ = rotation
                scaleX = scale
                scaleY = scale
            }
            .size(width = 200.dp, height = 260.dp)
            .shadow(12.dp, shape)
            .clip(shape)
    )
}

// Sayfa noktası: seçili olan uzun çubuk, diğerleri küçük nokta.
@Composable
private fun PageDot(selected: Boolean) {
    val width by animateDpAsState(if (selected) 24.dp else 8.dp, label = "dot")
    Box(
        modifier = Modifier
            .height(8.dp)
            .width(width)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant
            )
    )
}
