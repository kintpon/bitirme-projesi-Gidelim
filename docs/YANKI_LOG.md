# Yankı — ilerleme günlüğü

Bu dosya en fazla 300 satır tutulur: yeni girdi eklenince en eski girdiler özetlenir/silinir.
Kod dosyaları 500 satırı geçmez; geçecekse bölünür.

## 2026-12-15
- Repo incelendi, final rapor (bölüm 3.6-3.8) okundu; CLAUDE.local.md notlarıyla uyuştuğu doğrulandı.
- Plan: 14 adım (A. öneri modeli 1-4, B. servis 5-6, C. LLM 7-10, D. asistan+etiketleme 11-14).
  Tam plan: proje sohbetindeki Claude Docs belgesi.
- Kararlar: kod `yankı` dalında `main.py` yanında; eğitim kullanıcının bilgisayarında (RTX 3060,
  32 GB RAM); Qwen/Llama eşit test edilecek; servis önce yerelde, sonra sunucuda; asistan mesajın
  dilinde cevap verir.
- `yankı` dalı `main`'e fast-forward edildi (1c43060).
- Tuğra için DB migration taslağı + `recommendations` hard-filter kodu yazıldı:
  `docs/YANKI_ML_TODO_TUGRA.md` (henüz backend'e uygulanmadı, Tuğra'nın onayı bekleniyor).
- `CLAUDE.md` eklendi (yerel Claude Code oturumları için özet context).
- **Durum:** adım 1 (sentetik veri) başlamadı. Kullanıcı "dur" dedi, henüz kod yazılmadı.
- **Bekleyen:** kesin teslim tarihi, masaüstü/dizüstü teyidi (VRAM için).
