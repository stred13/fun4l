import pytest
from fastapi.testclient import TestClient

from app.main import app


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as test_client:
        yield test_client


def test_analyze_has_the_shape_of_the_spec(client):
    text = "She has lived in Helsinki since 2019."
    response = client.post("/analyze", json={"language": "en", "text": text})
    assert response.status_code == 200
    body = response.json()
    assert set(body) == {"sentences"}
    [sentence] = body["sentences"]
    assert set(sentence) == {"text", "words", "rules"}
    assert sentence["text"] == text
    assert set(sentence["words"][0]) == {"start", "end", "form", "lemma", "pos", "features"}
    assert sentence["rules"] == [
        {"id": "present-perfect", "matches": [[{"start": 4, "end": 7}, {"start": 8, "end": 13}]]}
    ]


@pytest.mark.parametrize("language", ["fi", "EN", "DE", ""])
def test_unsupported_language(client, language):
    assert client.post("/analyze", json={"language": language, "text": "Moi."}).status_code == 422


@pytest.mark.parametrize("body", [{}, {"language": "en"}, {"text": "Hi."}])
def test_missing_field(client, body):
    assert client.post("/analyze", json=body).status_code == 422


def test_blank_text(client):
    response = client.post("/analyze", json={"language": "en", "text": " "})
    assert response.json() == {"sentences": []}


def test_health(client):
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json() == {"status": "ok", "modelLoaded": True}
