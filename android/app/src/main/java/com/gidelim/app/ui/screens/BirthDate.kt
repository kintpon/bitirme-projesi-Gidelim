package com.gidelim.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.ProfileRepository
import kotlinx.coroutines.launch
import java.time.LocalDate

// Takvimdeki seçimler UTC gece yarısı (milisaniye) olarak gelir
private const val DAY_MS = 86_400_000L
private fun LocalDate.toUtcMillis(): Long = toEpochDay() * DAY_MS
private fun utcMillisToDate(ms: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(ms, DAY_MS))

// Doğum tarihi seçici (kayıt formu, doğum tarihi ekranı, Ayarlar).
// Sadece geçerli günler seçilebilir: 1900-01-01 ile "bugün 13 yaşını dolduran"ın doğduğu gün arası.
// (Aynı kurallar kaydederken ProfileRepository.validateBirthDate ile de denetlenir.)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthDateDialog(current: LocalDate?, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val max = ProfileRepository.birthDateMax()
    val min = ProfileRepository.BIRTH_DATE_MIN
    val state = rememberDatePickerState(
        initialSelectedDateMillis = current?.toUtcMillis(),
        initialDisplayedMonthMillis = (current ?: max).toUtcMillis(),
        yearRange = min.year..max.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val d = utcMillisToDate(utcTimeMillis)
                return !d.isBefore(min) && !d.isAfter(max)
            }
            override fun isSelectableYear(year: Int): Boolean = year in min.year..max.year
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onPick(utcMillisToDate(it)) } },
                enabled = state.selectedDateMillis != null
            ) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    ) {
        DatePicker(state = state)
    }
}

// Hesapta doğum tarihi yoksa (eski hesaplar, Google ile ilk giriş) girişte bir kez sorulur;
// girilmeden uygulamaya geçilmez. Kaydedilince uygulama kendiliğinden devam eder.
@Composable
fun BirthDateScreen(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    var date by remember { mutableStateOf<LocalDate?>(null) }
    var picking by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.birth_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(text = stringResource(R.string.birth_text), style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
            Text(date?.let { fullDate(it) } ?: stringResource(R.string.birth_choose), color = colors.onSurface)
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error) }
        Button(
            onClick = {
                scope.launch {
                    saving = true
                    error = ProfileRepository.saveBirthDate(date)
                    saving = false
                }
            },
            enabled = !saving && date != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (saving) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(stringResource(R.string.common_save))
        }
    }

    if (picking) {
        BirthDateDialog(
            current = date,
            onPick = { date = it; error = null; picking = false },
            onDismiss = { picking = false }
        )
    }
}
