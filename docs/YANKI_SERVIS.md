# Yankı öneri servisi (RECOMMENDER_URL) — Tuğra için

`recommendations` Edge Function'ının beklediği servis. Sözleşme: `docs/YANKI_MODEL.md` bölüm 2
(`POST /recommend` → `{"event_ids": [...]}`, `Authorization: Bearer <RECOMMENDER_TOKEN>`, 5 sn).

## Çalıştırma (repo kökünde)
```bash
pip install -r requirements_ml.txt          # torch CPU yeterli
python synthetic_data.py                    # data/ (sentetik veri)
python two_tower.py                         # models/two_tower.pt
python ranking.py                           # models/ranking.json
API_TOKEN=<gizli> uvicorn service:app --host 0.0.0.0 --port 8000
```
Sağlık kontrolü: `GET /health`. Ölçülen gecikme: 60 adaylı istek ~2-3 ms (CPU).

## Supabase'e bağlama
```powershell
npx supabase secrets set RECOMMENDER_URL=https://<sunucu>/recommend RECOMMENDER_TOKEN=<aynı gizli>
```

## Bilinen sınırlamalar
- Servis şimdilik **yerel CSV'den** (sentetik veri) okuyor. Gerçek DB'deki event id'leri CSV'de olmadığı için
  model onları sıralayamaz; bu durumda adayları gelen sırayla döndürür (backend'in SQL yedeğine düşmez).
  Supabase'den okuma, `docs/YANKI_ML_TODO_TUGRA.md`'deki migration uygulandıktan sonra eklenecek.
- Kesin filtreler (sevilmeyen kategori, bütçe, yaş) backend'de uygulanmalı — aynı dokümandaki `recommendations` değişikliği.
- `interests`/`interest_tags` dolu yeni kullanıcıda profilden, ikisi de boşsa popüler+yakın tarihli çeşitli etkinliklerle cevap verir.
