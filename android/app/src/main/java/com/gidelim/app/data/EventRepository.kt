package com.gidelim.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import java.time.DayOfWeek
import java.time.LocalDate

// Tarih filtresi seçenekleri. label: ekranda görünen ad.
enum class DateFilter(val trLabel: String, val enLabel: String) {
    ALL("Tümü", "All"),
    THIS_WEEK("Bu hafta", "This week"),
    WEEKEND("Bu hafta sonu", "This weekend"),
    THIS_MONTH("Bu ay", "This month"),
    CUSTOM("Tarih seç", "Pick a date"); // takvimden seçilen gün ya da aralık (from / to)

    val label: String get() = localized(trLabel, enLabel)
}

// Fiyat / bütçe kaydırıcısının üst ucu; kaydırıcı en sağdaysa "Sınırsız" (sunucuya null gider)
const val PRICE_MAX = 5000
// Kaydırıcı adımı (TL)
const val PRICE_STEP = 100

// Kaydırıcının üst ucu → sunucuya giden üst sınır: en sağdaysa "Sınırsız" (null)
fun priceLimitOrNull(sliderValue: Int): Int? = sliderValue.takeIf { it < PRICE_MAX }

// Mesafe filtresi seçenekleri. km = null: sınır yok.
enum class DistanceFilter(private val trLabel: String, val km: Double?, private val enLabel: String = trLabel) {
    ALL("Tümü", null, "All"),
    KM1("1 km", 1.0),
    KM5("5 km", 5.0),
    KM10("10 km", 10.0);

    val label: String get() = localized(trLabel, enLabel)
}

// Ekranlar veriyi SADECE buradan ister.
// Etkinlikler sunucudan (Supabase) gelir: arama, filtre ve mesafe hesabını sunucu yapar.
// Sunucudan gelen her etkinlik burada (cache) tutulur; getEvent(id) anında cevap verir.
// Kullanıcının kayıtları da sunucuda: Gidiyorum, Katıldın mı?, yorumlar. Burada bir kopyası tutulur
// (ekranlar anında göstersin diye); girişte ve ilgili ekranlar açılınca sunucudan yenilenir.
object EventRepository {

    // Verinin geldiği yer. MainActivity uygulamada Supabase'i koyar; testlerde sahte veri kalır.
    var api: EventApi = FakeEventApi()

    // Sunucudan şimdiye kadar gelen etkinlikler (id → etkinlik)
    private val cache = mutableStateMapOf<Int, Event>()

    // Sunucudan okunan yorumlar (etkinlik id → yorumlar)
    private val serverReviews = mutableStateMapOf<Int, List<Review>>()

    // "Gidiyorum" denen etkinliklerin id'leri (tarihi gelmemiş + "Katıldın mı?" sorusu bekleyenler).
    // mutableStateListOf: liste değişince bunu gösteren ekranlar kendiliğinden yenilenir.
    private val goingIds = mutableStateListOf<Int>()

    // "Katıldın mı?" sorulacak etkinliklerin id'leri (sunucudan)
    private val pendingIds = mutableStateListOf<Int>()

    // "Katıldın mı?" cevapları: etkinlik id → true (katıldı) / false (katılmadı).
    // Sunucudan sadece "katıldım"lar gelir; "katılmadım" cevabı bu oturumda verildiyse burada durur.
    private val attendance = mutableStateMapOf<Int, Boolean>()

    // Kullanıcının yorumları (sunucudan)
    private val myReviews = mutableStateListOf<Review>()

    // Kullanıcının ilgi alanları. Sunucudaki profilden gelir, telefonda da saklanır.
    private val interests = mutableStateListOf<Category>()

    // Seçilen alt türler (Basketbol, Caz...). Sunucuda profiles.interest_tags'te (AuthRepository.saveInterests).
    private val subInterests = mutableStateListOf<SubInterest>()
    private var prefs: SharedPreferences? = null

    // Uygulama açılırken bir kez çağrılır (MainActivity): kayıtlı ilgi alanlarını yükler.
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("gidelim", Context.MODE_PRIVATE)
        prefs = p
        val saved = p.getString("interests", "") ?: ""
        interests.clear()
        interests.addAll(
            saved.split(",").mapNotNull { name -> Category.entries.find { it.name == name } }
        )
        val savedSubs = p.getString("sub_interests", "") ?: ""
        subInterests.clear()
        subInterests.addAll(
            savedSubs.split(",").mapNotNull { name -> SubInterest.entries.find { it.name == name } }
                .filter { it.category in interests }
        )
    }

    fun getInterests(): List<Category> = interests.toList()

    fun hasInterests(): Boolean = interests.isNotEmpty()

    // Sadece telefondaki kopyayı değiştirir; sunucuya AuthRepository.saveInterests kaydeder.
    fun setInterests(selected: Collection<Category>) {
        interests.clear()
        interests.addAll(Category.entries.filter { it in selected }) // kategori sırasını koru
        prefs?.edit()?.putString("interests", interests.joinToString(",") { it.name })?.apply()
        // Kaldırılan kategorinin türleri de gider
        if (subInterests.any { it.category !in interests }) setSubInterests(subInterests.toList())
    }

    fun getSubInterests(): List<SubInterest> = subInterests.toList()

    // Alt türleri kaydet (sadece seçili kategorilerin türleri kalır).
    fun setSubInterests(selected: Collection<SubInterest>) {
        val keep = SubInterest.entries.filter { it in selected && it.category in interests }
        subInterests.clear()
        subInterests.addAll(keep)
        prefs?.edit()?.putString("sub_interests", keep.joinToString(",") { it.name })?.apply()
    }

    // ---- Etkinlikler (sunucudan) ----

    // Sunucudan gelenleri hatırla: detay, profil listeleri, asistan kartları buradan okur.
    private fun remember(events: List<Event>): List<Event> {
        events.forEach { cache[it.id] = it }
        return events
    }

    // Tarih filtresini başlangıç / bitiş gününe çevirir (sunucu tarih aralığı bekliyor).
    fun dateRange(
        filter: DateFilter,
        today: LocalDate = LocalDate.now(),
        from: LocalDate? = null,
        to: LocalDate? = null
    ): Pair<LocalDate?, LocalDate?> {
        val endOfWeek = today.with(DayOfWeek.SUNDAY) // bu haftanın pazarı
        return when (filter) {
            DateFilter.ALL -> null to null
            DateFilter.THIS_WEEK -> today to endOfWeek
            // Bugün hafta sonuysa bugünden pazara kadar; değilse gelecek cumartesi-pazar.
            DateFilter.WEEKEND ->
                (if (today.dayOfWeek >= DayOfWeek.SATURDAY) today else today.with(DayOfWeek.SATURDAY)) to endOfWeek
            DateFilter.THIS_MONTH -> today to today.withDayOfMonth(today.lengthOfMonth())
            DateFilter.CUSTOM -> if (from == null) null to null else from to (to ?: from)
        }
    }

    // Etkinlik araması: sunucuya sorulur. Sunucu internet yoksa hata fırlatır (ekran "Bağlantı yok" der).
    // categories boşsa: tüm kategoriler. maxKm: en fazla kaç km uzaklıkta (null: sınırsız; konum yoksa uygulanmaz).
    // query: arama metni ("#caz" gibi # ile başlarsa sadece o etikete bakar).
    // from / to: dateFilter = CUSTOM iken seçilen günler (to yoksa tek gün).
    // minPrice / maxPrice (fiyat aralığı), studentDiscount, accessible: hepsi sunucuda süzülür.
    suspend fun search(
        categories: Set<Category> = emptySet(),
        dateFilter: DateFilter = DateFilter.ALL,
        onlyFree: Boolean = false,
        maxKm: Double? = null,
        query: String = "",
        from: LocalDate? = null,
        to: LocalDate? = null,
        minPrice: Int = 0,
        maxPrice: Int? = null,
        studentDiscount: Boolean = false,
        accessible: Boolean = false
    ): List<Event> {
        // "Tarih seç" seçili ama gün seçilmemişse sonuç yok
        if (dateFilter == DateFilter.CUSTOM && from == null) return emptyList()
        val (dateFrom, dateTo) = dateRange(dateFilter, from = from, to = to)
        val origin = if (maxKm != null) LocationRepository.origin() else null
        val params = SearchParams(
            query = query.trim().ifEmpty { null },
            categories = categories,
            dateFrom = dateFrom,
            dateTo = dateTo,
            freeOnly = onlyFree,
            lat = origin?.first,
            lng = origin?.second,
            radiusKm = if (origin != null) maxKm else null,
            minPrice = minPrice.takeIf { it > 0 },
            maxPrice = maxPrice,
            studentOnly = studentDiscount,
            accessibleOnly = accessible
        )
        return remember(api.search(params))
    }

    // Aramada geçmiş etkinlikler de bulunsun (ör. yorum yazdığın konser). Arama boşsa liste boş.
    suspend fun searchPastEvents(query: String): List<Event> =
        if (query.isBlank()) emptyList()
        else remember(api.search(SearchParams(query = query.trim(), past = true)))

    // Daha önce sunucudan gelmiş bir etkinlik (yoksa null; o zaman loadEvent kullanılır).
    fun getEvent(id: Int): Event? = cache[id]

    // Etkinlik telefonda yoksa sunucudan getirir.
    suspend fun loadEvent(id: Int): Event? =
        cache[id] ?: remember(api.getEvents(listOf(id))).firstOrNull()

    // Birden fazla etkinliği sunucudan getirir; ids sırası korunur (bulunamayanlar atlanır).
    suspend fun loadEvents(ids: List<Int>): List<Event> {
        if (ids.isEmpty()) return emptyList()
        val byId = remember(api.getEvents(ids)).associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    // Etkinlik tarihi bugünden önceyse geçmiştir.
    fun isPast(event: Event): Boolean = LocalDate.parse(event.date).isBefore(LocalDate.now())

    fun getCurrentUser(): User =
        FakeData.currentUser.copy(name = ProfileRepository.name, interests = interests.toList())

    // "Senin için": sunucudaki öneri fonksiyonundan (Yankı'nın modeli gelene kadar sunucunun yedek önericisi).
    // Sıralama ve filtreler (ilgi alanı, alt tür, bütçe, sevilmeyen türler, yaş, öğrenci, erişilebilirlik)
    // sunucuda yapılır; burada sunucunun sırası aynen korunur, sadece tarihi geçmişler ayıklanır.
    suspend fun getRecommendedEvents(): List<Event> {
        val ids = api.recommendations(10)
        if (ids.isEmpty()) return emptyList()
        val byId = remember(api.getEvents(ids)).associateBy { it.id }
        return ids.mapNotNull { byId[it] } // sunucunun sırasını koru
            .filter { !isPast(it) }
            .take(5)
    }

    // ---- Etkileşim kaydı (Yankı'nın modeli bu veriyle öğrenecek) ----

    private val viewed = mutableSetOf<Int>()           // bu oturumda VIEW gönderilenler (aynısı tekrar gitmesin)
    private val pendingViews = mutableListOf<Int>()    // henüz gönderilmemiş VIEW'lar

    // Etkinlik kartı ekranda göründü. Toplanıp birkaç saniyede bir tek seferde gönderilir.
    fun recordView(eventId: Int) {
        if (viewed.add(eventId)) pendingViews.add(eventId)
    }

    // Biriken VIEW'ları gönder. Hata olursa sessizce geç (kullanıcıyı etkilemesin).
    suspend fun flushViews() {
        if (pendingViews.isEmpty()) return
        val batch = pendingViews.toList()
        pendingViews.clear()
        try {
            api.logInteractions(batch.map { it to "VIEW" })
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        }
    }

    // Etkinlik detayı açıldı.
    suspend fun recordClick(eventId: Int) {
        try {
            api.logInteractions(listOf(eventId to "CLICK"))
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        }
    }

    // ---- Kullanıcının kayıtları: sunucudan yükle ----

    // Gidiyorum, Katıldın mı?, Katıldıklarım ve yorumlarım (4 istek). İnternet yoksa hata fırlatır.
    suspend fun refreshMyEvents() {
        val going = remember(api.myGoing())
        val pending = remember(api.pendingAttendance())
        val attended = remember(api.myAttended())
        val reviews = api.myReviews()
        goingIds.clear(); goingIds.addAll((going + pending).map { it.id }.distinct())
        pendingIds.clear(); pendingIds.addAll(pending.map { it.id })
        attendance.clear(); attended.forEach { attendance[it.id] = true }
        myReviews.clear(); myReviews.addAll(reviews)
    }

    // Arka planda yenile; internet yoksa eldekiyle devam (ana sayfa, profil açılınca)
    suspend fun refreshMyEventsQuietly() {
        try {
            refreshMyEvents()
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        }
    }

    // ---- Gidiyorum ----

    fun isGoing(eventId: Int): Boolean = eventId in goingIds

    // Sunucuya yazar; olmazsa hata fırlatır (ekran "yapılamadı" der) ve hiçbir şey değişmez.
    suspend fun setGoing(eventId: Int, going: Boolean) {
        if (going == isGoing(eventId)) return
        api.setGoing(eventId, going)
        if (going) goingIds.add(eventId) else goingIds.remove(eventId)
    }

    // Profil > Gideceklerim: tarihi gelmemiş olanlar, tarih sırasıyla
    fun getGoingEvents(): List<Event> =
        goingIds.mapNotNull { cache[it] }.filter { !isPast(it) }
            .sortedWith(compareBy({ it.date }, { it.time }))

    // ---- "Katıldın mı?" ----

    // "Gidiyorum" denmiş, tarihi geçmiş ve henüz cevaplanmamış etkinlikler (en yeni önce).
    fun pendingAttendance(): List<Event> =
        pendingIds.filter { it !in attendance }.mapNotNull { cache[it] }.sortedByDescending { it.date }

    fun isPendingAttendance(eventId: Int): Boolean = pendingAttendance().any { it.id == eventId }

    // Profil > "Katıldı" sayısı
    fun attendedCount(): Int = attendance.values.count { it }

    // Profil > "Katıldıklarım": "Katıldım" dediğin etkinlikler, en yeni önce
    fun getAttendedEvents(): List<Event> =
        attendance.filterValues { it }.keys.mapNotNull { cache[it] }.sortedByDescending { it.date }

    // Cevap sunucuya gider; bir kez verilir.
    suspend fun answerAttendance(eventId: Int, attended: Boolean) {
        if (!isPendingAttendance(eventId)) return
        api.answerAttendance(eventId, attended)
        attendance[eventId] = attended
        pendingIds.remove(eventId)
    }

    // ---- Yorumlar (sunucuda) ----

    // Etkinliğin yorumlarını sunucudan getirir (detay sayfası açılınca).
    suspend fun loadReviews(eventId: Int) {
        serverReviews[eventId] = api.reviews(eventId)
    }

    // Kullanıcının yorumları, en yeniden eskiye (Profil > Yorumların)
    fun getMyReviews(): List<Review> = myReviews.sortedByDescending { it.date }

    // Kullanıcının bu etkinliğe yazdığı yorum (yoksa null)
    fun getMyReview(eventId: Int): Review? = myReviews.find { it.eventId == eventId }

    fun hasReviewed(eventId: Int): Boolean = myReviews.any { it.eventId == eventId }

    // Sadece katıldığını söylediği etkinliğe, bir kez yorum yazabilir.
    fun canReview(eventId: Int): Boolean = attendance[eventId] == true && !hasReviewed(eventId)

    // Yorum yaz / düzenle / sil: sunucuya gider, sonra yorumlar sunucudan yeniden alınır
    // (etkinliğin yorumları ve ortalama puan da güncellenir). Olmazsa hata fırlatır.
    // rating: 1-5 yıldız. Metin boş olabilir.
    suspend fun addReview(eventId: Int, rating: Int, text: String) {
        if (!canReview(eventId) || rating !in 1..5) return
        api.addReview(eventId, rating, text.trim())
        reloadReviews(eventId)
    }

    suspend fun updateReview(eventId: Int, rating: Int, text: String) {
        if (rating !in 1..5 || !hasReviewed(eventId)) return
        api.updateReview(eventId, rating, text.trim())
        reloadReviews(eventId)
    }

    // Yorumu sil. Katıldığı için sonra yeniden yorum yazabilir.
    suspend fun deleteReview(eventId: Int) {
        if (!hasReviewed(eventId)) return
        api.deleteReview(eventId)
        reloadReviews(eventId)
    }

    private suspend fun reloadReviews(eventId: Int) {
        val mine = api.myReviews()
        myReviews.clear(); myReviews.addAll(mine)
        loadReviews(eventId)
    }

    // Çıkış yapınca ya da hesap silinince: kullanıcıya ait her şey telefondan silinir
    // (ilgi alanları, Gidiyorum, katılım cevapları, yorumlar). Sonraki girişte sunucudan yeniden gelir.
    fun clearUserData() {
        goingIds.clear()
        pendingIds.clear()
        attendance.clear()
        myReviews.clear()
        interests.clear()
        subInterests.clear()
        viewed.clear()
        pendingViews.clear()
        prefs?.edit()?.remove("interests")?.remove("sub_interests")?.apply()
    }

    // Bir etkinliğin yorumları (kullanıcınınki dahil), en yeniden eskiye.
    fun getReviews(eventId: Int): List<Review> = serverReviews[eventId].orEmpty().sortedByDescending { it.date }

    // Ortalama puan; hiç yorum yoksa null. Yorumlar henüz yüklenmediyse sunucunun ortalaması.
    fun getAverageRating(eventId: Int): Double? {
        val list = serverReviews[eventId].orEmpty()
        return if (list.isNotEmpty()) list.map { it.rating }.average() else cache[eventId]?.ratingAvg
    }
}
