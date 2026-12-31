"""The four conditionals. Each match is 'if' and the verb groups of both parts."""

from collections.abc import Iterator

from spacy.tokens import Span, Token

from app.rules.registry import rule
from app.rules.verbs import VerbGroup, going_to_infinitive, is_verb, lower, verb_group


def _if_sentences(sent: Span) -> Iterator[tuple[Token, VerbGroup, VerbGroup]]:
    """Yield 'if', the verb group of its clause and the one of the main part."""
    for token in sent:
        if lower(token) != "if" or token.dep_ != "mark":
            continue
        condition = token.head
        # 'I wonder if ...' is a ccomp, not a condition. 'as if' compares.
        if condition.dep_ != "advcl" or not is_verb(condition):
            continue
        if token.i > sent.start and lower(token.nbor(-1)) == "as":
            continue
        main = condition.head
        # In 'I want to stay if it rains', the main verb is 'want'.
        while verb_group(main).is_infinitive and main.head is not main:
            main = main.head
        if is_verb(main):
            yield token, verb_group(condition), verb_group(main)


def _matches(sent, condition_fits, main_fits):
    for if_word, condition, main in _if_sentences(sent):
        if condition_fits(condition) and main_fits(main):
            yield [if_word, *condition.tokens, *main.tokens]


def _starts_with(group: VerbGroup, modals: set[str]) -> bool:
    return group.shape.split()[0] in modals


def _is_modal_perfect(group: VerbGroup) -> bool:
    return group.shape.split()[1:2] == ["have"]


@rule("conditional-0")
def conditional_0(sent):
    return _matches(
        sent,
        lambda condition: condition.is_present,
        # 'If it rains, I am going to stay' is about the future.
        lambda main: main.is_present and going_to_infinitive(main.head) is None,
    )


@rule("conditional-1")
def conditional_1(sent):
    return _matches(
        sent,
        lambda condition: condition.is_present,
        lambda main: _starts_with(main, {"will", "can", "ca", "may"}),
    )


@rule("conditional-2")
def conditional_2(sent):
    return _matches(
        sent,
        lambda condition: condition.is_past and not condition.shape.startswith("have:past"),
        lambda main: _starts_with(main, {"would", "could", "might"}) and not _is_modal_perfect(main),
    )


@rule("conditional-3")
def conditional_3(sent):
    return _matches(
        sent,
        lambda condition: condition.shape.startswith("have:past"),
        lambda main: _starts_with(main, {"would", "could", "might"}) and _is_modal_perfect(main),
    )
