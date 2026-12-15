"""Sentetik etkileşim verisi (final rapor 3.6.4).

Çalıştırma: python synthetic_data.py  ->  data/events.csv, data/interactions.csv, data/users_hidden.csv
interactions.csv sütunları v_training_interactions (YANKI_ML_TODO_TUGRA.md taslağı) ile aynıdır.
users_hidden.csv modele verilmez; sadece analiz için (gizli semt, gerçek harcama limiti, rastgele kullanıcı).
"""
import math
import uuid
from datetime import date, datetime, time, timedelta
from pathlib import Path

import numpy as np
import pandas as pd

SEED = 42
N_USERS = 1000
N_EVENTS = 600
START = date(2026, 6, 15)
END = date(2026, 12, 14)          # 6 ay
SESSIONS_PER_USER = 8
CARDS_PER_SESSION = 3
LOOKAHEAD_DAYS = 30               # oturumda gösterilen etkinlikler: önümüzdeki 30 gün
RANDOM_USER_SHARE = 0.10
CLICK_P = (0.05, 0.40)            # tercih düşük -> yüksek
GOING_P = (0.15, 0.45)            # CLICK sonrası, ortalama ~%30
UNGOING_SHARE = 0.08
ATTEND_SHARE = 0.75
RATE_SHARE = 0.60
STUDENT_SHARE = 0.40
ACCESSIBLE_SHARE = 0.10
AGE_LIMIT_SHARE = 0.10

CAT_W = {"KONSER": .25, "TIYATRO": .15, "SPOR": .15, "ATOLYE": .15, "SERGI": .12, "STANDUP": .10, "FESTIVAL": .08}
SUBTAGS = {  # backend/README.md; STANDUP'ın alt türü yok, seed'deki 'komedi' kullanıldı
    "KONSER": ["rock", "pop", "rap", "caz", "elektronik", "klasik", "türkmüziği", "alternatif"],
    "TIYATRO": ["dram", "komedi", "müzikal", "çocuk", "opera"],
    "SPOR": ["futbol", "basketbol", "voleybol", "tenis", "koşu", "espor"],
    "SERGI": ["resim", "fotoğraf", "heykel", "dijitalsanat", "müze"],
    "FESTIVAL": ["müzik", "yemek", "film", "kültürsanat"],
    "ATOLYE": ["elsanatı", "yemek", "fotoğraf", "teknoloji", "dans"],
    "STANDUP": ["komedi"],
}
# Seed'deki 8 semt, koordinatlar seed etkinliklerinden
DISTRICTS = {
    "Beyoğlu": (41.0300, 28.9790), "Kadıköy": (40.9870, 29.0300), "Şişli": (41.0440, 28.9900),
    "Ataşehir": (40.9925, 29.1244), "Beşiktaş": (41.0430, 29.0080), "Fatih": (41.0040, 28.9500),
    "Cihangir": (41.0315, 28.9830), "Sarıyer": (41.1090, 29.0110),
}
SLOTS = ["WEEKDAY_DAY", "WEEKDAY_EVENING", "WEEKEND_DAY", "WEEKEND_EVENING"]
# Kategoriye göre fiyat medyanı (TL) ve ücretsiz oranı — seed fiyat aralığına (0-1500) göre
PRICE = {"KONSER": (500, .15), "TIYATRO": (300, .10), "SPOR": (600, .20), "SERGI": (200, .35),
         "FESTIVAL": (700, .30), "ATOLYE": (450, .25), "STANDUP": (400, .10)}
DAY_CATS = {"SPOR", "SERGI", "ATOLYE", "FESTIVAL"}  # gündüz saatleri daha olası

# backend/supabase/seed.sql'deki 20 etkinlik (tarihleri dönem içine rastgele yerleştirilir)
SEED_EVENTS = [
    ("Caz Gecesi: Kerem Görsev Trio", "KONSER", "Nardis Jazz Club", "Beyoğlu", "21:30", 450, ["caz", "canlımüzik", "gece"], True, False),
    ("Akustik Pazar", "KONSER", "Moda Sahnesi", "Kadıköy", "19:00", 0, ["alternatif", "ücretsiz", "canlımüzik"], False, True),
    ("Senfoni Akşamı: Beethoven 9", "KONSER", "Atatürk Kültür Merkezi", "Beyoğlu", "20:00", 600, ["klasik", "orkestra"], True, True),
    ("Hamlet", "TIYATRO", "Harbiye Muhsin Ertuğrul Sahnesi", "Şişli", "20:30", 300, ["dram", "shakespeare", "klasik"], True, True),
    ("Doğaçlama Tiyatro Gecesi", "TIYATRO", "Kadıköy Boa Sahne", "Kadıköy", "21:00", 200, ["komedi", "doğaçlama"], True, False),
    ("Derbi: Fenerbahçe - Galatasaray", "SPOR", "Ülker Stadyumu", "Kadıköy", "20:00", 1500, ["futbol", "derbi", "süperlig"], False, True),
    ("Sabah Koşusu: Sahil Parkuru", "SPOR", "Caddebostan Sahil", "Kadıköy", "08:00", 0, ["koşu", "ücretsiz", "açıkhava"], False, False),
    ("Basketbol: Anadolu Efes - Real Madrid", "SPOR", "Basketbol Gelişim Merkezi", "Ataşehir", "20:45", 750, ["basketbol", "euroleague"], True, True),
    ("Çağdaş Sanat Sergisi: Işık ve Gölge", "SERGI", "İstanbul Modern", "Beyoğlu", "10:00", 250, ["resim", "müze"], True, True),
    ("Fotoğraf Sergisi: Eski İstanbul", "SERGI", "Pera Müzesi", "Beyoğlu", "11:00", 0, ["fotoğraf", "müze", "ücretsiz"], False, True),
    ("Kış Müzik Festivali", "FESTIVAL", "KüçükÇiftlik Park", "Şişli", "16:00", 900, ["müzik", "pop", "canlımüzik"], True, True),
    ("Sokak Lezzetleri Festivali", "FESTIVAL", "Yenikapı Etkinlik Alanı", "Fatih", "12:00", 0, ["yemek", "ücretsiz", "açıkhava"], False, True),
    ("Seramik Atölyesi: Çömlek Yapımı", "ATOLYE", "Kil Atölye", "Beşiktaş", "14:00", 650, ["elsanatı", "seramik"], True, False),
    ("Kodlamaya Giriş Atölyesi", "ATOLYE", "Kadıköy Halk Kütüphanesi", "Kadıköy", "13:00", 0, ["teknoloji", "eğitim", "ücretsiz"], False, True),
    ("Kahve Demleme Atölyesi", "ATOLYE", "Kronotrop", "Cihangir", "11:00", 400, ["yemek", "kahve", "tadım"], False, False),
    ("Stand-up: Yeni Yüzler Gecesi", "STANDUP", "BKM Mutfak", "Beşiktaş", "21:00", 250, ["komedi", "açıkmikrofon"], True, False),
    ("Stand-up: Cem Yılmaz", "STANDUP", "Volkswagen Arena", "Sarıyer", "20:30", 1200, ["komedi", "gösteri"], False, True),
    ("Rock Gecesi: Duman", "KONSER", "Zorlu PSM", "Beşiktaş", "21:00", 850, ["rock", "canlımüzik"], True, True),
    ("Caz Festivali Kapanış Konseri", "KONSER", "Harbiye Açıkhava", "Şişli", "21:00", 500, ["caz", "müzik"], False, True),
    ("Resim Atölyesi: Suluboya", "ATOLYE", "Moda Sanat Evi", "Kadıköy", "15:00", 350, ["elsanatı", "resim"], True, False),
]
CATS = list(CAT_W)
CAT_P = np.array([CAT_W[c] for c in CATS])


def pg_array(xs):
    return "{" + ",".join(str(x) for x in xs) + "}"


def haversine_km(a, b):
    (la1, lo1), (la2, lo2) = a, b
    p = math.pi / 180
    h = math.sin((la2 - la1) * p / 2) ** 2 + math.cos(la1 * p) * math.cos(la2 * p) * math.sin((lo2 - lo1) * p / 2) ** 2
    return 12742 * math.asin(math.sqrt(h))


def slot_of(d: date, t: time) -> str:
    return ("WEEKEND" if d.weekday() >= 5 else "WEEKDAY") + ("_DAY" if t.hour < 17 else "_EVENING")


def rand_date(rng, start=START, end=END) -> date:
    return start + timedelta(days=int(rng.integers(0, (end - start).days + 1)))


def make_events(rng) -> pd.DataFrame:
    rows = []
    for name, cat, venue, dist, hhmm, price, tags, stu, acc in SEED_EVENTS:
        rows.append(dict(name=name, category=cat, venue=venue, district=dist, date=rand_date(rng),
                         time=time.fromisoformat(hhmm), price=price, tags=tags, student_discount=stu,
                         accessible=acc, age_limit=None))
    venues = {d: [r["venue"] for r in rows if r["district"] == d] for d in DISTRICTS}
    dist_names = list(DISTRICTS)
    for i in range(N_EVENTS - len(rows)):
        cat = CATS[rng.choice(len(CATS), p=CAT_P)]
        dist = dist_names[rng.integers(len(dist_names))]
        sub = list(rng.choice(SUBTAGS[cat], size=min(len(SUBTAGS[cat]), int(rng.integers(1, 3))), replace=False))
        med, free_p = PRICE[cat]
        price = 0 if rng.random() < free_p else int(min(3000, round(rng.lognormal(math.log(med), 0.5) / 50) * 50) or 50)
        tags = sub + (["ücretsiz"] if price == 0 else [])
        hour = int(rng.choice([10, 11, 13, 14, 15, 16])) if (cat in DAY_CATS and rng.random() < .6) \
            else int(rng.choice([19, 20, 21]))
        pool = venues[dist] + [f"{dist} Sahnesi", f"{dist} Kültür Merkezi"]
        rows.append(dict(name=f"{sub[0].capitalize()} etkinliği #{i + 1}", category=cat,
                         venue=pool[rng.integers(len(pool))], district=dist, date=rand_date(rng),
                         time=time(hour, int(rng.choice([0, 30]))), price=price, tags=tags,
                         student_discount=bool(rng.random() < .4), accessible=bool(rng.random() < .6),
                         age_limit=18 if rng.random() < AGE_LIMIT_SHARE else None))
    ev = pd.DataFrame(rows)
    ev.insert(0, "id", np.arange(1, len(ev) + 1))
    ev["popularity"] = rng.lognormal(0, 0.6, len(ev))  # gizli, modele verilmez
    ev["slot"] = [slot_of(d, t) for d, t in zip(ev.date, ev.time)]
    return ev


def make_users(rng) -> pd.DataFrame:
    rows = []
    dist_names = list(DISTRICTS)
    for _ in range(N_USERS):
        k = int(rng.integers(1, 4))
        interests = list(rng.choice(CATS, size=k, replace=False, p=CAT_P))
        tag_pool = sorted({t for c in interests for t in SUBTAGS[c]})
        n_tags = min(len(tag_pool), int(rng.integers(0, 5)))
        interest_tags = list(rng.choice(tag_pool, size=n_tags, replace=False)) if n_tags else []
        others = [c for c in CATS if c not in interests]
        dislikes = list(rng.choice(others, size=int(rng.integers(0, 3)), replace=False))
        spend = float(rng.lognormal(math.log(600), 0.5))               # gizli gerçek limit
        budget_max = int(max(50, round(spend * rng.normal(1, .15) / 50) * 50))
        budget_min = 0 if rng.random() < .6 else int(round(budget_max * .2 / 50) * 50)
        free_time = list(rng.choice(SLOTS, size=int(rng.integers(1, 5)), replace=False))
        student = bool(rng.random() < STUDENT_SHARE)
        if student:
            age = int(rng.integers(18, 27))
        else:
            age = int(rng.integers(22, 31)) if rng.random() < .5 else int(rng.integers(31, 62))
        rows.append(dict(user_id=str(uuid.UUID(int=int(rng.integers(0, 2**63)) << 64 | int(rng.integers(0, 2**63)), version=4)),
                         interests=interests, interest_tags=interest_tags, dislikes=dislikes,
                         budget_min=budget_min, budget_max=budget_max, free_time=free_time,
                         birth_year=END.year - age, is_student=student,
                         prefers_accessible=bool(rng.random() < ACCESSIBLE_SHARE),
                         home_district=dist_names[rng.integers(len(dist_names))], spend_limit=round(spend),
                         is_random=bool(rng.random() < RANDOM_USER_SHARE)))
    return pd.DataFrame(rows)


def preference(u, ev: pd.DataFrame, rng) -> np.ndarray:
    """Gizli tercih değeri (rapor 3.6.4): ilgi/etiket, fiyat, boş zaman, mesafe, erişim/öğrenci, popülerlik, gürültü."""
    tagset = set(u.interest_tags)
    home = DISTRICTS[u.home_district]
    dist_km = np.array([haversine_km(home, DISTRICTS[d]) for d in ev.district])
    return (1.5 * ev.category.isin(u.interests).to_numpy()
            + 1.0 * np.array([bool(tagset & set(t)) for t in ev.tags])
            - 1.5 * np.clip((ev.price.to_numpy() - u.spend_limit) / u.spend_limit, 0, None)
            + 0.8 * ev.slot.isin(u.free_time).to_numpy()
            - 0.15 * dist_km
            + 0.5 * (u.prefers_accessible & ev.accessible.to_numpy())
            + 0.4 * (u.is_student & ev.student_discount.to_numpy())
            + 0.3 * np.log(ev.popularity.to_numpy())
            + rng.normal(0, 0.5, len(ev)))


def hard_filter(u, ev: pd.DataFrame) -> np.ndarray:
    age = END.year - u.birth_year
    return (~ev.category.isin(u.dislikes).to_numpy()
            & (ev.price.to_numpy() <= u.budget_max)
            & (ev.age_limit.fillna(0).to_numpy() <= age))


def sigmoid(x):
    return 1 / (1 + np.exp(-x))


def simulate(ev: pd.DataFrame, users: pd.DataFrame, rng) -> pd.DataFrame:
    """Oturumlar: her oturumda önümüzdeki 30 gündeki, kesin filtreden geçen etkinliklerden
    popülerliğe göre 3 kart gösterilir. Her kart VIEW; CLICK ve GOING olasılığı tercihle artar."""
    ev_dates = pd.to_datetime(ev.date).to_numpy()
    pop = ev.popularity.to_numpy()
    rows = []
    for u in users.itertuples():
        pref = preference(u, ev, rng)
        z = (pref - pref.mean()) / (pref.std() + 1e-9)
        if u.is_random:
            z = rng.normal(0, 1, len(ev))           # tercihten bağımsız davranış
        allowed = hard_filter(u, ev)
        going = {}                                   # event_idx -> GOING zamanı
        sess_days = sorted(rand_date(rng, START, END - timedelta(days=7)) for _ in range(SESSIONS_PER_USER))
        for d in sess_days:
            ts = datetime.combine(d, time(int(rng.integers(8, 24)), int(rng.integers(0, 60))))
            lo, hi = np.datetime64(d), np.datetime64(d + timedelta(days=LOOKAHEAD_DAYS))
            cand = np.flatnonzero(allowed & (ev_dates >= lo) & (ev_dates <= hi))
            cand = np.array([i for i in cand if i not in going])
            if len(cand) == 0:
                continue
            w = np.ones(len(cand)) if u.is_random else pop[cand]
            shown = rng.choice(cand, size=min(CARDS_PER_SESSION, len(cand)), replace=False, p=w / w.sum())
            for i in shown:
                t = ts + timedelta(seconds=int(rng.integers(1, 120)))
                rows.append((u.user_id, int(i), "VIEW", t))
                s = sigmoid(1.5 * z[i] - 1.0)  # ortalama CLICK ~%15
                if rng.random() >= CLICK_P[0] + (CLICK_P[1] - CLICK_P[0]) * s:
                    continue
                t += timedelta(seconds=int(rng.integers(2, 60)))
                rows.append((u.user_id, int(i), "CLICK", t))
                if rng.random() < GOING_P[0] + (GOING_P[1] - GOING_P[0]) * s:
                    t += timedelta(seconds=int(rng.integers(5, 300)))
                    rows.append((u.user_id, int(i), "GOING", t))
                    going[int(i)] = t
        for i, t in going.items():
            if rng.random() < UNGOING_SHARE:
                ev_start = datetime.combine(ev.date[i], ev.time[i])
                rows.append((u.user_id, i, "UNGOING", t + (ev_start - t) * rng.random()))
    df = pd.DataFrame(rows, columns=["user_id", "ev_idx", "action", "created_at"])
    return df, z


def attendance_and_rating(inter: pd.DataFrame, ev: pd.DataFrame, users: pd.DataFrame, rng) -> pd.DataFrame:
    """Geçmiş etkinlikte GOING kalan kullanıcı: %75 katıldı; katılanların %60'ı 1-5 puan (tercihe bağlı)."""
    acts = inter.groupby(["user_id", "ev_idx"]).action.agg(set).reset_index()
    acts = acts[acts.action.apply(lambda a: "GOING" in a and "UNGOING" not in a)]
    out = []
    zmap = {}
    for r in acts.itertuples():
        if ev.date[r.ev_idx] >= END:
            continue
        attended = bool(rng.random() < ATTEND_SHARE)
        rating = None
        if attended and rng.random() < RATE_SHARE:
            u = users.loc[users.user_id == r.user_id].iloc[0]
            if r.user_id not in zmap:
                p = preference(u, ev, rng)
                zmap[r.user_id] = (p - p.mean()) / (p.std() + 1e-9)
            z = rng.normal() if u.is_random else zmap[r.user_id][r.ev_idx]
            rating = int(np.clip(round(3 + 1.2 * z + rng.normal(0, .7)), 1, 5))
        out.append((r.user_id, r.ev_idx, attended, rating))
    return pd.DataFrame(out, columns=["user_id", "ev_idx", "attended", "rating"])


def main(out_dir="data"):
    rng = np.random.default_rng(SEED)
    ev = make_events(rng)
    users = make_users(rng)
    inter, _ = simulate(ev, users, rng)
    ar = attendance_and_rating(inter, ev, users, rng)
    inter = inter.merge(ar, on=["user_id", "ev_idx"], how="left")
    inter["event_id"] = ev.id.to_numpy()[inter.ev_idx]
    inter["category"] = ev.category.to_numpy()[inter.ev_idx]
    prof = users.drop(columns=["home_district", "spend_limit", "is_random"])
    inter = inter.merge(prof, on="user_id", how="left").sort_values("created_at")
    for c in ["interests", "interest_tags", "dislikes", "free_time"]:
        inter[c] = inter[c].apply(pg_array)
    inter["rating"] = inter.rating.astype("Int64")
    cols = ["user_id", "event_id", "category", "action", "created_at", "attended", "rating", "interests",
            "interest_tags", "dislikes", "budget_min", "budget_max", "free_time", "birth_year", "is_student",
            "prefers_accessible"]
    out = Path(out_dir)
    out.mkdir(exist_ok=True)
    inter[cols].to_csv(out / "interactions.csv", index=False)
    ev_out = ev.drop(columns=["slot"]).copy()
    ev_out["tags"] = ev_out.tags.apply(pg_array)
    ev_out["age_limit"] = ev_out.age_limit.astype("Int64")
    ev_out.to_csv(out / "events.csv", index=False)
    users[["user_id", "home_district", "spend_limit", "is_random"]].to_csv(out / "users_hidden.csv", index=False)
    # Profilsiz (hiç etkileşimi olmayan) kullanıcılar da dahil tam profil listesi
    up = users.drop(columns=["home_district", "spend_limit", "is_random"]).copy()
    for c in ["interests", "interest_tags", "dislikes", "free_time"]:
        up[c] = up[c].apply(pg_array)
    up.to_csv(out / "profiles.csv", index=False)
    summary(inter, ev, users)


def summary(inter, ev, users):
    print(f"etkinlik: {len(ev)}  kullanıcı: {len(users)}  etkileşim: {len(inter)}")
    print("aksiyonlar:", inter.action.value_counts().to_dict())
    print("kullanıcı/etkileşim medyan:", int(inter.groupby('user_id').size().median()),
          " etkileşimsiz kullanıcı:", len(users) - inter.user_id.nunique())
    ue = inter.drop_duplicates(["user_id", "event_id"])
    print("katıldı:", ue.attended.value_counts(dropna=True).to_dict(),
          " puan:", ue.rating.value_counts().sort_index().to_dict())
    print("öğrenci oranı: %.2f  rastgele kullanıcı: %.2f" % (users.is_student.mean(), users.is_random.mean()))
    print("kategori (etkinlik):", ev.category.value_counts(normalize=True).round(2).to_dict())


if __name__ == "__main__":
    main()
