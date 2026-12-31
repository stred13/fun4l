"""Expressions that work like modal verbs: 'have to', 'be able to', 'had better', 'would rather'."""

from app.rules.registry import rule
from app.rules.verbs import have_to_infinitive, is_verb, lower, to_of, verb_group, verb_groups


@rule("have-to")
def have_to(sent):
    for group in verb_groups(sent):
        infinitive = have_to_infinitive(group.head)
        if infinitive is not None:
            yield [*group.tokens, to_of(infinitive), infinitive]


@rule("be-able-to")
def be_able_to(sent):
    for able in sent:
        if lower(able) not in {"able", "unable"} or not is_verb(able.head):
            continue
        for infinitive in able.children:
            if is_verb(infinitive) and to_of(infinitive) is not None:
                yield [*verb_group(able.head).tokens, able, to_of(infinitive), infinitive]


@rule("had-better")
def had_better(sent):
    for better in sent:
        if lower(better) != "better" or better.i == sent.start or lower(better.nbor(-1)) not in {"had", "'d"}:
            continue
        # A base verb follows: 'had better (not) go'. 'He had better grades' has a noun.
        following = [t for t in sent if better.i < t.i <= better.i + 2]
        for token in following:
            if token.tag_ == "VB":
                yield [better.nbor(-1), better, token]
                break
            if token.pos_ not in {"PART", "ADV"}:
                break


@rule("would-rather")
def would_rather(sent):
    for rather in sent:
        if lower(rather) != "rather":
            continue
        verb = rather.head
        would = next((t for t in sent if t.i < rather.i <= t.i + 3 and lower(t) in {"would", "'d"}), None)
        if would is not None and is_verb(verb) and verb.i > rather.i:
            yield [would, rather, verb]
