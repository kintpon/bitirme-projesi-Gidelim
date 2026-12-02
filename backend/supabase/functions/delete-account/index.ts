// POST /functions/v1/delete-account
// Hesabı ve TÜM verileri siler: profil fotoğrafı (storage) + auth kullanıcısı.
// Veritabanındaki diğer her şey (profil, Gidiyorum, yorumlar, arkadaşlıklar,
// grup üyelikleri, etkileşimler, bildirimler) ON DELETE CASCADE ile gider.
// Yönetici olduğu gruplar en eski üyeye devredilir.
// Mobil: supabase.functions.invoke("delete-account") ardından supabase.auth.signOut()
import { adminClient, getUser, json, preflight } from "../_shared/util.ts";

Deno.serve(async (req) => {
  const opt = preflight(req);
  if (opt) return opt;
  if (req.method !== "POST") return json({ error: "METHOD_NOT_ALLOWED" }, 405);
  const auth = await getUser(req);
  if (!auth) return json({ error: "NOT_AUTHENTICATED" }, 401);
  const uid = auth.user.id;
  const admin = adminClient();

  // 1) Profil fotoğrafları
  const { data: files } = await admin.storage.from("avatars").list(uid, { limit: 100 });
  if (files && files.length > 0) {
    await admin.storage.from("avatars").remove(files.map((f) => `${uid}/${f.name}`));
  }

  // 2) Kullanıcı (cascade ile tüm tablolar)
  const { error } = await admin.auth.admin.deleteUser(uid);
  if (error) return json({ error: "DELETE_FAILED", detail: error.message }, 500);

  return json({ ok: true });
});
