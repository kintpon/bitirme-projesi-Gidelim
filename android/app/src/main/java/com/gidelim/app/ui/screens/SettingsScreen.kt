package com.gidelim.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.SettingsRepository

// Ayarlar: Görünüm (tema), İlgi alanları ve Çıkış yap.
// Backend gelince buraya Bildirimler de eklenecek.
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenTheme: () -> Unit,
    onEditInterests: () -> Unit,
    onLogout: () -> Unit,
    onAccountDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var showKvkk by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = "Geri", tint = colors.onSurface)
            }
            Text("Ayarlar", style = MaterialTheme.typography.headlineSmall)
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                SettingsRow(
                    title = "Görünüm",
                    subtitle = "Tema: ${SettingsRepository.theme.label}",
                    onClick = onOpenTheme
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRow(
                    title = "İlgi alanları",
                    subtitle = EventRepository.getInterests().joinToString(", ") { it.label }
                        .ifEmpty { "Seçilmedi" },
                    onClick = onEditInterests
                )
            }
        }

        // Hesap
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                SettingsRow(
                    title = "Hesap",
                    subtitle = if (AuthRepository.email == "google") "Google ile giriş yapıldı" else AuthRepository.email,
                    onClick = null
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRow(
                    title = "Aydınlatma metni",
                    subtitle = "Kişisel verilerin nasıl işleniyor",
                    onClick = { showKvkk = true }
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                Text(
                    text = "Çıkış yap",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { confirmLogout = true }
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                Text(
                    text = "Hesabımı sil",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { confirmDelete = true }
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                )
            }
        }
    }

    if (showKvkk) {
        KvkkDialog(onClose = { showKvkk = false })
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hesabın silinsin mi?") },
            text = {
                Text(
                    "Profilin, fotoğrafın, ilgi alanların, gideceğin ve katıldığın etkinlikler ve " +
                        "yorumların kalıcı olarak silinir. Bu işlem geri alınamaz."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    deleteProfilePhoto(context)
                    AuthRepository.deleteAccount()
                    onAccountDeleted()
                }) { Text("Hesabımı sil", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } }
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Çıkış yapılsın mı?") },
            text = { Text("Tekrar girmek için e-posta ve şifren gerekecek.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    onLogout()
                }) { Text("Çıkış yap", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Vazgeç") } }
        )
    }
}

// Ayarlardaki tek satır: başlık + soluk açıklama + sağ ok (onClick null ise ok yok, tıklanmaz).
@Composable
private fun SettingsRow(title: String, subtitle: String, onClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        if (onClick != null) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.onSurfaceVariant
            )
        }
    }
}
