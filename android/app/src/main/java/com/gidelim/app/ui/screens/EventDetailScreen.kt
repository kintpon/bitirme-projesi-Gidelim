// pluralStringResource eski Compose sürümlerinde "deneysel" işaretliydi; yenilerinde bu satır zararsız.
@file:OptIn(ExperimentalComposeUiApi::class)

package com.gidelim.app.ui.screens

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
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
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect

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
    // Etkinlik telefonda yoksa (ör. bildirimden açıldı) sunucudan getir.
    // Açılınca: tıklama kaydı (Yankı'nın modeli için) ve yorumlar sunucudan.
    var loading by remember { mutableStateOf(EventRepository.getEvent(eventId) == null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(eventId, retry) {
        loading = EventRepository.getEvent(eventId) == null
        try {
            EventRepository.loadEvent(eventId)
            failed = false
            EventRepository.loadReviews(eventId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = EventRepository.getEvent(eventId) == null // etkinlik geldiyse sadece yorumlar eksik kalır
        }
        loading = false
    }
    LaunchedEffect(eventId) { EventRepository.recordClick(eventId) }

    val event = EventRepository.getEvent(eventId)
    if (event == null) {
        Column(modifier = modifier.padding(16.dp)) {
            BackButton(onClick = onBack)
            when {
                loading -> LoadingView()
                failed -> ErrorView(onRetry = { retry++ })
                else -> Text(stringResource(R.string.event_not_found))
            }
        }
        return
    }

    // "Gidiyorum" bilgisi EventRepository'de tutuluyor (sunucuya yazılır).
    val going = EventRepository.isGoing(event.id)
    val action = rememberServerAction()
    var showGroupPicker by remember { mutableStateOf(false) }
    var proposedTo by remember { mutableStateOf<String?>(null) } // "Kampüs Ekibi grubuna önerildi." mesajı
    var showReview by remember { mutableStateOf(false) }
    var confirmDeleteReview by remember { mutableStateOf(false) }
    val isPast = EventRepository.isPast(event)

    // "Gruba öner": tam sayfa açılır (WhatsApp'taki "ilet" ekranı gibi); geri tuşu etkinliğe döndürür
    if (showGroupPicker) {
        BackHandler { showGroupPicker = false }
        ProposeToGroupScreen(
            event = event,
            onBack = { showGroupPicker = false },
            onProposed = { message ->
                proposedTo = message
                showGroupPicker = false
            },
            modifier = modifier
        )
        return
    }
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
                        contentDescription = stringResource(R.string.common_back),
                        tint = colors.onBackground
                    )
                }
            }

            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = upper(event.category.label),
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
                            text = " " + oneDecimal(average),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = " · " + pluralStringResource(R.plurals.review_count, reviews.size, reviews.size),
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

                EventBadges(event, color = colors.onSurfaceVariant)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InfoRow(stringResource(R.string.event_place), "${event.venue}, ${event.district}")
                        InfoRow(stringResource(R.string.filter_date), "${longDate(event.date)} · ${event.time}")
                        InfoRow(stringResource(R.string.filter_price), priceText(event.price))
                    }
                }

                Text(event.description, style = MaterialTheme.typography.bodyLarge)

                // Yorumlar
                Text(
                    text = stringResource(R.string.event_reviews),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (reviews.isEmpty()) {
                    Text(
                        text = stringResource(R.string.event_no_reviews),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    val myReview = EventRepository.getMyReview(event.id)
                    reviews.forEach { review ->
                        // Kendi yorumunda "Düzenle" çıkar
                        val mine = review == myReview
                        ReviewItem(
                            review,
                            onEdit = if (mine) ({ showReview = true }) else null,
                            onDelete = if (mine) ({ confirmDeleteReview = true }) else null
                        )
                    }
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
                        Text(stringResource(R.string.event_attend_question), style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    action.run(onSuccess = { showReview = true }) {
                                        EventRepository.answerAttendance(event.id, true)
                                    }
                                },
                                enabled = !action.busy,
                                modifier = Modifier.weight(1f)
                            ) { Text(stringResource(R.string.attend_yes)) }
                            OutlinedButton(
                                onClick = { action.run { EventRepository.answerAttendance(event.id, false) } },
                                enabled = !action.busy,
                                modifier = Modifier.weight(1f)
                            ) { Text(stringResource(R.string.attend_no), color = colors.onSurface) }
                        }
                    }
                    EventRepository.canReview(event.id) -> Button(
                        onClick = { showReview = true },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.event_write_review)) }
                    EventRepository.hasReviewed(event.id) -> Text(
                        text = stringResource(R.string.event_review_added),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.tertiary
                    )
                    else -> Text(
                        text = stringResource(R.string.event_ended),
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
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.tertiary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (going) {
                        OutlinedButton(
                            onClick = { action.run { EventRepository.setGoing(event.id, false) } },
                            enabled = !action.busy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.event_going_state), color = colors.onSurface)
                        }
                    } else {
                        Button(
                            onClick = { action.run { EventRepository.setGoing(event.id, true) } },
                            enabled = !action.busy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.event_going))
                        }
                    }
                    OutlinedButton(
                        onClick = { showGroupPicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.propose_title), color = colors.onSurface)
                    }
                }
            }
        }
    }

    // Yorum paneli
    if (showReview) {
        // Daha önce yorum yazdıysa düzenleme olarak açılır (silme onayı aşağıda)
        ReviewSheet(event = event, onDismiss = { showReview = false }, existing = EventRepository.getMyReview(event.id))
    }

    // Yorum silme onayı
    if (confirmDeleteReview) {
        DeleteReviewDialog(eventId = event.id, onClose = { confirmDeleteReview = false })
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
// onEdit/onDelete doluysa (kullanıcının kendi yorumu) altında "Düzenle" ve "Sil" çıkar.
@Composable
private fun ReviewItem(review: Review, onEdit: (() -> Unit)? = null, onDelete: (() -> Unit)? = null) {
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
            if (review.text.isNotBlank()) Text(review.text, style = MaterialTheme.typography.bodyMedium)
            if (onEdit != null && onDelete != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text(
                        text = stringResource(R.string.common_edit),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.tertiary,
                        modifier = Modifier
                            .clickable(onClick = onEdit)
                            .padding(vertical = 4.dp)
                    )
                    Text(
                        text = stringResource(R.string.common_delete),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier
                            .clickable(onClick = onDelete)
                            .padding(vertical = 4.dp)
                    )
                }
            }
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
