-- =====================================================================
-- Gidelim – 2/5: Tetikleyiciler, görünümler (view) ve API fonksiyonları
-- Mobil uygulama bunları supabase-kt ile çağırır:
--   view     -> supabase.from("v_events").select { ... }
--   fonksiyon -> supabase.postgrest.rpc("search_events", params)
-- =====================================================================

-- ---------------------------------------------------------------------
-- Yeni kullanıcı -> profil satırı
-- Kayıtta: signUp(data = {"name": "...", "username": "..."})
-- Google ile girişte username yoksa e-postadan otomatik üretilir.
-- ---------------------------------------------------------------------
create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public as $$
declare
  meta      jsonb := coalesce(new.raw_user_meta_data, '{}'::jsonb);
  wanted    text  := lower(coalesce(meta ->> 'username', ''));
  base      text;
  candidate text;
begin
  base := regexp_replace(lower(split_part(coalesce(new.email, 'kullanici'), '@', 1)), '[^a-z0-9._]', '', 'g');
  if char_length(base) < 3 then base := base || 'user'; end if;
  base := left(base, 14);

  if wanted ~ '^[a-z0-9._]{3,20}$' then candidate := wanted; else candidate := base; end if;
  while exists (select 1 from profiles where username = candidate) loop
    candidate := base || floor(random() * 1000000)::int::text;
  end loop;

  insert into profiles (id, name, username, avatar_url)
  values (
    new.id,
    left(coalesce(meta ->> 'name', meta ->> 'full_name', ''), 50),
    candidate,
    coalesce(meta ->> 'avatar_url', meta ->> 'picture')
  );
  return new;
end $$;

create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- Kayıt ekranı: kullanıcı adı boşta mı? (giriş yapmadan da çağrılabilir)
create or replace function public.is_username_available(p_username text)
returns boolean language sql stable security definer set search_path = public as $$
  select lower(p_username) ~ '^[a-z0-9._]{3,20}$'
     and not exists (select 1 from profiles where username = lower(p_username))
$$;

-- ---------------------------------------------------------------------
-- Gidiyorum eklenince/kaldırılınca etkileşim kaydı otomatik düşülür
-- ---------------------------------------------------------------------
create or replace function public.log_going_interaction()
returns trigger language plpgsql security definer set search_path = public as $$
begin
  if tg_op = 'INSERT' then
    insert into interactions (user_id, event_id, action) values (new.user_id, new.event_id, 'GOING');
  elsif tg_op = 'DELETE' then
    -- Hesap silinirken (profil yokken) kayıt atma
    if exists (select 1 from profiles where id = old.user_id) then
      insert into interactions (user_id, event_id, action) values (old.user_id, old.event_id, 'UNGOING');
    end if;
  end if;
  return null;
end $$;

create trigger going_interaction after insert or delete on public.going
  for each row execute function public.log_going_interaction();

-- ---------------------------------------------------------------------
-- Yönetici hesabını silerse / gruptan ayrılırsa yönetici en eski üyeye geçer
-- ---------------------------------------------------------------------
create or replace function public.transfer_admin(p_group bigint, p_leaving uuid)
returns void language plpgsql security definer set search_path = public as $$
declare v_next uuid;
begin
  select user_id into v_next from group_members
   where group_id = p_group and user_id <> p_leaving
   order by joined_at, user_id limit 1;
  if v_next is null then
    delete from groups where id = p_group;
  else
    update groups set admin_id = v_next where id = p_group;
  end if;
end $$;

create or replace function public.before_profile_delete()
returns trigger language plpgsql security definer set search_path = public as $$
declare g record;
begin
  for g in select id from groups where admin_id = old.id loop
    perform transfer_admin(g.id, old.id);
  end loop;
  return old;
end $$;

create trigger profiles_before_delete before delete on public.profiles
  for each row execute function public.before_profile_delete();

-- =====================================================================
-- GÖRÜNÜMLER (security_invoker = RLS kuralları geçerli)
-- =====================================================================

-- Etkinlik: tarih yyyy-MM-dd, saat HH:mm metin olarak + puan/sayılar
create view public.v_events with (security_invoker = true) as
select
  e.id, e.name, e.category, e.venue, e.district,
  to_char(e.date, 'YYYY-MM-DD') as date,
  to_char(e.time, 'HH24:MI')    as time,
  e.price, e.description, e.tags, e.latitude, e.longitude, e.image_url,
  coalesce(r.avg_rating, 0)::float8 as rating_avg,
  coalesce(r.cnt, 0)::int           as rating_count,
  coalesce(g.cnt, 0)::int           as going_count
from public.events e
left join (select event_id, round(avg(rating)::numeric, 1) as avg_rating, count(*) as cnt
           from public.reviews group by event_id) r on r.event_id = e.id
left join (select event_id, count(*) as cnt from public.going group by event_id) g on g.event_id = e.id;

-- Yorumlar: kullanıcı bilgisi ve etkinlik adıyla
create view public.v_reviews with (security_invoker = true) as
select
  rv.id, rv.event_id, ev.name as event_name,
  rv.user_id, p.username, p.name as user_name, p.avatar_url,
  rv.rating, rv.comment, rv.created_at
from public.reviews rv
join public.profiles p on p.id = rv.user_id
join public.events ev on ev.id = rv.event_id;

-- Profil > Gideceklerim (Gidiyorum dediğim, tarihi gelmemiş etkinlikler)
create view public.v_my_going with (security_invoker = true) as
select v.*, g.created_at as going_since
from public.v_events v
join public.going g on g.event_id = v.id and g.user_id = auth.uid()
where v.date::date >= public.today_tr();

-- Profil > Katıldıklarım ("Katıldın mı?" sorusuna Evet dediğim etkinlikler)
create view public.v_my_attended with (security_invoker = true) as
select v.*, a.answered_at
from public.v_events v
join public.attendance a on a.event_id = v.id and a.user_id = auth.uid() and a.attended;

-- Benim arkadaşlarım
create view public.v_my_friends with (security_invoker = true) as
select p.id, p.name, p.username, p.avatar_url, p.bio, f.responded_at as since
from public.friendships f
join public.profiles p
  on p.id = case when f.requester_id = auth.uid() then f.addressee_id else f.requester_id end
where f.status = 'ACCEPTED' and auth.uid() in (f.requester_id, f.addressee_id);

-- Bekleyen arkadaşlık istekleri (direction: INCOMING = bana gelen, OUTGOING = benim gönderdiğim)
create view public.v_friend_requests with (security_invoker = true) as
select
  f.id as request_id,
  case when f.addressee_id = auth.uid() then 'INCOMING' else 'OUTGOING' end as direction,
  p.id as user_id, p.name, p.username, p.avatar_url, f.created_at
from public.friendships f
join public.profiles p
  on p.id = case when f.requester_id = auth.uid() then f.addressee_id else f.requester_id end
where f.status = 'PENDING' and auth.uid() in (f.requester_id, f.addressee_id);

-- Gruplarım
create view public.v_my_groups with (security_invoker = true) as
select g.id, g.name, g.admin_id, (g.admin_id = auth.uid()) as is_admin, g.created_at,
       (select count(*) from public.group_members m where m.group_id = g.id)::int as member_count
from public.groups g
where public.is_group_member(g.id);

-- Grup üyeleri (filtre: group_id=eq.X)
create view public.v_group_members with (security_invoker = true) as
select m.group_id, p.id as user_id, p.name, p.username, p.avatar_url,
       (g.admin_id = p.id) as is_admin, m.joined_at
from public.group_members m
join public.groups g on g.id = m.group_id
join public.profiles p on p.id = m.user_id;

-- Gruba önerilen etkinlikler + Varım/Yokum sayıları (filtre: group_id=eq.X)
create view public.v_group_suggestions with (security_invoker = true) as
select
  s.id, s.group_id, s.event_id, ev.name as event_name,
  to_char(ev.date, 'YYYY-MM-DD') as event_date, to_char(ev.time, 'HH24:MI') as event_time,
  s.suggested_by, p.username as suggested_by_username, s.created_at,
  (select count(*) from public.group_votes v where v.suggestion_id = s.id and v.going)::int     as yes_count,
  (select count(*) from public.group_votes v where v.suggestion_id = s.id and not v.going)::int as no_count,
  (select v.going from public.group_votes v where v.suggestion_id = s.id and v.user_id = auth.uid()) as my_vote
from public.group_suggestions s
join public.events ev on ev.id = s.event_id
left join public.profiles p on p.id = s.suggested_by;

-- =====================================================================
-- ETKİNLİK API
-- =====================================================================

-- Liste + filtre + arama + sayfalama
--  p_query: '#caz' -> sadece etiketlere bakar; diğer metin ad/mekan/semt/açıklama/etikette arar
--  p_past = true -> geçmiş etkinliklerde arama
create or replace function public.search_events(
  p_query      text default null,
  p_categories public.event_category[] default null,
  p_date_from  date default null,
  p_date_to    date default null,
  p_free_only  boolean default false,
  p_lat        float8 default null,
  p_lng        float8 default null,
  p_radius_km  float8 default null,
  p_past       boolean default false,
  p_limit      int default 20,
  p_offset     int default 0
)
returns table (
  id bigint, name text, category public.event_category, venue text, district text,
  date text, "time" text, price int, description text, tags text[],
  latitude float8, longitude float8, image_url text,
  rating_avg float8, rating_count int, going_count int, distance_km float8
)
language sql stable set search_path = public as $$
  with q as (
    select public.normalize_tr(trim(coalesce(p_query, ''))) as t
  )
  select v.id, v.name, v.category, v.venue, v.district, v.date, v.time, v.price,
         v.description, v.tags, v.latitude, v.longitude, v.image_url,
         v.rating_avg, v.rating_count, v.going_count,
         round(d.km::numeric, 1)::float8 as distance_km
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

-- "Senin için" yedek önerici (Yankı'nın modeli hazır olana kadar).
-- İlgi alanı + etkileşim geçmişi + popülerlik; aynı kategoriden üst üste
-- çok etkinlik gelmesin diye kategori içi sıraya ceza verilir.
create or replace function public.recommend_events(p_limit int default 10)
returns table (event_id bigint, score float8)
language sql stable set search_path = public as $$
  with me as (
    select coalesce((select interests from public.profiles where id = auth.uid()), '{}') as interests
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
  select id as event_id, (base_score - 0.75 * (rn - 1))::float8 as score
  from ranked
  order by score desc, date, time, id
  limit least(greatest(coalesce(p_limit, 10), 1), 50)
$$;

-- =====================================================================
-- KATILDIN MI? / YORUM API
-- =====================================================================

-- Bekleyen sorular: Gidiyorum denmiş, tarihi geçmiş, cevaplanmamış
create or replace function public.pending_attendance()
returns setof public.v_events
language sql stable set search_path = public as $$
  select v.* from public.v_events v
  join public.going g on g.event_id = v.id and g.user_id = public.require_uid()
  where v.date::date < public.today_tr()
    and not exists (select 1 from public.attendance a where a.user_id = g.user_id and a.event_id = v.id)
  order by v.date desc, v.time desc
$$;

-- Cevabı kaydet; katıldıysa isteğe bağlı puan + yorum aynı anda
create or replace function public.answer_attendance(
  p_event_id bigint, p_attended boolean, p_rating int default null, p_comment text default null
) returns void language plpgsql set search_path = public as $$
declare v_uid uuid := public.require_uid();
begin
  insert into public.attendance (user_id, event_id, attended) values (v_uid, p_event_id, p_attended);
  if p_attended and p_rating is not null then
    insert into public.reviews (user_id, event_id, rating, comment)
    values (v_uid, p_event_id, p_rating, coalesce(p_comment, ''));
  end if;
end $$;

-- =====================================================================
-- ARKADAŞLIK API
-- =====================================================================

-- Kullanıcı ara (kullanıcı adı ya da ad). relation: NONE / FRIEND / OUTGOING / INCOMING
create or replace function public.search_users(p_query text, p_limit int default 20)
returns table (id uuid, name text, username text, avatar_url text, relation text, request_id bigint)
language sql stable security definer set search_path = public as $$
  with me as (select public.require_uid() as uid),
       q as (select public.normalize_tr(ltrim(trim(coalesce(p_query, '')), '@')) as t)
  select p.id, p.name, p.username, p.avatar_url,
         case when f.id is null then 'NONE'
              when f.status = 'ACCEPTED' then 'FRIEND'
              when f.requester_id = me.uid then 'OUTGOING'
              else 'INCOMING' end,
         f.id
  from profiles p
  cross join me cross join q
  left join friendships f
    on least(f.requester_id, f.addressee_id) = least(p.id, me.uid)
   and greatest(f.requester_id, f.addressee_id) = greatest(p.id, me.uid)
  where p.id <> me.uid and q.t <> ''
    and (p.username like q.t || '%' or public.normalize_tr(p.name) like '%' || q.t || '%')
  order by (p.username = q.t) desc, p.username
  limit least(greatest(coalesce(p_limit, 20), 1), 50)
$$;

-- İstek gönder. Karşı taraf bana zaten istek attıysa doğrudan arkadaş olunur.
-- Dönen: 'SENT' | 'ACCEPTED' | 'ALREADY_FRIENDS' | 'ALREADY_SENT'
create or replace function public.send_friend_request(p_user_id uuid)
returns text language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); f friendships;
begin
  if p_user_id = v_uid then raise exception 'CANNOT_ADD_SELF'; end if;
  if not exists (select 1 from profiles where id = p_user_id) then raise exception 'USER_NOT_FOUND'; end if;

  select * into f from friendships
   where least(requester_id, addressee_id) = least(v_uid, p_user_id)
     and greatest(requester_id, addressee_id) = greatest(v_uid, p_user_id);

  if f.id is null then
    insert into friendships (requester_id, addressee_id) values (v_uid, p_user_id);
    return 'SENT';
  elsif f.status = 'ACCEPTED' then
    return 'ALREADY_FRIENDS';
  elsif f.requester_id = v_uid then
    return 'ALREADY_SENT';
  else
    update friendships set status = 'ACCEPTED', responded_at = now() where id = f.id;
    return 'ACCEPTED';
  end if;
end $$;

-- Gelen isteği kabul / reddet
create or replace function public.respond_friend_request(p_request_id bigint, p_accept boolean)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid();
begin
  if p_accept then
    update friendships set status = 'ACCEPTED', responded_at = now()
     where id = p_request_id and addressee_id = v_uid and status = 'PENDING';
  else
    delete from friendships where id = p_request_id and addressee_id = v_uid and status = 'PENDING';
  end if;
  if not found then raise exception 'REQUEST_NOT_FOUND'; end if;
end $$;

-- Gönderdiğim isteği iptal et
create or replace function public.cancel_friend_request(p_request_id bigint)
returns void language plpgsql security definer set search_path = public as $$
begin
  delete from friendships
   where id = p_request_id and requester_id = public.require_uid() and status = 'PENDING';
  if not found then raise exception 'REQUEST_NOT_FOUND'; end if;
end $$;

-- Arkadaşlıktan çıkar
create or replace function public.remove_friend(p_user_id uuid)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid();
begin
  delete from friendships
   where status = 'ACCEPTED'
     and least(requester_id, addressee_id) = least(v_uid, p_user_id)
     and greatest(requester_id, addressee_id) = greatest(v_uid, p_user_id);
end $$;

-- Davet bağlantısı / QR ile ekleme: kod sahibiyle doğrudan arkadaş olunur.
-- Davet linki: https://<gidelim-adresi>/davet/<invite_code>   (adres ekipçe belirlenecek)
-- Dönen: arkadaş olunan kullanıcının id'si
create or replace function public.accept_invite(p_code text)
returns uuid language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_owner uuid;
begin
  select id into v_owner from profiles where invite_code = p_code;
  if v_owner is null then raise exception 'INVITE_NOT_FOUND'; end if;
  if v_owner = v_uid then raise exception 'CANNOT_ADD_SELF'; end if;

  insert into friendships (requester_id, addressee_id, status, responded_at)
  values (v_owner, v_uid, 'ACCEPTED', now())
  on conflict ((least(requester_id, addressee_id)), (greatest(requester_id, addressee_id)))
  do update set status = 'ACCEPTED', responded_at = coalesce(friendships.responded_at, now());
  return v_owner;
end $$;

-- =====================================================================
-- GRUP API (kurallar: sadece yönetici ekler/çıkarır/siler; gruba sadece
-- yöneticinin arkadaşları eklenir)
-- =====================================================================

create or replace function public.create_group(p_name text, p_member_ids uuid[] default '{}')
returns bigint language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_gid bigint; m uuid;
begin
  insert into groups (name, admin_id) values (trim(p_name), v_uid) returning id into v_gid;
  insert into group_members (group_id, user_id) values (v_gid, v_uid);
  foreach m in array coalesce(p_member_ids, '{}') loop
    if m <> v_uid then
      if not public.are_friends(v_uid, m) then raise exception 'NOT_FRIEND'; end if;
      insert into group_members (group_id, user_id) values (v_gid, m) on conflict do nothing;
    end if;
  end loop;
  return v_gid;
end $$;

create or replace function public.add_group_member(p_group_id bigint, p_user_id uuid)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid();
begin
  if not exists (select 1 from groups where id = p_group_id and admin_id = v_uid) then
    raise exception 'NOT_GROUP_ADMIN';
  end if;
  if not public.are_friends(v_uid, p_user_id) then raise exception 'NOT_FRIEND'; end if;
  insert into group_members (group_id, user_id) values (p_group_id, p_user_id) on conflict do nothing;
end $$;

create or replace function public.remove_group_member(p_group_id bigint, p_user_id uuid)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid();
begin
  if not exists (select 1 from groups where id = p_group_id and admin_id = v_uid) then
    raise exception 'NOT_GROUP_ADMIN';
  end if;
  if p_user_id = v_uid then raise exception 'ADMIN_CANNOT_REMOVE_SELF'; end if;  -- leave_group kullanılır
  delete from group_members where group_id = p_group_id and user_id = p_user_id;
end $$;

create or replace function public.delete_group(p_group_id bigint)
returns void language plpgsql security definer set search_path = public as $$
begin
  delete from groups where id = p_group_id and admin_id = public.require_uid();
  if not found then raise exception 'NOT_GROUP_ADMIN'; end if;
end $$;

-- Ayrıl: yönetici ayrılırsa yönetim en eski üyeye geçer; kimse kalmazsa grup silinir
create or replace function public.leave_group(p_group_id bigint)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid();
begin
  if not public.is_group_member(p_group_id, v_uid) then raise exception 'NOT_GROUP_MEMBER'; end if;
  if exists (select 1 from groups where id = p_group_id and admin_id = v_uid) then
    perform public.transfer_admin(p_group_id, v_uid);
  end if;
  delete from group_members where group_id = p_group_id and user_id = v_uid;
end $$;

-- Gruba etkinlik öner (her üye). Dönen: öneri id'si
create or replace function public.suggest_event_to_group(p_group_id bigint, p_event_id bigint)
returns bigint language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_id bigint;
begin
  if not public.is_group_member(p_group_id, v_uid) then raise exception 'NOT_GROUP_MEMBER'; end if;
  insert into group_suggestions (group_id, event_id, suggested_by)
  values (p_group_id, p_event_id, v_uid)
  on conflict (group_id, event_id) do nothing
  returning id into v_id;
  if v_id is null then
    select id into v_id from group_suggestions where group_id = p_group_id and event_id = p_event_id;
  end if;
  return v_id;
end $$;

-- Varım (true) / Yokum (false); tekrar çağrılırsa oy değişir
create or replace function public.vote_group_suggestion(p_suggestion_id bigint, p_going boolean)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_gid bigint;
begin
  select group_id into v_gid from group_suggestions where id = p_suggestion_id;
  if v_gid is null or not public.is_group_member(v_gid, v_uid) then raise exception 'NOT_GROUP_MEMBER'; end if;
  insert into group_votes (suggestion_id, user_id, going) values (p_suggestion_id, v_uid, p_going)
  on conflict (suggestion_id, user_id) do update set going = excluded.going, voted_at = now();
end $$;

-- =====================================================================
-- BİLDİRİM CİHAZ KAYDI
-- =====================================================================
create or replace function public.register_device_token(p_token text, p_platform text default 'android')
returns void language plpgsql security definer set search_path = public as $$
begin
  insert into device_tokens (token, user_id, platform, updated_at)
  values (p_token, public.require_uid(), coalesce(p_platform, 'android'), now())
  on conflict (token) do update
    set user_id = excluded.user_id, platform = excluded.platform, updated_at = now();
end $$;

-- =====================================================================
-- Yankı için eğitim verisi (sadece service_role okuyabilir)
-- =====================================================================
create view public.v_training_interactions as
select i.user_id, i.event_id, e.category, i.action, i.created_at
from public.interactions i join public.events e on e.id = i.event_id;
revoke all on public.v_training_interactions from anon, authenticated;

-- İç yardımcıların dışarıdan çağrılmasını kapat
revoke execute on function public.transfer_admin(bigint, uuid) from public, anon, authenticated;
revoke execute on function public.handle_new_user() from public, anon, authenticated;
