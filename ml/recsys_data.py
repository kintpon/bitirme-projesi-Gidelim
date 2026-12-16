"""Öneri modeli için veri, özellik, zaman bölmesi ve metrikler (rapor 3.7.3 / 3.7.5).

Bölme: global zamana göre ilk %80 eğitim, sonraki %10 doğrulama, son %10 test.
Geçmiş (history) ağırlıkları sadece ilgili kesim zamanından önceki satırlardan hesaplanır.
"""
import numpy as np
import pandas as pd

CATS = ["KONSER", "TIYATRO", "SPOR", "SERGI", "FESTIVAL", "ATOLYE", "STANDUP"]
SLOTS = ["WEEKDAY_DAY", "WEEKDAY_EVENING", "WEEKEND_DAY", "WEEKEND_EVENING"]


def arr(s):
    if isinstance(s, (list, tuple)):          # Supabase JSON dizisi
        return [str(x) for x in s]
    s = str(s).strip("{}")
    return [x for x in s.split(",") if x] if s != "nan" else []


def multihot(lists, vocab):
    idx = {v: i for i, v in enumerate(vocab)}
    m = np.zeros((len(lists), len(vocab)), np.float32)
    for r, xs in enumerate(lists):
        for x in xs:
            if x in idx:
                m[r, idx[x]] = 1
    return m


class Data:
    def __init__(self, d="data", q_val=0.8, q_test=0.9, frames=None, vocab=None):
        """frames=(events, profiles, interactions) verilirse CSV yerine onlar kullanılır (Supabase).
        vocab=(tags, districts) verilirse sözlük modelden gelir; sözlükte olmayan semt/kategori -1 (bilinmeyen) olur."""
        ev, pr, it = frames if frames is not None else (
            pd.read_csv(f"{d}/events.csv"), pd.read_csv(f"{d}/profiles.csv"), pd.read_csv(f"{d}/interactions.csv"))
        self.ev, self.pr = ev, pr
        self.E, self.U = len(ev), len(pr)
        e_idx = {i: k for k, i in enumerate(ev.id)}
        u_idx = {i: k for k, i in enumerate(pr.user_id)}
        it["u"] = it.user_id.map(u_idx)
        it["e"] = it.event_id.map(e_idx)
        it["created_at"] = pd.to_datetime(it.created_at)
        for c in ("attended",):
            it[c] = it[c].map({True: 1.0, False: 0.0, "True": 1.0, "False": 0.0})
        self.it = it
        self.t_val = it.created_at.quantile(q_val)
        self.t_test = it.created_at.quantile(q_test)
        # etkinlik
        self.ev_dt = pd.to_datetime(ev.date + " " + ev.time.astype(str)).to_numpy()
        self.ev_cat = ev.category.map({c: i for i, c in enumerate(CATS)}).fillna(-1).astype(int).to_numpy()
        self.districts = list(vocab[1]) if vocab else sorted(ev.district.unique())
        self.ev_dist = ev.district.map({d_: i for i, d_ in enumerate(self.districts)}).fillna(-1).astype(int).to_numpy()
        dt = pd.to_datetime(ev.date + " " + ev.time.astype(str))
        self.ev_dow = dt.dt.dayofweek.to_numpy()
        self.ev_slot = (np.where(self.ev_dow >= 5, 2, 0) + (dt.dt.hour.to_numpy() >= 17)).astype(int)
        self.ev_tags_l = [arr(t) for t in ev.tags]
        self.pr_tags_l = [arr(t) for t in pr.interest_tags]
        self.tags = list(vocab[0]) if vocab else sorted({t for xs in self.ev_tags_l + self.pr_tags_l for t in xs})
        self.ev_age = ev.age_limit.fillna(0).to_numpy()
        # kesin filtre matrisi (dislikes, bütçe, yaş) — uygulamadaki backend filtresiyle aynı
        # (boş alan: o filtre yok; yaş bilinmiyorsa 0 kabul edilir -> yaş sınırlı etkinlik elenir, backend v3 ile aynı)
        dis = np.hstack([multihot([arr(x) for x in pr.dislikes], CATS) > 0, np.zeros((len(pr), 1), bool)])
        age = pr.age.fillna(0).to_numpy()
        self.allowed = (~dis[:, self.ev_cat]                       # bilinmeyen kategori (-1) son sütuna (False) düşer
                        & (ev.price.to_numpy()[None, :] <= pr.budget_max.fillna(np.inf).to_numpy()[:, None])
                        & (self.ev_age[None, :] <= age[:, None]))

    # ---------- özellikler ----------
    def user_features(self):
        pr = self.pr
        fill = lambda s, v: s.fillna(s.mean()).fillna(v)          # boş profil alanı: ortalama
        num = np.stack([np.log1p(fill(pr.budget_min, 0)) / 8, np.log1p(fill(pr.budget_max, 600)) / 8, fill(pr.age, 30) / 60,
                        pr.is_student.astype(float), pr.prefers_accessible.astype(float)], 1)
        return np.hstack([multihot([arr(x) for x in pr.interests], CATS),
                          multihot([arr(x) for x in pr.dislikes], CATS),
                          multihot(self.pr_tags_l, self.tags),
                          multihot([arr(x) for x in pr.free_time], SLOTS), num]).astype(np.float32)

    def popularity(self, cutoff):
        d = self.it[(self.it.created_at < cutoff) & self.it.action.isin(["CLICK", "GOING"])]
        return np.bincount(d.e, minlength=self.E).astype(np.float32)

    def event_features(self, pop):
        ev = self.ev
        num = np.stack([np.log1p(ev.price) / 8, (ev.price == 0).astype(float), ev.student_discount.astype(float),
                        ev.accessible.astype(float), self.ev_age / 18, ev.age_limit.notna().astype(float),
                        np.log1p(pop) / 4], 1).astype(np.float32)
        return dict(cat=self.ev_cat, dist=self.ev_dist, dow=self.ev_dow, slot=self.ev_slot,
                    tags=multihot(self.ev_tags_l, self.tags), num=num)

    # ---------- geçmiş ağırlıkları ----------
    def weights(self, cutoff):
        """[U,E] en güçlü sinyal ağırlığı: VIEW 1, CLICK 2, GOING 3, katıldı 4, katıldı+puan>=4 -> 5,
        puan<=2 -> -2, UNGOING -> -1. Katılım/puan sadece etkinlik kesimden önce bittiyse bilinir."""
        d = self.it[self.it.created_at < cutoff]
        d = d.assign(s=d.action.map({"VIEW": 1, "CLICK": 2, "GOING": 3, "UNGOING": 0}),
                     ung=d.action == "UNGOING", gg=d.action == "GOING")
        g = d.groupby(["u", "e"]).agg(s=("s", "max"), ung=("ung", "any"), gg=("gg", "any"),
                                      att=("attended", "first"), rt=("rating", "first"))
        u, e = g.index.get_level_values(0).to_numpy(), g.index.get_level_values(1).to_numpy()
        past = self.ev_dt[e] < np.datetime64(cutoff)
        att, rt, ung = g.att.to_numpy(float), g.rt.to_numpy(float), g.ung.to_numpy()
        with np.errstate(invalid="ignore"):
            w = g.s.to_numpy(float)
            w = np.where(past & (att == 1), np.maximum(w, 4), w)
            w = np.where(past & (rt >= 4), 5, w)
            w = np.where(ung, -1, w)
            w = np.where(past & (rt <= 2), -2, w)
        W = np.zeros((self.U, self.E), np.float32)
        going = np.zeros((self.U, self.E), bool)
        W[u, e] = w
        going[u, e] = g.gg.to_numpy() & ~ung
        return W, going

    # ---------- değerlendirme ----------
    def relevant(self, lo, hi):
        d = self.it[(self.it.created_at >= lo) & (self.it.created_at < hi) & self.it.action.isin(["CLICK", "GOING"])]
        R = np.zeros((self.U, self.E), bool)
        R[d.u, d.e] = True
        return R

    def candidates(self, T, going):
        """T anında adaylar: gelecekteki, kesin filtreden geçen, kullanıcının GOING demediği etkinlikler."""
        return self.allowed & (self.ev_dt >= np.datetime64(T))[None, :] & ~going

    def window(self, name):
        """name='val': geçmiş<t_val, hedef [t_val,t_test); 'test': geçmiş<t_test, hedef [t_test,son]."""
        lo, hi = (self.t_val, self.t_test) if name == "val" else (self.t_test, self.it.created_at.max() + pd.Timedelta(1, "s"))
        W, going = self.weights(lo)
        cand = self.candidates(lo, going)
        rel = self.relevant(lo, hi) & cand
        return W, cand, rel


def top_lists(scores, cand, users, k=10):
    out = {}
    for u in users:
        s = np.where(cand[u], scores[u], -np.inf)
        o = np.argsort(-s, kind="stable")[:k]
        out[u] = o[np.isfinite(s[o])]
    return out


def metrics(lists, rel, ev_cat, ks=(5, 10)):
    res = {f"{m}@{k}": [] for m in ("precision", "recall", "ndcg", "cat_coverage") for k in ks}
    for u, order in lists.items():
        n = rel[u].sum()
        if n == 0:
            continue
        for k in ks:
            top = order[:k]
            hit = rel[u, top]
            h = hit.sum()
            dcg = (hit / np.log2(np.arange(2, len(top) + 2))).sum()
            idcg = (1 / np.log2(np.arange(2, min(n, k) + 2))).sum()
            res[f"precision@{k}"].append(h / k)
            res[f"recall@{k}"].append(h / n)
            res[f"ndcg@{k}"].append(dcg / idcg)
            res[f"cat_coverage@{k}"].append(len(set(ev_cat[top])) / len(CATS))
    out = {m: float(np.mean(v)) for m, v in res.items() if v}
    out["n_users"] = len(res["recall@10"])
    return out
