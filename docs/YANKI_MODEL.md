# Yankı – Öneri Modeli ve LLM Asistan Entegrasyonu

Mobil uygulama modellere **doğrudan değil**, Tuğra'nın Supabase Edge Function'ları üzerinden bağlanır:

- **"Senin için" önerileri:** `POST /functions/v1/recommendations`
- **Asistan sekmesi:** `POST /functions/v1/assistant`

İki fonksiyonun da şu an çalışan yedekleri var (SQL önerici ve anahtar kelime filtresi). Sen modellerini hazır ettiğinde tek yapmamız gereken Supabase'e adresini (`RECOMMENDER_URL`, `LLM_URL`) vermek — **mobil kodda hiçbir değişiklik gerekmez.**

---

## 1. Eğitim verisini nereden alacaksın?

Kullanıcı etkileşimleri (`VIEW`, `CLICK`, `GOING`, `UNGOING`) `interactions` tablosunda toplanır. Sana hazır bir görünüm açıldı: **`public.v_training_interactions`**.

| Sütun | Tip | Açıklama |
|---|---|---|
| `user_id` | uuid | Kullanıcı kimliği |
| `event_id` | bigint | Etkinlik kimliği |
| `category` | text | `KONSER`, `TIYATRO`, `SPOR`, `SERGI`, `FESTIVAL`, `ATOLYE`, `STANDUP` |
| `action` | text | `VIEW`, `CLICK`, `GOING`, `UNGOING` |
| `created_at` | timestamptz | Etkileşim zamanı (UTC) |

> `v_training_interactions` sadece sunucu anahtarıyla (`service_role`) okunur; mobil uygulama okuyamaz. Tuğra'dan `SUPABASE_URL` ve `SUPABASE_SERVICE_ROLE_KEY` al (bu anahtarı asla git'e koyma, `.env` içinde tut).

### Python ile veriyi çekme örneği

```python
# pip install supabase pandas
import os
import pandas as pd
from supabase import create_client

sb = create_client(os.environ["SUPABASE_URL"], os.environ["SUPABASE_SERVICE_ROLE_KEY"])

interactions = pd.DataFrame(sb.table("v_training_interactions").select("*").execute().data)
events       = pd.DataFrame(sb.table("v_events").select("*").execute().data)
profiles     = pd.DataFrame(sb.table("profiles").select("id, interests, interest_tags").execute().data)
```

Not: Veri 1000 satırı geçince Supabase sayfalı döner; `.range(offset, offset + 999)` ile döngü kurarak tamamını çekebilirsin.

---

## 2. Öneri Modeli ("Senin için") sözleşmesi

`backend/supabase/functions/recommendations/index.ts` senin servisine şu isteği atar (`RECOMMENDER_URL`):

### İstek (`POST RECOMMENDER_URL`)

Başlıklar:
```
Content-Type: application/json
Authorization: Bearer <RECOMMENDER_TOKEN>
```

Gövde:
```json
{
  "user_id": "a1b2c3d4-...",
  "limit": 10,
  "interests": ["KONSER", "STANDUP"],
  "interest_tags": ["rock", "caz"],
  "candidate_event_ids": [2, 3, 4, 5, 6, 7, 8, 9, 10]
}
```

- `interest_tags`: Kullanıcının seçtiği alt tür etiketleri (küçük harf, `#` olmadan; örn. `rock`, `basketbol`, `elsanatı`).
- `candidate_event_ids`: **yalnızca gelecekteki** ve kullanıcının henüz "Gidiyorum" demediği etkinliklerin id listesi.
- Zaman aşımı: **5 saniye** (daha uzun sürerse backend otomatik olarak SQL yedeğine düşer).

### Beklenen cevap (`200 OK`)

```json
{
  "event_ids": [5, 12, 3, 8, 2, 14, 7, 11, 4, 9]
}
```

### Kurallar (rapordaki maddeler)
1. **Alt tür önceliği + çeşitlilik (etik maddesi):** `interest_tags` seçen kullanıcıda o alt türe uyan etkinlikler ilk sıralarda olmalı; ama listenin tamamı tek türden/kategoriden oluşmamalı (ör. MMR / kategori cezası).
2. **Geçmiş etkinlik yok:** Sadece `candidate_event_ids` içinden seç. (Yanlışlıkla başka id dönersen backend eler.)
3. **Yeni kullanıcı (cold start):** Kullanıcının etkileşim geçmişi yoksa `interests` ve `interest_tags` alanlarına göre öneri üret; o da boşsa popüler / yakın tarihli çeşitli etkinlikler döndür.

---

## 3. LLM Asistan sözleşmesi

`backend/supabase/functions/assistant/index.ts` senin servisine şu isteği atar (`LLM_URL`):

### İstek (`POST LLM_URL`)

Başlıklar:
```
Content-Type: application/json
Authorization: Bearer <LLM_TOKEN>
```

Gövde:
```json
{
  "user_id": "a1b2c3d4-...",
  "message": "Bu hafta sonu ücretsiz konser var mı?",
  "history": [
    { "role": "user", "text": "Merhaba" },
    { "role": "assistant", "text": "Merhaba! Sana nasıl yardımcı olabilirim?" }
  ],
  "interests": ["KONSER", "SERGI"],
  "interest_tags": ["caz", "fotoğraf"],
  "today": "2026-12-02",
  "events": [
    {
      "id": 2,
      "name": "Akustik Pazar",
      "category": "KONSER",
      "venue": "Moda Sahnesi",
      "district": "Kadıköy",
      "date": "2026-12-07",
      "time": "19:00",
      "price": 0,
      "tags": ["alternatif", "ücretsiz", "canlımüzik"],
      "student_discount": false,
      "accessible": true
    }
  ]
}
```

- `events`: Yaklaşan en fazla 100 gerçek etkinlik (backend tarafından veritabanından çekilip hazır gönderilir).
- `history`: En fazla son 10 mesaj (isteğe bağlı; tek mesajlık çalışacaksan görmezden gelebilirsin).
- Zaman aşımı: **20 saniye**.

### Beklenen cevap (`200 OK`)

```json
{
  "reply": "Bu hafta sonu Kadıköy'de ücretsiz Akustik Pazar konseri var, ilgini çekebilir!",
  "event_ids": [2]
}
```

### Kurallar
1. **En fazla 3 etkinlik id'si** (fazlasını backend keser).
2. **Sadece gerçek etkinlikler:** Yalnızca `events` listesinde gelen `id`'leri döndür, kesinlikle etkinlik uydurma. (Backend yine de veritabanında olmayan id'leri eler.)
3. **Dil:** Türkçe, kısa ve doğal cevap.

---

## 4. Bağlama seçenekleri

### Seçenek A – Kendi Python (FastAPI) sunucunda çalıştır (önerilen)

Minimal başlangıç şablonu:

```python
# pip install fastapi uvicorn
import os
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel

app = FastAPI()
TOKEN = os.environ.get("API_TOKEN", "")

def check_auth(authorization: str | None):
    if TOKEN and authorization != f"Bearer {TOKEN}":
        raise HTTPException(status_code=401, detail="Unauthorized")

class RecReq(BaseModel):
    user_id: str
    limit: int = 10
    interests: list[str] = []
    interest_tags: list[str] = []
    candidate_event_ids: list[int] = []

@app.post("/recommend")
def recommend(req: RecReq, authorization: str | None = Header(default=None)):
    check_auth(authorization)
    # TODO(Yankı): model tahminini buraya koy
    return {"event_ids": req.candidate_event_ids[: req.limit]}

class AssistantReq(BaseModel):
    user_id: str
    message: str
    history: list[dict] = []
    interests: list[str] = []
    interest_tags: list[str] = []
    today: str
    events: list[dict] = []

@app.post("/assistant")
def assistant(req: AssistantReq, authorization: str | None = Header(default=None)):
    check_auth(authorization)
    # TODO(Yankı): LLM çağrısını buraya koy
    return {"reply": "Henüz bağlı değil.", "event_ids": []}
```

Yayınlayınca (Render / Railway / Fly.io / okul sunucusu) Tuğra'ya adresleri ver, şu tek komutla bağlanır:

```powershell
npx supabase secrets set `
  RECOMMENDER_URL=https://<sunucun>/recommend `
  RECOMMENDER_TOKEN=<gizli-anahtar> `
  LLM_URL=https://<sunucun>/assistant `
  LLM_TOKEN=<gizli-anahtar>
```

### Seçenek B – Dış LLM API'sini (Gemini / OpenAI) doğrudan Edge Function'dan çağır

Ayrı sunucu açmak istemezsen `backend/supabase/functions/assistant/index.ts` içindeki `callLLM()` fonksiyonunu doğrudan Gemini veya OpenAI API'sine istek atacak şekilde güncelleyebilirsin. API anahtarını `npx supabase secrets set GEMINI_API_KEY=...` ile ekleriz.

---

## 5. Senden beklenen kararlar (rapordan)

1. **LLM nerede çalışacak?** Kendi sunucun mu, dış API (Gemini / OpenAI / Groq vb.) mi? Dış API ise adını `docs/KVKK_NOTLARI.md` dosyasına ekleyeceğiz (KVKK aydınlatma metni için zorunlu).
2. **Sohbet geçmişi:** Asistan önceki mesajları hatırlayacak mı? (Backend `history` alanını zaten iletiyor; istersen kullan, istemezsen yoksay — Kübra'ya da haber verelim ki gönderip göndermeyeceğini bilsin.)
3. **Cevap süresi:** Ortalama cevap 2–3 saniyeyi geçecekse Kübra sohbete "yazıyor…" göstergesi ekleyecek.
