"""Word order in main clauses, and words that link clauses."""

from app.german.corrections import ends_with
from app.german.rules.clauses import QUESTION_WORDS
from app.german.rules.registry import rule
from app.german.verbs import IMPERATIVE, verb_groups

_ADVERBS = {"deshalb", "deswegen", "darum", "trotzdem", "außerdem", "dann", "sonst"}
_PAIRS = [
    (["nicht", "nur"], ["sondern", "auch"]),
    (["entweder"], ["oder"]),
    (["weder"], ["noch"]),
    (["sowohl"], ["als", "auch"]),
    (["sowohl"], ["wie", "auch"]),
]


@rule("inversion")
def inversion(sent):
    if ends_with(sent, "?"):
        return
    for group in verb_groups(sent):
        verb, subject = group.finite, group.subject
        if verb.i == sent.start or subject is None or group.tense == IMPERATIVE:
            continue
        if subject.left_edge.i != verb.i + 1:
            continue
        before = verb.nbor(-1)
        # 'und gehen wir' and a quotation mark start a clause of their own.
        if before.tag_ == "KON" or before.is_quote and before.i == sent.start or before.lower_ in QUESTION_WORDS:
            continue
        # 'Tom nahm Paracetamol': two nouns without an article do not show which one is the subject.
        if before.tag_ in {"NE", "NN"} and subject.tag_ in {"NE", "NN"} and not list(subject.children):
            if before.dep_ in {"oa", "sb", "pd"}:
                continue
        yield [verb, *subject.subtree] if len(list(subject.subtree)) <= 3 else [verb, subject]


@rule("connector-adverb")
def connector_adverb(sent):
    for group in verb_groups(sent):
        verb = group.finite
        if verb.i > sent.start and verb.nbor(-1).lower_ in _ADVERBS:
            yield [verb.nbor(-1), verb]


def _find(sent, words, start):
    for token in sent:
        end = token.i + len(words)
        if token.i >= start and end <= sent.end and [t.lower_ for t in sent.doc[token.i : end]] == words:
            return list(sent.doc[token.i : end])
    return None


@rule("paired-conjunction")
def paired_conjunction(sent):
    for first, second in _PAIRS:
        opening = _find(sent, first, sent.start)
        closing = _find(sent, second, opening[-1].i + 1) if opening else None
        if closing:
            yield [*opening, *closing]
