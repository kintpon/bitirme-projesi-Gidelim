package com.gidelim.app.data

import java.time.LocalDate

// Backend hazır olana kadar kullanılacak örnek veriler.
// Etkinlikler ve mekânlar uydurmadır. Öğrenci indirimi ve erişilebilirlik bilgileri de
// uydurma; gerçeğini Tuğra veritabanına ekleyecek.
object FakeData {

    // Tarihler bugüne göre hesaplanıyor (bugün + n gün),
    // böylece "Bu hafta" gibi filtreler her zaman örnek veri gösterir.
    private fun day(n: Int): String = LocalDate.now().plusDays(n.toLong()).toString()

    // Yorum tarihleri: bugünden n gün önce
    private fun daysAgo(n: Int): String = LocalDate.now().minusDays(n.toLong()).toString()

    val currentUser = User(
        id = 1,
        name = "Örnek Kullanıcı",
        interests = emptyList() // kullanıcı ilk açılışta kendisi seçiyor (EventRepository)
    )

    val events = listOf(
        Event(1, "Akustik Akşamlar", Category.KONSER, "Sahne Moda", "Kadıköy",
            day(1), "20:30", 350,
            "Genç müzisyenlerden akustik performanslar. Kapılar 20:00'de açılır.",
            tags = listOf("canlımüzik", "akustik", "akşam"),
            lat = 40.9846, lng = 29.0251),
        Event(2, "Bir Yaz Gecesi Rüyası", Category.TIYATRO, "Kent Tiyatrosu", "Beşiktaş",
            day(0), "19:00", 280,
            "Shakespeare'in klasik komedisinin modern bir yorumu.",
            tags = listOf("klasik", "komedi"),
            lat = 41.0429, lng = 29.0071,
            studentDiscount = true, accessible = true),
        Event(3, "Sarıyer Sahil Koşusu", Category.SPOR, "Sarıyer Sahili", "Sarıyer",
            day(1), "09:00", 0,
            "Her seviyeden koşucuya açık 5 km'lik sahil koşusu.",
            tags = listOf("açıkhava", "ücretsiz", "sabah"),
            lat = 41.1677, lng = 29.0563),
        Event(4, "Işık ve Gölge", Category.SERGI, "Galeri Nokta", "Beyoğlu",
            day(3), "11:00", 0,
            "Genç fotoğrafçılardan siyah-beyaz fotoğraf sergisi.",
            tags = listOf("fotoğraf", "ücretsiz"),
            lat = 41.0326, lng = 28.9779,
            studentDiscount = true, accessible = true),
        Event(5, "Kış Sokak Lezzetleri Festivali", Category.FESTIVAL, "Yeldeğirmeni Meydanı", "Kadıköy",
            day(7), "12:00", 0,
            "Yerel tezgâhlar, sokak lezzetleri ve canlı müzik.",
            tags = listOf("açıkhava", "yemek", "canlımüzik", "ücretsiz"),
            lat = 40.9934, lng = 29.0268,
            accessible = true),
        Event(6, "Seramik Atölyesi: İlk Kupam", Category.ATOLYE, "Çamur Atölye", "Üsküdar",
            day(4), "14:00", 650,
            "Başlangıç seviyesinde seramik atölyesi; malzemeler dahil.",
            tags = listOf("elsanatı", "başlangıç"),
            lat = 41.0255, lng = 29.015,
            studentDiscount = true),
        Event(7, "Gece Yarısı Stand-up", Category.STANDUP, "Kahkaha Sahnesi", "Şişli",
            day(6), "22:00", 300,
            "Üç komedyenden yeni gösteriler.",
            tags = listOf("komedi", "gece"),
            lat = 41.0602, lng = 28.9877,
            ageLimit = 18),
        Event(8, "Caz Pazartesileri", Category.KONSER, "Mavi Kulüp", "Beyoğlu",
            day(2), "21:00", 250,
            "Her pazartesi değişen konuk sanatçılarla canlı caz.",
            tags = listOf("caz", "canlımüzik"),
            lat = 41.0359, lng = 28.985,
            studentDiscount = true,
            ageLimit = 18),
        Event(9, "Dijital Sanat Gecesi", Category.SERGI, "Hangar Sanat", "Beykoz",
            day(14), "18:00", 150,
            "Etkileşimli dijital enstalasyonlar ve projeksiyon gösterileri.",
            tags = listOf("dijitalsanat", "etkileşimli"),
            lat = 41.1332, lng = 29.0981,
            accessible = true),
        Event(10, "Kampüs Basketbol Turnuvası", Category.SPOR, "Üniversite Spor Salonu", "Sarıyer",
            day(21), "13:00", 0,
            "Öğrenci takımları arasında 3x3 basketbol turnuvası.",
            tags = listOf("kampüs", "ücretsiz"),
            lat = 41.1133, lng = 29.0432,
            accessible = true),
        Event(11, "Doğaçlama Tiyatro Gecesi", Category.TIYATRO, "Küçük Sahne", "Kadıköy",
            day(9), "20:00", 200,
            "Seyircinin önerileriyle anında kurulan sahneler.",
            tags = listOf("komedi", "doğaçlama"),
            lat = 40.9902, lng = 29.0298,
            studentDiscount = true,
            ageLimit = 16),
        Event(12, "Kodlama Atölyesi: İlk Mobil Uygulamam", Category.ATOLYE, "Teknoloji Kütüphanesi", "Maslak",
            day(28), "10:00", 0,
            "Yeni başlayanlar için uygulamalı mobil geliştirme atölyesi.",
            tags = listOf("teknoloji", "başlangıç", "ücretsiz"),
            lat = 41.111, lng = 29.0199,
            studentDiscount = true)
    )

    // Geçmiş etkinlikler: listede görünmez, sadece "Katıldın mı?" ve yorum yazmayı denemek için.
    // Kullanıcı bunlara önceden "Gidiyorum" demiş sayılıyor (EventRepository).
    val pastEvents = listOf(
        Event(13, "Boğaz'da Gün Batımı Konseri", Category.KONSER, "Bebek Parkı", "Beşiktaş",
            day(-3), "18:00", 0,
            "Boğaz manzarası eşliğinde açık hava akustik konseri.",
            tags = listOf("açıkhava", "canlımüzik", "ücretsiz"),
            lat = 41.077, lng = 29.0436,
            accessible = true),
        Event(14, "Plak ve Kitap Festivali", Category.FESTIVAL, "Moda Sahili", "Kadıköy",
            day(-6), "11:00", 0,
            "İkinci el plak ve kitap tezgâhları, yazar söyleşileri.",
            tags = listOf("açıkhava", "kitap", "müzik"),
            lat = 40.9818, lng = 29.0262)
    )

    // Örnek yorumlar (önceki etkinliklerden). Kişiler uydurmadır.
    val reviews = listOf(
        Review(1, "Elif K.", 5, "Ses sistemi çok iyiydi, ortam samimi. Kesinlikle tekrar giderim.", daysAgo(6)),
        Review(1, "Mert A.", 4, "Müzisyenler harikaydı ama mekân biraz kalabalıktı.", daysAgo(13)),
        Review(1, "Zeynep T.", 5, "Akustik gecelerin en iyisi, erken gitmeyi öneririm.", daysAgo(20)),
        Review(2, "Can D.", 4, "Modern yorumu çok eğlenceliydi, oyuncular çok başarılı.", daysAgo(9)),
        Review(2, "Selin Y.", 3, "Güzeldi ama ikinci perde biraz uzun geldi.", daysAgo(16)),
        Review(3, "Burak Ö.", 5, "Sahil manzarası eşliğinde harika bir koşuydu, organizasyon kusursuz.", daysAgo(7)),
        Review(3, "Deniz A.", 4, "Su istasyonları daha sık olabilirdi, onun dışında süper.", daysAgo(7)),
        Review(5, "Ece S.", 5, "Yemekler çok lezzetliydi, canlı müzik de ayrı güzeldi.", daysAgo(30)),
        Review(6, "Zeynep T.", 5, "Hiç deneyimim yoktu ama eğitmen çok sabırlıydı, kupam harika oldu!", daysAgo(11)),
        Review(6, "Elif K.", 4, "Keyifliydi, sadece biraz daha uzun sürebilirdi.", daysAgo(25)),
        Review(7, "Mert A.", 5, "Gülmekten karnım ağrıdı.", daysAgo(5)),
        Review(7, "Can D.", 3, "İlk komedyen çok iyiydi, diğerleri orta.", daysAgo(12)),
        Review(8, "Selin Y.", 5, "Her pazartesi gidiyorum, ortam çok sıcak.", daysAgo(7)),
        Review(8, "Burak Ö.", 4, "Konuk sanatçı çok iyiydi, içecekler biraz pahalı.", daysAgo(14)),
        Review(11, "Deniz A.", 5, "Seyirci olarak sahneye çağrıldım, unutulmaz bir geceydi.", daysAgo(8)),
        Review(14, "Selin Y.", 4, "Plak tezgâhları çok iyiydi, kalabalık biraz yorucuydu.", daysAgo(5))
    )
}
