# Öneri modeli ölçümleri (sentetik veri, zamana göre bölme)

Bonus katsayıları ve λ seed 0 modeliyle doğrulamada ayarlandı: {'bonus': {'tag': 0.2, 'slot': 0.02, 'acc': 0.0, 'stu': 0.02}, 'lambda': 0.5}. Model sonuçları 3 seed ortalaması ± std.

## Doğrulama (%80-90 eğitim sonrası)

330 kullanıcı, kullanıcı başına ortalama 87 aday

| yöntem | precision@5 | recall@5 | ndcg@5 | precision@10 | recall@10 | ndcg@10 | cat_coverage@10 |
|---|---|---|---|---|---|---|---|
| popülerlik | 0.014 | 0.051 | 0.030 | 0.021 | 0.160 | 0.067 | 0.641 |
| SQL yedek | 0.026 | 0.089 | 0.055 | 0.021 | 0.140 | 0.073 | 0.790 |
| two-tower | 0.029 ±0.000 | 0.104 ±0.007 | 0.068 ±0.002 | 0.026 ±0.001 | 0.193 ±0.009 | 0.099 ±0.005 | 0.277 ±0.003 |
| two-tower + bonus + MMR | 0.031 ±0.001 | 0.107 ±0.005 | 0.072 ±0.002 | 0.029 ±0.003 | 0.203 ±0.018 | 0.105 ±0.008 | 0.316 ±0.003 |

## Test (son %10)

319 kullanıcı, kullanıcı başına ortalama 45 aday

| yöntem | precision@5 | recall@5 | ndcg@5 | precision@10 | recall@10 | ndcg@10 | cat_coverage@10 |
|---|---|---|---|---|---|---|---|
| popülerlik | 0.059 | 0.210 | 0.129 | 0.050 | 0.359 | 0.181 | 0.631 |
| SQL yedek | 0.056 | 0.204 | 0.147 | 0.048 | 0.342 | 0.196 | 0.805 |
| two-tower | 0.049 ±0.003 | 0.174 ±0.008 | 0.112 ±0.009 | 0.047 ±0.001 | 0.338 ±0.011 | 0.169 ±0.009 | 0.343 ±0.008 |
| two-tower + bonus + MMR | 0.054 ±0.002 | 0.193 ±0.009 | 0.128 ±0.004 | 0.048 ±0.001 | 0.346 ±0.006 | 0.181 ±0.004 | 0.400 ±0.009 |
