package com.gidelim.app.data

// Kullanıcının grupları, öneriler (oylarıyla) ve üye adları (sunucudan bir seferde)
data class GroupData(
    val groups: List<Group>,
    val plans: List<GroupPlan>,
    val names: Map<String, String> // kullanıcı id → ad (grup üyeleri ve öneren kişiler)
)

// Grup işlemlerinin nereden yapıldığı. Uygulamada Supabase (remote/SupabaseGroupApi),
// testlerde sahte (FakeGroupApi). GroupRepository sadece bu arayüzü bilir.
interface GroupApi {
    suspend fun load(): GroupData
    suspend fun create(name: String, memberIds: List<String>): Int
    suspend fun addMember(groupId: Int, userId: String)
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
    private var nextGroup = 1
    private var nextSuggestion = 1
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
        return GroupData(mine.map { Group(it.id, it.name, it.members.toList(), it.adminId) }, plans, names)
    }

    override suspend fun create(name: String, memberIds: List<String>): Int =
        addGroupOf(me, name.trim(), memberIds)

    override suspend fun addMember(groupId: Int, userId: String) {
        val g = requireAdmin(groupId)
        if (userId !in g.members) g.members.add(userId)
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
