package com.gidelim.app.ui.screens

import com.gidelim.app.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import java.io.File

// Profil fotoğrafı yardımcıları.
// Seçilen fotoğraf önce kırpma ekranında ayarlanır (PhotoCropDialog), sonra 512x512 olarak
// uygulamanın kendi klasörüne (profile.jpg) kaydedilir. Böylece az yer kaplar ve galeriden silinse bile durur.

const val PHOTO_SIZE = 512

// Kırpma ekranında net görünsün diye seçilen fotoğraf bu boyuta kadar açılır
const val CROP_SOURCE_SIZE = 1600

// Seçilen fotoğrafı küçültür ve telefon yan çekildiyse düz çevirir.
fun decodePhoto(context: Context, uri: Uri, maxSize: Int = PHOTO_SIZE): Bitmap? = runCatching {
    val resolver = context.contentResolver

    // 1) Önce sadece boyutunu oku
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxSize && bounds.outHeight / (sample * 2) >= maxSize) sample *= 2

    // 2) Küçültülmüş hâlini aç
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: return@runCatching null

    // 3) Fotoğrafın yönü (telefon dik/yan çekilmiş olabilir)
    val orientation = resolver.openInputStream(uri)?.use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } ?: ExifInterface.ORIENTATION_NORMAL
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) bitmap
    else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
}.getOrNull()

// Fotoğrafı sunucuya göndermek için JPEG baytlarına çevirir.
fun photoJpegBytes(bitmap: Bitmap): ByteArray =
    java.io.ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

// Kırpılmış fotoğrafı profile.jpg olarak kaydeder; dosya yolunu döndürür (hata olursa null).
fun saveProfilePhoto(context: Context, bitmap: Bitmap): String? {
    return runCatching {
        val file = File(context.filesDir, "profile.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        file.absolutePath
    }.getOrNull()
}

fun deleteProfilePhoto(context: Context) {
    File(context.filesDir, "profile.jpg").delete()
}

// Kayıtlı fotoğrafı ekranda göstermek için açar.
fun loadProfilePhoto(path: String): ImageBitmap? =
    runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()

// Yuvarlak profil resmi: telefondaki fotoğraf (photo) varsa o, yoksa sunucudaki adres (url, Coil ile
// indirilir ve telefonda saklanır), o da yoksa baş harfler.
@Composable
fun ProfileAvatar(
    photo: ImageBitmap?,
    name: String,
    url: String? = null,
    size: Dp,
    textStyle: TextStyle,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .then(modifier) // ör. tıklama: dalga efekti de yuvarlak kalsın
            .background(colors.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = stringResource(R.string.photo_profile),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = stringResource(R.string.photo_profile),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(text = initials(name), style = textStyle, color = colors.onSecondaryContainer)
        }
    }
}

// "Örnek Kullanıcı" → "ÖK"
fun initials(name: String): String =
    name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
