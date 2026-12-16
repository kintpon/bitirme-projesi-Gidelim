-- =====================================================================
-- Gidelim – Migration 4c: Gruba doğrudan ekleme yerine davet akışı
-- group_invites tablosu, davet RPC'leri, GROUP_INVITE bildirimi ve
-- v_group_invites görünümü.
-- Sorumlu: Tuğra (backend)
-- =====================================================================

-- 1) Bekleyen grup davetleri tablosu (satırın varlığı = bekleyen davet)
create table if not exists public.group_invites (
  id         bigint generated always as identity primary key,
  group_id   bigint not null references public.groups (id) on delete cascade,
  inviter_id uuid not null references public.profiles (id) on delete cascade,
  invitee_id uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  unique (group_id, invitee_id),
  check (inviter_id <> invitee_id)
);
create index if not exists group_invites_invitee_idx on public.group_invites (invitee_id);

-- RLS döngüsünü önlemek için yardımcılar
create or replace function public.is_group_admin(p_group bigint, p_user uuid default auth.uid())
returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from groups where id = p_group and admin_id = p_user)
$$;

create or replace function public.has_group_invite(p_group bigint, p_user uuid default auth.uid())
returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from group_invites where group_id = p_group and invitee_id = p_user)
$$;

-- RLS: davetleri yalnızca davet edilen kişi ve grup yöneticisi görebilir;
-- doğrudan insert/update/delete kapalı, her şey RPC ile yapılır.
alter table public.group_invites enable row level security;

drop policy if exists group_invites_select on public.group_invites;
create policy group_invites_select on public.group_invites for select to authenticated
  using (invitee_id = auth.uid() or public.is_group_admin(group_id));

-- Davet edilen kişi v_group_invites'te grup adını okuyabilsin
drop policy if exists groups_select on public.groups;
create policy groups_select on public.groups for select to authenticated
  using (public.is_group_member(id) or public.has_group_invite(id));

-- 2) Grup daveti görünümü (security_invoker -> RLS geçerli)
create or replace view public.v_group_invites with (security_invoker = true) as
select
  i.id         as invite_id,
  i.group_id,
  g.name       as group_name,
  i.inviter_id,
  inv.name     as inviter_name,
  inv.username as inviter_username,
  i.invitee_id,
  ee.name      as invitee_name,
  ee.username  as invitee_username,
  ee.avatar_url as invitee_avatar_url,
  i.created_at
from public.group_invites i
join public.groups g    on g.id = i.group_id
join public.profiles inv on inv.id = i.inviter_id
join public.profiles ee  on ee.id = i.invitee_id;

-- 3) Davet bildirimi tetikleyicisi
create or replace function public.notify_group_invite()
returns trigger language plpgsql security definer set search_path = public as $$
declare v_group text; v_inviter text;
begin
  select name into v_group from groups where id = new.group_id;
  select coalesce(nullif(name, ''), username) into v_inviter from profiles where id = new.inviter_id;
  insert into notifications (user_id, type, title, body, data)
  values (
    new.invitee_id,
    'GROUP_INVITE',
    'Grup daveti',
    v_inviter || ' seni ' || v_group || ' grubuna davet etti',
    jsonb_build_object('group_id', new.group_id, 'invite_id', new.id)
  );
  return null;
end $$;

drop trigger if exists group_invites_notify on public.group_invites;
create trigger group_invites_notify after insert on public.group_invites
  for each row execute function public.notify_group_invite();

-- 4) Davet RPC'leri
create or replace function public.invite_to_group(p_group_id bigint, p_user_id uuid)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid();
begin
  if not exists (select 1 from groups where id = p_group_id and admin_id = v_uid) then
    raise exception 'NOT_GROUP_ADMIN';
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

create or replace function public.respond_group_invite(p_invite_id bigint, p_accept boolean)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_gid bigint;
begin
  select group_id into v_gid from group_invites
   where id = p_invite_id and invitee_id = v_uid;
  if v_gid is null then
    raise exception 'INVITE_NOT_FOUND';
  end if;
  if p_accept then
    insert into group_members (group_id, user_id) values (v_gid, v_uid) on conflict do nothing;
  end if;
  delete from group_invites where id = p_invite_id;
end $$;

create or replace function public.cancel_group_invite(p_invite_id bigint)
returns void language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_gid bigint;
begin
  select group_id into v_gid from group_invites where id = p_invite_id;
  if v_gid is null then
    raise exception 'INVITE_NOT_FOUND';
  end if;
  if not exists (select 1 from groups where id = v_gid and admin_id = v_uid) then
    raise exception 'NOT_GROUP_ADMIN';
  end if;
  delete from group_invites where id = p_invite_id;
end $$;

-- create_group: yönetici doğrudan üye olur, p_member_ids'tekilere davet gönderilir
create or replace function public.create_group(p_name text, p_member_ids uuid[] default '{}')
returns bigint language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_gid bigint; m uuid;
begin
  insert into groups (name, admin_id) values (trim(p_name), v_uid) returning id into v_gid;
  insert into group_members (group_id, user_id) values (v_gid, v_uid);
  foreach m in array coalesce(p_member_ids, '{}') loop
    if m <> v_uid then
      perform public.invite_to_group(v_gid, m);
    end if;
  end loop;
  return v_gid;
end $$;

-- add_group_member: eski Android istemcisi bozulmasın diye davet akışına yönlendirir
create or replace function public.add_group_member(p_group_id bigint, p_user_id uuid)
returns void language plpgsql security definer set search_path = public as $$
begin
  perform public.invite_to_group(p_group_id, p_user_id);
end $$;

grant execute on function public.invite_to_group(bigint, uuid) to authenticated;
grant execute on function public.respond_group_invite(bigint, boolean) to authenticated;
grant execute on function public.cancel_group_invite(bigint) to authenticated;
