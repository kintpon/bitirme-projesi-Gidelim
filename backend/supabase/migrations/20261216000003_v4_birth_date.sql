-- =====================================================================
-- Gidelim – Migration 4a: Doğum yılı -> tam doğum tarihi (geçiş dönemi)
-- Yaş sınırı (18+) kesin uygulanabilsin diye profiles.birth_date eklenir.
-- Android henüz birth_year yazdığı için birth_year bu migration'da silinmez;
-- mevcut kayıtlar make_date(birth_year, 12, 31) ile taşınır.
-- Sorumlu: Tuğra (backend)
-- =====================================================================

-- 1) profiles.birth_date sütunu, veri taşıma, check constraint ve yetki
alter table public.profiles
  add column if not exists birth_date date null;

-- Geçerli 13+ aralığındaki mevcut birth_year kayıtlarını taşı; sınır dışındakiler null kalır
update public.profiles
   set birth_date = make_date(birth_year, 12, 31)
 where birth_date is null
   and birth_year is not null
   and make_date(birth_year, 12, 31) >= date '1900-01-01'
   and make_date(birth_year, 12, 31) <= (public.today_tr() - interval '13 years')::date;

alter table public.profiles
  drop constraint if exists profiles_birth_date_chk,
  add constraint profiles_birth_date_chk
    check (
      birth_date is null
      or (
        birth_date >= date '1900-01-01'
        and birth_date <= (public.today_tr() - interval '13 years')::date
      )
    );

-- Kullanıcı birth_date'i kendi satırında güncelleyebilsin (birth_year geçiş için kalır)
grant update (birth_date) on public.profiles to authenticated;

-- 2) Kesin yaş hesabı: birth_date varsa doğrudan, yoksa birth_year'ın son günü (12-31)
create or replace function public.user_age(p_birth_date date, p_birth_year smallint default null)
returns int language sql stable set search_path = public as $$
  select case
    when p_birth_date is null and p_birth_year is null then null
    else date_part('year', age(public.today_tr(), coalesce(p_birth_date, make_date(p_birth_year, 12, 31))))::int
  end
$$;

grant execute on function public.user_age(date, smallint) to anon, authenticated;

-- 3) search_events: kesin yaş hesabı; yaş bilinmiyorsa 18+ gizlenir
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
    select (select public.user_age(p.birth_date, p.birth_year)
              from public.profiles p where p.id = auth.uid()) as age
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
    and (v.age_limit is null or v.age_limit <= coalesce(me.age, 17))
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

-- 4) recommend_events: kesin yaş hesabı; yaş bilinmiyorsa 18+ gizlenir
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
      (select public.user_age(p.birth_date, p.birth_year)
         from public.profiles p where p.id = auth.uid()) as age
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
      and (e.age_limit is null or e.age_limit <= coalesce(me.age, 17))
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

-- 5) v_training_interactions: birth_year çıkarılır, birth_date eklenmez; yalnızca age kalır
drop view if exists public.v_training_interactions;
create view public.v_training_interactions as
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
  public.user_age(p.birth_date, p.birth_year) as age,
  p.is_student,
  p.prefers_accessible
from public.interactions i
join public.events e on e.id = i.event_id
join public.profiles p on p.id = i.user_id
left join public.attendance a on a.user_id = i.user_id and a.event_id = i.event_id
left join public.reviews rv on rv.user_id = i.user_id and rv.event_id = i.event_id;

revoke all on public.v_training_interactions from anon, authenticated;

-- Eski tek argümanlı user_age(smallint) imzasını kaldır (overload çakışması olmasın)
drop function if exists public.user_age(smallint);
