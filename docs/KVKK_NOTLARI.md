# KVKK Aydınlatma Metni – Backend ve Ekip Boşlukları

Kübra'nın hazırladığı aydınlatma metnindeki (`claude/kvkk-aydinlatma-metni.md`, `kübra` branch'inde) köşeli parantezli boşluklar için **Tuğra'nın (backend) doldurması gereken kısımlar aşağıda hazırdır.** Ekip ve Yankı kısımları netleşince metne tek seferde işlenebilir.

---

## Tuğra'nın doldurduğu alanlar (hazır)

| Konu | Karar / Metne yazılacak bilgi |
|---|---|
| **Altyapı / Hizmet sağlayıcı** | **Supabase Inc.** (veritabanı, kimlik doğrulama ve dosya depolama). Push bildirimleri ve Google ile giriş için **Google LLC** (Firebase Cloud Messaging & Google Sign-In). |
| **Sunucunun bulunduğu ülke** | **Almanya – Frankfurt (AWS eu-central-1 / Avrupa Birliği)**. |
| **Yurt dışına aktarım cümlesi** | Sunucu Türkiye dışında (Almanya/AB) olduğu için **yurt dışına aktarım cümlesi metinde KALIR**. |
| **Kimlik doğrulama / oturum** | JWT tabanlı oturum anahtarı (access token **1 saat**, refresh token ile güvenli yenileme). Parolalar açık metin tutulmaz, bcrypt ile özetlenerek saklanır. |
| **Hesap silinince saklama süresi** | Kullanıcı "Hesabımı Sil" dediğinde kimlik kaydı, profil, fotoğraf, Gidiyorum, Katıldın mı?, yorumlar, arkadaşlıklar, engelleme listesi, grup üyelikleri, bekleyen grup davetleri, etkileşim kayıtları ve bildirimler **derhal (anında)** silinir (`ON DELETE CASCADE` + Storage silme). Supabase ücretsiz planda otomatik yedek tutulmadığından yedek kopyası kalmaz; ücretli plana geçilmesi hâlinde otomatik veritabanı yedeklerinden **en geç 7 gün** içinde kalıcı olarak silinir. |
| **Konum verisi** | Kullanıcının anlık konumu **veritabanına kaydedilmez**; yalnızca yakındaki etkinlikleri filtrelemek için sorgu anında kullanılır ve saklanmaz. |
| **Doğum tarihi ve kullanıcı tercihleri** | **Doğum tarihi** kayıtta sorulur (13 yaş altı kullanıcı kabul edilmez); yalnızca yaşa bağlı etkinlik sınırlarının (ör. 18+) doğru uygulanması ve yaşa uygun etkinlik önerileri üretilmesi amacıyla işlenir. Öneri ve asistan servislerine tam doğum tarihi gönderilmez; veri minimizasyonu gereği yalnızca sunucuda hesaplanan **yaş** bilgisi kullanılır. Kullanıcının isteğe bağlı olarak beyan ettiği **bütçe aralığı**, **sevilmeyen kategoriler**, **boş zaman tercihleri** (`WEEKDAY_DAY`, `WEEKDAY_EVENING`, `WEEKEND_DAY`, `WEEKEND_EVENING`), öğrenci indirimi tercihi ve **erişilebilir mekân tercihi** (`prefers_accessible`) yalnızca etkinlik listeleme ve kişiselleştirilmiş öneri amacıyla saklanır. Erişilebilirlik seçeneği herhangi bir sağlık bilgisi veya özel nitelikli kişisel veri değildir; yalnızca kullanıcının erişilebilir mekânlardaki etkinlikleri öne çıkarma tercihini ifade eder. Hesap silindiğinde tamamı anında silinir. |
| **Engelleme listesi** | Kullanıcının başka kullanıcıları engellemek için oluşturduğu **engelleme listesi** (`blocks`), istenmeyen arkadaşlık isteklerini, grup davetlerini ve arama görünürlüğünü önlemek amacıyla işlenir; yalnızca engelleyen kullanıcı tarafından görülür ve hesap silindiğinde derhal silinir. |
| **Etkileşim verileri** | Etkinlik görüntüleme, tıklama ve Gidiyorum kayıtları yalnızca kişiselleştirilmiş etkinlik önerisi üretmek amacıyla saklanır; hesap silindiğinde tamamı silinir. |

---

## Hâlâ bekleyen boşluklar

| Konu | Kimde | Durum |
|---|---|---|
| **Veri sorumlusu** (ekip üyelerinin tam adları ve iletişim e-postası) | Ekip | Bekliyor (örn. `gidelim.destek@...`) |
| **Harici LLM hizmeti** (kullanılacaksa sağlayıcı adı ve ülkesi, örn. Google Gemini / OpenAI – ABD) | Yankı | Bekliyor |
| **Web adresi** (davet bağlantıları ve gerekirse gizlilik sayfası) | Ekip | Öneri: GitHub Pages (`https://<org>.github.io/gidelim/...`) |
| **Hukuki kontrol** (metnin son hâlini danışman hocaya göstermek) | Ekip | Boşluklar dolunca |
