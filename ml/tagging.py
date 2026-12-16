"""Adım 12: otomatik etiketleme + ekip onayı (CSV ile, karar). Öneri yayından önce bir ekip üyesince onaylanır.

1) python tagging.py suggest etkinlikler.csv            -> etiket_onerileri.csv (onay sütunu boş)
2) Ekip üyesi CSV'de `onay` sütununa evet/hayır yazar, gerekirse onaylanan_kategori/onaylanan_etiketler'i düzeltir,
   `onaylayan`a adını yazar.
3) python tagging.py apply etiket_onerileri.csv etkinlikler.csv -> etkinlikler_etiketli.csv (sadece onaylananlar
   değişir; Supabase Table Editor'e CSV olarak içe aktarılır, backend/README.md).
Girdi CSV backend/events_template.csv biçimindedir. LLM_BASE/LLM_ADAPTER verilirse LLM, yoksa anahtar kelime kullanılır.
"""
import csv
import sys

import assistant
from llm_common import CATS, messages, parse, rule_tag
from llm_data.schema import SUBTAGS

YES = {"evet", "e", "yes", "y", "1", "true", "onay"}


def arr(s):
    return [x.strip() for x in (s or "").strip("{}").split(",") if x.strip()]


def suggest(name, desc):
    """-> (kategori, etiketler, kaynak). Sözlük dışı kategori/etiketler elenir."""
    out, src = None, "keyword"
    if assistant.LLM:
        out, src = parse(assistant.generate(messages({"task": "tag", "name": name, "description": desc}), 80)), "llm"
    if not out or out.get("category") not in CATS:
        out, src = rule_tag(name, desc), "keyword"
    cat = out.get("category")
    tags = [t for t in (out.get("tags") or []) if cat in SUBTAGS and t in SUBTAGS[cat]]
    return cat, tags, src


def cmd_suggest(path, out="etiket_onerileri.csv"):
    assistant.load_llm()
    rows = list(csv.DictReader(open(path, encoding="utf-8-sig")))
    with open(out, "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["satir", "name", "description", "mevcut_kategori", "mevcut_etiketler", "onerilen_kategori",
                    "onerilen_etiketler", "kaynak", "onay", "onaylanan_kategori", "onaylanan_etiketler", "onaylayan"])
        for i, r in enumerate(rows):
            cat, tags, src = suggest(r["name"], r.get("description", ""))
            tg = "{" + ",".join(tags) + "}"
            w.writerow([i, r["name"], r.get("description", ""), r.get("category", ""), r.get("tags", ""), cat or "", tg,
                        src, "", cat or "", tg, ""])
    print(f"{len(rows)} öneri -> {out}")


def cmd_apply(sugg_path, events_path, out="etkinlikler_etiketli.csv"):
    events = list(csv.DictReader(open(events_path, encoding="utf-8-sig")))
    n = 0
    for s in csv.DictReader(open(sugg_path, encoding="utf-8-sig")):
        if s["onay"].strip().lower() not in YES:
            continue
        cat = s["onaylanan_kategori"].strip()
        if cat not in CATS or not s["onaylayan"].strip():
            print(f"satır {s['satir']}: geçersiz kategori ya da onaylayan boş, atlandı")
            continue
        e = events[int(s["satir"])]
        e["category"] = cat
        e["tags"] = "{" + ",".join(sorted(set(arr(e.get("tags"))) | set(arr(s["onaylanan_etiketler"])))) + "}"
        n += 1
    with open(out, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(events[0].keys()))
        w.writeheader()
        w.writerows(events)
    print(f"{n} etkinlik güncellendi -> {out}")


if __name__ == "__main__":
    {"suggest": cmd_suggest, "apply": cmd_apply}[sys.argv[1]](*sys.argv[2:])
