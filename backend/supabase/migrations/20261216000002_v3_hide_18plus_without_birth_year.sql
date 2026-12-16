-- =====================================================================
-- Gidelim – Migration 3b: birth_year boşken (veya anonim çağrıda)
-- 18+ etkinliklerin gizlenmesi (sunucu tarafı güvencesi)
-- Sorumlu: Tuğra (backend)
-- =====================================================================

-- search_events: birth_year boşsa (veya giriş yoksa) 18+ etkinlikler gizlenir
-- (coalesce(me.age, 17): 18 ve üzeri age_limit elenir; <18 ve null görünür).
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

-- recommend_events: birth_year boşsa 18+ etkinlikler adaylardan çıkarılır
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
