package com.gidelim.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.Review
import java.util.Locale
import kotlin.math.roundToInt

// Etkinlik detay ekranı: üstte görsel alanı ve geri butonu, altta bilgiler,
// en altta sabit "Gidiyorum" butonu.
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EventDetailScreen(
    eventId: Int,
    onBack: () -> Unit,
    onTagClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val event = EventRepository.getEvent(eventId)
    if (event == null) {
        Column(modifier = modifier.padding(16.dp)) {
            TextButton(onClick = onBack) { Text("← Geri") }
            Text("Etkinlik bulunamadı.")
        }
        return
    }

    // "Gidiyorum" bilgisi EventRepository'de tutuluyor.
    val going = EventRepository.isGoing(event.id)
    var showGroupPicker by remember { mutableStateOf(false) }
    var proposedTo by remember { mutableStateOf<String?>(null) } // "Kampüs Ekibi grubuna önerildi" mesajı için
    var showReview by remember { mutableStateOf(false) }
    val isPast = EventRepository.isPast(event)
    val colors = MaterialTheme.colorScheme

    Column(modifier = modifier.fillMaxSize()) {
        // Kaydırılabilen kısım
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            // Etkinlik fotoğrafı + geri butonu
            EventImage(
                event = event,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .padding(16.dp)
                        .size(44.dp)
                        .background(colors.background, CircleShape)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Geri",
                        tint = colors.onBackground
                    )
                }
            }

            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = event.category.label.uppercase(Locale.forLanguageTag("tr")),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.tertiary
                )
                Text(text = event.title, style = MaterialTheme.typography.headlineSmall)

                // Ortalama puan: 5 yıldızlık sıra + 4,7 · 3 yorum
                val reviews = EventRepository.getReviews(event.id)
                val average = EventRepository.getAverageRating(event.id)
                if (average != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StarRow(rating = average, starSize = 20.dp)
                        Text(
                            text = " " + String.format(Locale.forLanguageTag("tr"), "%.1f", average),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = " · ${reviews.size} yorum",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                // Etiketler: #açıkhava #ücretsiz ...
                if (event.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        event.tags.forEach { tag ->
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurface,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onTagClick(tag) } // o etiketteki etkinlikleri ara
                                    .border(1.dp, colors.outline, RoundedCornerShape(50))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InfoRow("Yer", "${event.venue}, ${event.district}")
                        InfoRow("Tarih", "${longDate(event.date)} · ${event.time}")
                        InfoRow("Fiyat", priceText(event.price))
                    }
                }

                Text(event.description, style = MaterialTheme.typography.bodyLarge)

                // Yorumlar
                Text(
                    text = "Yorumlar",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (reviews.isEmpty()) {
                    Text(
                        text = "Henüz yorum yok. Etkinliğe katılanlar burada yorum yapabilecek.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    reviews.forEach { review -> ReviewItem(review) }
                }
            }
        }

        // Geçmiş etkinlik: Gidiyorum/Gruba öner yerine "Katıldın mı?" ya da yorum yazma
        if (isPast) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    EventRepository.isPendingAttendance(event.id) -> {
                        Text("Bu etkinliğe katıldın mı?", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    EventRepository.answerAttendance(event.id, true)
                                    showReview = true
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Katıldım") }
                            OutlinedButton(
                                onClick = { EventRepository.answerAttendance(event.id, false) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Katılmadım", color = colors.onSurface) }
                        }
                    }
                    EventRepository.canReview(event.id) -> Button(
                        onClick = { showReview = true },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Yorum yaz") }
                    EventRepository.hasReviewed(event.id) -> Text(
                        text = "Yorumun eklendi, teşekkürler.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.tertiary
                    )
                    else -> Text(
                        text = "Bu etkinlik sona erdi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        } else {
            // Sabit alt kısım: (öneri onayı) + Gidiyorum + Gruba öner
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                proposedTo?.let {
                    Text(
                        text = "$it grubuna önerildi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.tertiary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (going) {
                        OutlinedButton(
                            onClick = { EventRepository.setGoing(event.id, false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Gidiyorsun", color = colors.onSurface)
                        }
                    } else {
                        Button(
                            onClick = { EventRepository.setGoing(event.id, true) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Gidiyorum")
                        }
                    }
                    OutlinedButton(
                        onClick = { showGroupPicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Gruba öner", color = colors.onSurface)
                    }
                }
            }
        }
    }

    // Yorum paneli
    if (showReview) {
        ReviewSheet(event = event, onDismiss = { showReview = false })
    }

    // Grup seçme paneli
    if (showGroupPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showGroupPicker = false }, sheetState = sheetState) {
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Hangi gruba önermek istersin?", style = MaterialTheme.typography.titleMedium)
                if (GroupRepository.myGroups().isEmpty()) {
                    Text(
                        text = "Henüz grubun yok. Gruplar sekmesinden yeni grup kurabilirsin.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                GroupRepository.myGroups().forEach { group ->
                    val already = GroupRepository.plansFor(group.id).any { it.eventId == event.id }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !already) {
                                GroupRepository.proposeEvent(group.id, event.id)
                                proposedTo = group.name
                                showGroupPicker = false
                            }
                            .padding(vertical = 12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(group.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${group.memberIds.size} kişi",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        if (already) {
                            Text(
                                text = "Zaten önerildi",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// Bilgi kutusundaki tek satır: soluk etiket + kalın değer.
@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(56.dp)
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

// Tek bir yorum: baş harf dairesi, isim, yıldızlar, tarih ve metin.
@Composable
private fun ReviewItem(review: Review) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(colors.secondaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = review.author.take(1),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSecondaryContainer
                    )
                }
                Column(modifier = Modifier
                    .padding(start = 10.dp)
                    .weight(1f)) {
                    Text(review.author, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    StarRow(rating = review.rating.toDouble(), starSize = 14.dp)
                }
                Text(
                    text = shortDate(review.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Text(review.text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// 5 yıldızlık sıra. Puan en yakın yarıma yuvarlanır: 4,7 → 4,5 → 4 dolu + 1 yarım yıldız.
// Profil ekranındaki "Yorumların" bölümü de kullanıyor.
@Composable
fun StarRow(rating: Double, starSize: Dp) {
    val rounded = (rating * 2).roundToInt() / 2.0
    Row {
        for (i in 1..5) {
            val icon = when {
                rounded >= i -> R.drawable.ic_star
                rounded >= i - 0.5 -> R.drawable.ic_star_half
                else -> R.drawable.ic_star_border
            }
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(starSize)
            )
        }
    }
}
