FROM python:3.13-slim AS base
WORKDIR /srv
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
COPY requirements.txt constraints.txt ./
# The spaCy model is a normal package here, so nothing is downloaded at run time.
RUN pip install --no-cache-dir --root-user-action=ignore -r requirements.txt -c constraints.txt

FROM base AS test
COPY requirements-test.txt pytest.ini ./
RUN pip install --no-cache-dir --root-user-action=ignore -r requirements-test.txt -c constraints.txt
COPY app ./app
COPY tests ./tests
CMD ["pytest"]

FROM base AS runtime
COPY app ./app
RUN useradd --system analyzer
USER analyzer
EXPOSE 8000
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=3 \
  CMD ["python", "-c", "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health', timeout=2)"]
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
