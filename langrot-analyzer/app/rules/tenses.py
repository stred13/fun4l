"""Tenses and the future. The shapes are explained in VerbGroup.shape."""

from app.rules.registry import rule
from app.rules.verbs import (
    going_to_infinitive,
    have_to_infinitive,
    lower,
    question_tag_words,
    to_of,
    used_to_infinitive,
    verb_groups,
)


def _groups(sent, matches_shape):
    tag = question_tag_words(sent)
    for group in verb_groups(sent):
        if going_to_infinitive(group.head) or used_to_infinitive(group.head):
            continue
        # 'have got to' is not a perfect tense, and a question tag only repeats the tense.
        if lower(group.head) == "got" and have_to_infinitive(group.head) or group.head in tag:
            continue
        if matches_shape(group.shape):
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
    return _groups(sent, lambda shape: shape in {"have:past participle", "have:past been participle"})


@rule("past-perfect-continuous")
def past_perfect_continuous(sent):
    return _groups(sent, lambda shape: shape == "have:past been ing")


@rule("used-to")
def used_to(sent):
    for group in verb_groups(sent):
        infinitive = used_to_infinitive(group.head)
        if infinitive is not None:
            yield [*group.tokens, to_of(infinitive), infinitive]


_OTHER_FUTURES = {
    "will be ing": "future-continuous",
    "will have participle": "future-perfect",
    "will have been participle": "future-perfect",
    "will have been ing": "future-perfect-continuous",
}


@rule("future-will")
def future_will(sent):
    return _groups(sent, lambda shape: shape.startswith("will ") and shape not in _OTHER_FUTURES)


@rule("future-continuous")
def future_continuous(sent):
    return _groups(sent, lambda shape: _OTHER_FUTURES.get(shape) == "future-continuous")


@rule("future-perfect")
def future_perfect(sent):
    return _groups(sent, lambda shape: _OTHER_FUTURES.get(shape) == "future-perfect")


@rule("future-perfect-continuous")
def future_perfect_continuous(sent):
    return _groups(sent, lambda shape: _OTHER_FUTURES.get(shape) == "future-perfect-continuous")


@rule("be-going-to")
def be_going_to(sent):
    for group in verb_groups(sent):
        infinitive = going_to_infinitive(group.head)
        if infinitive is not None:
            yield [*group.tokens, to_of(infinitive), infinitive]
