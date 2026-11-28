package com.gidelim.app.data

import androidx.compose.runtime.mutableStateListOf
import java.time.LocalDate
import java.util.Locale

// Sohbetteki tek bir mesaj. eventIds: asistanın önerdiği etkinlikler (kart olarak gösterilir).
data class ChatMessage(
    val fromUser: Boolean,
    val text: String,
    val eventIds: List<Int> = emptyList()
)

// Etkinlik asistanı.
// ŞİMDİLİK: basit kurallarla çalışıyor (mesajdaki anahtar kelimelere bakıp filtre uyguluyor).
// Yankı'nın LLM modeli hazır olunca SADECE reply() fonksiyonu değişecek;
// ekran ve mesaj listesi aynı kalacak.
object AssistantRepository {

    private val TR = Locale.forLanguageTag("tr")

    val messages = mutableStateListOf(
        ChatMessage(
            fromUser = false,
            text = "Merhaba! Ben Gidelim asistanı. Ne yapmak istediğini yaz, sana uygun etkinlikleri bulayım. " +
                "Örneğin: \"Bu hafta sonu ne var?\" ya da \"Yakınımdaki konserler\""
        )
    )

    // Kullanıcının mesajını ekler ve asistanın cevabını üretir.
    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        messages.add(ChatMessage(fromUser = true, text = clean))
        messages.add(reply(clean))
    }

    // Anahtar kelime → kategori
    private val categoryWords = mapOf(
        Category.KONSER to listOf("konser", "müzik", "caz", "akustik"),
        Category.TIYATRO to listOf("tiyatro", "oyun", "sahne"),
        Category.SPOR to listOf("spor", "koşu", "basketbol", "maç"),
        Category.SERGI to listOf("sergi", "sanat", "fotoğraf", "galeri"),
        Category.FESTIVAL to listOf("festival", "yemek", "lezzet"),
        Category.ATOLYE to listOf("atölye", "kurs", "workshop", "öğren"),
        Category.STANDUP to listOf("stand", "komedi", "gül")
    )

    private fun reply(question: String): ChatMessage {
        // Türkçe harf farkı önemsiz: "bugun", "ucretsiz", "yakinimda" da anlaşılır
        val q = normalizeText(question)
        fun has(word: String) = normalizeText(word) in q

        if (listOf("merhaba", "selam", "naber").any { q.startsWith(it) } && q.length < 15) {
            return ChatMessage(false, "Merhaba! Bugün ne yapmak istersin? Konser, tiyatro, spor... ya da sadece \"hafta sonu ne var?\" diye sorabilirsin.")
        }

        // 1) Kategoriler
        val categories = categoryWords.filter { (_, words) -> words.any { has(it) } }.keys

        // 2) Tarih
        val today = LocalDate.now()
        var dateFilter = DateFilter.ALL
        var exactDay: LocalDate? = null
        when {
            has("bugün") || has("bu akşam") -> exactDay = today
            has("yarın") -> exactDay = today.plusDays(1)
            has("hafta sonu") || has("haftasonu") -> dateFilter = DateFilter.WEEKEND
            has("bu hafta") -> dateFilter = DateFilter.THIS_WEEK
            has("bu ay") -> dateFilter = DateFilter.THIS_MONTH
        }

        // 3) Ücretsiz / yakın
        val onlyFree = has("ücretsiz") || has("bedava")
        val nearby = has("yakın")
        val hasLocation = LocationRepository.userLocation != null

        val understood = categories.isNotEmpty() || dateFilter != DateFilter.ALL ||
            exactDay != null || onlyFree || nearby

        // Hiçbir şey anlaşılmadıysa: ilgi alanlarına göre öner
        if (!understood) {
            val recs = EventRepository.getRecommendedEvents().take(3)
            return if (recs.isEmpty()) {
                ChatMessage(false, "Tam anlayamadım. \"Bu hafta sonu konser\" ya da \"ücretsiz etkinlikler\" gibi sorabilirsin.")
            } else {
                ChatMessage(false, "Tam anlayamadım ama ilgi alanlarına göre bunlar hoşuna gidebilir:", recs.map { it.id })
            }
        }

        val results = EventRepository.getEvents(
            categories = categories,
            dateFilter = dateFilter,
            onlyFree = onlyFree,
            maxKm = if (nearby && hasLocation) 5.0 else null
        ).filter { exactDay == null || it.date == exactDay.toString() }

        // Ne anladığını cümleye dök: "hafta sonu, ücretsiz, konser"
        val parts = mutableListOf<String>()
        when {
            exactDay == today -> parts.add("bugün")
            exactDay != null -> parts.add("yarın")
            dateFilter != DateFilter.ALL -> parts.add(dateFilter.label.lowercase(TR))
        }
        if (nearby) parts.add(if (hasLocation) "yakınında (5 km)" else "yakınında")
        if (onlyFree) parts.add("ücretsiz")
        if (categories.isNotEmpty()) parts.add(categories.joinToString(" ya da ") { it.label.lowercase(TR) })
        val summary = parts.joinToString(", ")

        val locationNote = if (nearby && !hasLocation) " (Konum izni vermediğin için mesafeye bakamadım.)" else ""

        return if (results.isEmpty()) {
            ChatMessage(false, "\"$summary\" için uygun etkinlik bulamadım.$locationNote Tarihi ya da türü değiştirmeyi dener misin?")
        } else {
            val shown = results.take(3)
            val more = if (results.size > 3) " İlk 3 tanesi:" else ""
            ChatMessage(false, "\"$summary\" için ${results.size} etkinlik buldum.$more$locationNote", shown.map { it.id })
        }
    }
}
