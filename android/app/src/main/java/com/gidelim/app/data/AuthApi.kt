package com.gidelim.app.data

// Sunucudan dönen giriş / kayıt hataları. code ekranda hangi mesajın gösterileceğini belirler.
class AuthException(val code: AuthError) : Exception(code.name)

enum class AuthError { EMAIL_TAKEN, USERNAME_TAKEN, WRONG_CREDENTIALS, NETWORK, UNKNOWN }

// Sunucudaki profil (profiles tablosu)
data class RemoteProfile(
    val name: String,
    val username: String,
    val bio: String,
    val interests: List<String>
)

// Hesap işlemlerinin nereden yapıldığı. Uygulamada Supabase (remote/SupabaseAuthApi),
// testlerde sahte (FakeAuthApi). AuthRepository sadece bu arayüzü bilir.
interface AuthApi {
    suspend fun isUsernameAvailable(username: String): Boolean
    suspend fun signUp(email: String, password: String, name: String, username: String)
    suspend fun signIn(email: String, password: String)
    suspend fun signOut()
    suspend fun deleteAccount()
    suspend fun loadProfile(): RemoteProfile?
    suspend fun saveInterests(categories: List<String>)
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
    override suspend fun signOut() {}
    override suspend fun deleteAccount() { profile = null }
    override suspend fun loadProfile(): RemoteProfile? = profile
    override suspend fun saveInterests(categories: List<String>) {
        profile = profile?.copy(interests = categories)
    }
}
