package com.gidelim.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.AppNotification
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.NotificationRepository
import com.gidelim.app.data.NotificationTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// Bildirimler sekmesi: en yeni üstte; okunmamışlar belirgin. Sekme açılınca görünen bildirimler okundu
// işaretlenir (bu ziyarette belirgin kalmaya devam ederler). Aşağı çekince ve sekme açıkken push gelince yenilenir.
// Grup davetinde Katıl / Reddet kartı bildirimin altında çıkar; diğerlerine dokununca ilgili ekran açılır.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(onOpen: (NotificationTarget) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var retry by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    // Bu ziyarette "yeni" gösterilecekler (okundu işaretlense de belirgin kalsın)
    var fresh by remember { mutableStateOf(setOf<Long>()) }

    suspend fun load() {
        try {
            NotificationRepository.refresh()
            GroupRepository.refreshQuietly() // davet kartlarının güncel olması için
            val unread = NotificationRepository.items().filter { !it.read }.map { it.id }
            fresh = fresh + unread
            NotificationRepository.markRead(unread)
            failed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }

    // Açılınca, "Tekrar dene"de ve sekme açıkken push gelince yeniden yükle
    LaunchedEffect(retry, NotificationRepository.pushCount) { load() }

    val items = NotificationRepository.items()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { scope.launch { refreshing = true; load(); refreshing = false } },
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.nav_notifications), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    TextButton(
                        enabled = items.any { !it.read } || NotificationRepository.unreadCount > 0,
                        onClick = { scope.launch { runCatching { NotificationRepository.markRead(null) } } }
                    ) { Text(stringResource(R.string.notifications_mark_all), color = colors.tertiary) }
                }
            }
            when {
                !NotificationRepository.loaded && failed -> item { ErrorView(onRetry = { retry++ }) }
                !NotificationRepository.loaded -> item { LoadingView() }
                items.isEmpty() -> item {
                    Text(stringResource(R.string.notifications_empty), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            items(items, key = { it.id }) { n ->
                NotificationItem(
                    n = n,
                    highlighted = !n.read || n.id in fresh,
                    onClick = { NotificationRepository.targetOf(n)?.let(onOpen) }
                )
            }
        }
    }
}

@Composable
private fun NotificationItem(n: AppNotification, highlighted: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val target = NotificationRepository.targetOf(n)
    // Grup daveti hâlâ bekliyorsa Katıl / Reddet kartı
    val invite = (target as? NotificationTarget.GroupInvite)?.let { t -> GroupRepository.invitesForMe().find { it.id == t.inviteId } }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) colors.secondaryContainer else colors.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = target != null && invite == null, onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (highlighted) {
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(8.dp)
                            .background(colors.primary, CircleShape)
                    )
                }
                Text(
                    text = n.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                Text(relativeTime(n.createdAt), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (n.body.isNotBlank()) {
                Text(n.body, style = MaterialTheme.typography.bodyMedium, color = if (highlighted) colors.onSecondaryContainer else colors.onSurfaceVariant)
            }
            if (invite != null) GroupInviteCard(invite)
        }
    }
}
