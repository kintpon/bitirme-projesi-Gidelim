package com.gidelim.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Kullanıcının profil bilgileri: ad, kullanıcı adı, hakkımda, profil fotoğrafı.
// Ad, kullanıcı adı ve hakkımda girişte sunucudaki profilden gelir (AuthRepository.syncProfile).
// ŞİMDİLİK: profil düzenleme ve fotoğraf telefonda (2. pakette sunucuya bağlanacak).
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

    // Kayıtta seçilen tercihler (Ayarlar'dan değiştirilebilir). Engellilik bilgisi değil, tercih:
    // kişinin sağlık durumu sorulmuyor, sadece neyin öne çıkmasını istediği.
    var isStudent by mutableStateOf(false)
        private set
    var prefersAccessible by mutableStateOf(false)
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
        isStudent = p.getBoolean("pref_student", false)
        prefersAccessible = p.getBoolean("pref_accessible", false)
    }

    fun setPreferences(student: Boolean, accessible: Boolean) {
        isStudent = student
        prefersAccessible = accessible
        prefs?.edit()
            ?.putBoolean("pref_student", student)
            ?.putBoolean("pref_accessible", accessible)
            ?.apply()
    }

    // Hata varsa ekranda gösterilecek mesaj, yoksa null.
    fun validateName(value: String): String? = when {
        value.isBlank() -> localized("Ad boş olamaz.", "Name can't be empty.")
        value.trim().length > NAME_MAX -> localized("En fazla $NAME_MAX karakter olabilir.", "At most $NAME_MAX characters.")
        else -> null
    }

    fun validateUsername(value: String): String? = when {
        value.length < 3 -> localized("En az 3 karakter olmalı.", "At least 3 characters.")
        value.length > 20 -> localized("En fazla 20 karakter olabilir.", "At most 20 characters.")
        !Regex("[a-z0-9._]+").matches(value) -> localized("Sadece küçük harf (a-z), rakam, nokta ve alt çizgi.", "Only lowercase letters (a-z), numbers, dots and underscores.")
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

    // Sunucudaki profil geldi (girişte): olduğu gibi al, telefona da kaydet.
    fun applyRemote(newName: String, newUsername: String, newBio: String) {
        name = newName
        username = newUsername
        bio = newBio
        prefs?.edit()
            ?.putString("profile_name", name)
            ?.putString("profile_username", username)
            ?.putString("profile_bio", bio)
            ?.apply()
    }

    // Hesap silinince: bilgiler varsayılana döner (fotoğraf dosyasını ekran siler).
    fun reset() {
        name = "Örnek Kullanıcı"
        username = "ornekkullanici"
        bio = ""
        photoPath = null
        photoVersion++
        isStudent = false
        prefersAccessible = false
        prefs?.edit()
            ?.remove("profile_name")?.remove("profile_username")
            ?.remove("profile_bio")?.remove("profile_photo")
            ?.remove("pref_student")?.remove("pref_accessible")
            ?.apply()
    }

    // path = null: fotoğraf kaldırıldı
    fun setPhoto(path: String?) {
        photoPath = path
        photoVersion++
        prefs?.edit()?.putString("profile_photo", path)?.apply()
    }
}
