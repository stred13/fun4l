"""Comparative and superlative."""

import re

from app.german.forms import PARTICIPLE, readings
from app.german.rules.registry import rule

_NO_MORE = {"nicht", "nie", "niemand", "nichts", "kein", "keine", "keinen", "keinem", "keiner", "keines"}


# 'hellste', but not 'erste', 'feste' or 'zwanzigste'.
_SUPERLATIVE = re.compile(r"(?!erst|letzt|fest|ernst|robust|trist|wüst|.*zigst|.*sst)(\w{2,}(?:st|ßt))e[nmrs]?")


def _has_degree(token, degree) -> bool:
    ending = {"Cmp": r"er", "Sup": r"[sß]t"}[degree]
    is_marked = degree in token.morph.get("Degree") and re.search(ending, token.lower_) is not None
    return token.pos_ in {"ADJ", "ADV"} and is_marked


def _looks_superlative(token) -> bool:
    """The model does not always mark 'das hellste Licht'."""
    match = _SUPERLATIVE.fullmatch(token.lower_)
    after_article = any(t.tag_ in {"ART", "PPOSAT", "APPRART"} for t in token.head.children if t.i < token.i)
    return token.tag_ == "ADJA" and match is not None and after_article and PARTICIPLE not in readings(match[1])


def is_comparative(token) -> bool:
    if token.lower_.startswith("weiter"):  # 'weitere Fragen' compares nothing
        return False
    if token.lower_ not in {"mehr", "weniger"}:
        return _has_degree(token, "Cmp")
    if token.lower_ == "weniger":
        return True
    # 'nicht mehr' and 'keine Zeit mehr' mean that something has ended.
    following = [t.lower_ for t in token.sent if t.i > token.i]
    return "als" in following or not any(t.lower_ in _NO_MORE for t in token.sent if t.i < token.i)


@rule("komparativ")
def komparativ(sent):
    return ([t] for t in sent if is_comparative(t))


@rule("superlativ")
def superlativ(sent):
    for token in sent:
        after_am = token.i > sent.start and token.nbor(-1).lower_ == "am"
        if _has_degree(token, "Sup") or _looks_superlative(token) or after_am and token.lower_.endswith("sten") and token.pos_ in {"ADJ", "ADV"}:
            yield [token.nbor(-1), token] if after_am else [token]


@rule("so-wie")
def so_wie(sent):
    for token in sent:
        if token.lower_ not in {"so", "genauso", "ebenso"} or token.i + 2 >= sent.end:
            continue
        quality = token.nbor(1)
        wie = next((t for t in sent if quality.i < t.i <= quality.i + 4 and t.lower_ == "wie"), None)
        if quality.pos_ in {"ADJ", "ADV"} and wie is not None:
            yield [token, quality, wie]


@rule("je-desto")
def je_desto(sent):
    def pair(words, start):
        for token in sent:
            if token.i >= start and token.lower_ in words and token.i + 1 < sent.end and is_comparative(token.nbor(1)):
                return [token, token.nbor(1)]
        return None

    first = pair({"je"}, sent.start)
    second = pair({"desto", "umso"}, first[-1].i) if first else None
    if second:
        yield [*first, *second]
