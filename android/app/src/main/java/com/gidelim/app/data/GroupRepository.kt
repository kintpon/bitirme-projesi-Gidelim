package com.gidelim.app.data

import androidx.compose.runtime.mutableStateListOf

// Kullanıcının kendi id'si (oylarda ve üye listelerinde "ben")
const val ME = 0

// Gruplar ve grup planları.
// ŞİMDİLİK: bellekte tutulan gruplar (uygulama kapanınca sıfırlanır).
// Backend gelince gruplar, üyeler ve oylar sunucuya kaydedilecek; ekranlar aynı kalacak.
//
// Kurallar:
//  - Grubu kuran kişi yöneticidir.
//  - Sadece yönetici kişi ekler, kişi çıkarır ve grubu siler.
//  - Diğer üyeler sadece gruptan ayrılabilir.
object GroupRepository {

    // Gruba eklenebilecek kişiler: sadece arkadaşlar (FriendRepository)
    val friends: List<Friend>
        get() = FriendRepository.friends()

    private val groups = mutableStateListOf(
        Group(1, "Kampüs Ekibi", memberIds = listOf(ME, 1, 2, 3), adminId = ME),
        Group(2, "Hafta Sonu Kulübü", memberIds = listOf(4, ME, 5), adminId = 4) // yöneticisi Can D.
    )

    private val plans = mutableStateListOf(
        GroupPlan(1, groupId = 1, eventId = 8, going = setOf(1, 2), notGoing = setOf(3), proposedBy = 1),
        GroupPlan(2, groupId = 1, eventId = 11, going = setOf(3), proposedBy = 3),
        GroupPlan(3, groupId = 2, eventId = 5, going = setOf(4, 5, ME), proposedBy = 5)
    )

    // Arkadaşlıktan çıkarılan biri hâlâ grupta olabilir; adı tüm kullanıcılardan bulunur.
    fun nameOf(id: Int): String = if (id == ME) localized("Sen", "You") else FriendRepository.user(id)?.name ?: "?"

    // Kullanıcının üyesi olduğu gruplar
    fun myGroups(): List<Group> = groups.filter { ME in it.memberIds }

    fun getGroup(id: Int): Group? = groups.find { it.id == id }

    fun isAdmin(group: Group): Boolean = group.adminId == ME

    fun plansFor(groupId: Int): List<GroupPlan> = plans.filter { it.groupId == groupId }

    // "Gruba öner" ekranındaki arama: grup adında geçenler (Türkçe harf farkı önemsiz)
    fun searchMyGroups(query: String): List<Group> {
        val q = normalizeText(query.trim())
        return myGroups().filter { q.isEmpty() || normalizeText(it.name).contains(q) }
    }

    fun isProposed(groupId: Int, eventId: Int): Boolean =
        plans.any { it.groupId == groupId && it.eventId == eventId }

    // Yeni grup: kuran kişi (ME) üye ve yönetici olur. Yeni grubun id'sini döndürür.
    fun createGroup(name: String, friendIds: List<Int>): Int {
        val id = (groups.maxOfOrNull { it.id } ?: 0) + 1
        groups.add(Group(id, name.trim(), memberIds = listOf(ME) + friendIds, adminId = ME))
        return id
    }

    // --- Sadece yönetici ---

    fun addMembers(groupId: Int, friendIds: List<Int>) {
        val i = groups.indexOfFirst { it.id == groupId }
        if (i < 0 || !isAdmin(groups[i])) return
        val g = groups[i]
        groups[i] = g.copy(memberIds = g.memberIds + friendIds.filter { it !in g.memberIds })
    }

    fun removeMember(groupId: Int, memberId: Int) {
        val i = groups.indexOfFirst { it.id == groupId }
        if (i < 0 || !isAdmin(groups[i]) || memberId == groups[i].adminId) return
        groups[i] = groups[i].copy(memberIds = groups[i].memberIds - memberId)
        removeVotes(groupId, memberId)
    }

    fun deleteGroup(groupId: Int) {
        val g = getGroup(groupId) ?: return
        if (!isAdmin(g)) return
        plans.removeAll { it.groupId == groupId }
        groups.remove(g)
    }

    // --- Yönetici olmayan üyeler ---

    fun leaveGroup(groupId: Int) {
        val i = groups.indexOfFirst { it.id == groupId }
        if (i < 0 || isAdmin(groups[i])) return // yönetici ayrılmaz, grubu siler
        groups[i] = groups[i].copy(memberIds = groups[i].memberIds - ME)
        removeVotes(groupId, ME)
    }

    // --- Planlar ---

    // Gruba etkinlik önerir (aynı etkinlik iki kez önerilmez). Öneren otomatik "varım" sayılır.
    fun proposeEvent(groupId: Int, eventId: Int) {
        if (plans.any { it.groupId == groupId && it.eventId == eventId }) return
        val id = (plans.maxOfOrNull { it.id } ?: 0) + 1
        plans.add(GroupPlan(id, groupId, eventId, setOf(ME), proposedBy = ME))
    }

    // Öneriyi kim kaldırabilir: öneren kişi ya da grubun yöneticisi.
    fun canDeletePlan(plan: GroupPlan): Boolean {
        val group = getGroup(plan.groupId) ?: return false
        return plan.proposedBy == ME || isAdmin(group)
    }

    // Öneriyi (ve verilen Varım / Yokum cevaplarını) siler.
    fun deletePlan(planId: Int) {
        val plan = plans.find { it.id == planId } ?: return
        if (!canDeletePlan(plan)) return
        plans.remove(plan)
    }

    // Kullanıcının cevabı: true = Varım, false = Yokum. Fikir istediği zaman değiştirilebilir.
    fun setMyVote(planId: Int, going: Boolean) {
        val i = plans.indexOfFirst { it.id == planId }
        if (i < 0) return
        val p = plans[i]
        plans[i] = if (going) p.copy(going = p.going + ME, notGoing = p.notGoing - ME)
                   else p.copy(going = p.going - ME, notGoing = p.notGoing + ME)
    }

    // Gruptan çıkan kişinin oylarını planlardan siler
    private fun removeVotes(groupId: Int, memberId: Int) {
        for (i in plans.indices) {
            val p = plans[i]
            if (p.groupId == groupId && (memberId in p.going || memberId in p.notGoing)) {
                plans[i] = p.copy(going = p.going - memberId, notGoing = p.notGoing - memberId)
            }
        }
    }
}
