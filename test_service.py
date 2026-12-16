"""Servis testleri (ek kütüphane yok): python test_service.py  — data/ ve models/ hazır olmalı."""
import asyncio

import service as S


def t_unknown_ids_empty():
    out = S.recommend(S.RecReq(user_id="yok", limit=10, candidate_event_ids=[999901, 999902], interests=["KONSER"]))
    assert out == [], out


def t_only_ranked():
    ids = [int(i) for i in S.ST["D"].ev.id[:30]]
    out = S.recommend(S.RecReq(user_id="yok", limit=10, candidate_event_ids=ids + [999901], interests=["KONSER"]))
    assert out and set(out) <= set(ids) and 999901 not in out, out


def ev_lite(i):
    e = S.ST["D"].ev.iloc[i]
    return dict(id=int(e.id), name=e["name"], category=e.category, venue=e.venue, district=e.district, date=e.date,
                time=str(e.time), price=float(e.price), tags=[], student_discount=bool(e.student_discount),
                accessible=bool(e.accessible), age_limit=None)


BACKEND_PROFILE = {"interests": ["KONSER"], "interest_tags": ["rock"], "disliked_categories": ["SPOR"], "budget_min": 0,
                   "budget_max": 500, "free_time": ["WEEKEND_EVENING"], "age": 22, "is_student": True,
                   "prefers_accessible": False}


def t_assistant_backend_body():
    D = S.ST["D"]
    events = [ev_lite(i) for i in range(len(D.ev)) if D.ev.category[i] == "KONSER"][:40]
    body = {"user_id": "u-1", "message": "konser öner", "history": [], "today": "2026-01-01",
            "profile": BACKEND_PROFILE, "events": events}
    r = S.AssistantReq.model_validate(body)
    assert r.interests == ["KONSER"] and r.dislikes == ["SPOR"] and r.age == 22 and r.budget_max == 500, r
    out = S.assistant_endpoint(r, None)
    ok = {e["id"] for e in events if e["price"] <= 500}
    assert out["event_ids"] and set(out["event_ids"]) <= ok, out
    old = S.AssistantReq.model_validate({"message": "konser öner", "today": "2026-01-01", "events": events,
                                         "interests": ["KONSER"], "interest_tags": ["rock"]})
    assert old.interests == ["KONSER"] and S.assistant_endpoint(old, None)["event_ids"]


def t_age():
    r = S.RecReq.model_validate({"user_id": "x", "profile": BACKEND_PROFILE})
    assert r.age == 22
    r = S.RecReq.model_validate({"user_id": "x", "birth_year": 2010, "today": "2030-05-01"})
    assert r.age == 20, r.age                                   # eski alan: isteğin today yılı
    from datetime import date
    r = S.RecReq.model_validate({"user_id": "x", "birth_year": 2000})
    assert r.age == date.today().year - 2000                    # today yoksa sistem tarihi
    D = S.ST["D"]
    adult = [int(D.ev.id[i]) for i in range(len(D.ev)) if D.ev_age[i] >= 18][:5]
    assert adult and S.recommend(S.RecReq(user_id="x", age=15, interests=["KONSER"], candidate_event_ids=adult)) == []
    assert S.recommend(S.RecReq(user_id="x", age=30, interests=["KONSER"], candidate_event_ids=adult))


async def main():
    async with S.lifespan(S.app):
        for name, f in list(globals().items()):
            if name.startswith("t_"):
                f()
                print("OK", name)

if __name__ == "__main__":
    asyncio.run(main())
