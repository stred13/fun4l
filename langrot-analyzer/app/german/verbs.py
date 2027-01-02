"""Verb groups: a finite verb with the participles and infinitives that depend on it."""

from dataclasses import dataclass

from spacy.tokens import Span, Token

from app.german.corrections import AUXILIARIES, MODALS, subject_of, tense_of
from app.german.forms import IMPERATIVE, KONJUNKTIV_1, KONJUNKTIV_2, PAST, PRESENT, helpers_of

__all__ = ["IMPERATIVE", "KONJUNKTIV_1", "KONJUNKTIV_2", "PAST", "PRESENT", "VerbGroup", "group_of", "verb_groups"]


def is_finite(token: Token) -> bool:
    return token.tag_ in {"VVFIN", "VAFIN", "VMFIN", "VVIMP", "VAIMP"}


def is_participle(token: Token) -> bool:
    return token.tag_ in {"VVPP", "VAPP", "VMPP"}


def is_infinitive(token: Token) -> bool:
    return token.tag_ in {"VVINF", "VAINF", "VMINF"}


def zu_of(infinitive: Token) -> Token | None:
    return next((t for t in infinitive.children if t.tag_ == "PTKZU"), None)


@dataclass(frozen=True)
class VerbGroup:
    finite: Token
    others: tuple[Token, ...]  # from the outside in: 'ist', then ('worden', 'gelöst')
    subject: Token | None

    @property
    def chain(self) -> tuple[Token, ...]:
        return (self.finite, *self.others)

    @property
    def main(self) -> Token:
        return self.chain[-1]

    @property
    def particle(self) -> Token | None:
        return next((t for t in self.finite.children if t.dep_ == "svp" and t.tag_ == "PTKVZ"), None)

    @property
    def tokens(self) -> tuple[Token, ...]:
        particle = self.particle
        return self.chain if particle is None else (*self.chain, particle)

    @property
    def tense(self) -> str | None:
        return tense_of(self.finite)

    @property
    def verb(self) -> str:
        return self.finite.lemma_

    @property
    def next_verb(self) -> Token | None:
        return self.others[0] if self.others else None

    @property
    def is_perfect(self) -> bool:
        """'hat geschrieben', 'ist gegangen', and 'hat gehen müssen' with an infinitive."""
        following = self.next_verb
        if following is None:
            return False
        if self.verb == "haben":
            return is_participle(following) or len(self.others) > 1
        return self.verb == "sein" and is_participle(following) and not self.is_state

    @property
    def is_state(self) -> bool:
        """'ist geschlossen': the participle describes a state."""
        following = self.next_verb
        if self.verb != "sein" or following is None or not is_participle(following) or len(self.others) > 1:
            return False
        # Verbs with 'haben' have no Perfekt with 'sein'. If both are possible, the model decides.
        helpers = helpers_of(following.lemma_)
        return following.dep_ == "pd" if len(helpers) != 1 else "haben" in helpers

    @property
    def passive(self) -> tuple[Token, Token] | None:
        """Return 'werden' and its participle."""
        for helper, verb in zip(self.chain, self.others, strict=False):
            if helper.lemma_ == "werden" and is_participle(verb):
                return helper, verb
        return None

    def pair(self, verbs: set[str]) -> tuple[Token, Token] | None:
        """Return one of these verbs with the infinitive that depends on it."""
        for verb, infinitive in zip(self.chain, self.others, strict=False):
            if verb.lemma_ in verbs and is_infinitive(infinitive):
                return verb, infinitive
        return None

    @property
    def is_simple(self) -> bool:
        """No helper verb and no modal with an infinitive: only then it is Präsens or Präteritum."""
        following = self.next_verb
        return following is None or self.verb not in AUXILIARIES | MODALS


def _others(finite: Token) -> tuple[Token, ...]:
    found: list[Token] = []
    current = finite
    while True:
        following = next((t for t in current.children if _continues(t, current, found)), None)
        if following is None:
            return tuple(found)
        found.append(following)
        current = following


def _continues(token: Token, verb: Token, found: list[Token]) -> bool:
    if token in found or not (is_participle(token) or is_infinitive(token)):
        return False
    if token.dep_ == "pd":
        return is_participle(token) and verb.lemma_ == "sein"
    return token.dep_ == "oc" and zu_of(token) is None


def verb_groups(sent: Span) -> list[VerbGroup]:
    cache = sent.doc.user_data.setdefault("verb_groups", {})
    if sent.start not in cache:
        cache[sent.start] = [_group(t) for t in sent if is_finite(t)]
    return cache[sent.start]


def _group(finite: Token) -> VerbGroup:
    others = _others(finite)
    subject = next((s for s in map(subject_of, (finite, *others)) if s is not None), None)
    return VerbGroup(finite, others, subject)


def group_of(token: Token) -> VerbGroup | None:
    """Return the verb group of the clause in which the word stands."""
    by_verb = {verb: group for group in verb_groups(token.sent) for verb in group.chain}
    return next((by_verb[t] for t in (token, *token.ancestors) if t in by_verb), None)
