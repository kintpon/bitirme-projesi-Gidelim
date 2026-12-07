package com.gidelim.app.ui.screens

import com.gidelim.app.data.DateStyle
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.gidelim.app.data.LocationRepository
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.SettingsRepository
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf(false) }          // hesap siliniyor (sunucu cevabı bekleniyor)
    var deleteError by remember { mutableStateOf<String?>(null) } // silinemediyse sebebi
    var showKvkk by remember { mutableStateOf(false) }
    var showLocationSetup by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }
    var showDateStyle by remember { mutableStateOf(false) }
    val notSet = stringResource(R.string.settings_not_set)
    val language = AppLanguageSetting.current()
    val languageLabels = listOf(
        AppLanguage.SYSTEM to stringResource(R.string.language_system),
        AppLanguage.TURKISH to "Türkçe",
        AppLanguage.ENGLISH to "English"
    )
    val dateStyleLabels = listOf(
        DateStyle.AUTO to stringResource(R.string.date_style_auto),
        DateStyle.TURKISH to "Türkçe (2 Ara, Cumartesi)",
        DateStyle.ENGLISH to "English (Dec 2, Saturday)"
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.common_back), tint = colors.onSurface)
            }
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                SettingsRow(
                    title = stringResource(R.string.settings_appearance),
                    subtitle = stringResource(R.string.settings_theme_value, SettingsRepository.theme.label),
                    onClick = onOpenTheme
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRow(
                    title = stringResource(R.string.settings_language),
                    subtitle = languageLabels.first { it.first == language }.second,
                    onClick = { showLanguage = true }
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRow(
                    title = stringResource(R.string.settings_date_style),
                    subtitle = dateStyleLabels.first { it.first == SettingsRepository.dateStyle }.second,
                    onClick = { showDateStyle = true }
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRow(
                    title = stringResource(R.string.settings_interests),
                    subtitle = EventRepository.getInterests().joinToString(", ") { it.label }
                        .ifEmpty { notSet },
                    onClick = onEditInterests
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRow(
                    title = stringResource(R.string.settings_location),
                    subtitle = when {
                        LocationRepository.district != null -> stringResource(R.string.settings_location_district, LocationRepository.district?.name ?: "")
                        LocationRepository.hasPermission(context) -> stringResource(R.string.settings_location_device)
                        else -> notSet
                    },
                    onClick = { showLocationSetup = true }
                )
            }
        }

        // Kayıtta seçilen tercihler
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                SwitchRow(
                    title = stringResource(R.string.pref_student),
                    subtitle = stringResource(R.string.pref_student_desc),
                    checked = ProfileRepository.isStudent,
                    onChange = { ProfileRepository.setPreferences(it, ProfileRepository.prefersAccessible) }
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                SwitchRow(
                    title = stringResource(R.string.pref_accessible),
                    subtitle = stringResource(R.string.pref_accessible_desc),
                    checked = ProfileRepository.prefersAccessible,
                    onChange = { ProfileRepository.setPreferences(ProfileRepository.isStudent, it) }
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
                    title = stringResource(R.string.settings_account),
                    subtitle = if (AuthRepository.email == "google") stringResource(R.string.settings_google_account) else AuthRepository.email,
                    onClick = null
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsRow(
                    title = stringResource(R.string.kvkk_title_short),
                    subtitle = stringResource(R.string.settings_kvkk_desc),
                    onClick = { showKvkk = true }
                )
                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                Text(
                    text = stringResource(R.string.settings_logout),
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
                    text = stringResource(R.string.settings_delete_account),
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

    if (showLocationSetup) {
        LocationSetup(onClose = { showLocationSetup = false })
    }

    if (showLanguage) {
        ChoiceDialog(
            title = stringResource(R.string.settings_language),
            options = languageLabels,
            selected = language,
            onSelect = {
                showLanguage = false
                if (it != language) AppLanguageSetting.set(it)
            },
            onDismiss = { showLanguage = false }
        )
    }

    if (showDateStyle) {
        ChoiceDialog(
            title = stringResource(R.string.settings_date_style),
            options = dateStyleLabels,
            selected = SettingsRepository.dateStyle,
            onSelect = {
                SettingsRepository.updateDateStyle(it)
                showDateStyle = false
            },
            onDismiss = { showDateStyle = false }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text(stringResource(R.string.delete_account_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.delete_account_text))
                    deleteError?.let { Text(it, color = colors.error) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deleting,
                    onClick = {
                        scope.launch {
                            deleting = true
                            deleteError = AuthRepository.deleteAccount()
                            deleting = false
                            if (deleteError == null) {
                                confirmDelete = false
                                deleteProfilePhoto(context)
                                onAccountDeleted()
                            }
                        }
                    }
                ) {
                    if (deleting) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.settings_delete_account), color = colors.error)
                }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { confirmDelete = false; deleteError = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(stringResource(R.string.logout_title)) },
            text = { Text(stringResource(R.string.logout_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    scope.launch {
                        AuthRepository.logout()
                        onLogout()
                    }
                }) { Text(stringResource(R.string.settings_logout), color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }
}

// Açılıp kapanan ayar satırı: başlık + soluk açıklama + sağda anahtar
@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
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
