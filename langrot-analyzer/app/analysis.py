"""Turns a text into sentences, words and grammar rules."""

import re
from itertools import accumulate

from spacy.tokens import Span, Token

from app import german, model, rules

_BLANK_LINE = re.compile(r"\r?\n[^\S\n]*\n\s*")
_SPACE_LIKE = re.compile(r"\s")
_APOSTROPHE_LIKE = re.compile("[\u2018\u2019]")


_MODELS = {"en": model.nlp, "de": german.nlp}
_DETECT = {"en": rules.detect, "de": german.detect}


def analyze(text: str, language: str = "en") -> list[dict]:
    blocks = [block for block in _BLANK_LINE.split(text) if block.strip()]
    docs = _MODELS[language].pipe(_simplify(block) for block in blocks)
    return [
        _sentence(block, sent, _DETECT[language](sent))
        for block, doc in zip(blocks, docs, strict=True)
        for sent in doc.sents
        if sent.text.strip()
    ]


def _simplify(block: str) -> str:
    """Help the model with line breaks and curly apostrophes.

    One character always becomes one character, so positions stay the same.
    """
    return _APOSTROPHE_LIKE.sub("'", _SPACE_LIKE.sub(" ", block))


def _sentence(block: str, sent: Span, found: list[tuple[str, list[list[Token]]]]) -> dict:
    raw = block[sent.start_char : sent.end_char]
    first = sent.start_char + len(raw) - len(raw.lstrip())
    body = raw.strip()
    # units[i] is the UTF-16 position of character i. Characters outside the
    # basic plane, such as most emoji, take two units in Java and JavaScript.
    units = list(accumulate((2 if ord(c) > 0xFFFF else 1 for c in body), initial=0))

    def span(token: Token) -> dict:
        start = token.idx - first
        return {"start": units[start], "end": units[start + len(token)]}

    return {
        "text": body,
        "words": [
            {
                **span(token),
                "form": body[token.idx - first : token.idx - first + len(token)],
                "lemma": token.lemma_,
                "pos": token.pos_,
                "features": str(token.morph),
            }
            for token in sent
            if any(c.isalnum() for c in token.text)
        ],
        "rules": [
            {"id": rule_id, "matches": [[span(token) for token in match] for match in matches]}
            for rule_id, matches in found
        ],
    }
