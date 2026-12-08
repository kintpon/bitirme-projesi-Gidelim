package com.gidelim.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gidelim.app.R
import java.time.LocalDate
import java.time.YearMonth


// Kendi takvimimiz (Android'in hazır takvimi yerine, uygulamanın renkleri ve fontlarıyla).
// Önce "Tek gün" ya da "Aralık" seçilir, sonra güne/günlere dokunulur. Geçmiş günler seçilemez.
@Composable
fun DateRangeDialog(
    initialFrom: LocalDate?,
    initialTo: LocalDate?,
    onApply: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    var mode by remember {
        mutableStateOf(
            if (initialFrom != null && initialTo != null && initialTo != initialFrom) DatePickMode.RANGE
            else DatePickMode.SINGLE
        )
    }
    var start by remember { mutableStateOf(initialFrom) }
    var end by remember { mutableStateOf(initialTo) }
    var month by remember { mutableStateOf(YearMonth.from(initialFrom ?: today)) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.surface) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(stringResource(R.string.date_pick_title), style = MaterialTheme.typography.titleLarge)

                // Tek gün | Aralık
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.background, RoundedCornerShape(50))
                        .padding(4.dp)
                ) {
                    for (m in DatePickMode.entries) {
                        val sel = m == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) colors.primary else Color.Transparent)
                                .clickable {
                                    mode = m
                                    // Tek güne geçince bitiş = başlangıç; aralığa geçince bitiş yeniden seçilir
                                    end = if (m == DatePickMode.SINGLE) start else null
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (m == DatePickMode.SINGLE) stringResource(R.string.date_single) else stringResource(R.string.date_range),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (sel) colors.onPrimary else colors.onSurfaceVariant
                            )
                        }
                    }
                }

                // Ay başlığı: < Aralık 2026 >
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val canGoBack = month > YearMonth.from(today)
                    IconButton(onClick = { month = month.minusMonths(1) }, enabled = canGoBack) {
                        Icon(
                            painterResource(R.drawable.ic_chevron_left),
                            contentDescription = stringResource(R.string.date_prev_month),
                            tint = colors.onSurface,
                            modifier = Modifier.alpha(if (canGoBack) 1f else 0.3f)
                        )
                    }
                    Text(
                        text = monthTitle(month),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { month = month.plusMonths(1) }) {
                        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = stringResource(R.string.date_next_month), tint = colors.onSurface)
                    }
                }

                // Gün adları
                Row {
                    weekDayLabels().forEach {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Günler
                Column {
                    CalendarMath.monthGrid(month).chunked(7).forEach { week ->
                        Row {
                            week.forEach { day ->
                                Box(modifier = Modifier.weight(1f).aspectRatio(1f)) {
                                    if (day != null) {
                                        DayCell(
                                            day = day,
                                            isPast = day.isBefore(today),
                                            isToday = day == today,
                                            isEdge = day == start || day == end,
                                            inBand = CalendarMath.inRange(day, start, end),
                                            onClick = {
                                                val (newStart, newEnd) = CalendarMath.select(mode, start, end, day)
                                                start = newStart; end = newEnd
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Seçimin özeti
                val s = start
                Text(
                    text = when {
                        s == null -> if (mode == DatePickMode.SINGLE) stringResource(R.string.date_pick_day) else stringResource(R.string.date_pick_start)
                        mode == DatePickMode.SINGLE -> longDate(s.toString())
                        end == null -> stringResource(R.string.date_pick_end, dayMonth(s))
                        else -> rangeText(s, end)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel), color = colors.onSurfaceVariant) }
                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = { s?.let { onApply(it, end ?: it) } },
                        enabled = s != null
                    ) { Text(stringResource(R.string.common_apply)) }
                }
            }
        }
    }
}

// Tek gün kutusu: seçilen uçlar dolu yuvarlak, aradaki günler bant, bugün halka, geçmiş günler soluk.
@Composable
private fun DayCell(
    day: LocalDate,
    isPast: Boolean,
    isToday: Boolean,
    isEdge: Boolean,
    inBand: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (inBand && !isEdge) colors.secondaryContainer else Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp)
                .clip(CircleShape)
                .background(if (isEdge) colors.primary else Color.Transparent)
                .then(if (isToday && !isEdge) Modifier.border(1.dp, colors.primary, CircleShape) else Modifier)
                .clickable(enabled = !isPast, onClick = onClick)
                .alpha(if (isPast) 0.35f else 1f),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${day.dayOfMonth}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isEdge || isToday) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    isEdge -> colors.onPrimary
                    inBand -> colors.onSecondaryContainer
                    else -> colors.onSurface
                }
            )
        }
    }
}
