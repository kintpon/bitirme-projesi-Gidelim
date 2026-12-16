package com.gidelim.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Bildirime dokununca açılacak yer
sealed interface NotificationTarget {
    data class Event(val eventId: Int) : NotificationTarget            // "Katıldın mı?" → etkinlik sayfası
    data object FriendRequests : NotificationTarget                     // yeni arkadaşlık isteği
    data object Friends : NotificationTarget                            // arkadaşlık kabul edildi
    data class Group(val groupId: Int) : NotificationTarget             // gruba etkinlik önerildi
    data class GroupInvite(val inviteId: Long, val groupId: Int) : NotificationTarget // grup daveti (Katıl / Reddet)
}

// Bildirimler sekmesi, okunmamış sayısı (alt menüdeki rozet) ve telefonun push token'ı.
object NotificationRepository {

    const val ATTENDANCE_CHECK = "ATTENDANCE_CHECK"
    const val FRIEND_REQUEST = "FRIEND_REQUEST"
    const val FRIEND_ACCEPTED = "FRIEND_ACCEPTED"
    const val GROUP_SUGGESTION = "GROUP_SUGGESTION"
    const val GROUP_INVITE = "GROUP_INVITE"

    // MainActivity uygulamada Supabase'i koyar; testlerde sahte kalır.
    var api: NotificationApi = FakeNotificationApi()

    private val list = mutableStateListOf<AppNotification>()
    var unreadCount by mutableStateOf(0)
        private set
    var loaded by mutableStateOf(false)
        private set

    // Push bildirimine dokunarak açıldıysa gidilecek yer (GidelimApp açar ve boşaltır)
    var pendingTarget by mutableStateOf<NotificationTarget?>(null)

    // Bu telefonun Firebase token'ı (bilinince). Çıkışta sunucudan silinir.
    var deviceToken: String? = null
        private set

    fun items(): List<AppNotification> = list.toList()

    // Türüne göre gidilecek yer; tanınmayan tür ya da eksik id'de null (dokununca bir şey açılmaz)
    fun targetOf(type: String, data: Map<String, String>): NotificationTarget? = when (type) {
        ATTENDANCE_CHECK -> data["event_id"]?.toIntOrNull()?.let { NotificationTarget.Event(it) }
        FRIEND_REQUEST -> NotificationTarget.FriendRequests
        FRIEND_ACCEPTED -> NotificationTarget.Friends
        GROUP_SUGGESTION -> data["group_id"]?.toIntOrNull()?.let { NotificationTarget.Group(it) }
        GROUP_INVITE -> {
            val invite = data["invite_id"]?.toLongOrNull()
            val group = data["group_id"]?.toIntOrNull()
            if (invite != null && group != null) NotificationTarget.GroupInvite(invite, group) else null
        }
        else -> null
    }

    fun targetOf(n: AppNotification): NotificationTarget? = targetOf(n.type, n.data)

    suspend fun refresh() {
        val items = api.load()
        list.clear(); list.addAll(items)
        unreadCount = api.unreadCount()
        loaded = true
    }

    // Alt menüdeki rozet için (açılışta, uygulamaya dönünce, push gelince). Hata olursa eski sayı kalır.
    suspend fun refreshCountQuietly() {
        try {
            unreadCount = api.unreadCount()
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        }
    }

    // Kaç push geldi (bu açılışta). Bildirimler sekmesi açıkken bu değişince liste kendiliğinden yenilenir.
    var pushCount by mutableStateOf(0)
        private set

    // Uygulama açıkken push geldi: rozet hemen artsın, açıksa Bildirimler listesi yenilensin
    fun onPushReceived() {
        unreadCount += 1
        pushCount += 1
    }

    // Görünen bildirimleri okundu yap (sekme açılınca); ids = null: hepsi ("Tümünü okundu yap")
    suspend fun markRead(ids: List<Long>?) {
        if (ids != null && ids.isEmpty()) return
        api.markRead(ids)
        list.replaceAll { if (ids == null || it.id in ids) it.copy(read = true) else it }
        unreadCount = api.unreadCount()
    }

    // Push bildirimine dokunuldu: o bildirim okundu sayılır, ilgili ekran açılır
    suspend fun openFromPush(type: String, data: Map<String, String>) {
        pendingTarget = targetOf(type, data)
        data["notification_id"]?.toLongOrNull()?.let { id ->
            try {
                markRead(listOf(id))
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            }
        }
    }

    // ---- Push token ----

    // Firebase token'ı biliniyor / yenilendi. Giriş yapılmışsa sunucuya kaydedilir (yapılmamışsa girişte).
    suspend fun onToken(token: String) {
        deviceToken = token
        if (AuthRepository.isLoggedIn) registerDevice()
    }

    // Girişten sonra: bu telefonun token'ını hesaba bağla. Hata olursa bir sonraki açılışta yine denenir.
    suspend fun registerDevice() {
        val token = deviceToken ?: return
        try {
            api.registerToken(token)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        }
    }

    // Çıkıştan hemen önce (oturum açıkken): bu telefon artık bu hesabın bildirimlerini almasın
    suspend fun unregisterDevice() {
        val token = deviceToken ?: return
        try {
            api.unregisterToken(token)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        }
    }

    // Çıkışta / başka hesapla girişte
    fun clear() {
        list.clear()
        unreadCount = 0
        loaded = false
        pendingTarget = null
    }
}
