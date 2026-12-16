package com.gidelim.app.data.remote

import com.gidelim.app.data.AppNotification
import com.gidelim.app.data.NotificationApi
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.OffsetDateTime

// notifications satırı (kullanıcı sadece kendi satırlarını okuyabilir)
@Serializable
private data class NotificationDto(
    val id: Long,
    val type: String,
    val title: String = "",
    val body: String = "",
    val data: JsonObject = JsonObject(emptyMap()),
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("created_at") val createdAt: String
)

// Bildirimler Supabase'te: notifications tablosu, mark_notifications_read, unread_notification_count,
// register_device_token; cihaz token'ı çıkışta device_tokens'tan silinir.
class SupabaseNotificationApi : NotificationApi {

    private val db get() = Supabase.client

    override suspend fun load(): List<AppNotification> =
        db.from("notifications").select {
            order("created_at", Order.DESCENDING)
            limit(50)
        }.decodeList<NotificationDto>().map { n ->
            AppNotification(
                id = n.id,
                type = n.type,
                title = n.title,
                body = n.body,
                // data içindeki sayılar ve metinler düz metne çevrilir (event_id, group_id, invite_id...)
                data = n.data.mapValues { (_, v) -> (v as? JsonPrimitive)?.content ?: v.toString() },
                read = n.readAt != null,
                createdAt = OffsetDateTime.parse(n.createdAt).toInstant()
            )
        }

    override suspend fun unreadCount(): Int =
        db.postgrest.rpc("unread_notification_count").decodeAs<Int>()

    override suspend fun markRead(ids: List<Long>?) {
        db.postgrest.rpc("mark_notifications_read", buildJsonObject {
            if (ids != null) putJsonArray("p_ids") { ids.forEach { add(JsonPrimitive(it)) } }
        })
    }

    override suspend fun registerToken(token: String) {
        db.postgrest.rpc("register_device_token", buildJsonObject {
            put("p_token", token)
            put("p_platform", "android")
        })
    }

    override suspend fun unregisterToken(token: String) {
        db.from("device_tokens").delete { filter { eq("token", token) } }
    }
}
