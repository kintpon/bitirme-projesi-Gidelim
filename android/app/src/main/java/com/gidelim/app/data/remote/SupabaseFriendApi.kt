package com.gidelim.app.data.remote

import com.gidelim.app.data.Friend
import com.gidelim.app.data.FriendApi
import com.gidelim.app.data.FriendLists
import com.gidelim.app.data.FriendRequest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// v_my_friends / search_users / profiles satırı
@Serializable
private data class UserDto(
    val id: String,
    val name: String = "",
    val username: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null
) {
    fun toFriend() = Friend(id, name.ifBlank { "@$username" }, username, avatarUrl?.takeIf { it.isNotBlank() })
}

// v_friend_requests satırı
@Serializable
private data class RequestDto(
    @SerialName("request_id") val requestId: Long,
    val direction: String, // INCOMING / OUTGOING
    @SerialName("user_id") val userId: String,
    val name: String = "",
    val username: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null
) {
    fun toRequest() = FriendRequest(requestId, UserDto(userId, name, username, avatarUrl).toFriend())
}

// Arkadaşlık işlemleri Supabase'te (docs/KUBRA_MOBIL_ENTEGRASYON.md "Arkadaşlar" bölümü).
class SupabaseFriendApi : FriendApi {

    private val db get() = Supabase.client

    override suspend fun load(): FriendLists {
        val friends = db.from("v_my_friends").select().decodeList<UserDto>().map { it.toFriend() }
        val requests = db.from("v_friend_requests").select().decodeList<RequestDto>()
        return FriendLists(
            friends = friends,
            incoming = requests.filter { it.direction == "INCOMING" }.map { it.toRequest() },
            outgoing = requests.filter { it.direction == "OUTGOING" }.map { it.toRequest() }
        )
    }

    override suspend fun search(query: String): List<Friend> =
        db.postgrest.rpc("search_users", buildJsonObject { put("p_query", query) })
            .decodeList<UserDto>().map { it.toFriend() }

    // Sunucu "SENT / ACCEPTED / ALREADY_SENT / ALREADY_FRIENDS" döndürür; listeler zaten yeniden alınıyor.
    override suspend fun sendRequest(userId: String) {
        db.postgrest.rpc("send_friend_request", buildJsonObject { put("p_user_id", userId) })
    }

    override suspend fun respond(requestId: Long, accept: Boolean) {
        db.postgrest.rpc("respond_friend_request", buildJsonObject {
            put("p_request_id", requestId)
            put("p_accept", accept)
        })
    }

    override suspend fun cancel(requestId: Long) {
        db.postgrest.rpc("cancel_friend_request", buildJsonObject { put("p_request_id", requestId) })
    }

    override suspend fun remove(userId: String) {
        db.postgrest.rpc("remove_friend", buildJsonObject { put("p_user_id", userId) })
    }

    // Profiller giriş yapan herkese açık; davet kodunun sahibini bul (sadece ad / kullanıcı adı / foto)
    override suspend fun findByInviteCode(code: String): Friend? =
        db.from("profiles").select(Columns.list("id", "name", "username", "avatar_url")) {
            filter { eq("invite_code", code) }
        }.decodeSingleOrNull<UserDto>()?.toFriend()

    override suspend fun acceptInvite(code: String) {
        db.postgrest.rpc("accept_invite", buildJsonObject { put("p_code", code) })
    }

    override suspend fun block(userId: String) {
        db.postgrest.rpc("block_user", buildJsonObject { put("p_user_id", userId) })
    }

    override suspend fun unblock(userId: String) {
        db.postgrest.rpc("unblock_user", buildJsonObject { put("p_user_id", userId) })
    }

    // v_blocked_users: id, name, username, avatar_url (sadece benim engellediklerim)
    override suspend fun blocked(): List<Friend> =
        db.from("v_blocked_users").select().decodeList<UserDto>().map { it.toFriend() }
}
