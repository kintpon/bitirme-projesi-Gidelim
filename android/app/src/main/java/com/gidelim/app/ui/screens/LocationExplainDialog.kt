package com.gidelim.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gidelim.app.R
import com.gidelim.app.data.LocationRepository

private enum class LocationStep { EXPLAIN, WAITING, PICK, PICK_DENIED }

// Konum ayarlama akışı (ana sayfadaki kutu, filtre paneli ve Ayarlar buradan açar):
// önce neden istediğimizi anlatan pencere → "Konumumu kullan" Android'in izin penceresini açar,
// izin verilmezse ilçe seçme ekranına geçilir. "İlçe seç" doğrudan ilçe ekranını açar.
@Composable
fun LocationSetup(onClose: () -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(LocationStep.EXPLAIN) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) {
            LocationRepository.useDeviceLocation(context)
            onClose()
        } else {
            step = LocationStep.PICK_DENIED
        }
    }

    when (step) {
        LocationStep.EXPLAIN -> LocationExplainDialog(
            onUseLocation = {
                step = LocationStep.WAITING // Android'in penceresi açıkken bizimki gizlensin
                launcher.launch(LocationRepository.permissions)
            },
            onPickDistrict = { step = LocationStep.PICK },
            onDismiss = onClose
        )
        LocationStep.WAITING -> Unit
        LocationStep.PICK, LocationStep.PICK_DENIED -> DistrictPickerScreen(
            message = if (step == LocationStep.PICK_DENIED) stringResource(R.string.location_denied) else null,
            onPick = {
                LocationRepository.chooseDistrict(it)
                onClose()
            },
            onDismiss = onClose
        )
    }
}

// "Konumunu neden istiyoruz?" penceresi
@Composable
private fun LocationExplainDialog(
    onUseLocation: () -> Unit,
    onPickDistrict: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.surface) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(colors.secondaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_location),
                        contentDescription = null,
                        tint = colors.primary
                    )
                }
                Text(
                    text = stringResource(R.string.location_why_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.location_why_text),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.location_why_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(onClick = onUseLocation, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(stringResource(R.string.location_use_device))
                }
                OutlinedButton(onClick = onPickDistrict, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.location_pick_district))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_not_now)) }
            }
        }
    }
}
