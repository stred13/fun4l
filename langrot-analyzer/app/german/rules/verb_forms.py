"""Tenses, modal verbs, the subjunctive and the passive."""

from app.german.corrections import MODALS
from app.german.rules.registry import rule
from app.german.verbs import (
    KONJUNKTIV_1,
    KONJUNKTIV_2,
    PAST,
    PRESENT,
    group_of,
    is_infinitive,
    is_participle,
    verb_groups,
    zu_of,
)


def is_wished(group) -> bool:
    """'ich wünschte' starts a wish and is not about the past."""
    return group.verb == "wünschen" and group.tense in {PAST, KONJUNKTIV_2} and any(
        other.finite.head == group.finite and other.tense == KONJUNKTIV_2
        for other in verb_groups(group.finite.sent)
    )


@rule("praesens")
def praesens(sent):
    return (g.tokens for g in verb_groups(sent) if g.tense == PRESENT and g.is_simple)


@rule("present-since")
def present_since(sent):
    for word in sent:
        group = group_of(word) if word.lower_ == "seit" and word.tag_ == "APPR" else None
        if group is not None and group.tense == PRESENT and group.is_simple:
            yield [*group.tokens, word]


@rule("perfekt")
def perfekt(sent):
    return (g.tokens for g in verb_groups(sent) if g.tense == PRESENT and g.is_perfect)


@rule("praeteritum")
def praeteritum(sent):
    return (g.tokens for g in verb_groups(sent) if g.tense == PAST and g.is_simple and not is_wished(g))


@rule("plusquamperfekt")
def plusquamperfekt(sent):
    return (g.tokens for g in verb_groups(sent) if g.tense == PAST and g.is_perfect)


def _has_perfect_infinitive(group) -> bool:
    """'gelesen haben' in 'wird gelesen haben'."""
    return len(group.others) > 1 and group.others[0].lemma_ in {"haben", "sein"} and is_participle(group.others[1])


def _is_future(group) -> bool:
    return (
        group.verb == "werden" and group.tense == PRESENT
        and group.next_verb is not None and is_infinitive(group.next_verb)
    )


@rule("futur-1")
def futur_1(sent):
    return (g.tokens for g in verb_groups(sent) if _is_future(g) and not _has_perfect_infinitive(g))


@rule("futur-2")
def futur_2(sent):
    return (g.tokens for g in verb_groups(sent) if _is_future(g) and _has_perfect_infinitive(g))


@rule("modal-verb")
def modal_verb(sent):
    return (pair for g in verb_groups(sent) if (pair := g.pair(MODALS)))


def infinitive_with_brauchen(group):
    """For 'brauchst nicht zu kommen', return 'kommen'."""
    for verb in group.chain:
        if verb.lemma_ == "brauchen":
            return next((t for t in verb.children if is_infinitive(t) and zu_of(t) is not None), None)
    return None


@rule("brauchen-zu")
def brauchen_zu(sent):
    for group in verb_groups(sent):
        infinitive = infinitive_with_brauchen(group)
        if infinitive is None:
            continue
        limits = [t for t in sent if t.lower_ in {"nicht", "nur", "nie"} or t.lower_.startswith("kein")]
        limit = next((t for t in limits if group_of(t) == group), None)
        if limit is not None:
            yield [*group.tokens, limit, zu_of(infinitive), infinitive]


@rule("lassen")
def lassen(sent):
    return (pair for g in verb_groups(sent) if (pair := g.pair({"lassen"})))


def is_past_konjunktiv(group) -> bool:
    return group.tense == KONJUNKTIV_2 and (group.is_perfect or group.verb == "werden" and _has_perfect_infinitive(group))


def is_present_konjunktiv(group) -> bool:
    """'möchte' is taught as a verb of its own, so it does not count."""
    if group.tense != KONJUNKTIV_2 or is_wished(group) or group.verb == "mögen":
        return False
    return not is_past_konjunktiv(group)


@rule("konjunktiv-2")
def konjunktiv_2(sent):
    return (g.tokens for g in verb_groups(sent) if is_present_konjunktiv(g))


@rule("konjunktiv-2-past")
def konjunktiv_2_past(sent):
    return (g.tokens for g in verb_groups(sent) if is_past_konjunktiv(g))


@rule("konjunktiv-1")
def konjunktiv_1(sent):
    return (g.tokens for g in verb_groups(sent) if g.tense == KONJUNKTIV_1)


@rule("passiv")
def passiv(sent):
    return (g.passive for g in verb_groups(sent) if g.passive)


@rule("zustandspassiv")
def zustandspassiv(sent):
    return (g.tokens for g in verb_groups(sent) if g.is_state)


@rule("man")
def man(sent):
    for word in sent:
        group = group_of(word) if word.lower_ == "man" and word.dep_ == "sb" else None
        if group is not None:
            yield [word, *group.tokens]
