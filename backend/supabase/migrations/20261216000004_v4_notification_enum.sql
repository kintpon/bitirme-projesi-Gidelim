-- =====================================================================
-- Gidelim – Migration 4b: notification_type enum'una GROUP_INVITE ekleme
-- ALTER TYPE ... ADD VALUE, yeni değeri kullanan migration'dan ayrı
-- dosyada olmalı (aynı transaction içinde kullanılamaz).
-- Sorumlu: Tuğra (backend)
-- =====================================================================
alter type public.notification_type add value if not exists 'GROUP_INVITE';
