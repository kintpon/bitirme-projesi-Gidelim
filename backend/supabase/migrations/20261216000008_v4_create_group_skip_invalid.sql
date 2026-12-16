-- =====================================================================
-- Gidelim – Migration 4f: create_group içinde engelli / arkadaş olmayan
-- kişileri hata verip grubu iptal etmek yerine sessizce atla
-- (böylece engelleme durumu da sızmaz).
-- Sorumlu: Tuğra (backend)
-- =====================================================================
create or replace function public.create_group(p_name text, p_member_ids uuid[] default '{}')
returns bigint language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_gid bigint; m uuid;
begin
  insert into groups (name, admin_id) values (trim(p_name), v_uid) returning id into v_gid;
  insert into group_members (group_id, user_id) values (v_gid, v_uid);
  foreach m in array coalesce(p_member_ids, '{}') loop
    if m <> v_uid
       and not public.is_blocked(v_uid, m)
       and public.are_friends(v_uid, m) then
      insert into group_invites (group_id, inviter_id, invitee_id)
      values (v_gid, v_uid, m)
      on conflict (group_id, invitee_id) do nothing;
    end if;
  end loop;
  return v_gid;
end $$;
