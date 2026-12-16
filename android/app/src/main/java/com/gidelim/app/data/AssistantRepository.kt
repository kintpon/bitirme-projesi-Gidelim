package com.gidelim.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.util.Locale

// Sohbetteki tek bir mesaj. eventIds: asistanın önerdiği etkinlikler (kart olarak gösterilir).
// Asistan mesajları iki dilde tutulur (textEn); dil değişince eski mesajlar da yeni dilde görünür.
data class ChatMessage(
    val fromUser: Boolean,
    val text: String,
    val eventIds: List<Int> = emptyList(),
    val textEn: String? = null
) {
    val shownText: String get() = if (textEn != null) localized(text, textEn) else text
}

// Etkinlik asistanı.
// Önce sunucudaki "assistant" fonksiyonuna sorulur (Yankı'nın LLM modeli). Model cevap verirse (source = "llm")
// o cevap ve önerdiği etkinlikler gösterilir. Model kapalıysa / cevap vermezse (source = "fallback") ya da
// ağ hatası olursa telefondaki kural tabanlı cevap (localReply) kullanılır: anahtar kelimelere bakıp filtre uygular,
// Türkçe ve İngilizce anlar, cevabı uygulamanın dilinde gösterir.
object AssistantRepository {

    private val TR = Locale.forLanguageTag("tr")

    private fun bot(tr: String, en: String, ids: List<Int> = emptyList()) = ChatMessage(false, tr, ids, en)

    val messages = mutableStateListOf(
        bot(
            "Merhaba! Ben Gidelim asistanı. Ne yapmak istediğini yaz, sana uygun etkinlikleri bulayım. " +
                "Örneğin: \"Bu hafta sonu ne var?\" ya da \"Yakınımdaki konserler\"",
            "Hi! I'm the Gidelim assistant. Tell me what you'd like to do and I'll find events for you. " +
                "For example: \"What's on this weekend?\" or \"Concerts near me\""
        )
    )

    // Asistan cevap hazırlarken true (ekranda "yazıyor…" gösterilir)
    var thinking by mutableStateOf(false)
        private set

    // Sunucuya giden geçmiş en fazla bu kadar mesaj
    const val HISTORY_MAX = 10

    // Kullanıcının mesajını ekler ve asistanın cevabını üretir.
    suspend fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        // Geçmiş: bu mesajdan önceki son 10 mesaj (ekranda görünen hâliyle)
        val history = messages.takeLast(HISTORY_MAX).map {
            AssistantTurn(if (it.fromUser) "user" else "assistant", it.shownText)
        }
        messages.add(ChatMessage(fromUser = true, text = clean))
        thinking = true
        val answer = try {
            llmReply(clean, history) ?: localReply(clean)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            bot(
                "Şu an sunucuya ulaşamadım. İnternet bağlantını kontrol edip tekrar dener misin?",
                "I couldn't reach the server. Could you check your connection and try again?"
            )
        } finally {
            thinking = false
        }
        messages.add(answer)
    }

    // Anahtar kelime → kategori. Türkçeler kelimenin içinde de aranır ("konserler"),
    // İngilizceler kelime başında aranır ("art" "start"ın içinde sayılmasın).
    private val categoryWords = mapOf(
        Category.KONSER to listOf("konser", "müzik", "caz", "akustik"),
        Category.TIYATRO to listOf("tiyatro", "oyun", "sahne"),
        Category.SPOR to listOf("spor", "koşu", "basketbol", "maç"),
        Category.SERGI to listOf("sergi", "sanat", "fotoğraf", "galeri"),
        Category.FESTIVAL to listOf("festival", "yemek", "lezzet"),
        Category.ATOLYE to listOf("atölye", "kurs", "workshop", "öğren"),
        Category.STANDUP to listOf("stand", "komedi", "gül")
    )
    private val categoryWordsEn = mapOf(
        Category.KONSER to listOf("concert", "music", "gig", "jazz", "acoustic"),
        Category.TIYATRO to listOf("theatre", "theater", "play", "stage"),
        Category.SPOR to listOf("sport", "run", "basketball", "match", "game"),
        Category.SERGI to listOf("exhibition", "art", "photo", "gallery", "museum"),
        Category.FESTIVAL to listOf("festival", "food"),
        Category.ATOLYE to listOf("workshop", "course", "class", "learn"),
        Category.STANDUP to listOf("comedy", "standup", "stand-up")
    )

    // Sunucudaki modelin cevabı; model kapalıysa ("fallback") ya da ağ hatası / zaman aşımı /
    // anlaşılamayan cevap olursa null (o zaman yerel cevap kullanılır, kullanıcıya hata gösterilmez).
    // Model cevabı mesajın dilinde gelir; textEn boş kalır (uygulama dili değişince çevrilmez).
    private suspend fun llmReply(question: String, history: List<AssistantTurn>): ChatMessage? {
        val answer = try {
            EventRepository.api.assistant(question, history)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            return null
        }
        if (answer.source != "llm" || answer.reply.isBlank()) return null
        val ids = answer.eventIds.take(3)
        // Kartlar için etkinlikleri getir; sunucunun sırası korunur. Getirilemezse metin yine gösterilir.
        val events = try {
            EventRepository.loadEvents(ids)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            emptyList()
        }
        return ChatMessage(fromUser = false, text = answer.reply, eventIds = events.map { it.id })
    }

    // Telefondaki kural tabanlı cevap (sunucudaki model kapalıyken / ulaşılamazken).
    private suspend fun localReply(question: String): ChatMessage {
        // Türkçe harf farkı önemsiz: "bugun", "ucretsiz", "yakinimda" da anlaşılır
        val q = normalizeText(question)
        fun has(word: String) = normalizeText(word) in q
        fun hasWord(word: String) = Regex("\\b" + Regex.escape(word)).containsMatchIn(q)

        if ((listOf("merhaba", "selam", "naber").any { q.startsWith(it) } ||
                listOf("hello", "hi", "hey").any { Regex("^" + it + "\\b").containsMatchIn(q) }) && q.length < 15
        ) {
            return bot(
                "Merhaba! Bugün ne yapmak istersin? Konser, tiyatro, spor... ya da sadece \"hafta sonu ne var?\" diye sorabilirsin.",
                "Hi! What would you like to do today? Concerts, theatre, sports... or just ask \"what's on this weekend?\""
            )
        }

        // 1) Kategoriler
        val categories = Category.entries.filter { c ->
            categoryWords.getValue(c).any { has(it) } || categoryWordsEn.getValue(c).any { hasWord(it) }
        }.toSet()

        // 2) Tarih
        val today = LocalDate.now()
        var dateFilter = DateFilter.ALL
        var exactDay: LocalDate? = null
        when {
            has("bugün") || has("bu akşam") || hasWord("today") || hasWord("tonight") -> exactDay = today
            has("yarın") || hasWord("tomorrow") -> exactDay = today.plusDays(1)
            has("hafta sonu") || has("haftasonu") || hasWord("weekend") -> dateFilter = DateFilter.WEEKEND
            has("bu hafta") || hasWord("this week") -> dateFilter = DateFilter.THIS_WEEK
            has("bu ay") || hasWord("this month") -> dateFilter = DateFilter.THIS_MONTH
        }

        // 3) Ücretsiz / yakın
        val onlyFree = has("ücretsiz") || has("bedava") || hasWord("free")
        val nearby = has("yakın") || hasWord("near") || hasWord("close by")
        val hasLocation = LocationRepository.hasLocation

        val understood = categories.isNotEmpty() || dateFilter != DateFilter.ALL ||
            exactDay != null || onlyFree || nearby

        // Hiçbir şey anlaşılmadıysa: ilgi alanlarına göre öner
        if (!understood) {
            val recs = EventRepository.getRecommendedEvents().take(3)
            return if (recs.isEmpty()) {
                bot(
                    "Tam anlayamadım. \"Bu hafta sonu konser\" ya da \"ücretsiz etkinlikler\" gibi sorabilirsin.",
                    "I didn't quite get that. Try something like \"concerts this weekend\" or \"free events\"."
                )
            } else {
                bot(
                    "Tam anlayamadım ama ilgi alanlarına göre bunlar hoşuna gidebilir:",
                    "I didn't quite get that, but based on your interests you might like these:",
                    recs.map { it.id }
                )
            }
        }

        val results = EventRepository.search(
            categories = categories,
            dateFilter = if (exactDay != null) DateFilter.CUSTOM else dateFilter,
            from = exactDay,
            to = exactDay,
            onlyFree = onlyFree,
            maxKm = if (nearby && hasLocation) 5.0 else null
        ).filter { exactDay == null || it.date == exactDay.toString() }

        // Ne anladığını cümleye dök: "hafta sonu, ücretsiz, konser" / "this weekend, free, concert"
        val partsTr = mutableListOf<String>()
        val partsEn = mutableListOf<String>()
        when {
            exactDay == today -> { partsTr.add("bugün"); partsEn.add("today") }
            exactDay != null -> { partsTr.add("yarın"); partsEn.add("tomorrow") }
            dateFilter != DateFilter.ALL -> {
                partsTr.add(dateFilter.trLabel.lowercase(TR)); partsEn.add(dateFilter.enLabel.lowercase(Locale.ENGLISH))
            }
        }
        if (nearby) {
            partsTr.add(if (hasLocation) "yakınında (5 km)" else "yakınında")
            partsEn.add(if (hasLocation) "nearby (5 km)" else "nearby")
        }
        if (onlyFree) { partsTr.add("ücretsiz"); partsEn.add("free") }
        if (categories.isNotEmpty()) {
            partsTr.add(categories.joinToString(" ya da ") { it.trLabel.lowercase(TR) })
            partsEn.add(categories.joinToString(" or ") { it.enLabel.lowercase(Locale.ENGLISH) })
        }
        val sumTr = partsTr.joinToString(", ")
        val sumEn = partsEn.joinToString(", ")

        val noteTr = if (nearby && !hasLocation) " (Konum izni vermediğin için mesafeye bakamadım.)" else ""
        val noteEn = if (nearby && !hasLocation) " (I couldn't check distances because location access is off.)" else ""

        return if (results.isEmpty()) {
            bot(
                "\"$sumTr\" için uygun etkinlik bulamadım.$noteTr Tarihi ya da türü değiştirmeyi dener misin?",
                "I couldn't find any events for \"$sumEn\".$noteEn Want to try a different date or type?"
            )
        } else {
            val shown = results.take(3)
            val n = results.size
            val moreTr = if (n > 3) " İlk 3 tanesi:" else ""
            val moreEn = if (n > 3) " Here are the first 3:" else ""
            bot(
                "\"$sumTr\" için $n etkinlik buldum.$moreTr$noteTr",
                "I found $n event${if (n == 1) "" else "s"} for \"$sumEn\".$moreEn$noteEn",
                shown.map { it.id }
            )
        }
    }
}
