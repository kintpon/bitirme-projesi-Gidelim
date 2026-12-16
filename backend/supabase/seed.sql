-- =====================================================================
-- Gidelim – Örnek etkinlikler (geliştirme / demo için)
-- Tarihler çalıştırıldığı güne göre hesaplanır, böylece hep "gelecek"
-- etkinlik olur. Son ikisi geçmiş etkinliktir ("Katıldın mı?" ve
-- geçmişte arama testi için).
-- Gerçek etkinlikleri ekip Dashboard > Table Editor > events'ten ya da
-- backend/events_template.csv dosyasını CSV olarak içe aktararak girer.
--
-- Alt tür etiketleri (küçük harf, boşluksuz, # olmadan):
--   KONSER:   rock, pop, rap, caz, elektronik, klasik, türkmüziği, alternatif
--   TIYATRO:  dram, komedi, müzikal, çocuk, opera
--   SPOR:     futbol, basketbol, voleybol, tenis, koşu, espor
--   SERGI:    resim, fotoğraf, heykel, dijitalsanat, müze
--   FESTIVAL: müzik, yemek, film, kültürsanat
--   ATOLYE:   elsanatı, yemek, fotoğraf, teknoloji, dans
--   STANDUP:  alt türü yok
-- =====================================================================
insert into public.events
  (name, category, venue, district, date, time, price, description, tags, latitude, longitude, image_url, student_discount, accessible, age_limit)
values
  ('Caz Gecesi: Kerem Görsev Trio', 'KONSER', 'Nardis Jazz Club', 'Beyoğlu', public.today_tr() + 2, '21:30', 450,
   'Türk cazının usta isimlerinden Kerem Görsev üçlüsüyle samimi bir caz gecesi.', array['caz','canlımüzik','gece'], 41.0256, 28.9741, null, true, false, 18),
  ('Akustik Pazar', 'KONSER', 'Moda Sahnesi', 'Kadıköy', public.today_tr() + 5, '19:00', 0,
   'Genç müzisyenlerden akustik performanslar. Giriş ücretsiz.', array['alternatif','ücretsiz','canlımüzik'], 40.9867, 29.0263, null, false, true, null),
  ('Senfoni Akşamı: Beethoven 9', 'KONSER', 'Atatürk Kültür Merkezi', 'Beyoğlu', public.today_tr() + 12, '20:00', 600,
   'İstanbul Devlet Senfoni Orkestrası Beethoven''ın 9. senfonisini seslendiriyor.', array['klasik','orkestra'], 41.0369, 28.9860, null, true, true, null),
  ('Hamlet', 'TIYATRO', 'Harbiye Muhsin Ertuğrul Sahnesi', 'Şişli', public.today_tr() + 3, '20:30', 300,
   'Shakespeare''in ölümsüz eseri modern bir yorumla sahnede.', array['dram','shakespeare','klasik'], 41.0451, 28.9879, null, true, true, null),
  ('Doğaçlama Tiyatro Gecesi', 'TIYATRO', 'Kadıköy Boa Sahne', 'Kadıköy', public.today_tr() + 8, '21:00', 200,
   'Seyircinin önerileriyle anında kurulan sahneler.', array['komedi','doğaçlama'], 40.9900, 29.0290, null, true, false, null),
  ('Derbi: Fenerbahçe - Galatasaray', 'SPOR', 'Ülker Stadyumu', 'Kadıköy', public.today_tr() + 10, '20:00', 1500,
   'Süper Lig''in en büyük maçı.', array['futbol','derbi','süperlig'], 40.9877, 29.0369, null, false, true, null),
  ('Sabah Koşusu: Sahil Parkuru', 'SPOR', 'Caddebostan Sahil', 'Kadıköy', public.today_tr() + 4, '08:00', 0,
   '10 km tempolu grup koşusu, her seviyeye açık.', array['koşu','ücretsiz','açıkhava'], 40.9640, 29.0637, null, false, false, null),
  ('Basketbol: Anadolu Efes - Real Madrid', 'SPOR', 'Basketbol Gelişim Merkezi', 'Ataşehir', public.today_tr() + 15, '20:45', 750,
   'EuroLeague heyecanı.', array['basketbol','euroleague'], 40.9925, 29.1244, null, true, true, null),
  ('Çağdaş Sanat Sergisi: Işık ve Gölge', 'SERGI', 'İstanbul Modern', 'Beyoğlu', public.today_tr() + 1, '10:00', 250,
   'Işığın sanattaki dönüşümünü konu alan karma sergi.', array['resim','müze'], 41.0266, 28.9837, null, true, true, null),
  ('Fotoğraf Sergisi: Eski İstanbul', 'SERGI', 'Pera Müzesi', 'Beyoğlu', public.today_tr() + 6, '11:00', 0,
   '1950-1970 arası İstanbul sokaklarından siyah beyaz kareler.', array['fotoğraf','müze','ücretsiz'], 41.0318, 28.9750, null, false, true, null),
  ('Kış Müzik Festivali', 'FESTIVAL', 'KüçükÇiftlik Park', 'Şişli', public.today_tr() + 20, '16:00', 900,
   'Gün boyu süren çok sahneli müzik festivali.', array['müzik','pop','canlımüzik'], 41.0430, 28.9925, null, true, true, null),
  ('Sokak Lezzetleri Festivali', 'FESTIVAL', 'Yenikapı Etkinlik Alanı', 'Fatih', public.today_tr() + 9, '12:00', 0,
   'Türkiye''nin dört bir yanından sokak lezzetleri.', array['yemek','ücretsiz','açıkhava'], 41.0040, 28.9500, null, false, true, null),
  ('Seramik Atölyesi: Çömlek Yapımı', 'ATOLYE', 'Kil Atölye', 'Beşiktaş', public.today_tr() + 3, '14:00', 650,
   'Çark başında ilk çömleğini yap. Malzemeler dahil.', array['elsanatı','seramik'], 41.0430, 29.0070, null, true, false, null),
  ('Kodlamaya Giriş Atölyesi', 'ATOLYE', 'Kadıköy Halk Kütüphanesi', 'Kadıköy', public.today_tr() + 7, '13:00', 0,
   'Hiç bilmeyenler için Python ile ilk adımlar.', array['teknoloji','eğitim','ücretsiz'], 40.9910, 29.0270, null, false, true, null),
  ('Kahve Demleme Atölyesi', 'ATOLYE', 'Kronotrop', 'Cihangir', public.today_tr() + 11, '11:00', 400,
   'V60, Chemex ve French press ile demleme teknikleri.', array['yemek','kahve','tadım'], 41.0315, 28.9830, null, false, false, null),
  ('Stand-up: Yeni Yüzler Gecesi', 'STANDUP', 'BKM Mutfak', 'Beşiktaş', public.today_tr() + 2, '21:00', 250,
   'Yeni komedyenlerin sahne aldığı açık mikrofon gecesi.', array['komedi','açıkmikrofon'], 41.0422, 29.0080, null, true, false, 18),
  ('Stand-up: Cem Yılmaz', 'STANDUP', 'Volkswagen Arena', 'Sarıyer', public.today_tr() + 18, '20:30', 1200,
   'Yeni gösterisiyle Cem Yılmaz sahnede.', array['komedi','gösteri'], 41.1090, 29.0110, null, false, true, null),
  ('Rock Gecesi: Duman', 'KONSER', 'Zorlu PSM', 'Beşiktaş', public.today_tr() + 14, '21:00', 850,
   'Duman yeni albüm turnesiyle İstanbul''da.', array['rock','canlımüzik'], 41.0670, 29.0170, null, true, true, 18),
  -- Geçmiş etkinlikler
  ('Caz Festivali Kapanış Konseri', 'KONSER', 'Harbiye Açıkhava', 'Şişli', public.today_tr() - 3, '21:00', 500,
   'Festivalin kapanış konseri.', array['caz','müzik'], 41.0440, 28.9900, null, false, true, null),
  ('Resim Atölyesi: Suluboya', 'ATOLYE', 'Moda Sanat Evi', 'Kadıköy', public.today_tr() - 7, '15:00', 350,
   'Başlangıç seviyesi suluboya.', array['elsanatı','resim'], 40.9850, 29.0250, null, true, false, null);
