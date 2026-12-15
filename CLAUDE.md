# Gidelim — Yankı'nın ML kısmı (bu dal: `yankı`)

Bu proje "Gidelim", 3 kişilik bitirme projesi (mobil etkinlik keşif uygulaması).
Bu dal/dosya sadece **Yankı'nın kısmı** için: öneri modeli, LLM asistanı, otomatik etiketleme.
`android/` Kübra'nın, `backend/` Tuğra'nın. Onları okuyabilirsin, **değiştirme**;
değişiklik gerekiyorsa durup kullanıcıya hangi dosyanın ne gerektirdiğini söyle.

Kod bu dalda **`main.py`'nin yanına** (repo kökü) konuyor — ayrı `ml/` klasörü yok.

## Önce oku (sırayla)
1. `docs/YANKI_MODEL.md` — mobil/backend ile sözleşme (istek/cevap biçimleri), eski ama hâlâ geçerli.
2. `docs/YANKI_ML_TODO_TUGRA.md` — Tuğra'ya verilen DB migration taslağı ve `recommendations`
   fonksiyonu için hazır kod (henüz backend'e uygulanmadı, Tuğra'nın onayını bekliyor).
3. `backend/supabase/migrations/` — gerçek şema. `v_training_interactions` şu an sadece
   `user_id, event_id, category, action, created_at` içeriyor (attendance/rating/profil
   alanları henüz yok — madde 2'deki taslakla gelecek).
4. `backend/README.md` — izinli kategori/alt tür etiketleri (7 kategori, her birinin alt türleri).
5. Final rapor bölüm 3.6-3.8 (kullanıcıda, repoda yok) — tasarımın ana kaynağı. Yoksa kullanıcıdan iste.

## Kesinleşen kararlar (tekrar sorma)
- **Sıra:** öneri modeli → FastAPI servisi → LLM verisi/fine-tuning → asistan+etiketleme (14 adım, detay aşağıda).
- **Kod yeri:** `yankı` dalı, repo kökü (`main.py` yanı).
- **Eğitim ortamı:** kullanıcının kendi bilgisayarı. Donanım: **RTX 3060, 32 GB RAM** (masaüstü/dizüstü —
  12 GB mi 6 GB VRAM mi henüz teyit edilmedi, LLM boyutunu etkiler).
- **LLM:** Qwen ve Llama eşit şartlarda test edilir, sonuca göre seçilir (küçük, 4-bit QLoRA ile).
- **Servis yeri:** önce kullanıcının bilgisayarı, sonra (ölçümle) ücretsiz bir sunucu.
- **Asistan dili:** mesajın dilinde cevap verir (İngilizce → İngilizce, Türkçe → Türkçe).
- **Teslim:** rapor kapağında Ocak 2027 yazıyor, kesin tarih teyit edilmedi.

## 14 adımlık plan (özet — tam hâli proje sohbetindeki Claude Docs belgesinde)
**A. Öneri modeli:** 1) sentetik veri (≈1.000 kullanıcı, 20-30k etkileşim) 2) two-tower model (PyTorch,
MLP 256-128-64, sampled softmax) 3) sıralama bonusları + MMR + cold-start 4) değerlendirme
(precision/recall/nDCG@5,10, kategori çeşitliliği; popülerlik ve SQL yedekle kıyas).
**B. Servis:** 5) FastAPI (`RECOMMENDER_URL`, 5 sn sınır) 6) Tuğra'ya DB alanları bildirildi (madde 2).
**C. LLM:** 7) ≈300 örnek elle yaz (filtre çıkarma + etiketleme) 8) 1.000-2.000'e çoğalt, 80/10/10 böl
9) Qwen/Llama test 10) LoRA fine-tune + değerlendir.
**D. Asistan:** 11) asistan akışı (LLM→filtre, kod→süzme, model→sıralama, LLM→cevap; JSON bozuksa
anahtar kelimeye dön) 12) etiketleme + ekip onayı 13) Kübra'ya bildir (mobil `assistant` henüz bağlı değil)
14) rapor sayılarını güncelle.

**Şu an adım 1'deyiz** (sentetik veri), henüz kod yazılmadı.

## Günlük ve dosya boyutu
- Her adımda ne yapıldığı `docs/YANKI_LOG.md`'ye kısaca eklenir. Bu dosya **300 satırı geçmez**:
  dolunca en eski girdiler özetlenip kısaltılır, silinmez (kararlar kaybolmaz).
- Kod dosyaları **500 satırı geçmez**; geçecekse mantıklı parçalara bölünür.

## Çalışma kuralları (proje sahibinden)
- Teknoloji/kütüphane/veri yapısı seçimi, yeni bağımlılık, dosya silme, commit/push/merge öncesi
  **sor ve onay bekle** (2-3 seçenek + öneri ile).
- Bilgi eksikse repodaki dosyalara bak, yoksa uydurma, sor.
- En az kod; var olan bir şey varsa yeniden yazma; sadece istenen yeri değiştir.
- `SUPABASE_SERVICE_ROLE_KEY` ve her türlü anahtar sadece `.env`'de, asla kodda/git'te.
- Gerçek kullanıcı verisi repoya girmez.
- Türkçe konuş, kısa tut. Test etmediğin şeye "çalışıyor" deme.
- Sonuçları olduğu gibi raporla (kötü çıkan dahil), sayı uydurma.
