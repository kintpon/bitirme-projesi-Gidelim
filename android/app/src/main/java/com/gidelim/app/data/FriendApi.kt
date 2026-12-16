package com.gidelim.app.data

// Arkadaş listesi, gelen ve gönderilen istekler (sunucudan bir seferde)
data class FriendLists(
    val friends: List<Friend>,
    val incoming: List<FriendRequest>,
    val outgoing: List<FriendRequest>
)

// Arkadaşlık işlemlerinin nereden yapıldığı. Uygulamada Supabase (remote/SupabaseFriendApi),
// testlerde sahte (FakeFriendApi). FriendRepository sadece bu arayüzü bilir.
interface FriendApi {
    suspend fun load(): FriendLists
    // Kullanıcı adının başı ya da adında geçen kişiler (kendisi hariç)
    suspend fun search(query: String): List<Friend>
    suspend fun sendRequest(userId: String)
    suspend fun respond(requestId: Long, accept: Boolean)
    suspend fun cancel(requestId: Long)
    suspend fun remove(userId: String)
    // Davet kodunun sahibi (yoksa null)
    suspend fun findByInviteCode(code: String): Friend?
    // Davet kabul: kod sahibiyle doğrudan arkadaş olunur
    suspend fun acceptInvite(code: String)
    // Engelle: arkadaşlık ve bekleyen istekler silinir, birbirlerine istek gönderemezler (sunucu yapar).
    // İki yönden birinde engel varsa istek / davet "BLOCKED" hatası verir; kimin engellediği söylenmez.
    suspend fun block(userId: String)
    suspend fun unblock(userId: String)
    // Benim engellediklerim
    suspend fun blocked(): List<Friend>
}

// Testlerdeki sahte kullanıcılar. Davet kodları "kod" + kullanıcı adı (noktasız).
object FakeUsers {
    val all = listOf(
        Friend("u1", "Elif K.", "elif.k"),
        Friend("u2", "Mert A.", "mert.a"),
        Friend("u3", "Zeynep T.", "zeynep.t"),
        Friend("u4", "Can D.", "can.d"),
        Friend("u5", "Selin Y.", "selin.y"),
        Friend("u6", "Burak Ö.", "burak.o"),
        Friend("u7", "Deniz A.", "deniz.a"),
        Friend("u8", "Ece S.", "ece.s"),
        Friend("u9", "Ali R.", "ali.r"),
        Friend("u10", "Nil B.", "nil.b")
    )

    fun inviteCode(user: Friend) = "kod" + user.username.replace(".", "")
}

// Sunucunun sahte hâli (testler için): sunucudaki kurallarla aynı çalışır.
class FakeFriendApi : FriendApi {

    private class Row(val id: Long, val from: String, val to: String, var accepted: Boolean)

    private val rows = mutableListOf<Row>()
    private var nextId = 1L
    private val me get() = AuthRepository.userId
    private val myBlocks = mutableSetOf<String>()      // benim engellediklerim
    val blockedMe = mutableSetOf<String>()             // testler için: beni engelleyenler
    private fun isBlocked(id: String) = id in myBlocks || id in blockedMe

    private fun user(id: String) = FakeUsers.all.find { it.id == id }
    private fun pair(a: String, b: String) =
        rows.find { (it.from == a && it.to == b) || (it.from == b && it.to == a) }

    // Testler için: bir kullanıcı bana istek göndermiş olsun
    fun requestFrom(userId: String) {
        if (pair(me, userId) == null) rows.add(Row(nextId++, userId, me, false))
    }

    override suspend fun load(): FriendLists {
        val mine = rows.filter { me == it.from || me == it.to }
        return FriendLists(
            friends = mine.filter { it.accepted }.mapNotNull { user(if (it.from == me) it.to else it.from) },
            incoming = mine.filter { !it.accepted && it.to == me }.mapNotNull { r -> user(r.from)?.let { FriendRequest(r.id, it) } },
            outgoing = mine.filter { !it.accepted && it.from == me }.mapNotNull { r -> user(r.to)?.let { FriendRequest(r.id, it) } }
        )
    }

    override suspend fun search(query: String): List<Friend> {
        val q = normalizeText(query.trim().removePrefix("@"))
        if (q.isEmpty()) return emptyList()
        return FakeUsers.all.filter { !isBlocked(it.id) }
            .filter { normalizeText(it.username).startsWith(q) || normalizeText(it.name).contains(q) }
    }

    override suspend fun sendRequest(userId: String) {
        val r = pair(me, userId)
        when {
            user(userId) == null -> throw IllegalStateException("USER_NOT_FOUND")
            isBlocked(userId) -> throw IllegalStateException("BLOCKED")
            r == null -> rows.add(Row(nextId++, me, userId, false))
            !r.accepted && r.to == me -> r.accepted = true // karşı taraf zaten istemiş
        }
    }

    override suspend fun respond(requestId: Long, accept: Boolean) {
        val r = rows.find { it.id == requestId && it.to == me && !it.accepted }
            ?: throw IllegalStateException("REQUEST_NOT_FOUND")
        if (accept) r.accepted = true else rows.remove(r)
    }

    override suspend fun cancel(requestId: Long) {
        val r = rows.find { it.id == requestId && it.from == me && !it.accepted }
            ?: throw IllegalStateException("REQUEST_NOT_FOUND")
        rows.remove(r)
    }

    override suspend fun remove(userId: String) {
        pair(me, userId)?.takeIf { it.accepted }?.let { rows.remove(it) }
    }

    override suspend fun findByInviteCode(code: String): Friend? =
        FakeUsers.all.find { FakeUsers.inviteCode(it) == code }

    override suspend fun acceptInvite(code: String) {
        val owner = findByInviteCode(code) ?: throw IllegalStateException("INVITE_NOT_FOUND")
        if (isBlocked(owner.id)) throw IllegalStateException("BLOCKED")
        val r = pair(me, owner.id)
        if (r == null) rows.add(Row(nextId++, owner.id, me, true)) else r.accepted = true
    }

    override suspend fun block(userId: String) {
        if (user(userId) == null) throw IllegalStateException("USER_NOT_FOUND")
        myBlocks.add(userId)
        pair(me, userId)?.let { rows.remove(it) } // arkadaşlık ve bekleyen istekler silinir
    }

    override suspend fun unblock(userId: String) {
        myBlocks.remove(userId) // arkadaşlık geri gelmez
    }

    override suspend fun blocked(): List<Friend> = myBlocks.mapNotNull { user(it) }
}
