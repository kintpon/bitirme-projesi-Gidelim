package com.gidelim.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.Review

// Profil ekranı: fotoğraf, ad, kullanıcı adı, hakkımda, "Profili düzenle",
// sayılar (Gidecek / Katıldı / Yorum) ve "Gideceklerim | Yorumlarım" sekmeleri.
// Görünüm ve ilgi alanları sağ üstteki Ayarlar'da.
@Composable
fun ProfileScreen(
    onEventClick: (Int) -> Unit,
    onEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFriends: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val goingEvents = EventRepository.getGoingEvents()
    val attendedEvents = EventRepository.getAttendedEvents()
    val myReviews = EventRepository.getMyReviews()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0: Gideceklerim, 1: Katıldıklarım, 2: Yorumlarım

    val photoPath = ProfileRepository.photoPath
    val photo = remember(photoPath, ProfileRepository.photoVersion) { photoPath?.let { loadProfilePhoto(it) } }
    var showPhoto by remember { mutableStateOf(false) } // fotoğrafa dokununca tam ekran

    // Arkadaş sayısı, Gideceklerim / Katıldıklarım / Yorumlarım sunucudan (internet yoksa eldekiler kalır)
    LaunchedEffect(Unit) { FriendRepository.refreshQuietly() }
    LaunchedEffect(Unit) { EventRepository.refreshMyEventsQuietly() }
    var editingReviewOf by remember { mutableStateOf<Int?>(null) } // düzenlenen yorumun etkinliği
    var deletingReviewOf by remember { mutableStateOf<Int?>(null) } // silinmek istenen yorumun etkinliği

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Üst satır: başlık + ayarlar
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.nav_profile), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings_title), tint = colors.onSurface)
            }
        }

        // Fotoğraf + ad + kullanıcı adı
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(
                photo = photo,
                url = ProfileRepository.photoUrl,
                name = ProfileRepository.name,
                size = 84.dp,
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.clickable(enabled = photo != null) { showPhoto = true }
            )
            Column(modifier = Modifier.padding(start = 16.dp)) {
                Text(
                    text = ProfileRepository.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "@${ProfileRepository.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        }

        // Hakkımda (boşsa hiç gösterilmez)
        if (ProfileRepository.bio.isNotBlank()) {
            Text(ProfileRepository.bio, style = MaterialTheme.typography.bodyMedium)
        }

        OutlinedButton(onClick = onEditProfile, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.profile_edit), color = colors.onSurface)
        }

        // Sayılar
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(vertical = 14.dp)) {
                StatItem(goingEvents.size, stringResource(R.string.profile_stat_going), Modifier.weight(1f))
                StatItem(EventRepository.attendedCount(), stringResource(R.string.profile_stat_attended), Modifier.weight(1f))
                StatItem(myReviews.size, stringResource(R.string.profile_stat_reviews), Modifier.weight(1f))
                // Arkadaş sayısı: basınca Arkadaşlar ekranı
                StatItem(
                    FriendRepository.friends().size,
                    stringResource(R.string.profile_stat_friends),
                    Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenFriends)
                )
            }
        }

        // Sekmeler
        Column {
            Row {
                ProfileTab(stringResource(R.string.profile_tab_going), selectedTab == 0, Modifier.weight(1f)) { selectedTab = 0 }
                ProfileTab(stringResource(R.string.profile_tab_attended), selectedTab == 1, Modifier.weight(1f)) { selectedTab = 1 }
                ProfileTab(stringResource(R.string.profile_tab_reviews), selectedTab == 2, Modifier.weight(1f)) { selectedTab = 2 }
            }
            HorizontalDivider(color = colors.outline)
        }

        when (selectedTab) {
            0 -> if (goingEvents.isEmpty()) {
                EmptyTabText(stringResource(R.string.profile_empty_going))
            } else {
                goingEvents.forEach { event ->
                    EventCard(event = event, onClick = { onEventClick(event.id) })
                }
            }
            1 -> if (attendedEvents.isEmpty()) {
                EmptyTabText(stringResource(R.string.profile_empty_attended))
            } else {
                attendedEvents.forEach { event ->
                    EventCard(event = event, onClick = { onEventClick(event.id) })
                }
            }
            else -> if (myReviews.isEmpty()) {
                EmptyTabText(stringResource(R.string.profile_empty_reviews))
            } else {
                myReviews.forEach { review ->
                    MyReviewItem(
                        review = review,
                        onClick = { onEventClick(review.eventId) },
                        onEdit = { editingReviewOf = review.eventId },
                        onDelete = { deletingReviewOf = review.eventId }
                    )
                }
            }
        }
    }

    // Yorum düzenleme paneli
    editingReviewOf?.let { id ->
        val event = EventRepository.getEvent(id)
        val review = EventRepository.getMyReview(id)
        if (event != null && review != null) {
            ReviewSheet(event = event, onDismiss = { editingReviewOf = null }, existing = review)
        }
    }

    // Yorum silme onayı
    deletingReviewOf?.let { id ->
        DeleteReviewDialog(eventId = id, onClose = { deletingReviewOf = null })
    }

    // Profil fotoğrafı tam ekran
    if (showPhoto && photo != null) {
        PhotoViewerDialog(photo = photo, onClose = { showPhoto = false })
    }
}

// Sayı + altında açıklama ("3 / Gidecek")
@Composable
private fun StatItem(count: Int, label: String, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$count", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// Sekme başlığı: seçiliyse kalın yazı + altında çizgi
@Composable
private fun ProfileTab(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .height(3.dp)
                .background(if (selected) colors.primary else colors.background, RoundedCornerShape(50))
        )
    }
}

@Composable
private fun EmptyTabText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp)
    )
}

// "Yorumlarım" sekmesindeki tek yorum: etkinlik adı, yıldızlar, tarih, metin, "Düzenle".
// Karta basınca etkinliğe gider.
@Composable
private fun MyReviewItem(review: Review, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val title = EventRepository.getEvent(review.eventId)?.title ?: stringResource(R.string.profile_event_fallback)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StarRow(rating = review.rating.toDouble(), starSize = 14.dp)
                Text(
                    text = "  ${shortDate(review.date)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            if (review.text.isNotBlank()) {
                Text(review.text, style = MaterialTheme.typography.bodyMedium)
            }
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
