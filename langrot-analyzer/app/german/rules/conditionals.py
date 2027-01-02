"""Conditions and wishes with 'wenn'."""

from app.german.rules.registry import rule
from app.german.rules.verb_forms import is_past_konjunktiv, is_present_konjunktiv, is_wished
from app.german.verbs import KONJUNKTIV_2, group_of, verb_groups


def _conditions(sent):
    """Yield 'wenn', the verb group of its clause and the one of the main part, which may be missing."""
    for word in sent:
        if word.lower_ not in {"wenn", "falls"} or word.tag_ != "KOUS":
            continue
        if word.i > sent.start and word.nbor(-1).lower_ in {"als", "wie"}:
            continue
        condition = group_of(word)
        if condition is None:
            continue
        outside = condition.finite.head
        main = group_of(outside) if outside != condition.finite else None
        yield word, condition, main if main != condition else None


@rule("conditional-real")
def conditional_real(sent):
    for word, condition, main in _conditions(sent):
        if condition.tense != KONJUNKTIV_2 and main is not None:
            yield [word, *condition.tokens, *main.tokens]


@rule("conditional-unreal")
def conditional_unreal(sent):
    for word, condition, main in _conditions(sent):
        if main is not None and is_present_konjunktiv(condition) and is_present_konjunktiv(main):
            yield [word, *condition.tokens, *main.tokens]


@rule("conditional-unreal-past")
def conditional_unreal_past(sent):
    for word, condition, main in _conditions(sent):
        if main is not None and is_past_konjunktiv(condition) and is_past_konjunktiv(main):
            yield [word, *condition.tokens, *main.tokens]


@rule("wish")
def wish(sent):
    groups = verb_groups(sent)
    for group in groups:
        if is_wished(group):
            for other in groups:
                if other.finite.head == group.finite and other.tense == KONJUNKTIV_2:
                    yield [*group.tokens, *other.tokens]
    for word, condition, main in _conditions(sent):
        particle = next((t for t in sent if t.i > word.i and t.lower_ in {"doch", "nur", "bloß"}), None)
        if main is None and particle is not None and condition.tense == KONJUNKTIV_2:
            yield [word, particle, *condition.tokens]
