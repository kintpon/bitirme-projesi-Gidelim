"""Adım 4: değerlendirme. Zamana göre bölme (%80/10/10), precision/recall/nDCG@5,10, kategori kapsamı.
Karşılaştırma: popülerlik, SQL yedek önerici (recommend_events'in Python karşılığı), two-tower, two-tower+bonus+MMR.

Çalıştırma: python evaluate.py  -> ../docs/YANKI_OLCUMLER.md (3 seed ortalaması ± std)
"""
import json
import sys

import numpy as np

from ranking import add_bonus, bonus_parts, load_model, mmr_lists, model_scores
from recsys_data import CATS, Data, metrics, top_lists
from two_tower import train

SHOW = ("precision@5", "recall@5", "ndcg@5", "precision@10", "recall@10", "ndcg@10", "cat_coverage@10")


def sql_fallback(D, cutoff, cand, users):
    """backend recommend_events: kategori +2, etiket kesişimi +3, ln(1+kategori etkileşimi), 0.3*ln(1+going);
    kategori içi sıraya -1.75 ceza."""
    d = D.it[(D.it.created_at < cutoff) & (D.it.action != "UNGOING")]
    aff = np.zeros((D.U, len(CATS)))
    np.add.at(aff, (d.u.to_numpy(), D.ev_cat[d.e.to_numpy()]), 1)
    g = D.it[(D.it.created_at < cutoff) & (D.it.action == "GOING")]
    gc = np.bincount(g.e, minlength=D.E)
    from recsys_data import arr, multihot
    inter = multihot([arr(x) for x in D.pr.interests], CATS) > 0
    tag = (multihot(D.pr_tags_l, D.tags) @ multihot(D.ev_tags_l, D.tags).T) > 0
    base = 2.0 * inter[:, D.ev_cat] + 3.0 * tag + np.log1p(aff)[:, D.ev_cat] + 0.3 * np.log1p(gc)[None, :]
    S = np.full((D.U, D.E), -np.inf)
    for u in users:
        idx = np.flatnonzero(cand[u])
        rn = np.zeros(len(idx))
        for c in range(len(CATS)):
            m = np.flatnonzero(D.ev_cat[idx] == c)
            order = m[np.argsort(-base[u, idx[m]], kind="stable")]
            rn[order] = np.arange(len(order))
        S[u, idx] = base[u, idx] - 1.75 * rn
    return S


def run(D, name, rk, seeds=(0, 1, 2)):
    W, cand, rel = D.window(name)
    cut = D.t_val if name == "val" else D.t_test
    users = np.flatnonzero(rel.any(1))
    ev = lambda lists: metrics(lists, rel, D.ev_cat)
    out = {"popülerlik": [ev(top_lists(np.tile(D.popularity(cut), (D.U, 1)), cand, users, 10))],
           "SQL yedek": [ev(top_lists(sql_fallback(D, cut, cand, users), cand, users, 10))],
           "two-tower": [], "two-tower + bonus + MMR": []}
    parts = bonus_parts(D)
    for sd in seeds:
        model, uf, ef, _ = rk[sd]
        S, V = model_scores(model, uf, ef, W)
        out["two-tower"].append(ev(top_lists(S, cand, users, 10)))
        out["two-tower + bonus + MMR"].append(ev(mmr_lists(add_bonus(S, parts, rk["coef"]), cand, users, V, rk["lam"])))
    return out, len(users), int(cand[users].sum(1).mean())


def table(res, n, ncand):
    lines = [f"{n} kullanıcı, kullanıcı başına ortalama {ncand} aday\n", "| yöntem | " + " | ".join(SHOW) + " |",
             "|---|" + "---|" * len(SHOW)]
    for name, ms in res.items():
        cells = []
        for k in SHOW:
            v = np.array([m[k] for m in ms])
            cells.append(f"{v.mean():.3f}" + (f" ±{v.std():.3f}" if len(v) > 1 else ""))
        lines.append(f"| {name} | " + " | ".join(cells) + " |")
    return "\n".join(lines)


if __name__ == "__main__":
    D = Data()
    cfg = json.load(open("models/ranking.json"))
    rk = {"coef": cfg["bonus"], "lam": cfg["lambda"]}
    for sd in (0, 1, 2):
        model, uf, ef, ep = train(D, seed=sd, log=lambda *a: None)
        rk[sd] = (model, uf, ef, ep)
        print(f"seed {sd}: en iyi epoch {ep}")
    md = ["# Öneri modeli ölçümleri (sentetik veri, zamana göre bölme)\n",
          f"Bonus katsayıları ve λ seed 0 modeliyle doğrulamada ayarlandı: {cfg}. Model sonuçları 3 seed ortalaması ± std.\n"]
    for name, title in (("val", "Doğrulama (%80-90 eğitim sonrası)"), ("test", "Test (son %10)")):
        res, n, nc = run(D, name, rk)
        md += [f"## {title}\n", table(res, n, nc), ""]
    open("../docs/YANKI_OLCUMLER.md", "w").write("\n".join(md))
    print("\n".join(md))
