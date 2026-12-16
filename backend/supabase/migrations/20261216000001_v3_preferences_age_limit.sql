-- =====================================================================
-- Gidelim – Migration 3: Kullanıcı tercihleri (bütçe, sevilmeyen
-- kategoriler, boş zaman, doğum yılı, öğrenci/erişilebilirlik tercihi),
-- etkinlik yaş sınırı, yaş filtresi, öneri sert filtreleri ve
-- genişletilmiş eğitim verisi görünümü
-- Sorumlu: Tuğra (backend)
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) Profillere kullanıcı beyanı tercih sütunları
--    prefers_accessible yalnızca "erişilebilir mekânları öne çıkar"
--    tercihidir; sağlık bilgisi değildir.
-- ---------------------------------------------------------------------
alter table public.profiles
  add column if not exists budget_min          int null,
  add column if not exists budget_max          int null,
  add column if not exists disliked_categories public.event_category[] not null default '{}',
  add column if not exists free_time           text[] not null default '{}',
  add column if not exists birth_year          smallint null,
  add column if not exists is_student          boolean not null default false,
  add column if not exists prefers_accessible  boolean not null default false;

alter table public.profiles
  drop constraint if exists profiles_budget_min_chk,
  drop constraint if exists profiles_budget_max_chk,
  drop constraint if exists profiles_budget_range_chk,
  drop constraint if exists profiles_free_time_chk,
  drop constraint if exists profiles_birth_year_chk;

alter table public.profiles
  add constraint profiles_budget_min_chk
    check (budget_min is null or budget_min >= 0),
  add constraint profiles_budget_max_chk
    check (budget_max is null or budget_max >= 0),
  add constraint profiles_budget_range_chk
    check (budget_min is null or budget_max is null or budget_min <= budget_max),
  add constraint profiles_free_time_chk
    check (
      free_time <@ array['WEEKDAY_DAY','WEEKDAY_EVENING','WEEKEND_DAY','WEEKEND_EVENING']::text[]
      and array_position(free_time, null) is null
    ),
  add constraint profiles_birth_year_chk
    check (
      birth_year is null
      or (birth_year >= 1900 and birth_year <= extract(year from public.today_tr())::int)
    );

-- Kullanıcı bu sütunları kendi satırında güncelleyebilsin (RLS profiles_update aynen geçerli)
grant update (
  budget_min, budget_max, disliked_categories, free_time,
  birth_year, is_student, prefers_accessible
) on public.profiles to authenticated;

-- ---------------------------------------------------------------------
-- 2) Etkinliklere yaş sınırı (age_limit) ve görünümler
-- ---------------------------------------------------------------------
alter table public.events
  add column if not exists age_limit smallint null;

alter table public.events
  drop constraint if exists events_age_limit_chk,
  add constraint events_age_limit_chk check (age_limit is null or age_limit >= 0);

-- v_events'in sonuna age_limit ekle (var olan bağımlılıklar bozulmaz)
create or replace view public.v_events with (security_invoker = true) as
select
  e.id, e.name, e.category, e.venue, e.district,
  to_char(e.date, 'YYYY-MM-DD') as date,
  to_char(e.time, 'HH24:MI')    as time,
  e.price, e.description, e.tags, e.latitude, e.longitude, e.image_url,
  coalesce(r.avg_rating, 0)::float8 as rating_avg,
  coalesce(r.cnt, 0)::int           as rating_count,
  coalesce(g.cnt, 0)::int           as going_count,
  e.student_discount,
  e.accessible,
  e.age_limit
from public.events e
left join (select event_id, round(avg(rating)::numeric, 1) as avg_rating, count(*) as cnt
           from public.reviews group by event_id) r on r.event_id = e.id
left join (select event_id, count(*) as cnt from public.going group by event_id) g on g.event_id = e.id;

-- v_my_going ve v_my_attended da age_limit sütununu içersin
drop view if exists public.v_my_going;
create view public.v_my_going with (security_invoker = true) as
select v.*, g.created_at as going_since
from public.v_events v
join public.going g on g.event_id = v.id and g.user_id = auth.uid()
where v.date::date >= public.today_tr();

drop view if exists public.v_my_attended;
create view public.v_my_attended with (security_invoker = true) as
select v.*, a.answered_at
from public.v_events v
join public.attendance a on a.event_id = v.id and a.user_id = auth.uid() and a.attended;

-- ---------------------------------------------------------------------
-- 3) Yaş hesabı yardımcı fonksiyonu (birth_year null ise null)
-- ---------------------------------------------------------------------
create or replace function public.user_age(p_birth_year smallint)
returns int language sql stable set search_path = public as $$
  select case when p_birth_year is null then null
              else (extract(year from public.today_tr())::int - p_birth_year) end
$$;

-- ---------------------------------------------------------------------
-- 4) search_events: mevcut tüm parametreler korunur; dönüşe age_limit
--    eklenir ve giriş yapmış kullanıcının birth_year'ı doluysa yaşından
--    büyük age_limit'li etkinlikler elenir.
-- ---------------------------------------------------------------------
drop function if exists public.search_events(
  text, public.event_category[], date, date, boolean, float8, float8, float8,
  boolean, int, int, int, int, boolean, boolean
);

create or replace function public.search_events(
  p_query            text default null,
  p_categories       public.event_category[] default null,
  p_date_from        date default null,
  p_date_to          date default null,
  p_free_only        boolean default false,
  p_lat              float8 default null,
  p_lng              float8 default null,
  p_radius_km        float8 default null,
  p_past             boolean default false,
  p_limit            int default 20,
  p_offset           int default 0,
  p_min_price        int default null,
  p_max_price        int default null,
  p_student_discount boolean default false,
  p_accessible       boolean default false
)
returns table (
  id bigint, name text, category public.event_category, venue text, district text,
  date text, "time" text, price int, description text, tags text[],
  latitude float8, longitude float8, image_url text,
  rating_avg float8, rating_count int, going_count int, distance_km float8,
  student_discount boolean, accessible boolean, age_limit smallint
)
language sql stable set search_path = public as $$
  with q as (
    select public.normalize_tr(trim(coalesce(p_query, ''))) as t
  ),
  me as (
    select public.user_age((select birth_year from public.profiles where id = auth.uid())) as age
  )
  select v.id, v.name, v.category, v.venue, v.district, v.date, v.time, v.price,
         v.description, v.tags, v.latitude, v.longitude, v.image_url,
         v.rating_avg, v.rating_count, v.going_count,
         round(d.km::numeric, 1)::float8 as distance_km,
         v.student_discount, v.accessible, v.age_limit
  from public.v_events v
  cross join q
  cross join me
  cross join lateral (
    select case when p_lat is null or p_lng is null or v.latitude is null or v.longitude is null
                then null else public.haversine_km(p_lat, p_lng, v.latitude, v.longitude) end as km
  ) d
  where (p_categories is null or cardinality(p_categories) = 0 or v.category = any (p_categories))
    and (case when coalesce(p_past, false) then v.date::date < public.today_tr()
                                            else v.date::date >= public.today_tr() end)
    and (p_date_from is null or v.date::date >= p_date_from)
    and (p_date_to   is null or v.date::date <= p_date_to)
    and (not coalesce(p_free_only, false) or v.price = 0)
    and (p_min_price is null or v.price >= p_min_price)
    and (p_max_price is null or v.price <= p_max_price)
    and (not coalesce(p_student_discount, false) or v.student_discount)
    and (not coalesce(p_accessible, false) or v.accessible)
    and (me.age is null or v.age_limit is null or v.age_limit <= me.age)
    and (p_radius_km is null or (d.km is not null and d.km <= p_radius_km))
    and (
      q.t = '' or q.t = '#'
      or (left(q.t, 1) = '#' and exists (
            select 1 from unnest(v.tags) tg where public.normalize_tr(tg) like substr(q.t, 2) || '%'))
      or (left(q.t, 1) <> '#' and (
            public.normalize_tr(v.name) like '%' || q.t || '%'
         or public.normalize_tr(v.venue) like '%' || q.t || '%'
         or public.normalize_tr(v.district) like '%' || q.t || '%'
         or public.normalize_tr(v.description) like '%' || q.t || '%'
         or exists (select 1 from unnest(v.tags) tg where public.normalize_tr(tg) like '%' || q.t || '%')))
    )
  order by
    case when not coalesce(p_past, false) then v.date end asc,
    case when coalesce(p_past, false) then v.date end desc,
    v.time asc, v.id asc
  limit least(greatest(coalesce(p_limit, 20), 1), 100)
  offset greatest(coalesce(p_offset, 0), 0)
$$;

grant execute on function public.search_events(
  text, public.event_category[], date, date, boolean, float8, float8, float8,
  boolean, int, int, int, int, boolean, boolean
) to anon, authenticated;

-- ---------------------------------------------------------------------
-- 5) recommend_events (yedek önerici): aday listesine üç sert filtre
--    (disliked_categories, budget_max, age_limit). Puan formülü ve
--    1.75 çeşitlilik cezası aynen korunur.
-- ---------------------------------------------------------------------
create or replace function public.recommend_events(p_limit int default 10)
returns table (event_id bigint, score float8)
language sql stable set search_path = public as $$
  with me as (
    select
      coalesce((select interests from public.profiles where id = auth.uid()), '{}') as interests,
      coalesce(array(
        select public.normalize_tr(t)
        from unnest(coalesce((select interest_tags from public.profiles where id = auth.uid()), '{}')) t
      ), '{}') as norm_tags,
      coalesce((select disliked_categories from public.profiles where id = auth.uid()), '{}') as disliked,
      (select budget_max from public.profiles where id = auth.uid()) as budget_max,
      public.user_age((select birth_year from public.profiles where id = auth.uid())) as age
  ),
  cat_aff as (
    select e.category, count(*)::float8 as n
    from public.interactions i join public.events e on e.id = i.event_id
    where i.user_id = auth.uid() and i.action <> 'UNGOING'
    group by e.category
  ),
  cand as (
    select e.id, e.category, e.date, e.time,
           (case when e.category = any (me.interests) then 2.0 else 0 end)
           + (case when cardinality(me.norm_tags) > 0 and exists (
                select 1 from unnest(e.tags) tg where public.normalize_tr(tg) = any (me.norm_tags)
             ) then 3.0 else 0 end)
           + coalesce(ln(1 + ca.n), 0)
           + 0.3 * ln(1 + (select count(*) from public.going g where g.event_id = e.id)) as base_score
    from public.events e
    cross join me
    left join cat_aff ca on ca.category = e.category
    where e.date >= public.today_tr()
      and not exists (select 1 from public.going g where g.event_id = e.id and g.user_id = auth.uid())
      and not (e.category = any (me.disliked))
      and (me.budget_max is null or e.price <= me.budget_max)
      and (me.age is null or e.age_limit is null or e.age_limit <= me.age)
  ),
  ranked as (
    select *, row_number() over (partition by category order by base_score desc, date, time, id) as rn
    from cand
  )
  select id as event_id, (base_score - 1.75 * (rn - 1))::float8 as score
  from ranked
  order by score desc, date, time, id
  limit least(greatest(coalesce(p_limit, 10), 1), 50)
$$;

-- ---------------------------------------------------------------------
-- 6) v_training_interactions (sadece service_role): etkileşimlere
--    katılım (attended), puan (rating) ve profil tercihleri + yaş eklenir.
-- ---------------------------------------------------------------------
create or replace view public.v_training_interactions as
select
  i.user_id,
  i.event_id,
  e.category,
  i.action,
  i.created_at,
  a.attended,
  rv.rating,
  p.interests,
  p.interest_tags,
  p.budget_min,
  p.budget_max,
  p.disliked_categories,
  p.free_time,
  p.birth_year,
  public.user_age(p.birth_year) as age,
  p.is_student,
  p.prefers_accessible
from public.interactions i
join public.events e on e.id = i.event_id
join public.profiles p on p.id = i.user_id
left join public.attendance a on a.user_id = i.user_id and a.event_id = i.event_id
left join public.reviews rv on rv.user_id = i.user_id and rv.event_id = i.event_id;

revoke all on public.v_training_interactions from anon, authenticated;
