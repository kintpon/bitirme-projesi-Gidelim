-- =====================================================================
-- Gidelim – Migration 4d: Kullanıcı engelleme (blocks)
-- remove_friend değişmez. Engelleme iki yönlü kontrol edilir; engellenen
-- kişi blocks tablosunu göremez.
-- Sorumlu: Tuğra (backend)
-- =====================================================================

-- 1) Engelleme tablosu ve RLS
create table if not exists public.blocks (
  blocker_id uuid not null references public.profiles (id) on delete cascade,
  blocked_id uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (blocker_id, blocked_id),
  check (blocker_id <> blocked_id)
);
create index if not exists blocks_blocked_idx on public.blocks (blocked_id);

alter table public.blocks enable row level security;

-- Kullanıcı yalnızca kendi engellediklerini görebilir; doğrudan yazma kapalı
drop policy if exists blocks_select on public.blocks;
create policy blocks_select on public.blocks for select to authenticated
  using (blocker_id = auth.uid());

-- İki yönlü engelleme kontrolü (dışarıdan doğrudan çağrılamaz ki kimse engellendiğini sorgulamasın)
create or replace function public.is_blocked(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from blocks
     where (blocker_id = a and blocked_id = b)
        or (blocker_id = b and blocked_id = a)
  )
$$;
revoke execute on function public.is_blocked(uuid, uuid) from public, anon, authenticated;

-- 2) Engellenenler görünümü (security_invoker -> RLS geçerli)
create or replace view public.v_blocked_users with (security_invoker = true) as
select
  p.id,
  p.name,
  p.username,
  p.avatar_url,
  b.created_at as blocked_at
from public.blocks b
join public.profiles p on p.id = b.blocked_id
where b.blocker_id = auth.uid();

-- 3) Engelle / engeli kaldır RPC'leri
create or replace function public.block_user(p_user_id uuid)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid();
begin
  if p_user_id = v_uid then
    raise exception 'CANNOT_BLOCK_SELF';
  end if;
  if not exists (select 1 from profiles where id = p_user_id) then
    raise exception 'USER_NOT_FOUND';
  end if;

  insert into blocks (blocker_id, blocked_id)
  values (v_uid, p_user_id)
  on conflict do nothing;

  -- Aralarındaki arkadaşlık ve bekleyen arkadaşlık isteklerini (iki yönde) sil
  delete from friendships
   where least(requester_id, addressee_id) = least(v_uid, p_user_id)
     and greatest(requester_id, addressee_id) = greatest(v_uid, p_user_id);

  -- Aralarındaki bekleyen grup davetlerini (iki yönde) sil (ortak gruplara dokunulmaz)
  delete from group_invites
   where (inviter_id = v_uid and invitee_id = p_user_id)
      or (inviter_id = p_user_id and invitee_id = v_uid);
end $$;

create or replace function public.unblock_user(p_user_id uuid)
returns void language plpgsql security definer set search_path = public as $$
begin
  delete from blocks
   where blocker_id = public.require_uid()
     and blocked_id = p_user_id;
end $$;

grant execute on function public.block_user(uuid) to authenticated;
grant execute on function public.unblock_user(uuid) to authenticated;

-- 4) Mevcut RPC'lere engelleme kontrollerini ekle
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
    and not public.is_blocked(me.uid, p.id)
    and (p.username like q.t || '%' or public.normalize_tr(p.name) like '%' || q.t || '%')
  order by (p.username = q.t) desc, p.username
  limit least(greatest(coalesce(p_limit, 20), 1), 50)
$$;

create or replace function public.send_friend_request(p_user_id uuid)
returns text language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); f friendships;
begin
  if p_user_id = v_uid then raise exception 'CANNOT_ADD_SELF'; end if;
  if not exists (select 1 from profiles where id = p_user_id) then raise exception 'USER_NOT_FOUND'; end if;
  if public.is_blocked(v_uid, p_user_id) then raise exception 'BLOCKED'; end if;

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

create or replace function public.accept_invite(p_code text)
returns uuid language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_owner uuid;
begin
  select id into v_owner from profiles where invite_code = p_code;
  if v_owner is null then raise exception 'INVITE_NOT_FOUND'; end if;
  if v_owner = v_uid then raise exception 'CANNOT_ADD_SELF'; end if;
  if public.is_blocked(v_uid, v_owner) then raise exception 'BLOCKED'; end if;

  insert into friendships (requester_id, addressee_id, status, responded_at)
  values (v_owner, v_uid, 'ACCEPTED', now())
  on conflict ((least(requester_id, addressee_id)), (greatest(requester_id, addressee_id)))
  do update set status = 'ACCEPTED', responded_at = coalesce(friendships.responded_at, now());
  return v_owner;
end $$;

create or replace function public.invite_to_group(p_group_id bigint, p_user_id uuid)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid();
begin
  if not exists (select 1 from groups where id = p_group_id and admin_id = v_uid) then
    raise exception 'NOT_GROUP_ADMIN';
  end if;
  if public.is_blocked(v_uid, p_user_id) then
    raise exception 'BLOCKED';
  end if;
  if public.is_group_member(p_group_id, p_user_id) then
    raise exception 'ALREADY_MEMBER';
  end if;
  if not public.are_friends(v_uid, p_user_id) then
    raise exception 'NOT_FRIEND';
  end if;
  insert into group_invites (group_id, inviter_id, invitee_id)
  values (p_group_id, v_uid, p_user_id)
  on conflict (group_id, invitee_id) do nothing;
end $$;
