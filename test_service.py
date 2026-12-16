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


async def main():
    async with S.lifespan(S.app):
        for name, f in list(globals().items()):
            if name.startswith("t_"):
                f()
                print("OK", name)

if __name__ == "__main__":
    asyncio.run(main())
