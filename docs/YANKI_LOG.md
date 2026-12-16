# Yankı — ilerleme günlüğü

Bu dosya en fazla 300 satır tutulur: yeni girdi eklenince en eski girdiler özetlenir/silinir.
Kod dosyaları 500 satırı geçmez; geçecekse bölünür.

## 2026-12-15
- Repo incelendi, final rapor (bölüm 3.6-3.8) okundu; CLAUDE.local.md notlarıyla uyuştuğu doğrulandı.
- Plan: 14 adım (A. öneri modeli 1-4, B. servis 5-6, C. LLM 7-10, D. asistan+etiketleme 11-14).
  Tam plan: proje sohbetindeki Claude Docs belgesi.
- Kararlar: kod `yankı` dalında `main.py` yanında; eğitim kullanıcının bilgisayarında (RTX 3060,
  32 GB RAM); Qwen/Llama eşit test edilecek; servis önce yerelde, sonra sunucuda; asistan mesajın
  dilinde cevap verir.
- `yankı` dalı `main`'e fast-forward edildi (1c43060).
- Tuğra için DB migration taslağı + `recommendations` hard-filter kodu yazıldı:
  `docs/YANKI_ML_TODO_TUGRA.md` (henüz backend'e uygulanmadı, Tuğra'nın onayı bekleniyor).
- `CLAUDE.md` eklendi (yerel Claude Code oturumları için özet context).
- **Durum:** adım 1 (sentetik veri) başlamadı. Kullanıcı "dur" dedi, henüz kod yazılmadı.
- **Bekleyen:** kesin teslim tarihi, masaüstü/dizüstü teyidi (VRAM için).

## Adım 1 — sentetik veri (2026-12-15)
- `synthetic_data.py` (seed 42): 600 etkinlik (20 seed + 580 üretilmiş), 1.000 kullanıcı, 6 ay (15.06-14.12.2026). Kararlar: kategori K25/T15/S15/A15/Sr12/St10/F8, 8 seed semti, 8 oturum×3 kart, CLICK %5→%40, GOING ~%30, UNGOING %8, katılım %75, puan %60, öğrenci %40, erişim %10, %10 etkinlikte 18 yaş sınırı, %10 rastgele kullanıcı.
- Ölçülen: 30.006 etkileşim (VIEW 24.000, CLICK 4.571, GOING 1.337, UNGOING 98), 937 katıldı/289 katılmadı, 555 puan. Kesin filtre ihlali 0. İlgi eşleşen kartta CLICK %27.9, eşleşmeyende %15.8; rastgele kullanıcılarda fark yok.
- Çalıştır: `python synthetic_data.py` → `data/` (interactions.csv = v_training_interactions sütunları, events.csv, profiles.csv, users_hidden.csv). `data/` git'e girmez. Tuğra'nın migration'ı uygulanmadığı için gerçek DB'de bu alanlar yok (stand-in: CSV).

## Adım 2 — two-tower model (2026-12-15)
- `recsys_data.py` (veri, özellik, zaman bölmesi %80/10/10, metrikler) + `two_tower.py` (MLP 256-128-64, τ=0.1, sampled softmax, batch içi + açık negatifler, recall@10 3 epoch iyileşmezse dur). CPU torch 2.15 (bu ortamda); `python two_tower.py` → `models/two_tower.pt` (git'e girmez). Eğitim ~10 sn.
- Ölçülen (en iyi epoch=1, bs 32, lr 1e-3): val recall@10 0.205, nDCG@10 0.105; test recall@10 0.352, nDCG@10 0.178. Referans popülerlik val 0.160/0.067 (test için eski kesimle hesaplanan 0.121 adil değildi; Adım 4'te düzeltildi: 0.359/0.181). Test adayları daha az olduğu için test sayıları val'dan yüksek, doğrudan kıyaslanmaz.
- Dikkat: val recall epoch 1'den sonra düşüyor (aşırı öğrenme/gürültü, ~3.6k pozitif). Dropout/weight decay denemeleri daha iyi çıkmadı; hiperparametre seçimi val ile yapıldı. Adım 4'te çoklu seed ile tekrarlanacak.

## Adım 3 — bonuslar + MMR + cold-start (2026-12-15)
- `ranking.py`: etiket/boş zaman/erişim/öğrenci bonusu (doğrulama nDCG@10'a göre koordinat taraması → tag 0.2, slot 0.02, acc 0.0, stu 0.02), MMR (event vektör kosinüsü, havuz 40, λ=0.5 seçildi; λ 0.5-1.0 arası nDCG farkı <0.001), `cold_start()` (popüler+yakın tarihli, kategori-MMR). `python ranking.py` → `models/ranking.json`.
- Ölçülen val: model nDCG@10 0.105→0.116, recall@10 0.205→0.224, kategori kapsamı@10 0.281→0.312. Test: nDCG@10 0.178→0.186, kapsam 0.334→0.388.
- Cold-start (geçmiş silinerek simüle, 330 kullanıcı): sadece profilden model recall@10 0.208 (geçmişli 0.205 ile aynı → model geçmişten pek yararlanmıyor, profil baskın); popüler+yakın yedek 0.073, saf popülerlik 0.160. Yedek kategori kapsamı yüksek (0.85) ama isabeti düşük; sadece profili tamamen boş kullanıcıda kullanılır.

## Adım 4 — değerlendirme (2026-12-15)
- `evaluate.py` → `docs/YANKI_OLCUMLER.md` (3 seed ort±std; popülerlik, SQL yedek [recommend_events'in Python karşılığı], two-tower, +bonus+MMR). Zamana göre %80/10/10, kategori kapsamı dahil.
- Sonuç (recall@10 / nDCG@10): val pop 0.160/0.067, SQL 0.140/0.073, two-tower 0.193/0.099, +bonus+MMR 0.203/0.105. Test pop 0.359/0.181, SQL 0.342/0.196, two-tower 0.338/0.169, +bonus+MMR 0.346/0.181. Yani doğrulamada model popülerliği geçiyor ama testte popülerlik ve SQL yedekle başa baş/biraz üstünde; model bariz üstünlük göstermiyor. Kategori kapsamı: model 0.28-0.40, SQL 0.79-0.81, pop 0.63.
- Not: test kesiminde pop/SQL güncel (t_test'e kadar) veriyi kullanıyor, model val kesiminde eğitildi ve yeniden eğitilmedi. Gerçek (10-20 kişilik) veriyle doğrulama ekip testinden sonra yapılacak.

## Adım 5-6 — FastAPI servisi (2026-12-15)
- `service.py`: `POST /recommend` (RECOMMENDER_URL sözleşmesi: `{"event_ids":[...]}`, `Authorization: Bearer $API_TOKEN`), `GET /health`. 3 yol: CSV'deki kullanıcı (profil+geçmiş+bonus+MMR), yeni kullanıcı (istekteki interests/interest_tags'ten profil, geçmiş yok), profili boş (cold_start popüler+yakın). Bilinmeyen event id'leri sona eklenir. Veri şimdilik yerel `data/` CSV (karar); Supabase bağlantısı sonra.
- Çalıştır: `API_TOKEN=gizli uvicorn service:app --port 8000`. Ölçülen: 4 durum + yetkisiz (401) elle denendi; 60 adaylı istek ortalama 2.3 ms (maks 3 ms), 5 sn sınırının çok altında. Not: gerçek DB'deki event id'leri CSV'dekilerle eşleşmez; Supabase veri kaynağı eklenene kadar canlıda model değil sıra sonu davranışı çalışır.
- Adım 6: `docs/YANKI_ML_TODO_TUGRA.md`'deki alan adları ve şekiller (dislikes, budget_min/max, free_time, birth_year, is_student, prefers_accessible, age_limit, attended, rating) kodda aynen kullanıldı; değişiklik gerekmedi. Hâlâ Tuğra'da bekleyen: migration + recommendations kesin filtreleri.
- Bağımlılık: fastapi (izinli) kuruldu; `uvicorn` (sunucu) ortamda hazırdı, kullanıldı — onay istendi.

## Adım 7 — elle yazılan LLM örnekleri (2026-12-15)
- `llm_data/` : `schema.py` (çıktı şeması, tarih kuralları, kategori/alt tür sözlüğü), `hand_filters.py` (181 filtre örneği: 83 TR, 20 karaktersiz TR, 78 EN; 20'si filtresiz mesaj), `hand_tags.py` (110 etiketleme örneği: 57 TR, 10 karaktersiz, 43 EN; STANDUP etiketsiz), `build_handwritten.py` → `handwritten.jsonl` (291 örnek). Çalıştır: `python llm_data/build_handwritten.py` (etiket/tarih/tekrar doğrulaması yapar).
- Örnekleri kullanıcı kararıyla ben (Claude) yazdım, ekip kontrolü YOK (rapordaki "her örnek ekip üyesince kontrol edilir" cümlesi adım 14'te düzeltilmeli). Tarihler sembolik yazılıp koddan çözüldü (hesap hatası olmasın). Şema kararları: etiketler yalnızca README alt türleri; "ucuz" belirsiz olduğu için örneklerde yok; tek semt alanı; saat dilimi (akşam) yok sayılır.

## Adım 8 — LLM verisi 1.000 örnek, 80/10/10 (2026-12-15)
- Karma yöntem (karar): 291 elle + 263 doğrudan benim yazdığım çeşitleme (`gen_filters.py` 154, `gen_tags.py` 108; uzun/konuşma dili/yanıltıcı açıklamalar) + 446 şablon (`gen_template.py`: benim yazdığım ifade havuzları kodla birleştiriliyor). Hiçbiri insan kontrolünden geçmedi (kullanıcı kararı).
- `python llm_data/make_splits.py` → `llm_data/train.jsonl` 800, `val.jsonl` 100, `test.jsonl` 100 (test = sadece elle yazılanlar, görev×dil tabakalı: 63 filtre + 37 etiket). Tarih/etiket sözlüğü/tekrar doğrulaması yapılıyor; `source` alanı hand/llm_direct/llm_template.
- Not: şablon cümleleri bazen telgraf üslubu ("Şişli'de etkinlik 400 liraya kadar istiyorum"); test sadece elle yazılanlar olduğu için ölçüm buna bağlı değil.

## Adım 9-10 hazırlık (2026-12-16)
- Kararlar: Qwen3.5-2B vs Llama-3.2-3B-Instruct (6 GB laptop RTX 3060, 4-bit QLoRA), HF yığını (transformers, peft, bitsandbytes, accelerate) onaylı; dosyalar `yankı` dalıyla dizüstüne gidecek.
- `llm_common.py` (istem, JSON ayrıştırma, metrikler, kurallı karşılaştırma = backend fallbackFilters'ın Python'u), `llm_train.py` (QLoRA r16, 3 epoch, lr 2e-4, val loss ile en iyi epoch; test=elle yazılan 100; sonuç `<out>/results.json`, `--eval-only` zero-shot). GPU'da henüz çalıştırılmadı.
- Kurallı karşılaştırma ölçüldü (test): filtre tam doğruluk 0.095, kategori 0.762, tarih 0.603, semt 0.794, etiket 0.492; etiketleme kategori doğruluğu 0.486, etiket F1 0.596 (P 1.0, R 0.424).

## Adım 11 — asistan akışı (2026-12-16)
- `assistant.py` + `service.py`'de `POST /assistant` (YANKI_MODEL.md bölüm 3 sözleşmesi). Akış: LLM filtre (LLM_BASE/LLM_ADAPTER yoksa veya JSON geçersizse anahtar kelime) → kod süzer (sonuç yoksa semt, sonra tarih gevşer) → öneri servisi sıralar (en fazla 3) → LLM kısa cevap (LLM yoksa şablon). Dil: sezgisel TR/EN tespiti, veri setindeki 635 filtre mesajında %98.7 doğru.
- Elle denendi (LLM'siz): 6 mesaj, 2-47 ms. LLM yolu GPU'da henüz denenmedi. Kurallı yedek İngilizce mesajlarda kategori bulamıyor (backend'le aynı davranış).

## Adım 12 — etiketleme + ekip onayı (2026-12-16)
- `tagging.py`: `suggest etkinlikler.csv` → `etiket_onerileri.csv` (önerilen kategori/etiket, boş `onay`/`onaylayan`), ekip CSV'yi doldurur, `apply` → `etkinlikler_etiketli.csv` (sadece onaylı + onaylayanı yazılı satırlar değişir; Supabase'e CSV içe aktarma). Servis: `POST /tag` sadece öneri döner (`approved: false`). Sözlük dışı kategori/etiket elenir.
- Denendi (LLM'siz, anahtar kelime): 4 satırlık örnek CSV'de suggest→onay→apply akışı çalıştı; anahtar kelime "seramik"i elsanatı'na eşleyemiyor (beklenen, LLM gelince ölçülecek).

## Adım 13 — Kübra notu (2026-12-16)
- `docs/YANKI_KUBRA_ASISTAN.md`: `AssistantRepository.reply()`'ı `assistant` Edge Function'a bağlama (history son 10, event_ids kartları sıralı, dil = mesaj dili, hata → yerel yedek). Android koduna dokunulmadı. Bekleyen: Kübra'nın bağlaması; LLM süre ölçümü (adım 9-10).

## Adım 14 — rapor güncellemesi (kısmi, 2026-12-16)
- `docs/YANKI_RAPOR_GUNCELLEME.md`: 3.6.4/3.6.5/3.7.5 için düzeltilecek cümleler (özellikle LLM verisinin Claude tarafından yazıldığı ve kontrol edilmediği), öneri sonuç tablosu, LLM tablosu (kurallı satır dolu, Qwen/Llama BEKLİYOR).
- Bekleyen: adım 9-10 (dizüstü GPU) → LLM satırları + asistan gecikmesi; Tuğra migration; Kübra bağlama.

## Servis profil alanları (2026-12-16)
- `service.py` + yeni `service_profile.py`: /recommend `dislikes, free_time, budget_min/max, birth_year, is_student, prefers_accessible` kabul eder; yeni kullanıcı vektörü, bonuslar ve kesin filtre (kategori/bütçe/yaş) bunlardan; CSV kullanıcıda `D.allowed` filtresi. TestClient ile denendi (filtre ihlali yok). Rapor notları YANKI_RAPOR_GUNCELLEME.md 3b.

## Adım 9-10 — LLM eğitimi (2026-12-16, dizüstü RTX 3060 6 GB, 4-bit QLoRA)
- Test 100 elle yazılmış örnek, taban → fine-tune. Qwen3.5-2B: filtre tam doğru 0.095→0.968, etiket F1 0.468→0.970, gecikme ort 4.8 / en uzun 29.8 sn, eğitim 280 dk. Llama-3.2-3B: 0.016→0.984, F1 0.264→0.941, 4.2 / 7.4 sn, 37 dk.
- Seçim (kullanıcı): Llama-3.2-3B. `llm_train.py`: yeni transformers'ta `warmup_ratio` kalktığı için `warmup_steps=8` (150 adımın %5'i). Adapter/sonuç dosyaları laptopta models/ altında (git dışı). Test eğitimle aynı üslupta, gerçek kullanıcıda düşebilir.

## Backend uyumu (2026-12-16)
- Tuğra'nın `recommendations` fonksiyonu profili `profile` nesnesi içinde, `disliked_categories` ve `age` adlarıyla gönderiyor; servis düz `dislikes`/`birth_year` bekliyordu, profil yok sayılıyordu. `service.py` `RecReq`'e ön-dönüştürücü eklendi (`profile` düzleştirilir, `disliked_categories`→`dislikes`, `age`→`birth_year = 2026 - age`). Eski düz biçim de çalışıyor. Backend ve sahte istekle denendi.

## 2026-12-16 — servis canlıya hazırlık
- Sıralanamayan aday döndürülmez; hiçbiri sıralanamazsa `[]` (backend SQL yedeğine geçer).
- `/recommend` ve `/assistant` backend `profile` biçimini kabul eder; yaş doğrudan `age` (sabit YEAR kalktı, sentetik veri `age` üretir).
- `API_TOKEN` yoksa korumalı uçlar 401. Supabase'den salt okuma (`supabase_data.py`), 10 dk'da bir yenileme.
- Kod `ml/` altına taşındı; Dockerfile (torch CPU, model build'de seed'li). Sunucu: Render free + UptimeRobot.
- Testler: `python test_service.py`, `python test_supabase.py` (ml/ içinden).

## Çalışma kuralları (eski kök CLAUDE.md'den taşındı)
ML kodu artık `ml/` klasöründe; komutlar `ml/` içinden çalıştırılır.

Bu proje "Gidelim", 3 kişilik bitirme projesi (mobil etkinlik keşif uygulaması).
Bu dal sadece **Yankı'nın kısmı** için: öneri modeli, LLM asistanı, otomatik etiketleme.
`android/` Kübra'nın, `backend/` Tuğra'nın. Onları okuyabilirsin, **değiştirme**;
değişiklik gerekiyorsa durup kullanıcıya hangi dosyanın ne gerektirdiğini söyle.

Durum, kararlar ve 14 adımlık plan için önce `docs/YANKI_PLAN.md`'yi oku. İlerleme günlüğü
`docs/YANKI_LOG.md`'de. Aşağıdakiler sadece kurallar.

### Günlük ve dosya boyutu
- Her adımda ne yapıldığı `docs/YANKI_LOG.md`'ye kısaca eklenir. Bu dosya **300 satırı geçmez**:
  dolunca en eski girdiler özetlenip kısaltılır, silinmez (kararlar kaybolmaz).
- Kod dosyaları **500 satırı geçmez**. Bir dosya 500 satıra yaklaşınca, o işe aynı klasörde yeni bir
  dosyada devam edilir (örn. `veri.py` dolunca `veri_2.py`), eskisi bölünmez/taşınmaz.

### Token tasarrufu (yerel oturumlarda önemli)
- `docs/YANKI_PLAN.md` ve `docs/YANKI_LOG.md` okunduktan sonra final raporu ve repoyu **tekrar
  baştan taramaya gerek yok** — buradaki kararlar ve durum güncel kabul edilir.
- Büyük dosyayı (migration, final rapor) bütün okumak yerine `grep`/bölüm numarasıyla ilgili kısmı ara.
- Aynı turda ihtiyaç duyulacak birden fazla dosya/komut varsa tek seferde, paralel oku.
- Uzun açıklama/özet yazma; ne yapıldığını `docs/YANKI_LOG.md`'ye 1-3 satırla ekle, sohbete tekrar yazma.
- Çıktı ve araç sonuçlarını olduğu gibi kopyalama; sadece sonucu ve varsa hatayı özetle.
- Emin olunmayan bir şey için tahmin üretip uzun gerekçelendirme yazmak yerine kısaca sor.
- Kod yazarken örnek/yorum satırı şişirme; en az kod, var olan bir şey varsa yeniden yazma.

### Çalışma kuralları (proje sahibinden)
- Teknoloji/kütüphane/veri yapısı seçimi, yeni bağımlılık, dosya silme, commit/push/merge öncesi
  **sor ve onay bekle** (2-3 seçenek + öneri ile).
- Bilgi eksikse repodaki dosyalara bak, yoksa uydurma, sor.
- En az kod; var olan bir şey varsa yeniden yazma; sadece istenen yeri değiştir.
- `SUPABASE_SERVICE_ROLE_KEY` ve her türlü anahtar sadece `.env`'de, asla kodda/git'te.
- Gerçek kullanıcı verisi repoya girmez.
- Türkçe konuş, kısa tut. Test etmediğin şeye "çalışıyor" deme.
- Sonuçları olduğu gibi raporla (kötü çıkan dahil), sayı uydurma.
