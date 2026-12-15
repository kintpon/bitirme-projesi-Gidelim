"""LLM ortak kodu: istem (prompt), JSON ayrıştırma, metrikler ve kurallı karşılaştırma (adım 9-10).
Kurallı filtre = backend/supabase/functions/assistant/index.ts fallbackFilters'ın Python karşılığı."""
import json
import re
from datetime import date, timedelta

CATS = ["KONSER", "TIYATRO", "SPOR", "SERGI", "FESTIVAL", "ATOLYE", "STANDUP"]
FIELDS = ["categories", "date_from", "date_to", "district", "max_price", "free", "student_discount", "accessible", "tags"]
SUBTAGS = "KONSER: rock, pop, rap, caz, elektronik, klasik, türkmüziği, alternatif; TIYATRO: dram, komedi, müzikal, çocuk, opera; " \
          "SPOR: futbol, basketbol, voleybol, tenis, koşu, espor; SERGI: resim, fotoğraf, heykel, dijitalsanat, müze; " \
          "FESTIVAL: müzik, yemek, film, kültürsanat; ATOLYE: elsanatı, yemek, fotoğraf, teknoloji, dans; STANDUP: (etiket yok)"
SYS_FILTER = ("Etkinlik asistanısın. Kullanıcı mesajından arama filtrelerini çıkar ve SADECE JSON döndür: "
              '{"categories": [], "date_from": null, "date_to": null, "district": null, "max_price": null, '
              '"free": false, "student_discount": false, "accessible": false, "tags": []}. '
              f"Kategoriler: {', '.join(CATS)}. Etiketler: {SUBTAGS}. Tarihler YYYY-MM-DD. "
              "Hafta sonu = Cumartesi-Pazar, bu hafta = bugün..bugün+7, gelecek hafta = gelecek Pazartesi-Pazar, bu ay = bugün..ay sonu. "
              "Mesajda olmayan alanı boş bırak.")
SYS_TAG = ("Etkinlik adı ve açıklamasından kategori ve alt tür etiketlerini çıkar, SADECE JSON döndür: "
           '{"category": "...", "tags": []}. ' f"Kategoriler: {', '.join(CATS)}. Etiketler: {SUBTAGS}.")


def messages(r):
    if r["task"] == "filter":
        return [{"role": "system", "content": SYS_FILTER},
                {"role": "user", "content": f"Bugün: {r['today']}\nMesaj: {r['message']}"}]
    return [{"role": "system", "content": SYS_TAG},
            {"role": "user", "content": f"Etkinlik: {r['name']}\nAçıklama: {r['description']}"}]


def target(r):
    return json.dumps(r["output"], ensure_ascii=False)


def parse(text):
    """Model çıktısından ilk JSON nesnesini çıkarır; geçersizse None."""
    m = re.search(r"\{.*\}", text, re.S)
    if not m:
        return None
    try:
        obj = json.loads(m.group(0))
        return obj if isinstance(obj, dict) else None
    except json.JSONDecodeError:
        return None


def _norm(v):
    return sorted(v) if isinstance(v, list) else v


def filter_metrics(preds, golds):
    n = len(golds)
    field = {f: sum(p is not None and _norm(p.get(f, None if f not in ("free", "student_discount", "accessible") else False)) == _norm(g[f])
                    for p, g in zip(preds, golds)) / n for f in FIELDS}
    exact = sum(p is not None and all(_norm(p.get(f)) == _norm(g[f]) for f in FIELDS) for p, g in zip(preds, golds)) / n
    return {"json_valid": sum(p is not None for p in preds) / n, "exact": exact, **{f"acc_{k}": v for k, v in field.items()}}


def tag_metrics(preds, golds):
    n = len(golds)
    cat = sum(p is not None and p.get("category") == g["category"] for p, g in zip(preds, golds)) / n
    tp = fp = fn = 0
    for p, g in zip(preds, golds):
        pt = set(p.get("tags") or []) if p else set()
        gt = set(g["tags"])
        tp, fp, fn = tp + len(pt & gt), fp + len(pt - gt), fn + len(gt - pt)
    pr = tp / (tp + fp) if tp + fp else 0.0
    rc = tp / (tp + fn) if tp + fn else 0.0
    return {"json_valid": sum(p is not None for p in preds) / n, "category_acc": cat, "tag_precision": pr,
            "tag_recall": rc, "tag_f1": 2 * pr * rc / (pr + rc) if pr + rc else 0.0}


# ---------- kurallı karşılaştırma (backend anahtar kelime yedeği) ----------
CATEGORY_WORDS = {
    "KONSER": ["konser", "müzik", "muzik", "caz", "rock", "canlı"], "TIYATRO": ["tiyatro", "oyun", "sahne"],
    "SPOR": ["spor", "maç", "mac", "futbol", "basketbol", "koşu"], "SERGI": ["sergi", "müze", "muze", "sanat", "fotoğraf"],
    "FESTIVAL": ["festival"], "ATOLYE": ["atölye", "atolye", "kurs", "workshop"],
    "STANDUP": ["stand-up", "standup", "stand up", "komedi"],
}


def tr_lower(s):
    return s.replace("I", "ı").replace("İ", "i").lower()


def rule_filter(message, today):
    m = tr_lower(message)
    cats = [c for c, ws in CATEGORY_WORDS.items() if any(w in m for w in ws)]
    t = date.fromisoformat(today)
    f = to = None
    if "bugün" in m or "bu akşam" in m or "bu gece" in m:
        f = to = t
    elif "yarın" in m:
        f = to = t + timedelta(days=1)
    elif "hafta sonu" in m or "haftasonu" in m:
        dow = (t.weekday() + 1) % 7                     # JS getUTCDay: 0 pazar
        sat = t - timedelta(days=1) if dow == 0 else t + timedelta(days=(6 - dow) % 7)
        f, to = (t if dow == 0 else sat), sat + timedelta(days=1)
    elif "bu hafta" in m:
        f, to = t, t + timedelta(days=7)
    free = any(w in m for w in ("ücretsiz", "bedava", "ucuz"))
    tag = re.search(r"#(\w+)", m)
    return {"categories": cats, "date_from": f and f.isoformat(), "date_to": to and to.isoformat(), "district": None,
            "max_price": None, "free": free, "student_discount": False, "accessible": False,
            "tags": [tag.group(1)] if tag else []}


def rule_tag(name, desc):
    m = tr_lower(name + " " + desc)
    cat = next((c for c, ws in CATEGORY_WORDS.items() if any(w in m for w in ws)), None)
    tags = [t.strip() for part in SUBTAGS.split(";") for t in part.split(":")[1].split(",")
            if part.split(":")[0].strip() == cat and t.strip() in m] if cat else []
    return {"category": cat, "tags": tags}
