package com.gidelim.app.ui.screens

import com.gidelim.app.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

// Fotoğraf kırpma ekranı: iki parmakla yakınlaştır/uzaklaştır, sürükleyerek konumla.
// Yuvarlak çerçevenin içi profil fotoğrafı olur. "Kullan" deyince kırpılmış 512x512 fotoğrafı verir.
@Composable
fun PhotoCropDialog(source: Bitmap, onCancel: () -> Unit, onDone: (Bitmap) -> Unit) {
    val image = remember(source) { source.asImageBitmap() }
    val w = source.width
    val h = source.height
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewSize by remember { mutableFloatStateOf(1f) }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false) // tam ekran
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .safeDrawingPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(R.string.crop_title), style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(
                text = stringResource(R.string.crop_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f)
            )

            // Kare kırpma alanı (ekran genişliğinde)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clipToBounds()
                    .onSizeChanged { viewSize = it.width.toFloat() }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val newZoom = (zoom * gestureZoom).coerceIn(1f, CropMath.MAX_ZOOM)
                            val (x, y) = CropMath.clampOffset(
                                offset.x + pan.x, offset.y + pan.y, w, h, viewSize, newZoom
                            )
                            zoom = newZoom
                            offset = Offset(x, y)
                        }
                    }
            ) {
                val view = size.width
                val s = CropMath.scale(w, h, view, zoom)
                val (left, top) = CropMath.topLeft(w, h, view, zoom, offset.x, offset.y)
                drawImage(
                    image = image,
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize((w * s).roundToInt(), (h * s).roundToInt())
                )
                // Çerçevenin dışını karart
                val outside = Path().apply {
                    addRect(Rect(0f, 0f, view, view))
                    addOval(Rect(0f, 0f, view, view))
                    fillType = PathFillType.EvenOdd
                }
                drawPath(outside, Color.Black.copy(alpha = 0.6f))
                drawCircle(Color.White, radius = view / 2, style = Stroke(width = 2.dp.toPx()))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.friends_cancel_short), color = Color.White) }
                Button(onClick = {
                    val r = CropMath.cropRect(w, h, viewSize, zoom, offset.x, offset.y)
                    val cropped = Bitmap.createBitmap(source, r.left, r.top, r.size, r.size)
                    onDone(Bitmap.createScaledBitmap(cropped, PHOTO_SIZE, PHOTO_SIZE, true))
                }) {
                    Text(stringResource(R.string.crop_use))
                }
            }
        }
    }
}
