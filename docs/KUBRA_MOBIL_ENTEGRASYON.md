# Kübra – Mobil uygulamayı Supabase'e bağlama

Backend hazır. Ekranlar değişmeyecek; sadece `data/` klasöründeki Repository dosyalarının içi sahte veriden aşağıdaki çağrılara dönecek. Her çağrı veritabanında test edildi (`backend/tests`, 54 test).

> Tuğra'dan alınacaklar: **Project URL** ve **anon (publishable) key**. Bunları `local.properties` → `BuildConfig` üzerinden ver, repoya koyma.

## 1. Kurulum

```kotlin
// app/build.gradle.kts
plugins { kotlin("plugin.serialization") version "<kotlin sürümü>" }

dependencies {
    implementation(platform("io.github.jan-tennert.supabase:bom:3.2.2")) // güncelini kontrol et
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")
    implementation("io.github.jan-tennert.supabase:functions-kt")
    implementation("io.ktor:ktor-client-android:3.1.3")
    implementation("io.coil-kt.coil3:coil-compose:3.1.0")          // etkinlik fotoğrafları
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.1.0")
}
```

```kotlin
// data/remote/Supabase.kt
val supabase = createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY) {
    install(Auth)        // oturumu telefonda saklar, token'ı otomatik yeniler
    install(Postgrest)
    install(Storage)
    install(Functions)
}
```

## 2. Veri modelleri (JSON alan adları)

Tarih `yyyy-MM-dd`, saat `HH:mm` **metin** olarak gelir; fiyat tam sayı TL (0 = ücretsiz); etiketler `#` olmadan; kategori `KONSER, TIYATRO, SPOR, SERGI, FESTIVAL, ATOLYE, STANDUP`. Uygulamadaki modellerin alan adları farklıysa `@SerialName` kullan.

```kotlin
@Serializable data class EventDto(
    val id: Long,
    val name: String,              // ad
    val category: String,          // kategori (enum adıyla birebir)
    val venue: String,             // mekan
    val district: String,          // semt
    val date: String,              // "2026-12-05"
    val time: String,              // "21:30"
    val price: Int,
    val description: String,
    val tags: List<String>,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("rating_avg") val ratingAvg: Double = 0.0,
    @SerialName("rating_count") val ratingCount: Int = 0,
    @SerialName("going_count") val goingCount: Int = 0,
    @SerialName("distance_km") val distanceKm: Double? = null,   // sadece konum verilirse
    @SerialName("student_discount") val studentDiscount: Boolean = false,
    val accessible: Boolean = false,
)

@Serializable data class ProfileDto(
    val id: String,
    val name: String,
    val username: String,
    val bio: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val interests: List<String>,
    @SerialName("interest_tags") val interestTags: List<String> = emptyList(),
    @SerialName("invite_code") val inviteCode: String,
)
// E-posta: supabase.auth.currentUserOrNull()?.email   (profiles tablosunda tutulmuyor)

@Serializable data class ReviewDto(
    val id: Long, @SerialName("event_id") val eventId: Long, @SerialName("event_name") val eventName: String,
    @SerialName("user_id") val userId: String, val username: String, @SerialName("user_name") val userName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null, val rating: Int, val comment: String,
    @SerialName("created_at") val createdAt: String,
)

@Serializable data class UserSearchDto(
    val id: String, val name: String, val username: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val relation: String,                         // NONE | FRIEND | OUTGOING | INCOMING
    @SerialName("request_id") val requestId: Long? = null,
)
```

## 3. Ekran → çağrı tablosu

`rpc("ad", params)` = `supabase.postgrest.rpc("ad", buildJsonObject { ... })`. View'lar normal tablo gibi okunur: `supabase.from("v_events").select { filter { ... } }`.

### Hesap (AuthRepository)

| İşlem | Çağrı |
|---|---|
| Kullanıcı adı boşta mı? | `rpc("is_username_available", {p_username})` → `Boolean` |
| Kayıt | `supabase.auth.signUpWith(Email) { email = e; password = p; data = buildJsonObject { put("name", ad); put("username", kAdi) } }` – profil otomatik oluşur |
| Giriş | `supabase.auth.signInWith(Email) { email = e; password = p }` |
| Google ile giriş | Credential Manager'dan Google ID token al → `supabase.auth.signInWith(IDToken) { idToken = token; provider = Google }` |
| Oturum var mı? (açılış) | `supabase.auth.sessionStatus` (Flow) ya da `supabase.auth.currentUserOrNull()` |
| Çıkış | `supabase.auth.signOut()` |
| Hesabı sil | `supabase.functions.invoke("delete-account")` → ardından `supabase.auth.signOut()` ve yerel verileri temizle |

### Profil / ilgi alanları (ProfileRepository)

| İşlem | Çağrı |
|---|---|
| Getir | `from("profiles").select { filter { eq("id", uid) } }.decodeSingle<ProfileDto>()` |
| Güncelle (ad, kullanıcı adı, hakkımda) | `from("profiles").update({ set("name", ad); set("username", k); set("bio", b) }) { filter { eq("id", uid) } }` |
| İlgi alanları ve alt türler kaydet | `from("profiles").update({ set("interests", listOf("KONSER","SPOR")); set("interest_tags", listOf("rock","basketbol")) }) { filter { eq("id", uid) } }` |
| Fotoğraf yükle (512×512 JPEG) | `storage.from("avatars").upload("$uid/avatar.jpg", bytes) { upsert = true }` → `val url = storage.from("avatars").publicUrl("$uid/avatar.jpg") + "?v=" + System.currentTimeMillis()` → `update({ set("avatar_url", url) })` |
| Gideceklerim | `from("v_my_going").select().decodeList<EventDto>()` |
| Katıldıklarım | `from("v_my_attended").select().decodeList<EventDto>()` |
| Yorumlarım | `from("v_reviews").select { filter { eq("user_id", uid) }; order("created_at", Order.DESCENDING) }` |

### Etkinlikler (EventRepository)

| İşlem | Çağrı |
|---|---|
| Liste + filtre + arama + sayfa | `rpc("search_events", {...})` → `List<EventDto>` (parametreler aşağıda) |
| Tek etkinlik | `from("v_events").select { filter { eq("id", id) } }.decodeSingle<EventDto>()` |
| Geçmiş etkinliklerde arama | `search_events` + `p_past = true` |
| Id listesiyle (Senin için / asistan) | `from("v_events").select { filter { isIn("id", ids) } }` → **sırayı `ids`'e göre yeniden diz** |

`search_events` parametreleri (hepsi isteğe bağlı, null olanları hiç gönderme):

| Parametre | Tip | Not |
|---|---|---|
| `p_query` | String | `"#caz"` → sadece etiketlerde arar; diğer metin ad/mekan/semt/açıklama/etikette. Türkçe karakter duyarsız |
| `p_categories` | List<String> | `["KONSER","SPOR"]` |
| `p_date_from`, `p_date_to` | String | `"2026-12-05"` |
| `p_free_only` | Boolean | ücretsizler |
| `p_min_price`, `p_max_price` | Int | fiyat aralığı (TL); sınır yoksa gönderme |
| `p_student_discount` | Boolean | sadece öğrenci indirimi olanlar |
| `p_accessible` | Boolean | sadece engelli erişimine uygun olanlar |
| `p_lat`, `p_lng`, `p_radius_km` | Double | konum + km; `distance_km` alanı dolu gelir |
| `p_past` | Boolean | geçmiş etkinlikler (yeniden eskiye) |
| `p_limit`, `p_offset` | Int | varsayılan 20 / 0; en fazla 100 |

```kotlin
suspend fun search(f: Filter, page: Int): List<EventDto> =
    supabase.postgrest.rpc("search_events", buildJsonObject {
        f.query?.let { put("p_query", it) }
        if (f.categories.isNotEmpty()) putJsonArray("p_categories") { f.categories.forEach { add(it.name) } }
        f.from?.let { put("p_date_from", it) }
        f.to?.let { put("p_date_to", it) }
        if (f.freeOnly) put("p_free_only", true)
        f.location?.let { put("p_lat", it.lat); put("p_lng", it.lng); f.radiusKm?.let { r -> put("p_radius_km", r) } }
        put("p_limit", 20); put("p_offset", page * 20)
    }).decodeList<EventDto>()
```

### Etkileşim kaydı (Yankı'nın eğitim verisi) – **mümkün olan en erken bağla**

| Ne zaman | Çağrı |
|---|---|
| Etkinlik kartı ekranda göründü | `from("interactions").insert(buildJsonObject { put("event_id", id); put("action", "VIEW") })` |
| Etkinlik detayı açıldı | aynı, `"CLICK"` |
| Gidiyorum | **Gönderme** – `going`'e ekleyince otomatik `GOING` / kaldırınca `UNGOING` yazılır |

İpucu: VIEW'ları kısa bir listede biriktirip tek `insert(liste)` ile göndermek yeterli; hata olursa sessizce yut, kullanıcıyı etkilemesin.

### Gidiyorum / Katıldın mı? / Yorumlar

| İşlem | Çağrı |
|---|---|
| Gidiyorum ekle | `from("going").insert(buildJsonObject { put("event_id", id) })` |
| Gidiyorum kaldır | `from("going").delete { filter { eq("event_id", id); eq("user_id", uid) } }` |
| Gidiyorum listem (id) | `from("going").select(Columns.list("event_id")) { filter { eq("user_id", uid) } }` |
| Bekleyen "Katıldın mı?" kartları | `rpc("pending_attendance")` → `List<EventDto>` |
| Cevap (+ puan + yorum) | `rpc("answer_attendance", {p_event_id, p_attended, p_rating?, p_comment?})` – katılmadıysa puan gönderme |
| Etkinliğin yorumları | `from("v_reviews").select { filter { eq("event_id", id) }; order("created_at", Order.DESCENDING) }` |
| Yorum düzenle / sil | `from("reviews").update({ set("rating", r); set("comment", c) }) { filter { eq("event_id", id); eq("user_id", uid) } }` / `delete` |
| Ortalama puan | `EventDto.ratingAvg` / `ratingCount` |

### Arkadaşlar (FriendRepository)

| İşlem | Çağrı |
|---|---|
| Kullanıcı ara | `rpc("search_users", {p_query})` → `List<UserSearchDto>` (`@` başta olabilir) |
| İstek gönder | `rpc("send_friend_request", {p_user_id})` → `"SENT" / "ACCEPTED" / "ALREADY_SENT" / "ALREADY_FRIENDS"` |
| Bekleyen istekler | `from("v_friend_requests").select()` → `request_id, direction (INCOMING/OUTGOING), user_id, name, username, avatar_url` |
| Kabul / reddet | `rpc("respond_friend_request", {p_request_id, p_accept})` |
| İptal | `rpc("cancel_friend_request", {p_request_id})` |
| Arkadaşlarım | `from("v_my_friends").select()` → `id, name, username, avatar_url, bio, since` |
| Arkadaşlıktan çıkar | `rpc("remove_friend", {p_user_id})` |
| Davet bağlantısı / QR | `https://<web-adresi>/davet/?kod=${profile.inviteCode}` |
| Davetle ekle (link/QR açıldığında) | `rpc("accept_invite", {p_code})` → arkadaş olunan kullanıcının id'si |

Davet linkinin uygulamayı açması için `web/davet/index.html` hazır: `PACKAGE_NAME`'i düzelt ve Manifest'e ekle:

```xml
<intent-filter>
    <action android:name="android.intent.action.VIEW" />
    <category android:name="android.intent.category.DEFAULT" />
    <category android:name="android.intent.category.BROWSABLE" />
    <data android:scheme="gidelim" android:host="davet" />
</intent-filter>
```

### Gruplar (GroupRepository)

| İşlem | Çağrı |
|---|---|
| Gruplarım | `from("v_my_groups").select()` → `id, name, admin_id, is_admin, member_count, created_at` |
| Oluştur | `rpc("create_group", {p_name, p_member_ids: [uuid...]})` → grup id |
| Üyeler | `from("v_group_members").select { filter { eq("group_id", gid) } }` → `user_id, name, username, avatar_url, is_admin` |
| Üye ekle / çıkar (yönetici) | `rpc("add_group_member", {p_group_id, p_user_id})` / `rpc("remove_group_member", ...)` |
| Sil (yönetici) | `rpc("delete_group", {p_group_id})` |
| Ayrıl | `rpc("leave_group", {p_group_id})` – yönetici ayrılırsa yönetim en eski üyeye geçer |
| Etkinlik öner | `rpc("suggest_event_to_group", {p_group_id, p_event_id})` |
| Öneriyi sil (öneren / yönetici) | `rpc("delete_group_suggestion", {p_suggestion_id})` |
| Öneriler + oylar | `from("v_group_suggestions").select { filter { eq("group_id", gid) } }` → `event_name, event_date, event_time, yes_count, no_count, my_vote (true/false/null)` |
| Kim ne oy verdi? | `from("group_votes").select { filter { eq("suggestion_id", sid) } }` → `user_id, going` (`GroupPlan.going` / `notGoing` için) |
| Varım / Yokum | `rpc("vote_group_suggestion", {p_suggestion_id, p_going})` |

> **Android modelleriyle 3 küçük not:** (1) `User`/`Friend`/`Group.adminId` ID'leri sahte veride `Int`, Supabase'te **UUID (`String`)**'dir. (2) `suggest_event_to_group` sonrası önereni otomatik "Varım" yapmak için arkasından `vote_group_suggestion(id, true)` çağırabilirsin. (3) `KvkkText.kt` madde 4'e göre konum telefonda kalacaksa `search_events`'te `p_lat`/`p_lng` göndermeyebilirsin.

### "Senin için" ve Asistan

```kotlin
@Serializable data class RecResponse(@SerialName("event_ids") val eventIds: List<Long>, val source: String)
val rec = supabase.functions.invoke("recommendations", body = buildJsonObject { put("limit", 10) }).body<RecResponse>()
// sonra v_events'ten isIn("id", rec.eventIds) ile çek, sırayı koru

@Serializable data class AssistantResponse(val reply: String, @SerialName("event_ids") val eventIds: List<Long>, val source: String)
val ans = supabase.functions.invoke("assistant", body = buildJsonObject { put("message", text) }).body<AssistantResponse>()
```

Yankı'nın modeli henüz yokken de çalışır (yedek önerici / anahtar kelime). Model gelince **mobilde hiçbir şey değişmez**. LLM cevabı birkaç saniye sürebilir → "yazıyor…" göstergesi ekle.

### Bildirimler

| İşlem | Çağrı |
|---|---|
| Liste | `from("notifications").select { order("created_at", Order.DESCENDING) }` → `id, type, title, body, data, read_at` |
| Okundu | `from("notifications").update({ set("read_at", Clock.System.now().toString()) }) { filter { eq("id", id) } }` |
| FCM token kaydet (girişte + `onNewToken`) | `rpc("register_device_token", {p_token})` |

`type`: `ATTENDANCE_CHECK` (data.event_id) → Katıldın mı? kartı, `FRIEND_REQUEST` (data.request_id) → istekler, `FRIEND_ACCEPTED` (data.user_id), `GROUP_SUGGESTION` (data.group_id, data.event_id).

## 4. Hatalar

Supabase hataları `RestException` (Postgrest) / `AuthRestException` olarak gelir; `e.message` içinde aşağıdaki kodlar geçer:

| Kod / mesaj | Ne zaman | Kullanıcıya |
|---|---|---|
| `NOT_AUTHENTICATED` | oturum yok | giriş ekranına dön |
| `duplicate key ... profiles_username_key` | kullanıcı adı alınmış | "Bu kullanıcı adı alınmış" |
| `user_already_exists` (auth) | e-posta kayıtlı | "Bu e-posta ile hesap var" |
| `invalid_credentials` (auth) | yanlış şifre | "E-posta ya da şifre hatalı" |
| `violates check constraint` | hakkımda > 150, kullanıcı adı biçimi, puan 1–5 | form hatası |
| `row-level security` | kurala aykırı (örn. geçmiş etkinliğe Gidiyorum, katılmadan yorum) | genel hata |
| `NOT_FRIEND`, `NOT_GROUP_ADMIN`, `NOT_GROUP_MEMBER`, `NOT_ALLOWED`, `SUGGESTION_NOT_FOUND` | grup kuralları | ilgili mesaj |
| `REQUEST_NOT_FOUND`, `INVITE_NOT_FOUND`, `CANNOT_ADD_SELF`, `USER_NOT_FOUND` | arkadaşlık | ilgili mesaj |
| `HttpRequestException` / zaman aşımı | internet yok | "Bağlantı yok, tekrar dene" ekranı |

## 5. Kontrol listesi

- [ ] Supabase istemcisi + BuildConfig anahtarları
- [ ] Hesap: kayıt / giriş / çıkış / sil
- [ ] Etkinlik listesi + filtre + detay (Coil ile `imageUrl`, null ise mevcut kategori görseli)
- [ ] Etkileşim kaydı (VIEW / CLICK)
- [ ] İlgi alanları, profil, fotoğraf
- [ ] Gidiyorum, Katıldın mı?, yorumlar
- [ ] Arkadaşlar, davet linki/QR, gruplar
- [ ] Yükleniyor + "Bağlantı yok, tekrar dene" ekranları
- [ ] Senin için + Asistan (functions)
- [ ] Google ile giriş (SHA-1'i Tuğra'ya ver)
- [ ] FCM: `google-services.json`, token kaydı, bildirime tıklayınca ilgili ekran
- [ ] Repository testlerini Supabase'e karşı güncelle (sahte veri testleri kalabilir)
