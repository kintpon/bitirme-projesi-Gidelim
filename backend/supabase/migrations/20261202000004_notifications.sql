-- =====================================================================
-- Gidelim – 4/5: Uygulama içi bildirimler
-- Bildirim satırı tabloya düşer; telefona push göndermek için
-- notifications tablosuna bir Database Webhook bağlanır -> push fonksiyonu
-- (bkz. backend/README.md "Bildirimler").
-- =====================================================================

-- Arkadaşlık isteği geldi / kabul edildi
create or replace function public.notify_friendship()
returns trigger language plpgsql security definer set search_path = public as $$
declare v_name text;
begin
  if tg_op = 'INSERT' and new.status = 'PENDING' then
    select coalesce(nullif(name, ''), username) into v_name from profiles where id = new.requester_id;
    insert into notifications (user_id, type, title, body, data)
    values (new.addressee_id, 'FRIEND_REQUEST', 'Yeni arkadaşlık isteği',
            v_name || ' sana arkadaşlık isteği gönderdi.',
            jsonb_build_object('request_id', new.id, 'user_id', new.requester_id));
  elsif new.status = 'ACCEPTED' and (tg_op = 'INSERT' or old.status = 'PENDING') then
    select coalesce(nullif(name, ''), username) into v_name from profiles where id = new.addressee_id;
    insert into notifications (user_id, type, title, body, data)
    values (new.requester_id, 'FRIEND_ACCEPTED', 'Arkadaşlık kabul edildi',
            v_name || ' artık arkadaşın.',
            jsonb_build_object('user_id', new.addressee_id));
  end if;
  return null;
end $$;

create trigger friendships_notify after insert or update of status on public.friendships
  for each row execute function public.notify_friendship();

-- Gruba etkinlik önerildi -> öneren hariç tüm üyelere
create or replace function public.notify_group_suggestion()
returns trigger language plpgsql security definer set search_path = public as $$
declare v_group text; v_event text; v_by text;
begin
  select name into v_group from groups where id = new.group_id;
  select name into v_event from events where id = new.event_id;
  select coalesce(nullif(name, ''), username) into v_by from profiles where id = new.suggested_by;
  insert into notifications (user_id, type, title, body, data)
  select m.user_id, 'GROUP_SUGGESTION', v_group,
         coalesce(v_by, 'Bir üye') || ' bir etkinlik önerdi: ' || v_event,
         jsonb_build_object('group_id', new.group_id, 'event_id', new.event_id, 'suggestion_id', new.id)
  from group_members m
  where m.group_id = new.group_id and m.user_id is distinct from new.suggested_by;
  return null;
end $$;

create trigger group_suggestions_notify after insert on public.group_suggestions
  for each row execute function public.notify_group_suggestion();

-- "Katıldın mı?" bildirimi: tarihi geçmiş, Gidiyorum denmiş, cevaplanmamış
-- ve daha önce bildirilmemiş etkinlikler için. Günde bir kez çalıştırılır
-- (5/5 cron dosyası). Dönen: eklenen bildirim sayısı.
create or replace function public.enqueue_attendance_checks()
returns int language plpgsql security definer set search_path = public as $$
declare v_count int;
begin
  insert into notifications (user_id, type, title, body, data)
  select g.user_id, 'ATTENDANCE_CHECK', 'Katıldın mı?',
         e.name || ' etkinliğine katıldın mı? Puan ver, yorum yaz.',
         jsonb_build_object('event_id', e.id)
  from going g
  join events e on e.id = g.event_id
  where e.date < public.today_tr()
    and not exists (select 1 from attendance a where a.user_id = g.user_id and a.event_id = g.event_id)
    and not exists (select 1 from notifications n
                    where n.user_id = g.user_id and n.type = 'ATTENDANCE_CHECK'
                      and n.data ->> 'event_id' = e.id::text);
  get diagnostics v_count = row_count;
  return v_count;
end $$;
revoke execute on function public.enqueue_attendance_checks() from public, anon, authenticated;
