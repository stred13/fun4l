"""The spaCy model, loaded once when the service starts."""

import spacy

MODEL_NAME = "en_core_web_sm"

nlp = spacy.load(MODEL_NAME)

_lookups = nlp.get_pipe("lemmatizer").lookups
_IRREGULAR_VERBS = _lookups.get_table("lemma_exc")["verb"]
_KNOWN_VERBS = frozenset(_lookups.get_table("lemma_index")["verb"])


def irregular_base(form: str) -> str | None:
    """'forgot' gives 'forget'. Regular forms and base forms give None."""
    bases = _IRREGULAR_VERBS.get(form.lower(), [])
    return bases[0] if bases and form.lower() not in bases else None


def is_ing_form_of_verb(form: str) -> bool:
    """True for 'smoking' (smoke) and 'swimming' (swim), False for 'ceiling'."""
    form = form.lower()
    if not form.endswith("ing"):
        return False
    stem = form[:-3]
    candidates = {stem, stem + "e"}
    if len(stem) > 2 and stem[-1] == stem[-2]:
        candidates.add(stem[:-1])
    return not candidates.isdisjoint(_KNOWN_VERBS)
