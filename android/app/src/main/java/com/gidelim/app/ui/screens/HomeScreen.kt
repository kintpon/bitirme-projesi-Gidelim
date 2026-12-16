// pluralStringResource eski Compose sürümlerinde "deneysel" işaretliydi; yenilerinde bu satır zararsız.
@file:OptIn(ExperimentalComposeUiApi::class)

package com.gidelim.app.ui.screens

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.gidelim.app.data.PRICE_MAX
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.PRICE_STEP
import com.gidelim.app.data.priceLimitOrNull
import com.gidelim.app.data.SettingsRepository
import com.gidelim.app.ui.theme.cardPaletteFor
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

// Seçili filtreler. Ekranın dışında tutuluyor ki
// bir etkinliğe girip geri dönünce filtreler kaybolmasın.
private object HomeFilters {
    var categories by mutableStateOf(setOf<Category>())
    var date by mutableStateOf(DateFilter.ALL)
    var onlyFree by mutableStateOf(false)
    var distance by mutableStateOf(DistanceFilter.ALL)
    var query by mutableStateOf("") // arama kutusundaki metin
    var customFrom by mutableStateOf<LocalDate?>(null) // "Tarih seç": başlangıç
    var customTo by mutableStateOf<LocalDate?>(null)   // "Tarih seç": bitiş (tek günse başlangıçla aynı)
    var priceMin by mutableStateOf(0)
    var priceMax by mutableStateOf(PRICE_MAX)          // en sağda: üst sınır yok
    var studentOnly by mutableStateOf(false)           // sadece öğrenci indirimli
    var accessibleOnly by mutableStateOf(false)        // sadece engelli erişimine uygun

    // Kaç filtre aktif: butonda "Filtrele (2)" gibi göstermek için.
    val activeCount: Int
        get() = categories.size +
            (if (date != DateFilter.ALL) 1 else 0) +
            (if (onlyFree) 1 else 0) +
            (if (priceMin > 0 || priceMax < PRICE_MAX) 1 else 0) +
            (if (studentOnly) 1 else 0) + (if (accessibleOnly) 1 else 0) +
            (if (distance != DistanceFilter.ALL) 1 else 0)

    fun clear() {
        categories = emptySet()
        date = DateFilter.ALL
        onlyFree = false
        distance = DistanceFilter.ALL
        customFrom = null
        customTo = null
        priceMin = 0
        priceMax = PRICE_MAX
        studentOnly = false
        accessibleOnly = false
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

    // Konum ayarlama akışı (açıklama → izin ya da ilçe seçimi)
    var showLocationSetup by remember { mutableStateOf(false) }
    // Ekran açılınca: izin zaten varsa konumu tazele.
    LaunchedEffect(Unit) { LocationRepository.refresh(context) }
    // Gidiyorum / "Katıldın mı?" / yorumlar sunucudan (internet yoksa eldekiler kalır)
    LaunchedEffect(Unit) { EventRepository.refreshMyEventsQuietly() }
    val attendAction = rememberServerAction()
    val showLocationBanner =
        !LocationRepository.hasLocation && !LocationRepository.hasPermission(context)

    // ---- Sunucudan gelen veriler ----
    var events by remember { mutableStateOf<List<Event>>(emptyList()) }
    var pastResults by remember { mutableStateOf<List<Event>>(emptyList()) } // aramada geçmiş etkinlikler
    var recommended by remember { mutableStateOf<List<Event>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }     // internet yok / sunucuya ulaşılamadı
    var retry by remember { mutableIntStateOf(0) }       // "Tekrar dene"ye basınca artar, arama yeniden yapılır
    val origin = LocationRepository.origin()

    // Filtre ya da arama değişince sunucuya yeniden sor.
    // Arama kutusuna yazarken her harfte değil, yazmayı bırakınca (0,4 sn) sorulur.
    LaunchedEffect(
        HomeFilters.categories, HomeFilters.date, HomeFilters.onlyFree, HomeFilters.distance,
        HomeFilters.query, HomeFilters.customFrom, HomeFilters.customTo, HomeFilters.priceMin,
        HomeFilters.priceMax, HomeFilters.studentOnly, HomeFilters.accessibleOnly, origin, retry,
        ProfileRepository.preferences.birthDate // doğum tarihi değişince yaş filtresi değişebilir
    ) {
        if (HomeFilters.query.isNotBlank()) delay(400)
        loading = true
        try {
            events = EventRepository.search(
                categories = HomeFilters.categories,
                dateFilter = HomeFilters.date,
                onlyFree = HomeFilters.onlyFree,
                maxKm = HomeFilters.distance.km,
                query = HomeFilters.query,
                from = HomeFilters.customFrom,
                to = HomeFilters.customTo,
                minPrice = HomeFilters.priceMin,
                maxPrice = priceLimitOrNull(HomeFilters.priceMax),
                studentDiscount = HomeFilters.studentOnly,
                accessible = HomeFilters.accessibleOnly
            )
            pastResults = EventRepository.searchPastEvents(HomeFilters.query)
            failed = false
        } catch (e: CancellationException) {
            throw e // filtre yine değişti, bu arama yarıda bırakıldı
        } catch (e: Exception) {
            failed = true
        }
        loading = false
    }

    // "Senin için": ilgi alanları değişince ya da "Tekrar dene"de yeniden sorulur. Hata olursa bölüm gizlenir.
    LaunchedEffect(EventRepository.getInterests(), retry, ProfileRepository.preferences.birthDate) {
        recommended = try {
            EventRepository.getRecommendedEvents()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    // Ekranda görünen kartların kaydı (VIEW) birkaç saniyede bir topluca sunucuya gider
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            EventRepository.flushViews()
        }
    }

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
                    text = stringResource(R.string.home_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                val count = HomeFilters.activeCount
                OutlinedButton(
                    onClick = { showFilters = true },
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = if (count > 0) stringResource(R.string.home_filter_count, count) else stringResource(R.string.home_filter),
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
                placeholder = { Text(stringResource(R.string.home_search_hint)) },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_search), contentDescription = null)
                },
                trailingIcon = {
                    if (searching) {
                        IconButton(onClick = { HomeFilters.query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.common_clear_search))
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
                        attendAction.run(onSuccess = { reviewingId = event.id }) {
                            EventRepository.answerAttendance(event.id, true)
                        }
                    },
                    onMissed = { attendAction.run { EventRepository.answerAttendance(event.id, false) } }
                )
            }
        }

        // Konum izni yoksa: küçük bilgi kutusu
        if (showLocationBanner) {
            item {
                LocationBanner(onAllow = { showLocationSetup = true })
            }
        }

        // "Senin için": sunucunun öneri fonksiyonundan (Yankı'nın modeli gelince oradan).
        if (recommended.isNotEmpty() && !searching) {
            item { Text(stringResource(R.string.home_for_you), style = MaterialTheme.typography.titleMedium) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recommended, key = { it.id }) { event ->
                        LaunchedEffect(event.id) { EventRepository.recordView(event.id) }
                        RecommendationCard(event = event, onClick = { onEventClick(event.id) })
                    }
                }
            }
        }

        item {
            Text(
                text = if (searching) stringResource(R.string.home_search_results) else stringResource(R.string.home_all_events),
                style = MaterialTheme.typography.titleMedium
            )
        }

        // Aramada geçmiş etkinlikler de çıkar (ör. yorum yazdığın etkinlik)
        when {
            failed -> item { ErrorView(onRetry = { retry++ }) }
            loading && events.isEmpty() -> item { LoadingView() }
            events.isEmpty() && pastResults.isEmpty() -> item { EmptyState() }
            else -> {
                // Önceki sonuçlar dururken yeni arama yapılıyorsa: ince bir çizgi
                if (loading) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                items(events, key = { it.id }) { event ->
                    LaunchedEffect(event.id) { EventRepository.recordView(event.id) }
                    EventCard(event = event, onClick = { onEventClick(event.id) })
                }
            }
        }

        if (pastResults.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.home_past_events),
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
        // skipPartiallyExpanded: panel yarım değil, içeriği kadar tam açılır.
        // Ekrana sığmazsa panelin içi kaydırılır (FilterPanel).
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

    if (showLocationSetup) {
        LocationSetup(onClose = { showLocationSetup = false })
    }
}

// Alttan açılan paneldeki filtreler. Seçimler anında uygulanır.
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun FilterPanel(resultCount: Int, onDone: () -> Unit) {
    var showCalendar by remember { mutableStateOf(false) }
    var showLocationSetup by remember { mutableStateOf(false) }
    // Küçük ekranlarda panel ekrana sığmayabilir: kaydırılabilir (alttaki butonlara inilebilsin)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Kategori: birden fazla seçilebilir. Hiçbiri seçili değilse "Tümü" seçili sayılır.
        Text(stringResource(R.string.filter_category), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = HomeFilters.categories.isEmpty(),
                onClick = { HomeFilters.categories = emptySet() },
                label = { Text(stringResource(R.string.filter_all)) }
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

        // Tarih: tek seçim. "Tarih seç" kendi takvimimizi açar (tek gün ya da aralık).
        Text(stringResource(R.string.filter_date), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateFilter.entries.filter { it != DateFilter.CUSTOM }.forEach { filter ->
                FilterChip(
                    selected = HomeFilters.date == filter,
                    onClick = { HomeFilters.date = filter },
                    label = { Text(filter.label) }
                )
            }
            val from = HomeFilters.customFrom
            FilterChip(
                selected = HomeFilters.date == DateFilter.CUSTOM,
                onClick = { showCalendar = true },
                label = {
                    Text(
                        if (HomeFilters.date == DateFilter.CUSTOM && from != null) rangeText(from, HomeFilters.customTo)
                        else DateFilter.CUSTOM.label
                    )
                }
            )
        }

        // Mesafe: sadece konum biliniyorsa seçilebilir.
        Text(stringResource(R.string.filter_distance), style = MaterialTheme.typography.titleMedium)
        val hasLocation = LocationRepository.hasLocation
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
        // Hangi konumdan ölçülüyor + değiştir
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    LocationRepository.district != null -> stringResource(R.string.filter_location_district, LocationRepository.district?.name ?: "")
                    hasLocation -> stringResource(R.string.filter_location_device)
                    else -> stringResource(R.string.filter_location_none)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { showLocationSetup = true }) {
                Text(if (hasLocation) stringResource(R.string.common_change) else stringResource(R.string.location_choose))
            }
        }

        // Fiyat: iki uçlu kaydırıcı (50 ₺ adımlarla) + "Sadece ücretsiz" kısayolu
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.filter_price), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                text = if (HomeFilters.onlyFree) stringResource(R.string.price_free) else priceRangeText(HomeFilters.priceMin, HomeFilters.priceMax),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        RangeSlider(
            value = HomeFilters.priceMin.toFloat()..HomeFilters.priceMax.toFloat(),
            onValueChange = { range ->
                HomeFilters.priceMin = (range.start / PRICE_STEP).roundToInt() * PRICE_STEP
                HomeFilters.priceMax = (range.endInclusive / PRICE_STEP).roundToInt() * PRICE_STEP
            },
            valueRange = 0f..PRICE_MAX.toFloat(),
            steps = PRICE_MAX / PRICE_STEP - 1,
            enabled = !HomeFilters.onlyFree
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Switch(
                checked = HomeFilters.onlyFree,
                onCheckedChange = { HomeFilters.onlyFree = it }
            )
            Text(stringResource(R.string.filter_only_free))
        }

        // Öğrenci indirimi / erişilebilirlik
        Text(stringResource(R.string.filter_other), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = HomeFilters.studentOnly,
                onClick = { HomeFilters.studentOnly = !HomeFilters.studentOnly },
                label = { Text(stringResource(R.string.badge_student)) }
            )
            FilterChip(
                selected = HomeFilters.accessibleOnly,
                onClick = { HomeFilters.accessibleOnly = !HomeFilters.accessibleOnly },
                label = { Text(stringResource(R.string.filter_accessible)) }
            )
        }

        // Alt butonlar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { HomeFilters.clear() }) { Text(stringResource(R.string.common_clear)) }
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = onDone) { Text(pluralStringResource(R.plurals.filter_show_results, resultCount, resultCount)) }
        }
    }

    // Kendi takvimimiz
    if (showCalendar) {
        DateRangeDialog(
            initialFrom = HomeFilters.customFrom,
            initialTo = HomeFilters.customTo,
            onApply = { from, to ->
                HomeFilters.customFrom = from
                HomeFilters.customTo = to
                HomeFilters.date = DateFilter.CUSTOM
                showCalendar = false
            },
            onDismiss = { showCalendar = false }
        )
    }

    if (showLocationSetup) {
        LocationSetup(onClose = { showLocationSetup = false })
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
                Text(stringResource(R.string.location_banner_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    text = stringResource(R.string.location_banner_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onAllow) {
                Text(stringResource(R.string.location_choose), color = MaterialTheme.colorScheme.tertiary)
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
                query.isNotEmpty() && hasFilters -> stringResource(R.string.empty_query_filters, query)
                query.isNotEmpty() -> stringResource(R.string.empty_query, query)
                else -> stringResource(R.string.empty_filters)
            },
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = stringResource(R.string.empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row {
            if (query.isNotEmpty()) {
                TextButton(onClick = { HomeFilters.query = "" }) { Text(stringResource(R.string.common_clear_search)) }
            }
            if (hasFilters) {
                TextButton(onClick = { HomeFilters.clear() }) { Text(stringResource(R.string.filter_clear_all)) }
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
                text = stringResource(R.string.attend_question_caps),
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
                Button(onClick = onAttended, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.attend_yes)) }
                OutlinedButton(onClick = onMissed, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.attend_no), color = colors.onSurface)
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
                text = upper(event.category.label),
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
            EventBadges(event, color = card.muted, modifier = Modifier.padding(top = 4.dp))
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
