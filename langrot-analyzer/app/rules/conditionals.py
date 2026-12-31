"""Conditionals and wishes. Each match is 'if' and the verb groups of both parts."""

from collections.abc import Iterator

from spacy.tokens import Span, Token

from app.rules.registry import rule
from app.rules.verbs import VerbGroup, going_to_infinitive, has_subject, is_verb, lower, verb_group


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


@rule("conditional-mixed")
def conditional_mixed(sent):
    """One part is about the past and the other is not."""
    for if_word, condition, main in _if_sentences(sent):
        if not condition.is_past or not _starts_with(main, {"would", "could", "might"}):
            continue
        if condition.shape.startswith("have:past") != _is_modal_perfect(main):
            yield [if_word, *condition.tokens, *main.tokens]


@rule("unless")
def unless(sent):
    for token in sent:
        if lower(token) == "unless" and is_verb(token.head):
            yield [token, *verb_group(token.head).tokens]


def _is_unreal(group: VerbGroup) -> bool:
    return group.is_past or _starts_with(group, {"would", "could"})


@rule("wish")
def wish(sent):
    for token in sent:
        if token.lemma_ == "wish" and is_verb(token):
            for verb in token.children:
                if verb.dep_ == "ccomp" and is_verb(verb) and has_subject(verb) and _is_unreal(verb_group(verb)):
                    yield [token, *verb_group(verb).tokens]
        elif lower(token) == "only" and token.i > sent.start and lower(token.nbor(-1)) == "if":
            verb = token.nbor(-1).head
            if is_verb(verb) and _is_unreal(verb_group(verb)):
                yield [token.nbor(-1), token, *verb_group(verb).tokens]
