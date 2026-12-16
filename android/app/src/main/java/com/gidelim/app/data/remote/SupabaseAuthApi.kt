package com.gidelim.app.data.remote

import com.gidelim.app.data.AuthApi
import com.gidelim.app.data.AuthError
import com.gidelim.app.data.AuthException
import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.Category
import com.gidelim.app.data.FreeTime
import com.gidelim.app.data.UserPreferences
import com.gidelim.app.data.RemoteProfile
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class ProfileDto(
    val name: String = "",
    val username: String = "",
    val bio: String = "",
    val interests: List<String> = emptyList(),
    @SerialName("interest_tags") val interestTags: List<String> = emptyList(),
    @SerialName("budget_min") val budgetMin: Int? = null,
    @SerialName("budget_max") val budgetMax: Int? = null,
    @SerialName("disliked_categories") val dislikedCategories: List<String> = emptyList(),
    @SerialName("free_time") val freeTime: List<String> = emptyList(),
    @SerialName("birth_date") val birthDate: String? = null, // "2003-05-14"
    @SerialName("birth_year") val birthYear: Int? = null,   // geçiş dönemi (eski hesaplar)
    @SerialName("is_student") val isStudent: Boolean = false,
    @SerialName("prefers_accessible") val prefersAccessible: Boolean = false,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("invite_code") val inviteCode: String = ""
)

@Serializable
private data class InterestsUpdate(
    val interests: List<String>,
    @SerialName("interest_tags") val interestTags: List<String>
)

@Serializable
private data class ProfileUpdate(val name: String, val username: String, val bio: String)

// Öneri tercihleri. null bütçe = sınır yok (null olarak gönderilir).
@Serializable
private data class PreferencesUpdate(
    @SerialName("budget_min") val budgetMin: Int?,
    @SerialName("budget_max") val budgetMax: Int?,
    @SerialName("disliked_categories") val dislikedCategories: List<String>,
    @SerialName("free_time") val freeTime: List<String>,
    @SerialName("is_student") val isStudent: Boolean,
    @SerialName("prefers_accessible") val prefersAccessible: Boolean
)

// Doğum tarihi ISO biçiminde ("2003-05-14")
@Serializable
private data class BirthDateUpdate(@SerialName("birth_date") val birthDate: String)

// avatar_url = null gönderilince fotoğraf kaldırılmış olur
@Serializable
private data class AvatarUpdate(@SerialName("avatar_url") val avatarUrl: String?)

// Hesap işlemleri Supabase Auth ile. Sunucu hataları AuthException'a çevrilir (ekran mesajı için).
class SupabaseAuthApi : AuthApi {

    private val db get() = Supabase.client

    // Supabase hatasını bizim hata türümüze çevirip fırlat
    private suspend fun <T> call(block: suspend () -> T): T =
        try {
            block()
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            throw AuthException(classify(e))
        }

    private fun classify(e: Exception): AuthError {
        if (Supabase.isNetworkError(e)) return AuthError.NETWORK
        val text = (e.message ?: "").lowercase()
        return when {
            "user_already_exists" in text || "already registered" in text -> AuthError.EMAIL_TAKEN
            "profiles_username_key" in text || "username" in text && "duplicate" in text -> AuthError.USERNAME_TAKEN
            "invalid_credentials" in text || "invalid login credentials" in text -> AuthError.WRONG_CREDENTIALS
            else -> AuthError.UNKNOWN
        }
    }

    override suspend fun isUsernameAvailable(username: String): Boolean = call {
        db.postgrest.rpc("is_username_available", buildJsonObject { put("p_username", username) })
            .decodeAs<Boolean>()
    }

    // E-posta onayı kapalı olduğu için kayıttan sonra doğrudan giriş yapılmış olur.
    // Ad ve kullanıcı adı "data" ile gider; sunucu profili kendisi oluşturur.
    override suspend fun signUp(email: String, password: String, name: String, username: String) = call {
        db.auth.signUpWith(Email) {
            this.email = email
            this.password = password
            data = buildJsonObject {
                put("name", name)
                put("username", username)
            }
        }
        Unit
    }

    override suspend fun signIn(email: String, password: String) = call {
        db.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    // Google kimlik jetonu Supabase'e verilir; hesap yoksa sunucu açar (ad, fotoğraf Google'dan,
    // kullanıcı adı e-postadan). nonce: jetonda özeti bulunan tek seferlik değerin kendisi.
    override suspend fun signInWithGoogle(idToken: String, rawNonce: String): String = call {
        db.auth.signInWith(IDToken) {
            this.idToken = idToken
            provider = Google
            nonce = rawNonce
        }
        db.auth.currentUserOrNull()?.email ?: ""
    }

    override suspend fun signOut() = call { db.auth.signOut() }

    // Sunucudaki "delete-account" fonksiyonu hesabı ve bütün verileri siler.
    override suspend fun deleteAccount() = call {
        db.functions.invoke("delete-account")
        Unit
    }

    override suspend fun loadProfile(): RemoteProfile? = call {
        val uid = db.auth.currentUserOrNull()?.id ?: return@call null
        db.from("profiles").select { filter { eq("id", uid) } }
            .decodeSingleOrNull<ProfileDto>()
            ?.let { RemoteProfile(
                    it.name, it.username, it.bio, it.interests,
                    it.avatarUrl?.takeIf { u -> u.isNotBlank() }, it.inviteCode, it.interestTags,
                    UserPreferences(
                        budgetMin = it.budgetMin,
                        budgetMax = it.budgetMax,
                        disliked = it.dislikedCategories.mapNotNull { n -> Category.entries.find { c -> c.name == n } }.toSet(),
                        freeTime = it.freeTime.mapNotNull { n -> FreeTime.entries.find { f -> f.name == n } }.toSet(),
                        birthDate = it.birthDate?.let { d -> runCatching { java.time.LocalDate.parse(d.take(10)) }.getOrNull() },
                        legacyBirthYear = it.birthYear,
                        isStudent = it.isStudent,
                        prefersAccessible = it.prefersAccessible
                    )
                ) }
    }

    override suspend fun saveInterests(categories: List<String>, tags: List<String>) = call {
        val uid = db.auth.currentUserOrNull()?.id ?: return@call
        db.from("profiles").update(InterestsUpdate(categories, tags)) { filter { eq("id", uid) } }
        Unit
    }

    override fun currentUserId(): String? = db.auth.currentUserOrNull()?.id

    override suspend fun updateProfile(name: String, username: String, bio: String) = call {
        val uid = db.auth.currentUserOrNull()?.id ?: throw AuthException(AuthError.UNKNOWN)
        db.from("profiles").update(ProfileUpdate(name, username, bio)) { filter { eq("id", uid) } }
        Unit
    }

    // Tercihler ayrı bir istekle kaydedilir: profil düzenleme (ad, kullanıcı adı) bundan etkilenmez.
    override suspend fun savePreferences(p: UserPreferences) = call {
        val uid = db.auth.currentUserOrNull()?.id ?: throw AuthException(AuthError.UNKNOWN)
        db.from("profiles").update(
            PreferencesUpdate(
                budgetMin = p.budgetMin,
                budgetMax = p.budgetMax,
                dislikedCategories = Category.entries.filter { it in p.disliked }.map { it.name },
                freeTime = FreeTime.entries.filter { it in p.freeTime }.map { it.name },
                isStudent = p.isStudent,
                prefersAccessible = p.prefersAccessible
            )
        ) { filter { eq("id", uid) } }
        Unit
    }

    override suspend fun saveBirthDate(date: java.time.LocalDate) = call {
        val uid = db.auth.currentUserOrNull()?.id ?: throw AuthException(AuthError.UNKNOWN)
        db.from("profiles").update(BirthDateUpdate(date.toString())) { filter { eq("id", uid) } }
        Unit
    }

    // Fotoğraf: avatars/<kullanıcı id>/avatar.jpg (her yüklemede üzerine yazılır).
    // Adresin sonuna ?v=<zaman> eklenir ki telefonlar eski fotoğrafı önbellekten göstermesin.
    override suspend fun uploadAvatar(jpeg: ByteArray): String = call {
        val uid = db.auth.currentUserOrNull()?.id ?: throw AuthException(AuthError.UNKNOWN)
        val path = "$uid/avatar.jpg"
        val bucket = db.storage.from("avatars")
        bucket.upload(path, jpeg) {
            upsert = true
            contentType = ContentType.Image.JPEG
        }
        val url = bucket.publicUrl(path) + "?v=" + System.currentTimeMillis()
        db.from("profiles").update(AvatarUpdate(url)) { filter { eq("id", uid) } }
        url
    }

    override suspend fun removeAvatar() = call {
        val uid = db.auth.currentUserOrNull()?.id ?: throw AuthException(AuthError.UNKNOWN)
        db.from("profiles").update(AvatarUpdate(null)) { filter { eq("id", uid) } }
        db.storage.from("avatars").delete("$uid/avatar.jpg")
        Unit
    }

    // Oturum durumunu dinle (MainActivity çağırır): açılışta telefonda kayıtlı oturum var mı,
    // giriş / çıkış oldu mu, oturum süresi doldu mu? AuthRepository'ye bildirir.
    fun observeSession(scope: CoroutineScope) {
        scope.launch {
            db.auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        val wasLoggedIn = AuthRepository.isLoggedIn
                        AuthRepository.onSessionChanged(db.auth.currentUserOrNull()?.email ?: AuthRepository.email)
                        if (!wasLoggedIn) launch { AuthRepository.syncProfile() }
                    }
                    is SessionStatus.NotAuthenticated -> AuthRepository.onSessionChanged(null)
                    // İnternet yokken oturum yenilenemedi: oturum telefonda duruyor, giriş yapılmış say.
                    is SessionStatus.RefreshFailure ->
                        AuthRepository.onSessionChanged(db.auth.currentUserOrNull()?.email ?: AuthRepository.email)
                    else -> Unit // Initializing: telefondaki oturum okunuyor, bekle
                }
            }
        }
    }
}
