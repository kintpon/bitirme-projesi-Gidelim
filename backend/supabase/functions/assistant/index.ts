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
//        POST { "user_id", "message", "history", "interests", "today",
//               "events": [ {id,name,category,venue,district,date,time,price,tags}, ... ] }
//      ve { "reply": "...", "event_ids": [...] } bekler.
//   b) Dış API (Gemini/OpenAI vb.) kullanacaksan callLLM() içine doğrudan yaz;
//      anahtarı `supabase secrets set GEMINI_API_KEY=...` ile ver.
//   LLM_URL yoksa aşağıdaki anahtar kelime yedeği çalışır (şu anki mobil davranışın aynısı).
import { getUser, json, preflight, readJson, todayTr } from "../_shared/util.ts";

type EventLite = {
  id: number; name: string; category: string; venue: string; district: string;
  date: string; time: string; price: number; tags: string[];
  student_discount: boolean; accessible: boolean;
};
type LlmInput = {
  user_id: string; message: string; history: unknown[]; interests: string[];
  interest_tags: string[]; today: string; events: EventLite[];
};
type Answer = { reply: string; event_ids: number[] };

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

  const { data: profile } = await auth.client
    .from("profiles")
    .select("interests, interest_tags")
    .eq("id", auth.user.id)
    .single();
  const interests = (profile?.interests as string[]) ?? [];
  const interestTags = (profile?.interest_tags as string[]) ?? [];

  // Yaklaşan etkinlikler (LLM'e bağlam olarak ve doğrulama için)
  const { data: upcoming } = await auth.client.rpc("search_events", { p_limit: 100 });
  const events: EventLite[] = (upcoming ?? []).map((e: EventLite) => ({
    id: e.id, name: e.name, category: e.category, venue: e.venue, district: e.district,
    date: e.date, time: e.time, price: e.price, tags: e.tags,
    student_discount: Boolean(e.student_discount), accessible: Boolean(e.accessible),
  }));
  const valid = new Set(events.map((e) => e.id));

  try {
    const ans = await callLLM({
      user_id: auth.user.id, message, history, interests, interest_tags: interestTags, today, events,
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
    p_categories: f.categories.length ? f.categories : (interests.length ? interests : null),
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
