package com.gidelim.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Giriş / kayıt / çıkış.
// ŞİMDİLİK SAHTE: e-posta ve şifre sadece biçim olarak kontrol ediliyor, doğru biçimdeki
// her bilgiyle giriş yapılabiliyor. "Google ile devam et" de doğrudan giriş yapıyor.
// Backend gelince (Tuğra) login/register/loginWithGoogle içi gerçek servise bağlanacak;
// ekranlar aynı kalacak. Şifre hiçbir zaman telefona kaydedilmiyor.
object AuthRepository {

    const val PASSWORD_MIN = 8

    private var prefs: SharedPreferences? = null

    var isLoggedIn by mutableStateOf(false)
        private set

    var email by mutableStateOf("")
        private set

    // Uygulama açılırken bir kez çağrılır (MainActivity).
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("gidelim", Context.MODE_PRIVATE)
        prefs = p
        isLoggedIn = p.getString("auth_logged_in", null) == "1"
        email = p.getString("auth_email", null) ?: ""
    }

    // ---- Kontroller (hata mesajı ya da null) ----

    fun validateEmail(value: String): String? = when {
        value.isBlank() -> "E-posta gerekli."
        !Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(value.trim()) -> "Geçerli bir e-posta yaz."
        else -> null
    }

    fun validatePassword(value: String): String? = when {
        value.length < PASSWORD_MIN -> "Şifre en az $PASSWORD_MIN karakter olmalı."
        value.none { it.isLetter() } || value.none { it.isDigit() } -> "Şifrede en az bir harf ve bir rakam olmalı."
        else -> null
    }

    fun validatePasswordRepeat(password: String, repeat: String): String? =
        if (password != repeat) "Şifreler aynı değil." else null

    // ---- İşlemler ----

    // Başarılıysa null, değilse ekranda gösterilecek hata.
    fun login(email: String, password: String): String? {
        validateEmail(email)?.let { return it }
        if (password.isEmpty()) return "Şifre gerekli."
        // TODO(backend): e-posta/şifreyi sunucuda kontrol et
        setLoggedIn(email.trim())
        return null
    }

    // Kayıt: bilgiler geçerliyse profil oluşturulur ve giriş yapılmış olur.
    fun register(
        name: String,
        username: String,
        email: String,
        password: String,
        passwordRepeat: String,
        acceptedKvkk: Boolean
    ): String? {
        ProfileRepository.validateName(name)?.let { return it }
        ProfileRepository.validateUsername(username)?.let { return it }
        validateEmail(email)?.let { return it }
        validatePassword(password)?.let { return it }
        validatePasswordRepeat(password, passwordRepeat)?.let { return it }
        if (!acceptedKvkk) return "Devam etmek için aydınlatma metnini okuduğunu işaretlemelisin."
        // TODO(backend): hesabı sunucuda oluştur (kullanıcı adı / e-posta başkasında var mı?)
        ProfileRepository.save(name, username, ProfileRepository.bio)
        setLoggedIn(email.trim())
        return null
    }

    // TODO(backend): Google hesabıyla gerçek giriş (Credential Manager + backend)
    fun loginWithGoogle() {
        setLoggedIn("google")
    }

    // Hesabı sil: kullanıcıya ait bütün veriler silinir ve çıkış yapılır.
    // TODO(backend): hesabı ve sunucudaki verileri de sil (gruplardan çıkar, yorumları sil)
    fun deleteAccount() {
        EventRepository.clearUserData()
        ProfileRepository.reset()
        logout()
        email = ""
        prefs?.edit()?.remove("auth_email")?.apply()
    }

    fun logout() {
        isLoggedIn = false
        prefs?.edit()?.putString("auth_logged_in", null)?.apply()
    }

    private fun setLoggedIn(newEmail: String) {
        email = newEmail
        isLoggedIn = true
        prefs?.edit()?.putString("auth_logged_in", "1")?.putString("auth_email", newEmail)?.apply()
    }
}
