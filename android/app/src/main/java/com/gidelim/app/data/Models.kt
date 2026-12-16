package com.gidelim.app.data

// Etkinlik kategorileri. label: ekranda görünen ad (uygulamanın diline göre).
// trLabel: Türkçe ad (asistan ve arama bunu da kullanır), enLabel: İngilizce ad.
enum class Category(val trLabel: String, val enLabel: String) {
    KONSER("Konser", "Concert"),
    TIYATRO("Tiyatro", "Theatre"),
    SPOR("Spor", "Sports"),
    SERGI("Sergi", "Exhibition"),
    FESTIVAL("Festival", "Festival"),
    ATOLYE("Atölye", "Workshop"),
    STANDUP("Stand-up", "Stand-up");

    val label: String get() = localized(trLabel, enLabel)
}

// Kategorinin alt türü (Spor → Basketbol gibi). İlgi alanı ekranında kategori seçilince açılır.
// Seçilen türe uyan etkinlikler "Senin için"de öne çıkar; kategorinin diğer etkinlikleri yine gelir.
// keywords: etkinliğin etiketlerinde (tags) ya da adında bu kelimeler geçiyorsa tür eşleşmiş sayılır.
// Ekip etkinlik girerken etikete ilk kelimeyi yazar (ör. "basketbol"); diğerleri yakın anlamlılar.
enum class SubInterest(
    val category: Category,
    private val trLabel: String,
    private val enLabel: String,
    vararg val keywords: String
) {
    ROCK(Category.KONSER, "Rock", "Rock", "rock"),
    POP(Category.KONSER, "Pop", "Pop", "pop"),
    RAP(Category.KONSER, "Rap / Hip-hop", "Rap / Hip-hop", "rap", "hiphop"),
    CAZ(Category.KONSER, "Caz", "Jazz", "caz", "jazz", "blues"),
    ELEKTRONIK(Category.KONSER, "Elektronik", "Electronic", "elektronik", "techno", "dj"),
    KLASIK(Category.KONSER, "Klasik", "Classical", "klasik", "senfoni"),
    TURK(Category.KONSER, "Türk Sanat / Halk", "Turkish folk & classical", "türkmüziği", "türkü", "halkmüziği", "sanatmüziği", "fasıl"),
    ALTERNATIF(Category.KONSER, "Alternatif", "Alternative", "alternatif", "indie"),

    DRAM(Category.TIYATRO, "Dram", "Drama", "dram", "drama"),
    KOMEDI(Category.TIYATRO, "Komedi", "Comedy", "komedi", "doğaçlama"),
    MUZIKAL(Category.TIYATRO, "Müzikal", "Musical", "müzikal"),
    COCUK(Category.TIYATRO, "Çocuk", "Children", "çocuk"),
    OPERA(Category.TIYATRO, "Opera / Bale", "Opera / Ballet", "opera", "bale"),

    FUTBOL(Category.SPOR, "Futbol", "Football", "futbol"),
    BASKETBOL(Category.SPOR, "Basketbol", "Basketball", "basketbol"),
    VOLEYBOL(Category.SPOR, "Voleybol", "Volleyball", "voleybol"),
    TENIS(Category.SPOR, "Tenis", "Tennis", "tenis"),
    KOSU(Category.SPOR, "Koşu / Maraton", "Running / Marathon", "koşu", "maraton"),
    ESPOR(Category.SPOR, "E-spor", "Esports", "espor", "e-spor"),

    RESIM(Category.SERGI, "Resim", "Painting", "resim", "tablo"),
    FOTOGRAF(Category.SERGI, "Fotoğraf", "Photography", "fotoğraf"),
    HEYKEL(Category.SERGI, "Heykel", "Sculpture", "heykel"),
    DIJITAL(Category.SERGI, "Dijital sanat", "Digital art", "dijitalsanat", "dijital"),
    MUZE(Category.SERGI, "Tarih / Müze", "History / Museum", "müze", "tarih"),

    FESTIVAL_MUZIK(Category.FESTIVAL, "Müzik", "Music", "müzik", "canlımüzik"),
    FESTIVAL_YEMEK(Category.FESTIVAL, "Yemek", "Food", "yemek", "lezzet"),
    FILM(Category.FESTIVAL, "Film", "Film", "film", "sinema"),
    KULTUR(Category.FESTIVAL, "Kültür-sanat", "Arts & culture", "kültürsanat", "kitap", "sanat"),

    EL_SANATI(Category.ATOLYE, "El sanatları", "Crafts", "elsanatı", "elsanatları", "seramik"),
    ATOLYE_YEMEK(Category.ATOLYE, "Yemek", "Cooking", "yemek", "mutfak"),
    ATOLYE_FOTOGRAF(Category.ATOLYE, "Fotoğraf", "Photography", "fotoğraf"),
    TEKNOLOJI(Category.ATOLYE, "Teknoloji", "Technology", "teknoloji", "kodlama", "yazılım"),
    DANS(Category.ATOLYE, "Dans", "Dance", "dans");

    val label: String get() = localized(trLabel, enLabel)

    // Sunucuda (profiles.interest_tags) saklanan etiket: ilk anahtar kelime ("basketbol", "caz"...)
    val tag: String get() = keywords.first()

    // Etkinlik bu türe uyuyor mu? Aynı kategori olmalı; etiketlerden biri anahtar kelimeyle aynı olmalı
    // ya da adındaki bir kelime onunla başlamalı ("Basketbol Turnuvası" → basketbol, "Lezzetleri" → lezzet).
    // Kısa kelimeler (pop, caz, dj...) adda sadece tam kelime olarak sayılır ("popüler" pop değildir).
    fun matches(event: Event): Boolean {
        if (event.category != category) return false
        val keys = keywords.map { normalizeText(it) }
        val tags = event.tags.map { normalizeText(it) }
        if (tags.any { it in keys }) return true
        val words = normalizeText(event.title).split(Regex("[^\\p{L}\\p{Nd}]+")).filter { it.isNotEmpty() }
        return words.any { w -> keys.any { k -> w == k || (k.length >= 4 && w.startsWith(k)) } }
    }

    companion object {
        fun of(category: Category): List<SubInterest> = entries.filter { it.category == category }

        // Sunucudan gelen etiketleri türlere çevirir (sadece seçili kategorilerin türleri).
        // Aynı etiket iki kategoride varsa ("yemek": Festival ve Atölye) seçili olanların hepsi alınır.
        fun fromTags(tags: Collection<String>, categories: Collection<Category>): List<SubInterest> {
            val wanted = tags.map { normalizeText(it.trim().removePrefix("#")) }.toSet()
            return entries.filter { it.category in categories && normalizeText(it.tag) in wanted }
        }
    }
}

// Bir etkinliğin tüm bilgileri.
data class Event(
    val id: Int,
    val title: String,
    val category: Category,
    val venue: String,       // mekân adı
    val district: String,    // ilçe
    val date: String,        // "2026-12-05" biçiminde
    val time: String,        // "20:00" biçiminde
    val price: Int,          // TL; 0 = ücretsiz
    val description: String,
    val tags: List<String> = emptyList(), // etiketler, örn. "açıkhava" (ekranda #açıkhava)
    val lat: Double = 0.0,   // enlem
    val lng: Double = 0.0,   // boylam
    val studentDiscount: Boolean = false, // öğrenci indirimi var mı
    val accessible: Boolean = false,      // engelli erişimine uygun mu (rampa, asansör, uygun tuvalet...)
    val imageUrl: String? = null,         // sunucudaki fotoğraf; yoksa kategori görseli gösterilir
    val ratingAvg: Double? = null,        // sunucudaki puan ortalaması (yorum yoksa null)
    val ratingCount: Int = 0,
    // En düşük yaş (ör. 18 → "18+"); null = yaş sınırı yok
    val ageLimit: Int? = null
)

// Uygulamayı kullanan kişi.
data class User(
    val id: Int,
    val name: String,
    val interests: List<Category>
)

// Bir etkinliğe yapılan yorum. Şimdilik sahte veri; backend gelince sunucudan gelecek.
data class Review(
    val eventId: Int,
    val author: String,   // "Elif K." gibi
    val rating: Int,      // 1-5 yıldız
    val text: String,
    val date: String      // "2026-11-20" biçiminde
)

// Uygulamadaki başka bir kullanıcı (arkadaş ya da arkadaş adayı).
// id: sunucudaki kullanıcı kimliği (UUID metni). avatarUrl: profil fotoğrafı (yoksa baş harfler).
data class Friend(val id: String, val name: String, val username: String = "", val avatarUrl: String? = null)

// Gelen ya da gönderilen arkadaşlık isteği. requestId: kabul / ret / iptal için sunucudaki kimliği.
data class FriendRequest(val requestId: Long, val user: Friend)

// Arkadaş grubu. memberIds: kullanıcının kendisi (ME) dahil tüm üyeler (gruba katılma sırasıyla).
// adminId: grubun yöneticisi (kişi ekleyip çıkarabilir, grubu silebilir).
data class Group(val id: Int, val name: String, val memberIds: List<String>, val adminId: String)

// Gruba önerilen etkinlik planı.
// going: "Varım" diyenler, notGoing: "Yokum" diyenler (ME = kullanıcı). İkisinde de olmayan: henüz cevap vermedi.
// proposedBy: öneriyi yapan kişi (hesabını sildiyse null).
data class GroupPlan(
    val id: Int,
    val groupId: Int,
    val eventId: Int,
    val going: Set<String>,
    val notGoing: Set<String> = emptySet(),
    val proposedBy: String? = null
)


// Boş zaman dilimleri (profil tercihi). Sunucuda profiles.free_time'da bu adlarla saklanır.
enum class FreeTime(private val trLabel: String, private val enLabel: String) {
    WEEKDAY_DAY("Hafta içi gündüz", "Weekday daytime"),
    WEEKDAY_EVENING("Hafta içi akşam", "Weekday evening"),
    WEEKEND_DAY("Hafta sonu gündüz", "Weekend daytime"),
    WEEKEND_EVENING("Hafta sonu akşam", "Weekend evening");

    val label: String get() = localized(trLabel, enLabel)
}

// Kullanıcının öneriler için verdiği tercihler (sunucuda profiles tablosunda).
// budgetMin / budgetMax: TL, null = sınır yok. Erişilebilirlik bir tercih: sağlık bilgisi sorulmaz.
data class UserPreferences(
    val budgetMin: Int? = null,
    val budgetMax: Int? = null,
    val disliked: Set<Category> = emptySet(),
    val freeTime: Set<FreeTime> = emptySet(),
    // Doğum tarihi (kayıtta sorulur, Ayarlar'dan düzeltilir; tercihler ekranında değişmez)
    val birthDate: java.time.LocalDate? = null,
    // Geçiş dönemi: eski hesaplarda sadece doğum yılı olabilir. Yalnızca "doğum bilgisi var mı" için kullanılır.
    val legacyBirthYear: Int? = null,
    val isStudent: Boolean = false,
    val prefersAccessible: Boolean = false
)
