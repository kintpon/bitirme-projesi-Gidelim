-- =====================================================================
-- Gidelim – Migration 4e: Bildirimler sekmesi (okundu işaretleme ve
-- okunmamış sayısı)
-- notifications tablosunda RLS select/update(read_at)/delete kuralları
-- 20261202000001_schema.sql ile zaten tanımlı.
-- Sorumlu: Tuğra (backend)
-- =====================================================================

-- Verilen bildirim id'lerini (null ise tüm okunmamışları) okundu yapar;
-- yalnızca oturumdaki kullanıcının kendi bildirimlerini etkiler.
-- Dönen: okundu işaretlenen satır sayısı.
create or replace function public.mark_notifications_read(p_ids bigint[] default null)
returns int language plpgsql security definer set search_path = public as $$
declare v_uid uuid := public.require_uid(); v_count int;
begin
  update notifications
     set read_at = now()
   where user_id = v_uid
     and read_at is null
     and (p_ids is null or id = any (p_ids));
  get diagnostics v_count = row_count;
  return v_count;
end $$;

-- Oturumdaki kullanıcının okunmamış bildirim sayısı
create or replace function public.unread_notification_count()
returns int language sql stable set search_path = public as $$
  select count(*)::int
  from public.notifications
  where user_id = public.require_uid()
    and read_at is null
$$;

grant execute on function public.mark_notifications_read(bigint[]) to authenticated;
grant execute on function public.unread_notification_count() to authenticated;
