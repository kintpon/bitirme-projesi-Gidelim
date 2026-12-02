// Push bildirimi (Firebase Cloud Messaging HTTP v1)
// Tetikleyici: Dashboard > Database > Webhooks > "notifications" tablosu INSERT
//   -> Supabase Edge Functions -> push   (README'de adım adım)
// Gerekli secret:
//   supabase secrets set FIREBASE_SERVICE_ACCOUNT='<Firebase servis hesabı JSON içeriği>'
//   supabase secrets set PUSH_WEBHOOK_SECRET=<rastgele uzun metin>
//   (webhook'a "x-webhook-secret: <aynı metin>" başlığı eklenir)
// Secret yoksa fonksiyon hiçbir şey göndermez ve 200 döner (uygulama içi
// bildirimler yine notifications tablosundan okunur).
import { SignJWT, importPKCS8 } from "npm:jose@5";
import { adminClient, json } from "../_shared/util.ts";

type ServiceAccount = { project_id: string; client_email: string; private_key: string };
type NotificationRow = {
  id: number; user_id: string; type: string; title: string; body: string; data: Record<string, unknown>;
};

let cachedToken: { token: string; exp: number } | null = null;

async function getAccessToken(sa: ServiceAccount): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  if (cachedToken && cachedToken.exp - 60 > now) return cachedToken.token;
  const key = await importPKCS8(sa.private_key, "RS256");
  const assertion = await new SignJWT({ scope: "https://www.googleapis.com/auth/firebase.messaging" })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(sa.client_email)
    .setAudience("https://oauth2.googleapis.com/token")
    .setIssuedAt(now)
    .setExpirationTime(now + 3600)
    .sign(key);
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
  });
  const body = await res.json();
  if (!res.ok) throw new Error(`oauth ${res.status}: ${JSON.stringify(body)}`);
  cachedToken = { token: body.access_token, exp: now + (body.expires_in ?? 3600) };
  return cachedToken.token;
}

Deno.serve(async (req) => {
  const secret = Deno.env.get("PUSH_WEBHOOK_SECRET");
  if (!secret || req.headers.get("x-webhook-secret") !== secret) return json({ error: "FORBIDDEN" }, 403);

  const saRaw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT");
  if (!saRaw) return json({ skipped: "FIREBASE_SERVICE_ACCOUNT yok" });
  const sa: ServiceAccount = JSON.parse(saRaw);

  const payload = await req.json();
  const n: NotificationRow | undefined = payload?.record;
  if (!n) return json({ error: "NO_RECORD" }, 400);

  const admin = adminClient();
  const { data: tokens } = await admin.from("device_tokens").select("token").eq("user_id", n.user_id);
  if (!tokens?.length) return json({ sent: 0 });

  const accessToken = await getAccessToken(sa);
  // FCM data alanı sadece string kabul eder
  const data: Record<string, string> = { type: n.type, notification_id: String(n.id) };
  for (const [k, v] of Object.entries(n.data ?? {})) data[k] = String(v);

  let sent = 0;
  for (const { token } of tokens) {
    const res = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ message: { token, notification: { title: n.title, body: n.body }, data } }),
    });
    if (res.ok) {
      sent++;
    } else if (res.status === 404 || res.status === 400) {
      // Geçersiz / silinmiş token -> temizle
      await admin.from("device_tokens").delete().eq("token", token);
    } else {
      console.error("FCM hatası", res.status, await res.text());
    }
  }
  return json({ sent });
});
