"""Relative clauses, comparison, gerunds and infinitives."""

from app.model import is_ing_form_of_verb
from app.rules.registry import rule
from app.rules.verbs import going_to_infinitive, is_verb, lower, to_of, verb_group

_RELATIVE_TAGS = {"WDT", "WP", "WP$", "WRB"}
_SUBJECTS = {"nsubj", "nsubjpass", "csubj", "csubjpass"}
_NOUN_POSITIONS = _SUBJECTS | {"dobj", "pobj", "pcomp"}
# Nouns that look like the -ing form of a verb but name a thing or a time.
_PLAIN_NOUNS = {"building", "clothing", "evening", "housing", "lightning", "meaning", "wedding"}


@rule("relative-clause")
def relative_clause(sent):
    for verb in sent:
        if verb.dep_ != "relcl" or not is_verb(verb):
            continue
        group = verb_group(verb)
        before_verb = [t for t in verb.subtree if t.i < group.tokens[0].i]
        pronoun = next(
            (t for t in before_verb if t.tag_ in _RELATIVE_TAGS or lower(t) == "that" and t.dep_ != "det"),
            None,
        )
        if pronoun is not None:
            yield [pronoun, *group.tokens]
        elif not group.is_infinitive:  # 'the first person to arrive' is not a clause
            yield group.tokens


def _with_long_form(token, words):
    """Add 'difficult' to 'more' in 'more difficult'."""
    if lower(token) in words and token.dep_ == "advmod" and token.head.pos_ in {"ADJ", "ADV"}:
        return [token, token.head]
    return [token]


@rule("comparative")
def comparative(sent):
    for token in sent:
        if token.tag_ in {"JJR", "RBR"}:
            yield _with_long_form(token, {"more", "less"})


@rule("superlative")
def superlative(sent):
    for token in sent:
        # 'at least' and 'at most' are fixed phrases, not comparisons.
        fixed = lower(token) in {"least", "most"} and token.i > sent.start and lower(token.nbor(-1)) == "at"
        if token.tag_ in {"JJS", "RBS"} and not fixed:
            yield _with_long_form(token, {"most", "least"})


@rule("gerund")
def gerund(sent):
    for token in sent:
        if _is_gerund(token):
            yield [token]


def _is_gerund(token) -> bool:
    if token.tag_ == "VBG":
        if any(child.dep_ in {"aux", "auxpass"} for child in token.children):
            return False
        if token.dep_ == "xcomp":  # 'enjoy reading'
            return token.head.pos_ == "VERB"
        if token.dep_ == "compound":  # 'Learning Finnish is ...': the noun is its object
            phrase = token.head
            return phrase.dep_ in _SUBJECTS and phrase.left_edge == token
        return token.dep_ in _NOUN_POSITIONS
    # The model often calls a gerund a noun: 'Swimming is good', 'give up smoking'.
    # A real noun would normally have an article, a possessive or an adjective.
    return (
        token.tag_ == "NN"
        and token.dep_ in _NOUN_POSITIONS
        and lower(token) not in _PLAIN_NOUNS
        and is_ing_form_of_verb(token.text)
        and not any(child.dep_ in {"det", "poss", "amod", "compound", "nummod"} for child in token.children)
    )


@rule("verb-to-infinitive")
def verb_to_infinitive(sent):
    for infinitive in sent:
        verb, to = infinitive.head, to_of(infinitive)
        if infinitive.dep_ == "xcomp" and to is not None and verb.pos_ == "VERB":
            # In 'getting harder to find', the infinitive belongs to the adjective.
            has_adjective = any(t.dep_ == "acomp" and t.i < infinitive.i for t in verb.children)
            if going_to_infinitive(verb) != infinitive and not has_adjective:
                yield [verb, to, infinitive]
