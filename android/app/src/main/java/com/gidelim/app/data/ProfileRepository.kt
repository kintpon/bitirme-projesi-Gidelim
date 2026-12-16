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

    // Öneri tercihleri: bütçe, sevilmeyen türler, boş zaman, doğum yılı, öğrenci, erişilebilir mekân.
    // Sunucudaki profilde saklanır (girişte gelir, "Tercihlerin" ekranında kaydedilir); burada önbellek.
    // Erişilebilirlik bir tercih: kişinin sağlık durumu sorulmuyor, sadece neyin öne çıkmasını istediği.
    var preferences by mutableStateOf(UserPreferences())
        private set

    val isStudent: Boolean get() = preferences.isStudent
    val prefersAccessible: Boolean get() = preferences.prefersAccessible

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
        preferences = UserPreferences(
            budgetMin = p.getInt("pref_budget_min", -1).takeIf { it >= 0 },
            budgetMax = p.getInt("pref_budget_max", -1).takeIf { it >= 0 },
            disliked = names(p.getString("pref_disliked", "")).mapNotNull { n -> Category.entries.find { it.name == n } }.toSet(),
            freeTime = names(p.getString("pref_free_time", "")).mapNotNull { n -> FreeTime.entries.find { it.name == n } }.toSet(),
            birthYear = p.getInt("pref_birth_year", -1).takeIf { it > 0 },
            isStudent = p.getBoolean("pref_student", false),
            prefersAccessible = p.getBoolean("pref_accessible", false)
        )
    }

    private fun names(s: String?): List<String> = s.orEmpty().split(",").filter { it.isNotBlank() }

    // ---- Öneri tercihleri ----

    const val BIRTH_YEAR_MIN = 1930
    // En genç kullanıcı 13 yaşında (daha küçükler uygulamayı kullanmıyor)
    fun birthYearMax(): Int = java.time.LocalDate.now().year - 13

    // Doğum yılı zorunlu (kayıtta sorulur; yaş sınırlı etkinlikleri gizlemek için). Hata mesajı ya da null.
    fun validateBirthYear(year: Int?): String? = when {
        year == null -> localized("Doğum yılını seç.", "Choose your year of birth.")
        year !in BIRTH_YEAR_MIN..birthYearMax() ->
            localized("Doğum yılı $BIRTH_YEAR_MIN ile ${birthYearMax()} arasında olmalı.", "Birth year must be between $BIRTH_YEAR_MIN and ${birthYearMax()}.")
        else -> null
    }

    // Tercihler geçerli mi? Hata mesajı ya da null. interests: kullanıcının ilgi alanları
    // (bir kategori hem ilgi alanı hem sevilmeyen olamaz). Doğum yılı boş olamaz.
    fun validatePreferences(p: UserPreferences, interests: Collection<Category>): String? = when {
        p.budgetMin != null && p.budgetMin < 0 -> localized("Bütçe eksi olamaz.", "Budget can't be negative.")
        p.budgetMin != null && p.budgetMax != null && p.budgetMin > p.budgetMax ->
            localized("En düşük bütçe en yüksekten büyük olamaz.", "Minimum budget can't be higher than maximum.")
        validateBirthYear(p.birthYear) != null -> validateBirthYear(p.birthYear)
        p.disliked.any { it in interests } ->
            localized("Bir tür hem ilgi alanın hem sevmediğin olamaz.", "A category can't be both an interest and disliked.")
        else -> null
    }

    // Tercihleri kaydet: önce sunucuya, başarılıysa telefona. Başarılıysa null, değilse hata mesajı.
    suspend fun savePreferences(p: UserPreferences): String? {
        validatePreferences(p, EventRepository.getInterests())?.let { return it }
        try {
            AuthRepository.api.savePreferences(p)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            return AuthRepository.errorText((e as? AuthException)?.code ?: AuthError.UNKNOWN)
        }
        applyPreferences(p)
        return null
    }

    // Hesapta doğum yılı yok (eski hesap ya da kayıtta sunucuya gidemedi): girişte bir kez sorulur.
    fun needsBirthYear(): Boolean = preferences.birthYear == null

    // Sunucudan gelen tercihler (girişte) ya da kaydedilenler: al, telefona da yaz.
    fun applyPreferences(p: UserPreferences) {
        preferences = p
        prefs?.edit()
            ?.putInt("pref_budget_min", p.budgetMin ?: -1)
            ?.putInt("pref_budget_max", p.budgetMax ?: -1)
            ?.putString("pref_disliked", p.disliked.joinToString(",") { it.name })
            ?.putString("pref_free_time", p.freeTime.joinToString(",") { it.name })
            ?.putInt("pref_birth_year", p.birthYear ?: -1)
            ?.putBoolean("pref_student", p.isStudent)
            ?.putBoolean("pref_accessible", p.prefersAccessible)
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
        preferences = UserPreferences()
        prefs?.edit()
            ?.remove("profile_name")?.remove("profile_username")
            ?.remove("profile_bio")?.remove("profile_photo")
            ?.remove("profile_photo_url")?.remove("profile_invite_code")
            ?.remove("pref_student")?.remove("pref_accessible")
            ?.remove("pref_budget_min")?.remove("pref_budget_max")?.remove("pref_disliked")
            ?.remove("pref_free_time")?.remove("pref_birth_year")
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
