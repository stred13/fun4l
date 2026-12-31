"""HTTP interface of the analyzer. The contract is in docs/SPEC.md, section 5."""

from typing import Literal

from fastapi import FastAPI
from pydantic import BaseModel

from app.analysis import analyze
from app.model import nlp

app = FastAPI(title="Grammar Graph analyzer")


class AnalyzeRequest(BaseModel):
    language: Literal["en"]  # any other language gives a 422 response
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
    return AnalyzeResponse(sentences=analyze(request.text))


@app.get("/health")
def health() -> Health:
    # The model is loaded on import, so the service cannot answer without it.
    return Health(status="ok", modelLoaded=nlp.has_pipe("parser"))
