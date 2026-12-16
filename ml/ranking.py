"""Adım 3: sıralama bonusları + MMR + cold-start (rapor 3.7.3, Algoritma 4).

Çalıştırma: python ranking.py  -> katsayıları doğrulamada ayarlar, models/ranking.json yazar.
"""
import json
import sys
from pathlib import Path

import numpy as np
import torch

from recsys_data import Data, CATS, metrics, multihot, top_lists
from two_tower import TwoTower, to_t

KEYS = ("tag", "slot", "acc", "stu")


def load_model(D, path="models/two_tower.pt"):
    ck = torch.load(path)
    model = TwoTower(*ck["dims"])
    model.load_state_dict(ck["state"])
    model.eval()
    pop = D.popularity(D.t_val)
    return model, torch.as_tensor(D.user_features()), to_t(D.event_features(pop)), pop


@torch.no_grad()
def model_scores(model, uf, ef, W):
    V = model.event_vecs(ef)
    W = torch.as_tensor(W)
    hist = (W @ V) / W.abs().sum(1, keepdim=True).clamp(min=1)
    return (model.user_vecs(uf, hist) @ V.T).numpy(), V.numpy()


def bonus_parts(D):
    """[U,E] 0/1 eşleşme matrisleri: etiket, boş zaman dilimi, erişilebilirlik, öğrenci indirimi."""
    ut, et = multihot(D.pr_tags_l, D.tags), multihot(D.ev_tags_l, D.tags)
    from recsys_data import arr, SLOTS
    ft = multihot([arr(x) for x in D.pr.free_time], SLOTS)
    return dict(tag=(ut @ et.T > 0), slot=ft[:, D.ev_slot] > 0,
                acc=D.pr.prefers_accessible.to_numpy()[:, None] & D.ev.accessible.to_numpy()[None, :],
                stu=D.pr.is_student.to_numpy()[:, None] & D.ev.student_discount.to_numpy()[None, :])


def add_bonus(S, parts, coef):
    return S + sum(coef[k] * parts[k] for k in KEYS)


def mmr(s, cand_idx, sim_fn, lam, k=10, pool=40):
    """Maksimal marjinal ilgi: lam*ilgi - (1-lam)*seçilenlere en yüksek benzerlik."""
    idx = cand_idx[np.argsort(-s[cand_idx], kind="stable")[:pool]]
    if len(idx) == 0:
        return idx
    rel = s[idx]
    rel = (rel - rel.min()) / (rel.max() - rel.min() + 1e-9)
    sim = sim_fn(idx)
    chosen, mx = [0], sim[0].copy()
    while len(chosen) < min(k, len(idx)):
        m = lam * rel - (1 - lam) * mx
        m[chosen] = -np.inf
        j = int(np.argmax(m))
        chosen.append(j)
        mx = np.maximum(mx, sim[j])
    return idx[chosen]


def mmr_lists(S, cand, users, V, lam, k=10):
    sim_fn = lambda idx: V[idx] @ V[idx].T
    return {u: mmr(S[u], np.flatnonzero(cand[u]), sim_fn, lam, k) for u in users}


def cold_start(D, pop, cand_row, k=10, lam=0.7, T=None):
    """Geçmişi, ilgi alanı ve etiketi olmayan kullanıcı: popüler + yakın tarihli, farklı kategorilerden."""
    idx = np.flatnonzero(cand_row)
    days = (D.ev_dt[idx] - np.datetime64(T)) / np.timedelta64(1, "D")
    p = np.log1p(pop[idx])
    s = np.zeros(len(D.ev_dt))
    s[idx] = 0.5 * p / (p.max() + 1e-9) + 0.5 * np.clip(1 - days / 30, 0, 1)
    cat = D.ev_cat
    return mmr(s, idx, lambda i: (cat[i][:, None] == cat[i][None, :]).astype(float), lam, k)


def tune(D, model, uf, ef, log=print):
    """Doğrulama nDCG@10'a göre koordinat-koordinat bonus ayarı, sonra λ taraması."""
    W, cand, rel = D.window("val")
    S, V = model_scores(model, uf, ef, W)
    parts, users = bonus_parts(D), np.flatnonzero(rel.any(1))
    ev = lambda lists: metrics(lists, rel, D.ev_cat)
    coef = {k: 0.0 for k in KEYS}
    best = ev(top_lists(S, cand, users, 10))["ndcg@10"]
    log(f"bonussuz val nDCG@10 {best:.4f}")
    for k in KEYS:
        for v in (0.02, 0.05, 0.1, 0.2, 0.3):
            c = dict(coef, **{k: v})
            n = ev(top_lists(add_bonus(S, parts, c), cand, users, 10))["ndcg@10"]
            if n > best:
                best, coef = n, c
        log(f"  {k}: {coef[k]}  (nDCG@10 {best:.4f})")
    Sb = add_bonus(S, parts, coef)
    table = {}
    for lam in (1.0, 0.9, 0.8, 0.7, 0.6, 0.5):
        m = ev(mmr_lists(Sb, cand, users, V, lam))
        table[lam] = m
        log(f"  λ={lam}: nDCG@10 {m['ndcg@10']:.4f}  recall@10 {m['recall@10']:.4f}  kategori kapsamı@10 {m['cat_coverage@10']:.3f}")
    lam = max((l for l in table if l < 1.0), key=lambda l: table[l]["ndcg@10"])  # MMR açık kalsın
    return coef, lam, table


if __name__ == "__main__":
    D = Data()
    model, uf, ef, pop = load_model(D)
    coef, lam, _ = tune(D, model, uf, ef)
    Path("models").mkdir(exist_ok=True)
    json.dump({"bonus": coef, "lambda": lam}, open("models/ranking.json", "w"), indent=1)
    print("seçilen:", coef, "λ =", lam)
    for name in ("val", "test"):
        W, cand, rel = D.window(name)
        S, V = model_scores(model, uf, ef, W)
        users = np.flatnonzero(rel.any(1))
        base = metrics(top_lists(S, cand, users, 10), rel, D.ev_cat)
        full = metrics(mmr_lists(add_bonus(S, bonus_parts(D), coef), cand, users, V, lam), rel, D.ev_cat)
        pick = lambda m: {k: round(m[k], 3) for k in ("precision@10", "recall@10", "ndcg@10", "cat_coverage@10")}
        print(name, "model:", pick(base), "\n    + bonus + MMR:", pick(full), "n_users", base["n_users"])
    # cold-start: val kesiminde geçmişi olan kullanıcıların geçmişi silinerek simüle edilir (veride hepsi geçmişli)
    W, cand, rel = D.window("val")
    S0, V = model_scores(model, uf, ef, np.zeros_like(W))
    cu = list(np.flatnonzero(rel.any(1)))
    prof = metrics(top_lists(S0, cand, cu, 10), rel, D.ev_cat)
    fb = metrics({u: cold_start(D, pop, cand[u], 10, lam, D.t_val) for u in cu}, rel, D.ev_cat)
    pp = metrics(top_lists(np.tile(pop, (D.U, 1)), cand, cu, 10), rel, D.ev_cat)
    f = lambda m: {k: round(m[k], 3) for k in ("recall@10", "ndcg@10", "cat_coverage@10")}
    print(f"cold-start simülasyonu (val, {len(cu)} kullanıcı, geçmiş silindi):\n  profilden model {f(prof)}\n  popüler+yakın yedek {f(fb)}\n  saf popülerlik {f(pp)}")
