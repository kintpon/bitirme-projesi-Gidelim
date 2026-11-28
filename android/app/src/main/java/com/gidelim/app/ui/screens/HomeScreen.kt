package com.gidelim.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.Category
import com.gidelim.app.data.DateFilter
import com.gidelim.app.data.DistanceFilter
import com.gidelim.app.data.Event
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.LocationRepository
import com.gidelim.app.data.SettingsRepository
import com.gidelim.app.ui.theme.cardPaletteFor
import java.time.LocalDate
import java.util.Locale

// Seçili filtreler. Ekranın dışında tutuluyor ki
// bir etkinliğe girip geri dönünce filtreler kaybolmasın.
private object HomeFilters {
    var categories by mutableStateOf(setOf<Category>())
    var date by mutableStateOf(DateFilter.ALL)
    var onlyFree by mutableStateOf(false)
    var distance by mutableStateOf(DistanceFilter.ALL)
    var query by mutableStateOf("") // arama kutusundaki metin

    // Kaç filtre aktif: butonda "Filtrele (2)" gibi göstermek için.
    val activeCount: Int
        get() = categories.size +
            (if (date != DateFilter.ALL) 1 else 0) +
            (if (onlyFree) 1 else 0) +
            (if (distance != DistanceFilter.ALL) 1 else 0)

    fun clear() {
        categories = emptySet()
        date = DateFilter.ALL
        onlyFree = false
        distance = DistanceFilter.ALL
    }
}

// Etkinlik detayında bir etikete (#caz) basınca ana sayfada o etiketi arar.
fun searchTag(tag: String) {
    HomeFilters.query = "#$tag"
}

// Ana sayfa: başlık + "Filtrele" butonu + arama + etkinlik listesi.
// Filtreler, butona basınca alttan açılan panelde.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onEventClick: (Int) -> Unit, modifier: Modifier = Modifier) {
    var showFilters by remember { mutableStateOf(false) }
    var reviewingId by remember { mutableStateOf<Int?>(null) } // yorum paneli açık olan etkinlik
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val searching = HomeFilters.query.isNotBlank()

    // Konum izni penceresi. İzin verilirse konumu hemen al.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) LocationRepository.refresh(context)
    }
    // Ekran açılınca: izin zaten varsa konumu tazele.
    LaunchedEffect(Unit) { LocationRepository.refresh(context) }
    val showLocationBanner =
        LocationRepository.userLocation == null && !LocationRepository.hasPermission(context)

    val events = EventRepository.getEvents(
        categories = HomeFilters.categories,
        dateFilter = HomeFilters.date,
        onlyFree = HomeFilters.onlyFree,
        maxKm = HomeFilters.distance.km,
        query = HomeFilters.query
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bugün ne yapsak?",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                val count = HomeFilters.activeCount
                OutlinedButton(
                    onClick = { showFilters = true },
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = if (count > 0) "Filtrele ($count)" else "Filtrele",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Arama kutusu
        item {
            OutlinedTextField(
                value = HomeFilters.query,
                onValueChange = { HomeFilters.query = it },
                placeholder = { Text("Etkinlik, mekân ya da semt ara") },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_search), contentDescription = null)
                },
                trailingIcon = {
                    if (searching) {
                        IconButton(onClick = { HomeFilters.query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "Aramayı temizle")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // "Katıldın mı?": gidileceği söylenen ama tarihi geçmiş etkinlikler
        if (!searching) {
            items(EventRepository.pendingAttendance(), key = { "attend-${it.id}" }) { event ->
                AttendanceCard(
                    event = event,
                    onOpen = { onEventClick(event.id) },
                    onAttended = {
                        EventRepository.answerAttendance(event.id, true)
                        reviewingId = event.id
                    },
                    onMissed = { EventRepository.answerAttendance(event.id, false) }
                )
            }
        }

        // Konum izni yoksa: küçük bilgi kutusu
        if (showLocationBanner) {
            item {
                LocationBanner(onAllow = { permissionLauncher.launch(LocationRepository.permissions) })
            }
        }

        // "Senin için": şimdilik ilgi alanlarına göre, ileride ML modelinden.
        val recommended = EventRepository.getRecommendedEvents()
        if (recommended.isNotEmpty() && !searching) {
            item { Text("Senin için", style = MaterialTheme.typography.titleMedium) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recommended, key = { it.id }) { event ->
                        RecommendationCard(event = event, onClick = { onEventClick(event.id) })
                    }
                }
            }
        }

        item {
            Text(
                text = if (searching) "Arama sonuçları" else "Tüm etkinlikler",
                style = MaterialTheme.typography.titleMedium
            )
        }

        // Aramada geçmiş etkinlikler de çıkar (ör. yorum yazdığın etkinlik)
        val pastResults = EventRepository.searchPastEvents(HomeFilters.query)

        if (events.isEmpty() && pastResults.isEmpty()) {
            item { EmptyState() }
        } else {
            items(events, key = { it.id }) { event ->
                EventCard(event = event, onClick = { onEventClick(event.id) })
            }
        }

        if (pastResults.isNotEmpty()) {
            item {
                Text(
                    text = "Geçmiş etkinlikler",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(pastResults, key = { "past-${it.id}" }) { event ->
                EventCard(event = event, onClick = { onEventClick(event.id) })
            }
        }
    }

    // Yorum paneli ("Katıldım" deyince açılır)
    reviewingId?.let { id ->
        EventRepository.getEvent(id)?.let { event ->
            ReviewSheet(event = event, onDismiss = { reviewingId = null })
        }
    }

    if (showFilters) {
        // skipPartiallyExpanded: panel yarım değil, içeriği kadar tam açılır;
        // böylece alttaki "N etkinliği göster" butonu kaydırmadan görünür.
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilters = false },
            sheetState = sheetState
        ) {
            FilterPanel(
                resultCount = events.size,
                onDone = { showFilters = false }
            )
        }
    }
}

// Alttan açılan paneldeki filtreler. Seçimler anında uygulanır.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterPanel(resultCount: Int, onDone: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Kategori: birden fazla seçilebilir. Hiçbiri seçili değilse "Tümü" seçili sayılır.
        Text("Kategori", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = HomeFilters.categories.isEmpty(),
                onClick = { HomeFilters.categories = emptySet() },
                label = { Text("Tümü") }
            )
            Category.entries.forEach { category ->
                val selected = category in HomeFilters.categories
                FilterChip(
                    selected = selected,
                    onClick = {
                        HomeFilters.categories =
                            if (selected) HomeFilters.categories - category
                            else HomeFilters.categories + category
                    },
                    label = { Text(category.label) }
                )
            }
        }

        // Tarih: tek seçim.
        Text("Tarih", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateFilter.entries.forEach { filter ->
                FilterChip(
                    selected = HomeFilters.date == filter,
                    onClick = { HomeFilters.date = filter },
                    label = { Text(filter.label) }
                )
            }
        }

        // Mesafe: sadece konum biliniyorsa seçilebilir.
        Text("Mesafe", style = MaterialTheme.typography.titleMedium)
        val hasLocation = LocationRepository.userLocation != null
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DistanceFilter.entries.forEach { filter ->
                FilterChip(
                    selected = HomeFilters.distance == filter,
                    onClick = { HomeFilters.distance = filter },
                    label = { Text(filter.label) },
                    enabled = hasLocation || filter == DistanceFilter.ALL
                )
            }
        }
        if (!hasLocation) {
            Text(
                text = "Konum izni verince kullanılabilir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Fiyat
        Text("Fiyat", style = MaterialTheme.typography.titleMedium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Switch(
                checked = HomeFilters.onlyFree,
                onCheckedChange = { HomeFilters.onlyFree = it }
            )
            Text("Sadece ücretsiz")
        }

        // Alt butonlar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { HomeFilters.clear() }) { Text("Temizle") }
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = onDone) { Text("$resultCount etkinliği göster") }
        }
    }
}

// Konum izni isteyen bilgi kutusu.
@Composable
private fun LocationBanner(onAllow: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_location),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(end = 12.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("Yakınındakileri gör", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Etkinliklerin sana uzaklığını görmek için konumunu paylaş.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onAllow) {
                Text("İzin ver", color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

// Arama ya da filtrelere uyan etkinlik yoksa gösterilir.
@Composable
private fun EmptyState() {
    val query = HomeFilters.query.trim()
    val hasFilters = HomeFilters.activeCount > 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = when {
                query.isNotEmpty() && hasFilters -> "\"$query\" için bu filtrelerle etkinlik bulunamadı."
                query.isNotEmpty() -> "\"$query\" için etkinlik bulunamadı."
                else -> "Bu filtrelere uygun etkinlik yok."
            },
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = "Başka bir kelime dene ya da filtreleri gevşet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row {
            if (query.isNotEmpty()) {
                TextButton(onClick = { HomeFilters.query = "" }) { Text("Aramayı temizle") }
            }
            if (hasFilters) {
                TextButton(onClick = { HomeFilters.clear() }) { Text("Filtreleri temizle") }
            }
        }
    }
}

// "Katıldın mı?" kartı. Katıldım → yorum paneli açılır; Katılmadım → kart kaybolur.
@Composable
private fun AttendanceCard(event: Event, onOpen: () -> Unit, onAttended: () -> Unit, onMissed: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "KATILDIN MI?",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.tertiary
            )
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.clickable(onClick = onOpen)
            )
            Text(
                text = "${shortDate(event.date)} · ${event.venue}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Button(onClick = onAttended, modifier = Modifier.weight(1f)) { Text("Katıldım") }
                OutlinedButton(onClick = onMissed, modifier = Modifier.weight(1f)) {
                    Text("Katılmadım", color = colors.onSurface)
                }
            }
        }
    }
}

// Listedeki tek bir etkinlik kartı: üstte görsel alanı, altta bilgiler.
// Görsel alanı şimdilik düz renk; etkinlik fotoğrafları gelince buraya konacak.
@OptIn(ExperimentalMaterial3Api::class) // tıklanabilir Card bazı sürümlerde deneysel
@Composable
fun EventCard(event: Event, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val card = cardPaletteFor(SettingsRepository.theme, colors)
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = card.container, contentColor = card.text),
        modifier = Modifier.fillMaxWidth()
    ) {
        EventImage(
            event = event,
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
        )
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = event.category.label.uppercase(TR),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = card.category
            )
            Text(text = event.title, style = MaterialTheme.typography.titleMedium, color = card.text)
            Text(
                text = buildString {
                    append("${event.venue} · ${event.district}")
                    LocationRepository.distanceKm(event.lat, event.lng)?.let {
                        append(" · ${LocationRepository.distanceText(it)}")
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = card.muted
            )
            Text(
                text = "${shortDate(event.date)} · ${event.time} · ${priceText(event.price)}",
                style = MaterialTheme.typography.labelMedium,
                color = card.muted
            )
        }
    }
}

// "Senin için" bölümündeki küçük kart.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecommendationCard(event: Event, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val card = cardPaletteFor(SettingsRepository.theme, colors)
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = card.container, contentColor = card.text),
        modifier = Modifier.width(200.dp)
    ) {
        EventImage(
            event = event,
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        )
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                color = card.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${shortDate(event.date)} · ${event.district}",
                style = MaterialTheme.typography.bodySmall,
                color = card.muted
            )
        }
    }
}

// ---- Biçimlendirme yardımcıları ----

private val TR = Locale.forLanguageTag("tr")
private val SHORT_MONTHS = listOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")
private val LONG_MONTHS = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
private val DAYS = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")

// "2026-11-29" → "Bugün", "Yarın" ya da "29 Kas"
fun shortDate(date: String): String {
    val d = LocalDate.parse(date)
    val today = LocalDate.now()
    return when (d) {
        today -> "Bugün"
        today.plusDays(1) -> "Yarın"
        else -> "${d.dayOfMonth} ${SHORT_MONTHS[d.monthValue - 1]}"
    }
}

// "2026-11-29" → "29 Kasım Pazar"
fun longDate(date: String): String {
    val d = LocalDate.parse(date)
    return "${d.dayOfMonth} ${LONG_MONTHS[d.monthValue - 1]} ${DAYS[d.dayOfWeek.value - 1]}"
}

// 0 TL ise "Ücretsiz", değilse "350 ₺" gibi yazar.
fun priceText(price: Int): String = if (price == 0) "Ücretsiz" else "$price ₺"
