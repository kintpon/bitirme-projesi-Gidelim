package com.gidelim.app.ui.screens

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.gidelim.app.data.ServerErrors
import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.gidelim.app.R
import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.Friend
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.FriendStatus
import com.gidelim.app.data.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

// Arkadaşlar: kullanıcı adıyla arama + istek gönderme, gelen/giden istekler, arkadaş listesi.
// Sağ üstteki QR ikonu davet ekranını açar (QR kodu + bağlantıyı paylaş).
// Veriler sunucudan: ekran açılınca listeler yenilenir, arama yazmayı bırakınca (0,4 sn) yapılır.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var showInvite by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Friend?>(null) } // "Arkadaşlıktan çıkar" onayı
    var blocking by remember { mutableStateOf<Friend?>(null) } // "Engelle" onayı
    var menuFor by remember { mutableStateOf<String?>(null) }  // açık olan "⋮" menüsü (kişi id)
    val action = rememberServerAction()

    // Listeleri sunucudan al (ilk açılışta bekleme; sonra eldeki liste görünürken yenilenir)
    var retry by remember { mutableStateOf(0) }
    var loadFailed by remember { mutableStateOf(false) }
    LaunchedEffect(retry) {
        try {
            FriendRepository.refresh()
            loadFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadFailed = true
        }
    }

    // Kullanıcı arama (sunucuda)
    var results by remember { mutableStateOf(listOf<Friend>()) }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        if (query.isBlank()) {
            results = emptyList(); searching = false; searchFailed = false
            return@LaunchedEffect
        }
        searching = true
        delay(400)
        try {
            results = FriendRepository.search(query)
            searchFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            searchFailed = true
        }
        searching = false
    }

    val incoming = FriendRepository.incomingRequests()
    val outgoing = FriendRepository.outgoingRequests()
    val friends = FriendRepository.friends()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.common_back), tint = colors.onSurface)
                }
                Text(stringResource(R.string.friends_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { showInvite = true }) {
                    Icon(painterResource(R.drawable.ic_qr_code), contentDescription = stringResource(R.string.friends_invite), tint = colors.onSurface)
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.friends_search_hint)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.common_clear_search))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (query.isNotBlank()) {
            // Arama sonuçları
            when {
                searching -> item { LoadingView() }
                searchFailed -> item { MutedText(stringResource(R.string.error_action)) }
                results.isEmpty() -> item { MutedText(stringResource(R.string.friends_no_match)) }
            }
            if (!searching && !searchFailed) {
                items(results, key = { "r${it.id}" }) { user ->
                    UserRow(user) { StatusAction(user, action) }
                }
            }
        } else if (!FriendRepository.loaded) {
            // Listeler henüz gelmedi
            item {
                if (loadFailed) ErrorView(onRetry = { retry++ }) else LoadingView()
            }
        } else {
            // Gelen ve giden istekler
            if (incoming.isNotEmpty() || outgoing.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.friends_requests)) }
                items(incoming, key = { "in${it.id}" }) { user ->
                    UserRow(user, subtitle = stringResource(R.string.friends_request_received)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(enabled = !action.busy, onClick = { action.run { FriendRepository.decline(user.id) } }) {
                                Text(stringResource(R.string.friends_decline), color = colors.onSurfaceVariant)
                            }
                            Button(enabled = !action.busy, onClick = { action.run { FriendRepository.accept(user.id) } }) { Text(stringResource(R.string.common_accept)) }
                        }
                    }
                }
                items(outgoing, key = { "out${it.id}" }) { user ->
                    UserRow(user, subtitle = stringResource(R.string.friends_request_sent)) {
                        TextButton(enabled = !action.busy, onClick = { action.run { FriendRepository.cancelRequest(user.id) } }) {
                            Text(stringResource(R.string.friends_cancel_short), color = colors.onSurfaceVariant)
                        }
                    }
                }
            }

            // Arkadaşlar
            item { SectionTitle(stringResource(R.string.friends_yours_n, friends.size)) }
            if (friends.isEmpty()) {
                item { MutedText(stringResource(R.string.friends_empty)) }
            }
            items(friends, key = { "f${it.id}" }) { user ->
                UserRow(user) {
                    // "⋮" menüsü: Arkadaşlıktan çıkar / Engelle (ikisi de onay penceresiyle)
                    Box {
                        IconButton(onClick = { menuFor = user.id }) {
                            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.friends_menu), tint = colors.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = menuFor == user.id, onDismissRequest = { menuFor = null }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.friends_remove_action)) },
                                onClick = { menuFor = null; removing = user }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.friends_block), color = colors.error) },
                                onClick = { menuFor = null; blocking = user }
                            )
                        }
                    }
                }
            }
        }
    }

    removing?.let { user ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.friends_remove_q, user.name)) },
            text = { Text(stringResource(R.string.friends_remove_text)) },
            confirmButton = {
                TextButton(enabled = !action.busy, onClick = {
                    action.run(onSuccess = { removing = null }) { FriendRepository.removeFriend(user.id) }
                }) { Text(stringResource(R.string.common_remove), color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }

    blocking?.let { user ->
        AlertDialog(
            onDismissRequest = { blocking = null },
            title = { Text(stringResource(R.string.friends_block_q, user.name)) },
            text = { Text(stringResource(R.string.friends_block_text)) },
            confirmButton = {
                TextButton(enabled = !action.busy, onClick = {
                    action.run(onSuccess = { blocking = null }) { FriendRepository.block(user.id) }
                }) { Text(stringResource(R.string.friends_block), color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { blocking = null }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }

    if (showInvite) {
        ModalBottomSheet(
            onDismissRequest = { showInvite = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            InviteSheetContent()
        }
    }
}

// Arama sonucundaki kişinin durumuna göre buton
@Composable
private fun StatusAction(user: Friend, action: ServerAction) {
    val colors = MaterialTheme.colorScheme
    when (FriendRepository.status(user.id)) {
        FriendStatus.NONE -> Button(enabled = !action.busy, onClick = {
            action.run(errors = mapOf(ServerErrors.BLOCKED to R.string.error_request_blocked)) { FriendRepository.sendRequest(user.id) }
        }) {
            Text(stringResource(R.string.friends_send_request))
        }
        FriendStatus.REQUEST_SENT -> TextButton(enabled = !action.busy, onClick = { action.run { FriendRepository.cancelRequest(user.id) } }) {
            Text(stringResource(R.string.friends_cancel_request), color = colors.onSurfaceVariant)
        }
        FriendStatus.REQUEST_RECEIVED -> Button(enabled = !action.busy, onClick = { action.run { FriendRepository.accept(user.id) } }) {
            Text(stringResource(R.string.common_accept))
        }
        FriendStatus.FRIEND -> Text(stringResource(R.string.friends_are_friends), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

// Tek kişi satırı: baş harfler, ad, @kullanıcı adı (ya da açıklama), sağda buton(lar)
@Composable
private fun UserRow(user: Friend, subtitle: String? = null, action: @Composable () -> Unit) {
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
            Text(
                text = subtitle ?: "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        action()
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun MutedText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// Davet: kullanıcının QR kodu + "Bağlantıyı paylaş". Bağlantı kullanıcının sunucudaki davet kodunu taşır.
@Composable
private fun InviteSheetContent() {
    val context = LocalContext.current
    val username = ProfileRepository.username
    val code = ProfileRepository.inviteCode
    val link = FriendRepository.inviteLink(code)
    val qr = remember(link) { if (code.isBlank()) null else qrBitmap(link)?.asImageBitmap() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.invite_title), style = MaterialTheme.typography.titleLarge)
        Text(
            text = stringResource(R.string.invite_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (code.isBlank()) {
            // Profil sunucudan gelmeden kod yok (ör. internet yokken açıldı)
            Text(
                text = stringResource(R.string.invite_no_code),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            return@Column
        }
        // QR kodu her temada okunabilsin diye beyaz zemin üzerinde
        Box(
            modifier = Modifier
                .background(Color.White, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            if (qr != null) {
                Image(bitmap = qr, contentDescription = stringResource(R.string.invite_qr), modifier = Modifier.size(220.dp))
            }
        }
        Text("@$username", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Button(
            onClick = {
                val text = context.getString(R.string.invite_share_text, username, link)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(send, context.getString(R.string.friends_invite)))
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.invite_share)) }
    }
}

// Davet bağlantısıyla açılınca sorulan pencere. code: bağlantıdaki davet kodu.
// Önce kodun sahibi sunucudan bulunur, sonra "X seni eklemek istiyor" diye sorulur.
@Composable
fun InviteDialog(code: String, onClose: () -> Unit) {
    val action = rememberServerAction()
    var checked by remember(code) { mutableStateOf(false) }
    var failed by remember(code) { mutableStateOf(false) }
    var user by remember(code) { mutableStateOf<Friend?>(null) }
    LaunchedEffect(code) {
        try {
            user = FriendRepository.inviter(code)
            FriendRepository.refreshQuietly() // "zaten arkadaşın" doğru görünsün
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
        checked = true
    }

    val found = user
    val message: String
    val canAccept: Boolean
    when {
        !checked -> {
            message = stringResource(R.string.invite_checking); canAccept = false
        }
        failed -> {
            message = stringResource(R.string.error_action); canAccept = false
        }
        found == null -> {
            message = stringResource(R.string.invite_not_found); canAccept = false
        }
        code == ProfileRepository.inviteCode || found.id == AuthRepository.userId -> {
            message = stringResource(R.string.invite_own); canAccept = false
        }
        FriendRepository.status(found.id) == FriendStatus.FRIEND -> {
            message = stringResource(R.string.invite_already, found.name, found.username); canAccept = false
        }
        else -> {
            message = stringResource(R.string.invite_wants, found.name, found.username); canAccept = true
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.invite_dialog_title)) },
        text = { Text(message) },
        confirmButton = {
            if (canAccept) {
                Button(enabled = !action.busy, onClick = {
                    action.run(onSuccess = onClose, errors = mapOf(ServerErrors.BLOCKED to R.string.error_request_blocked)) { FriendRepository.acceptInvite(code) }
                }) { Text(stringResource(R.string.common_accept)) }
            } else {
                TextButton(onClick = onClose) { Text(stringResource(R.string.common_ok)) }
            }
        },
        dismissButton = {
            if (canAccept) TextButton(onClick = onClose) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

// Metni QR koduna çevirir (ZXing kütüphanesi). Hata olursa null.
private fun qrBitmap(text: String, size: Int = 512): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(size * size) { i ->
        if (matrix.get(i % size, i / size)) AndroidColor.BLACK else AndroidColor.WHITE
    }
    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}.getOrNull()
