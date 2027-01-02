"""HTTP interface of the analyzer. The contract is in docs/SPEC.md, section 5."""

from typing import Literal

from fastapi import FastAPI
from pydantic import BaseModel

from app import german, model
from app.analysis import analyze

app = FastAPI(title="Grammar Graph analyzer")


class AnalyzeRequest(BaseModel):
    language: Literal["en", "de"]  # any other language gives a 422 response
    text: str


class Offsets(BaseModel):
    start: int
    end: int


class Word(Offsets):
    form: str
    lemma: str
    pos: str
    features: str


class RuleMatches(BaseModel):
    id: str
    matches: list[list[Offsets]]


class Sentence(BaseModel):
    text: str
    words: list[Word]
    rules: list[RuleMatches]


class AnalyzeResponse(BaseModel):
    sentences: list[Sentence]


class Health(BaseModel):
    status: str
    modelLoaded: bool


@app.post("/analyze")
def analyze_text(request: AnalyzeRequest) -> AnalyzeResponse:
    return AnalyzeResponse(sentences=analyze(request.text, request.language))


@app.get("/health")
def health() -> Health:
    # The models are loaded on import, so the service cannot answer without them.
    loaded = all(nlp.has_pipe("parser") for nlp in (model.nlp, german.nlp))
    return Health(status="ok", modelLoaded=loaded)
