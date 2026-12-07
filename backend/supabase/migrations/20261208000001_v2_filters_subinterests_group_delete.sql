-- =====================================================================
-- Gidelim – Migration 2: Alt ilgi alanları, etkinlik erişilebilirlik /
-- öğrenci indirimi, fiyat filtresi, grup önerisi silme, yorum düzenleme
-- Sorumlu: Tuğra (backend)
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) Profillere alt ilgi alanları (interest_tags)
--    Kullanıcı kendi profilinde değiştirebilir; '#' ve boşluk temizlenir.
-- ---------------------------------------------------------------------
alter table public.profiles
  add column if not exists interest_tags text[] not null default '{}';

grant update (interest_tags) on public.profiles to authenticated;

create or replace function public.clean_profile_interest_tags()
returns trigger language plpgsql as $$
begin
  new.interest_tags := coalesce(array(
    select distinct lower(ltrim(trim(t), '#'))
    from unnest(coalesce(new.interest_tags, '{}')) t
    where ltrim(trim(t), '#') <> ''
  ), '{}');
  return new;
end $$;

drop trigger if exists profiles_clean_interest_tags on public.profiles;
create trigger profiles_clean_interest_tags
  before insert or update of interest_tags on public.profiles
  for each row execute function public.clean_profile_interest_tags();

-- ---------------------------------------------------------------------
-- 2) Etkinliklere öğrenci indirimi ve engelli erişimi sütunları
-- ---------------------------------------------------------------------
alter table public.events
  add column if not exists student_discount boolean not null default false,
  add column if not exists accessible       boolean not null default false;

-- v_events'in sonuna yeni sütunları ekle (var olan bağımlılıklar bozulmaz)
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
  e.accessible
from public.events e
left join (select event_id, round(avg(rating)::numeric, 1) as avg_rating, count(*) as cnt
           from public.reviews group by event_id) r on r.event_id = e.id
left join (select event_id, count(*) as cnt from public.going group by event_id) g on g.event_id = e.id;

-- v_my_going ve v_my_attended da yeni sütunları içersin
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
-- 3) search_events: fiyat aralığı (p_min_price / p_max_price),
--    p_student_discount, p_accessible + yeni dönüş sütunları.
--    PostgREST overload (PGRST203) hatası olmaması için eski imza düşürülür.
-- ---------------------------------------------------------------------
drop function if exists public.search_events(
  text, public.event_category[], date, date, boolean, float8, float8, float8, boolean, int, int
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
  student_discount boolean, accessible boolean
)
language sql stable set search_path = public as $$
  with q as (
    select public.normalize_tr(trim(coalesce(p_query, ''))) as t
  )
  select v.id, v.name, v.category, v.venue, v.district, v.date, v.time, v.price,
         v.description, v.tags, v.latitude, v.longitude, v.image_url,
         v.rating_avg, v.rating_count, v.going_count,
         round(d.km::numeric, 1)::float8 as distance_km,
         v.student_discount, v.accessible
  from public.v_events v
  cross join q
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
-- 4) recommend_events: alt ilgi alanları (interest_tags) kesişiyorsa +3.0
--    ekstra puan (kategori puanı +2.0'dan yüksek); çeşitlilik için
--    kategori içi sıraya -1.75 ceza uygulanır (ilk 5 tamamen tek tür olmaz).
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
      ), '{}') as norm_tags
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
-- 5) Grup önerisini silme: öneren kişi ya da grup yöneticisi silebilir.
--    (İlgili group_votes satırları ON DELETE CASCADE ile otomatik silinir.)
-- ---------------------------------------------------------------------
create or replace function public.delete_group_suggestion(p_suggestion_id bigint)
returns void language plpgsql security definer set search_path = public as $$
declare
  v_uid     uuid := public.require_uid();
  v_gid     bigint;
  v_by      uuid;
  v_admin   uuid;
begin
  select s.group_id, s.suggested_by, g.admin_id
    into v_gid, v_by, v_admin
  from group_suggestions s
  join groups g on g.id = s.group_id
  where s.id = p_suggestion_id;

  if v_gid is null then
    raise exception 'SUGGESTION_NOT_FOUND';
  end if;

  if not public.is_group_member(v_gid, v_uid) then
    raise exception 'NOT_GROUP_MEMBER';
  end if;

  if v_uid <> v_admin and v_uid is distinct from v_by then
    raise exception 'NOT_ALLOWED';
  end if;

  delete from group_suggestions where id = p_suggestion_id;
end $$;

grant execute on function public.delete_group_suggestion(bigint) to authenticated;

-- ---------------------------------------------------------------------
-- 6) Yorum düzenleme (2. paket hazırlığı): kullanıcı kendi yorumunu
--    (yalnızca rating ve comment alanlarını) güncelleyebilir.
-- ---------------------------------------------------------------------
drop policy if exists reviews_update on public.reviews;
create policy reviews_update on public.reviews for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());

revoke update on public.reviews from authenticated, anon;
grant update (rating, comment) on public.reviews to authenticated;
