package com.gidelim.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.ProfileRepository
import java.util.Locale
import kotlinx.coroutines.launch

// Profili düzenle: fotoğraf, ad, kullanıcı adı, hakkımda.
// Değişiklikler "Kaydet"e basınca sunucuya kaydedilir; geri dönülürse hiçbir şey değişmez.
@Composable
fun EditProfileScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) } // sunucu hatası (ör. kullanıcı adı alınmış)
    val photoOpenError = stringResource(R.string.photo_open_error)
    val photoSaveError = stringResource(R.string.photo_save_error)

    var name by rememberSaveable { mutableStateOf(ProfileRepository.name) }
    var username by rememberSaveable { mutableStateOf(ProfileRepository.username) }
    var bio by rememberSaveable { mutableStateOf(ProfileRepository.bio) }

    // Fotoğraf: seçilip kırpma ekranında bekleyen (cropSource), kırpılmış ama henüz
    // kaydedilmemiş (croppedPhoto) ya da "kaldır" denmiş olabilir
    var cropSource by remember { mutableStateOf<Bitmap?>(null) }
    var croppedPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var removePhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) } // fotoğraf açılamadı / kaydedilemedi

    val savedPhoto = remember(ProfileRepository.photoPath, ProfileRepository.photoVersion) {
        ProfileRepository.photoPath?.let { loadProfilePhoto(it) }
    }
    val pickedPhoto = remember(croppedPhoto) { croppedPhoto?.asImageBitmap() }

    // "Tercihlerin" bu ekranın içinde açılır: geri dönünce yazılanlar (ad, fotoğraf...) kaybolmasın
    var showPreferences by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showPreferences) { showPreferences = false }
    if (showPreferences) {
        PreferencesScreen(
            isOnboarding = false,
            onDone = { showPreferences = false },
            onBack = { showPreferences = false },
            modifier = modifier
        )
        return
    }
    val shownPhoto = when {
        pickedPhoto != null -> pickedPhoto
        removePhoto -> null
        else -> savedPhoto
    }
    // Telefonda dosya yoksa sunucudaki fotoğraf (başka telefonda seçilmiş olabilir)
    val shownUrl = if (pickedPhoto != null || removePhoto) null else ProfileRepository.photoUrl

    // Android'in kendi fotoğraf seçicisi (izin istemez)
    // Seçilince kırpma ekranı açılır.
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            cropSource = decodePhoto(context, uri, CROP_SOURCE_SIZE)
            photoError = if (cropSource == null) photoOpenError else null
        }
    }

    // Kırpma ekranı
    cropSource?.let { source ->
        PhotoCropDialog(
            source = source,
            onCancel = { cropSource = null },
            onDone = { cropped ->
                croppedPhoto = cropped
                removePhoto = false
                cropSource = null
            }
        )
    }

    val nameError = ProfileRepository.validateName(name)
    val usernameError = ProfileRepository.validateUsername(username)
    val canSave = nameError == null && usernameError == null

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.common_back), tint = colors.onSurface)
            }
            Text(stringResource(R.string.profile_edit), style = MaterialTheme.typography.headlineSmall)
        }

        // Fotoğraf
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ProfileAvatar(
                photo = shownPhoto,
                url = shownUrl,
                name = name.ifBlank { ProfileRepository.name },
                size = 104.dp,
                textStyle = MaterialTheme.typography.headlineMedium
            )
            Row {
                TextButton(onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Text(stringResource(R.string.photo_change), color = colors.tertiary)
                }
                if (shownPhoto != null || shownUrl != null) {
                    TextButton(onClick = {
                        croppedPhoto = null
                        removePhoto = true
                    }) {
                        Text(stringResource(R.string.common_remove), color = colors.onSurfaceVariant)
                    }
                }
            }
            photoError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            // Gizlilik notu: sistem fotoğraf seçicisi kullanıldığı için galeriye erişilmiyor
            Text(
                text = stringResource(R.string.photo_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(ProfileRepository.NAME_MAX) },
            label = { Text(stringResource(R.string.field_name_short)) },
            singleLine = true,
            isError = nameError != null,
            supportingText = { nameError?.let { Text(it) } },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = username,
            // Kullanıcı adı: küçük harf, boşluksuz
            onValueChange = { username = it.lowercase(Locale.ROOT).replace(" ", "").take(20) },
            label = { Text(stringResource(R.string.field_username)) },
            prefix = { Text("@") },
            singleLine = true,
            isError = usernameError != null,
            supportingText = { usernameError?.let { Text(it) } },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = bio,
            onValueChange = { bio = it.take(ProfileRepository.BIO_MAX) },
            label = { Text(stringResource(R.string.field_bio)) },
            minLines = 3,
            supportingText = { Text("${bio.length}/${ProfileRepository.BIO_MAX}") },
            modifier = Modifier.fillMaxWidth()
        )

        // Öneri tercihleri (ayrı ekranda, kendi "Kaydet"i ile)
        OutlinedButton(onClick = { showPreferences = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_prefs), color = colors.onSurface)
        }

        saveError?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error)
        }

        Button(
            onClick = {
                scope.launch {
                    saving = true
                    saveError = null
                    // 1) Fotoğraf: yeni kırpılan varsa sunucuya yükle (sonra telefona da kaydet),
                    //    "Kaldır" denmişse sunucudan ve telefondan sil
                    val photo = croppedPhoto
                    var error: String? = null
                    if (photo != null) {
                        error = ProfileRepository.uploadPhoto(photoJpegBytes(photo))
                        if (error == null) {
                            val path = saveProfilePhoto(context, photo)
                            if (path != null) ProfileRepository.setPhoto(path) else photoError = photoSaveError
                            croppedPhoto = null // tekrar "Kaydet"te yeniden yüklenmesin
                        }
                    } else if (removePhoto) {
                        error = ProfileRepository.removePhoto()
                        if (error == null) removePhoto = false
                    }
                    // 2) Ad, kullanıcı adı, hakkımda
                    if (error == null) error = ProfileRepository.update(name, username, bio)
                    saving = false
                    if (error == null) onBack() else saveError = error
                }
            },
            enabled = canSave && !saving,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (saving) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(stringResource(R.string.common_save))
        }
    }
}
