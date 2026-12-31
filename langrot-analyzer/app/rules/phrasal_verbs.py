"""Phrasal verbs, together or split: 'give up', 'call her back'."""

from app.rules.registry import rule
from app.rules.verbs import is_verb, lower

# The model marks most particles itself (prt). This list of common phrasal verbs
# is for the ones it calls adverbs, which happens mostly when they are split.
_COMMON = {
    "back": "call get give hold pay put ring take text write",
    "away": "get give put run take throw",
    "down": "break calm close cut let put shut sit slow take turn write",
    "in": "check fill hand let plug take",
    "off": "call cut drop get pay put set show switch take turn",
    "on": "carry get hold keep put switch try turn",
    "out": "ask carry check eat fill find figure get give go hand leave pick point put run sort take throw try turn work",
    "over": "hand look start take think turn",
    "up": "back blow break bring call cheer clean eat fill get give grow hang hurry look make mix pick put ring "
    "set show stand take tidy turn use wake warm wash",
}
_VERBS = {particle: frozenset(verbs.split()) for particle, verbs in _COMMON.items()}


@rule("phrasal-verb")
def phrasal_verb(sent):
    for particle in sent:
        verb = particle.head
        if not is_verb(verb):
            continue
        if particle.dep_ == "prt" or _is_split_particle(particle, verb):
            yield [verb, particle]


def _is_split_particle(particle, verb) -> bool:
    if particle.i < verb.i or verb.lemma_.lower() not in _VERBS.get(lower(particle), ()):
        return False
    # With its own object it is a preposition: 'look up the chimney'.
    has_object = any(child.dep_ in {"pobj", "pcomp"} for child in particle.children)
    return particle.dep_ in {"advmod", "prep"} and not has_object
