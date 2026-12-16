package com.gidelim.app.data

// Sunucudan dönen giriş / kayıt hataları. code ekranda hangi mesajın gösterileceğini belirler.
class AuthException(val code: AuthError) : Exception(code.name)

enum class AuthError { EMAIL_TAKEN, USERNAME_TAKEN, WRONG_CREDENTIALS, NETWORK, UNKNOWN }

// Sunucudaki profil (profiles tablosu)
data class RemoteProfile(
    val name: String,
    val username: String,
    val bio: String,
    val interests: List<String>,
    val avatarUrl: String? = null,
    val inviteCode: String = "",
    val interestTags: List<String> = emptyList(), // alt türler (SubInterest.tag)
    val preferences: UserPreferences = UserPreferences()
)

// Hesap işlemlerinin nereden yapıldığı. Uygulamada Supabase (remote/SupabaseAuthApi),
// testlerde sahte (FakeAuthApi). AuthRepository sadece bu arayüzü bilir.
interface AuthApi {
    suspend fun isUsernameAvailable(username: String): Boolean
    suspend fun signUp(email: String, password: String, name: String, username: String)
    suspend fun signIn(email: String, password: String)
    // Google ile giriş: telefonun Google hesap seçicisinden gelen kimlik jetonu (ID token) ile.
    // rawNonce: jetonun tekrar kullanılmasını önleyen tek seferlik değer. Hesap ilk kez giriyorsa sunucu
    // profili kendisi açar (kullanıcı adı e-postadan). Girilen hesabın e-postasını döndürür.
    suspend fun signInWithGoogle(idToken: String, rawNonce: String): String
    suspend fun signOut()
    suspend fun deleteAccount()
    suspend fun loadProfile(): RemoteProfile?
    // categories: Category adları, tags: alt tür etiketleri (SubInterest.tag)
    suspend fun saveInterests(categories: List<String>, tags: List<String>)
    // Oturumdaki kullanıcının kimliği (UUID); giriş yapılmamışsa null
    fun currentUserId(): String?
    suspend fun updateProfile(name: String, username: String, bio: String)
    // Öneri tercihleri (bütçe, sevilmeyen türler, boş zaman, doğum yılı, öğrenci, erişilebilir mekân)
    // Doğum tarihi hariç (o saveBirthDate ile ayrı kaydedilir)
    suspend fun savePreferences(p: UserPreferences)
    suspend fun saveBirthDate(date: java.time.LocalDate)
    // Profil fotoğrafını yükler (512x512 JPEG), herkese açık adresini döndürür
    suspend fun uploadAvatar(jpeg: ByteArray): String
    suspend fun removeAvatar()
}

// Sunucunun sahte hâli (testler için): her doğru biçimli girişi kabul eder,
// takenUsernames içindeki kullanıcı adlarını "alınmış" sayar.
class FakeAuthApi : AuthApi {
    val takenUsernames = mutableSetOf("alinmis")
    private var profile: RemoteProfile? = null

    override suspend fun isUsernameAvailable(username: String) = username !in takenUsernames
    override suspend fun signUp(email: String, password: String, name: String, username: String) {
        if (username in takenUsernames) throw AuthException(AuthError.USERNAME_TAKEN)
        profile = RemoteProfile(name, username, "", emptyList())
    }
    override suspend fun signIn(email: String, password: String) {}
    // Testlerde jeton "e-posta" olarak verilir; ilk girişte profil açılır (doğum yılı boş)
    override suspend fun signInWithGoogle(idToken: String, rawNonce: String): String {
        if (idToken.isBlank()) throw AuthException(AuthError.UNKNOWN)
        if (profile == null) profile = RemoteProfile("Google Kullanıcı", idToken.substringBefore('@'), "", emptyList())
        return idToken
    }
    override suspend fun signOut() {}
    override suspend fun deleteAccount() { profile = null }
    override suspend fun loadProfile(): RemoteProfile? = profile
    override suspend fun saveInterests(categories: List<String>, tags: List<String>) {
        profile = profile?.copy(interests = categories, interestTags = tags)
    }
    // Testlerde "ben" hep aynı kişi
    override fun currentUserId(): String = FAKE_USER_ID
    override suspend fun updateProfile(name: String, username: String, bio: String) {
        if (username in takenUsernames) throw AuthException(AuthError.USERNAME_TAKEN)
        profile = profile?.copy(name = name, username = username, bio = bio)
    }
    override suspend fun savePreferences(p: UserPreferences) {
        profile = profile?.let { it.copy(preferences = p.copy(birthDate = it.preferences.birthDate, legacyBirthYear = it.preferences.legacyBirthYear)) }
    }
    override suspend fun saveBirthDate(date: java.time.LocalDate) {
        profile = profile?.let { it.copy(preferences = it.preferences.copy(birthDate = date)) }
    }
    override suspend fun uploadAvatar(jpeg: ByteArray): String {
        val url = "https://ornek/avatars/$FAKE_USER_ID/avatar.jpg?v=${jpeg.size}"
        profile = profile?.copy(avatarUrl = url)
        return url
    }
    override suspend fun removeAvatar() {
        profile = profile?.copy(avatarUrl = null)
    }

    companion object {
        const val FAKE_USER_ID = "u-ben"
    }
}
