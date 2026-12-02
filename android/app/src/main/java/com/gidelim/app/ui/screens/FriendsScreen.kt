package com.gidelim.app.ui.screens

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
import com.gidelim.app.data.Friend
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.FriendStatus
import com.gidelim.app.data.ProfileRepository

// Arkadaşlar: kullanıcı adıyla arama + istek gönderme, gelen/giden istekler, arkadaş listesi.
// Sağ üstteki QR ikonu davet ekranını açar (QR kodu + bağlantıyı paylaş).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var showInvite by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Friend?>(null) } // "Arkadaşlıktan çıkar" onayı

    val results = FriendRepository.search(query)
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
                    Icon(painterResource(R.drawable.ic_back), contentDescription = "Geri", tint = colors.onSurface)
                }
                Text("Arkadaşlar", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { showInvite = true }) {
                    Icon(painterResource(R.drawable.ic_qr_code), contentDescription = "Davet et", tint = colors.onSurface)
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("@kullanıcı adı ya da ad ara") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "Aramayı temizle")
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
            if (results.isEmpty()) {
                item { MutedText("Bu isimde kimse bulunamadı.") }
            }
            items(results, key = { "r${it.id}" }) { user ->
                UserRow(user) { StatusAction(user) }
            }
        } else {
            // Gelen ve giden istekler
            if (incoming.isNotEmpty() || outgoing.isNotEmpty()) {
                item { SectionTitle("İstekler") }
                items(incoming, key = { "in${it.id}" }) { user ->
                    UserRow(user, subtitle = "Sana arkadaşlık isteği gönderdi") {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { FriendRepository.decline(user.id) }) {
                                Text("Reddet", color = colors.onSurfaceVariant)
                            }
                            Button(onClick = { FriendRepository.accept(user.id) }) { Text("Kabul et") }
                        }
                    }
                }
                items(outgoing, key = { "out${it.id}" }) { user ->
                    UserRow(user, subtitle = "İstek gönderildi") {
                        TextButton(onClick = { FriendRepository.cancelRequest(user.id) }) {
                            Text("İptal", color = colors.onSurfaceVariant)
                        }
                    }
                }
            }

            // Arkadaşlar
            item { SectionTitle("Arkadaşların (${friends.size})") }
            if (friends.isEmpty()) {
                item { MutedText("Henüz arkadaşın yok. Kullanıcı adıyla ara ya da QR kodunla davet et.") }
            }
            items(friends, key = { "f${it.id}" }) { user ->
                UserRow(user) {
                    TextButton(onClick = { removing = user }) { Text("Çıkar", color = colors.onSurfaceVariant) }
                }
            }
        }
    }

    removing?.let { user ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("${user.name} arkadaşlıktan çıkarılsın mı?") },
            text = { Text("Ortak gruplarınızdan çıkarılmaz.") },
            confirmButton = {
                TextButton(onClick = {
                    FriendRepository.removeFriend(user.id)
                    removing = null
                }) { Text("Çıkar", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Vazgeç") } }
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
private fun StatusAction(user: Friend) {
    val colors = MaterialTheme.colorScheme
    when (FriendRepository.status(user.id)) {
        FriendStatus.NONE -> Button(onClick = { FriendRepository.sendRequest(user.id) }) { Text("İstek gönder") }
        FriendStatus.REQUEST_SENT -> TextButton(onClick = { FriendRepository.cancelRequest(user.id) }) {
            Text("İsteği iptal et", color = colors.onSurfaceVariant)
        }
        FriendStatus.REQUEST_RECEIVED -> Button(onClick = { FriendRepository.accept(user.id) }) { Text("Kabul et") }
        FriendStatus.FRIEND -> Text("Arkadaşsınız", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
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
        ProfileAvatar(photo = null, name = user.name, size = 44.dp, textStyle = MaterialTheme.typography.labelLarge)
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

// Davet: kullanıcının QR kodu + "Bağlantıyı paylaş"
@Composable
private fun InviteSheetContent() {
    val context = LocalContext.current
    val username = ProfileRepository.username
    val link = FriendRepository.inviteLink(username)
    val qr = remember(link) { qrBitmap(link)?.asImageBitmap() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Arkadaşını davet et", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "Arkadaşın bu kodu telefonunun kamerasıyla okutsun; Gidelim açılınca seni arkadaş olarak ekleyebilir.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // QR kodu her temada okunabilsin diye beyaz zemin üzerinde
        Box(
            modifier = Modifier
                .background(Color.White, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            if (qr != null) {
                Image(bitmap = qr, contentDescription = "Davet QR kodu", modifier = Modifier.size(220.dp))
            }
        }
        Text("@$username", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Button(
            onClick = {
                val text = "Gidelim'de beni arkadaş olarak ekle: @$username\n$link"
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(send, "Davet et"))
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Bağlantıyı paylaş") }
    }
}

// Davet bağlantısıyla açılınca sorulan pencere.
@Composable
fun InviteDialog(username: String, onClose: () -> Unit) {
    val user = FriendRepository.userByUsername(username)
    val message: String
    val canAccept: Boolean
    when {
        username == ProfileRepository.username -> {
            message = "Bu senin kendi davet bağlantın."; canAccept = false
        }
        user == null -> {
            message = "Bu davet bağlantısındaki kullanıcı bulunamadı."; canAccept = false
        }
        FriendRepository.status(user.id) == FriendStatus.FRIEND -> {
            message = "${user.name} (@$username) zaten arkadaşın."; canAccept = false
        }
        else -> {
            message = "${user.name} (@$username) seni Gidelim'de arkadaş olarak eklemek istiyor."; canAccept = true
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Arkadaşlık daveti") },
        text = { Text(message) },
        confirmButton = {
            if (canAccept) {
                Button(onClick = {
                    FriendRepository.acceptInvite(username)
                    onClose()
                }) { Text("Kabul et") }
            } else {
                TextButton(onClick = onClose) { Text("Tamam") }
            }
        },
        dismissButton = {
            if (canAccept) TextButton(onClick = onClose) { Text("Vazgeç") }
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
