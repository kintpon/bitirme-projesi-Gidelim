-- =====================================================================
-- Gidelim – 5/5: Zamanlanmış iş (pg_cron)
-- Supabase Dashboard > Database > Extensions'tan "pg_cron" açılabilir ya da
-- aşağıdaki ilk satır bunu yapar. Her gün 10:00 (Türkiye) = 07:00 UTC.
-- =====================================================================
create extension if not exists pg_cron with schema pg_catalog;

select cron.schedule(
  'gidelim-attendance-checks',
  '0 7 * * *',
  $$select public.enqueue_attendance_checks()$$
);
