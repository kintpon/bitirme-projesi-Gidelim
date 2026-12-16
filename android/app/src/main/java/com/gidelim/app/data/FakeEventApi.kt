package com.gidelim.app.data

// Sunucunun sahte hâli: FakeData'daki örnek etkinliklerle sunucunun yaptığını taklit eder.
// Testler bunu kullanır (sunucuya bağlanmadan). Uygulama Supabase'e bağlanınca kullanılmaz.
class FakeEventApi : EventApi {

    // Sunucuya kaç kez etkileşim gönderildi (testler için)
    val loggedInteractions = mutableListOf<Pair<Int, String>>()

    // Asistan (testler için): varsayılan cevap "fallback" (canlıdaki gibi LLM kapalı) → uygulama yerel cevabı kullanır.
    var assistantAnswer = AssistantAnswer(reply = "", eventIds = emptyList(), source = "fallback")
    var assistantError: Exception? = null              // verilirse çağrı bu hatayı fırlatır (ağ hatası gibi)
    var lastAssistantHistory: List<AssistantTurn>? = null

    override suspend fun assistant(message: String, history: List<AssistantTurn>): AssistantAnswer {
        lastAssistantHistory = history
        assistantError?.let { throw it }
        return assistantAnswer
    }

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

    // ---- Kullanıcının kayıtları (sunucudaki kurallarla) ----

    private val all get() = FakeData.events + FakeData.pastEvents
    private fun event(id: Int) = all.find { it.id == id }
    private fun past(id: Int) = event(id)?.let { java.time.LocalDate.parse(it.date).isBefore(java.time.LocalDate.now()) } ?: false

    private val going = mutableListOf<Int>()
    private val answers = mutableMapOf<Int, Boolean>()
    private val mine = mutableListOf<Review>() // kullanıcının yorumları

    // Testler için: geçmiş bir etkinliğe zamanında "Gidiyorum" denmiş olsun (sunucu artık eklemez)
    fun wentTo(eventId: Int) {
        if (eventId !in going) going.add(eventId)
    }

    override suspend fun reviews(eventId: Int): List<Review> =
        (FakeData.reviews + mine).filter { it.eventId == eventId }.sortedByDescending { it.date }

    override suspend fun myGoing(): List<Event> = going.mapNotNull { event(it) }.filter { !past(it.id) }

    override suspend fun setGoing(eventId: Int, going: Boolean) {
        if (going) {
            if (event(eventId) == null || past(eventId)) throw IllegalStateException("EVENT_PAST")
            if (eventId !in this.going) this.going.add(eventId)
        } else {
            this.going.remove(eventId)
        }
    }

    override suspend fun pendingAttendance(): List<Event> =
        going.filter { past(it) && it !in answers }.mapNotNull { event(it) }.sortedByDescending { it.date }

    override suspend fun answerAttendance(eventId: Int, attended: Boolean) {
        if (eventId !in going || !past(eventId) || eventId in answers) throw IllegalStateException("NOT_ALLOWED")
        answers[eventId] = attended
    }

    override suspend fun myAttended(): List<Event> =
        answers.filterValues { it }.keys.mapNotNull { event(it) }.sortedByDescending { it.date }

    override suspend fun myReviews(): List<Review> = mine.sortedByDescending { it.date }

    override suspend fun addReview(eventId: Int, rating: Int, comment: String) {
        if (answers[eventId] != true || mine.any { it.eventId == eventId } || rating !in 1..5) throw IllegalStateException("NOT_ALLOWED")
        mine.add(Review(eventId, "Sen", rating, comment, java.time.LocalDate.now().toString()))
    }

    override suspend fun updateReview(eventId: Int, rating: Int, comment: String) {
        val i = mine.indexOfFirst { it.eventId == eventId }
        if (i < 0 || rating !in 1..5) throw IllegalStateException("NOT_ALLOWED")
        mine[i] = mine[i].copy(rating = rating, text = comment)
    }

    override suspend fun deleteReview(eventId: Int) {
        mine.removeAll { it.eventId == eventId }
    }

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
