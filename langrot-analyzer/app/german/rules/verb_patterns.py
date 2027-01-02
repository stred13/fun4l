"""Separable and reflexive verbs, infinitives with 'zu', and verbs with a preposition."""

from app.german.forms import IMPERATIVE, particle_of
from app.german.rules.clauses import um_of
from app.german.rules.registry import rule
from app.german.rules.verb_forms import infinitive_with_brauchen
from app.german.verbs import group_of, is_infinitive, is_participle, verb_groups, zu_of

_REFLEXIVE = {"ich": {"mich", "mir"}, "du": {"dich", "dir"}, "wir": {"uns"}, "ihr": {"euch"}}

# Common verbs whose preposition the model often calls an ordinary one. 'Acc' or 'Dat' matters
# for prepositions with both cases: 'auf den Bus warten', but 'auf dem Bahnhof warten'.
_PAIRS = {
    "an": {
        "Acc": "denken erinnern glauben gewöhnen schreiben wenden",
        "Dat": "arbeiten leiden liegen teilnehmen zweifeln",
    },
    "auf": {
        "Acc": "achten ankommen antworten aufpassen freuen hoffen konzentrieren reagieren verlassen verzichten "
        "vorbereiten warten",
        "Dat": "bestehen",
    },
    "aus": {"Dat": "bestehen"},
    "bei": {"Dat": "bedanken bewerben entschuldigen helfen"},
    "für": {"Acc": "bedanken danken entscheiden entschuldigen interessieren kämpfen sorgen"},
    "in": {"Acc": "verlieben"},
    "mit": {"Dat": "anfangen aufhören beginnen beschäftigen rechnen sprechen telefonieren unterhalten vergleichen"},
    "nach": {"Dat": "fragen riechen schmecken suchen"},
    "über": {
        "Acc": "ärgern aufregen beschweren diskutieren freuen informieren lachen nachdenken reden sprechen streiten "
        "unterhalten wundern",
    },
    "um": {"Acc": "bewerben bitten handeln kümmern"},
    "unter": {"Dat": "leiden"},
    "von": {"Dat": "abhängen erzählen handeln träumen überzeugen verabschieden"},
    "vor": {"Dat": "fürchten warnen"},
    "zu": {"Dat": "einladen führen gehören gratulieren"},
}
_CASES_OF = {
    (preposition, verb): case
    for preposition, cases in _PAIRS.items()
    for case, verbs in cases.items()
    for verb in verbs.split()
}


# The model's own answer is not reliable for these: 'mit dir gehen' is no fixed pair.
_TOO_GENERAL = {"sein", "haben", "gehen", "kommen", "fahren", "machen", "stehen", "liegen", "bleiben"}


@rule("separable-verb")
def separable_verb(sent):
    for token in sent:
        if token.dep_ == "svp" and token.tag_ == "PTKVZ" and token.head.tag_.startswith("V"):
            yield [token.head, token]
        elif token.tag_ == "VVIZU":
            yield [token]
        elif is_participle(token) and (particle := particle_of(token.lemma_)):
            if token.lower_.startswith(particle + "ge"):
                yield [token]


def is_reflexive(pronoun) -> bool:
    """True for 'mich' in 'ich freue mich', but not in 'er sieht mich'."""
    word = pronoun.lower_
    if word == "sich":
        return True
    group = group_of(pronoun)
    if group is None:
        return False
    if group.tense == IMPERATIVE and group.subject is None:
        return word in {"dich", "dir", "euch"}
    # In 'Ich bat ihn, mir zu antworten', somebody else answers.
    if pronoun.head not in group.chain and any(
        t.dep_ in {"oa", "da"} and t != pronoun for verb in group.chain for t in verb.children
    ):
        return False
    return group.subject is not None and word in _REFLEXIVE.get(group.subject.lower_, ())


@rule("reflexive-verb")
def reflexive_verb(sent):
    for pronoun in sent:
        if pronoun.tag_ not in {"PRF", "PPER"} or not pronoun.head.tag_.startswith("V") or pronoun.dep_ == "sb":
            continue
        if not is_reflexive(pronoun):
            continue
        group = group_of(pronoun)
        if group is not None and pronoun.head in group.chain:
            yield [pronoun, group.main, *([group.particle] if group.particle is not None else [])]
        else:
            yield [pronoun, pronoun.head]


@rule("zu-infinitive")
def zu_infinitive(sent):
    after_brauchen = {infinitive_with_brauchen(group) for group in verb_groups(sent)}
    for verb in sent:
        if um_of(verb) is not None or verb in after_brauchen:
            continue
        if verb.tag_ == "VVIZU":
            yield [verb]
        elif is_infinitive(verb) and zu_of(verb) is not None:
            yield [zu_of(verb), verb]


def _verb_and_preposition(word):
    """Return the verb to which a preposition belongs, also for 'darauf' and 'worauf'."""
    if word.tag_ in {"APPR", "APPRART"}:
        preposition = word.lemma_.lower()
    elif word.tag_ in {"PROAV", "PWAV"} and word.lower_.startswith(("da", "wo")):
        preposition = word.lower_[2:].removeprefix("r")
    else:
        return None
    verb = word.head
    if not verb.tag_.startswith("V"):
        return None
    group = group_of(verb)
    if group is not None and verb in group.chain:
        verb = group.main
    expected = _CASES_OF.get((preposition, verb.lemma_))
    if expected is None:
        return verb if word.dep_ == "op" and verb.lemma_ not in _TOO_GENERAL else None
    noun = next((t for t in word.children if t.dep_ == "nk"), None)
    article = next((t for t in noun.children if t.morph.get("Case")), noun) if noun is not None else None
    case = article.morph.get("Case") if article is not None else []
    return verb if not case or expected in case else None


def prepositions_of_verbs(sent) -> set:
    return {word for word in sent if _verb_and_preposition(word) is not None}


@rule("verb-preposition")
def verb_preposition(sent):
    for word in sent:
        verb = _verb_and_preposition(word)
        if verb is None:
            continue
        group = group_of(verb)
        particle = group.particle if group is not None and verb == group.finite else None
        yield [verb, word] if particle is None else [verb, particle, word]
