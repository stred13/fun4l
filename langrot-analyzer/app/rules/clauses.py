"""Clauses inside a sentence: reported speech, indirect questions, time, reason, contrast, purpose and result."""

from app.rules.registry import rule
from app.rules.verbs import has_subject, is_by_the_time, is_verb, lower, to_of, verb_group

_QUESTION_TAGS = {"WDT", "WP", "WP$", "WRB"}
_SUBJECTS = {"nsubj", "nsubjpass", "csubj", "csubjpass", "expl"}
# Verbs and adjectives that a question can depend on: 'I am not sure where ...'.
_ASKING = set(
    "ask check consider decide discover explain figure find forget guess hear imagine know learn notice realize "
    "remember say see show sure tell understand wonder".split()
)
_REPORTING = set(
    "add admit announce answer claim complain confirm deny explain insist mention promise reply report say state "
    "tell warn".split()
)


@rule("indirect-question")
def indirect_question(sent):
    for verb in sent:
        if verb.dep_ != "ccomp" or not is_verb(verb) or verb.head.lemma_.lower() not in _ASKING:
            continue
        group = verb_group(verb)
        first = next((t for t in verb.subtree if not t.is_punct), verb)
        if first.i < verb.head.i or group.is_infinitive:
            continue
        opens = first.tag_ in _QUESTION_TAGS or lower(first) in {"if", "whether"} and first.dep_ == "mark"
        subject = next((t for t in verb.children if t.dep_ in _SUBJECTS), None)
        # In a direct question the helper verb comes before the subject.
        if opens and subject is not None and subject.i < group.tokens[0].i:
            yield [first, *group.tokens]


@rule("reported-speech")
def reported_speech(sent):
    for verb in sent:
        report = verb.head
        if verb.dep_ != "ccomp" or not is_verb(verb) or not is_verb(report) or report.lemma_ not in _REPORTING:
            continue
        first = next(iter(verb.subtree))
        if first.i < report.i or not has_subject(verb):
            continue
        # Quotation marks show the exact words, and a question word is another rule.
        if any(t.is_quote for t in sent if report.i < t.i <= first.i):
            continue
        if first.tag_ in _QUESTION_TAGS or lower(first) in {"if", "whether"}:
            continue
        that = [first] if lower(first) == "that" and first.dep_ == "mark" else []
        yield [report, *that, *verb_group(verb).tokens]


def _adverb_clauses(sent):
    """Yield the linking word, the verb of its clause and the main verb."""
    for verb in sent:
        if verb.dep_ != "advcl" or not is_verb(verb) or not has_subject(verb):
            continue
        for link in verb.children:
            if link.i < verb.i and link.dep_ in {"mark", "advmod"}:
                yield link, verb, verb.head


def _since_is_time(main) -> bool:
    """'I have lived here since I was born', but 'Since it is late, we go'."""
    return is_verb(main) and verb_group(main).shape.startswith("have:")


@rule("time-clause")
def time_clause(sent):
    for verb in sent:
        if verb.dep_ == "relcl" and is_verb(verb) and is_by_the_time(verb.head):
            time = verb.head
            yield [time.nbor(-2), time.nbor(-1), time, *verb_group(verb).tokens]
    for link, verb, main in _adverb_clauses(sent):
        word = lower(link)
        before = [t for t in sent if link.i - 2 <= t.i < link.i]
        if word == "as" and [lower(t) for t in before] == ["as", "soon"]:
            yield [*before, link, *verb_group(verb).tokens]
        elif word in {"when", "while", "before", "after", "until", "till", "once", "whenever"}:
            yield [link, *verb_group(verb).tokens]
        elif word == "since" and _since_is_time(main):
            yield [link, *verb_group(verb).tokens]


@rule("reason-clause")
def reason_clause(sent):
    for link, verb, main in _adverb_clauses(sent):
        if lower(link) == "because" or lower(link) == "since" and not _since_is_time(main):
            yield [link, *verb_group(verb).tokens]


@rule("contrast-clause")
def contrast_clause(sent):
    for link, verb, _ in _adverb_clauses(sent):
        if lower(link) in {"although", "though", "whereas"}:
            even = [t for t in sent if t.i == link.i - 1 and lower(t) == "even"]
            yield [*even, link, *verb_group(verb).tokens]


@rule("purpose-clause")
def purpose_clause(sent):
    for token in sent:
        before = token.nbor(-1) if token.i > sent.start else None
        if lower(token) == "that" and before is not None and lower(before) == "so" and is_verb(token.head):
            yield [before, token, *verb_group(token.head).tokens]
        to = to_of(token)
        if to is None or not is_verb(token):
            continue
        in_order = [t for t in sent if to.i - 2 <= t.i < to.i]
        if [lower(t) for t in in_order] == ["in", "order"]:
            yield [*in_order, to, token]
        elif token.dep_ == "advcl" and is_verb(token.head) and token.i > token.head.i:
            # 'too tired to go' and 'happy to help' depend on the adjective.
            if not any(t.dep_ == "acomp" and t.i < token.i for t in token.head.children):
                yield [to, token]


def _starts_result(that) -> bool:
    """The clause after 'that' has its own subject. The model is not sure how to call this 'that'."""
    return that.dep_ in {"mark", "advmod", "dobj"} and is_verb(that.head) and has_subject(that.head)


@rule("so-such-that")
def so_such_that(sent):
    for token in sent:
        if lower(token) == "so":
            quality = token.head
            if quality.pos_ not in {"ADJ", "ADV"} or quality.i != token.i + 1:
                continue
            words = [token, quality]
        elif lower(token) == "such":
            words = [token]
        else:
            continue
        for that in sent:
            if words[-1].i < that.i <= words[-1].i + 6 and lower(that) == "that" and _starts_result(that):
                yield [*words, that]
                break
