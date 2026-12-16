"""Yankı ML servisi (FastAPI). RECOMMENDER_URL sözleşmesi: docs/YANKI_MODEL.md bölüm 2.

Çalıştırma:  API_TOKEN=gizli uvicorn service:app --port 8000
Veri kaynağı şimdilik yerel CSV (data/); Supabase bağlantısı sonra eklenecek. Bilinmeyen event id'leri
modelde yok, bu yüzden sıralamanın sonuna adayların kendi sırasıyla eklenir.
"""
import os
import time
from contextlib import asynccontextmanager

import numpy as np
import pandas as pd
import torch
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, model_validator

from ranking import KEYS, bonus_parts, cold_start, load_model, mmr
import json

from recsys_data import CATS, Data, multihot
import assistant
import service_profile as sp

ST = {}


@asynccontextmanager
async def lifespan(app):
    D = Data()
    model, uf, ef, pop = load_model(D)
    cfg = json.load(open("models/ranking.json"))
    now = D.it.created_at.max() + pd.Timedelta(1, "s")
    W, _ = D.weights(now)
    with torch.no_grad():
        V = model.event_vecs(ef)
        Wt = torch.as_tensor(W)
        hist = (Wt @ V) / Wt.abs().sum(1, keepdim=True).clamp(min=1)
        S_all = (model.user_vecs(uf, hist) @ V.T).numpy()
        ST.update(D=D, model=model, uf=uf, V=V, Vn=V.numpy(), S=S_all, pop=pop, cfg=cfg, now=now,
                  parts=bonus_parts(D), uidx={u: i for i, u in enumerate(D.pr.user_id)},
                  eidx={int(i): k for k, i in enumerate(D.ev.id)}, has_hist=(W != 0).any(1))
    assistant.load_llm()
    yield


app = FastAPI(lifespan=lifespan)
TOKEN = os.environ.get("API_TOKEN", "")


def check_auth(authorization):
    if TOKEN and authorization != f"Bearer {TOKEN}":
        raise HTTPException(status_code=401, detail="Unauthorized")


class RecReq(BaseModel):
    user_id: str
    limit: int = 10
    interests: list[str] = []
    interest_tags: list[str] = []
    dislikes: list[str] = []
    free_time: list[str] = []
    budget_min: float | None = None
    budget_max: float | None = None
    birth_year: int | None = None
    is_student: bool = False
    prefers_accessible: bool = False
    candidate_event_ids: list[int] = []

    @model_validator(mode="before")
    @classmethod
    def from_backend(cls, v):
        """Backend (recommendations Edge Function) profili `profile` içinde, `disliked_categories` ve `age`
        adlarıyla gönderir; burada servisin düz alanlarına çevrilir. Eski düz biçim de çalışmaya devam eder."""
        if not isinstance(v, dict):
            return v
        v = dict(v)
        prof = v.pop("profile", None) or {}
        for key, val in prof.items():
            v.setdefault(key, val)
        if "disliked_categories" in v:
            v.setdefault("dislikes", v.pop("disliked_categories"))
        age = v.pop("age", None)
        if age is not None and v.get("birth_year") is None:
            v["birth_year"] = sp.YEAR - int(age)
        return {k: x for k, x in v.items() if x is not None or k in ("budget_min", "budget_max", "birth_year")}


def recommend(req: RecReq):
    D, cfg = ST["D"], ST["cfg"]
    cand_ids = list(dict.fromkeys(req.candidate_event_ids))
    known = [i for i in cand_ids if i in ST["eidx"]]
    rest = [i for i in cand_ids if i not in ST["eidx"]]
    k = max(1, min(req.limit, 50))
    cand_idx = np.array([ST["eidx"][i] for i in known], int)
    if len(cand_idx):
        u = ST["uidx"].get(req.user_id)
        parts = ST["parts"]
        if u is not None:                                            # CSV'deki (sentetik) kullanıcı: tam profil + geçmiş
            s = ST["S"][u] + sum(cfg["bonus"][b] * parts[b][u] for b in KEYS)
            cand_idx = cand_idx[D.allowed[u][cand_idx]]
            ranked = mmr(s, cand_idx, lambda i: ST["Vn"][i] @ ST["Vn"][i].T, cfg["lambda"], k)
        elif sp.has_profile(req):                                    # yeni kullanıcı: istekteki profilden vektör, bonus, sert filtre
            x = sp.user_vec(req, D, ST["uf"].mean(0, keepdim=True))
            with torch.no_grad():
                s = (ST["model"].user_vecs(x, torch.zeros(1, 64)) @ ST["V"].T).numpy()[0]
            s = s + sp.bonus(req, D, cfg["bonus"])
            cand_idx = cand_idx[sp.allowed_mask(req, D)[cand_idx]]
            ranked = mmr(s, cand_idx, lambda i: ST["Vn"][i] @ ST["Vn"][i].T, cfg["lambda"], k)
        else:                                                        # profil boş: popüler + yakın tarihli, çeşitli
            row = np.zeros(D.E, bool)
            row[cand_idx] = True
            ranked = cold_start(D, ST["pop"], row, k, cfg["lambda"], ST["now"])
        out = [int(D.ev.id[i]) for i in ranked]
    else:
        out = []
    blocked = set(known) - {int(D.ev.id[i]) for i in cand_idx}
    out += [i for i in known if i not in out and i not in blocked] + rest   # model dışı adaylar sona; filtrelenenler girmez
    return out[:k]


@app.get("/health")
def health():
    return {"ok": True, "events": len(ST["eidx"]), "users": len(ST["uidx"])}


@app.post("/recommend")
def recommend_endpoint(req: RecReq, authorization: str | None = Header(default=None)):
    check_auth(authorization)
    return {"event_ids": recommend(req)}


class AssistantReq(BaseModel):
    user_id: str = ""
    message: str
    history: list[dict] = []
    interests: list[str] = []
    interest_tags: list[str] = []
    today: str
    events: list[dict] = []


def rank_ids(user_id, interests, interest_tags, ids, k):
    if not ids:
        return []
    return recommend(RecReq(user_id=user_id, limit=k, interests=interests, interest_tags=interest_tags, candidate_event_ids=ids))


@app.post("/assistant")
def assistant_endpoint(req: AssistantReq, authorization: str | None = Header(default=None)):
    check_auth(authorization)
    out = assistant.answer(req.model_dump(), rank_ids)
    return {"reply": out["reply"], "event_ids": out["event_ids"][:3]}


class TagReq(BaseModel):
    name: str
    description: str = ""


@app.post("/tag")
def tag_endpoint(req: TagReq, authorization: str | None = Header(default=None)):
    """Sadece öneri döner; yayından önce ekip onayı gerekir (tagging.py suggest/apply)."""
    check_auth(authorization)
    from tagging import suggest
    cat, tags, src = suggest(req.name, req.description)
    return {"category": cat, "tags": tags, "source": src, "approved": False}
