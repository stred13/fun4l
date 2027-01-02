"""Questions, commands and 'es gibt'."""

from app.german.corrections import ends_with, first_word
from app.german.rules.clauses import QUESTION_WORDS
from app.german.rules.registry import rule
from app.german.verbs import IMPERATIVE, group_of, is_finite, verb_groups


def _question_word(sent):
    """Return the question word at the start, also in 'Mit wem'."""
    first = first_word(sent)
    if first is None:
        return None
    if first.tag_ == "APPR" and first.i + 1 < sent.end:
        first = first.nbor(1)
    return first if first.lower_ in QUESTION_WORDS else None


@rule("w-question")
def w_question(sent):
    word = _question_word(sent)
    if word is None or not ends_with(sent, "?"):
        return
    # The first finite verb: 'Wo wohnt der Mann, der ...?'
    group = next((g for g in verb_groups(sent) if g.finite.i > word.i), None)
    if group is not None:
        yield [word, *group.tokens]


@rule("yes-no-question")
def yes_no_question(sent):
    first = first_word(sent)
    if first is not None and ends_with(sent, "?") and is_finite(first):
        yield group_of(first).tokens


@rule("imperativ")
def imperativ(sent):
    for group in verb_groups(sent):
        if group.tense == IMPERATIVE:
            polite = [group.subject] if group.subject is not None else []
            yield [*group.tokens, *polite]


@rule("es-gibt")
def es_gibt(sent):
    for group in verb_groups(sent):
        if group.main.lemma_ != "geben" or group.subject is None or group.subject.lower_ != "es":
            continue
        children = {t.dep_ for verb in group.chain for t in verb.children}
        if "oa" in children and "da" not in children:
            yield [group.subject, *group.tokens]
