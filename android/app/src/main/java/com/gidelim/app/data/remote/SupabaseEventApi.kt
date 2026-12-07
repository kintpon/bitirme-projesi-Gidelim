package com.gidelim.app.data.remote

import com.gidelim.app.data.Category
import com.gidelim.app.data.Event
import com.gidelim.app.data.EventApi
import com.gidelim.app.data.Review
import com.gidelim.app.data.SearchParams
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// Sunucudan gelen etkinlik (v_events / search_events). Alan adları Tuğra'nın dokümanındaki gibi.
@Serializable
private data class EventDto(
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
    val accessible: Boolean = false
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
            ratingCount = ratingCount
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
private data class InteractionDto(
    @SerialName("event_id") val eventId: Long,
    val action: String
)

@Serializable
private data class RecResponse(@SerialName("event_ids") val eventIds: List<Long> = emptyList())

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

    override suspend fun reviews(eventId: Int): List<Review> =
        db.from("v_reviews").select {
            filter { eq("event_id", eventId.toLong()) }
            order("created_at", Order.DESCENDING)
        }.decodeList<ReviewDto>().map {
            Review(
                eventId = it.eventId.toInt(),
                author = it.userName,
                rating = it.rating,
                text = it.comment,
                date = it.createdAt.take(10)
            )
        }

    override suspend fun logInteractions(items: List<Pair<Int, String>>) {
        if (items.isEmpty()) return
        db.from("interactions").insert(items.map { InteractionDto(it.first.toLong(), it.second) })
    }
}
