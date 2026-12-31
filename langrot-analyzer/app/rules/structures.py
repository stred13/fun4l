"""Relative clauses, comparison, gerunds, infinitives, quantifiers and pronouns."""

from app.model import is_ing_form_of_verb
from app.rules.registry import rule
from app.rules.verbs import (
    going_to_infinitive,
    have_to_infinitive,
    is_by_the_time,
    is_used_to_something,
    is_verb,
    lower,
    to_of,
    used_to_infinitive,
    verb_group,
)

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
        # 'by the time you arrive' and 'such a film that I left' only look like relative clauses.
        if is_by_the_time(verb.head) or any(lower(t) == "such" for t in verb.head.children):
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
        # 'You had better go' is advice.
        advice = lower(token) == "better" and token.i > sent.start and lower(token.nbor(-1)) in {"had", "'d"}
        if token.tag_ in {"JJR", "RBR"} and not advice:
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
            other_rule = infinitive in {going_to_infinitive(verb), used_to_infinitive(verb), have_to_infinitive(verb)}
            if not other_rule and not has_adjective:
                yield [verb, to, infinitive]


# After 'as soon as' or 'as well as' nothing is compared.
_FIXED_AS = {"soon", "well", "long", "far"}


@rule("as-as")
def as_as(sent):
    for token in sent:
        if lower(token) != "as" or token.i + 1 >= sent.end:
            continue
        quality = token.nbor(1)
        if quality.pos_ not in {"ADJ", "ADV"} or lower(quality) in _FIXED_AS:
            continue
        # A few words can follow the adjective: 'as much money as', 'as good a cook as'.
        second = next((t for t in sent if quality.i < t.i <= quality.i + 4 and lower(t) == "as"), None)
        if second is not None:
            yield [token, quality, second]


@rule("too-enough")
def too_enough(sent):
    for token in sent:
        head = token.head
        if lower(token) == "too" and head.pos_ in {"ADJ", "ADV"} and head.i == token.i + 1:
            yield [token, head]
        elif lower(token) == "enough" and head.pos_ in {"ADJ", "ADV", "NOUN"} and abs(head.i - token.i) <= 2:
            yield [token, head]


@rule("make-let")
def make_let(sent):
    """'make me laugh': an object and a verb without 'to'."""
    for verb in sent:
        head = verb.head
        if verb.tag_ != "VB" or verb.dep_ not in {"ccomp", "xcomp"} or not is_verb(head):
            continue
        if head.lemma_ not in {"make", "let", "help", "have", "see", "hear", "watch"} or head.i > verb.i:
            continue
        if any(t.dep_ in {"aux", "auxpass", "mark"} for t in verb.children):
            continue
        objects = [t for t in [*verb.children, *head.children] if t.dep_ in {"nsubj", "dobj"} and head.i < t.i < verb.i]
        # "Let's go" is a suggestion.
        if objects and lower(objects[0]) != "'s":
            yield [head, verb]


@rule("be-used-to")
def be_used_to(sent):
    for token in sent:
        if is_used_to_something(token):
            verbs = [t for t in (token.head, *token.children) if t.lemma_ in {"be", "get"} and t.i < token.i]
            verb = max(verbs, key=lambda t: t.i)
            yield [verb, token, token.nbor(1)]


@rule("quantifier")
def quantifier(sent):
    for token in sent:
        word = lower(token)
        before = token.nbor(-1) if token.i > sent.start else None
        article = [before] if before is not None and lower(before) == "a" else []
        if word in {"lot", "lots", "plenty"} and token.i + 1 < sent.end and lower(token.nbor(1)) == "of":
            yield [*article, token, token.nbor(1)]
        elif word in {"some", "any", "much", "many", "few", "several"} and token.dep_ in {"det", "amod"}:
            yield [*(article if word == "few" else []), token]


_REFLEXIVE = {
    "myself", "yourself", "himself", "herself", "itself", "oneself", "ourselves", "yourselves", "themselves",
}


@rule("reflexive-pronoun")
def reflexive_pronoun(sent):
    for token in sent:
        if lower(token) in _REFLEXIVE:
            yield [token]
