# Tuğra için: ML'in beklediği yeni DB alanları ve `recommendations` değişikliği

Yankı'dan, backend'e önerilen değişiklik. Bu dosyayı uygulamadan önce gözden geçir,
adları/kısıtları değiştirmek istersen söyle, ona göre öneri modelini ayarlarım.
Final rapor bölüm 3.6-3.8'e dayanıyor.

## 1. Migration taslağı (yeni dosya, örn. `20261215000001_ml_fields.sql`)

```sql
-- =====================================================================
-- Gidelim – Yeni profil alanları ve etkinlik yaş sınırı (Yankı'nın modeli için)
-- Sorumlu: Tuğra (backend) — Yankı'nın taslağı, review sonrası uygulanır
-- =====================================================================

create type public.free_time_slot as enum
  ('WEEKDAY_DAY', 'WEEKDAY_EVENING', 'WEEKEND_DAY', 'WEEKEND_EVENING');

-- ---------- Profil: yeni alanlar ---------------------------------------
alter table public.profiles
  add column if not exists dislikes          public.event_category[] not null default '{}',
  add column if not exists budget_min        int,
  add column if not exists budget_max        int,
  add column if not exists free_time         public.free_time_slot[] not null default '{}',
  add column if not exists birth_year        int,
  add column if not exists is_student        boolean not null default false,
  add column if not exists prefers_accessible boolean not null default false;

alter table public.profiles
  add constraint profiles_budget_nonneg check (budget_min is null or budget_min >= 0),
  add constraint profiles_budget_max_nonneg check (budget_max is null or budget_max >= 0),
  add constraint profiles_budget_range check (budget_min is null or budget_max is null or budget_max >= budget_min),
  add constraint profiles_birth_year_range check (birth_year is null or birth_year between 1900 and extract(year from now())::int);

grant update (dislikes, budget_min, budget_max, free_time, birth_year, is_student, prefers_accessible)
  on public.profiles to authenticated;

-- ---------- Etkinlik: yaş sınırı ----------------------------------------
alter table public.events
  add column if not exists age_limit int check (age_limit is null or age_limit >= 0);

-- ---------- v_training_interactions: katılım, puan ve profil alanları ---
-- Şu an sadece user_id, event_id, category, action, created_at var.
-- Yankı'nın eğitim scripti attendance/rating ve profil alanlarını da bekliyor.
drop view if exists public.v_training_interactions;
create view public.v_training_interactions as
select
  i.user_id, i.event_id, e.category, i.action, i.created_at,
  a.attended, r.rating,
  p.interests, p.interest_tags, p.dislikes, p.budget_min, p.budget_max,
  p.free_time, p.birth_year, p.is_student, p.prefers_accessible
from public.interactions i
join public.events e on e.id = i.event_id
join public.profiles p on p.id = i.user_id
left join public.attendance a on a.user_id = i.user_id and a.event_id = i.event_id
left join public.reviews r on r.user_id = i.user_id and r.event_id = i.event_id;
revoke all on public.v_training_interactions from anon, authenticated;
```

Notlar:
- `dislikes` adını `interests` ile simetrik tuttum (rapor "disliked categories" diyor). Farklı bir isim istersen söyle.
- `budget_min`/`budget_max` boş bırakılabilir (hiç filtre uygulanmaz). Rapor tek bir "bütçe aralığı" diyor, iki sütun olarak ayırdım.
- `age_limit` boş = yaş sınırı yok (events tablosunda zaten bu mantık var, price gibi).

## 2. `recommendations` fonksiyonunda gereken değişiklik

Şu an sadece `interests` ve `interest_tags` gönderiliyor, kesin filtreler (sevilmeyen kategori,
bütçe, yaş) hiç uygulanmıyor. Rapor Algoritma 3, adım 4'e göre bunlar modele gitmeden önce
backend'de elenmeli. Önerilen değişiklik (`backend/supabase/functions/recommendations/index.ts`):

```ts
type ModelInput = {
  user_id: string;
  limit: number;
  interests: string[];
  interest_tags: string[];
  dislikes: string[];
  budget_min: number | null;
  budget_max: number | null;
  free_time: string[];
  birth_year: number | null;
  is_student: boolean;
  prefers_accessible: boolean;
  candidate_event_ids: number[];
};

// profiles select'e yeni alanları ekle:
admin.from("profiles").select(
  "interests, interest_tags, dislikes, budget_min, budget_max, free_time, birth_year, is_student, prefers_accessible"
).eq("id", auth.user.id).single(),

// events select'e age_limit ve price ekle (hard filter için):
admin.from("events").select("id, category, price, age_limit").gte("date", todayTr()).limit(1000),

// adayları hesaplarken hard filter uygula:
const age = profile?.birth_year ? new Date().getFullYear() - profile.birth_year : null;
const dislikeSet = new Set((profile?.dislikes as string[]) ?? []);
const candidates = (events ?? [])
  .map((e) => e)
  .filter((e) => !goingSet.has(e.id))
  .filter((e) => !dislikeSet.has(e.category))
  .filter((e) => profile?.budget_max == null || e.price <= profile.budget_max)
  .filter((e) => age == null || e.age_limit == null || e.age_limit <= age)
  .map((e) => e.id as number);
```

İstersen bu kısmı sen yaz, ben sadece neye ihtiyacım olduğunu belirttim; kodu da hazır
bırakıyorum, aynen alman yeterli. `assistant` fonksiyonu için aynı filtre asistan adımına
geldiğimde (plandaki 11. adım) gerekecek, şimdilik gerekmiyor.

## 3. Sırada ne var

Bunlar uygulanınca ben de `v_training_interactions`'ı gerçek veri doğrulaması için
kullanabilirim (eğitim sentetik veriyle yapılıyor, bu alanlar sadece doğrulama ve
canlı öneriler için gerekli). Bir şey değişirse (örn. alan adı, tip) bana söyle,
sentetik veri scriptini ona göre güncellerim.
