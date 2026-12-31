"""Tenses and the future. The shapes are explained in VerbGroup.shape."""

from app.rules.registry import rule
from app.rules.verbs import going_to_infinitive, to_of, verb_groups


def _groups(sent, matches_shape):
    for group in verb_groups(sent):
        if matches_shape(group.shape) and going_to_infinitive(group.head) is None:
            yield group.tokens


@rule("present-simple")
def present_simple(sent):
    return _groups(sent, lambda shape: shape in {"present", "do:present base"})


@rule("present-continuous")
def present_continuous(sent):
    return _groups(sent, lambda shape: shape in {"be:present ing", "be:present being participle"})


@rule("past-simple")
def past_simple(sent):
    return _groups(sent, lambda shape: shape in {"past", "do:past base"})


@rule("past-continuous")
def past_continuous(sent):
    return _groups(sent, lambda shape: shape in {"be:past ing", "be:past being participle"})


@rule("present-perfect")
def present_perfect(sent):
    return _groups(sent, lambda shape: shape in {"have:present participle", "have:present been participle"})


@rule("present-perfect-continuous")
def present_perfect_continuous(sent):
    return _groups(sent, lambda shape: shape == "have:present been ing")


@rule("past-perfect")
def past_perfect(sent):
    # The catalog has no past perfect continuous, so 'had been waiting' is here.
    return _groups(
        sent,
        lambda shape: shape in {"have:past participle", "have:past been participle", "have:past been ing"},
    )


@rule("future-will")
def future_will(sent):
    return _groups(sent, lambda shape: shape.startswith("will "))


@rule("be-going-to")
def be_going_to(sent):
    for group in verb_groups(sent):
        infinitive = going_to_infinitive(group.head)
        if infinitive is not None:
            yield [*group.tokens, to_of(infinitive), infinitive]
