# Gidelim Backend (Supabase)

Backend olarak **Supabase** kullanılıyor. Giriş (e-posta + Google), Postgres veritabanı, dosya depolama ve sunucu fonksiyonları tek yerden geliyor; ayrıca sunucu kurmamız gerekmiyor. Ücretsiz plan bitirme projesine yetiyor.

| Konu | Karar |
|---|---|
| Servis | Supabase (Postgres + Auth + Storage + Edge Functions) |
| Sunucu ülkesi | **Almanya – Frankfurt (eu-central-1)**. Yurt dışında olduğu için KVKK metnindeki "yurt dışına aktarım" cümlesi **kalır**. |
| Oturum anahtarı (token) | Supabase JWT. Access token **1 saat** geçerli, refresh token ile otomatik yenilenir (supabase-kt bunu kendisi yapar). İstekte `Authorization: Bearer <token>` başlığıyla gider. |
| Hesap silme | Tüm veriler **hemen** silinir (cascade). Ücretsiz planda otomatik yedek yok; ücretli plana geçilirse yedeklerden en geç 7 gün içinde düşer. |
| Bildirimler | Uygulama içi bildirimler `notifications` tablosunda; telefona push için Firebase Cloud Messaging (`push` fonksiyonu). |

## Klasör yapısı

```
backend/
  supabase/
    migrations/
      20261202000001_schema.sql         tablolar, tipler, RLS güvenlik kuralları
      20261202000002_api.sql            tetikleyiciler, view'lar, API fonksiyonları (RPC)
      20261202000003_storage.sql        avatars / event-images depoları
      20261202000004_notifications.sql  bildirim tetikleyicileri
      20261202000005_cron.sql           her gün "Katıldın mı?" bildirimi (pg_cron)
      20261208000001_v2_filters_subinterests_group_delete.sql
                                        interest_tags, student_discount/accessible, fiyat filtresi, öneri silme, yorum düzenleme
      20261216000001_v3_preferences_age_limit.sql
                                        profil tercihleri, events.age_limit, yaş filtresi, öneri sert filtreleri, v_training_interactions
      20261216000002_v3_hide_18plus_without_birth_year.sql
                                        birth_year boşken 18+ etkinliklerin gizlenmesi
    seed.sql                            20 örnek etkinlik (tarihler çalıştırılan güne göre)
    functions/
      delete-account/   hesabı + tüm verileri siler
      recommendations/  "Senin için" (Yankı'nın modeli yoksa SQL yedeği)
      assistant/        LLM asistan (Yankı'nın LLM'i yoksa anahtar kelime yedeği)
      push/             FCM push bildirimi
    config.toml
  events_template.csv   etkinlikleri toplu girmek için CSV şablonu
  tests/                SQL testleri (62 test, Docker gerekmez)
docs/
  KUBRA_MOBIL_ENTEGRASYON.md   her ekranın hangi çağrıyı yapacağı + Kotlin örnekleri
  YANKI_MODEL.md               öneri modeli ve asistanın giriş/çıkışı, verinin nereden alınacağı
  KVKK_NOTLARI.md              KVKK metnindeki boşluklar için backend cevapları
web/davet/index.html           WhatsApp'ta tıklanabilir davet sayfası (GitHub Pages)
```

## Kurulum (bir kez, ~15 dk) – en kolay yol: sadece tarayıcı

1. https://supabase.com → **New project**. Ad: `gidelim`, Region: **Central EU (Frankfurt)**. Veritabanı şifresini bir yere kaydet.
2. **SQL Editor → New query**. `supabase/migrations/` içindeki dosyaları **sırayla** (0001 → 0005) yapıştırıp **Run**. Sonra `supabase/seed.sql`'i çalıştır (örnek etkinlikler).
3. **Authentication → Sign In / Providers → Email**: geliştirme süresince **Confirm email** kapalı olsun (yoksa kayıttan sonra e-posta onayı ister).
4. **Edge Functions**: Dashboard'daki **Deploy a new function → Via Editor** ile her klasördeki `index.ts`'yi aynı adla yapıştır (`_shared/util.ts` içeriğini dosyanın başına koyman gerekir) **ya da** CLI ile (önerilen, aşağıda).
5. **Project Settings → API**: `Project URL` ve `anon / publishable key`'i Kübra'ya ver. (Bu anahtar uygulamaya gömülebilir; güvenlik RLS kurallarıyla sağlanıyor. `service_role` anahtarını **asla** uygulamaya koyma.)

### CLI ile (migration + fonksiyon yükleme)

```powershell
cd backend
npx supabase login
npx supabase link --project-ref <proje-ref>      # URL'deki https://<proje-ref>.supabase.co
npx supabase db push --remote                    # migrations klasörünü yükler
npx supabase functions deploy delete-account recommendations assistant
npx supabase functions deploy push --no-verify-jwt
```

Seed için SQL Editor'de `seed.sql`'i çalıştırmak yeterli.

## Etkinlik girme (ekip)

- Tek tek: **Table Editor → events → Insert row**. `tags` alanına `{caz,canlımüzik}` biçiminde yaz (`#` koyma, koysan da otomatik silinir).
- Toplu: `events_template.csv`'yi Excel/Sheets'te doldur → **Table Editor → events → Insert → Import data from CSV**. `id` ve `created_at` sütunlarını boş bırak.
- Görsel: **Storage → event-images**'e yükle, dosyanın **public URL**'ini `image_url`'e yapıştır.
- Kategori sadece: `KONSER, TIYATRO, SPOR, SERGI, FESTIVAL, ATOLYE, STANDUP`.
- Alt tür etiketleri (küçük harf, boşluksuz, `#` olmadan):
  - `KONSER`: `rock, pop, rap, caz, elektronik, klasik, türkmüziği, alternatif`
  - `TIYATRO`: `dram, komedi, müzikal, çocuk, opera`
  - `SPOR`: `futbol, basketbol, voleybol, tenis, koşu, espor`
  - `SERGI`: `resim, fotoğraf, heykel, dijitalsanat, müze`
  - `FESTIVAL`: `müzik, yemek, film, kültürsanat`
  - `ATOLYE`: `elsanatı, yemek, fotoğraf, teknoloji, dans`
  - `STANDUP`: alt türü yok
- `student_discount` ve `accessible`: `true` / `false`.
- `age_limit`: en düşük yaş (`smallint`, boş/`null` = sınır yok, `>= 0`).

## Kullanıcı tercihleri, yaş filtresi ve öneri / asistan profil nesnesi

- **`profiles` tercih sütunları** (kullanıcı yalnızca kendi satırını güncelleyebilir):
  - `budget_min`, `budget_max` (`int null`, `>= 0`, ikisi doluysa `budget_min <= budget_max`)
  - `disliked_categories` (`event_category[]`, varsayılan `'{}'`)
  - `free_time` (`text[]`, yalnızca `'WEEKDAY_DAY'`, `'WEEKDAY_EVENING'`, `'WEEKEND_DAY'`, `'WEEKEND_EVENING'`)
  - `birth_year` (`smallint null`, `1900` ile içinde bulunulan yıl arasında; yaş hesabı `user_age(birth_year) = extract(year from today_tr()) - birth_year`)
  - `is_student` (`boolean`, varsayılan `false`)
  - `prefers_accessible` (`boolean`, varsayılan `false`; yalnızca "erişilebilir mekânları öne çıkar" tercihi)
- **Yaş filtresi (`search_events`):** Giriş yapmış kullanıcının `birth_year` değeri doluysa `age_limit > yaş` olan etkinlikler otomatik elenir; `birth_year` boşsa (veya giriş yapmamış çağrıda) `18+` (`age_limit >= 18`) etkinlikler sunucu tarafında gizlenir.
- **Sert filtreler (`recommend_events`, `recommendations`, `assistant`):** Aday etkinlikler `disliked_categories` dışından, `budget_max` doluysa `price <= budget_max` ve yaş kuralıyla (`age_limit is null or age_limit <= coalesce(age, 17)`) süzülür.
- **`recommendations` ve `assistant` isteklerindeki `profile` nesnesi:**

```json
"profile": {
  "interests": ["KONSER", "TIYATRO"],
  "interest_tags": ["rock", "dram"],
  "disliked_categories": ["SPOR"],
  "budget_min": 0,
  "budget_max": 500,
  "free_time": ["WEEKDAY_EVENING", "WEEKEND_DAY"],
  "age": 22,
  "is_student": true,
  "prefers_accessible": false
}
```

## Google ile giriş (Tuğra + Kübra)

1. Google Cloud Console'da proje aç → **OAuth consent screen**.
2. **Credentials → OAuth client ID**:
   - *Web application* tipinde bir tane (Client ID + Secret) → Supabase **Authentication → Providers → Google**'a yapıştır.
   - *Android* tipinde bir tane: paket adı + Kübra'nın vereceği **SHA-1** parmak izi (`./gradlew signingReport`).
3. Uygulama Credential Manager ile Google ID token alır, Supabase'e verir (ayrıntı: Kübra'nın dokümanı). Kullanıcı adı Google hesabında olmadığı için e-postadan otomatik üretilir (örn. `mehmet.k`), kullanıcı profilden değiştirebilir.

## Bildirimler (adım 6)

- Uygulama içi bildirimler zaten çalışıyor: arkadaşlık isteği / kabul, gruba etkinlik önerisi tetikleyicilerle `notifications` tablosuna düşer; "Katıldın mı?" her gün 10:00'da (`0005_cron.sql`) eklenir.
- Telefona push için:
  1. Firebase Console'da projeye Android uygulamasını ekle (Kübra `google-services.json`'ı alır).
  2. **Project settings → Service accounts → Generate new private key** → JSON.
  3. `npx supabase secrets set FIREBASE_SERVICE_ACCOUNT="$(Get-Content servis-hesabi.json -Raw)" PUSH_WEBHOOK_SECRET=<uzun-rastgele-metin>`
  4. Dashboard **Database → Webhooks → Create**: tablo `notifications`, olay `INSERT`, tip **Supabase Edge Functions** → `push`, HTTP header `x-webhook-secret: <aynı metin>`.

## Davet bağlantısı

Her kullanıcının sabit bir `invite_code`'u var (`profiles` tablosunda). Bağlantı: `https://kintpon.github.io/bitirme-projesi-Gidelim/davet/?kod=<invite_code>`. QR kod da aynı bağlantıyı içerir. Web adresi için GitHub repo **Settings → Pages → Source: GitHub Actions** seç (`.github/workflows/pages.yml` dosyası `web/` klasörünü otomatik yayınlar). Uygulama açılınca `accept_invite(kod)` çağrılır ve iki kişi doğrudan arkadaş olur.

## Testler

Supabase'i taklit eden gerçek bir Postgres (PGlite) içinde migration'ları ve seed'i yükleyip API'yi ve güvenlik kurallarını dener:

```powershell
cd backend/tests
npm install
npm test
```

Veritabanı değişikliği yapınca: yeni bir `migrations/2026..._aciklama.sql` dosyası ekle (eskileri değiştirme), testi çalıştır, `npx supabase db push --remote`.

## Yapılmayı bekleyenler (ekip kararı / hesap gerektiren)

- [ ] Supabase projesini açıp URL + anon key'i Kübra'ya vermek (yukarıdaki kurulum)
- [ ] Gerçek etkinliklerin girilmesi (ekip)
- [ ] Google Cloud OAuth istemcileri (Kübra'nın SHA-1'i ile)
- [ ] Firebase projesi + push secret'ları
- [ ] Davet web adresi (GitHub Pages) ve uygulama paket adı
- [ ] Yankı: `RECOMMENDER_URL` ve `LLM_URL` (ya da fonksiyonların içine doğrudan) – bkz. `docs/YANKI_MODEL.md`
