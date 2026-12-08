package com.gidelim.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.AppTheme
import com.gidelim.app.data.SettingsRepository
import com.gidelim.app.ui.theme.swatchesFor

// Görünüm ekranı: hazır temalar + kilitli "Kendi temanı oluştur" (Premium).
// Tema seçilince anında uygulanır ve kaydedilir.
@Composable
fun ThemeScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    var showPremiumInfo by remember { mutableStateOf(false) }
    val current = SettingsRepository.theme

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.common_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(stringResource(R.string.settings_appearance), style = MaterialTheme.typography.headlineSmall)
        }
        Text(
            text = stringResource(R.string.theme_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        AppTheme.entries.forEach { theme ->
            ThemeCard(
                theme = theme,
                selected = theme == current,
                onClick = { SettingsRepository.updateTheme(theme) }
            )
        }

        PremiumCard(onClick = { showPremiumInfo = true })
    }

    if (showPremiumInfo) {
        AlertDialog(
            onDismissRequest = { showPremiumInfo = false },
            confirmButton = {
                TextButton(onClick = { showPremiumInfo = false }) { Text(stringResource(R.string.common_ok)) }
            },
            title = { Text(stringResource(R.string.premium_name)) },
            text = { Text(stringResource(R.string.premium_text)) }
        )
    }
}

// Tek bir tema kartı: renk daireleri + ad + açıklama + seçim düğmesi.
@Composable
private fun ThemeCard(theme: AppTheme, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) colors.primary else colors.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Swatches(theme)
            Column(modifier = Modifier.weight(1f)) {
                Text(theme.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = theme.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}

// Üst üste binen 3 renk dairesi.
@Composable
private fun Swatches(theme: AppTheme) {
    val ring = MaterialTheme.colorScheme.surface
    val swatches = swatchesFor(theme)
    // Daire sayısına göre genişlik: 30dp + her ek daire için 20dp
    Box(modifier = Modifier.size(width = (30 + 20 * (swatches.size - 1)).dp, height = 30.dp)) {
        swatches.forEachIndexed { i, c ->
            Box(
                modifier = Modifier
                    .offset(x = (20 * i).dp)
                    .size(30.dp)
                    .border(2.dp, ring, CircleShape)
                    .background(c, CircleShape)
            )
        }
    }
}

// Kilitli Premium kartı.
@Composable
private fun PremiumCard(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.background,
        border = BorderStroke(1.5.dp, colors.outline),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(0.85f)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 50.dp, height = 30.dp)
                    .background(colors.secondaryContainer, RoundedCornerShape(50)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = stringResource(R.string.premium_locked),
                    tint = colors.onSecondaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.premium_custom_theme), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.premium_unlocks),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .background(colors.primary, RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = stringResource(R.string.premium_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onPrimary
                )
            }
        }
    }
}
