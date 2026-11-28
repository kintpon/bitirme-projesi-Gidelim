package com.gidelim.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

// Biriyle olan arkadaşlık durumu
enum class FriendStatus { FRIEND, REQUEST_SENT, REQUEST_RECEIVED, NONE }

// Arkadaşlar, arkadaşlık istekleri ve davet bağlantısı.
// İki yol var: (1) kullanıcı adıyla arayıp istek göndermek, karşı taraf kabul edince arkadaş olunur;
// (2) davet bağlantısı / QR kodu: açan kişi davet edenle doğrudan arkadaş olur.
// ŞİMDİLİK SAHTE: kullanıcılar uydurma, gönderilen istekler kabul edilmeden bekler.
// Backend gelince (Tuğra) kullanıcı arama, istekler ve davetler sunucudan gelecek; ekranlar aynı kalacak.
object FriendRepository {

    private val TR = Locale.forLanguageTag("tr")

    // Uygulamadaki (sahte) kullanıcılar
    val users = listOf(
        Friend(1, "Elif K.", "elif.k"),
        Friend(2, "Mert A.", "mert.a"),
        Friend(3, "Zeynep T.", "zeynep.t"),
        Friend(4, "Can D.", "can.d"),
        Friend(5, "Selin Y.", "selin.y"),
        Friend(6, "Burak Ö.", "burak.o"),
        Friend(7, "Deniz A.", "deniz.a"),
        Friend(8, "Ece S.", "ece.s"),
        Friend(9, "Ali R.", "ali.r"),
        Friend(10, "Nil B.", "nil.b")
    )

    private val friendIds = mutableStateListOf(1, 2, 3, 4, 5, 6)
    private val incoming = mutableStateListOf(7) // Deniz A. arkadaşlık isteği göndermiş
    private val outgoing = mutableStateListOf<Int>()

    fun user(id: Int): Friend? = users.find { it.id == id }

    fun userByUsername(username: String): Friend? = users.find { it.username == username }

    fun friends(): List<Friend> = users.filter { it.id in friendIds }

    fun incomingRequests(): List<Friend> = incoming.mapNotNull { user(it) }

    fun outgoingRequests(): List<Friend> = outgoing.mapNotNull { user(it) }

    fun status(id: Int): FriendStatus = when (id) {
        in friendIds -> FriendStatus.FRIEND
        in outgoing -> FriendStatus.REQUEST_SENT
        in incoming -> FriendStatus.REQUEST_RECEIVED
        else -> FriendStatus.NONE
    }

    // Kullanıcı adında ya da adında geçenler ("@" ile yazılsa da olur). Boş aramada liste boş.
    fun search(query: String): List<Friend> {
        val q = normalizeText(query.trim().removePrefix("@"))
        if (q.isEmpty()) return emptyList()
        return users.filter { normalizeText(it.username).contains(q) || normalizeText(it.name).contains(q) }
    }

    // İstek gönder. Karşı taraf zaten bize istek gönderdiyse doğrudan arkadaş olunur.
    fun sendRequest(id: Int) {
        when (status(id)) {
            FriendStatus.NONE -> if (user(id) != null) outgoing.add(id)
            FriendStatus.REQUEST_RECEIVED -> accept(id)
            else -> {}
        }
    }

    fun cancelRequest(id: Int) {
        outgoing.remove(id)
    }

    fun accept(id: Int) {
        if (incoming.remove(id)) friendIds.add(id)
    }

    fun decline(id: Int) {
        incoming.remove(id)
    }

    // Arkadaşlıktan çıkarmak kişiyi ortak gruplardan çıkarmaz (gruplar ayrı yönetiliyor).
    fun removeFriend(id: Int) {
        friendIds.remove(id)
    }

    // ---- Davet bağlantısı / QR ----
    // Şimdilik uygulamanın kendi bağlantı biçimi (gidelim://davet/kullaniciadi).
    // Backend'le birlikte gerçek bir web adresi (https://...) olacak ki WhatsApp'ta tıklanabilsin.

    const val INVITE_PREFIX = "gidelim://davet/"

    fun inviteLink(username: String): String = INVITE_PREFIX + username

    // Bağlantıdan kullanıcı adını çıkarır; bağlantı bizim değilse null.
    fun parseInvite(link: String): String? =
        link.takeIf { it.startsWith(INVITE_PREFIX) }
            ?.removePrefix(INVITE_PREFIX)
            ?.trimEnd('/')
            ?.takeIf { ProfileRepository.validateUsername(it) == null }

    // Uygulama bir davet bağlantısıyla açılınca burada bekler; ekran sorar.
    var pendingInvite by mutableStateOf<String?>(null)

    // Daveti kabul et: davet eden kişiyle arkadaş olunur. Kişi bulunamazsa null.
    fun acceptInvite(username: String): Friend? {
        val friend = userByUsername(username) ?: return null
        incoming.remove(friend.id)
        outgoing.remove(friend.id)
        if (friend.id !in friendIds) friendIds.add(friend.id)
        return friend
    }
}
