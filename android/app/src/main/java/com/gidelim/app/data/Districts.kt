package com.gidelim.app.data

// İstanbul ilçesi ve merkezinin yaklaşık koordinatı.
// Konum izni verilmezse kullanıcı ilçesini seçer; mesafeler bu merkeze göre hesaplanır.
data class District(val name: String, val lat: Double, val lng: Double)

// 39 ilçe, alfabetik. ŞİMDİLİK koordinatlar elle girildi (yaklaşık, 1-2 km sapabilir).
val DISTRICTS = listOf(
    District("Adalar", 40.876, 29.091),
    District("Arnavutköy", 41.185, 28.740),
    District("Ataşehir", 40.984, 29.107),
    District("Avcılar", 40.979, 28.721),
    District("Bağcılar", 41.039, 28.856),
    District("Bahçelievler", 41.000, 28.861),
    District("Bakırköy", 40.980, 28.872),
    District("Başakşehir", 41.093, 28.802),
    District("Bayrampaşa", 41.047, 28.900),
    District("Beşiktaş", 41.043, 29.007),
    District("Beykoz", 41.134, 29.093),
    District("Beylikdüzü", 40.982, 28.640),
    District("Beyoğlu", 41.037, 28.977),
    District("Büyükçekmece", 41.020, 28.585),
    District("Çatalca", 41.143, 28.461),
    District("Çekmeköy", 41.035, 29.183),
    District("Esenler", 41.043, 28.876),
    District("Esenyurt", 41.034, 28.680),
    District("Eyüpsultan", 41.048, 28.934),
    District("Fatih", 41.017, 28.950),
    District("Gaziosmanpaşa", 41.064, 28.912),
    District("Güngören", 41.019, 28.873),
    District("Kadıköy", 40.991, 29.027),
    District("Kağıthane", 41.081, 28.973),
    District("Kartal", 40.889, 29.190),
    District("Küçükçekmece", 41.000, 28.780),
    District("Maltepe", 40.935, 29.131),
    District("Pendik", 40.877, 29.235),
    District("Sancaktepe", 41.000, 29.232),
    District("Sarıyer", 41.167, 29.050),
    District("Silivri", 41.074, 28.247),
    District("Sultanbeyli", 40.967, 29.262),
    District("Sultangazi", 41.106, 28.867),
    District("Şile", 41.176, 29.613),
    District("Şişli", 41.060, 28.987),
    District("Tuzla", 40.816, 29.300),
    District("Ümraniye", 41.016, 29.124),
    District("Üsküdar", 41.023, 29.015),
    District("Zeytinburnu", 40.994, 28.904)
)

// İlçe arama: Türkçe karakterden bağımsız ("sariyer" → Sarıyer). Boşsa hepsi.
fun searchDistricts(query: String): List<District> {
    val q = normalizeText(query.trim())
    return if (q.isEmpty()) DISTRICTS else DISTRICTS.filter { normalizeText(it.name).contains(q) }
}
