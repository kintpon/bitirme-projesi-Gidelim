"""Yankı ML servisi (FastAPI). RECOMMENDER_URL sözleşmesi: docs/YANKI_MODEL.md bölüm 2.

Çalıştırma:  API_TOKEN=gizli uvicorn service:app --port 8000
Sıralanamayan aday (modelin tanımadığı ya da puanlanmayan) döndürülmez; hiçbiri sıralanamazsa boş liste döner.
"""
import hmac
import json
import os
import threading
import time
from datetime import date
from contextlib import asynccontextmanager

import numpy as np
import pandas as pd
import torch
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, model_validator

from ranking import KEYS, bonus_parts, cold_start, mmr
from recsys_data import Data
from two_tower import TwoTower, to_t
import assistant
import service_profile as sp
import supabase_data

ST = {}            # anlık durum; yenilemede bütünüyle değiştirilir (istek yarıda kalmaz)
MODEL = {}
REFRESH_SEC = 600


def build_state():
    """Etkinlik vektörleri + kullanıcı geçmişleri. SUPABASE_URL varsa Supabase'den, yoksa sentetik CSV'den.
    Model yeniden eğitilmez: etkinlik kulesi gerçek etkinliklerin özniteliklerinden vektör üretir."""
    ck = MODEL["ck"]
    vocab = (ck["tags"], ck["districts"])
    if supabase_data.enabled():
        D = Data(frames=supabase_data.load(), vocab=vocab)
        now = pd.Timestamp.now(tz="Europe/Istanbul").tz_localize(None)
    else:
        D = Data(vocab=vocab)
        now = D.it.created_at.max() + pd.Timedelta(1, "s")
    model = MODEL["model"]
    pop = D.popularity(now if supabase_data.enabled() else D.t_val)
    uf, ef = torch.as_tensor(D.user_features()), to_t(D.event_features(pop))
    W, _ = D.weights(now)
    with torch.no_grad():
        V = model.event_vecs(ef)
        Wt = torch.as_tensor(W)
        H = (Wt @ V) / Wt.abs().sum(1, keepdim=True).clamp(min=1)
    return dict(D=D, uf=uf, V=V, Vn=V.numpy(), H=H, pop=pop, now=now, parts=bonus_parts(D),
                uidx={u: i for i, u in enumerate(D.pr.user_id)}, eidx={int(i): k for k, i in enumerate(D.ev.id)},
                has_hist=(W != 0).any(1), loaded_at=time.time())


def refresh():
    global ST
    try:
        ST = build_state()
    except Exception as e:  # Supabase'e ulaşılamazsa son başarılı veriyle devam (anahtar/URL loglanmaz)
        print(f"veri yenilenemedi ({type(e).__name__}); eldeki veriyle devam", flush=True)


def refresh_loop():
    while True:
        time.sleep(REFRESH_SEC)
        refresh()


@asynccontextmanager
async def lifespan(app):
    ck = torch.load("models/two_tower.pt")
    model = TwoTower(*ck["dims"])
    model.load_state_dict(ck["state"])
    MODEL.update(ck=ck, model=model.eval(), cfg=json.load(open("models/ranking.json")))
    refresh()
    if supabase_data.enabled():
        threading.Thread(target=refresh_loop, daemon=True).start()
    assistant.load_llm()
    yield


app = FastAPI(lifespan=lifespan)
TOKEN = os.environ.get("API_TOKEN", "")


def check_auth(authorization):
    """API_TOKEN tanımlı değilse her istek reddedilir (servis service role anahtarıyla veri okur)."""
    if not TOKEN or not hmac.compare_digest(authorization or "", f"Bearer {TOKEN}"):
        raise HTTPException(status_code=401, detail="Unauthorized")


def from_backend(v):
    """Backend (recommendations / assistant Edge Function) profili `profile` içinde, `disliked_categories` ve `age`
    adlarıyla gönderir; burada servisin düz alanlarına çevrilir. Eski düz biçim de çalışır. Eski `birth_year` gelirse
    isteğin `today` yılına (yoksa sistem tarihine) göre yaşa çevrilir."""
    if not isinstance(v, dict):
        return v
    v = dict(v)
    prof = v.pop("profile", None) or {}
    for key, val in prof.items():
        v.setdefault(key, val)
    if "disliked_categories" in v:
        v.setdefault("dislikes", v.pop("disliked_categories"))
    by = v.pop("birth_year", None)
    if by is not None and v.get("age") is None:
        year = int(str(v.get("today") or date.today())[:4])
        v["age"] = year - int(by)
    return {k: x for k, x in v.items() if x is not None or k in ("budget_min", "budget_max", "age")}


class Profile(BaseModel):
    interests: list[str] = []
    interest_tags: list[str] = []
    dislikes: list[str] = []
    free_time: list[str] = []
    budget_min: float | None = None
    budget_max: float | None = None
    age: int | None = None
    is_student: bool = False
    prefers_accessible: bool = False

    @model_validator(mode="before")
    @classmethod
    def _backend(cls, v):
        return from_backend(v)


class RecReq(Profile):
    user_id: str
    limit: int = 10
    candidate_event_ids: list[int] = []


def recommend(req: RecReq):
    st, cfg = ST, MODEL["cfg"]
    if not st:                                                       # hiç veri yok (Supabase hiç okunamadı)
        return []
    D = st["D"]
    known = [i for i in dict.fromkeys(req.candidate_event_ids) if i in st["eidx"]]
    k = max(1, min(req.limit, 50))
    cand_idx = np.array([st["eidx"][i] for i in known], int)
    if not len(cand_idx):
        return []
    u = st["uidx"].get(req.user_id)
    if u is not None and not st["has_hist"][u]:
        u = None
    if sp.has_profile(req):                                          # istekteki profil (+ varsa geçmiş)
        x = sp.user_vec(req, D, st["uf"].mean(0, keepdim=True) if len(st["uf"])
                       else torch.zeros(1, MODEL["ck"]["dims"][0]))
        bonus, ok = sp.bonus(req, D, cfg["bonus"]), sp.allowed_mask(req, D)
    elif u is not None:                                              # profil boş, geçmiş var: görünümdeki profil
        x = st["uf"][u:u + 1]
        bonus, ok = sum(cfg["bonus"][b] * st["parts"][b][u] for b in KEYS), D.allowed[u]
    else:                                                            # profil ve geçmiş yok: popüler + yakın tarihli
        row = np.zeros(D.E, bool)
        row[cand_idx] = True
        return [int(D.ev.id[i]) for i in cold_start(D, st["pop"], row, k, cfg["lambda"], st["now"])]
    h = st["H"][u:u + 1] if u is not None else torch.zeros(1, st["V"].shape[1])
    with torch.no_grad():
        s = (MODEL["model"].user_vecs(x, h) @ st["V"].T).numpy()[0] + bonus
    cand_idx = cand_idx[ok[cand_idx]]
    ranked = mmr(s, cand_idx, lambda i: st["Vn"][i] @ st["Vn"][i].T, cfg["lambda"], k)
    return [int(D.ev.id[i]) for i in ranked]   # sadece puanlanıp sıralananlar; hiçbiri yoksa [] -> backend SQL yedeği


@app.get("/health")
def health():
    st = ST
    return {"ok": bool(st), "source": "supabase" if supabase_data.enabled() else "csv",
            "events": len(st.get("eidx", {})), "users": len(st.get("uidx", {})),
            "loaded_at": st.get("loaded_at")}


@app.post("/recommend")
def recommend_endpoint(req: RecReq, authorization: str | None = Header(default=None)):
    check_auth(authorization)
    return {"event_ids": recommend(req)}


class AssistantReq(Profile):
    user_id: str = ""
    message: str
    history: list[dict] = []
    today: str
    events: list[dict] = []


@app.post("/assistant")
def assistant_endpoint(req: AssistantReq, authorization: str | None = Header(default=None)):
    check_auth(authorization)
    prof = req.model_dump(include=set(Profile.model_fields))

    def rank_ids(user_id, interests, interest_tags, ids, k):   # istekteki profilin tamamıyla sıralar
        return recommend(RecReq(user_id=user_id, limit=k, candidate_event_ids=ids, **prof)) if ids else []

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
