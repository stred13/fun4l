"""Questions, commands and 'there is'."""

from app.rules.registry import rule
from app.rules.verbs import (
    ends_with_question_mark,
    has_subject,
    is_verb,
    lower,
    question_tag_words,
    verb_group,
    verb_groups,
)

_QUESTION_TAGS = {"WDT", "WP", "WP$", "WRB"}
_SUBJECTS = {"nsubj", "nsubjpass", "csubj", "csubjpass", "expl"}

def _words(sent):
    return [t for t in sent if not t.is_punct and not t.is_space]


@rule("question-tag")
def questionquestion_tag_words(sent):
    tag = question_tag_words(sent)
    if tag:
        yield tag


def _question_word(sent):
    """Return the question word at the start, also in 'With whom' and 'And where'."""
    for token in _words(sent)[:2]:
        if token.tag_ in _QUESTION_TAGS:
            return token
        if token.pos_ not in {"ADP", "CCONJ"}:
            return None
    return None


def _clause_verb(token):
    return next((t for t in token.ancestors if is_verb(t) and t.dep_ not in {"aux", "auxpass"}), None)


@rule("wh-question")
def wh_question(sent):
    word = _question_word(sent)
    if word is None or not ends_with_question_mark(sent) or question_tag_words(sent):
        return
    verb = _clause_verb(word)
    # 'When he came, was it late?' only starts with a time clause.
    if verb is not None and verb.dep_ != "advcl":
        yield [word, *verb_group(verb).tokens]


@rule("yes-no-question")
def yes_no_question(sent):
    if not ends_with_question_mark(sent) or _question_word(sent) or question_tag_words(sent):
        return
    group = verb_group(sent.root)
    subject = next((t for t in sent.root.children if t.dep_ in _SUBJECTS), None)
    if is_verb(sent.root) and subject is not None and group.tokens[0].i < subject.i:
        yield group.tokens


@rule("imperative")
def imperative(sent):
    verb = sent.root
    if verb.tag_ != "VB" or ends_with_question_mark(sent) or has_subject(verb):
        return
    group = verb_group(verb)
    if not group.is_infinitive and all(t.lemma_ == "do" for t in group.auxiliaries):
        yield group.tokens


@rule("there-is")
def there_is(sent):
    for group in verb_groups(sent):
        there = next((t for t in group.head.children if t.dep_ == "expl" and lower(t) == "there"), None)
        if there is not None and group.head.lemma_ == "be":
            yield [there, *group.tokens]
