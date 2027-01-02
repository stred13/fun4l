"""Clauses with the verb at the end."""

from app.german.rules.registry import rule
from app.german.verbs import group_of, is_infinitive, zu_of

QUESTION_WORDS = set(
    "wer wen wem wessen was wann wo wohin woher warum wieso weshalb wie welche welcher welches welchen welchem "
    "womit wofür worauf woran worüber wovon wozu wonach worum wodurch wogegen worin woraus wobei wovor".split()
)


def _clauses(sent, links):
    for word in sent:
        if word.lower_ in links and word.tag_ == "KOUS":
            group = group_of(word)
            # The verb of such a clause stands after its conjunction.
            if group is not None and group.finite.i > word.i:
                yield word, group


def _before(word, sent):
    return word.nbor(-1).lower_ if word.i > sent.start else ""


def _explains_pronoun(word, sent):
    """In 'Ich tue das, was er sagt', the clause explains 'das' and asks nothing."""
    return word.lower_ == "was" and any(
        t.i < word.i and t.tag_ in {"PDS", "PIS"} and t.lower_ in {"das", "dem", "alles", "etwas", "nichts", "vieles"}
        for t in sent
    )


def _is_relative(group):
    """'Weißt du, wo er ist?' is a question, because its clause depends on a verb."""
    return group.finite.dep_ == "rc" and not group.finite.head.tag_.startswith("V")


@rule("relativsatz")
def relativsatz(sent):
    for word in sent:
        if word.tag_ not in {"PRELS", "PRELAT"} and not (word.lower_ == "wo" and word.tag_ == "PWAV"):
            continue
        group = group_of(word)
        if group is not None and _is_relative(group) and group.finite.i > word.i:
            yield [word, *group.tokens]


@rule("dass-clause")
def dass_clause(sent):
    for word, group in _clauses(sent, {"dass", "daß"}):
        if _before(word, sent) != "so":
            yield [word, *group.tokens]


@rule("indirect-question")
def indirect_question(sent):
    for word, group in _clauses(sent, {"ob"}):
        if _before(word, sent) != "als":
            yield [word, *group.tokens]
    for word in sent:
        if word.lower_ not in QUESTION_WORDS or word.tag_ in {"KOUS", "KOKOM", "PRELS"} or _explains_pronoun(word, sent):
            continue
        group = group_of(word)
        if group is None or _is_relative(group) or group.finite.dep_ not in {"oc", "rc"}:
            continue
        # In a direct question the verb comes before the subject. The model does not always find the subject.
        subject = group.subject.i if group.subject is not None else word.i + 1
        if word.i <= subject < group.finite.i:
            yield [word, *group.tokens]


def _adverb_clauses(sent, links):
    return ([word, *group.tokens] for word, group in _clauses(sent, links))


@rule("time-clause")
def time_clause(sent):
    return _adverb_clauses(sent, {"als", "während", "nachdem", "bevor", "ehe", "bis", "sobald", "seit", "seitdem"})


@rule("reason-clause")
def reason_clause(sent):
    return _adverb_clauses(sent, {"weil", "da"})


@rule("contrast-clause")
def contrast_clause(sent):
    return _adverb_clauses(sent, {"obwohl"})


def um_of(infinitive):
    return next((t for t in infinitive.children if t.lower_ == "um" and t.tag_ == "KOUI"), None)


@rule("purpose-clause")
def purpose_clause(sent):
    yield from _adverb_clauses(sent, {"damit"})
    for verb in sent:
        um = um_of(verb)
        if um is not None and verb.tag_ == "VVIZU":
            yield [um, verb]
        elif um is not None and is_infinitive(verb) and zu_of(verb) is not None:
            yield [um, zu_of(verb), verb]
