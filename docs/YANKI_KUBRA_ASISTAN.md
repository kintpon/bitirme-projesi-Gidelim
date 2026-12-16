# Kübra için: asistan ekranını LLM'e bağlama

Yankı'nın servisi (`/assistant`) hazır; backend'deki `assistant` Edge Function onu `LLM_URL` üzerinden çağırıyor
(sözleşme: `docs/YANKI_MODEL.md` bölüm 3). Mobilde şu an `AssistantRepository.reply()` cevabı **telefonda anahtar
kelimeyle** üretiyor, Edge Function'ı çağırmıyor. LLM'in uygulamada görünmesi için sadece bu fonksiyon değişmeli.

## Yapılacaklar (`android/.../data/AssistantRepository.kt`)
1. `reply(question)` içinde `assistant` fonksiyonunu çağır (örnek `docs/KUBRA_MOBIL_ENTEGRASYON.md` "Senin için ve Asistan"):
   ```kotlin
   @Serializable data class HistoryItem(val role: String, val text: String)
   @Serializable data class AssistantResponse(val reply: String, @SerialName("event_ids") val eventIds: List<Long>, val source: String)
   val history = messages.takeLast(10).map { HistoryItem(if (it.fromUser) "user" else "assistant", it.text) }
   val ans = supabase.functions.invoke("assistant", body = buildJsonObject {
       put("message", question)
       put("history", Json.encodeToJsonElement(history))
   }).body<AssistantResponse>()
   return ChatMessage(fromUser = false, text = ans.reply, eventIds = ans.eventIds.map { it.toInt() })
   ```
2. **Dil:** cevap, kullanıcının **mesajının dilinde** gelir (karar: İngilizce mesaja İngilizce, Türkçeye Türkçe).
   Bu yüzden `textEn` doldurulmaz; uygulama dili değişince eski LLM cevapları çevrilmez.
3. **Etkinlik kartları:** `event_ids` en fazla 3; `v_events`'ten `isIn("id", ids)` ile çek, **sırayı koru**.
4. **"Yazıyor…":** `thinking` zaten var, aynen kalsın. Edge Function LLM'i en fazla 20 sn bekler, sonra kendi
   anahtar kelime yedeğine düşer (`source: "fallback"`).
5. **Hata:** ağ hatasında şu anki yerel anahtar kelime cevabına düşmek iyi olur (mevcut `reply` kodunu
   `localReply` olarak sakla). `AssistantRepositoryTest.kt` yerel kısmı test ediyor; o testler `localReply` için kalır.

## Bilinmesi gerekenler
- LLM cevap süresi henüz ölçülmedi (dizüstü GPU'da adım 9-10 sonrası). Ölçünce bu dosyaya yazılacak.
- LLM servisi açık değilken de her şey çalışır: Edge Function yedeği cevap verir, mobil kod değişmez.
- Asistan etkinlik uydurmaz: id'leri her zaman kod seçer, backend ayrıca veritabanında olmayanları eler.
