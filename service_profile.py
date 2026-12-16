"""Servis: istekteki profil alanlarından kullanıcı özelliği, bonus ve sert filtre (docs/YANKI_SERVIS.md)."""
import numpy as np
import torch

from recsys_data import CATS, SLOTS, YEAR, multihot


def has_profile(r):
    return bool(r.interests or r.interest_tags or r.dislikes or r.free_time or r.budget_max is not None
                or r.birth_year is not None or r.is_student or r.prefers_accessible)


def user_vec(r, D, mean):
    """user_features düzeni: ilgi, sevilmeyen, etiket, boş zaman, [bütçe_min, bütçe_max, yaş, öğrenci, erişilebilir]."""
    x = mean.clone()
    nc, t0 = len(CATS), 2 * len(CATS)
    nt = len(D.tags)
    x[0, :nc] = torch.as_tensor(multihot([r.interests], CATS)[0])
    x[0, nc:t0] = torch.as_tensor(multihot([r.dislikes], CATS)[0])
    x[0, t0:t0 + nt] = torch.as_tensor(multihot([r.interest_tags], D.tags)[0])
    x[0, t0 + nt:t0 + nt + 4] = torch.as_tensor(multihot([r.free_time], SLOTS)[0])
    n = t0 + nt + 4
    if r.budget_min is not None:
        x[0, n] = float(np.log1p(r.budget_min) / 8)
    if r.budget_max is not None:
        x[0, n + 1] = float(np.log1p(r.budget_max) / 8)
    if r.birth_year is not None:
        x[0, n + 2] = (YEAR - r.birth_year) / 60
    x[0, n + 3] = float(r.is_student)
    x[0, n + 4] = float(r.prefers_accessible)
    return x


def allowed_mask(r, D):
    """Sert filtre: sevilmeyen kategori, bütçe üstü, yaş sınırı. Alan verilmediyse o filtre uygulanmaz."""
    ok = np.ones(D.E, bool)
    if r.dislikes:
        ok &= ~np.isin(D.ev_cat, [CATS.index(c) for c in r.dislikes if c in CATS])
    if r.budget_max is not None:
        ok &= D.ev.price.to_numpy() <= r.budget_max
    if r.birth_year is not None:
        ok &= D.ev_age <= YEAR - r.birth_year
    return ok


def bonus(r, D, coef):
    """tag/slot/acc/stu eşleşmeleri (ranking.bonus_parts'ın tek kullanıcılık hâli), katsayılarla toplanmış."""
    s = coef["tag"] * ((multihot([r.interest_tags], D.tags) @ multihot(D.ev_tags_l, D.tags).T)[0] > 0)
    s = s + coef["slot"] * (multihot([r.free_time], SLOTS)[0][D.ev_slot] > 0)
    if r.prefers_accessible:
        s = s + coef["acc"] * D.ev.accessible.to_numpy()
    if r.is_student:
        s = s + coef["stu"] * D.ev.student_discount.to_numpy()
    return s
