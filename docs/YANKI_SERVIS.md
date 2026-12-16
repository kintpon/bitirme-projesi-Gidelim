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
- Yaş sadece `v_training_interactions`'ın `age` sütunundan alınır; `birth_year` okunmaz (kaldırılınca servis bozulmaz).
  `age` boşsa yaş bilinmiyor sayılır.

## Yerelde çalıştırma
```bash
cd ml
pip install torch --index-url https://download.pytorch.org/whl/cpu
pip install -r requirements_ml.txt
python synthetic_data.py && python two_tower.py && python ranking.py   # data/, models/ (seed'li, ~20 sn)
API_TOKEN=<gizli> uvicorn service:app --port 8000
python test_service.py && python test_supabase.py                      # testler (ek kütüphane yok)
```

## Ücretsiz sunucu: Render (Free web service, Docker) + UptimeRobot ping
Seçim nedeni: Hugging Face Docker Space'leri Temmuz 2026'dan beri ücretsiz hesapta çalışmıyor (PRO istiyor).
Render free 512 MB RAM veriyor (servis ~224 MB kullanıyor), ama 15 dk istek gelmezse uyuyor ve uyanması ~1 dk;
backend 5 sn beklediği için UptimeRobot 5 dk'da bir `/health`'e istek atarak servisi uyanık tutar
(Render ayda 750 ücretsiz saat veriyor, tek servis için yeterli). Ping kesilip servis uyursa o istekler SQL yedeğine düşer.

Model dosyası kopyalanmaz: Docker build sırasında `synthetic_data.py` (sabit seed) → `two_tower.py`
(`torch.manual_seed(0)`) → `ranking.py` çalışır ve `models/` üretilir (~20 sn). torch CPU sürümü kurulur (2.16.0).

1. render.com → GitHub ile giriş → **New → Web Service** → `kintpon/bitirme-projesi-gidelim` reposunu seç.
2. Ayarlar: Branch `main`, **Root Directory `ml`**, Language/Runtime **Docker** (Dockerfile `ml/Dockerfile`),
   Instance Type **Free**, ad: `gidelim-ml`.
3. **Environment Variables**: `API_TOKEN`, `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY` (değerleri sadece buraya
   girilir). `LLM_BASE`/`LLM_ADAPTER` ekleme. `PORT`'u Render kendisi verir, Dockerfile onu kullanır.
4. Deploy bitince kontrol: `https://gidelim-ml.onrender.com/health` (ad doluysa Render sonuna ek koyar; adres
   panelin üstünde yazar) → `{"ok": true, "source": "supabase", ...}`.
5. uptimerobot.com → ücretsiz hesap → **New monitor**: tür **HTTP(s)**, URL `https://<render-adresi>/health`,
   aralık **5 dakika**. (Sadece `/health` açık; token gerekmez, veri döndürmez.)

## Tuğra'ya verilecek değerler
```powershell
npx supabase secrets set RECOMMENDER_URL=https://<render-adresi>/recommend RECOMMENDER_TOKEN=<API_TOKEN ile aynı>
```
- `RECOMMENDER_TOKEN`: Render'a `API_TOKEN` olarak girilen değerin aynısı. **Yazılı gönderilmez** (WhatsApp, e-posta,
  repo, sohbet yok); Tuğra'ya sesli ya da yüz yüze iletilir.
- `LLM_URL`: boş kalır.

## Kurulum sonrası kontrol listesi
- [ ] Render hesabında **başka ücretsiz servis yok** (750 saatlik aylık kota sadece bu servise yeter; ikinci servis
      olursa ay sonunda kapanır).
- [ ] `/health` → `"ok": true, "source": "supabase"`.
- [ ] UptimeRobot monitörü açık (5 dk, `/health`).
- [ ] `RECOMMENDER_URL` Tuğra'ya iletildi, `RECOMMENDER_TOKEN` sesli/yüz yüze iletildi; Tuğra `supabase secrets set` yaptı.
- [ ] Deneme 1: uygulamada "Senin için" ekranı açılınca `recommendations` cevabında `"source": "model"`.
- [ ] Deneme 2: Render'da servis durdurulunca (Suspend) aynı ekran `"source": "fallback"` dönüyor ve **ekran boş değil**.
      Sonra servisi tekrar başlat.
