"""Supabase'den salt okuma: v_events ve v_training_interactions (PostgREST, sadece GET).

SUPABASE_URL ve SUPABASE_SERVICE_ROLE_KEY ortam değişkenlerinden okunur; hiçbir yere yazılmaz, loglanmaz.
"""
import json
import os
import urllib.request

import pandas as pd

PAGE = 1000


def enabled():
    return bool(os.environ.get("SUPABASE_URL"))


def _get(view, order):
    url, key = os.environ["SUPABASE_URL"].rstrip("/"), os.environ["SUPABASE_SERVICE_ROLE_KEY"]
    rows, off = [], 0
    while True:
        req = urllib.request.Request(f"{url}/rest/v1/{view}?select=*&order={order}&limit={PAGE}&offset={off}",
                                     headers={"apikey": key, "Authorization": f"Bearer {key}"})
        with urllib.request.urlopen(req, timeout=20) as r:
            page = json.load(r)
        rows += page
        if len(page) < PAGE:
            return rows
        off += PAGE


def load():
    """(events, profiles, interactions) DataFrame'leri; recsys_data.Data(frames=...) biçiminde."""
    ev = pd.DataFrame(_get("v_events", "id"))
    it = pd.DataFrame(_get("v_training_interactions", "created_at,user_id,event_id"))
    ev_cols = ["id", "name", "category", "venue", "district", "date", "time", "price", "tags",
               "student_discount", "accessible", "age_limit"]
    pr_cols = ["user_id", "interests", "interest_tags", "dislikes", "budget_min", "budget_max", "free_time", "age",
               "is_student", "prefers_accessible"]
    it_cols = ["user_id", "event_id", "action", "created_at", "attended", "rating"]
    ev = ev.reindex(columns=ev_cols)
    ev["time"] = ev.time.fillna("00:00")
    ev["price"] = ev.price.fillna(0).astype(float)
    ev["tags"] = ev.tags.apply(lambda x: x if isinstance(x, list) else [])
    for c in ("student_discount", "accessible"):
        ev[c] = ev[c].fillna(False).astype(bool)
    ev["age_limit"] = pd.to_numeric(ev.age_limit)
    it = it.rename(columns={"disliked_categories": "dislikes"})
    if "age" not in it and "birth_year" in it:                 # eski görünüm: doğum yılı -> yaş
        it["age"] = pd.Timestamp.now().year - pd.to_numeric(it.birth_year)
    it = it.reindex(columns=sorted(set(pr_cols + it_cols), key=(pr_cols + it_cols).index))
    pr = it[pr_cols].drop_duplicates("user_id", keep="last").reset_index(drop=True)
    for c in ("interests", "interest_tags", "dislikes", "free_time"):
        pr[c] = pr[c].apply(lambda x: x if isinstance(x, list) else [])
    for c in ("budget_min", "budget_max", "age"):
        pr[c] = pd.to_numeric(pr[c])
    for c in ("is_student", "prefers_accessible"):
        pr[c] = pr[c].fillna(False).astype(bool)
    it = it[it_cols].copy()
    # zaman damgası UTC gelir; etkinlik tarihleri İstanbul saatinde -> aynı saat dilimine çevrilir
    it["created_at"] = pd.to_datetime(it.created_at, utc=True).dt.tz_convert("Europe/Istanbul").dt.tz_localize(None)
    return ev, pr, it
