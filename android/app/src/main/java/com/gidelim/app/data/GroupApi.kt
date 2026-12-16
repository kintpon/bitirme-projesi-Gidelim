package com.gidelim.app.data

// Bekleyen grup daveti. Davet edilen kendi davetlerini, yönetici kendi gruplarına gönderilenleri görür.
data class GroupInvite(
    val id: Long,
    val groupId: Int,
    val groupName: String,
    val inviterId: String,
    val inviterName: String,
    val inviteeId: String,
    val inviteeName: String
)

// Kullanıcının grupları, öneriler (oylarıyla), üye adları ve bekleyen davetler (sunucudan bir seferde)
data class GroupData(
    val groups: List<Group>,
    val plans: List<GroupPlan>,
    val names: Map<String, String>, // kullanıcı id → ad (grup üyeleri ve öneren kişiler)
    val invites: List<GroupInvite> = emptyList()
)

// Grup işlemlerinin nereden yapıldığı. Uygulamada Supabase (remote/SupabaseGroupApi),
// testlerde sahte (FakeGroupApi). GroupRepository sadece bu arayüzü bilir.
interface GroupApi {
    suspend fun load(): GroupData
    // Grubu kurar; memberIds'teki arkadaşlara davet gider (doğrudan eklenmezler)
    suspend fun create(name: String, memberIds: List<String>): Int
    // Sadece yönetici, arkadaşını davet eder. Hata kodları: ALREADY_MEMBER, NOT_FRIEND, BLOCKED
    suspend fun invite(groupId: Int, userId: String)
    // Davet edilen kişi kabul / ret eder (kabulde gruba üye olur)
    suspend fun respondInvite(inviteId: Long, accept: Boolean)
    // Yönetici bekleyen daveti iptal eder
    suspend fun cancelInvite(inviteId: Long)
    suspend fun removeMember(groupId: Int, userId: String)
    suspend fun delete(groupId: Int)
    // Yönetici ayrılırsa yönetim en eski üyeye geçer; kimse kalmazsa grup silinir (sunucu yapar)
    suspend fun leave(groupId: Int)
    // Gruba etkinlik öner; öneri id'si (zaten önerildiyse mevcut öneri)
    suspend fun suggest(groupId: Int, eventId: Int): Int
    suspend fun vote(planId: Int, going: Boolean)
    // Öneriyi sil (öneren kişi ya da yönetici); oylar da silinir
    suspend fun deleteSuggestion(planId: Int)
}

// Sunucunun sahte hâli (testler için): sunucudaki kurallarla aynı çalışır.
class FakeGroupApi : GroupApi {

    private class G(val id: Int, var name: String, var adminId: String, val members: MutableList<String>)
    private class S(val id: Int, val groupId: Int, val eventId: Int, val by: String?, val votes: MutableMap<String, Boolean>)

    private val groups = mutableListOf<G>()
    private val suggestions = mutableListOf<S>()
    private val invites = mutableListOf<GroupInvite>()
    private var nextGroup = 1
    private var nextSuggestion = 1
    private var nextInvite = 1L
    // Testler için: davet edilemeyecek kişiler (engelleme)
    val blockedIds = mutableSetOf<String>()

    private fun nameOf(id: String) = FakeUsers.all.find { it.id == id }?.name ?: id

    // Testler için: davet edilen kişi daveti kabul etti (gruba üye olur)
    fun acceptInviteAs(userId: String, groupId: Int) {
        val inv = invites.find { it.groupId == groupId && it.inviteeId == userId } ?: return
        groups.find { it.id == groupId }?.members?.let { if (userId !in it) it.add(userId) }
        invites.remove(inv)
    }

    // Testler için: başka bir yöneticinin beni (ya da birini) davet etmesi
    fun inviteAs(adminId: String, groupId: Int, userId: String): Long {
        val g = groups.first { it.id == groupId }
        val inv = GroupInvite(nextInvite++, groupId, g.name, adminId, nameOf(adminId), userId, nameOf(userId))
        invites.add(inv)
        return inv.id
    }
    private val me get() = AuthRepository.userId

    // Testler için: başka birinin yönettiği, benim de üye olduğum bir grup
    fun addGroupOf(adminId: String, name: String, members: List<String>): Int {
        val g = G(nextGroup++, name, adminId, (listOf(adminId) + members).distinct().toMutableList())
        groups.add(g)
        return g.id
    }

    // Testler için: başka bir üyenin oyu
    fun voteAs(userId: String, planId: Int, going: Boolean) {
        suggestions.find { it.id == planId }?.votes?.set(userId, going)
    }

    // Testler için: grubun şu anki yöneticisi (grup yoksa null)
    fun adminOf(groupId: Int): String? = groups.find { it.id == groupId }?.adminId

    private fun group(id: Int) = groups.find { it.id == id } ?: throw IllegalStateException("NOT_GROUP_MEMBER")
    private fun requireAdmin(id: Int) = group(id).also { if (it.adminId != me) throw IllegalStateException("NOT_GROUP_ADMIN") }

    override suspend fun load(): GroupData {
        val mine = groups.filter { me in it.members }
        val ids = mine.map { it.id }.toSet()
        val plans = suggestions.filter { it.groupId in ids }.map { s ->
            GroupPlan(
                id = s.id, groupId = s.groupId, eventId = s.eventId,
                going = s.votes.filterValues { it }.keys,
                notGoing = s.votes.filterValues { !it }.keys,
                proposedBy = s.by
            )
        }
        val names = FakeUsers.all.associate { it.id to it.name }
        val visible = invites.filter { it.inviteeId == me || groups.find { g -> g.id == it.groupId }?.adminId == me }
        return GroupData(mine.map { Group(it.id, it.name, it.members.toList(), it.adminId) }, plans, names, visible)
    }

    override suspend fun create(name: String, memberIds: List<String>): Int {
        val id = addGroupOf(me, name.trim(), emptyList())
        memberIds.filter { it != me }.forEach { invite(id, it) }
        return id
    }

    override suspend fun invite(groupId: Int, userId: String) {
        val g = requireAdmin(groupId)
        if (userId in blockedIds) throw IllegalStateException("BLOCKED")
        if (userId in g.members) throw IllegalStateException("ALREADY_MEMBER")
        if (invites.none { it.groupId == groupId && it.inviteeId == userId }) {
            invites.add(GroupInvite(nextInvite++, groupId, g.name, me, nameOf(me), userId, nameOf(userId)))
        }
    }

    override suspend fun respondInvite(inviteId: Long, accept: Boolean) {
        val inv = invites.find { it.id == inviteId && it.inviteeId == me } ?: throw IllegalStateException("INVITE_NOT_FOUND")
        if (accept) groups.find { it.id == inv.groupId }?.members?.let { if (me !in it) it.add(me) }
        invites.remove(inv)
    }

    override suspend fun cancelInvite(inviteId: Long) {
        val inv = invites.find { it.id == inviteId } ?: throw IllegalStateException("INVITE_NOT_FOUND")
        requireAdmin(inv.groupId)
        invites.remove(inv)
    }

    override suspend fun removeMember(groupId: Int, userId: String) {
        val g = requireAdmin(groupId)
        if (userId == me) throw IllegalStateException("ADMIN_CANNOT_REMOVE_SELF")
        g.members.remove(userId)
    }

    override suspend fun delete(groupId: Int) {
        requireAdmin(groupId)
        groups.removeAll { it.id == groupId }
        suggestions.removeAll { it.groupId == groupId }
        invites.removeAll { it.groupId == groupId }
    }

    override suspend fun leave(groupId: Int) {
        val g = group(groupId)
        if (me !in g.members) throw IllegalStateException("NOT_GROUP_MEMBER")
        g.members.remove(me)
        if (g.members.isEmpty()) {
            groups.remove(g)
            suggestions.removeAll { it.groupId == groupId }
        } else if (g.adminId == me) {
            g.adminId = g.members.first() // en eski üye
        }
    }

    override suspend fun suggest(groupId: Int, eventId: Int): Int {
        val g = group(groupId)
        if (me !in g.members) throw IllegalStateException("NOT_GROUP_MEMBER")
        suggestions.find { it.groupId == groupId && it.eventId == eventId }?.let { return it.id }
        val s = S(nextSuggestion++, groupId, eventId, me, mutableMapOf())
        suggestions.add(s)
        return s.id
    }

    override suspend fun vote(planId: Int, going: Boolean) {
        val s = suggestions.find { it.id == planId } ?: throw IllegalStateException("NOT_GROUP_MEMBER")
        if (me !in group(s.groupId).members) throw IllegalStateException("NOT_GROUP_MEMBER")
        s.votes[me] = going
    }

    // Testler için: başka birinin önerisi
    fun suggestAs(userId: String, groupId: Int, eventId: Int): Int {
        val s = S(nextSuggestion++, groupId, eventId, userId, mutableMapOf(userId to true))
        suggestions.add(s)
        return s.id
    }

    override suspend fun deleteSuggestion(planId: Int) {
        val s = suggestions.find { it.id == planId } ?: throw IllegalStateException("SUGGESTION_NOT_FOUND")
        val g = group(s.groupId)
        if (me !in g.members) throw IllegalStateException("NOT_GROUP_MEMBER")
        if (me != g.adminId && me != s.by) throw IllegalStateException("NOT_ALLOWED")
        suggestions.remove(s)
    }
}
