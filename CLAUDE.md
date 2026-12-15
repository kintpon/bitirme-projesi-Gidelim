# Gidelim — Yankı'nın ML kısmı (bu dal: `yankı`)

Bu proje "Gidelim", 3 kişilik bitirme projesi (mobil etkinlik keşif uygulaması).
Bu dal/dosya sadece **Yankı'nın kısmı** için: öneri modeli, LLM asistanı, otomatik etiketleme.
`android/` Kübra'nın, `backend/` Tuğra'nın. Onları okuyabilirsin, **değiştirme**;
değişiklik gerekiyorsa durup kullanıcıya hangi dosyanın ne gerektirdiğini söyle.

Durum, kararlar ve 14 adımlık plan için önce `docs/YANKI_PLAN.md`'yi oku. İlerleme günlüğü
`docs/YANKI_LOG.md`'de. Aşağıdakiler sadece kurallar.

## Günlük ve dosya boyutu
- Her adımda ne yapıldığı `docs/YANKI_LOG.md`'ye kısaca eklenir. Bu dosya **300 satırı geçmez**:
  dolunca en eski girdiler özetlenip kısaltılır, silinmez (kararlar kaybolmaz).
- Kod dosyaları **500 satırı geçmez**. Bir dosya 500 satıra yaklaşınca, o işe aynı klasörde yeni bir
  dosyada devam edilir (örn. `veri.py` dolunca `veri_2.py`), eskisi bölünmez/taşınmaz.

## Token tasarrufu (yerel oturumlarda önemli)
- `docs/YANKI_PLAN.md` ve `docs/YANKI_LOG.md` okunduktan sonra final raporu ve repoyu **tekrar
  baştan taramaya gerek yok** — buradaki kararlar ve durum güncel kabul edilir.
- Büyük dosyayı (migration, final rapor) bütün okumak yerine `grep`/bölüm numarasıyla ilgili kısmı ara.
- Aynı turda ihtiyaç duyulacak birden fazla dosya/komut varsa tek seferde, paralel oku.
- Uzun açıklama/özet yazma; ne yapıldığını `docs/YANKI_LOG.md`'ye 1-3 satırla ekle, sohbete tekrar yazma.
- Çıktı ve araç sonuçlarını olduğu gibi kopyalama; sadece sonucu ve varsa hatayı özetle.
- Emin olunmayan bir şey için tahmin üretip uzun gerekçelendirme yazmak yerine kısaca sor.
- Kod yazarken örnek/yorum satırı şişirme; en az kod, var olan bir şey varsa yeniden yazma.

## Çalışma kuralları (proje sahibinden)
- Teknoloji/kütüphane/veri yapısı seçimi, yeni bağımlılık, dosya silme, commit/push/merge öncesi
  **sor ve onay bekle** (2-3 seçenek + öneri ile).
- Bilgi eksikse repodaki dosyalara bak, yoksa uydurma, sor.
- En az kod; var olan bir şey varsa yeniden yazma; sadece istenen yeri değiştir.
- `SUPABASE_SERVICE_ROLE_KEY` ve her türlü anahtar sadece `.env`'de, asla kodda/git'te.
- Gerçek kullanıcı verisi repoya girmez.
- Türkçe konuş, kısa tut. Test etmediğin şeye "çalışıyor" deme.
- Sonuçları olduğu gibi raporla (kötü çıkan dahil), sayı uydurma.
