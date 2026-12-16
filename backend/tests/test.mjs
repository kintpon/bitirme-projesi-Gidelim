// Gidelim backend SQL testleri.
// Supabase'i taklit eden küçük bir ortamda (PGlite = tarayıcı/Node içinde gerçek Postgres)
// migration dosyalarını ve seed'i yükler, sonra API fonksiyonlarını ve RLS kurallarını dener.
// Çalıştırma:  cd backend/tests && npm install && npm test
import { PGlite } from "@electric-sql/pglite";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import assert from "node:assert/strict";

const here = dirname(fileURLToPath(import.meta.url));
const sb = join(here, "..", "supabase");
const read = (p) => readFileSync(join(sb, p), "utf8");

const db = new PGlite();

// ---- Supabase taklidi: roller, auth şeması, varsayılan yetkiler ----
await db.exec(`
  create role anon nologin;
  create role authenticated nologin;
  create role service_role nologin bypassrls;
  create schema auth;
  create table auth.users (id uuid primary key default gen_random_uuid(), email text, raw_user_meta_data jsonb);
  create function auth.uid() returns uuid language sql stable as
    $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
  grant usage on schema auth to anon, authenticated, service_role;
  grant execute on function auth.uid() to anon, authenticated, service_role;
  grant usage on schema public to anon, authenticated, service_role;
  alter default privileges in schema public grant all on tables to anon, authenticated, service_role;
  alter default privileges in schema public grant all on sequences to anon, authenticated, service_role;
  alter default privileges in schema public grant all on functions to anon, authenticated, service_role;
`);

for (const f of [
  "migrations/20261202000001_schema.sql",
  "migrations/20261202000002_api.sql",
  "migrations/20261202000004_notifications.sql",
  "migrations/20261208000001_v2_filters_subinterests_group_delete.sql",
  "migrations/20261216000001_v3_preferences_age_limit.sql",
  "migrations/20261216000002_v3_hide_18plus_without_birth_year.sql",
  "migrations/20261216000003_v4_birth_date.sql",
  "migrations/20261216000004_v4_notification_enum.sql",
  "migrations/20261216000005_v4_group_invites.sql",
  "migrations/20261216000006_v4_blocks.sql",
  "migrations/20261216000007_v4_notifications_tab.sql",
  "migrations/20261216000008_v4_create_group_skip_invalid.sql",
  "seed.sql",
]) {
  try {
    await db.exec(read(f));
  } catch (e) {
    console.error(`HATA (${f}): ${e.message}${e.position ? " @" + e.position : ""}`);
    process.exit(1);
  }
  console.log("yüklendi:", f);
}

// ---- Yardımcılar ----
let passed = 0;
async function test(name, fn) {
  try {
    await fn();
    passed++;
    console.log("  ✓", name);
  } catch (e) {
    console.error("  ✗", name, "\n   ", e.message);
    process.exitCode = 1;
  }
}
async function as(uid) {
  await db.exec(`reset role; select set_config('request.jwt.claim.sub', '${uid ?? ""}', false);`);
  await db.exec(uid ? "set role authenticated" : "set role anon");
}
async function asAdmin() {
  await db.exec("reset role; select set_config('request.jwt.claim.sub', '', false);");
}
const q = async (sql, params) => (await db.query(sql, params)).rows;
const one = async (sql, params) => (await q(sql, params))[0];
async function fails(sql, params, pattern) {
  await assert.rejects(db.query(sql, params), pattern);
}
async function newUser(email, meta = {}) {
  await asAdmin();
  return (await one("insert into auth.users (email, raw_user_meta_data) values ($1, $2) returning id", [email, meta])).id;
}

// ---- Kullanıcılar ----
const A = await newUser("ayse@example.com", { name: "Ayşe Yılmaz", username: "ayse" });
const B = await newUser("mehmet.k@gmail.com", { full_name: "Mehmet Kaya", avatar_url: "https://x/y.jpg" }); // Google
const C = await newUser("can@example.com", { name: "Can", username: "ayse" }); // alınmış kullanıcı adı
const D = await newUser("deniz@example.com", { name: "Deniz", username: "deniz" });

console.log("\nHesap / profil");
await test("kayıtta profil oluşur, kullanıcı adı korunur", async () => {
  await asAdmin();
  const p = await one("select * from profiles where id = $1", [A]);
  assert.equal(p.username, "ayse");
  assert.equal(p.name, "Ayşe Yılmaz");
});
await test("Google girişinde kullanıcı adı e-postadan üretilir, ad/fotoğraf alınır", async () => {
  const p = await one("select * from profiles where id = $1", [B]);
  assert.equal(p.username, "mehmet.k");
  assert.equal(p.name, "Mehmet Kaya");
  assert.equal(p.avatar_url, "https://x/y.jpg");
});
await test("alınmış kullanıcı adında benzersiz yedek ad verilir", async () => {
  const p = await one("select username from profiles where id = $1", [C]);
  assert.notEqual(p.username, "ayse");
  assert.match(p.username, /^[a-z0-9._]{3,20}$/);
});
await test("is_username_available (giriş yapmadan)", async () => {
  await as(null);
  assert.equal((await one("select is_username_available('ayse') v")).v, false);
  assert.equal((await one("select is_username_available('yeni_kisi') v")).v, true);
  assert.equal((await one("select is_username_available('AB') v")).v, false);
});
await test("giriş yapmayan profilleri göremez", async () => {
  await as(null);
  assert.equal((await q("select * from profiles")).length, 0);
});
await test("kendi profilini günceller, başkasınınkini güncelleyemez", async () => {
  await as(A);
  await q("update profiles set bio = 'Merhaba', interests = '{KONSER,STANDUP}' where id = $1", [A]);
  const r = await q("update profiles set bio = 'hack' where id = $1 returning id", [B]);
  assert.equal(r.length, 0);
  assert.equal((await one("select bio from profiles where id = $1", [A])).bio, "Merhaba");
});
await test("invite_code değiştirilemez, hakkımda 150 karakter sınırı", async () => {
  await as(A);
  await fails("update profiles set invite_code = 'x' where id = $1", [A], /permission denied/);
  await fails("update profiles set bio = repeat('a', 151) where id = $1", [A], /check/);
  await fails("update profiles set username = 'Büyük Harf' where id = $1", [A], /check/);
});
await test("kullanıcı adı tek olmalı", async () => {
  await as(D);
  await fails("update profiles set username = 'ayse' where id = $1", [D], /unique|duplicate/);
});

console.log("\nEtkinlikler");
await test("liste: sadece gelecek etkinlikler, tarih sırasıyla, biçimler doğru", async () => {
  await as(A);
  await q("update profiles set birth_year = 1995 where id = $1", [A]); // yetişkin
  const rows = await q("select * from search_events()");
  assert.equal(rows.length, 18);
  assert.match(rows[0].date, /^\d{4}-\d{2}-\d{2}$/);
  assert.match(rows[0].time, /^\d{2}:\d{2}$/);
  const dates = rows.map((r) => r.date);
  assert.deepEqual([...dates].sort(), dates);
});
await test("giriş yapmadan da etkinlik listelenir (18+ gizli)", async () => {
  await as(null);
  const rows = await q("select age_limit from search_events()");
  assert.equal(rows.length, 15);
  assert.ok(rows.every((r) => r.age_limit === null || r.age_limit < 18));
});
await test("#caz sadece etikete bakar", async () => {
  await as(A);
  const rows = await q("select name from search_events(p_query => '#caz')");
  assert.deepEqual(rows.map((r) => r.name), ["Caz Gecesi: Kerem Görsev Trio"]);
});
await test("metin araması Türkçe karakterden bağımsız (kadikoy = Kadıköy)", async () => {
  const rows = await q("select district from search_events(p_query => 'KADIKOY')");
  assert.ok(rows.length >= 5);
  assert.ok(rows.every((r) => r.district === "Kadıköy"));
});
await test("filtre: kategori + ücretsiz", async () => {
  const rows = await q("select category, price from search_events(p_categories => '{KONSER,SERGI}', p_free_only => true)");
  assert.ok(rows.length >= 2);
  assert.ok(rows.every((r) => r.price === 0 && ["KONSER", "SERGI"].includes(r.category)));
});
await test("filtre: konum + km", async () => {
  const rows = await q("select name, distance_km from search_events(p_lat => 40.9900, p_lng => 29.0290, p_radius_km => 1.5)");
  assert.ok(rows.length > 0);
  assert.ok(rows.every((r) => r.distance_km <= 1.5));
});
await test("filtre: tarih aralığı", async () => {
  const rows = await q("select date from search_events(p_date_from => today_tr() + 2, p_date_to => today_tr() + 3)");
  assert.equal(rows.length, 4);
});
await test("sayfalama", async () => {
  const p1 = await q("select id from search_events(p_limit => 5, p_offset => 0)");
  const p2 = await q("select id from search_events(p_limit => 5, p_offset => 5)");
  assert.equal(p1.length, 5);
  assert.equal(p2.length, 5);
  assert.ok(p1.every((r) => !p2.some((s) => s.id === r.id)));
});
await test("geçmiş etkinliklerde arama", async () => {
  const rows = await q("select name from search_events(p_past => true)");
  assert.equal(rows.length, 2);
  const caz = await q("select name from search_events(p_past => true, p_query => '#caz')");
  assert.equal(caz.length, 1);
});
await test("tek etkinlik (v_events)", async () => {
  const e = await one("select * from v_events where id = 1");
  assert.equal(e.name, "Caz Gecesi: Kerem Görsev Trio");
  assert.ok(e.tags.includes("caz") && e.tags.length === 3);
});
await test("kullanıcı etkinlik ekleyemez", async () => {
  await fails("insert into events (name, category, venue, district, date, time) values ('x','KONSER','a','b',now(),'10:00')", [], /policy|permission/);
});
await test("etiketler '#' olmadan ve küçük harfle kaydedilir", async () => {
  await asAdmin();
  const r = await one("insert into events (name, category, venue, district, date, time, tags) values ('T','SPOR','a','b', today_tr()+30,'10:00', '{#Futbol, futbol, #Derbi}') returning tags");
  assert.deepEqual([...r.tags].sort(), ["derbi", "futbol"]);
  await q("delete from events where name = 'T'");
});

console.log("\nGidiyorum / etkileşim");
await test("Gidiyorum ekle, listele, etkileşim otomatik düşer", async () => {
  await as(A);
  await q("insert into going (event_id) values (1), (16)");
  const g = await q("select event_id from going where user_id = $1 order by event_id", [A]);
  assert.deepEqual(g.map((r) => Number(r.event_id)), [1, 16]);
  const i = await q("select action from interactions where user_id = $1", [A]);
  assert.equal(i.filter((r) => r.action === "GOING").length, 2);
  assert.equal((await one("select going_count from v_events where id = 1")).going_count, 1);
});
await test("Gidiyorum kaldır -> UNGOING kaydı", async () => {
  await as(A);
  await q("delete from going where event_id = 16");
  const i = await q("select action from interactions where user_id = $1 and event_id = 16 order by id", [A]);
  assert.deepEqual(i.map((r) => r.action), ["GOING", "UNGOING"]);
});
await test("geçmiş etkinliğe Gidiyorum denemez", async () => {
  await as(A);
  await fails("insert into going (event_id) values (19)", [], /policy/);
});
await test("başkası adına Gidiyorum / etkileşim eklenemez", async () => {
  await as(A);
  await fails("insert into going (user_id, event_id) values ($1, 2)", [B], /policy/);
  await fails("insert into interactions (user_id, event_id, action) values ($1, 2, 'VIEW')", [B], /policy/);
});
await test("görüntüleme / tıklama kaydı", async () => {
  await as(A);
  await q("insert into interactions (event_id, action) values (3, 'VIEW'), (3, 'CLICK'), (4, 'VIEW')");
  assert.equal((await q("select * from interactions where user_id = $1", [A])).length, 6);
  await as(B);
  assert.equal((await q("select * from interactions")).length, 0); // başkasınınkini göremez
});
await test("eğitim verisi görünümü uygulamaya kapalı", async () => {
  await as(A);
  await fails("select * from v_training_interactions", [], /permission denied/);
  await asAdmin();
  assert.ok((await q("select * from v_training_interactions")).length >= 6);
});

console.log("\nKatıldın mı? / yorumlar");
await test("bekleyen sorular: Gidiyorum denmiş + geçmiş + cevapsız", async () => {
  await asAdmin(); // geçmişe Gidiyorum demiş gibi (o gün demişti)
  await q("insert into going (user_id, event_id) values ($1, 19), ($1, 20), ($2, 19)", [A, B]);
  await as(A);
  const p = await q("select id from pending_attendance()");
  assert.deepEqual(p.map((r) => Number(r.id)).sort(), [19, 20]);
});
await test("cevap + puan + yorum kaydı, ortalama hesaplanır", async () => {
  await as(A);
  await q("select answer_attendance(19, true, 5, 'Harikaydı')");
  await q("select answer_attendance(20, false)");
  assert.equal((await q("select * from pending_attendance()")).length, 0);
  const e = await one("select rating_avg, rating_count from v_events where id = 19");
  assert.equal(e.rating_avg, 5);
  assert.equal(e.rating_count, 1);
  const r = await one("select * from v_reviews where event_id = 19");
  assert.equal(r.username, "ayse");
  assert.equal(r.event_name, "Caz Festivali Kapanış Konseri");
});
await test("yorum bir kez yazılır", async () => {
  await as(A);
  assert.deepEqual((await q("select id from v_my_going")).map((r) => Number(r.id)), [1]);
  assert.deepEqual((await q("select id from v_my_attended")).map((r) => Number(r.id)), [19]);
  await fails("insert into reviews (event_id, rating) values (19, 3)", [], /unique|duplicate/);
});
await test("katılmadım diyen ya da cevaplamayan yorum yazamaz", async () => {
  await as(A);
  await fails("insert into reviews (event_id, rating) values (20, 3)", [], /policy/);
  await as(B);
  await fails("insert into reviews (event_id, rating) values (19, 3)", [], /policy/);
});
await test("Gidiyorum demeden Katıldın mı? cevaplanamaz", async () => {
  await as(D);
  await fails("select answer_attendance(19, true)", [], /policy/);
});
await test("puan 1-5 arası", async () => {
  await as(B);
  await fails("select answer_attendance(19, true, 6, 'x')", [], /check/);
});
await test("Katıldın mı? bildirimi kuyruğa girer (tekrar etmez)", async () => {
  await asAdmin();
  const n1 = (await one("select enqueue_attendance_checks() n")).n;
  const n2 = (await one("select enqueue_attendance_checks() n")).n;
  assert.equal(n1, 1); // sadece B'nin 19'u kaldı
  assert.equal(n2, 0);
});

console.log("\nArkadaşlar");
let reqId;
await test("kullanıcı ara", async () => {
  await as(A);
  const r = await q("select * from search_users('meh')");
  assert.equal(r.length, 1);
  assert.equal(r[0].username, "mehmet.k");
  assert.equal(r[0].relation, "NONE");
});
await test("istek gönder -> karşı tarafa bildirim", async () => {
  await as(A);
  assert.equal((await one("select send_friend_request($1) r", [B])).r, "SENT");
  assert.equal((await one("select send_friend_request($1) r", [B])).r, "ALREADY_SENT");
  await as(B);
  const reqs = await q("select * from v_friend_requests");
  assert.equal(reqs.length, 1);
  assert.equal(reqs[0].direction, "INCOMING");
  reqId = reqs[0].request_id;
  const n = await q("select * from notifications where type = 'FRIEND_REQUEST'");
  assert.equal(n.length, 1);
  assert.equal((await one("select relation from search_users('ayse')")).relation, "INCOMING");
});
await test("kabul -> iki tarafta da arkadaş, gönderene bildirim", async () => {
  await as(B);
  await q("select respond_friend_request($1, true)", [reqId]);
  assert.deepEqual((await q("select username from v_my_friends")).map((r) => r.username), ["ayse"]);
  await as(A);
  assert.deepEqual((await q("select username from v_my_friends")).map((r) => r.username), ["mehmet.k"]);
  assert.equal((await q("select * from notifications where type = 'FRIEND_ACCEPTED'")).length, 1);
});
await test("istek gönder / iptal; reddet", async () => {
  await as(D);
  await q("select send_friend_request($1)", [A]);
  const id = (await one("select request_id from v_friend_requests")).request_id;
  await q("select cancel_friend_request($1)", [id]);
  assert.equal((await q("select * from v_friend_requests")).length, 0);
  await q("select send_friend_request($1)", [A]);
  await as(A);
  const id2 = (await one("select request_id from v_friend_requests")).request_id;
  await q("select respond_friend_request($1, false)", [id2]);
  assert.equal((await q("select * from v_friend_requests")).length, 0);
});
await test("başkasının isteğini kabul edemez", async () => {
  await as(D);
  await q("select send_friend_request($1)", [B]);
  const id = (await one("select request_id from v_friend_requests")).request_id;
  await as(A);
  await fails("select respond_friend_request($1, true)", [id], /REQUEST_NOT_FOUND/);
  await as(D);
  await q("select cancel_friend_request($1)", [id]);
});
await test("karşılıklı istek -> otomatik arkadaşlık", async () => {
  await as(C);
  await q("select send_friend_request($1)", [D]);
  await as(D);
  assert.equal((await one("select send_friend_request($1) r", [C])).r, "ACCEPTED");
  await q("select remove_friend($1)", [C]);
  assert.equal((await q("select * from v_my_friends")).length, 0);
});
await test("davet koduyla doğrudan arkadaş olma", async () => {
  await asAdmin();
  const code = (await one("select invite_code from profiles where id = $1", [A])).invite_code;
  await as(C);
  assert.equal((await one("select accept_invite($1) id", [code])).id, A);
  assert.equal((await one("select accept_invite($1) id", [code])).id, A); // tekrar sorun değil
  assert.deepEqual((await q("select username from v_my_friends")).map((r) => r.username), ["ayse"]);
  await fails("select accept_invite('yok')", [], /INVITE_NOT_FOUND/);
});
await test("arkadaşlıklar sadece taraflara görünür", async () => {
  await as(D);
  assert.equal((await q("select * from friendships")).length, 0);
});

console.log("\nGruplar");
let G, S;
await test("grup oluştur -> yönetici üye, arkadaşlar davet edilir, arkadaş olmayanlar sessizce atlanır + GROUP_INVITE bildirimi", async () => {
  await as(A);
  // B arkadaş, D arkadaş değil -> grup yine de kurulur, yalnızca B davet edilir
  G = (await one("select create_group('Hafta sonu ekibi', $1::uuid[]) id", [[B, D]])).id;
  const g = await one("select * from v_my_groups");
  assert.equal(g.is_admin, true);
  assert.equal(g.member_count, 1); // B henüz kabul etmedi
  // Yönetici bekleyen davetleri v_group_invites'te görür (yalnızca B, D atlandı)
  const adminInv = await q("select * from v_group_invites where group_id = $1", [G]);
  assert.equal(adminInv.length, 1);
  assert.equal(adminInv[0].invitee_id, B);
  assert.equal(adminInv[0].group_name, "Hafta sonu ekibi");
  // D (ilgisiz kişi) davetleri göremez
  await as(D);
  assert.equal((await q("select * from v_group_invites")).length, 0);
  // B kendi davetini ve GROUP_INVITE bildirimini görür, kabul edince üye olur
  await as(B);
  const bInv = await q("select * from v_group_invites");
  assert.equal(bInv.length, 1);
  assert.equal(bInv[0].group_name, "Hafta sonu ekibi");
  assert.equal(bInv[0].inviter_username, "ayse");
  const notifs = await q("select * from notifications where type = 'GROUP_INVITE'");
  assert.equal(notifs.length, 1);
  assert.equal(notifs[0].title, "Grup daveti");
  assert.match(notifs[0].body, /Hafta sonu ekibi/);
  assert.equal(Number(notifs[0].data.group_id), Number(G));
  // B doğrudan group_invites'e yazamaz
  await fails("insert into group_invites (group_id, inviter_id, invitee_id) values ($1, $2, $3)", [G, B, C], /policy/);
  await q("select respond_group_invite($1, true)", [bInv[0].invite_id]);
  assert.equal((await q("select * from v_group_invites")).length, 0);
  assert.equal((await one("select member_count from v_my_groups where id = $1", [G])).member_count, 2);
});
await test("grup daveti kuralları: sadece yönetici/arkadaş, ALREADY_MEMBER, tekrar davet, ret/iptal ve add_group_member", async () => {
  await as(B);
  await fails("select invite_to_group($1, $2)", [G, C], /NOT_GROUP_ADMIN/);
  await fails("select add_group_member($1, $2)", [G, C], /NOT_GROUP_ADMIN/);
  await as(A);
  await fails("select invite_to_group($1, $2)", [G, D], /NOT_FRIEND/);
  await fails("select invite_to_group($1, $2)", [G, B], /ALREADY_MEMBER/);
  // Davet gönder -> tekrar gönderince hata vermez, tek satır kalır
  await q("select invite_to_group($1, $2)", [G, C]);
  await q("select invite_to_group($1, $2)", [G, C]);
  const cInv1 = await q("select * from v_group_invites where group_id = $1 and invitee_id = $2", [G, C]);
  assert.equal(cInv1.length, 1);
  // Yönetici olmayan iptal edemez; yönetici iptal eder
  await as(B);
  await fails("select cancel_group_invite($1)", [cInv1[0].invite_id], /NOT_GROUP_ADMIN/);
  await as(A);
  await q("select cancel_group_invite($1)", [cInv1[0].invite_id]);
  assert.equal((await q("select * from v_group_invites where group_id = $1", [G])).length, 0);
  // Tekrar davet -> C reddeder -> üye olmaz
  await q("select invite_to_group($1, $2)", [G, C]);
  await as(C);
  const cInv2 = await one("select invite_id from v_group_invites where group_id = $1", [G]);
  await q("select respond_group_invite($1, false)", [cInv2.invite_id]);
  assert.equal((await q("select * from v_my_groups where id = $1", [G])).length, 0);
  // Eski add_group_member çağrısı da davet gönderir -> C kabul eder ve üye olur
  await as(A);
  await q("select add_group_member($1, $2)", [G, C]);
  await as(C);
  const cInv3 = await one("select invite_id from v_group_invites where group_id = $1", [G]);
  await q("select respond_group_invite($1, true)", [cInv3.invite_id]);
  assert.equal((await q("select * from v_group_members where group_id = $1", [G])).length, 3);
});
await test("üye olmayan grubu göremez", async () => {
  await as(D);
  assert.equal((await q("select * from v_my_groups")).length, 0);
  assert.equal((await q("select * from group_members")).length, 0);
  await fails("select suggest_event_to_group($1, 1)", [G], /NOT_GROUP_MEMBER/);
});
await test("etkinlik öner -> diğer üyelere bildirim", async () => {
  await as(B);
  S = (await one("select suggest_event_to_group($1, 2) id", [G])).id;
  assert.equal((await one("select suggest_event_to_group($1, 2) id", [G])).id, S); // aynı öneri tekrar
  await asAdmin();
  const n = await q("select user_id from notifications where type = 'GROUP_SUGGESTION'");
  assert.deepEqual(n.map((r) => r.user_id).sort(), [A, C].sort());
});
await test("Varım / Yokum, oy değiştirilebilir", async () => {
  await as(A);
  await q("select vote_group_suggestion($1, true)", [S]);
  await as(C);
  await q("select vote_group_suggestion($1, true)", [S]);
  await q("select vote_group_suggestion($1, false)", [S]);
  const s = await one("select * from v_group_suggestions where id = $1", [S]);
  assert.equal(s.yes_count, 1);
  assert.equal(s.no_count, 1);
  assert.equal(s.my_vote, false);
  assert.equal(s.event_name, "Akustik Pazar");
});
await test("yönetici üye çıkarır; üye olmayan oy veremez", async () => {
  // Öneri silme kuralları (C üye iken test edelim)
  await as(C);
  await fails("select delete_group_suggestion($1)", [S], /NOT_ALLOWED/); // B önerdi, A yönetici
  await as(D);
  await fails("select delete_group_suggestion($1)", [S], /NOT_GROUP_MEMBER/);
  await as(C);
  const sC = (await one("select suggest_event_to_group($1, 3) id", [G])).id;
  await q("select delete_group_suggestion($1)", [sC]); // öneren kendi önerisini silebilir
  assert.equal((await q("select 1 from v_group_suggestions where id = $1", [sC])).length, 0);
  await as(B);
  const sB2 = (await one("select suggest_event_to_group($1, 4) id", [G])).id;
  await as(A);
  await q("select delete_group_suggestion($1)", [sB2]); // yönetici başkasının önerisini silebilir
  assert.equal((await q("select 1 from v_group_suggestions where id = $1", [sB2])).length, 0);
  await fails("select delete_group_suggestion(999999)", [], /SUGGESTION_NOT_FOUND/);

  await as(A);
  await q("select remove_group_member($1, $2)", [G, C]);
  await as(C);
  await fails("select vote_group_suggestion($1, true)", [S], /NOT_GROUP_MEMBER/);
  assert.equal((await q("select * from v_my_groups")).length, 0);
});
await test("yönetici ayrılınca yönetim en eski üyeye geçer", async () => {
  await as(A);
  await q("select leave_group($1)", [G]);
  await as(B);
  const g = await one("select * from v_my_groups");
  assert.equal(g.is_admin, true);
  assert.equal(g.member_count, 1);
});
await test("yönetici olmayan grubu silemez; yönetici siler", async () => {
  await as(A);
  const G2 = (await one("select create_group('Sil beni', $1::uuid[]) id", [[B]])).id;
  await as(B);
  await fails("select delete_group($1)", [G2], /NOT_GROUP_ADMIN/);
  await as(A);
  await q("select delete_group($1)", [G2]);
  assert.equal((await q("select * from v_my_groups")).length, 0);
});

console.log("\nÖneri (yedek)");
await test("recommend_events: gelecek, Gidiyorum'lar hariç, çeşitli kategoriler", async () => {
  await as(A); // ilgi alanı KONSER, STANDUP; etkinlik 1'e gidiyor
  const r = await q("select r.event_id, e.category from recommend_events(10) r join events e on e.id = r.event_id");
  assert.equal(r.length, 10);
  assert.ok(!r.some((x) => Number(x.event_id) === 1));
  assert.ok(["KONSER", "STANDUP"].includes(r[0].category));
  const cats = new Set(r.map((x) => x.category));
  assert.ok(cats.size >= 4, "en az 4 farklı kategori: " + [...cats]);
});
await test("yeni kullanıcı (geçmişsiz, ilgisiz) da öneri alır", async () => {
  await as(D);
  assert.equal((await q("select * from recommend_events(5)")).length, 5);
});
await test("interest_tags güncelleme + temizleme + recommend_events önceliği ve çeşitlilik", async () => {
  await as(D);
  await q("update profiles set birth_year = 1998, interests = '{KONSER}', interest_tags = '{#Rock, rock}' where id = $1", [D]);
  const p = await one("select interest_tags from profiles where id = $1", [D]);
  assert.deepEqual(p.interest_tags, ["rock"]);
  // Başkasının interest_tags'i güncellenemez
  assert.equal((await q("update profiles set interest_tags = '{pop}' where id = $1 returning id", [A])).length, 0);
  const recs = await q("select r.event_id, e.name, e.category from recommend_events(5) r join events e on e.id = r.event_id");
  assert.equal(recs[0].name, "Rock Gecesi: Duman"); // alt türe uyan en üstte
  const cats5 = new Set(recs.map((x) => x.category));
  assert.ok(cats5.size >= 2, "ilk 5 tamamen tek tür olmamalı: " + [...cats5]);
  // Türkçe karakter normalizasyonu: elsanati -> elsanatı
  await q("update profiles set interests = '{ATOLYE}', interest_tags = '{elsanati}' where id = $1", [D]);
  const r2 = await q("select e.name from recommend_events(5) r join events e on e.id = r.event_id");
  assert.equal(r2[0].name, "Seramik Atölyesi: Çömlek Yapımı");
});
await test("search_events: fiyat aralığı, student_discount ve accessible", async () => {
  await as(A);
  const priced = await q("select price, student_discount, accessible from search_events(p_min_price => 200, p_max_price => 500)");
  assert.ok(priced.length > 0);
  assert.ok(priced.every((r) => r.price >= 200 && r.price <= 500));
  const stu = await q("select student_discount from search_events(p_student_discount => true)");
  assert.ok(stu.length > 0 && stu.every((r) => r.student_discount === true));
  const acc = await q("select accessible from search_events(p_accessible => true)");
  assert.ok(acc.length > 0 && acc.every((r) => r.accessible === true));
  const both = await q("select student_discount, accessible from search_events(p_student_discount => true, p_accessible => true, p_max_price => 600)");
  assert.ok(both.length > 0 && both.every((r) => r.student_discount && r.accessible));
  // v_my_going / v_my_attended yeni alanları taşır
  const mg = await one("select student_discount, accessible from v_my_going where id = 1");
  assert.equal(mg.student_discount, true);
  assert.equal(mg.accessible, false);
});
await test("yorum düzenleme: sadece kendi yorumunun puan/metni güncellenir", async () => {
  await as(A);
  await q("update reviews set rating = 4, comment = 'Güncellendi' where event_id = 19");
  const e = await one("select rating_avg from v_events where id = 19");
  assert.equal(e.rating_avg, 4);
  await fails("update reviews set event_id = 20 where event_id = 19", [], /permission denied/);
  await as(B);
  assert.equal((await q("update reviews set rating = 1 where event_id = 19 returning id")).length, 0);
});

console.log("\nTercihler / yaş sınırı / sert filtreler");
await test("profil tercihleri ve birth_date check constraint'leri, events.age_limit >= 0", async () => {
  await as(D);
  await fails("update profiles set budget_min = -1 where id = $1", [D], /check/);
  await fails("update profiles set budget_max = -5 where id = $1", [D], /check/);
  await fails("update profiles set budget_min = 500, budget_max = 200 where id = $1", [D], /check/);
  await fails("update profiles set free_time = '{GECE}' where id = $1", [D], /check/);
  await fails("update profiles set birth_year = 1899 where id = $1", [D], /check/);
  const curYear = Number((await one("select extract(year from today_tr())::int y")).y);
  await fails("update profiles set birth_year = $1 where id = $2", [curYear + 1, D], /check/);
  // birth_date: 1900 öncesi, gelecek tarih ve 13 yaş altı reddedilir
  await fails("update profiles set birth_date = '1899-12-31' where id = $1", [D], /check/);
  await fails("update profiles set birth_date = today_tr() + 1 where id = $1", [D], /check/);
  await fails("update profiles set birth_date = (today_tr() - interval '13 years')::date + 1 where id = $1", [D], /check/);
  await q(
    `update profiles set budget_min = 100, budget_max = 500,
       disliked_categories = '{SPOR}', free_time = '{WEEKDAY_EVENING,WEEKEND_DAY}',
       birth_date = (today_tr() - interval '22 years')::date,
       is_student = true, prefers_accessible = true where id = $1`,
    [D]
  );
  const p = await one("select budget_min, budget_max, disliked_categories, free_time, birth_date, is_student, prefers_accessible from profiles where id = $1", [D]);
  assert.equal(p.budget_min, 100);
  assert.equal(p.budget_max, 500);
  assert.equal(p.is_student, true);
  assert.equal(p.prefers_accessible, true);
  assert.equal((await one("select user_age((today_tr() - interval '22 years')::date) a")).a, 22);
  assert.equal((await one("select user_age((today_tr() - interval '18 years')::date + 1) a")).a, 17);
  assert.equal((await one("select user_age(null::date, null::smallint) a")).a, null);
  await asAdmin();
  await fails("insert into events (name, category, venue, district, date, time, age_limit) values ('X','KONSER','a','b',today_tr()+1,'20:00',-1)", [], /check/);
});
await test("kullanıcı başkasının profil tercihlerini değiştiremez", async () => {
  await as(C);
  const r = await q(
    `update profiles set budget_max = 0, disliked_categories = '{KONSER}',
       free_time = '{WEEKEND_EVENING}', birth_date = (today_tr() - interval '20 years')::date,
       is_student = true, prefers_accessible = true where id = $1 returning id`,
    [D]
  );
  assert.equal(r.length, 0);
  await as(D);
  assert.equal((await one("select budget_max from profiles where id = $1", [D])).budget_max, 500);
});
await test("search_events kesin yaş filtresi: doğum günü yarın (17) vs bugün (18), geçiş (sadece birth_year), boş ve anonim", async () => {
  const curYear = Number((await one("select extract(year from today_tr())::int y")).y);
  // Anonim çağrı: 18+ etkinlikler gizlenir (15 etkinlik)
  await as(null);
  const anonRows = await q("select id, age_limit from search_events()");
  assert.equal(anonRows.length, 15);
  assert.ok(anonRows.every((r) => r.age_limit === null || r.age_limit < 18));
  // Doğum bilgisi boş olan kullanıcı (B): 18+ gizlenir
  await as(B);
  assert.equal((await q("select id from search_events()")).length, 15);
  // Doğum günü YARIN 18'ine girecek kullanıcı (C): bugün 17 -> 18+ göremez
  await as(C);
  await q("update profiles set birth_date = (today_tr() - interval '18 years')::date + 1, birth_year = null where id = $1", [C]);
  const tomorrow18 = await q("select id, age_limit from search_events()");
  assert.equal(tomorrow18.length, 15);
  assert.ok(tomorrow18.every((r) => r.age_limit === null || r.age_limit <= 17));
  // Doğum günü BUGÜN 18'ine giren kullanıcı (C): 18+ görür
  await q("update profiles set birth_date = (today_tr() - interval '18 years')::date where id = $1", [C]);
  const today18 = await q("select id, age_limit from search_events()");
  assert.equal(today18.length, 18);
  assert.equal(today18.filter((r) => r.age_limit === 18).length, 3);
  // Geçiş dönemi: yalnızca birth_year dolu (birth_date null) -> yılın son günü (12-31) varsayılır
  await q("update profiles set birth_date = null, birth_year = $1 where id = $2", [curYear - 20, C]);
  assert.equal((await q("select id from search_events()")).length, 18);
  await q("update profiles set birth_date = null, birth_year = $1 where id = $2", [curYear - 16, C]);
  assert.equal((await q("select id from search_events()")).length, 15);
  // 22 yaşında kullanıcı (D): 18+ dahil hepsini görür
  await as(D);
  assert.equal((await q("select id from search_events()")).length, 18);
});
await test("recommend_events üç sert filtre ve kesin doğum günü (yarın 18 vs bugün 18, boş ve geçiş)", async () => {
  await as(C);
  // Doğum günü yarın 18 -> 18+ önerilmez; disliked ve budget_max da uygulanır
  await q(
    `update profiles set interests = '{KONSER,SPOR,STANDUP}', interest_tags = '{rock,futbol}',
       disliked_categories = '{SPOR,FESTIVAL}', budget_max = 400,
       birth_date = (today_tr() - interval '18 years')::date + 1, birth_year = null where id = $1`,
    [C]
  );
  const recs = await q(
    "select e.id, e.category, e.price, e.age_limit from recommend_events(20) r join events e on e.id = r.event_id"
  );
  assert.ok(recs.length > 0);
  assert.ok(recs.every((r) => !["SPOR", "FESTIVAL"].includes(r.category)));
  assert.ok(recs.every((r) => r.price <= 400));
  assert.ok(recs.every((r) => r.age_limit === null || r.age_limit <= 17));
  // Doğum günü bugün 18 -> bütçe/kategori engeli kalkınca 18+ önerilebilir
  await q(
    `update profiles set disliked_categories = '{}', budget_max = null,
       birth_date = (today_tr() - interval '18 years')::date where id = $1`,
    [C]
  );
  const recsToday18 = await q(
    "select e.id, e.age_limit from recommend_events(20) r join events e on e.id = r.event_id"
  );
  assert.ok(recsToday18.some((r) => r.age_limit === 18));
  // Doğum bilgisi boşken 18+ önerilmez
  await q("update profiles set birth_date = null, birth_year = null where id = $1", [C]);
  const recsNoBirth = await q(
    "select e.age_limit from recommend_events(20) r join events e on e.id = r.event_id"
  );
  assert.ok(recsNoBirth.length > 0);
  assert.ok(recsNoBirth.every((r) => r.age_limit === null || r.age_limit < 18));
});
await test("v_training_interactions: attended, rating, profil tercihleri ve age (birth_year/birth_date yok, sadece service_role)", async () => {
  await as(A);
  await fails("select * from v_training_interactions", [], /permission denied/);
  await q(
    "update profiles set budget_min = 50, budget_max = 600, disliked_categories = '{SPOR}', free_time = '{WEEKEND_EVENING}', birth_date = (today_tr() - interval '25 years')::date, is_student = true, prefers_accessible = true where id = $1",
    [A]
  );
  await asAdmin();
  const rows = await q("select * from v_training_interactions where user_id = $1", [A]);
  assert.ok(rows.length >= 6);
  const r19 = rows.find((r) => Number(r.event_id) === 19);
  assert.ok(r19);
  assert.equal(r19.attended, true);
  assert.equal(r19.rating, 4);
  assert.equal(r19.age, 25);
  assert.equal("birth_year" in r19, false);
  assert.equal("birth_date" in r19, false);
  assert.equal(r19.budget_min, 50);
  assert.equal(r19.budget_max, 600);
  assert.equal(r19.is_student, true);
  assert.equal(r19.prefers_accessible, true);
  assert.ok(rows.some((r) => r.action === "UNGOING"));
  assert.ok(rows.some((r) => r.attended === null && r.rating === null));
});

console.log("\nEngelleme");
await test("engelleme: arkadaşlık ve bekleyen davet/istek silinir, ortak grup korunur, çift yönlü engellenir", async () => {
  await as(A);
  await fails("select block_user($1)", [A], /CANNOT_BLOCK_SELF/);
  await fails("insert into blocks (blocker_id, blocked_id) values ($1, $2)", [A, C], /policy/);
  // Ortak grup (A ve C üye) + ikinci grupta C'ye bekleyen davet
  const GShared = (await one("select create_group('Ortak', $1::uuid[]) id", [[C]])).id;
  await as(C);
  const invShared = await one("select invite_id from v_group_invites where group_id = $1", [GShared]);
  await q("select respond_group_invite($1, true)", [invShared.invite_id]);
  await as(A);
  const GPending = (await one("select create_group('Bekleyen', $1::uuid[]) id", [[C]])).id;
  // A, C'yi engeller
  await q("select block_user($1)", [C]);
  // v_blocked_users: A görür, C blocks tablosunu göremez, is_blocked doğrudan çağrılamaz
  const blocked = await q("select id, username from v_blocked_users");
  assert.deepEqual(blocked.map((r) => r.id), [C]);
  await as(C);
  assert.equal((await q("select * from blocks")).length, 0);
  await fails("select is_blocked($1, $2)", [A, C], /permission denied/);
  // Arkadaşlık ve bekleyen grup daveti silindi; ortak grup üyeliği duruyor
  assert.equal((await q("select 1 from v_my_friends where id = $1", [A])).length, 0);
  assert.equal((await q("select 1 from v_group_invites where group_id = $1", [GPending])).length, 0);
  assert.equal((await q("select 1 from v_my_groups where id = $1", [GShared])).length, 1);
  // İki yönde de istek, davet linki, grup daveti ve arama engelli
  await fails("select send_friend_request($1)", [A], /BLOCKED/);
  await asAdmin();
  const codeA = (await one("select invite_code from profiles where id = $1", [A])).invite_code;
  await as(C);
  await fails("select accept_invite($1)", [codeA], /BLOCKED/);
  assert.equal((await q("select * from search_users('ayse')")).length, 0);
  await as(A);
  await fails("select send_friend_request($1)", [C], /BLOCKED/);
  await fails("select invite_to_group($1, $2)", [GPending, C], /BLOCKED/);
  assert.equal((await q("select * from search_users('can')")).length, 0);
  // Engelli kişiyle create_group hata vermez; grup kurulur, engelli kişi sessizce atlanır (B davet edilir)
  const GSkip = (await one("select create_group('Atla', $1::uuid[]) id", [[B, C]])).id;
  const skipInvs = await q("select invitee_id from v_group_invites where group_id = $1", [GSkip]);
  assert.deepEqual(skipInvs.map((r) => r.invitee_id), [B]);
  await q("select delete_group($1)", [GSkip]);
  // Bekleyen arkadaşlık isteği de engellemede silinir
  await as(D);
  await q("select send_friend_request($1)", [C]);
  await as(C);
  assert.equal((await q("select 1 from v_friend_requests where user_id = $1", [D])).length, 1);
  await q("select block_user($1)", [D]);
  assert.equal((await q("select 1 from v_friend_requests where user_id = $1", [D])).length, 0);
  await q("select unblock_user($1)", [D]);
  // Engel kaldırılınca arkadaşlık geri gelmez ama arama tekrar çalışır
  await as(A);
  await q("select unblock_user($1)", [C]);
  assert.equal((await q("select * from v_blocked_users")).length, 0);
  assert.equal((await q("select 1 from v_my_friends where id = $1", [C])).length, 0);
  assert.equal((await q("select * from search_users('can')")).length, 1);
  // Temizlik: test gruplarını sil
  await q("select delete_group($1)", [GShared]);
  await q("select delete_group($1)", [GPending]);
});

console.log("\nBildirimler");
await test("kendi bildirimlerini görür ve okundu işaretler", async () => {
  await as(B);
  const n = await q("select * from notifications");
  assert.ok(n.length >= 1);
  assert.ok(n.every((r) => r.user_id === B)); // başkasının bildirimini göremez
  await q("update notifications set read_at = now() where id = $1", [n[0].id]);
  await fails("update notifications set title = 'x' where id = $1", [n[0].id], /permission denied/);
});
await test("mark_notifications_read ve unread_notification_count yalnızca kendi bildirimlerini etkiler", async () => {
  await as(A);
  const aUnreadBefore = (await one("select unread_notification_count() c")).c;
  assert.ok(aUnreadBefore >= 2);
  const aIds = (await q("select id from notifications where read_at is null order by id")).map((r) => r.id);
  // B, A'nın bildirim id'sini geçse bile A'nın bildirimi etkilenmez
  await as(B);
  const bUpdated = (await one("select mark_notifications_read($1::bigint[]) c", [[aIds[0]]])).c;
  assert.equal(bUpdated, 0);
  await as(A);
  assert.equal((await one("select unread_notification_count() c")).c, aUnreadBefore);
  // A yalnızca ilk bildirimini okundu yapar
  assert.equal((await one("select mark_notifications_read($1::bigint[]) c", [[aIds[0]]])).c, 1);
  assert.equal((await one("select unread_notification_count() c")).c, aUnreadBefore - 1);
  // A null ile tüm kalan okunmamışlarını okundu yapar
  const rest = (await one("select mark_notifications_read() c")).c;
  assert.equal(rest, aUnreadBefore - 1);
  assert.equal((await one("select unread_notification_count() c")).c, 0);
});
await test("cihaz token kaydı (başka hesaba geçince yeniden atanır)", async () => {
  await as(A);
  await q("select register_device_token('tok-1')");
  await as(B);
  await q("select register_device_token('tok-1')");
  assert.equal((await q("select * from device_tokens")).length, 1);
  await as(A);
  assert.equal((await q("select * from device_tokens")).length, 0);
});

console.log("\nHesap silme");
await test("hesap silinince tüm veriler (blocks ve group_invites dahil) gider, yönetilen grup devredilir", async () => {
  await as(B);
  await q("select block_user($1)", [D]);
  const G3 = (await one("select create_group('Devir', $1::uuid[]) id", [[A]])).id;
  await as(A);
  const inv = await one("select invite_id from v_group_invites where group_id = $1", [G3]);
  await q("select respond_group_invite($1, true)", [inv.invite_id]);
  await asAdmin();
  await q("delete from auth.users where id = $1", [B]); // delete-account fonksiyonu bunu yapar
  for (const t of ["profiles where id", "going where user_id", "reviews where user_id", "interactions where user_id",
                   "notifications where user_id", "group_members where user_id", "device_tokens where user_id"]) {
    assert.equal((await q(`select 1 from ${t} = $1`, [B])).length, 0, t);
  }
  assert.equal((await q("select 1 from blocks where $1 in (blocker_id, blocked_id)", [B])).length, 0);
  assert.equal((await q("select 1 from group_invites where $1 in (inviter_id, invitee_id)", [B])).length, 0);
  assert.equal((await q("select 1 from friendships where $1 in (requester_id, addressee_id)", [B])).length, 0);
  assert.equal((await one("select admin_id from groups where id = $1", [G3])).admin_id, A);
  assert.equal((await q("select 1 from groups where id = $1", [G])).length, 0); // tek üyeli grup silindi
});

console.log(`\n${passed} test geçti${process.exitCode ? ", HATALAR VAR" : ""}.`);
