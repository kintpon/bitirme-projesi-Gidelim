"""Two-tower öneri modeli (rapor 3.7.3): MLP 256-128-64, 64 boyutlu normalize vektörler,
sampled softmax + batch içi negatifler + açık negatifler. recall@10 üç epoch iyileşmezse durur.

Çalıştırma: python two_tower.py  ->  models/two_tower.pt
"""
import copy
from pathlib import Path

import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F

from recsys_data import Data, metrics, top_lists, CATS


def mlp(n_in):
    return nn.Sequential(nn.Linear(n_in, 256), nn.ReLU(), nn.Dropout(0.1),
                         nn.Linear(256, 128), nn.ReLU(), nn.Linear(128, 64))


class TwoTower(nn.Module):
    def __init__(self, n_user_feat, n_tags, n_dist, n_num):
        super().__init__()
        self.cat_emb, self.dist_emb = nn.Embedding(len(CATS), 8), nn.Embedding(n_dist, 8)
        self.slot_emb, self.dow_emb = nn.Embedding(4, 4), nn.Embedding(7, 4)
        self.tag_lin = nn.Linear(n_tags, 16, bias=False)
        self.etower = mlp(8 + 8 + 4 + 4 + 16 + n_num)
        self.utower = mlp(n_user_feat + 64)          # profil + geçmiş (ağırlıklı ortalama) vektörü

    @staticmethod
    def emb(layer, idx):
        """-1 (sözlükte olmayan kategori/semt): embedding ortalaması. Eğitimde -1 yok, sonuç değişmez."""
        return torch.where((idx < 0)[:, None], layer.weight.mean(0), layer(idx.clamp(min=0)))

    def event_vecs(self, e):
        x = torch.cat([self.emb(self.cat_emb, e["cat"]), self.emb(self.dist_emb, e["dist"]), self.slot_emb(e["slot"]),
                       self.dow_emb(e["dow"]), self.tag_lin(e["tags"]), e["num"]], 1)
        return F.normalize(self.etower(x), dim=1)

    def user_vecs(self, uf, hist):
        return F.normalize(self.utower(torch.cat([uf, hist], 1)), dim=1)


def to_t(d):
    return {k: (torch.as_tensor(v) if v.dtype.kind in "fb" else torch.as_tensor(v).long()) for k, v in d.items()}


@torch.no_grad()
def score_matrix(model, uf, ef, W):
    model.eval()
    V = model.event_vecs(ef)
    hist = (W @ V) / W.abs().sum(1, keepdim=True).clamp(min=1)
    return (model.user_vecs(uf, hist) @ V.T).numpy()


def evaluate(model, D, uf, ef, name):
    W, cand, rel = D.window(name)
    S = score_matrix(model, uf, ef, torch.as_tensor(W))
    users = np.flatnonzero(rel.any(1))
    return metrics(top_lists(S, cand, users, 10), rel, D.ev_cat)


def train(D, epochs=100, patience=3, bs=32, lr=1e-3, tau=0.1, seed=0, log=print):
    torch.manual_seed(seed)
    rng = np.random.default_rng(seed)
    W, _ = D.weights(D.t_val)
    pop = D.popularity(D.t_val)
    uf, ef = torch.as_tensor(D.user_features()), to_t(D.event_features(pop))
    Wt = torch.as_tensor(W)
    neg = (Wt < 0).float()
    pu, pe = np.nonzero(W >= 2)                       # pozitifler: CLICK / GOING / katıldı
    pw = torch.as_tensor(W[pu, pe] / W[pu, pe].mean())
    pu, pe = torch.as_tensor(pu), torch.as_tensor(pe)
    model = TwoTower(uf.shape[1], ef["tags"].shape[1], len(D.districts), ef["num"].shape[1])
    opt = torch.optim.AdamW(model.parameters(), lr=lr, weight_decay=1e-4)
    best, best_ep, best_state = -1, 0, None
    for ep in range(1, epochs + 1):
        model.train()
        perm = torch.as_tensor(rng.permutation(len(pu)))
        tot = 0.0
        for i in range(0, len(perm), bs):
            b = perm[i:i + bs]
            u, e, w = pu[b], pe[b], pw[b]
            V = model.event_vecs(ef)
            Wu = Wt[u]
            wue = Wu[torch.arange(len(b)), e]
            hist = (Wu @ V - wue[:, None] * V[e]) / (Wu.abs().sum(1) - wue.abs()).clamp(min=1)[:, None]  # hedefi çıkar
            Uv = model.user_vecs(uf[u], hist)
            logits = Uv @ V[e].T / tau                                   # batch içi negatifler
            same = (e[:, None] == e[None, :]) & ~torch.eye(len(b), dtype=torch.bool)
            logits = logits.masked_fill(same, -1e9)
            P = neg[u]
            has = P.sum(1) > 0                                            # açık negatif (puan 1-2 / UNGOING)
            n = torch.multinomial(P + (~has).float()[:, None], 1).squeeze(1)
            nl = ((Uv * V[n]).sum(1) / tau).masked_fill(~has, -1e9)
            loss = (F.cross_entropy(torch.cat([logits, nl[:, None]], 1), torch.arange(len(b)), reduction="none") * w).mean()
            opt.zero_grad()
            loss.backward()
            opt.step()
            tot += loss.item() * len(b)
        m = evaluate(model, D, uf, ef, "val")
        log(f"epoch {ep:3d}  loss {tot / len(perm):.4f}  val recall@10 {m['recall@10']:.4f}  ndcg@10 {m['ndcg@10']:.4f}")
        if m["recall@10"] > best:
            best, best_ep, best_state = m["recall@10"], ep, copy.deepcopy(model.state_dict())
        elif ep - best_ep >= patience:
            log(f"durdu: recall@10 {patience} epoch iyileşmedi; en iyi epoch {best_ep}")
            break
    model.load_state_dict(best_state)
    return model, uf, ef, best_ep


if __name__ == "__main__":
    D = Data()
    print(f"kesimler: val>={D.t_val}  test>={D.t_test}")
    model, uf, ef, ep = train(D)
    print("VAL :", {k: round(v, 4) for k, v in evaluate(model, D, uf, ef, 'val').items()})
    print("TEST:", {k: round(v, 4) for k, v in evaluate(model, D, uf, ef, 'test').items()})
    Path("models").mkdir(exist_ok=True)
    torch.save({"state": model.state_dict(), "best_epoch": ep, "tags": D.tags, "districts": D.districts,
                "dims": (uf.shape[1], ef["tags"].shape[1], len(D.districts), ef["num"].shape[1])}, "models/two_tower.pt")
