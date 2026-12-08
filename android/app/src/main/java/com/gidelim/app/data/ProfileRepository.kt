package com.gidelim.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Kullanıcının profil bilgileri: ad, kullanıcı adı, hakkımda, profil fotoğrafı, davet kodu.
// Hepsi sunucudaki profilde (profiles tablosu); girişte oradan gelir (AuthRepository.syncProfile),
// düzenlenince oraya kaydedilir. Telefonda da bir kopyası tutulur (açılışta hemen görünsün diye).
// Fotoğraf: sunucuda avatars deposunda (photoUrl); bu telefonda seçildiyse ayrıca dosya olarak (photoPath).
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

    // Profil fotoğrafının bu telefondaki dosya yolu; yoksa null
    var photoPath by mutableStateOf<String?>(null)
        private set

    // Profil fotoğrafının sunucudaki adresi; yoksa null. Telefonda dosya yoksa (başka telefonda
    // seçildiyse) ekran fotoğrafı bu adresten indirir. İkisi de yoksa baş harfler gösterilir.
    var photoUrl by mutableStateOf<String?>(null)
        private set

    // Arkadaş daveti için sabit kod (sunucu verir). Profil gelmeden boş.
    var inviteCode by mutableStateOf("")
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
        photoUrl = p.getString("profile_photo_url", null)
        inviteCode = p.getString("profile_invite_code", null) ?: ""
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
    // Sunucudaki fotoğraf değiştiyse (ya da kaldırıldıysa) telefondaki eski dosya kullanılmaz.
    fun applyRemote(newName: String, newUsername: String, newBio: String, newPhotoUrl: String? = photoUrl, newInviteCode: String = inviteCode) {
        name = newName
        username = newUsername
        bio = newBio
        inviteCode = newInviteCode
        if (newPhotoUrl != photoUrl) {
            deletePhotoFile()
            photoUrl = newPhotoUrl
            photoVersion++
        }
        prefs?.edit()
            ?.putString("profile_name", name)
            ?.putString("profile_username", username)
            ?.putString("profile_bio", bio)
            ?.putString("profile_invite_code", inviteCode)
            ?.putString("profile_photo_url", photoUrl)
            ?.putString("profile_photo", photoPath)
            ?.apply()
    }

    // Çıkışta, hesap silinince, başka hesapla girişte: bilgiler varsayılana döner, fotoğraf dosyası silinir.
    fun reset() {
        name = "Örnek Kullanıcı"
        username = "ornekkullanici"
        bio = ""
        deletePhotoFile()
        photoUrl = null
        inviteCode = ""
        photoVersion++
        isStudent = false
        prefersAccessible = false
        prefs?.edit()
            ?.remove("profile_name")?.remove("profile_username")
            ?.remove("profile_bio")?.remove("profile_photo")
            ?.remove("profile_photo_url")?.remove("profile_invite_code")
            ?.remove("pref_student")?.remove("pref_accessible")
            ?.apply()
    }

    private fun deletePhotoFile() {
        photoPath?.let { runCatching { java.io.File(it).delete() } }
        photoPath = null
    }

    // ---- Sunucuya kaydetme (başarılıysa null, değilse ekranda gösterilecek hata) ----

    // Ad, kullanıcı adı, hakkımda: önce sunucuya, başarılıysa telefona.
    suspend fun update(newName: String, newUsername: String, newBio: String): String? {
        validateName(newName)?.let { return it }
        validateUsername(newUsername)?.let { return it }
        if (newBio.length > BIO_MAX) return localized("En fazla $BIO_MAX karakter olabilir.", "At most $BIO_MAX characters.")
        try {
            AuthRepository.api.updateProfile(newName.trim(), newUsername, newBio.trim())
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            return AuthRepository.errorText((e as? AuthException)?.code ?: AuthError.UNKNOWN)
        }
        save(newName, newUsername, newBio)
        return null
    }

    // Yeni fotoğraf: sunucuya yükle. Başarılıysa ekran fotoğrafı telefona da kaydeder (setPhoto).
    suspend fun uploadPhoto(jpeg: ByteArray): String? {
        val url = try {
            AuthRepository.api.uploadAvatar(jpeg)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            return AuthRepository.errorText((e as? AuthException)?.code ?: AuthError.UNKNOWN)
        }
        photoUrl = url
        deletePhotoFile() // eski fotoğrafın dosyası; yenisini ekran kaydeder
        photoVersion++
        prefs?.edit()?.putString("profile_photo_url", url)?.remove("profile_photo")?.apply()
        return null
    }

    // Fotoğrafı kaldır: sunucudan ve telefondan.
    suspend fun removePhoto(): String? {
        try {
            AuthRepository.api.removeAvatar()
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            return AuthRepository.errorText((e as? AuthException)?.code ?: AuthError.UNKNOWN)
        }
        photoUrl = null
        prefs?.edit()?.remove("profile_photo_url")?.apply()
        deletePhotoFile()
        setPhoto(null)
        return null
    }

    // path = null: fotoğraf kaldırıldı
    fun setPhoto(path: String?) {
        photoPath = path
        photoVersion++
        prefs?.edit()?.putString("profile_photo", path)?.apply()
    }
}
