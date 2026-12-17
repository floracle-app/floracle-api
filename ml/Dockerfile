FROM python:3.11-slim
WORKDIR /app/ml

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . .

ENV PYTHONUNBUFFERED=1 \
    FLORACLE_MODEL_DIR=/models

EXPOSE 8082
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
    CMD python -c "import urllib.request; urllib.request.urlopen('http://localhost:8082/health', timeout=4)"

CMD ["sh", "-c", "python seed_model_dir.py && exec python service.py"]
