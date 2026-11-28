package com.gidelim.app.data

// Etkinlik kategorileri. label: ekranda görünen Türkçe ad.
enum class Category(val label: String) {
    KONSER("Konser"),
    TIYATRO("Tiyatro"),
    SPOR("Spor"),
    SERGI("Sergi"),
    FESTIVAL("Festival"),
    ATOLYE("Atölye"),
    STANDUP("Stand-up")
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
    val lng: Double = 0.0    // boylam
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
// Şimdilik sahte liste (FriendRepository); backend gelince kullanıcı hesaplarından gelecek.
data class Friend(val id: Int, val name: String, val username: String = "")

// Arkadaş grubu. memberIds: kullanıcının kendisi (ME) dahil tüm üyeler.
// adminId: grubun yöneticisi (kişi ekleyip çıkarabilir, grubu silebilir).
data class Group(val id: Int, val name: String, val memberIds: List<Int>, val adminId: Int)

// Gruba önerilen etkinlik planı.
// going: "Varım" diyenler, notGoing: "Yokum" diyenler (ME = kullanıcı). İkisinde de olmayan: henüz cevap vermedi.
data class GroupPlan(
    val id: Int,
    val groupId: Int,
    val eventId: Int,
    val going: Set<Int>,
    val notGoing: Set<Int> = emptySet()
)
