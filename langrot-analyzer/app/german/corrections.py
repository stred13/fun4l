"""Corrects what the German model often gets wrong, with the list of verb forms.

The model invents base forms ('kommst' gives 'kommsen'), reads 'Mach!' as a name, and does not connect
a separable verb with its particle. This is a step of the pipeline, so the rules see only corrected words.
"""

import re

from spacy.language import Language
from spacy.tokens import Doc, Span, Token

from app.german.forms import (
    FINITE,
    IMPERATIVE,
    KONJUNKTIV_1,
    KONJUNKTIV_2,
    PARTICIPLE,
    PARTICLES,
    PAST,
    PRESENT,
    choose,
    finite_forms,
    infinitive_with_zu,
    is_verb,
    particle_of,
    readings,
)

AUXILIARIES = {"haben", "sein", "werden"}
MODALS = {"können", "müssen", "dürfen", "sollen", "wollen", "mögen"}
_SUBJECTS = {"sb", "ep"}
_MORPH = {
    PRESENT: "Mood=Ind|Tense=Pres|VerbForm=Fin",
    KONJUNKTIV_1: "Mood=Sub|Tense=Pres|VerbForm=Fin",
    PAST: "Mood=Ind|Tense=Past|VerbForm=Fin",
    KONJUNKTIV_2: "Mood=Sub|Tense=Past|VerbForm=Fin",
    IMPERATIVE: "Mood=Imp|VerbForm=Fin",
    PARTICIPLE: "VerbForm=Part",
}
# Forms of helper verbs and modals, such as 'muss' and 'hättest'. Hardly any other word looks like them.
_HELPER_FORMS = {
    form: tag
    for verbs, tag in ((AUXILIARIES, "VAFIN"), (MODALS, "VMFIN"))
    for verb in verbs
    for form in finite_forms(verb)
    if form != verb
}
_YOU_PLURAL_HELPERS = {form for form in _HELPER_FORMS if form.endswith("t")} | {"seid"}
_POSSESSIVE = re.compile(r"(mein|dein|sein|unse?r|eue?r)(e|en|em|er|es)")
_PRONOUNS = {
    "mich": "ich", "mir": "ich", "dich": "du", "dir": "du", "ihn": "er", "ihm": "er", "uns": "wir", "euch": "ihr",
}


@Language.component("german_corrections")
def correct(doc: Doc) -> Doc:
    for sent in list(doc.sents):
        command = _command(sent)
        _correct_ihr(sent)
        for token in sent:
            _correct_tag(token)
            _correct_participle(token)
        _put_question_on_top(sent)
        for token in sent:
            _correct_infinitive(token)
        for token in sent:
            _put_helper_on_top(token)
        for token in sent:
            if token == command or token.tag_.startswith("V"):
                _correct_verb(token, is_command=token == command)
        _correct_weak_conditions(sent)
        for token in sent:
            _correct_particle(token)
        for token in sent:
            _join_particle(token)
            _correct_other_base_form(token)
    return doc


def first_word(sent: Span) -> Token | None:
    """The first word, without 'bitte' and words such as 'und'."""
    words = (t for t in sent if not t.is_punct and not t.is_space)
    return next((t for t in words if t.tag_ != "KON" and t.lower_ != "bitte"), None)


def ends_with(sent: Span, mark: str) -> bool:
    return any(t.text == mark for t in list(sent)[-3:])


def subject_of(verb: Token) -> Token | None:
    return next((t for t in verb.children if t.dep_ in _SUBJECTS), None)


def _command(sent: Span) -> Token | None:
    """Return the verb of 'Mach das Fenster zu!' and 'Setzen Sie sich!'."""
    verb = first_word(sent)
    if verb is None or ends_with(sent, "?"):
        return None
    meanings = readings(verb.lower_)
    following = verb.nbor(1) if verb.i + 1 < sent.end else None
    if following is not None and (following.text == "Sie" or following.lower_ == "wir"):
        return verb if PRESENT in meanings or verb.lower_ == "seien" else None
    if IMPERATIVE in meanings and verb.tag_ != "VVFIN" and _has_particle_at_end(verb, meanings[IMPERATIVE]):
        return verb  # 'Hör bitte mit dem Lärm auf!'
    if IMPERATIVE not in meanings or verb.dep_ != "ROOT":
        return None
    # 'Vergiss das nicht!' can only be a command, even if the model takes 'das' for the subject.
    subject = subject_of(verb)
    if subject is not None and (PRESENT in meanings or subject.tag_ == "PPER"):
        return None
    # 'Ruhe bitte!' is a noun, although 'ruhe' is also a command. 'Gib mir ...' has an object, so it is a verb.
    has_object = any(t.dep_ in {"oa", "da", "svp"} for t in verb.children)
    before_verb_word = following is not None and (
        following.tag_ in {"PPER", "PRF", "PIS", "PTKVZ", "PTKNEG", "ART", "PPOSAT", "PDAT"} or following.lower_ in {"niemanden", "nichts"}
    )
    return verb if verb.tag_ != "NN" or has_object or before_verb_word else None


def _has_particle_at_end(verb: Token, verbs: set[str]) -> bool:
    clause = []
    for token in verb.doc[verb.i + 1 : verb.sent.end]:
        if token.is_punct or token.tag_ == "KON":
            break
        clause.append(token)
    return bool(clause) and any(particle_of(clause[-1].lower_ + base) for base in verbs)


def _correct_tag(token: Token) -> None:
    """Find verbs that the model calls something else, such as 'lerne' in 'je mehr ich lerne'."""
    meanings = readings(token.lower_)
    is_finite = bool(FINITE & set(meanings))
    if token.i != token.sent.start and token.is_title:
        return
    following = token.nbor(1) if token.i + 1 < token.sent.end else None
    if token.tag_ in {"VVINF", "VVFIN"} and not meanings and infinitive_with_zu(token.lower_):
        token.tag_ = "VVIZU"
    elif token.tag_ == "VVIZU" and "zu" not in token.lower_:
        token.tag_ = "VVPP" if PARTICIPLE in meanings else "VVFIN" if is_finite else "VVINF"
    elif token.tag_ == "ADJA" and _POSSESSIVE.fullmatch(token.lower_):
        token.tag_, token.pos_ = "PPOSAT", "DET"
    elif token.tag_.startswith("V") or not is_finite:
        pass
    elif token.lower_ in _HELPER_FORMS:
        token.tag_ = _HELPER_FORMS[token.lower_]
    elif token.i == token.sent.start:
        # 'Kommst du ...' at the start of a question can look like a name.
        if following is not None and (token.tag_ in {"NN", "NE"} and following.tag_ == "PPER" or following.lower_ == "du"):
            token.tag_ = "VVFIN"
    elif token.tag_ in {"NE", "FM", "XY"} or following is not None and following.lower_ == "du":
        token.tag_ = "VVFIN"  # A name has a capital letter: 'Der Regen lässt nach.'
    elif token.tag_ in {"ADJA", "ADJD", "ADV", "NE", "NN", "XY"} and token.dep_ != "nk" and subject_of(token) is not None:
        token.tag_ = "VVFIN"
    if token.tag_.startswith("V") and token.pos_ not in {"VERB", "AUX"}:
        token.pos_ = "VERB"
    meanings = meanings if token.tag_.startswith("V") else {}
    if token.tag_ in {"VVFIN", "VVINF"} and set(meanings) == {PARTICIPLE}:
        token.tag_ = "VVPP"
    elif token.tag_ == "VVPP" and meanings and PARTICIPLE not in meanings and FINITE & set(meanings):
        token.tag_ = "VVFIN"


def _correct_participle(token: Token) -> None:
    """In 'Hast du den Brief schon abgeschickt?', the model can take the participle for an adjective."""
    if token.tag_ != "ADJD" or PARTICIPLE not in readings(token.lower_) or any(t.tag_ == "ADV" for t in token.children):
        return
    for helper in reversed(token.doc[token.sent.start : token.i]):
        if helper.is_punct or helper.tag_[0] == "V":
            if helper.tag_ == "VAFIN" and "haben" in readings(helper.lower_).get(PRESENT, ()):
                token.tag_, token.pos_, token.dep_, token.head = "VVPP", "VERB", "oc", helper
            return


def _correct_infinitive(token: Token) -> None:
    """'wir trinken' and 'trinken' have the same form. The words around it decide."""
    if token.tag_ in {"VVFIN", "VVINF"} and _is_participle_after_helper(token):
        token.tag_ = "VVPP"
        return
    if token.tag_ not in {"VVFIN", "VVINF"} or not is_verb(token.lower_) or token.dep_ == "ROOT":
        return
    has_subject = subject_of(token) is not None
    if token.tag_ == "VVFIN" and not has_subject and token.dep_ == "oc":
        outside = token.head
        takes_infinitive = outside.tag_[:2] in {"VM", "VA"} or PRESENT in readings(outside.lower_) and (
            "lassen" in readings(outside.lower_)[PRESENT]
        )
        if takes_infinitive and not any(t.dep_ == "cp" for t in token.children):
            token.tag_ = "VVINF"
    elif token.tag_ == "VVINF" and has_subject and PRESENT in readings(token.lower_):
        if any(t.tag_ in {"KOUS", "PRELS", "PRELAT"} and t.i < token.i for t in token.subtree):
            token.tag_ = "VVFIN"


def _is_participle_after_helper(token: Token) -> bool:
    """True for 'bekommen' in 'hat einen Brief bekommen' and 'kontaktiert' in 'Habt ihr Tom kontaktiert?'."""
    meanings = readings(token.lower_)
    # 'reingelegt' is not in the list, but 'ge' inside the word shows what it is.
    can_be = PARTICIPLE in meanings or not meanings and "ge" in token.lower_[:-3]
    if token.dep_ != "oc" or not can_be or subject_of(token) is not None:
        return False
    # In 'hat arbeiten lassen', 'lassen' is an infinitive.
    if any(t.dep_ in {"cp", "pm"} or t.dep_ == "oc" and t.tag_.endswith("INF") for t in token.children):
        return False
    helper = token.head.lower_
    return _HELPER_FORMS.get(helper) == "VAFIN" and not any(
        "werden" in verbs for verbs in readings(helper).values()
    ) or helper == "worden"


def _put_question_on_top(sent: Span) -> None:
    """In 'Erinnerst du dich an ihn?', the model can take 'du' for the word on which all others depend."""
    verb = next((t for t in sent[:-1] if t.tag_ == "VVFIN" and t.nbor(1).lower_ == "du"), None)
    top = sent.root
    if verb is None or top.tag_[0] == "V" or verb.head == top and verb.dep_ == "oc":
        return
    subject = verb.nbor(1)
    others = [t for t in (top, *top.children, *subject.children) if t not in {verb, subject}]
    verb.head, verb.dep_ = verb, "ROOT"
    subject.head, subject.dep_ = verb, "sb"
    for token in others:
        token.head = verb
        if token == top:
            token.dep_ = "oa"


def _put_helper_on_top(helper: Token) -> None:
    """In 'Das Auto muss repariert werden', the model can take 'muss' for an adjective that depends on 'werden'."""
    if helper.tag_ not in {"VMFIN", "VAFIN"} or helper.dep_ not in {"mo", "mnr", "pd", "nk"}:
        return
    if any(t.dep_ == "cp" or t.tag_ in {"PRELS", "KOUS"} for t in helper.children):
        return
    top = next((t for t in helper.ancestors if t.dep_ == "ROOT"), None)
    if top is None or top.tag_[2:] not in {"INF", "PP"}:
        return
    helper.head, helper.dep_ = helper, "ROOT"
    top.head, top.dep_ = helper, "oc"


def _correct_verb(token: Token, is_command: bool) -> None:
    form = token.lower_
    meanings = readings(form)
    if token.tag_.endswith("INF") and not is_command:
        token.lemma_ = form
        return
    if token.tag_ == "VVIZU":
        token.lemma_ = infinitive_with_zu(form) or token.lemma_.lower()
        return
    if is_command:
        meaning = IMPERATIVE if IMPERATIVE in meanings else PRESENT
    elif token.tag_.endswith("PP"):
        meaning = PARTICIPLE
    else:
        meaning = _finite_meaning(token, meanings)
    if meaning not in meanings:
        token.lemma_ = token.lemma_.lower()
        return
    token.lemma_ = choose(meanings[meaning], token.lemma_.lower())
    shown = IMPERATIVE if is_command else meaning
    if shown == IMPERATIVE and subject_of(token) is not None and not is_command:
        shown = PRESENT  # 'ich hab' is short for 'ich habe'
    old = token.morph.to_dict()
    person = [f"{key}={old[key]}" for key in ("Number", "Person") if key in old and meaning != PARTICIPLE]
    token.set_morph("|".join([*_MORPH[shown].split("|"), *person]))
    kind = {"haben": "A", "sein": "A", "werden": "A"}.get(token.lemma_, "M" if token.lemma_ in MODALS else "V")
    token.tag_ = f"V{kind}" + ("PP" if meaning == PARTICIPLE else "FIN")
    token.pos_ = "VERB" if kind == "V" else "AUX"


def _finite_meaning(token: Token, meanings: dict) -> str | None:
    """Choose between equal forms: 'habe' is the present with 'ich', but Konjunktiv I with 'er'."""
    if PRESENT in meanings:
        subject = subject_of(token)
        other_person = subject is not None and subject.lower_ not in {"ich", "du", "wir", "ihr"}
        is_singular = other_person and "Plur" not in subject.morph.get("Number") and not _has_second(subject)
        # 'er mache' differs from 'er macht'. 'sie machen' is both, so it counts as the present.
        if KONJUNKTIV_1 in meanings and is_singular and token.lower_.endswith("e"):
            return KONJUNKTIV_1
        return PRESENT
    return next((m for m in (PAST, KONJUNKTIV_2, KONJUNKTIV_1, IMPERATIVE) if m in meanings), None)


def _correct_ihr(sent: Span) -> None:
    """In 'Seid ihr müde?', the model can take 'ihr' for the dative of 'sie'."""
    for word in sent:
        if word.lower_ != "ihr" or word.dep_ != "da" or word.i == sent.start or subject_of(word.head) is not None:
            continue
        before = word.nbor(-1)
        if before.lower_ in _YOU_PLURAL_HELPERS or before.i == sent.start:
            word.dep_ = "sb"


def _has_second(subject: Token) -> bool:
    """True for 'Anna und Tom'."""
    return any(t.dep_ == "cd" for t in subject.children)


def _correct_weak_conditions(sent: Span) -> None:
    """In 'Wenn er mehr lernte, würde er ...', 'lernte' is Konjunktiv II, although it looks like the past."""
    finite = [t for t in sent if t.tag_.endswith("FIN")]
    if not any(t.tag_ == "KOUS" and t.lower_ in {"wenn", "falls"} for t in sent):
        return
    if any(tense_of(t) == KONJUNKTIV_2 for t in finite):
        for token in finite:
            if tense_of(token) == PAST and KONJUNKTIV_2 in readings(token.lower_):
                token.set_morph(_MORPH[KONJUNKTIV_2])


def tense_of(verb: Token) -> str | None:
    """Return the tense and mood of a finite verb."""
    morph = verb.morph.to_dict()
    if morph.get("Mood") == "Imp":
        return IMPERATIVE
    is_subjunctive = morph.get("Mood") == "Sub"
    if morph.get("Tense") == "Past":
        return KONJUNKTIV_2 if is_subjunctive else PAST
    return KONJUNKTIV_1 if is_subjunctive else PRESENT


def _correct_particle(token: Token) -> None:
    """Find the particle in 'Er macht das Licht an.' if the model calls it a preposition or adverb."""
    is_known = token.tag_ == "PTKVZ"
    if is_known and token.dep_ == "svp" and token.head.tag_.endswith("FIN"):
        return
    # 'leid' in 'Es tut mir leid' can be called a noun, and 'kennen' in 'Wir lernten uns kennen' an infinitive.
    others = {"APPR", "ADV", "PTKA", "PTKZU", "ADJD", "APZR", "PROAV", "VVINF"}
    if not is_known and token.tag_ not in others and not (token.tag_ == "NN" and token.is_lower):
        return
    following = token.nbor(1) if token.i + 1 < len(token.doc) else None
    if token.lower_ not in PARTICLES or not is_known and any(True for _ in token.children):
        return
    if following is not None and not following.is_punct and following.tag_ != "KON":
        return
    for verb in reversed(token.doc[token.sent.start : token.i]):
        if verb.is_punct and verb.text == ",":
            return
        if verb.tag_.endswith("FIN"):
            if not _is_end_of_time(token) and _whole_verb(token, verb):
                token.tag_, token.pos_, token.dep_, token.head = "PTKVZ", "ADP", "svp", verb
            return


def _whole_verb(particle: Token, verb: Token) -> str | None:
    """'ab' and 'stattest' give 'abstatten', although 'statten' alone is no verb."""
    if particle_of(particle.lower_ + verb.lemma_):
        return particle.lower_ + verb.lemma_
    form = verb.lower_
    stems = [form.removesuffix(ending) for ending in ("est", "et", "st", "t", "e", "en") if form.endswith(ending)]
    verbs = (particle.lower_ + stem + ending for stem in (*stems, form) for ending in ("en", "n"))
    return None if is_verb(verb.lemma_) else next((v for v in verbs if particle_of(v)), None)


def _is_end_of_time(token: Token) -> bool:
    """True for 'an' in 'von Anfang an', which does not belong to the verb."""
    return token.lower_ == "an" and token.i - token.sent.start > 1 and token.nbor(-2).lower_ == "von"


def _join_particle(token: Token) -> None:
    """Make one verb of 'stehe' and 'auf', so that a learner can save and look up 'aufstehen' from both."""
    if token.dep_ == "svp" and token.tag_ == "PTKVZ" and token.head.tag_.endswith("FIN"):
        if _is_end_of_time(token):
            token.tag_, token.pos_, token.dep_ = "APZR", "ADP", "ac"
            return
        # The list does not have every verb: 'rumfeiern'.
        verb = _whole_verb(token, token.head) or token.lower_ + token.head.lemma_
        token.lemma_ = token.head.lemma_ = verb
        token.pos_ = "VERB"


def _correct_other_base_form(token: Token) -> None:
    if token.tag_ == "NN":
        token.lemma_ = token.lemma_[:1].upper() + token.lemma_[1:]
    elif token.tag_ in {"PPER", "PRF"}:
        token.lemma_ = _PRONOUNS.get(token.lower_, token.lemma_)
        # These forms are always the dative: 'Das gefällt mir.'
        if token.lower_ in {"mir", "dir", "ihm", "ihnen"} and token.dep_ in {"oa", "mo"}:
            token.dep_ = "da"
    elif token.lemma_ == "vieler":
        token.lemma_ = "viel"
