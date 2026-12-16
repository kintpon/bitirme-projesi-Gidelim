package com.gidelim.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Biriyle olan arkadaşlık durumu
enum class FriendStatus { FRIEND, REQUEST_SENT, REQUEST_RECEIVED, NONE }

// Arkadaşlar, arkadaşlık istekleri ve davet bağlantısı. Veriler sunucuda (remote/SupabaseFriendApi).
// İki yol var: (1) kullanıcı adıyla arayıp istek göndermek, karşı taraf kabul edince arkadaş olunur;
// (2) davet bağlantısı / QR kodu: açan kişi davet edenle doğrudan arkadaş olur.
// Her işlemden sonra listeler sunucudan yeniden alınır (ekranda hep sunucudaki hâl görünür).
object FriendRepository {

    // MainActivity uygulamada Supabase'i koyar; testlerde sahte kalır.
    var api: FriendApi = FakeFriendApi()

    private val friendList = mutableStateListOf<Friend>()
    private val incoming = mutableStateListOf<FriendRequest>()
    private val outgoing = mutableStateListOf<FriendRequest>()
    private val blockedList = mutableStateListOf<Friend>()

    // Listeler en az bir kez sunucudan geldi mi? (Gelene kadar ekranda bekleme gösterilir)
    var loaded by mutableStateOf(false)
        private set

    // Sunucudan listeleri al. İnternet yoksa hata fırlatır (ekran "Bağlantı yok" der).
    suspend fun refresh() {
        val lists = api.load()
        friendList.clear(); friendList.addAll(lists.friends.sortedBy { normalizeText(it.name) })
        incoming.clear(); incoming.addAll(lists.incoming)
        outgoing.clear(); outgoing.addAll(lists.outgoing)
        loaded = true
    }

    // Arka planda yenile; hata olursa eldeki listeyle devam (ör. Profil'deki arkadaş sayısı)
    suspend fun refreshQuietly() {
        try {
            refresh()
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        }
    }

    // Çıkışta / başka hesapla girişte: önceki kullanıcının listeleri silinir
    // (bekleyen davet kalır: davet linkiyle açılıp sonra giriş yapılabilir)
    fun clear() {
        friendList.clear(); incoming.clear(); outgoing.clear(); blockedList.clear()
        loaded = false
    }

    fun friends(): List<Friend> = friendList.toList()

    fun incomingRequests(): List<Friend> = incoming.map { it.user }

    fun outgoingRequests(): List<Friend> = outgoing.map { it.user }

    fun user(id: String): Friend? =
        friendList.find { it.id == id } ?: incoming.find { it.user.id == id }?.user ?: outgoing.find { it.user.id == id }?.user

    fun status(id: String): FriendStatus = when {
        friendList.any { it.id == id } -> FriendStatus.FRIEND
        outgoing.any { it.user.id == id } -> FriendStatus.REQUEST_SENT
        incoming.any { it.user.id == id } -> FriendStatus.REQUEST_RECEIVED
        else -> FriendStatus.NONE
    }

    // Kullanıcı adında ya da adında geçenler ("@" ile yazılsa da olur). Boş aramada liste boş.
    suspend fun search(query: String): List<Friend> {
        val q = query.trim().removePrefix("@").trim()
        if (q.isEmpty()) return emptyList()
        return api.search(q).filter { it.id != AuthRepository.userId }
    }

    // ---- İşlemler (sunucuya gider; hata olursa fırlatır, ekran "yapılamadı" der) ----

    // İstek gönder. Karşı taraf zaten bize istek gönderdiyse doğrudan arkadaş olunur (sunucu yapar).
    suspend fun sendRequest(id: String) {
        if (status(id) == FriendStatus.FRIEND || status(id) == FriendStatus.REQUEST_SENT) return
        api.sendRequest(id)
        refresh()
    }

    suspend fun cancelRequest(id: String) {
        val r = outgoing.find { it.user.id == id } ?: return
        api.cancel(r.requestId)
        refresh()
    }

    suspend fun accept(id: String) {
        val r = incoming.find { it.user.id == id } ?: return
        api.respond(r.requestId, accept = true)
        refresh()
    }

    suspend fun decline(id: String) {
        val r = incoming.find { it.user.id == id } ?: return
        api.respond(r.requestId, accept = false)
        refresh()
    }

    // Arkadaşlıktan çıkarmak kişiyi ortak gruplardan çıkarmaz (gruplar ayrı yönetiliyor).
    suspend fun removeFriend(id: String) {
        api.remove(id)
        refresh()
    }

    // ---- Engelleme ----

    fun blockedUsers(): List<Friend> = blockedList.toList()

    // Engellenenler listesini sunucudan al (Ayarlar > Engellenen kullanıcılar)
    suspend fun refreshBlocked() {
        val list = api.blocked()
        blockedList.clear(); blockedList.addAll(list.sortedBy { normalizeText(it.name) })
    }

    // Engelle: arkadaşlık ve bekleyen istekler silinir, birbirinize istek gönderemezsiniz.
    // Ortak gruplardan çıkarılmaz.
    suspend fun block(id: String) {
        api.block(id)
        refresh()
        refreshBlocked()
    }

    // Engeli kaldır (arkadaşlık geri gelmez; istersen yeniden istek gönderirsin)
    suspend fun unblock(id: String) {
        api.unblock(id)
        refreshBlocked()
    }

    // ---- Davet bağlantısı / QR ----
    // Paylaşılan bağlantı bir web sayfası (WhatsApp'ta tıklanabilsin diye); sayfa uygulamayı
    // gidelim://davet/<kod> ile açar. Kod, kullanıcının sunucudaki sabit davet kodu (profiles.invite_code).

    const val INVITE_WEB = "https://kintpon.github.io/bitirme-projesi-Gidelim/davet/?kod="
    const val INVITE_APP = "gidelim://davet/"

    fun inviteLink(code: String): String = INVITE_WEB + code

    // Bağlantıdan davet kodunu çıkarır (uygulama bağlantısı ya da web bağlantısı); bizim değilse null.
    fun parseInvite(link: String): String? {
        val code = when {
            link.startsWith(INVITE_APP) -> link.removePrefix(INVITE_APP).trimEnd('/')
            link.startsWith(INVITE_WEB) -> link.removePrefix(INVITE_WEB).substringBefore('&')
            else -> return null
        }
        return code.takeIf { Regex("[A-Za-z0-9]{4,64}").matches(it) }
    }

    // Uygulama bir davet bağlantısıyla açılınca kod burada bekler; giriş yapılınca ekran sorar.
    var pendingInvite by mutableStateOf<String?>(null)

    // Davet edenin bilgileri (kod geçersizse null)
    suspend fun inviter(code: String): Friend? = api.findByInviteCode(code)

    // Daveti kabul et: davet eden kişiyle doğrudan arkadaş olunur.
    suspend fun acceptInvite(code: String) {
        api.acceptInvite(code)
        refresh()
    }
}
