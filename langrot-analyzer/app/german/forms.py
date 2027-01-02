"""What German verb forms can mean, from the list of Wiktionary in verbs.txt."""

from collections import defaultdict
from pathlib import Path

PRESENT, KONJUNKTIV_1, PAST, KONJUNKTIV_2, PARTICIPLE, IMPERATIVE = (
    "present", "konjunktiv-1", "past", "konjunktiv-2", "participle", "imperative",
)
_COLUMNS = (PRESENT, KONJUNKTIV_1, PAST, KONJUNKTIV_2, PARTICIPLE, IMPERATIVE)
FINITE = frozenset(_COLUMNS) - {PARTICIPLE}

# form -> meaning -> verbs: 'gehört' is the present of 'gehören' and the participle of 'hören' and 'gehören'.
_READINGS: dict[str, dict[str, set[str]]] = defaultdict(lambda: defaultdict(set))
_HELPERS: dict[str, frozenset[str]] = {}
_VERBS: set[str] = set()
_SEPARABLE: dict[str, str] = {}  # 'aufstehen' -> 'auf'


def _load() -> None:
    for line in Path(__file__).with_name("verbs.txt").read_text(encoding="utf-8").splitlines():
        if line.startswith("#"):
            continue
        name, helpers, *columns = line.split("|")
        particle, plus, base = name.partition("+")
        verb = particle + base
        _HELPERS[verb] = frozenset(helpers.split())
        if plus:
            _SEPARABLE[verb] = particle
            continue
        _VERBS.add(verb)
        for meaning, forms in zip(_COLUMNS, columns, strict=True):
            for form in forms.split():
                _READINGS[form][meaning].add(verb)


_load()
PARTICLES = frozenset(_SEPARABLE.values())


def is_verb(verb: str) -> bool:
    return verb in _VERBS or verb in _SEPARABLE


def finite_forms(verb: str) -> set[str]:
    return {form for form, meanings in _READINGS.items() if any(verb in meanings.get(m, ()) for m in FINITE)}


def particle_of(verb: str) -> str | None:
    """'aufstehen' gives 'auf'."""
    return _SEPARABLE.get(verb)


def helpers_of(verb: str) -> frozenset[str]:
    """'haben', 'sein' or both, for the Perfekt. Empty for an unknown verb."""
    return _HELPERS.get(verb, frozenset())


def readings(form: str) -> dict[str, set[str]]:
    """Return the meanings of a form with their verbs, also for 'ankam' and 'angerufen'."""
    if form in _READINGS:
        return _READINGS[form]
    if "ß" in form and (new_spelling := form.replace("ß", "ss")) in _READINGS:  # 'muß' is now 'muss'
        return _READINGS[new_spelling]
    found: dict[str, set[str]] = {}
    for end in range(2, len(form) - 1):
        particle, rest = form[:end], form[end:]
        if particle not in PARTICLES or rest not in _READINGS:
            continue
        for meaning, verbs in _READINGS[rest].items():
            known = {particle + verb for verb in verbs if particle + verb in _SEPARABLE}
            if known:
                found.setdefault(meaning, set()).update(known)
    return found


def infinitive_with_zu(form: str) -> str | None:
    """'aufzuhören' gives 'aufhören'."""
    for start in range(2, len(form) - 3):
        if form[start : start + 2] == "zu" and form[:start] + form[start + 2 :] in _SEPARABLE:
            return form[:start] + form[start + 2 :]
    return None


# The common verb where two verbs share a form: 'weißt' is from 'wissen', and also from 'weißen'.
_COMMON = frozenset(
    "bedenken beseitigen fangen gehorchen gelangen genießen gewähren kriechen messen riechen speisen treffen "
    "vermissen wiegen wissen".split()
)


def choose(verbs: set[str], guess: str) -> str:
    """Several verbs can share a form: 'gedacht' is from 'denken', and also from the rare 'gedenken'."""
    if common := verbs & _COMMON:
        return min(common)
    without_ge = {verb for verb in verbs if verb.startswith("ge") and verb[2:] in verbs}
    left = verbs - without_ge or verbs
    return guess if guess in left else min(left, key=lambda verb: (len(verb), verb))
