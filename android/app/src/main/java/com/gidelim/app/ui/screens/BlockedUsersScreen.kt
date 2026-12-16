package com.gidelim.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.FriendRepository
import kotlinx.coroutines.CancellationException

// Ayarlar > Engellenen kullanıcılar: engellediğin kişiler ve "Engeli kaldır".
// Engel kalkınca arkadaşlık geri gelmez; istenirse yeniden istek gönderilir.
@Composable
fun BlockedUsersScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val action = rememberServerAction()
    var retry by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(retry) {
        try {
            FriendRepository.refreshBlocked()
            failed = false
            loaded = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    val blocked = FriendRepository.blockedUsers()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { BackButton(onClick = onBack) }
        item { Text(stringResource(R.string.blocked_title), style = MaterialTheme.typography.headlineSmall) }
        when {
            !loaded && failed -> item { ErrorView(onRetry = { retry++ }) }
            !loaded -> item { LoadingView() }
            blocked.isEmpty() -> item {
                Text(stringResource(R.string.blocked_empty), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        if (loaded) {
            items(blocked, key = { it.id }) { user ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileAvatar(photo = null, url = user.avatarUrl, name = user.name, size = 44.dp, textStyle = MaterialTheme.typography.labelLarge)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(user.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    TextButton(enabled = !action.busy, onClick = { action.run { FriendRepository.unblock(user.id) } }) {
                        Text(stringResource(R.string.blocked_unblock), color = colors.tertiary)
                    }
                }
            }
        }
    }
}
