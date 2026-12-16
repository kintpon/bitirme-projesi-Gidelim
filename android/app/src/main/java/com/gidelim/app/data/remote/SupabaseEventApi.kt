package com.gidelim.app.data.remote

import com.gidelim.app.data.Category
import com.gidelim.app.data.Event
import com.gidelim.app.data.AssistantAnswer
import com.gidelim.app.data.AssistantTurn
import com.gidelim.app.data.EventApi
import com.gidelim.app.data.Review
import com.gidelim.app.data.SearchParams
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.ktor.client.plugins.timeout
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// Sunucudan gelen etkinlik (v_events / search_events). Alan adları Tuğra'nın dokümanındaki gibi.
// internal: birim testinde (EventDtoTest) dönüşüm denenebilsin diye.
@Serializable
internal data class EventDto(
    val id: Long,
    val name: String,
    val category: String,
    val venue: String = "",
    val district: String = "",
    val date: String,              // "2026-12-05"
    val time: String = "",         // "21:30" (saniyeli gelirse ilk 5 karakter alınır)
    val price: Int = 0,
    val description: String = "",
    val tags: List<String> = emptyList(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("rating_avg") val ratingAvg: Double? = null,
    @SerialName("rating_count") val ratingCount: Int = 0,
    // Etkinlik girilirken işaretlenir (yoksa false)
    @SerialName("student_discount") val studentDiscount: Boolean = false,
    val accessible: Boolean = false,
    @SerialName("age_limit") val ageLimit: Int? = null
) {
    // Bilinmeyen kategori gelirse o etkinlik atlanır (null)
    fun toEvent(): Event? {
        val cat = Category.entries.find { it.name == category } ?: return null
        return Event(
            id = id.toInt(),
            title = name,
            category = cat,
            venue = venue,
            district = district,
            date = date.take(10),
            time = time.take(5),
            price = price,
            description = description,
            tags = tags.map { it.removePrefix("#") },
            lat = latitude ?: 0.0,
            lng = longitude ?: 0.0,
            studentDiscount = studentDiscount,
            accessible = accessible,
            imageUrl = imageUrl?.takeIf { it.isNotBlank() },
            ratingAvg = if (ratingCount > 0) ratingAvg else null,
            ratingCount = ratingCount,
            ageLimit = ageLimit?.takeIf { it > 0 }
        )
    }
}

@Serializable
private data class ReviewDto(
    @SerialName("event_id") val eventId: Long,
    @SerialName("user_name") val userName: String = "",
    val rating: Int,
    val comment: String = "",
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
private data class GoingInsert(@SerialName("event_id") val eventId: Long)

@Serializable
private data class ReviewInsert(
    @SerialName("event_id") val eventId: Long,
    val rating: Int,
    val comment: String
)

@Serializable
private data class ReviewUpdate(val rating: Int, val comment: String)

@Serializable
private data class InteractionDto(
    @SerialName("event_id") val eventId: Long,
    val action: String
)

@Serializable
private data class RecResponse(@SerialName("event_ids") val eventIds: List<Long> = emptyList())

@Serializable
private data class AssistantResponse(
    val reply: String = "",
    @SerialName("event_ids") val eventIds: List<Long> = emptyList(),
    val source: String = "fallback"
)

private const val ASSISTANT_TIMEOUT_MS = 25_000L

// Etkinlik verisi Supabase'ten (docs/KUBRA_MOBIL_ENTEGRASYON.md'deki çağrılar).
class SupabaseEventApi : EventApi {

    private val db get() = Supabase.client

    override suspend fun search(params: SearchParams): List<Event> {
        val body = buildJsonObject {
            params.query?.let { put("p_query", it) }
            if (params.categories.isNotEmpty()) {
                putJsonArray("p_categories") { params.categories.forEach { add(it.name) } }
            }
            params.dateFrom?.let { put("p_date_from", it.toString()) }
            params.dateTo?.let { put("p_date_to", it.toString()) }
            if (params.freeOnly) put("p_free_only", true)
            if (params.lat != null && params.lng != null && params.radiusKm != null) {
                put("p_lat", params.lat)
                put("p_lng", params.lng)
                put("p_radius_km", params.radiusKm)
            }
            if (params.past) put("p_past", true)
            params.minPrice?.let { put("p_min_price", it) }
            params.maxPrice?.let { put("p_max_price", it) }
            if (params.studentOnly) put("p_student_discount", true)
            if (params.accessibleOnly) put("p_accessible", true)
            put("p_limit", params.limit)
            put("p_offset", 0)
        }
        return db.postgrest.rpc("search_events", body).decodeList<EventDto>().mapNotNull { it.toEvent() }
    }

    override suspend fun getEvents(ids: List<Int>): List<Event> {
        if (ids.isEmpty()) return emptyList()
        return db.from("v_events").select {
            filter { isIn("id", ids.map { it.toLong() }) }
        }.decodeList<EventDto>().mapNotNull { it.toEvent() }
    }

    override suspend fun recommendations(limit: Int): List<Int> {
        val response = db.functions.invoke(
            function = "recommendations",
            body = buildJsonObject { put("limit", limit) }
        )
        return Supabase.json.decodeFromString(RecResponse.serializer(), response.bodyAsText()).eventIds.map { it.toInt() }
    }

    // Asistan: Edge Function LLM'i en fazla 20 sn bekler; telefonda 25 sn sonra vazgeçilir
    // (uygulamanın diğer istekleri 10 sn'de keser, bu çağrı için süre uzatılıyor).
    // Süre dolarsa ya da sunucu hata verirse hata fırlatılır; AssistantRepository yerel cevaba geçer.
    override suspend fun assistant(message: String, history: List<AssistantTurn>): AssistantAnswer {
        val body = buildJsonObject {
            put("message", message)
            putJsonArray("history") {
                history.forEach { turn ->
                    add(buildJsonObject {
                        put("role", turn.role)
                        put("text", turn.text)
                    })
                }
            }
        }
        val response = db.functions.invoke("assistant") {
            timeout { requestTimeoutMillis = ASSISTANT_TIMEOUT_MS }
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }.bodyAsText()
        val dto = Supabase.json.decodeFromString(AssistantResponse.serializer(), response)
        return AssistantAnswer(dto.reply, dto.eventIds.map { it.toInt() }, dto.source)
    }

    private fun ReviewDto.toReview() = Review(
        eventId = eventId.toInt(),
        author = userName,
        rating = rating,
        text = comment,
        date = createdAt.take(10)
    )

    override suspend fun reviews(eventId: Int): List<Review> =
        db.from("v_reviews").select {
            filter { eq("event_id", eventId.toLong()) }
            order("created_at", Order.DESCENDING)
        }.decodeList<ReviewDto>().map { it.toReview() }

    override suspend fun logInteractions(items: List<Pair<Int, String>>) {
        if (items.isEmpty()) return
        db.from("interactions").insert(items.map { InteractionDto(it.first.toLong(), it.second) })
    }

    // ---- Kullanıcının kendi kayıtları (docs/KUBRA_MOBIL_ENTEGRASYON.md "Gidiyorum / Katıldın mı / Yorumlar") ----

    private fun uid(): String = db.auth.currentUserOrNull()?.id ?: throw IllegalStateException("NOT_LOGGED_IN")

    override suspend fun myGoing(): List<Event> =
        db.from("v_my_going").select {
            order("date", Order.ASCENDING)
            order("time", Order.ASCENDING)
        }.decodeList<EventDto>().mapNotNull { it.toEvent() }

    // Ekleme: user_id sunucuda oturumdan dolar. Silme: sadece kendi kaydı (güvenlik kuralı da öyle).
    override suspend fun setGoing(eventId: Int, going: Boolean) {
        if (going) {
            db.from("going").insert(GoingInsert(eventId.toLong()))
        } else {
            val me = uid()
            db.from("going").delete {
                filter {
                    eq("event_id", eventId.toLong())
                    eq("user_id", me)
                }
            }
        }
    }

    override suspend fun pendingAttendance(): List<Event> =
        db.postgrest.rpc("pending_attendance").decodeList<EventDto>().mapNotNull { it.toEvent() }

    override suspend fun answerAttendance(eventId: Int, attended: Boolean) {
        db.postgrest.rpc("answer_attendance", buildJsonObject {
            put("p_event_id", eventId)
            put("p_attended", attended)
        })
    }

    override suspend fun myAttended(): List<Event> =
        db.from("v_my_attended").select {
            order("date", Order.DESCENDING)
        }.decodeList<EventDto>().mapNotNull { it.toEvent() }

    override suspend fun myReviews(): List<Review> {
        val me = uid()
        return db.from("v_reviews").select {
            filter { eq("user_id", me) }
            order("created_at", Order.DESCENDING)
        }.decodeList<ReviewDto>().map { it.toReview() }
    }

    override suspend fun addReview(eventId: Int, rating: Int, comment: String) {
        db.from("reviews").insert(ReviewInsert(eventId.toLong(), rating, comment))
    }

    override suspend fun updateReview(eventId: Int, rating: Int, comment: String) {
        val me = uid()
        db.from("reviews").update(ReviewUpdate(rating, comment)) {
            filter {
                eq("event_id", eventId.toLong())
                eq("user_id", me)
            }
        }
    }

    override suspend fun deleteReview(eventId: Int) {
        val me = uid()
        db.from("reviews").delete {
            filter {
                eq("event_id", eventId.toLong())
                eq("user_id", me)
            }
        }
    }
}
