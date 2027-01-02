"""Dative, genitive, and the cases after prepositions."""

from app.german.rules.registry import rule
from app.german.rules.verb_patterns import is_reflexive, prepositions_of_verbs

_ARTICLES = {"ART", "PPOSAT", "PDAT", "PIAT", "PRELAT", "PWAT"}
_PRONOUNS = {"PPER", "PRF", "PDS", "PIS", "PPOSS", "PRELS", "PWS"}


def _article_of(noun):
    return next((t for t in noun.children if t.tag_ in _ARTICLES), None)


def _with_article(noun):
    article = _article_of(noun)
    return [noun] if article is None else [article, noun]


@rule("dative-object")
def dative_object(sent):
    for token in sent:
        if token.dep_ == "da" and token.head.tag_.startswith("V") and not is_reflexive(token):
            yield _with_article(token)


@rule("genitive")
def genitive(sent):
    for noun in sent:
        if noun.dep_ == "ag" and noun.tag_ == "NN" and noun.head.pos_ in {"NOUN", "PROPN"}:
            yield _with_article(noun)


def _with_visible_case(sent, words, cases=None):
    """Yield a preposition with its article and noun. 'nach Hause' shows no case."""
    belongs_to_verb = prepositions_of_verbs(sent)
    for word in sent:
        if word.tag_ not in {"APPR", "APPRART"} or word.lemma_.lower() not in words or word in belongs_to_verb:
            continue
        if word.lower_ == "für" and word.i > sent.start and word.nbor(-1).lower_ == "was":  # 'was für ein Tag'
            continue
        noun = next((t for t in word.children if t.dep_ == "nk" and t.i > word.i), None)
        if noun is None or noun.pos_ == "ADJ":  # 'am schnellsten' is a superlative
            continue
        article = _article_of(noun)
        if word.tag_ != "APPRART" and article is None and noun.tag_ not in _PRONOUNS:
            continue
        shown = article if article is not None else noun
        if cases is None or cases & set(shown.morph.get("Case")):
            yield [word, *_with_article(noun)]


@rule("accusative-preposition")
def accusative_preposition(sent):
    return _with_visible_case(sent, {"durch", "für", "gegen", "ohne", "um"})


@rule("dative-preposition")
def dative_preposition(sent):
    return _with_visible_case(sent, {"aus", "bei", "mit", "nach", "seit", "von", "zu"})


@rule("two-way-preposition")
def two_way_preposition(sent):
    return _with_visible_case(
        sent, {"an", "auf", "hinter", "in", "neben", "über", "unter", "vor", "zwischen"}
    )


@rule("genitive-preposition")
def genitive_preposition(sent):
    return _with_visible_case(sent, {"trotz", "während", "wegen", "statt", "anstatt"}, {"Gen"})
