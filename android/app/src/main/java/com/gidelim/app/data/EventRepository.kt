package com.gidelim.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

// Tarih filtresi seçenekleri. label: ekranda görünen ad.
enum class DateFilter(val label: String) {
    ALL("Tümü"),
    THIS_WEEK("Bu hafta"),
    WEEKEND("Bu hafta sonu"),
    THIS_MONTH("Bu ay")
}

// Mesafe filtresi seçenekleri. km = null: sınır yok.
enum class DistanceFilter(val label: String, val km: Double?) {
    ALL("Tümü", null),
    KM1("1 km", 1.0),
    KM5("5 km", 5.0),
    KM10("10 km", 10.0)
}

// Ekranlar veriyi SADECE buradan ister.
// Backend API hazır olunca yalnızca bu dosyanın içi değişecek, ekranlar aynı kalacak.
object EventRepository {

    // "Gidiyorum" denen etkinliklerin id'leri.
    // Şimdilik bellekte tutuluyor: uygulama kapanınca sıfırlanır.
    // Backend gelince (adım 14) bu bilgi sunucuya kaydedilecek.
    // mutableStateListOf: liste değişince bunu gösteren ekranlar kendiliğinden yenilenir.
    // 13 ve 14: örnek geçmiş etkinlikler ("Katıldın mı?" sorusunu görebilmek için).
    private val goingIds = mutableStateListOf(13, 14)

    // "Katıldın mı?" cevapları: etkinlik id → true (katıldı) / false (katılmadı).
    private val attendance = mutableStateMapOf<Int, Boolean>()

    // Kullanıcının bu uygulamada yazdığı yorumlar (şimdilik bellekte).
    private val myReviews = mutableStateListOf<Review>()

    private val TR = Locale.forLanguageTag("tr")

    // Kullanıcının ilgi alanları. Telefonun hafızasına (SharedPreferences) kaydediliyor,
    // uygulama kapanıp açılınca da duruyor. Backend gelince sunucuya taşınacak.
    private val interests = mutableStateListOf<Category>()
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
    }

    fun getInterests(): List<Category> = interests.toList()

    fun hasInterests(): Boolean = interests.isNotEmpty()

    fun setInterests(selected: Set<Category>) {
        interests.clear()
        interests.addAll(Category.entries.filter { it in selected }) // kategori sırasını koru
        prefs?.edit()?.putString("interests", interests.joinToString(",") { it.name })?.apply()
    }

    // Etkinlikleri filtreleyip tarihe göre sıralı döndürür.
    // categories boşsa: tüm kategoriler. maxKm: en fazla kaç km uzaklıkta (null: sınırsız).
    // query: arama metni ("#caz" gibi # ile başlarsa sadece o etikete bakar).
    fun getEvents(
        categories: Set<Category> = emptySet(),
        dateFilter: DateFilter = DateFilter.ALL,
        onlyFree: Boolean = false,
        maxKm: Double? = null,
        query: String = ""
    ): List<Event> {
        val today = LocalDate.now()
        return FakeData.events
            .filter { matchesQuery(it, query) }
            .filter { categories.isEmpty() || it.category in categories }
            .filter { matchesDate(LocalDate.parse(it.date), dateFilter, today) }
            .filter { !onlyFree || it.price == 0 }
            // Mesafe: konum bilinmiyorsa filtre uygulanmaz
            .filter { e -> maxKm == null || (LocationRepository.distanceKm(e.lat, e.lng)?.let { it <= maxKm } ?: true) }
            .sortedWith(compareBy({ it.date }, { it.time }))
    }

    // Arama: etkinlik adı, mekân, semt, kategori ya da etiketlerde geçiyor mu?
    // "#caz" yazılırsa sadece etiketi tam "caz" olanlar.
    private fun matchesQuery(e: Event, query: String): Boolean {
        val q = normalizeText(query.trim())
        if (q.isEmpty()) return true
        if (q.startsWith("#")) return e.tags.any { normalizeText(it) == q.drop(1) }
        return listOf(e.title, e.venue, e.district, e.category.label, *e.tags.toTypedArray())
            .any { normalizeText(it).contains(q) }
    }



    // Bir tarihin seçilen tarih filtresine uyup uymadığı.
    private fun matchesDate(date: LocalDate, filter: DateFilter, today: LocalDate): Boolean {
        val endOfWeek = today.with(DayOfWeek.SUNDAY) // bu haftanın pazarı
        return when (filter) {
            DateFilter.ALL -> true
            DateFilter.THIS_WEEK -> !date.isBefore(today) && !date.isAfter(endOfWeek)
            DateFilter.WEEKEND -> {
                // Bugün hafta sonuysa bugünden pazara kadar; değilse gelecek cumartesi-pazar.
                val start = if (today.dayOfWeek >= DayOfWeek.SATURDAY) today
                            else today.with(DayOfWeek.SATURDAY)
                !date.isBefore(start) && !date.isAfter(endOfWeek)
            }
            DateFilter.THIS_MONTH -> !date.isBefore(today) &&
                date.month == today.month && date.year == today.year
        }
    }

    // Aramada geçmiş etkinlikler de bulunsun (ör. yorum yazdığın konser). Arama boşsa liste boş.
    fun searchPastEvents(query: String): List<Event> =
        if (query.isBlank()) emptyList()
        else FakeData.pastEvents.filter { matchesQuery(it, query) }.sortedByDescending { it.date }

    fun getEvent(id: Int): Event? =
        FakeData.events.find { it.id == id } ?: FakeData.pastEvents.find { it.id == id }

    // Etkinlik tarihi bugünden önceyse geçmiştir.
    fun isPast(event: Event): Boolean = LocalDate.parse(event.date).isBefore(LocalDate.now())

    fun getCurrentUser(): User =
        FakeData.currentUser.copy(name = ProfileRepository.name, interests = interests.toList())

    fun isGoing(eventId: Int): Boolean = eventId in goingIds

    fun setGoing(eventId: Int, going: Boolean) {
        if (going && eventId !in goingIds) goingIds.add(eventId)
        if (!going) goingIds.remove(eventId)
    }

    fun getGoingEvents(): List<Event> = getEvents().filter { it.id in goingIds }

    // ---- "Katıldın mı?" ----
    // Backend gelince bu soru bildirim olarak da gelecek; mantık aynı kalacak.

    // "Gidiyorum" denmiş, tarihi geçmiş ve henüz cevaplanmamış etkinlikler (en yeni önce).
    fun pendingAttendance(): List<Event> =
        goingIds.mapNotNull { getEvent(it) }
            .filter { isPast(it) && it.id !in attendance }
            .sortedByDescending { it.date }

    fun isPendingAttendance(eventId: Int): Boolean = pendingAttendance().any { it.id == eventId }

    // Profil > "Katıldı" sayısı
    fun attendedCount(): Int = attendance.values.count { it }

    // Profil > "Katıldıklarım": "Katıldım" dediğin etkinlikler, en yeni önce
    fun getAttendedEvents(): List<Event> =
        attendance.filterValues { it }.keys.mapNotNull { getEvent(it) }.sortedByDescending { it.date }

    fun answerAttendance(eventId: Int, attended: Boolean) {
        attendance[eventId] = attended
    }

    // ---- Yorumlar ----

    private fun allReviews(): List<Review> = FakeData.reviews + myReviews

    // Kullanıcının yazdığı yorumlar, en yeniden eskiye (Profil > Yorumların)
    // (reversed: aynı gün yazılanlarda son yazılan üstte kalsın)
    fun getMyReviews(): List<Review> = myReviews.reversed().sortedByDescending { it.date }

    fun hasReviewed(eventId: Int): Boolean = myReviews.any { it.eventId == eventId }

    // Sadece katıldığını söylediği etkinliğe, bir kez yorum yazabilir.
    fun canReview(eventId: Int): Boolean = attendance[eventId] == true && !hasReviewed(eventId)

    // rating: 1-5 yıldız. Metin boş olabilir.
    fun addReview(eventId: Int, rating: Int, text: String) {
        if (!canReview(eventId) || rating !in 1..5) return
        myReviews.add(Review(eventId, getCurrentUser().name, rating, text.trim(), LocalDate.now().toString()))
    }

    // Bir etkinliğin yorumları, en yeniden eskiye.
    // Hesap silinince: kullanıcıya ait her şey (ilgi alanları, Gidiyorum, katılım cevapları, yorumlar) silinir.
    fun clearUserData() {
        goingIds.clear()
        attendance.clear()
        myReviews.clear()
        interests.clear()
        prefs?.edit()?.remove("interests")?.apply()
    }

    fun getReviews(eventId: Int): List<Review> =
        allReviews().filter { it.eventId == eventId }.sortedByDescending { it.date }

    // Ortalama puan; hiç yorum yoksa null.
    fun getAverageRating(eventId: Int): Double? {
        val list = allReviews().filter { it.eventId == eventId }
        return if (list.isEmpty()) null else list.map { it.rating }.average()
    }

    // "Senin için" bölümü. ŞİMDİLİK: ilgi alanlarına uyan ilk 5 etkinlik.
    // Yankı'nın ML modeli hazır olunca öneriler buradan modelden gelecek (adım 16).
    fun getRecommendedEvents(): List<Event> =
        getEvents().filter { it.category in interests }.take(5)
}
