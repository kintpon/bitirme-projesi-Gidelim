"""Elle yazılmış örnekleri doğrulayıp llm_data/handwritten.jsonl'a yazar.
Çalıştırma: python llm_data/build_handwritten.py"""
import json
import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from hand_filters import X
from hand_tags import Y
from schema import CATS, SUBTAGS, filt

rows = []
for today, msg, lang, kw in X:
    out = filt(today, **kw)
    for c in out["categories"]:
        assert c in SUBTAGS, c
    allowed = {t for c in out["categories"] for t in SUBTAGS[c]} or {t for v in SUBTAGS.values() for t in v}
    assert set(out["tags"]) <= allowed, (msg, out["tags"])
    assert not (out["date_from"] and out["date_to"]) or out["date_from"] <= out["date_to"], msg
    rows.append({"task": "filter", "lang": lang, "today": today, "message": msg, "output": out})
for name, desc, lang, cat, tags in Y:
    c = CATS[cat]
    assert set(tags) <= set(SUBTAGS[c]), (name, tags)
    rows.append({"task": "tag", "lang": lang, "name": name, "description": desc, "output": {"category": c, "tags": tags}})
assert len({json.dumps({k: v for k, v in r.items() if k != "output"}, ensure_ascii=False) for r in rows}) == len(rows), "tekrar var"
p = Path(__file__).parent / "handwritten.jsonl"
p.write_text("\n".join(json.dumps(r, ensure_ascii=False) for r in rows) + "\n", encoding="utf-8")
print(len(rows), "örnek", dict(Counter((r["task"], r["lang"]) for r in rows)))
