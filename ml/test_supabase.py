"""Supabase okuma testi: yerel sahte PostgREST sunucusuyla (ek kütüphane yok). python test_supabase.py
Gerçek Supabase'e bağlanmaz. models/ hazır olmalı."""
import asyncio
import contextlib
import io
import json
import os
import threading
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import parse_qs, urlparse

KEY = "sahte-anahtar-123"
os.environ.update(API_TOKEN="t", SUPABASE_URL="http://127.0.0.1:8765", SUPABASE_SERVICE_ROLE_KEY=KEY)
import service as S  # noqa: E402
import supabase_data  # noqa: E402

EVENTS = [dict(id=1000 + i, name=f"E{i}", category=["KONSER", "SPOR", "OPERA"][i % 3], venue="V",
               district=["Kadıköy", "Bilinmeyen Semt"][i % 2], date="2027-01-%02d" % (1 + i % 28),
               time=None if i == 0 else "20:00", price=None if i == 1 else 100 * (i % 5), tags=["rock", "yeni-etiket"],
               student_discount=None, accessible=i % 2 == 0, age_limit=18 if i % 10 == 0 else None,
               description="", rating_avg=0, rating_count=0, going_count=0) for i in range(120)]
INTER = [dict(user_id="u1", event_id=1000 + i, category="KONSER", action=a, created_at="2026-12-10T10:00:00+00:00",
              attended=None, rating=None, interests=["KONSER"], interest_tags=["rock"], budget_min=None,
              budget_max=500, disliked_categories=["SPOR"], free_time=[], age=26,
              is_student=None, prefers_accessible=False) for i, a in [(3, "CLICK"), (6, "GOING"), (9, "VIEW")]]
SEEN = {"methods": set(), "keys": set(), "pages": 0}


class H(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def do_GET(self):
        SEEN["methods"].add("GET")
        SEEN["keys"].add((self.headers["apikey"], self.headers["Authorization"]))
        u = urlparse(self.path)
        q = parse_qs(u.query)
        rows = {"/rest/v1/v_events": EVENTS, "/rest/v1/v_training_interactions": INTER}[u.path]
        off, lim = int(q["offset"][0]), int(q["limit"][0])
        SEEN["pages"] += 1
        body = json.dumps(rows[off:off + lim]).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(body)


def req(**kw):
    return S.RecReq.model_validate({"user_id": "u1", "limit": 10, "candidate_event_ids": [e["id"] for e in EVENTS], **kw})


async def main():
    supabase_data.PAGE = 50                                        # sayfalama denensin (120 etkinlik -> 3 sayfa)
    srv = HTTPServer(("127.0.0.1", 8765), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    async with S.lifespan(S.app):
        h = S.health()
        assert h["ok"] and h["source"] == "supabase" and h["events"] == 120 and h["users"] == 1, h
        assert SEEN["methods"] == {"GET"} and SEEN["keys"] == {(KEY, f"Bearer {KEY}")} and SEEN["pages"] >= 4
        print("OK okuma: 120 etkinlik (3 sayfa), 1 kullanıcı, sadece GET, anahtar header'da")
        D = S.ST["D"]
        assert (D.ev_cat == -1).sum() == 40 and (D.ev_dist == -1).sum() == 60
        out = S.recommend(req(**{"profile": {"interests": ["KONSER"], "disliked_categories": ["SPOR"], "age": 26,
                                             "budget_max": 300}}))
        cat = {e["id"]: e for e in EVENTS}
        assert out and all(cat[i]["category"] != "SPOR" and (cat[i]["price"] or 0) <= 300 for i in out), out
        assert any(cat[i]["district"] == "Bilinmeyen Semt" for i in out) or any(cat[i]["category"] == "OPERA" for i in out)
        print("OK geçmiş+profil:", out[:5], "... bilinmeyen kategori/semt/etiket hata vermedi, filtreler uygulandı")
        hist_only = S.recommend(req())                             # profil boş, geçmiş var -> görünümdeki profil
        assert hist_only and all(cat[i]["category"] != "SPOR" for i in hist_only), hist_only
        assert S.recommend(req(user_id="yeni")) and S.recommend(req(candidate_event_ids=[1, 2])) == []
        print("OK sadece geçmiş / cold-start / bilinmeyen ID -> []")
        assert S.ST["D"].pr.age.tolist() == [26]
        INTER.append(dict(INTER[0], user_id="u2", event_id=1001, birth_year=1990))   # age yok, eski birth_year var
        del INTER[-1]["age"]
        S.refresh()
        pr = S.ST["D"].pr.set_index("user_id")
        assert pr.age["u1"] == 26 and pr.age.isna()["u2"] and "birth_year" not in pr
        assert S.recommend(req(user_id="u2"))                      # yaş bilinmiyor: çalışır, 18+ elenir
        assert not any(cat[i]["age_limit"] for i in S.recommend(req(user_id="u2", limit=50)))
        print("OK yaş sadece age sütunundan; birth_year yok sayılır, age yoksa servis bozulmaz")
        before = S.ST["loaded_at"]
        srv.shutdown()
        srv.server_close()
        log = io.StringIO()
        with contextlib.redirect_stdout(log):
            S.refresh()
        assert S.ST["loaded_at"] == before and S.recommend(req(**{"profile": {"interests": ["KONSER"]}}))
        assert KEY not in log.getvalue() and "127.0.0.1" not in log.getvalue(), log.getvalue()
        print("OK Supabase kapalı: son veriyle devam; log:", log.getvalue().strip())
    S.ST = {}
    with contextlib.redirect_stdout(io.StringIO()):
        async with S.lifespan(S.app):                              # açılışta hiç veri yok
            assert S.recommend(req(**{"profile": {"interests": ["KONSER"]}})) == [] and S.health()["ok"] is False
    print("OK açılışta Supabase yok: servis çökmedi, boş liste")


if __name__ == "__main__":
    asyncio.run(main())
