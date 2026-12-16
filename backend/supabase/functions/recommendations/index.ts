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
//        POST { "user_id": "...", "limit": 10, "candidate_event_ids": [...],
//               "profile": { "interests", "interest_tags", "disliked_categories",
//                            "budget_min", "budget_max", "free_time", "age",
//                            "is_student", "prefers_accessible" } }
//      ve şu cevabı bekler: { "event_ids": [ ... ] }
//   b) Modeli doğrudan aşağıdaki callModel() içine TypeScript olarak yaz.
import { adminClient, getUser, json, preflight, readJson, todayTr } from "../_shared/util.ts";

type UserProfile = {
  interests: string[];
  interest_tags: string[];
  disliked_categories: string[];
  budget_min: number | null;
  budget_max: number | null;
  free_time: string[];
  age: number | null;
  is_student: boolean;
  prefers_accessible: boolean;
};

type ModelInput = {
  user_id: string;
  limit: number;
  candidate_event_ids: number[]; // gelecekteki, Gidiyorum denmemiş ve sert filtrelerden geçmiş etkinlikler
  profile: UserProfile;
};

function calcAge(today: string, birthDate: string | null, birthYear: number | null): number | null {
  const ref = birthDate ?? (birthYear !== null ? `${birthYear}-12-31` : null);
  if (!ref) return null;
  const [ty, tm, td] = today.split("-").map(Number);
  const [by, bm, bd] = ref.slice(0, 10).split("-").map(Number);
  let age = ty - by;
  if (tm < bm || (tm === bm && td < bd)) age--;
  return age;
}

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
  const today = todayTr();

  // Profil + yaklaşan etkinlikler + Gidiyorum listesi
  const admin = adminClient();
  const [{ data: p }, { data: events }, { data: going }] = await Promise.all([
    admin
      .from("profiles")
      .select("interests, interest_tags, disliked_categories, budget_min, budget_max, free_time, birth_date, birth_year, is_student, prefers_accessible")
      .eq("id", auth.user.id)
      .single(),
    admin.from("events").select("id, category, price, age_limit").gte("date", today).limit(1000),
    admin.from("going").select("event_id").eq("user_id", auth.user.id),
  ]);

  const birthDate = typeof p?.birth_date === "string" ? p.birth_date : null;
  const birthYear = typeof p?.birth_year === "number" ? p.birth_year : null;
  const userProfile: UserProfile = {
    interests: (p?.interests as string[]) ?? [],
    interest_tags: (p?.interest_tags as string[]) ?? [],
    disliked_categories: (p?.disliked_categories as string[]) ?? [],
    budget_min: typeof p?.budget_min === "number" ? p.budget_min : null,
    budget_max: typeof p?.budget_max === "number" ? p.budget_max : null,
    free_time: (p?.free_time as string[]) ?? [],
    age: calcAge(today, birthDate, birthYear),
    is_student: Boolean(p?.is_student),
    prefers_accessible: Boolean(p?.prefers_accessible),
  };

  // Aday etkinlikler: Gidiyorum denmemiş + üç sert filtre (sevilmeyen kategori, bütçe, yaş)
  const goingSet = new Set((going ?? []).map((g) => g.event_id as number));
  const dislikedSet = new Set(userProfile.disliked_categories);
  const candidates = (events ?? [])
    .filter((e) =>
      !goingSet.has(e.id as number) &&
      !dislikedSet.has(e.category as string) &&
      (userProfile.budget_max === null || (e.price as number) <= userProfile.budget_max) &&
      (e.age_limit === null || (e.age_limit as number) <= (userProfile.age ?? 17))
    )
    .map((e) => e.id as number);
  const candidateSet = new Set(candidates);

  try {
    const ids = await callModel({
      user_id: auth.user.id,
      limit,
      candidate_event_ids: candidates,
      profile: userProfile,
    });
    if (ids && ids.length > 0) {
      // Sadece aday listesindeki geçerli etkinlikler, tekrar yok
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
