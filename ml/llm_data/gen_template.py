"""Adım 8: şablon + benim yazdığım ifade havuzlarından örnek üretimi (karma yöntemin şablon kısmı).
gen_filters(n, rng) / gen_tags(n, rng) -> hand_* ile aynı biçimde demetler."""
import random

TODAYS = ["2026-12-15", "2026-12-18", "2026-12-19", "2026-12-20", "2027-01-04", "2026-12-30", "2026-12-22", "2027-01-15"]
# (kod, etiket, tr, en, ascii)
CAT = [("K", None, "konser", "concert", "konser"), ("K", "caz", "caz konseri", "jazz concert", "caz konseri"),
       ("K", "rock", "rock konseri", "rock concert", "rock konseri"), ("K", "klasik", "klasik müzik konseri", "classical concert", "klasik muzik konseri"),
       ("K", "pop", "pop konseri", "pop concert", "pop konseri"), ("K", "rap", "rap konseri", "rap concert", "rap konseri"),
       ("K", "elektronik", "elektronik müzik gecesi", "electronic music night", "elektronik muzik gecesi"),
       ("K", "türkmüziği", "türk müziği konseri", "Turkish music concert", "turk muzigi konseri"),
       ("T", None, "tiyatro oyunu", "theatre play", "tiyatro oyunu"), ("T", "komedi", "komedi oyunu", "comedy play", "komedi oyunu"),
       ("T", "çocuk", "çocuk tiyatrosu", "children's theatre", "cocuk tiyatrosu"), ("T", "müzikal", "müzikal", "musical", "muzikal"),
       ("T", "opera", "opera", "opera", "opera"), ("T", "dram", "dram oyunu", "drama play", "dram oyunu"),
       ("S", None, "spor etkinliği", "sports event", "spor etkinligi"), ("S", "futbol", "futbol maçı", "football match", "futbol maci"),
       ("S", "basketbol", "basketbol maçı", "basketball game", "basketbol maci"), ("S", "koşu", "koşu etkinliği", "running event", "kosu etkinligi"),
       ("S", "voleybol", "voleybol maçı", "volleyball match", "voleybol maci"), ("S", "tenis", "tenis maçı", "tennis match", "tenis maci"),
       ("SE", None, "sergi", "exhibition", "sergi"), ("SE", "fotoğraf", "fotoğraf sergisi", "photography exhibition", "fotograf sergisi"),
       ("SE", "resim", "resim sergisi", "painting exhibition", "resim sergisi"), ("SE", "müze", "müze gezisi", "museum visit", "muze gezisi"),
       ("SE", "heykel", "heykel sergisi", "sculpture exhibition", "heykel sergisi"),
       ("F", None, "festival", "festival", "festival"), ("F", "yemek", "yemek festivali", "food festival", "yemek festivali"),
       ("F", "film", "film festivali", "film festival", "film festivali"), ("F", "müzik", "müzik festivali", "music festival", "muzik festivali"),
       ("A", None, "atölye", "workshop", "atolye"), ("A", "dans", "dans atölyesi", "dance workshop", "dans atolyesi"),
       ("A", "teknoloji", "kodlama atölyesi", "coding workshop", "kodlama atolyesi"),
       ("A", "elsanatı", "el sanatları atölyesi", "crafts workshop", "el sanatlari atolyesi"),
       ("A", "yemek", "yemek atölyesi", "cooking workshop", "yemek atolyesi"),
       ("SU", None, "stand-up gösterisi", "stand-up show", "standup gosterisi")]
# (d1, d2, tr, en, ascii)
DATE = [("t", "t", "bugün", "today", "bugun"), ("t", "t", "bu akşam", "tonight", "bu aksam"), ("+1", "+1", "yarın", "tomorrow", "yarin"),
        ("wk1", "wk2", "bu hafta sonu", "this weekend", "bu hafta sonu"), ("t", "+7", "bu hafta", "this week", "bu hafta"),
        ("nm", "ns", "gelecek hafta", "next week", "gelecek hafta"), ("t", "me", "bu ay", "this month", "bu ay"),
        ("fri", "fri", "cuma günü", "on Friday", "cuma gunu"), ("sat", "sat", "cumartesi", "on Saturday", "cumartesi"),
        ("sun", "sun", "pazar günü", "on Sunday", "pazar gunu"), ("nmf", "nme", "gelecek ay", "next month", "gelecek ay"),
        ("t", "+3", "önümüzdeki 3 gün", "in the next 3 days", "onumuzdeki 3 gun")]
DIST = [("Kadıköy", "Kadıköy'de", "kadikoyde"), ("Beşiktaş", "Beşiktaş'ta", "besiktasta"), ("Beyoğlu", "Beyoğlu'nda", "beyoglunda"),
        ("Şişli", "Şişli'de", "sislide"), ("Üsküdar", "Üsküdar'da", "uskudarda"), ("Fatih", "Fatih'te", "fatihte"),
        ("Sarıyer", "Sarıyer'de", "sariyerde"), ("Ataşehir", "Ataşehir'de", "atasehirde"), ("Bakırköy", "Bakırköy'de", "bakirkoyde")]
PRICES = [100, 150, 200, 250, 300, 400, 500, 750, 1000]
PRICE_TR = ["{v} TL altı", "en fazla {v} lira", "{v} liraya kadar"]
PRICE_EN = ["under {v} TL", "max {v} lira", "up to {v} TL"]
FLAG = {"free": ("ücretsiz", "free", "ucretsiz"), "stu": ("öğrenci indirimli", "student-discounted", "ogrenci indirimli"),
        "acc": ("engelli erişimine uygun", "wheelchair accessible", "engelli erisimine uygun")}
SUF_TR = ["var mı?", "arıyorum", "önerir misin?", "istiyorum", "bulur musun?", "lazım", ""]
PRE_EN = ["Any", "Looking for a", "Is there a", "Find me a", "Recommend a", "I want a", ""]


def gen_filters(n, rng: random.Random):
    out, seen = [], set()
    while len(out) < n:
        lang = rng.choices(["tr", "en", "ascii"], [0.45, 0.4, 0.15])[0]
        li = {"tr": 0, "en": 1, "ascii": 2}[lang]
        kw, parts = {}, {}
        if rng.random() < 0.85:
            c = rng.choice(CAT)
            kw["c"], parts["cat"] = [c[0]], c[2 + li]
            if c[1]:
                kw["tags"] = [c[1]]
        if rng.random() < 0.6:
            d = rng.choice(DATE)
            kw["d1"], kw["d2"], parts["date"] = d[0], d[1], d[2 + li]
        if rng.random() < 0.4:
            d = rng.choice(DIST)
            kw["dist"], parts["dist"] = d[0], (d[1], "in " + d[0], d[2])[li]
        flags = []
        for f, p in (("free", 0.15), ("stu", 0.1), ("acc", 0.08)):
            if rng.random() < p:
                kw[f] = True
                flags.append(FLAG[f][li])
        if "free" not in kw and rng.random() < 0.25:
            v = rng.choice(PRICES)
            kw["price"] = v
            pt = rng.choice(PRICE_EN if lang == "en" else PRICE_TR).format(v=v)
            parts["price"] = pt if lang != "ascii" else pt.replace("ı", "i").lower()
        if not kw:
            continue
        cat = " ".join(flags + [parts.get("cat", {"tr": "etkinlik", "en": "event", "ascii": "etkinlik"}[lang])])
        if lang == "en":
            pre = rng.choice(PRE_EN)
            if pre in ("Any",) and "cat" in parts:
                cat += "s"
            msg = " ".join(x for x in [pre, cat, parts.get("dist", ""), parts.get("date", ""), parts.get("price", "")] if x) + "?"
            msg = msg[0].upper() + msg[1:]
        else:
            msg = " ".join(x for x in [parts.get("date", ""), parts.get("dist", ""), cat, parts.get("price", ""), rng.choice(SUF_TR)] if x)
            msg = msg[0].upper() + msg[1:] if lang == "tr" else msg
        if msg.lower() in seen:
            continue
        seen.add(msg.lower())
        out.append((rng.choice(TODAYS), msg, lang, kw))
    return out


# (kod, etiketler, tr adlar, en adlar, tr açıklama, en açıklama)
TAGSRC = [
    ("K", ["caz"], ["Caz Gecesi", "Caz Buluşması", "Caz Akşamı"], ["Jazz Night", "Jazz Session"], "Canlı caz performansı, doğaçlama solo ve standartlar.", "A live jazz performance with standards and improvised solos."),
    ("K", ["rock"], ["Rock Gecesi", "Rock Festivali Konseri"], ["Rock Night", "Rock Live"], "Elektro gitarlar ve davullarla rock konseri.", "A rock concert with loud guitars and drums."),
    ("K", ["klasik"], ["Senfoni Akşamı", "Klasik Müzik Konseri"], ["Symphony Evening", "Classical Concert"], "Orkestra klasik dönem eserlerini seslendiriyor.", "The orchestra performs classical repertoire."),
    ("K", ["pop"], ["Pop Gecesi", "Pop Konseri"], ["Pop Night", "Pop Concert"], "Sevilen pop şarkıları canlı grupla.", "Popular pop songs performed with a live band."),
    ("K", ["rap"], ["Rap Gecesi", "Hip Hop Konseri"], ["Rap Night", "Hip Hop Live"], "Rap sanatçıları ve DJ performansları.", "Rap artists and DJ performances."),
    ("K", ["elektronik"], ["Techno Gecesi", "Elektronik Parti"], ["Techno Night", "Electronic Party"], "DJ'lerden elektronik müzik setleri.", "Electronic music sets from DJs."),
    ("K", ["türkmüziği"], ["Türkü Gecesi", "Fasıl Akşamı"], ["Folk Music Night", "Fasıl Evening"], "Geleneksel Türk müziği eserleri saz eşliğinde.", "Traditional Turkish music with saz and ud."),
    ("K", ["alternatif"], ["Bağımsız Grup Konseri", "Alternatif Gece"], ["Indie Night", "Alternative Gig"], "Yerel alternatif gruplardan canlı setler.", "Live sets from local alternative bands."),
    ("T", ["dram"], ["Dram Oyunu", "Trajedi"], ["Drama Play", "Tragedy"], "Aile ve kayıp üzerine güçlü bir dram.", "A powerful drama about family and loss."),
    ("T", ["komedi"], ["Komedi Oyunu", "Kahkaha Tiyatrosu"], ["Comedy Play", "Laugh Theatre"], "Yanlış anlaşılmalarla dolu bir komedi oyunu.", "A comedy play full of misunderstandings."),
    ("T", ["müzikal"], ["Müzikal Gösteri", "Broadway Müzikali"], ["Musical Show", "Broadway Musical"], "Şarkılar ve koreografiyle sahnelenen müzikal.", "A musical staged with songs and choreography."),
    ("T", ["çocuk"], ["Çocuk Oyunu", "Masal Tiyatrosu"], ["Kids' Play", "Fairy Tale Theatre"], "Çocuklar için eğlenceli bir masal uyarlaması.", "A fun fairy tale adaptation for children."),
    ("T", ["opera"], ["Opera Gecesi", "Opera Gala"], ["Opera Night", "Opera Gala"], "Ünlü aryalar orkestra eşliğinde.", "Famous arias with full orchestra."),
    ("S", ["futbol"], ["Futbol Maçı", "Lig Maçı"], ["Football Match", "League Match"], "Lig mücadelesinde kritik futbol karşılaşması.", "A crucial league football match."),
    ("S", ["basketbol"], ["Basketbol Maçı", "Potada Derbi"], ["Basketball Game", "Hoops Derby"], "Ligin iki güçlü takımı basketbolda karşılaşıyor.", "Two strong teams meet on the basketball court."),
    ("S", ["koşu"], ["Şehir Koşusu", "Halk Koşusu"], ["City Run", "Fun Run"], "Her seviyeye açık grup koşusu.", "A group run open to all levels."),
    ("S", ["voleybol"], ["Voleybol Maçı", "Filede Final"], ["Volleyball Match", "Volleyball Final"], "Voleybol liginde heyecanlı karşılaşma.", "An exciting volleyball league match."),
    ("S", ["tenis"], ["Tenis Turnuvası", "Kort Finali"], ["Tennis Tournament", "Court Final"], "Tenis turnuvasının final maçı.", "The final match of the tennis tournament."),
    ("S", ["espor"], ["Espor Turnuvası", "Oyun Şampiyonası"], ["Esports Cup", "Gaming Championship"], "Takımlar bilgisayar oyunlarında yarışıyor.", "Teams compete in video games."),
    ("SE", ["resim"], ["Resim Sergisi", "Tuval Üzerine"], ["Painting Exhibition", "On Canvas"], "Yağlı boya ve akrilik tablolardan seçki.", "A selection of oil and acrylic paintings."),
    ("SE", ["fotoğraf"], ["Fotoğraf Sergisi", "Objektiften"], ["Photo Exhibition", "Through the Lens"], "Belgesel ve sokak fotoğraflarından seçki.", "A selection of documentary and street photos."),
    ("SE", ["heykel"], ["Heykel Sergisi", "Taş ve Metal"], ["Sculpture Show", "Stone and Metal"], "Çağdaş heykel çalışmaları.", "Contemporary sculpture works."),
    ("SE", ["dijitalsanat"], ["Dijital Sanat Sergisi", "Piksel"], ["Digital Art Show", "Pixel"], "Projeksiyon ve etkileşimli dijital sanat işleri.", "Projections and interactive digital artworks."),
    ("SE", ["müze"], ["Müze Turu", "Müze Gecesi"], ["Museum Tour", "Museum Night"], "Müzenin koleksiyonunda rehberli gezi.", "A guided tour of the museum's collection."),
    ("F", ["müzik"], ["Müzik Festivali", "Fest"], ["Music Festival", "Fest"], "Çok sahneli, gün boyu süren müzik festivali.", "An all-day multi-stage music festival."),
    ("F", ["yemek"], ["Lezzet Festivali", "Yemek Şenliği"], ["Taste Festival", "Food Fair"], "Yöresel yemekler ve şef gösterileri.", "Regional dishes and chef shows."),
    ("F", ["film"], ["Film Festivali", "Sinema Günleri"], ["Film Festival", "Cinema Days"], "Bağımsız ve ödüllü film gösterimleri.", "Independent and award-winning film screenings."),
    ("F", ["kültürsanat"], ["Kültür Sanat Festivali", "Sanat Şenliği"], ["Arts Festival", "Culture Fest"], "Söyleşiler, sergiler ve sahne gösterileri.", "Talks, exhibitions and stage shows."),
    ("A", ["elsanatı"], ["El Sanatları Atölyesi", "Seramik Kursu"], ["Crafts Workshop", "Ceramics Class"], "Kendi el yapımı eserini üret, malzeme dahil.", "Make your own handmade piece, materials included."),
    ("A", ["teknoloji"], ["Kodlama Atölyesi", "Robotik Atölyesi"], ["Coding Workshop", "Robotics Class"], "Yeni başlayanlar için uygulamalı yazılım dersi.", "A hands-on programming class for beginners."),
    ("A", ["dans"], ["Dans Atölyesi", "Salsa Dersi"], ["Dance Workshop", "Salsa Class"], "Başlangıç seviyesi dans adımları.", "Beginner dance steps."),
    ("A", ["yemek"], ["Mutfak Atölyesi", "Pasta Atölyesi"], ["Cooking Workshop", "Baking Class"], "Şef eşliğinde yemek yapımı ve tadım.", "Cooking and tasting with a chef."),
    ("A", ["fotoğraf"], ["Fotoğraf Atölyesi", "Çekim Teknikleri"], ["Photography Workshop", "Shooting Techniques"], "Işık ve kompozisyon üzerine uygulamalı ders.", "A hands-on class on light and composition."),
    ("SU", [], ["Stand-up Gecesi", "Komedi Gösterisi"], ["Stand-up Night", "Comedy Show"], "Komedyenlerden kahkaha dolu bir gece.", "A night of laughs from comedians."),
]
NAME_TR = ["Kış", "Yaz", "Bahar", "Gece", "Şehir", "Sahil", "Kampüs", "Bağımsız", "Mahalle", "Büyük"]
NAME_EN = ["Winter", "Summer", "Spring", "Late", "City", "Seaside", "Campus", "Indie", "Neighbourhood", "Grand"]
EXTRA_TR = ["", " Biletler sınırlı.", " Kapılar 19:00'da açılır.", " Her yaşa uygundur.", " Rezervasyon önerilir."]
EXTRA_EN = ["", " Tickets are limited.", " Doors open at 7pm.", " Suitable for all ages.", " Booking recommended."]
ASCII = str.maketrans("çğıöşüÇĞİÖŞÜâ", "cgiosuCGIOSUa")


def gen_tags(n, rng: random.Random):
    out, seen = [], set()
    while len(out) < n:
        cat, tags, ntr, nen, dtr, den = rng.choice(TAGSRC)
        lang = rng.choices(["tr", "en", "ascii"], [0.45, 0.4, 0.15])[0]
        if lang == "en":
            name, desc = f"{rng.choice(NAME_EN)} {rng.choice(nen)}", den + rng.choice(EXTRA_EN)
        else:
            name, desc = f"{rng.choice(NAME_TR)} {rng.choice(ntr)}", dtr + rng.choice(EXTRA_TR)
            if lang == "ascii":
                name, desc = name.translate(ASCII), desc.translate(ASCII)
        if (name, desc) in seen:
            continue
        seen.add((name, desc))
        out.append((name, desc, lang, cat, tags))
    return out
