package com.gidelim.app.data

// Sunucunun sahte hâli: FakeData'daki örnek etkinliklerle sunucunun yaptığını taklit eder.
// Testler bunu kullanır (sunucuya bağlanmadan). Uygulama Supabase'e bağlanınca kullanılmaz.
class FakeEventApi : EventApi {

    // Sunucuya kaç kez etkileşim gönderildi (testler için)
    val loggedInteractions = mutableListOf<Pair<Int, String>>()

    override suspend fun search(params: SearchParams): List<Event> {
        val source = if (params.past) FakeData.pastEvents else FakeData.events
        val list = source
            .filter { matchesQuery(it, params.query ?: "") }
            .filter { params.categories.isEmpty() || it.category in params.categories }
            .filter { e ->
                val d = java.time.LocalDate.parse(e.date)
                (params.dateFrom == null || !d.isBefore(params.dateFrom)) &&
                    (params.dateTo == null || !d.isAfter(params.dateTo))
            }
            .filter { !params.freeOnly || it.price == 0 }
            .filter { (params.minPrice == null || it.price >= params.minPrice) && (params.maxPrice == null || it.price <= params.maxPrice) }
            .filter { !params.studentOnly || it.studentDiscount }
            .filter { !params.accessibleOnly || it.accessible }
            .filter { e ->
                if (params.lat == null || params.lng == null || params.radiusKm == null) true
                else LocationRepository.haversineKm(params.lat, params.lng, e.lat, e.lng) <= params.radiusKm
            }
        val sorted = if (params.past) list.sortedByDescending { it.date }
                     else list.sortedWith(compareBy({ it.date }, { it.time }))
        return sorted.take(params.limit)
    }

    override suspend fun getEvents(ids: List<Int>): List<Event> =
        (FakeData.events + FakeData.pastEvents).filter { it.id in ids }

    // Sunucudaki yedek önerici gibi: ilgi alanlarına uyan yaklaşan etkinlikler
    override suspend fun recommendations(limit: Int): List<Int> {
        val interests = EventRepository.getInterests()
        return FakeData.events.filter { it.category in interests }
            .sortedWith(compareBy({ it.date }, { it.time }))
            .take(limit).map { it.id }
    }

    override suspend fun reviews(eventId: Int): List<Review> =
        FakeData.reviews.filter { it.eventId == eventId }

    override suspend fun logInteractions(items: List<Pair<Int, String>>) {
        loggedInteractions.addAll(items)
    }

    // Arama: etkinlik adı, mekân, semt, kategori ya da etiketlerde geçiyor mu?
    // "#caz" yazılırsa sadece etiketi tam "caz" olanlar. (Sunucu da aynısını yapıyor.)
    private fun matchesQuery(e: Event, query: String): Boolean {
        val q = normalizeText(query.trim())
        if (q.isEmpty()) return true
        if (q.startsWith("#")) return e.tags.any { normalizeText(it) == q.drop(1) }
        return listOf(e.title, e.venue, e.district, e.category.trLabel, e.category.enLabel, *e.tags.toTypedArray())
            .any { normalizeText(it).contains(q) }
    }
}
