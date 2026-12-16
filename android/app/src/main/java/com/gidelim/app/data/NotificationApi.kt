package com.gidelim.app.data

import java.time.Instant

// Uygulama içi bildirim (notifications tablosu). data: türüne göre id'ler (event_id, group_id, invite_id...)
data class AppNotification(
    val id: Long,
    val type: String,
    val title: String,
    val body: String,
    val data: Map<String, String>,
    val read: Boolean,
    val createdAt: Instant
)

// Bildirim işlemlerinin nereden yapıldığı. Uygulamada Supabase (remote/SupabaseNotificationApi),
// testlerde sahte (FakeNotificationApi).
interface NotificationApi {
    // En yeni üstte (en fazla 50)
    suspend fun load(): List<AppNotification>
    suspend fun unreadCount(): Int
    // ids = null: hepsini okundu yap
    suspend fun markRead(ids: List<Long>?)
    // Telefonun push token'ı (Firebase): girişte ve token yenilenince kaydedilir, çıkışta silinir
    suspend fun registerToken(token: String)
    suspend fun unregisterToken(token: String)
}

// Sahte sunucu (testler için)
class FakeNotificationApi : NotificationApi {
    val items = mutableListOf<AppNotification>()
    val tokens = mutableSetOf<String>()
    private var nextId = 1L

    // Testler için: yeni bildirim düşsün
    fun add(type: String, data: Map<String, String> = emptyMap(), createdAt: Instant = Instant.now()): Long {
        val n = AppNotification(nextId++, type, type, "", data, false, createdAt)
        items.add(n)
        return n.id
    }

    override suspend fun load(): List<AppNotification> = items.sortedByDescending { it.createdAt }.take(50)
    override suspend fun unreadCount(): Int = items.count { !it.read }
    override suspend fun markRead(ids: List<Long>?) {
        items.replaceAll { if (ids == null || it.id in ids) it.copy(read = true) else it }
    }
    override suspend fun registerToken(token: String) { tokens.add(token) }
    override suspend fun unregisterToken(token: String) { tokens.remove(token) }
}
