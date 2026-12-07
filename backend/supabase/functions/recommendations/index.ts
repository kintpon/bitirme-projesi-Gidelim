// POST /functions/v1/recommendations      body: { "limit": 10 }   (isteğe bağlı)
// Cevap: { "event_ids": [12, 4, 9, ...], "source": "model" | "fallback" }
//
// Uygulama -> bu fonksiyon -> (varsa) Yankı'nın öneri modeli.
// Yankı'nın modeli hazır değilse ya da hata verirse SQL'deki yedek
// önerici (recommend_events) kullanılır, yani uygulama hiç bozulmaz.
//
// YANKI İÇİN: Modeli bağlamanın iki yolu var (ayrıntı: docs/YANKI_MODEL.md)
//   a) Modeli ayrı bir sunucuda çalıştır ve adresini secret olarak ver:
//        supabase secrets set RECOMMENDER_URL=https://... RECOMMENDER_TOKEN=...
//      Bu fonksiyon o adrese şu isteği atar:
//        POST { "user_id": "...", "limit": 10, "interests": ["KONSER"],
//               "interest_tags": ["rock", "caz"], "candidate_event_ids": [...] }
//      ve şu cevabı bekler: { "event_ids": [ ... ] }
//   b) Modeli doğrudan aşağıdaki callModel() içine TypeScript olarak yaz.
import { adminClient, getUser, json, preflight, readJson, todayTr } from "../_shared/util.ts";

type ModelInput = {
  user_id: string;
  limit: number;
  interests: string[];
  interest_tags: string[];
  candidate_event_ids: number[]; // gelecekteki ve kullanıcının henüz "Gidiyorum" demediği etkinlikler
};

async function callModel(input: ModelInput): Promise<number[] | null> {
  const url = Deno.env.get("RECOMMENDER_URL");
  if (!url) return null; // model henüz yok -> yedek önerici
  const res = await fetch(url, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${Deno.env.get("RECOMMENDER_TOKEN") ?? ""}`,
    },
    body: JSON.stringify(input),
    signal: AbortSignal.timeout(5000),
  });
  if (!res.ok) throw new Error(`recommender ${res.status}`);
  const body = await res.json();
  return Array.isArray(body?.event_ids) ? body.event_ids.map(Number) : null;
}

Deno.serve(async (req) => {
  const opt = preflight(req);
  if (opt) return opt;
  const auth = await getUser(req);
  if (!auth) return json({ error: "NOT_AUTHENTICATED" }, 401);
  const body = req.method === "POST" ? await readJson(req) : {};
  const limit = Math.min(Math.max(Number(body.limit ?? 10) || 10, 1), 50);

  // Aday etkinlikler: gelecekte olan ve Gidiyorum denmemiş
  const admin = adminClient();
  const [{ data: profile }, { data: events }, { data: going }] = await Promise.all([
    admin.from("profiles").select("interests, interest_tags").eq("id", auth.user.id).single(),
    admin.from("events").select("id").gte("date", todayTr()).limit(1000),
    admin.from("going").select("event_id").eq("user_id", auth.user.id),
  ]);
  const goingSet = new Set((going ?? []).map((g) => g.event_id as number));
  const candidates = (events ?? []).map((e) => e.id as number).filter((id) => !goingSet.has(id));
  const candidateSet = new Set(candidates);

  try {
    const ids = await callModel({
      user_id: auth.user.id,
      limit,
      interests: (profile?.interests as string[]) ?? [],
      interest_tags: (profile?.interest_tags as string[]) ?? [],
      candidate_event_ids: candidates,
    });
    if (ids && ids.length > 0) {
      // Sadece gerçek ve gelecekteki etkinlikler, tekrar yok
      const clean = [...new Set(ids)].filter((id) => candidateSet.has(id)).slice(0, limit);
      if (clean.length > 0) return json({ event_ids: clean, source: "model" });
    }
  } catch (e) {
    console.error("model hatası, yedek önericiye geçiliyor:", e);
  }

  const { data, error } = await auth.client.rpc("recommend_events", { p_limit: limit });
  if (error) return json({ error: "RECOMMEND_FAILED", detail: error.message }, 500);
  return json({ event_ids: (data ?? []).map((r: { event_id: number }) => r.event_id), source: "fallback" });
});
