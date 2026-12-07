package com.gidelim.app.data.remote

import com.gidelim.app.data.Group
import com.gidelim.app.data.GroupApi
import com.gidelim.app.data.GroupData
import com.gidelim.app.data.GroupPlan
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

@Serializable
private data class GroupDto(
    val id: Long,
    val name: String,
    @SerialName("admin_id") val adminId: String
)

@Serializable
private data class MemberDto(
    @SerialName("group_id") val groupId: Long,
    @SerialName("user_id") val userId: String,
    val name: String = "",
    val username: String = ""
)

@Serializable
private data class SuggestionDto(
    val id: Long,
    @SerialName("group_id") val groupId: Long,
    @SerialName("event_id") val eventId: Long,
    @SerialName("suggested_by") val suggestedBy: String? = null,
    @SerialName("suggested_by_username") val suggestedByUsername: String? = null
)

@Serializable
private data class VoteDto(
    @SerialName("suggestion_id") val suggestionId: Long,
    @SerialName("user_id") val userId: String,
    val going: Boolean
)

// Grup işlemleri Supabase'te (docs/KUBRA_MOBIL_ENTEGRASYON.md "Gruplar" bölümü).
class SupabaseGroupApi : GroupApi {

    private val db get() = Supabase.client

    // Gruplar → üyeler → öneriler → oylar (4 istek; grup yoksa 1)
    override suspend fun load(): GroupData {
        val groups = db.from("v_my_groups").select().decodeList<GroupDto>()
        if (groups.isEmpty()) return GroupData(emptyList(), emptyList(), emptyMap())
        val groupIds = groups.map { it.id }

        val members = db.from("v_group_members").select {
            filter { isIn("group_id", groupIds) }
            order("joined_at", Order.ASCENDING)
        }.decodeList<MemberDto>()

        val suggestions = db.from("v_group_suggestions").select {
            filter { isIn("group_id", groupIds) }
            order("created_at", Order.ASCENDING)
        }.decodeList<SuggestionDto>()

        val votes = if (suggestions.isEmpty()) emptyList() else
            db.from("group_votes").select {
                filter { isIn("suggestion_id", suggestions.map { it.id }) }
            }.decodeList<VoteDto>()

        // Adlar: üyeler; gruptan çıkmış önerenler için kullanıcı adı
        val names = mutableMapOf<String, String>()
        suggestions.forEach { s ->
            if (s.suggestedBy != null && s.suggestedByUsername != null) names[s.suggestedBy] = "@${s.suggestedByUsername}"
        }
        members.forEach { names[it.userId] = it.name.ifBlank { "@${it.username}" } }

        return GroupData(
            groups = groups.map { g ->
                Group(
                    id = g.id.toInt(),
                    name = g.name,
                    memberIds = members.filter { it.groupId == g.id }.map { it.userId },
                    adminId = g.adminId
                )
            },
            plans = suggestions.map { s ->
                val mine = votes.filter { it.suggestionId == s.id }
                GroupPlan(
                    id = s.id.toInt(),
                    groupId = s.groupId.toInt(),
                    eventId = s.eventId.toInt(),
                    going = mine.filter { it.going }.map { it.userId }.toSet(),
                    notGoing = mine.filter { !it.going }.map { it.userId }.toSet(),
                    proposedBy = s.suggestedBy
                )
            },
            names = names
        )
    }

    override suspend fun create(name: String, memberIds: List<String>): Int =
        db.postgrest.rpc("create_group", buildJsonObject {
            put("p_name", name)
            putJsonArray("p_member_ids") { memberIds.forEach { add(it) } }
        }).decodeAs<Long>().toInt()

    override suspend fun addMember(groupId: Int, userId: String) {
        db.postgrest.rpc("add_group_member", buildJsonObject {
            put("p_group_id", groupId)
            put("p_user_id", userId)
        })
    }

    override suspend fun removeMember(groupId: Int, userId: String) {
        db.postgrest.rpc("remove_group_member", buildJsonObject {
            put("p_group_id", groupId)
            put("p_user_id", userId)
        })
    }

    override suspend fun delete(groupId: Int) {
        db.postgrest.rpc("delete_group", buildJsonObject { put("p_group_id", groupId) })
    }

    override suspend fun leave(groupId: Int) {
        db.postgrest.rpc("leave_group", buildJsonObject { put("p_group_id", groupId) })
    }

    override suspend fun suggest(groupId: Int, eventId: Int): Int =
        db.postgrest.rpc("suggest_event_to_group", buildJsonObject {
            put("p_group_id", groupId)
            put("p_event_id", eventId)
        }).decodeAs<Long>().toInt()

    override suspend fun deleteSuggestion(planId: Int) {
        db.postgrest.rpc("delete_group_suggestion", buildJsonObject { put("p_suggestion_id", planId) })
    }

    override suspend fun vote(planId: Int, going: Boolean) {
        db.postgrest.rpc("vote_group_suggestion", buildJsonObject {
            put("p_suggestion_id", planId)
            put("p_going", going)
        })
    }
}
