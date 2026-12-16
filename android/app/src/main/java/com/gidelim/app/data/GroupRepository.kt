package com.gidelim.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Kullanıcının kendi id'si (oylarda ve üye listelerinde "ben"): oturumdaki hesabın kimliği
val ME: String get() = AuthRepository.userId

// Gruplar ve grup planları. Veriler sunucuda (remote/SupabaseGroupApi).
// Her işlemden sonra gruplar sunucudan yeniden alınır (ekranda hep sunucudaki hâl görünür).
//
// Kurallar (sunucu da aynısını uygular):
//  - Grubu kuran kişi yöneticidir.
//  - Sadece yönetici kişi ekler, kişi çıkarır ve grubu siler. Gruba sadece arkadaşlar eklenir.
//  - Herkes gruptan ayrılabilir; yönetici ayrılırsa yönetim gruptaki en eski üyeye geçer,
//    grupta kimse kalmazsa grup silinir.
object GroupRepository {

    // MainActivity uygulamada Supabase'i koyar; testlerde sahte kalır.
    var api: GroupApi = FakeGroupApi()

    private val groups = mutableStateListOf<Group>()
    private val plans = mutableStateListOf<GroupPlan>()
    private val names = mutableStateMapOf<String, String>()
    private val invites = mutableStateListOf<GroupInvite>()

    // Gruplar en az bir kez sunucudan geldi mi? (Gelene kadar ekranda bekleme gösterilir)
    var loaded by mutableStateOf(false)
        private set

    // Gruba eklenebilecek kişiler: sadece arkadaşlar (FriendRepository)
    val friends: List<Friend>
        get() = FriendRepository.friends()

    // Kaçıncı yükleme. Aynı anda birden fazla yükleme olabiliyor (ekran açılınca başlayan yenileme sürerken
    // kullanıcı öneri yapıp oy veriyor). Önce başlayan ama sonra biten yükleme eski veriyi getirir;
    // onu yazarsak yeni öneri / oy listeden kaybolur. Bu yüzden sadece en son başlayan yüklemenin sonucu yazılır.
    private var loadGeneration = 0

    // Sunucudan grupları ve planları al. İnternet yoksa hata fırlatır.
    // Gruptan çıkmış birinin eski oyu sayılmaz (sadece şu anki üyelerin oyları gösterilir).
    suspend fun refresh() {
        val generation = ++loadGeneration
        val data = api.load()
        if (generation != loadGeneration) return // bu arada daha yeni bir yükleme başladı; eski sonuç yazılmaz
        val members = data.groups.associate { it.id to it.memberIds.toSet() }
        groups.clear(); groups.addAll(data.groups)
        plans.clear()
        plans.addAll(data.plans.filter { it.groupId in members }.map { p ->
            val m = members.getValue(p.groupId)
            p.copy(going = p.going intersect m, notGoing = p.notGoing intersect m)
        })
        names.clear(); names.putAll(data.names)
        data.invites.forEach { if (it.inviteeId !in names) names[it.inviteeId] = it.inviteeName }
        invites.clear(); invites.addAll(data.invites)
        loaded = true
    }

    // Arka planda yenile; hata olursa eldeki listeyle devam
    suspend fun refreshQuietly() {
        try {
            refresh()
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        }
    }

    // Çıkışta / başka hesapla girişte: önceki kullanıcının grupları silinir
    fun clear() {
        loadGeneration++ // çıkıştan önce başlamış bir yükleme eski kullanıcının gruplarını geri yazmasın
        groups.clear(); plans.clear(); names.clear(); invites.clear()
        loaded = false
    }

    // Arkadaşlıktan çıkarılan biri hâlâ grupta olabilir; adı sunucudan gelen üye listesinden bulunur.
    fun nameOf(id: String?): String = when {
        id == null -> "?"
        id == ME -> localized("Sen", "You")
        else -> names[id] ?: FriendRepository.user(id)?.name ?: "?"
    }

    // Kullanıcının üyesi olduğu gruplar
    fun myGroups(): List<Group> = groups.filter { ME in it.memberIds }

    fun getGroup(id: Int): Group? = groups.find { it.id == id }

    fun isAdmin(group: Group): Boolean = group.adminId == ME

    fun plansFor(groupId: Int): List<GroupPlan> = plans.filter { it.groupId == groupId }

    // Bana gelen grup davetleri (Gruplar ekranının üstünde, Katıl / Reddet)
    fun invitesForMe(): List<GroupInvite> = invites.filter { it.inviteeId == ME }

    // Yöneticinin gördüğü, gruba gönderilmiş ve henüz cevaplanmamış davetler
    fun pendingInvites(groupId: Int): List<GroupInvite> = invites.filter { it.groupId == groupId && it.inviteeId != ME }

    fun isInvited(groupId: Int, userId: String): Boolean = invites.any { it.groupId == groupId && it.inviteeId == userId }

    // "Gruba öner" ekranındaki arama: grup adında geçenler (Türkçe harf farkı önemsiz)
    fun searchMyGroups(query: String): List<Group> {
        val q = normalizeText(query.trim())
        return myGroups().filter { q.isEmpty() || normalizeText(it.name).contains(q) }
    }

    fun isProposed(groupId: Int, eventId: Int): Boolean =
        plans.any { it.groupId == groupId && it.eventId == eventId }

    // ---- İşlemler (sunucuya gider; hata olursa fırlatır, ekran "yapılamadı" der) ----

    // Yeni grup: kuran kişi (ME) üye ve yönetici olur; seçilen arkadaşlara davet gider. Yeni grubun id'sini döndürür.
    suspend fun createGroup(name: String, friendIds: List<String>): Int {
        val id = api.create(name.trim(), friendIds)
        refresh()
        return id
    }

    // --- Sadece yönetici ---

    // Arkadaşları gruba davet et (doğrudan eklenmezler; kabul edince üye olurlar).
    // Biri davet edilemezse diğerleri yine davet edilir; sonra ilk hata fırlatılır (ekran mesajını gösterir).
    suspend fun inviteMembers(groupId: Int, friendIds: List<String>) {
        val g = getGroup(groupId) ?: return
        if (!isAdmin(g)) return
        var firstError: Exception? = null
        friendIds.filter { it !in g.memberIds && !isInvited(groupId, it) }.forEach { id ->
            try {
                api.invite(groupId, id)
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                if (firstError == null) firstError = e
            }
        }
        refresh()
        firstError?.let { throw it }
    }

    suspend fun cancelInvite(inviteId: Long) {
        api.cancelInvite(inviteId)
        refresh()
    }

    suspend fun removeMember(groupId: Int, memberId: String) {
        val g = getGroup(groupId) ?: return
        if (!isAdmin(g) || memberId == g.adminId) return
        api.removeMember(groupId, memberId)
        refresh()
    }

    suspend fun deleteGroup(groupId: Int) {
        val g = getGroup(groupId) ?: return
        if (!isAdmin(g)) return
        api.delete(groupId)
        refresh()
    }

    // --- Herkes ---

    // Gelen daveti cevapla: Katıl (gruba üye olunur) ya da Reddet. Sonra gruplar listesi yenilenir.
    suspend fun respondInvite(inviteId: Long, accept: Boolean) {
        if (invitesForMe().none { it.id == inviteId }) return
        api.respondInvite(inviteId, accept)
        refresh()
    }

    // Gruptan ayrıl. Yönetici ayrılırsa yönetim en eski üyeye geçer (sunucu yapar).
    suspend fun leaveGroup(groupId: Int) {
        if (getGroup(groupId) == null) return
        api.leave(groupId)
        refresh()
    }

    // --- Planlar ---

    // Gruba etkinlik önerir (aynı etkinlik iki kez önerilmez). Öneren otomatik "varım" sayılır.
    suspend fun proposeEvent(groupId: Int, eventId: Int) {
        if (isProposed(groupId, eventId)) return
        val planId = api.suggest(groupId, eventId)
        api.vote(planId, going = true)
        refresh()
    }

    // Öneriyi sadece öneren kişi ya da grup yöneticisi silebilir.
    fun canDeletePlan(plan: GroupPlan): Boolean {
        val g = getGroup(plan.groupId) ?: return false
        return plan.proposedBy == ME || isAdmin(g)
    }

    suspend fun deletePlan(planId: Int) {
        val plan = plans.find { it.id == planId } ?: return
        if (!canDeletePlan(plan)) return
        api.deleteSuggestion(planId)
        refresh()
    }

    // Kullanıcının cevabı: true = Varım, false = Yokum. Fikir istediği zaman değiştirilebilir.
    suspend fun setMyVote(planId: Int, going: Boolean) {
        if (plans.none { it.id == planId }) return
        api.vote(planId, going)
        refresh()
    }
}
