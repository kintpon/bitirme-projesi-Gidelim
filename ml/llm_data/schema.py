"""LLM verisi için ortak şema, tarih sembolleri ve kategori/etiket sözlüğü (adım 7-8).

Çıktı JSON'u (filtre çıkarma): categories[list], date_from, date_to (YYYY-MM-DD|null), district (str|null),
max_price (int|null), free, student_discount, accessible (bool, varsayılan false), tags[list].
Kurallar: 'hafta sonu' = Cumartesi-Pazar (bugün Cumartesi ise bugün-yarın, Pazar ise sadece bugün);
'bu hafta' = bugün..bugün+7; 'gelecek hafta' = gelecek Pazartesi..Pazar; 'bu ay' = bugün..ay sonu;
'bu cuma' = yaklaşan Cuma (bugün dahil); gün saati (akşam vb.) şemada yok, yok sayılır.
Etiketler sadece backend/README.md'deki alt türlerdir; STANDUP'ın etiketi yoktur. 'ucuz' belirsiz, örneklerde yok.
"""
import calendar
from datetime import date, timedelta

CATS = {"K": "KONSER", "T": "TIYATRO", "S": "SPOR", "SE": "SERGI", "F": "FESTIVAL", "A": "ATOLYE", "SU": "STANDUP"}
SUBTAGS = {
    "KONSER": ["rock", "pop", "rap", "caz", "elektronik", "klasik", "türkmüziği", "alternatif"],
    "TIYATRO": ["dram", "komedi", "müzikal", "çocuk", "opera"],
    "SPOR": ["futbol", "basketbol", "voleybol", "tenis", "koşu", "espor"],
    "SERGI": ["resim", "fotoğraf", "heykel", "dijitalsanat", "müze"],
    "FESTIVAL": ["müzik", "yemek", "film", "kültürsanat"],
    "ATOLYE": ["elsanatı", "yemek", "fotoğraf", "teknoloji", "dans"],
    "STANDUP": [],
}
DAYS = ["mon", "tue", "wed", "thu", "fri", "sat", "sun"]


def resolve(today: str, tok):
    """Tarih sembolünü ISO tarihe çevirir. None -> None; 'YYYY-MM-DD' aynen kalır."""
    if tok is None or (len(tok) == 10 and tok[4] == "-"):
        return tok
    t = date.fromisoformat(today)
    wd = t.weekday()
    if tok == "t":
        r = t
    elif tok[0] == "+":
        r = t + timedelta(days=int(tok[1:]))
    elif tok in DAYS:
        r = t + timedelta(days=(DAYS.index(tok) - wd) % 7)
    elif tok == "wk1":                    # hafta sonu başı
        r = t if wd >= 5 else t + timedelta(days=5 - wd)
    elif tok == "wk2":                    # hafta sonu sonu (Pazar)
        r = t + timedelta(days=6 - wd)
    elif tok == "nm":                     # gelecek Pazartesi
        r = t + timedelta(days=7 - wd)
    elif tok == "ns":                     # gelecek haftanın Pazarı
        r = t + timedelta(days=13 - wd)
    elif tok == "me":                     # ay sonu
        r = t.replace(day=calendar.monthrange(t.year, t.month)[1])
    elif tok == "nmf":                    # gelecek ayın ilk günü
        r = (t.replace(day=28) + timedelta(days=4)).replace(day=1)
    elif tok == "nme":                    # gelecek ayın son günü
        f = (t.replace(day=28) + timedelta(days=4)).replace(day=1)
        r = f.replace(day=calendar.monthrange(f.year, f.month)[1])
    else:
        raise ValueError(tok)
    return r.isoformat()


def filt(today, d1=None, d2=None, c=(), dist=None, price=None, free=False, stu=False, acc=False, tags=()):
    return {"categories": [CATS.get(x, x) for x in c], "date_from": resolve(today, d1), "date_to": resolve(today, d2),
            "district": dist, "max_price": price, "free": free, "student_discount": stu, "accessible": acc,
            "tags": list(tags)}
