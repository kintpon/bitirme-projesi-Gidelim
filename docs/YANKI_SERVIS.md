# Yankı öneri servisi (RECOMMENDER_URL) — Tuğra için

`recommendations` ve `assistant` Edge Function'larının çağırdığı Python servisi. Kod: `ml/`.
Canlıda LLM kapalı: `LLM_URL` boş kalır, asistan backend'in anahtar kelime yedeğiyle çalışır.

## Uç noktalar

Hepsi `Authorization: Bearer <API_TOKEN>` ister. **`API_TOKEN` tanımlı değilse her istek 401 döner**
(servis service role anahtarıyla veri okuduğu için açık bırakılmaz). `GET /health` açıktır, sadece sayıları gösterir.

### `POST /recommend`
```json
{ "user_id": "uuid", "limit": 10, "candidate_event_ids": [12, 4, 9],
  "profile": { "interests": [], "interest_tags": [], "disliked_categories": [], "budget_min": null,
               "budget_max": null, "free_time": [], "age": 22, "is_student": false, "prefers_accessible": false } }
```
Cevap: `{ "event_ids": [4, 12] }`

- **Sıralanamayan aday döndürülmez.** Sadece modelin puanlayıp sıraladığı ID'ler döner. Hiçbiri sıralanamıyorsa
  (bilinmeyen ID, veri yok) `[]` döner ve backend SQL yedek önericiye (`recommend_events`) geçer.
- Skor: istekteki profil + kullanıcının `v_training_interactions` geçmişi. Profil boşsa görünümdeki profil;
  profil ve geçmiş yoksa popüler + yakın tarihli, farklı kategorilerden.
- Servis sert filtreyi (sevilmeyen kategori, bütçe üstü, yaş sınırı) kendisi de uygular; verilmeyen alanın filtresi
  uygulanmaz. Yaş bilinmiyorsa yaş sınırlı etkinlik elenir (backend v3 ile aynı).
- `age` doğrudan kullanılır. Eski düz biçim (`interests`, `dislikes`... üst seviyede) ve eski `birth_year` alanı da
  kabul edilir; `birth_year`, isteğin `today` yılına (yoksa sistem tarihine) göre yaşa çevrilir.

### `POST /assistant`
`{ "user_id", "message", "history", "today", "profile": {...yukarıdaki gibi}, "events": [ {id, name, category, ...} ] }`
→ `{ "reply", "event_ids" }`. Eski düz biçim (`interests`, `interest_tags` üst seviyede) de çalışır.
Canlıda kullanılmıyor (`LLM_URL` boş).

## Ortam değişkenleri

| Değişken | Ne | Zorunlu |
|---|---|---|
| `API_TOKEN` | Backend'in `RECOMMENDER_TOKEN`'ı ile aynı değer | Evet (yoksa 401) |
| `SUPABASE_URL` | Supabase proje adresi. Yoksa servis sentetik CSV ile çalışır (yerel deneme) | Canlıda evet |
| `SUPABASE_SERVICE_ROLE_KEY` | `v_events` ve `v_training_interactions`'ı okumak için | Canlıda evet |
| `LLM_BASE`, `LLM_ADAPTER` | LLM yolu. Tanımlı değilse LLM yüklenmez | Hayır (canlıda boş) |

Anahtarlar hiçbir dosyaya yazılmaz ve loglanmaz. Servis sadece okur (PostgREST GET), hiçbir tabloya yazmaz.

## Veri
- `SUPABASE_URL` varsa açılışta ve **10 dakikada bir** `v_events` ve `v_training_interactions` okunur.
- Model yeniden eğitilmez: etkinlik kulesi gerçek etkinliklerin özniteliklerinden (kategori, semt, tarih, fiyat,
  etiket...) vektör üretir. Model sözlüğünde olmayan kategori/semt bilinmeyen değer (embedding ortalaması) olarak,
  bilinmeyen etiket yok sayılarak işlenir.
- Supabase'e ulaşılamazsa servis çökmez, son başarılı veriyle devam eder; hiç veri yoksa `[]` döner.
- `v_training_interactions`'tan `age` sütunu beklenir (yoksa `birth_year`'dan hesaplanır).

## Yerelde çalıştırma
```bash
cd ml
pip install torch --index-url https://download.pytorch.org/whl/cpu
pip install -r requirements_ml.txt
python synthetic_data.py && python two_tower.py && python ranking.py   # data/, models/ (seed'li, ~20 sn)
API_TOKEN=<gizli> uvicorn service:app --port 8000
python test_service.py && python test_supabase.py                      # testler (ek kütüphane yok)
```

## Ücretsiz sunucu: Hugging Face Spaces (Docker, CPU basic)
Seçim nedeni: ücretsiz katmanda 16 GB RAM var ve Space sadece 48 saat istek gelmezse uyur (Render ücretsiz: 512 MB,
15 dk'da uyur). Uyuduktan sonraki ilk istek 5 sn'yi geçer; o istekte backend SQL yedeğine geçer, sonrakiler normal.

Model dosyası kopyalanmaz: Docker build sırasında `synthetic_data.py` (sabit seed) → `two_tower.py`
(`torch.manual_seed(0)`) → `ranking.py` çalışır ve `models/` üretilir (~20 sn). torch CPU sürümü kurulur.

1. huggingface.co → New Space → ad: `gidelim-ml`, SDK: **Docker** (Blank), donanım: **CPU basic (free)**, **Public**.
   (Private Space ek HF token ister; backend sadece `RECOMMENDER_TOKEN` gönderdiği için public olmalı.
   Kod zaten açık; korumayı `API_TOKEN` sağlar.)
2. `ml/` klasörünün içeriğini Space'in köküne yükle (`data/`, `models/`, `*.jsonl` hariç). `ml/README.md`'deki
   başlık Space'i Docker + port 7860 olarak ayarlar.
3. Space → Settings → **Variables and secrets** → *New secret*: `API_TOKEN`, `SUPABASE_URL`,
   `SUPABASE_SERVICE_ROLE_KEY`. (`LLM_BASE`/`LLM_ADAPTER` ekleme.)
4. Build bitince kontrol: `https://<kullanıcı>-gidelim-ml.hf.space/health` → `{"ok": true, "source": "supabase", ...}`.

## Tuğra'ya verilecek değerler
```powershell
npx supabase secrets set RECOMMENDER_URL=https://<kullanıcı>-gidelim-ml.hf.space/recommend RECOMMENDER_TOKEN=<API_TOKEN ile aynı>
```
- `RECOMMENDER_TOKEN`: Space'e `API_TOKEN` olarak girilen değerin aynısı (Yankı'dan alınır; repoya/sohbete yazılmaz).
- `LLM_URL`: boş kalır.
