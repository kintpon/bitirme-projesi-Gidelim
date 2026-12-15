# Final rapor güncellemeleri (adım 14) — ölçülen değerlerle

Raporda (3.6-3.7) henüz sayısal sonuç yok; aşağıdakiler eklenecek/düzeltilecek metinler. Hepsi ölçülmüş değerler
(`docs/YANKI_OLCUMLER.md`, `docs/YANKI_LOG.md`). LLM sonuçları adım 9-10 dizüstü GPU'da çalışınca eklenecek (**BEKLİYOR**).

## 1. Düzeltilmesi gereken mevcut cümleler
- **3.6.4:** "about 1,000 users and 20,000-30,000 interactions" → gerçekleşen: 1,000 users, 600 events (20 seed + 580
  generated), 30,006 interactions over six months (15 Jun-14 Dec 2026): 24,000 VIEW, 4,571 CLICK, 1,337 GOING, 98 UNGOING;
  937 attended / 289 not attended answers, 555 ratings; 11% random users. Only the 8 seed districts are used.
- **3.6.5 (önemli, dürüstlük):** Rapor "the team first writes about 300 examples by hand … every generated example is
  checked by a team member" diyor. Gerçekte: 291 "elle yazılmış" örnek ve 263 çeşitleme bir LLM (Claude) tarafından
  yazıldı, 446 örnek bu LLM'in yazdığı ifade havuzlarından şablonla üretildi; **hiçbiri ekip üyesince kontrol edilmedi**
  (proje sahibinin kararı). Toplam 1,000 örnek, 800/100/100; test seti sadece ilk 291'den seçilen 100 örnek
  (63 filtre + 37 etiketleme). Önerilen cümle: "An initial set of 291 examples was written with the help of a large
  language model to cover different wordings, text without Turkish letters, relative dates and messages without
  filters; 709 more were created as variations and templates. The test set contains only examples from the initial set."
- **3.7.5:** "latest 20% for validation and testing" → "the next 10% for validation (early stopping and tuning) and the
  last 10% for testing".

## 2. Eklenecek sonuçlar — öneri modeli (3 seed ortalaması ± std)
| Method (test, 319 users) | P@10 | R@10 | nDCG@10 | Category coverage@10 |
|---|---|---|---|---|
| Popularity | 0.050 | 0.359 | 0.181 | 0.631 |
| SQL fallback (Algorithm 2) | 0.048 | 0.342 | 0.196 | 0.805 |
| Two-tower | 0.047 ±0.001 | 0.338 ±0.011 | 0.169 ±0.009 | 0.343 ±0.008 |
| Two-tower + bonuses + MMR | 0.048 ±0.001 | 0.346 ±0.006 | 0.181 ±0.004 | 0.400 ±0.009 |

Doğrulamada (330 kullanıcı) two-tower+bonus+MMR R@10 0.203 / nDCG@10 0.105, popülerlik 0.160 / 0.067, SQL 0.140 / 0.073.
**Yorum (olduğu gibi yazılmalı):** sentetik veride model doğrulamada popülerliği geçiyor ama testte popülerlik ve SQL
yedekle başa baş; kategori çeşitliliği SQL yedeğin gerisinde. En iyi epoch 1-3 (hızlı aşırı öğrenme). Geçmiş silinerek
yapılan cold-start denemesinde sadece profilden model R@10 0.208 (geçmişli ile aynı → model geçmişten az yararlanıyor).
Seçilen ayarlar: τ=0.1, bonus etiket 0.2 / boş zaman 0.02 / erişim 0 / öğrenci 0.02, MMR λ=0.5 (doğrulamada).
Servis gecikmesi: 60 adaylı istek ort. 2.3 ms (CPU), 5 sn sınırının çok altında.

## 3. Eklenecek sonuçlar — LLM (test, 100 elle yazılan örnek)
| Method | JSON valid | Filter exact | Categories | Dates | District | Tag cat. acc | Tag F1 | Latency |
|---|---|---|---|---|---|---|---|---|
| Rule-based assistant | 1.00 | 0.095 | 0.762 | 0.603 | 0.794 | 0.486 | 0.596 | — |
| Qwen3.5-2B (QLoRA) | BEKLİYOR | | | | | | | |
| Llama-3.2-3B-Instruct (QLoRA) | BEKLİYOR | | | | | | | |

## 4. Diğer
- Kesin filtreler ve yeni profil alanları henüz veritabanında yok (Tuğra'nın migration'ı bekleniyor); servis şimdilik
  sentetik CSV ile çalışıyor. Gerçek kullanıcı testi (10-20 kişi) yapılmadı.
