package com.gidelim.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Giriş / kayıt / çıkış / hesap silme. Sunucu: Supabase Auth (remote/SupabaseAuthApi).
// Oturum telefonda Supabase kütüphanesi tarafından saklanır ve kendiliğinden yenilenir;
// şifre hiçbir zaman telefona kaydedilmez.
object AuthRepository {

    const val PASSWORD_MIN = 8

    // Hesap işlemlerinin yapıldığı yer. MainActivity uygulamada Supabase'i koyar; testlerde sahte kalır.
    var api: AuthApi = FakeAuthApi()

    var isLoggedIn by mutableStateOf(false)
        private set

    var email by mutableStateOf("")
        private set

    // Oturumdaki kullanıcının sunucudaki kimliği (UUID); giriş yapılmamışsa boş.
    // Gruplarda ve oylarda "ben" (ME) bu kimlik.
    val userId: String
        get() = api.currentUserId() ?: ""

    // Açılışta oturumun telefonda olup olmadığına bakıldı mı? Bakılana kadar ekranda bekleme gösterilir.
    // (Testlerde ve sahte sunucuda hemen true.)
    var sessionChecked by mutableStateOf(true)
        private set

    // Girişten sonra profil ve ilgi alanları sunucudan alınıyor mu?
    // Bu sırada ilgi alanı seçme ekranı yanlışlıkla açılmasın diye bekleme gösterilir.
    var syncing by mutableStateOf(false)
        private set

    // MainActivity çağırır. Gerçek sunucuda oturum durumu gelene kadar bekle.
    fun init(@Suppress("UNUSED_PARAMETER") context: Context) {}

    fun waitForSession() {
        sessionChecked = false
    }

    // Supabase oturum durumu değişti (açılışta, girişte, çıkışta, oturum süresi dolunca).
    // newEmail: giriş yapılmışsa e-posta, yapılmamışsa null.
    fun onSessionChanged(newEmail: String?) {
        sessionChecked = true
        if (newEmail != null) {
            email = newEmail
            isLoggedIn = true
        } else if (isLoggedIn) {
            isLoggedIn = false
            clearLocalUserData()
        }
    }

    // ---- Kontroller (hata mesajı ya da null) ----

    fun validateEmail(value: String): String? = when {
        value.isBlank() -> localized("E-posta gerekli.", "Email is required.")
        !Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(value.trim()) -> localized("Geçerli bir e-posta yaz.", "Enter a valid email.")
        else -> null
    }

    fun validatePassword(value: String): String? = when {
        value.length < PASSWORD_MIN -> localized("Şifre en az $PASSWORD_MIN karakter olmalı.", "Password must be at least $PASSWORD_MIN characters.")
        value.none { it.isLetter() } || value.none { it.isDigit() } -> localized("Şifrede en az bir harf ve bir rakam olmalı.", "Password needs at least one letter and one number.")
        else -> null
    }

    fun validatePasswordRepeat(password: String, repeat: String): String? =
        if (password != repeat) localized("Şifreler aynı değil.", "Passwords don't match.") else null

    // Sunucu hatasını ekranda gösterilecek cümleye çevirir.
    fun errorText(error: AuthError): String = when (error) {
        AuthError.EMAIL_TAKEN -> localized("Bu e-posta ile zaten bir hesap var.", "An account with this email already exists.")
        AuthError.USERNAME_TAKEN -> localized("Bu kullanıcı adı alınmış.", "This username is taken.")
        AuthError.WRONG_CREDENTIALS -> localized("E-posta ya da şifre hatalı.", "Wrong email or password.")
        AuthError.NETWORK -> localized("Bağlantı yok, tekrar dene.", "No connection, try again.")
        AuthError.UNKNOWN -> localized("Bir şeyler ters gitti, tekrar dene.", "Something went wrong, try again.")
    }

    private fun Throwable.toAuthError(): AuthError =
        (this as? AuthException)?.code ?: AuthError.UNKNOWN

    // ---- İşlemler (sunucuya gider; başarılıysa null, değilse ekranda gösterilecek hata) ----

    suspend fun login(email: String, password: String): String? {
        validateEmail(email)?.let { return it }
        if (password.isEmpty()) return localized("Şifre gerekli.", "Password is required.")
        try {
            api.signIn(email.trim(), password)
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            return errorText(e.toAuthError())
        }
        clearLocalUserData() // telefonda önceki kullanıcıdan kalanlar (fotoğraf, arkadaşlar...) silinsin
        setLoggedIn(email.trim())
        syncProfile()
        return null
    }

    // Kayıt: bilgiler geçerliyse sunucuda hesap ve profil oluşturulur, giriş yapılmış olur.
    suspend fun register(
        name: String,
        username: String,
        email: String,
        password: String,
        passwordRepeat: String,
        acceptedKvkk: Boolean,
        birthDate: java.time.LocalDate?
    ): String? {
        ProfileRepository.validateName(name)?.let { return it }
        ProfileRepository.validateUsername(username)?.let { return it }
        validateEmail(email)?.let { return it }
        validatePassword(password)?.let { return it }
        validatePasswordRepeat(password, passwordRepeat)?.let { return it }
        ProfileRepository.validateBirthDate(birthDate)?.let { return it }
        if (!acceptedKvkk) return localized("Devam etmek için aydınlatma metnini okuduğunu işaretlemelisin.", "To continue, confirm that you have read the privacy notice.")
        try {
            if (!api.isUsernameAvailable(username)) return errorText(AuthError.USERNAME_TAKEN)
            api.signUp(email.trim(), password, name.trim(), username)
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            return errorText(e.toAuthError())
        }
        // Doğum tarihi profile yazılır (aşağıdaki syncProfile geri okur). Sunucuya gidemezse hesap yine
        // açılır; doğum tarihi boş kaldığı için uygulama girişte tekrar sorar.
        try {
            api.saveBirthDate(birthDate!!)
        } catch (e: Exception) {
            rethrowIfCancelled(e)
        }
        clearLocalUserData() // telefonda önceki kullanıcıdan kalanlar (fotoğraf, arkadaşlar...) silinsin
        ProfileRepository.save(name, username, "")
        setLoggedIn(email.trim())
        syncProfile()
        return null
    }

    // Google ile giriş: ekran (GoogleSignIn.kt) telefonun hesap seçicisinden jetonu alır, burası sunucuya verir.
    // İlk kez giren Google hesabında doğum yılı yoktur; uygulama girişten sonra onu sorar.
    suspend fun loginWithGoogle(idToken: String, rawNonce: String): String? {
        val accountEmail = try {
            api.signInWithGoogle(idToken, rawNonce)
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            return errorText(e.toAuthError())
        }
        clearLocalUserData() // telefonda önceki kullanıcıdan kalanlar silinsin
        setLoggedIn(accountEmail)
        syncProfile()
        return null
    }

    // Girişten sonra: sunucudaki profili ve ilgi alanlarını telefona al.
    // Sunucuda ilgi alanı yok ama telefonda varsa (ör. eski sürümden) sunucuya gönder.
    suspend fun syncProfile() {
        syncing = true
        try {
            val remote = api.loadProfile() ?: return
            ProfileRepository.applyRemote(remote.name, remote.username, remote.bio, remote.avatarUrl, remote.inviteCode)
            ProfileRepository.applyPreferences(remote.preferences)
            val remoteInterests = remote.interests.mapNotNull { n -> Category.entries.find { it.name == n } }
            if (remoteInterests.isNotEmpty()) {
                EventRepository.setInterests(remoteInterests)
                val remoteSubs = SubInterest.fromTags(remote.interestTags, remoteInterests)
                if (remoteSubs.isNotEmpty()) {
                    EventRepository.setSubInterests(remoteSubs)
                } else if (EventRepository.getSubInterests().isNotEmpty()) {
                    // Türler önceki sürümde sadece telefonda tutuluyordu: sunucuya gönder
                    api.saveInterests(remoteInterests.map { it.name }, EventRepository.getSubInterests().map { it.tag })
                }
            } else if (EventRepository.hasInterests()) {
                api.saveInterests(EventRepository.getInterests().map { it.name }, EventRepository.getSubInterests().map { it.tag })
            }
        } catch (e: Exception) {
            rethrowIfCancelled(e) // internet yoksa telefondaki bilgilerle devam
        } finally {
            syncing = false
        }
    }

    // İlgi alanlarını ve türlerini kaydet: telefonda hemen, sunucuda arka planda
    // (internet yoksa sonraki girişte gider).
    suspend fun saveInterests(selected: Set<Category>, subs: Collection<SubInterest> = EventRepository.getSubInterests()) {
        EventRepository.setInterests(selected)
        EventRepository.setSubInterests(subs)
        try {
            api.saveInterests(EventRepository.getInterests().map { it.name }, EventRepository.getSubInterests().map { it.tag })
        } catch (e: Exception) {
            rethrowIfCancelled(e)
        }
        // Sevmediğim diye işaretlenmiş bir tür ilgi alanı seçildiyse sevilmeyenlerden çıkar
        val prefs = ProfileRepository.preferences
        if (prefs.disliked.any { it in selected }) {
            val cleaned = prefs.copy(disliked = prefs.disliked - selected)
            ProfileRepository.applyPreferences(cleaned)
            try {
                api.savePreferences(cleaned)
            } catch (e: Exception) {
                rethrowIfCancelled(e)
            }
        }
    }

    // Hesabı sil: sunucudaki hesap ve bütün veriler silinir, sonra çıkış yapılır.
    // Başarılıysa null, değilse hata mesajı (o zaman hiçbir şey silinmez).
    suspend fun deleteAccount(): String? {
        try {
            api.deleteAccount()
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            return errorText(e.toAuthError())
        }
        try {
            api.signOut()
        } catch (e: Exception) {
            rethrowIfCancelled(e)
        }
        ProfileRepository.reset()
        SettingsRepository.resetIntro()
        LocationRepository.clearDistrict()
        isLoggedIn = false
        clearLocalUserData()
        return null
    }

    suspend fun logout() {
        NotificationRepository.unregisterDevice() // oturum kapanmadan: bu telefona artık push gelmesin
        try {
            api.signOut()
        } catch (e: Exception) {
            rethrowIfCancelled(e) // internet yoksa da telefonda çıkış yapılmış olsun
        }
        isLoggedIn = false
        clearLocalUserData()
    }

    // Başka biri giriş yapabilir: önceki kullanıcının telefondaki bilgileri silinir.
    private fun clearLocalUserData() {
        email = ""
        EventRepository.clearUserData()
        ProfileRepository.reset()
        FriendRepository.clear()
        GroupRepository.clear()
        NotificationRepository.clear()
    }

    private fun setLoggedIn(newEmail: String) {
        email = newEmail
        isLoggedIn = true
    }

    private fun rethrowIfCancelled(e: Exception) {
        if (e is kotlin.coroutines.cancellation.CancellationException) throw e
    }
}
