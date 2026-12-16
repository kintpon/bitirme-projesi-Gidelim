# Hugging Face Spaces (Docker, ücretsiz CPU) için öneri servisi. Model build sırasında seed'li olarak üretilir:
# sentetik veri (seed sabit) -> two_tower (torch.manual_seed(0)) -> ranking (katsayılar doğrulamada ayarlanır).
FROM python:3.13-slim
RUN useradd -m -u 1000 user
WORKDIR /app
RUN chown user:user /app
COPY requirements_ml.txt .
RUN pip install --no-cache-dir torch==2.16.0 --index-url https://download.pytorch.org/whl/cpu \
 && pip install --no-cache-dir -r requirements_ml.txt
COPY --chown=user . .
USER user
RUN python synthetic_data.py && python two_tower.py && python ranking.py
EXPOSE 7860
# LLM_BASE tanımlı olmadığı için LLM yüklenmez; asistan backend'in anahtar kelime yedeğiyle çalışır (LLM_URL boş).
CMD uvicorn service:app --host 0.0.0.0 --port ${PORT:-7860}
