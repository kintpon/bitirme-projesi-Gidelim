"""Adım 8: 1.000 örnek = 291 elle + 263 doğrudan çeşitleme (gen_filters/gen_tags) + şablon; 80/10/10 böl.
Test = sadece elle yazılanlar (görev+dil oranında tabakalı 100). Çalıştırma: python llm_data/make_splits.py"""
import json
import random
import sys
from collections import Counter
from pathlib import Path

HERE = Path(__file__).parent
sys.path.insert(0, str(HERE))
import gen_filters
import gen_tags
import gen_template
from schema import CATS, SUBTAGS, filt

TOTAL, SEED = 1000, 7


def rows_from(fx, tx, source):
    rows = []
    for today, msg, lang, kw in fx:
        out = filt(today, **kw)
        allowed = {t for c in out["categories"] for t in SUBTAGS[c]} or {t for v in SUBTAGS.values() for t in v}
        assert set(out["tags"]) <= allowed, (msg, out["tags"])
        assert not (out["date_from"] and out["date_to"]) or out["date_from"] <= out["date_to"], msg
        rows.append({"task": "filter", "lang": lang, "today": today, "message": msg, "output": out, "source": source})
    for name, desc, lang, cat, tags in tx:
        c = CATS[cat]
        assert set(tags) <= set(SUBTAGS[c]), (name, tags)
        rows.append({"task": "tag", "lang": lang, "name": name, "description": desc,
                     "output": {"category": c, "tags": tags}, "source": source})
    return rows


def key(r):
    return (r.get("today", "") + "|" + (r.get("message") or r["name"] + "|" + r["description"])).lower().strip()


hand = [dict(json.loads(l), source="hand") for l in open(HERE / "handwritten.jsonl", encoding="utf-8")]
direct = rows_from(gen_filters.X, gen_tags.Y, "llm_direct")
rng = random.Random(SEED)
need = TOTAL - len(hand) - len(direct)
nf = round(need * 0.67)
seen = {key(r) for r in hand + direct}
tmpl = [r for r in rows_from(gen_template.gen_filters(nf + 60, rng), gen_template.gen_tags(need - nf + 40, rng), "llm_template")
        if key(r) not in seen]
tf = [r for r in tmpl if r["task"] == "filter"][:nf]
tt = [r for r in tmpl if r["task"] == "tag"][:need - nf]
allrows = hand + direct + tf + tt
assert len({key(r) for r in allrows}) == len(allrows) == TOTAL, len(allrows)

# test: elle yazılanlardan tabakalı 100
groups = {}
for r in hand:
    groups.setdefault((r["task"], r["lang"]), []).append(r)
test = []
for g, rs in sorted(groups.items()):
    rng.shuffle(rs)
    test += rs[:round(len(rs) * 100 / len(hand))]
test = test[:100]
rest = [r for r in allrows if r not in test]
rng.shuffle(rest)
val, train = rest[:100], rest[100:]
for name, part in (("train", train), ("val", val), ("test", test)):
    (HERE / f"{name}.jsonl").write_text("\n".join(json.dumps(r, ensure_ascii=False) for r in part) + "\n", encoding="utf-8")
    print(name, len(part), dict(Counter((r["task"], r["source"]) for r in part)))
