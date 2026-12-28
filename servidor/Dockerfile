FROM mcr.microsoft.com/playwright/python:v1.55.0-noble

WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY taquanto ./taquanto

ENV PASTA_DADOS=/dados TZ=America/Sao_Paulo PYTHONUNBUFFERED=1
RUN mkdir -p /dados && chown pwuser:pwuser /dados
VOLUME /dados
USER pwuser
EXPOSE 8077
HEALTHCHECK --interval=60s --timeout=5s --start-period=20s \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8077/api/saude', timeout=4)"
CMD ["uvicorn", "taquanto.api:app", "--host", "0.0.0.0", "--port", "8077"]
