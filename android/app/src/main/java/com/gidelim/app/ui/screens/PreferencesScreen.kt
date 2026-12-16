package com.gidelim.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.Category
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FreeTime
import com.gidelim.app.data.PRICE_MAX
import com.gidelim.app.data.PRICE_STEP
import com.gidelim.app.data.priceLimitOrNull
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.UserPreferences
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// "Tercihlerin": öneriler için bütçe, sevmediğin türler, boş zaman, öğrenci ve
// erişilebilir mekân tercihi. Sunucudaki profile kaydedilir.
// İki yerde kullanılıyor:
//  - Kayıttan sonra, ilgi alanlarından hemen sonra (isOnboarding = true): geri butonu yok, "Şimdilik atla" var.
//  - Ayarlar / Profili düzenle'den (isOnboarding = false): geri butonu var.
// Erişilebilirlik bir tercih: engellilik ya da sağlık sorusu sorulmaz (KVKK).
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class) // RangeSlider bazı sürümlerde deneysel
@Composable
fun PreferencesScreen(isOnboarding: Boolean, onDone: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val start = ProfileRepository.preferences
    val interests = EventRepository.getInterests()

    // Kaydet'e basılana kadar seçimler sadece bu ekranda tutuluyor.
    var budgetMin by remember { mutableIntStateOf(start.budgetMin ?: 0) }
    var budgetMax by remember { mutableIntStateOf(start.budgetMax ?: PRICE_MAX) }
    var disliked by remember { mutableStateOf(start.disliked - interests.toSet()) }
    var freeTime by remember { mutableStateOf(start.freeTime) }
    var student by remember { mutableStateOf(start.isStudent) }
    var accessible by remember { mutableStateOf(start.prefersAccessible) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!isOnboarding) BackButton(onClick = onBack)

        Text(
            text = stringResource(R.string.prefs_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(text = stringResource(R.string.prefs_text), style = MaterialTheme.typography.bodyLarge)

        // Alanlar (liste uzayabilir: kaydırılabilir, buton altta sabit)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Bütçe: iki uçlu kaydırıcı (50 ₺ adımlarla). Sol uç 0 = alt sınır yok, sağ uç 1000+ = üst sınır yok.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.prefs_budget), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(
                        text = if (budgetMin == 0 && budgetMax >= PRICE_MAX) stringResource(R.string.prefs_no_limit)
                               else priceRangeText(budgetMin, budgetMax),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                RangeSlider(
                    value = budgetMin.toFloat()..budgetMax.toFloat(),
                    onValueChange = { range ->
                        budgetMin = (range.start / PRICE_STEP).roundToInt() * PRICE_STEP
                        budgetMax = (range.endInclusive / PRICE_STEP).roundToInt() * PRICE_STEP
                    },
                    valueRange = 0f..PRICE_MAX.toFloat(),
                    steps = PRICE_MAX / PRICE_STEP - 1
                )
            }

            // Sevmediğin türler: ilgi alanı olarak seçilenler burada seçilemez
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.prefs_disliked), style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Category.entries.forEach { c ->
                        val on = c in disliked
                        FilterChip(
                            selected = on,
                            enabled = c !in interests,
                            onClick = { disliked = if (on) disliked - c else disliked + c },
                            label = { Text(c.label) }
                        )
                    }
                }
                if (interests.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.prefs_disliked_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            // Boş zamanların
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.prefs_free_time), style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FreeTime.entries.forEach { t ->
                        val on = t in freeTime
                        FilterChip(
                            selected = on,
                            onClick = { freeTime = if (on) freeTime - t else freeTime + t },
                            label = { Text(t.label) }
                        )
                    }
                }
            }

            // Öğrenci / erişilebilir mekân
            PreferenceSwitch(
                title = stringResource(R.string.pref_student),
                subtitle = stringResource(R.string.pref_student_desc),
                checked = student,
                onChange = { student = it }
            )
            PreferenceSwitch(
                title = stringResource(R.string.pref_accessible),
                subtitle = stringResource(R.string.pref_accessible_desc),
                checked = accessible,
                onChange = { accessible = it }
            )
        }

        error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error) }

        Button(
            onClick = {
                val prefs = UserPreferences(
                    budgetMin = budgetMin.takeIf { it > 0 },
                    budgetMax = priceLimitOrNull(budgetMax),
                    disliked = disliked,
                    freeTime = freeTime,
                    isStudent = student,
                    prefersAccessible = accessible
                )
                scope.launch {
                    saving = true
                    error = ProfileRepository.savePreferences(prefs)
                    saving = false
                    if (error == null) onDone()
                }
            },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (saving) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(stringResource(if (isOnboarding) R.string.common_continue else R.string.common_save))
        }
        if (isOnboarding) {
            TextButton(onClick = onDone, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.prefs_skip), color = colors.onSurfaceVariant)
            }
        }
    }
}

// Başlık + soluk açıklama + sağda anahtar
@Composable
private fun PreferenceSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
