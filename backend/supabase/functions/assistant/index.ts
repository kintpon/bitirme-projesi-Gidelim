// POST /functions/v1/assistant
//   body:  { "message": "Bu hafta sonu ücretsiz ne var?", "history": [ {"role":"user","text":"..."}, ... ] }
//          (history isteğe bağlı; asistanın önceki mesajları hatırlaması Yankı'nın kararı)
//   cevap: { "reply": "...", "event_ids": [3, 7], "source": "llm" | "fallback" }
//
// Kural: en fazla 3 etkinlik id'si, sadece veritabanındaki gerçek ve
// gelecekteki etkinlikler (LLM uydurursa burada elenir), Türkçe.
//
// YANKI İÇİN: LLM'i bağlamanın iki yolu var (ayrıntı: docs/YANKI_MODEL.md)
//   a) Kendi sunucunda çalıştır: supabase secrets set LLM_URL=https://... LLM_TOKEN=...
//      Bu fonksiyon o adrese şu isteği atar:
//        POST { "user_id", "message", "history", "today", "profile": { ... },
//               "events": [ {id,name,category,venue,district,date,time,price,tags,...}, ... ] }
//      ve { "reply": "...", "event_ids": [...] } bekler.
//   b) Dış API (Gemini/OpenAI vb.) kullanacaksan callLLM() içine doğrudan yaz;
//      anahtarı `supabase secrets set GEMINI_API_KEY=...` ile ver.
//   LLM_URL yoksa aşağıdaki anahtar kelime yedeği çalışır (şu anki mobil davranışın aynısı).
import { getUser, json, preflight, readJson, todayTr } from "../_shared/util.ts";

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
type EventLite = {
  id: number; name: string; category: string; venue: string; district: string;
  date: string; time: string; price: number; tags: string[];
  student_discount: boolean; accessible: boolean; age_limit: number | null;
};
type LlmInput = {
  user_id: string; message: string; history: unknown[];
  today: string; profile: UserProfile; events: EventLite[];
};
type Answer = { reply: string; event_ids: number[] };

const ALL_CATEGORIES = ["KONSER", "TIYATRO", "SPOR", "SERGI", "FESTIVAL", "ATOLYE", "STANDUP"];

function calcAge(today: string, birthDate: string | null, birthYear: number | null): number | null {
  const ref = birthDate ?? (birthYear !== null ? `${birthYear}-12-31` : null);
  if (!ref) return null;
  const [ty, tm, td] = today.split("-").map(Number);
  const [by, bm, bd] = ref.slice(0, 10).split("-").map(Number);
  let age = ty - by;
  if (tm < bm || (tm === bm && td < bd)) age--;
  return age;
}

async function callLLM(input: LlmInput): Promise<Answer | null> {
  const url = Deno.env.get("LLM_URL");
  if (!url) return null;
  const res = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${Deno.env.get("LLM_TOKEN") ?? ""}` },
    body: JSON.stringify(input),
    signal: AbortSignal.timeout(20000),
  });
  if (!res.ok) throw new Error(`llm ${res.status}`);
  const body = await res.json();
  if (typeof body?.reply !== "string") return null;
  return { reply: body.reply, event_ids: Array.isArray(body.event_ids) ? body.event_ids.map(Number) : [] };
}

// ---------------- Anahtar kelime yedeği ----------------
const CATEGORY_WORDS: Record<string, string[]> = {
  KONSER: ["konser", "müzik", "muzik", "caz", "rock", "canlı"],
  TIYATRO: ["tiyatro", "oyun", "sahne"],
  SPOR: ["spor", "maç", "mac", "futbol", "basketbol", "koşu"],
  SERGI: ["sergi", "müze", "muze", "sanat", "fotoğraf"],
  FESTIVAL: ["festival"],
  ATOLYE: ["atölye", "atolye", "kurs", "workshop"],
  STANDUP: ["stand-up", "standup", "stand up", "komedi"],
};

function addDays(iso: string, n: number): string {
  const d = new Date(iso + "T00:00:00Z");
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}

function fallbackFilters(message: string, today: string) {
  const m = message.toLocaleLowerCase("tr-TR");
  const categories = Object.entries(CATEGORY_WORDS)
    .filter(([, words]) => words.some((w) => m.includes(w)))
    .map(([c]) => c);
  let from: string | null = null, to: string | null = null, when = "";
  if (m.includes("bugün") || m.includes("bu akşam") || m.includes("bu gece")) {
    from = to = today; when = "bugün";
  } else if (m.includes("yarın")) {
    from = to = addDays(today, 1); when = "yarın";
  } else if (m.includes("hafta sonu") || m.includes("haftasonu")) {
    const dow = new Date(today + "T00:00:00Z").getUTCDay(); // 0 pazar, 6 cumartesi
    const sat = dow === 0 ? addDays(today, -1) : addDays(today, (6 - dow) % 7);
    from = dow === 0 ? today : sat; to = addDays(sat, 1); when = "bu hafta sonu";
  } else if (m.includes("bu hafta")) {
    from = today; to = addDays(today, 7); when = "bu hafta";
  }
  const free = m.includes("ücretsiz") || m.includes("bedava") || m.includes("ucuz");
  const tag = m.match(/#([\p{L}0-9_]+)/u)?.[1] ?? null;
  return { categories, from, to, when, free, tag };
}

Deno.serve(async (req) => {
  const opt = preflight(req);
  if (opt) return opt;
  if (req.method !== "POST") return json({ error: "METHOD_NOT_ALLOWED" }, 405);
  const auth = await getUser(req);
  if (!auth) return json({ error: "NOT_AUTHENTICATED" }, 401);
  const body = await readJson(req);
  const message = String(body.message ?? "").trim().slice(0, 1000);
  if (!message) return json({ error: "EMPTY_MESSAGE" }, 400);
  const history = Array.isArray(body.history) ? body.history.slice(-10) : [];
  const today = todayTr();

  const { data: p } = await auth.client
    .from("profiles")
    .select("interests, interest_tags, disliked_categories, budget_min, budget_max, free_time, birth_date, birth_year, is_student, prefers_accessible")
    .eq("id", auth.user.id)
    .single();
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

  // Yaklaşan en fazla 100 etkinlik: üç sert filtre (sevilmeyen kategori, bütçe, yaş; yaş search_events'te uygulanır)
  const dislikedSet = new Set(userProfile.disliked_categories);
  const allowedCategories = ALL_CATEGORIES.filter((c) => !dislikedSet.has(c));
  let upcoming: EventLite[] = [];
  if (allowedCategories.length > 0) {
    const rpcParams: Record<string, unknown> = { p_limit: 100 };
    if (dislikedSet.size > 0) rpcParams.p_categories = allowedCategories;
    if (userProfile.budget_max !== null) rpcParams.p_max_price = userProfile.budget_max;
    const { data } = await auth.client.rpc("search_events", rpcParams);
    upcoming = (data ?? []) as EventLite[];
  }
  const events: EventLite[] = upcoming.map((e) => ({
    id: e.id, name: e.name, category: e.category, venue: e.venue, district: e.district,
    date: e.date, time: e.time, price: e.price, tags: e.tags,
    student_discount: Boolean(e.student_discount), accessible: Boolean(e.accessible),
    age_limit: typeof e.age_limit === "number" ? e.age_limit : null,
  }));
  const valid = new Set(events.map((e) => e.id));

  try {
    const ans = await callLLM({
      user_id: auth.user.id, message, history, today, profile: userProfile, events,
    });
    if (ans) {
      const ids = [...new Set(ans.event_ids)].filter((id) => valid.has(id)).slice(0, 3);
      return json({ reply: ans.reply, event_ids: ids, source: "llm" });
    }
  } catch (e) {
    console.error("LLM hatası, yedeğe geçiliyor:", e);
  }

  // Yedek: anahtar kelimeyle filtre
  const f = fallbackFilters(message, today);
  const { data: found } = await auth.client.rpc("search_events", {
    p_query: f.tag ? `#${f.tag}` : null,
    p_categories: f.categories.length ? f.categories : (userProfile.interests.length ? userProfile.interests : null),
    p_date_from: f.from,
    p_date_to: f.to,
    p_free_only: f.free,
    p_limit: 3,
  });
  const ids = (found ?? []).map((e: EventLite) => e.id).slice(0, 3);
  const parts = [f.when, f.free ? "ücretsiz" : ""].filter(Boolean).join(" ");
  const reply = ids.length
    ? `${parts ? parts.charAt(0).toLocaleUpperCase("tr-TR") + parts.slice(1) + " için" : "Senin için"} şu etkinlikleri buldum:`
    : "Aradığın kriterlere uyan bir etkinlik bulamadım. Farklı bir tarih ya da kategori deneyebilirsin.";
  return json({ reply, event_ids: ids, source: "fallback" });
});
