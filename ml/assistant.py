"""Adım 11: asistan akışı (rapor 3.7.4, Algoritma 5).
LLM filtreyi çıkarır -> kod etkinlikleri süzer (sonuç yoksa önce semt, sonra tarih gevşer) -> öneri modeli ilk 3'ü seçer
-> LLM kısa cevap yazar. Etkinlikleri her zaman kod seçer. JSON geçersizse / LLM yoksa anahtar kelime filtresine döner.
LLM: LLM_BASE (+ LLM_ADAPTER) ortam değişkeni verilirse yüklenir; verilmezse kurallı yedek + şablon cevap çalışır.
"""
import json
import os
import re

from llm_common import SYS_FILTER, messages, parse, rule_filter

TR_CHARS = re.compile("[çğıöşüÇĞİÖŞÜ]")
EN_WORDS = re.compile(r"\b(the|is|are|any|what|where|this|tonight|tomorrow|today|please|i|me|my|for|with|free|hello|hi|thanks|show|find|under|up|to|at|on|in|of|a|an|or|and|be|will|there|week|weekend|month|next|max|bye|see|you|okay|sounds|good|yes|no|tickets?|concerts?|events?|exhibitions?|plays?|workshops?|festivals?|games?|shows?|match|museum|visit|evening|night|anything|something|accessible|student|discount)\b", re.I)
TR_WORDS = re.compile(r"\b(var mi|bu|ne|bir|icin|yarin|bugun|hafta|ucretsiz|merhaba|tesekkur|mi|slm|naber|konser|sergi|tiyatro)\b", re.I)
LLM = {}


def load_llm():
    base = os.environ.get("LLM_BASE")
    if not base or LLM:
        return
    import torch
    from transformers import AutoModelForCausalLM, AutoTokenizer, BitsAndBytesConfig
    tok = AutoTokenizer.from_pretrained(base)
    model = AutoModelForCausalLM.from_pretrained(
        base, device_map="auto", quantization_config=BitsAndBytesConfig(load_in_4bit=True, bnb_4bit_quant_type="nf4",
                                                                       bnb_4bit_compute_dtype=torch.bfloat16))
    if os.environ.get("LLM_ADAPTER"):
        from peft import PeftModel
        model = PeftModel.from_pretrained(model, os.environ["LLM_ADAPTER"])
    LLM.update(tok=tok, model=model.eval(), qwen="qwen" in base.lower())


def generate(msgs, max_new=160):
    import torch
    tok, model = LLM["tok"], LLM["model"]
    kw = {"enable_thinking": False} if LLM["qwen"] else {}
    text = tok.apply_chat_template(msgs, tokenize=False, add_generation_prompt=True, **kw)
    ids = tok(text, return_tensors="pt", add_special_tokens=False).to(model.device)
    with torch.no_grad():
        g = model.generate(**ids, max_new_tokens=max_new, do_sample=False, pad_token_id=tok.pad_token_id or tok.eos_token_id)
    return tok.decode(g[0, ids["input_ids"].shape[1]:], skip_special_tokens=True).strip()


def lang_of(text):
    tr = len(TR_WORDS.findall(text)) + len(TR_CHARS.findall(re.sub(r"\b[A-ZÇĞİÖŞÜ]\w*", "", text)))
    return "en" if len(EN_WORDS.findall(text)) > tr else "tr"


def norm(s):
    return (s or "").translate(str.maketrans("İIıŞşĞğÜüÖöÇç", "iiissgguuoocc")).lower()


def extract_filters(message, today, history):
    if LLM:
        ctx = "\n".join(f"{h.get('role')}: {h.get('text')}" for h in history[-10:])
        r = {"task": "filter", "today": today, "message": (ctx + "\nuser: " + message) if ctx else message}
        f = parse(generate(messages(r)))
        if f is not None and isinstance(f.get("categories", []), list):
            return f, "llm"
    return rule_filter(message, today), "keyword"


def apply_filters(events, f, relax=()):
    def ok(e):
        if f.get("categories") and e["category"] not in f["categories"]:
            return False
        if "date" not in relax and f.get("date_from") and e["date"] < f["date_from"]:
            return False
        if "date" not in relax and f.get("date_to") and e["date"] > f["date_to"]:
            return False
        if "district" not in relax and f.get("district") and norm(e["district"]) != norm(f["district"]):
            return False
        if f.get("free") and e["price"] != 0:
            return False
        if f.get("max_price") is not None and e["price"] > f["max_price"]:
            return False
        if f.get("student_discount") and not e.get("student_discount"):
            return False
        if f.get("accessible") and not e.get("accessible"):
            return False
        if f.get("tags") and not {norm(t) for t in f["tags"]} & {norm(t) for t in e.get("tags", [])}:
            return False
        return True
    return [e for e in events if ok(e)]


def write_reply(message, lang, chosen, relaxed):
    if LLM and chosen:
        facts = "; ".join(f"{e['name']} ({e['date']} {e['time']}, {e['venue']}, {e['district']}, "
                          f"{'ücretsiz' if e['price'] == 0 else str(e['price']) + ' TL'})" for e in chosen)
        sys = ("Etkinlik asistanısın. Kullanıcıya 1-2 cümlelik kısa, doğal bir cevap yaz. Sadece verilen etkinliklerden bahset, "
               "etkinlik uydurma. " + ("Türkçe yaz." if lang == "tr" else "Write in English."))
        out = generate([{"role": "system", "content": sys},
                        {"role": "user", "content": f"Mesaj: {message}\nEtkinlikler: {facts}" + (f"\nNot: {relaxed} gevşetildi." if relaxed else "")}], 120)
        if out:
            return out
    if not chosen:
        return ("Aradığın kriterlere uyan bir etkinlik bulamadım. Farklı bir tarih ya da kategori deneyebilirsin."
                if lang == "tr" else "I couldn't find an event matching your criteria. Try another date or category.")
    names = ", ".join(e["name"] for e in chosen)
    if lang == "tr":
        pre = {"district": "Bu semtte bulamadım ama yakınlarda ", "date": "O tarihte bulamadım ama başka günlerde "}.get(relaxed, "")
        return f"{pre}şunları buldum: {names}." if pre else f"Şunları buldum: {names}."
    pre = {"district": "Nothing in that district, but nearby ", "date": "Nothing on those dates, but on other days "}.get(relaxed, "")
    return f"{pre or 'Here is what I found: '}{names}."


def answer(req, rank_fn):
    """req: YANKI_MODEL.md bölüm 3 gövdesi. rank_fn(user_id, interests, interest_tags, ids, k) -> sıralı id listesi."""
    message = (req.get("message") or "").strip()[:1000]
    lang = lang_of(message)
    f, src = extract_filters(message, req["today"], req.get("history") or [])
    events = [e for e in req.get("events") or [] if e.get("date", "") >= req["today"]]
    relaxed = None
    found = apply_filters(events, f)
    if not found and f.get("district"):
        found, relaxed = apply_filters(events, f, ("district",)), "district"
    if not found and (f.get("date_from") or f.get("date_to")):
        found, relaxed = apply_filters(events, f, ("district", "date")), "date"
    nofilter = not any(f.get(k) for k in ("categories", "date_from", "date_to", "district", "max_price", "free",
                                          "student_discount", "accessible", "tags"))
    if nofilter and not re.search(r"öner|suggest|recommend|bir şey|something|ne var|what's on", message, re.I):
        return {"reply": "Merhaba! Ne tür bir etkinlik arıyorsun?" if lang == "tr" else "Hi! What kind of event are you looking for?",
                "event_ids": [], "filters": f, "filter_source": src}
    ids = rank_fn(req.get("user_id", ""), req.get("interests") or [], req.get("interest_tags") or [], [e["id"] for e in found], 3)
    by_id = {e["id"]: e for e in found}
    chosen = [by_id[i] for i in ids if i in by_id][:3]
    return {"reply": write_reply(message, lang, chosen, relaxed), "event_ids": [e["id"] for e in chosen],
            "filters": f, "filter_source": src}
