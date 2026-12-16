package com.gidelim.app.data

import java.time.LocalDate

// Sunucuya giden etkinlik araması. null olan alanlar gönderilmez.
// lat / lng / radiusKm: "Yakınımdakiler" seçiliyse (mesafe sunucuda hesaplanır, konum kaydedilmez).
// minPrice / maxPrice: fiyat aralığı (TL); studentOnly / accessibleOnly: sadece öğrenci indirimli / erişilebilir.
data class SearchParams(
    val query: String? = null,
    val categories: Set<Category> = emptySet(),
    val dateFrom: LocalDate? = null,
    val dateTo: LocalDate? = null,
    val freeOnly: Boolean = false,
    val lat: Double? = null,
    val lng: Double? = null,
    val radiusKm: Double? = null,
    val past: Boolean = false,
    val limit: Int = 100,
    val minPrice: Int? = null,
    val maxPrice: Int? = null,
    val studentOnly: Boolean = false,
    val accessibleOnly: Boolean = false
)

// Asistan sohbetindeki önceki bir mesaj (sunucuya geçmiş olarak gider). role: "user" ya da "assistant"
data class AssistantTurn(val role: String, val text: String)

// Asistan cevabı (Edge Function "assistant"). source: "llm" (Yankı'nın modeli) ya da "fallback" (sunucunun yedeği)
data class AssistantAnswer(val reply: String, val eventIds: List<Int>, val source: String)

// Etkinlik verisinin nereden geldiği. Uygulamada Supabase (remote/SupabaseEventApi),
// testlerde sahte veri (FakeEventApi). EventRepository sadece bu arayüzü bilir.
interface EventApi {
    suspend fun search(params: SearchParams): List<Event>
    suspend fun getEvents(ids: List<Int>): List<Event>
    suspend fun recommendations(limit: Int): List<Int>
    // Asistan: mesaj + son en fazla 10 mesajlık geçmiş → cevap, en fazla 3 etkinlik id'si ve kaynak
    suspend fun assistant(message: String, history: List<AssistantTurn>): AssistantAnswer
    suspend fun reviews(eventId: Int): List<Review>
    // Yankı'nın modeli için etkileşim kaydı: (etkinlik id, "VIEW" / "CLICK")
    suspend fun logInteractions(items: List<Pair<Int, String>>)

    // ---- Kullanıcının kendi kayıtları ----
    // Gidiyorum dediği, tarihi gelmemiş etkinlikler
    suspend fun myGoing(): List<Event>
    // Gidiyorum ekle / kaldır (sadece tarihi gelmemiş etkinliğe eklenebilir)
    suspend fun setGoing(eventId: Int, going: Boolean)
    // "Katıldın mı?" sorulacaklar: Gidiyorum denmiş, tarihi geçmiş, cevaplanmamış
    suspend fun pendingAttendance(): List<Event>
    // Cevap bir kez verilir, sonra değiştirilemez
    suspend fun answerAttendance(eventId: Int, attended: Boolean)
    // "Katıldım" dediği etkinlikler
    suspend fun myAttended(): List<Event>
    // Kendi yorumları (sadece "Katıldım" dediği etkinliklere, etkinlik başına bir tane)
    suspend fun myReviews(): List<Review>
    suspend fun addReview(eventId: Int, rating: Int, comment: String)
    suspend fun updateReview(eventId: Int, rating: Int, comment: String)
    suspend fun deleteReview(eventId: Int)
}
