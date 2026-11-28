package com.gidelim.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Kullanıcının profil bilgileri: ad, kullanıcı adı, hakkımda, profil fotoğrafı.
// ŞİMDİLİK: telefona kaydediliyor (SharedPreferences + fotoğraf uygulamanın kendi klasöründe).
// Backend gelince sunucuya taşınacak; kullanıcı adının başkasında olup olmadığı da orada kontrol edilecek.
object ProfileRepository {

    const val NAME_MAX = 40
    const val BIO_MAX = 150

    private var prefs: SharedPreferences? = null

    var name by mutableStateOf("Örnek Kullanıcı")
        private set
    var username by mutableStateOf("ornekkullanici")
        private set
    var bio by mutableStateOf("")
        private set

    // Profil fotoğrafının dosya yolu; yoksa null (baş harfler gösterilir)
    var photoPath by mutableStateOf<String?>(null)
        private set

    // Fotoğraf her değiştiğinde artar: dosya adı aynı kaldığı için ekranın yeniden yüklemesi gerekiyor.
    var photoVersion by mutableStateOf(0)
        private set

    // Uygulama açılırken bir kez çağrılır (MainActivity).
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("gidelim", Context.MODE_PRIVATE)
        prefs = p
        name = p.getString("profile_name", null) ?: name
        username = p.getString("profile_username", null) ?: username
        bio = p.getString("profile_bio", null) ?: bio
        photoPath = p.getString("profile_photo", null)
    }

    // Hata varsa ekranda gösterilecek mesaj, yoksa null.
    fun validateName(value: String): String? = when {
        value.isBlank() -> "Ad boş olamaz."
        value.trim().length > NAME_MAX -> "En fazla $NAME_MAX karakter olabilir."
        else -> null
    }

    fun validateUsername(value: String): String? = when {
        value.length < 3 -> "En az 3 karakter olmalı."
        value.length > 20 -> "En fazla 20 karakter olabilir."
        !Regex("[a-z0-9._]+").matches(value) -> "Sadece küçük harf (a-z), rakam, nokta ve alt çizgi."
        else -> null
    }

    // Bilgiler geçerliyse kaydeder ve true döner.
    fun save(newName: String, newUsername: String, newBio: String): Boolean {
        if (validateName(newName) != null || validateUsername(newUsername) != null || newBio.length > BIO_MAX) {
            return false
        }
        name = newName.trim()
        username = newUsername
        bio = newBio.trim()
        prefs?.edit()
            ?.putString("profile_name", name)
            ?.putString("profile_username", username)
            ?.putString("profile_bio", bio)
            ?.apply()
        return true
    }

    // Hesap silinince: bilgiler varsayılana döner (fotoğraf dosyasını ekran siler).
    fun reset() {
        name = "Örnek Kullanıcı"
        username = "ornekkullanici"
        bio = ""
        photoPath = null
        photoVersion++
        prefs?.edit()
            ?.remove("profile_name")?.remove("profile_username")
            ?.remove("profile_bio")?.remove("profile_photo")
            ?.apply()
    }

    // path = null: fotoğraf kaldırıldı
    fun setPhoto(path: String?) {
        photoPath = path
        photoVersion++
        prefs?.edit()?.putString("profile_photo", path)?.apply()
    }
}
